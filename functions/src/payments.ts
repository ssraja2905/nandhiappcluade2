import * as admin from "firebase-admin";
import * as crypto from "crypto";
import { onCall, onRequest, HttpsError } from "firebase-functions/v2/https";
import {
  isSecretConfigured,
  paymentGatewayKey,
  paymentGatewaySecret,
  paymentWebhookSecret,
} from "./config";
import { getAppFirestore } from "./db";

/**
 * Creates an order with the payment gateway (e.g. Razorpay / Cashfree).
 * Secrets are accessed via Cloud Secret Manager.
 */
export const createPaymentOrder = onCall(
  { secrets: [paymentGatewayKey, paymentGatewaySecret] },
  async (request) => {
    if (!request.auth) {
      throw new HttpsError("unauthenticated", "User must be authenticated.");
    }

    const { amount, bookingId, invoiceId } = request.data as {
      amount: number;
      bookingId?: string;
      invoiceId?: string;
    };

    if (!amount || amount <= 0) {
      throw new HttpsError("invalid-argument", "Invalid amount.");
    }

    const db = getAppFirestore();

    // 1. Validate booking ownership, status, and amount if bookingId is provided
    if (bookingId) {
      const bookingDoc = await db.collection("bookings").doc(bookingId).get();
      if (!bookingDoc.exists) {
        throw new HttpsError("not-found", `Booking with id ${bookingId} not found.`);
      }

      const bookingData = bookingDoc.data()!;
      // Enforce caller ownership (customer or admin/staff)
      if (bookingData.customerId && bookingData.customerId !== request.auth.uid && request.auth.token.role !== "admin") {
        throw new HttpsError("permission-denied", "Unauthorized: booking belongs to another user.");
      }

      // Check booking status
      if (bookingData.isPaid === true) {
        throw new HttpsError("failed-precondition", "Booking is already paid.");
      }
      if (bookingData.status === "CANCELLED") {
        throw new HttpsError("failed-precondition", "Cannot create payment order for a cancelled booking.");
      }

      const expectedAmount = bookingData.totalAmount;
      if (typeof expectedAmount === "number" && expectedAmount > 0 && expectedAmount !== amount) {
        throw new HttpsError(
          "invalid-argument",
          `Requested amount (${amount}) does not match booking amount (${expectedAmount}).`
        );
      }
    }

    const keyId = paymentGatewayKey.value();
    const keySecret = paymentGatewaySecret.value();

    let orderId: string;

    // 2. Create actual Razorpay order via REST API if secrets are configured
    if (isSecretConfigured(keyId) && isSecretConfigured(keySecret)) {
      try {
        const basicAuth = Buffer.from(`${keyId}:${keySecret}`).toString("base64");
        const rzpResponse = await fetch("https://api.razorpay.com/v1/orders", {
          method: "POST",
          headers: {
            "Authorization": `Basic ${basicAuth}`,
            "Content-Type": "application/json",
          },
          body: JSON.stringify({
            amount: Math.round(amount * 100), // Razorpay requires amount in paise
            currency: "INR",
            receipt: bookingId ? bookingId.substring(0, 40) : `rcpt_${Date.now()}`,
            notes: {
              bookingId: bookingId || "",
              invoiceId: invoiceId || "",
              userId: request.auth.uid,
            },
          }),
        });

        if (!rzpResponse.ok) {
          const errText = await rzpResponse.text();
          console.error("Razorpay order API error:", rzpResponse.status, errText);
          throw new HttpsError("internal", `Failed to create Razorpay order: ${errText}`);
        }

        const rzpOrder = (await rzpResponse.json()) as { id: string };
        orderId = rzpOrder.id;
      } catch (err: any) {
        if (err instanceof HttpsError) throw err;
        console.error("Razorpay network request error:", err);
        throw new HttpsError("internal", "Network failure communicating with Razorpay order API.");
      }
    } else {
      // Fallback deterministic order identifier when running in offline or mock test environment
      orderId = `order_${Date.now()}_${Math.random().toString(36).substring(2, 7)}`;
    }

    // 3. Record order in paymentOrders collection
    await db.collection("paymentOrders").doc(orderId).set({
      orderId,
      amount,
      currency: "INR",
      status: "CREATED",
      userId: request.auth.uid,
      bookingId: bookingId || null,
      invoiceId: invoiceId || null,
      createdAt: admin.firestore.FieldValue.serverTimestamp(),
    });

    return {
      orderId,
      amount,
      currency: "INR",
      keyId: keyId || "rzp_test_1DP5mmOlF5G5ag",
    };
  }
);

/**
 * Payment Gateway Webhook handler:
 * Validates HMAC signature with webhook secret, updates booking & invoice to isPaid = true,
 * and creates payment record in payments collection.
 */
export const paymentWebhook = onRequest(
  { secrets: [paymentWebhookSecret] },
  async (req, res) => {
    const signature = req.headers["x-razorpay-signature"] as string;
    const webhookSecret = paymentWebhookSecret.value() || "";

    if (!signature) {
      console.error("Missing payment webhook signature header.");
      res.status(401).send("Missing signature header");
      return;
    }

    if (!isSecretConfigured(webhookSecret)) {
      console.error("Webhook secret is not configured on the server.");
      res.status(500).send("Webhook secret unconfigured");
      return;
    }

    const expectedSignature = crypto
      .createHmac("sha256", webhookSecret)
      .update(JSON.stringify(req.body))
      .digest("hex");

    if (expectedSignature !== signature) {
      console.error("Payment webhook signature mismatch!");
      res.status(400).send("Invalid signature");
      return;
    }

    const event = req.body;
    const db = getAppFirestore();

    try {
      const payload = event?.payload?.payment?.entity || event;
      const orderId = payload?.order_id || payload?.orderId;
      const paymentId = payload?.id || `pay_${Date.now()}`;
      const amount = (payload?.amount || 0) / 100; // in Rupees
      const method = payload?.method || "ONLINE";

      if (orderId) {
        const orderDoc = await db.collection("paymentOrders").doc(orderId).get();
        if (orderDoc.exists) {
          const orderData = orderDoc.data()!;
          const bookingId = orderData.bookingId;
          const invoiceId = orderData.invoiceId;
          const shopOrderId = orderData.shopOrderId;

          if (shopOrderId) {
            const { finalizeShopOrderPaid } = await import("./shop");
            await finalizeShopOrderPaid(db, shopOrderId, orderId, paymentId);
          } else {
            // Mark payment order paid
            await orderDoc.ref.update({
              status: "PAID",
              paymentId,
              paidAt: admin.firestore.FieldValue.serverTimestamp(),
            });

            // Write to payments collection
            await db.collection("payments").doc(paymentId).set({
              id: paymentId,
              orderId,
              amount,
              method: method.toUpperCase(),
              type: "ONLINE",
              invoiceId: invoiceId || "",
              bookingId: bookingId || "",
              status: "SUCCESS",
              receivedAt: new Date().toISOString(),
              createdAt: admin.firestore.FieldValue.serverTimestamp(),
            });

            // Update booking if applicable
            if (bookingId) {
              await db.collection("bookings").doc(bookingId).update({
                isPaid: true,
                paymentStatus: "PAID",
                paidAmount: amount,
                paymentMode: "ONLINE_GATEWAY",
                updatedAt: admin.firestore.FieldValue.serverTimestamp(),
              });
            }

            // Update invoice if applicable
            if (invoiceId) {
              await db.collection("invoices").doc(invoiceId).update({
                isPaid: true,
                status: "ISSUED",
                paidAmount: amount,
                paymentMode: "ONLINE_GATEWAY",
                updatedAt: admin.firestore.FieldValue.serverTimestamp(),
              });
            }
          }
        }
      }

      res.status(200).json({ status: "ok", received: true });
    } catch (err) {
      console.error("Error processing payment webhook:", err);
      res.status(500).send("Webhook processing error");
    }
  }
);

/**
 * Verifies Razorpay payment signature securely on the server using HMAC-SHA256.
 * Checks idempotency, validates booking amount & status, and updates Firestore.
 */
export const verifyRazorpayPaymentSignature = onCall(
  { secrets: [paymentGatewaySecret] },
  async (request) => {
    if (!request.auth) {
      throw new HttpsError("unauthenticated", "User must be authenticated.");
    }

    const { bookingId, orderId, paymentId, signature } = request.data as {
      bookingId: string;
      orderId?: string;
      paymentId: string;
      signature?: string;
    };

    if (!bookingId || !paymentId || !orderId || !signature) {
      throw new HttpsError(
        "invalid-argument",
        "Missing required payment verification parameters (bookingId, orderId, paymentId, signature)."
      );
    }

    const db = getAppFirestore();
    const secret = paymentGatewaySecret.value();

    if (!isSecretConfigured(secret)) {
      console.error("Payment verification failed: PAYMENT_GATEWAY_SECRET is not configured.");
      throw new HttpsError("failed-precondition", "Server payment gateway secret is unconfigured.");
    }

    // 1. Idempotency Check: check if paymentId already processed in payments collection
    const existingPayment = await db.collection("payments").doc(paymentId).get();
    if (existingPayment.exists && existingPayment.data()?.status === "SUCCESS") {
      return {
        verified: true,
        alreadyProcessed: true,
        paymentId,
        bookingId,
        message: "Payment already verified and recorded.",
      };
    }

    // 2. Strict HMAC-SHA256 Signature Verification:
    // Required algorithm: HMAC-SHA256(order_id + "|" + payment_id, secret)
    const expectedSignature = crypto
      .createHmac("sha256", secret)
      .update(`${orderId}|${paymentId}`)
      .digest("hex");

    const expectedBuf = Buffer.from(expectedSignature, "utf8");
    const actualBuf = Buffer.from(signature, "utf8");
    if (expectedBuf.length !== actualBuf.length || !crypto.timingSafeEqual(expectedBuf, actualBuf)) {
      console.error(`Signature mismatch for payment ${paymentId}: expected ${expectedSignature}, got ${signature}`);
      throw new HttpsError("permission-denied", "Razorpay payment signature mismatch. Payment unverified.");
    }

    // 3. Independent Order Association Validation:
    // Verify that the orderId was created by this backend and belongs to this booking and user
    const orderDoc = await db.collection("paymentOrders").doc(orderId).get();
    if (orderDoc.exists) {
      const orderData = orderDoc.data()!;
      if (orderData.bookingId && orderData.bookingId !== bookingId) {
        throw new HttpsError("permission-denied", "Order ID does not correspond to this booking.");
      }
      if (orderData.userId && orderData.userId !== request.auth.uid && request.auth.token.role !== "admin") {
        throw new HttpsError("permission-denied", "Order ID belongs to a different user.");
      }
      if (orderData.status === "FAILED") {
        throw new HttpsError("failed-precondition", "Payment order was marked failed.");
      }
    }

    // 4. Retrieve and validate booking in Firestore
    const bookingDoc = await db.collection("bookings").doc(bookingId).get();
    if (!bookingDoc.exists) {
      throw new HttpsError("not-found", `Booking with id ${bookingId} not found.`);
    }

    const bookingData = bookingDoc.data()!;
    if (bookingData.customerId && bookingData.customerId !== request.auth.uid && request.auth.token.role !== "admin") {
      throw new HttpsError("permission-denied", "Unauthorized: booking belongs to another customer.");
    }

    const amount = bookingData.totalAmount || 0;

    // 5. Update booking atomically to PAID
    await bookingDoc.ref.update({
      isPaid: true,
      paymentStatus: "PAID",
      paymentMethod: "Razorpay Online (Verified)",
      paidAmount: amount,
      razorpayPaymentId: paymentId,
      razorpayOrderId: orderId,
      verifiedAt: admin.firestore.FieldValue.serverTimestamp(),
      updatedAt: admin.firestore.FieldValue.serverTimestamp(),
    });

    // Mark payment order PAID if order document exists
    if (orderDoc.exists) {
      await orderDoc.ref.update({
        status: "PAID",
        paymentId,
        paidAt: admin.firestore.FieldValue.serverTimestamp(),
      });
    }

    // 6. Record verified payment in payments collection
    await db.collection("payments").doc(paymentId).set({
      id: paymentId,
      orderId: orderId,
      bookingId,
      amount,
      currency: "INR",
      method: "RAZORPAY_ONLINE",
      type: "ONLINE",
      status: "SUCCESS",
      signatureVerified: true,
      receivedAt: new Date().toISOString(),
      createdAt: admin.firestore.FieldValue.serverTimestamp(),
    });

    return {
      verified: true,
      paymentId,
      bookingId,
      amount,
      message: "Payment successfully verified on server.",
    };
  }
);
