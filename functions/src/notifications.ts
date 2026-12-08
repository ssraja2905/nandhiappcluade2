import * as admin from "firebase-admin";
import { onDocumentWritten } from "firebase-functions/v2/firestore";
import { onCall, HttpsError } from "firebase-functions/v2/https";
import { FIRESTORE_DATABASE_ID, getAppFirestore } from "./db";

/**
 * Dispatches an FCM message to all registered device tokens of a user.
 */
export async function sendUserPush(
  userId: string,
  notification: { title: string; body: string; channelId?: string },
  dataPayload?: Record<string, string>
) {
  try {
    const devicesSnap = await getAppFirestore()
      .collection("users")
      .doc(userId)
      .collection("devices")
      .get();

    if (devicesSnap.empty) {
      return { sent: 0, failed: 0 };
    }

    const tokens = devicesSnap.docs.map((d: admin.firestore.QueryDocumentSnapshot) => d.id).filter(Boolean);
    if (!tokens.length) return { sent: 0, failed: 0 };

    const message: admin.messaging.MulticastMessage = {
      tokens,
      notification: {
        title: notification.title,
        body: notification.body,
      },
      android: {
        priority: "high",
        notification: {
          channelId: notification.channelId || "bookings_channel",
          sound: "default",
        },
      },
      data: dataPayload || {},
    };

    const res = await admin.messaging().sendEachForMulticast(message);

    // Clean up stale / invalid tokens
    const staleDocs: Promise<admin.firestore.WriteResult>[] = [];
    res.responses.forEach((r, idx) => {
      if (!r.success) {
        const errCode = r.error?.code;
        if (
          errCode === "messaging/invalid-registration-token" ||
          errCode === "messaging/registration-token-not-registered"
        ) {
          staleDocs.push(devicesSnap.docs[idx].ref.delete());
        }
      }
    });

    if (staleDocs.length) {
      await Promise.all(staleDocs);
    }

    return { sent: res.successCount, failed: res.failureCount };
  } catch (error) {
    console.error(`Error sending push to user ${userId}:`, error);
    return { sent: 0, failed: 1, error };
  }
}

/**
 * Firestore trigger: Sends FCM push notifications on booking lifecycle events.
 */
export const onBookingStatusChange = onDocumentWritten(
  { document: "bookings/{bookingId}", database: FIRESTORE_DATABASE_ID },
  async (event) => {
  const before = event.data?.before.data();
  const after = event.data?.after.data();

  // If deleted or no change in status
  if (!after) return;
  const prevStatus = before?.status;
  const currentStatus = after.status;
  const customerId = after.customerId;
  const workshopId = after.workshopId;
  const vehicleNumber = after.vehicleNumber || "Vehicle";
  const serviceName = after.serviceName || "Service";

  // 1. New Booking created
  if (!before && after) {
    // Notify workshop owner/staff
    if (workshopId) {
      const wsDoc = await getAppFirestore().collection("workshops").doc(workshopId).get();
      let ownerId = wsDoc.data()?.ownerUserId;
      if (!ownerId) {
        const partnerSnap = await getAppFirestore()
          .collection("users")
          .where("workshopId", "==", workshopId)
          .limit(1)
          .get();
        if (!partnerSnap.empty) {
          ownerId = partnerSnap.docs[0].id;
        }
      }
      if (ownerId) {
        await sendUserPush(
          ownerId,
          {
            title: "New Booking Received!",
            body: `Booking for ${serviceName} (${vehicleNumber}) has been requested.`,
            channelId: "bookings_channel",
          },
          { bookingId: event.params.bookingId, type: "BOOKING_REQUESTED" }
        );
      }
    }
    // Notify customer
    if (customerId) {
      await sendUserPush(
        customerId,
        {
          title: "Booking Requested",
          body: `Your booking for ${serviceName} is submitted and awaiting confirmation.`,
          channelId: "bookings_channel",
        },
        { bookingId: event.params.bookingId, type: "BOOKING_CONFIRMED" }
      );
    }
    return;
  }

  // 2. Payment settlement -> atomically increment workshop unsettledEarnings server-side
  if (before?.isPaid !== true && after.isPaid === true && workshopId) {
    const netAmount = Math.round((Number(after.totalAmount) || 0) * 0.9);
    if (netAmount > 0) {
      await getAppFirestore()
        .collection("workshops")
        .doc(workshopId)
        .set(
          {
            unsettledEarnings: admin.firestore.FieldValue.increment(netAmount),
            updatedAt: admin.firestore.FieldValue.serverTimestamp(),
          },
          { merge: true }
        );
    }
  }

  // 3. Status Transition
  if (prevStatus !== currentStatus && customerId) {
    const normalizedStatus = String(currentStatus || "").replace(/_/g, "").toUpperCase();
    let title = "Booking Update";
    let body = `Your service booking for ${vehicleNumber} status is now ${currentStatus}.`;

    switch (normalizedStatus) {
      case "CONFIRMED":
      case "ACCEPTED":
        title = "Booking Confirmed! 🚗";
        body = `Your workshop has confirmed your booking for ${serviceName}.`;
        break;
      case "INPROGRESS":
      case "SERVICESTARTED":
        title = "Vehicle Under Service 🔧";
        body = `Your ${vehicleNumber} is now being serviced on the workshop bay.`;
        break;
      case "READYFORDELIVERY":
      case "READYFORPICKUP":
        title = "Service Complete! Ready for Delivery ✨";
        body = `Your ${vehicleNumber} passed final inspection and is ready for pickup.`;
        break;
      case "DELIVERED":
        title = "Vehicle Delivered 🎉";
        body = `Thank you for choosing NandhiApp! Please review your service experience.`;
        break;
      case "CANCELLED":
        title = "Booking Cancelled";
        body = `Your service booking for ${serviceName} has been cancelled.`;
        break;
    }

    await sendUserPush(
      customerId,
      { title, body, channelId: "bookings_channel" },
      { bookingId: event.params.bookingId, status: currentStatus, type: "STATUS_UPDATE" }
    );
  }
});

/**
 * Callable function for Admin broadcast notifications to all devices or specific topics.
 */
export const sendAdminBroadcast = onCall(
  { timeoutSeconds: 300, memory: "512MiB" },
  async (request) => {
  if (!request.auth || String(request.auth.token?.role || "").toLowerCase() !== "admin") {
    throw new HttpsError("permission-denied", "Admin role required.");
  }

  const { title, message, targetRole } = request.data as {
    title: string;
    message: string;
    targetRole?: "all" | "customer" | "partner";
  };

  if (!title || !message) {
    throw new HttpsError("invalid-argument", "Title and message are required.");
  }

  const db = getAppFirestore();

  // Save to broadcasts collection
  const broadcastRef = await db.collection("broadcasts").add({
    title,
    message,
    targetRole: targetRole || "all",
    senderUid: request.auth.uid,
    createdAt: admin.firestore.FieldValue.serverTimestamp(),
  });

  // Query users based on target role
  let usersQuery = db.collection("users") as admin.firestore.Query;
  if (targetRole && targetRole !== "all") {
    usersQuery = usersQuery.where("role", "==", targetRole);
  }

  const usersSnap = await usersQuery.limit(500).get();
  let totalSent = 0;

  // Process in parallel batches of 25 to prevent execution timeouts
  const chunkSize = 25;
  for (let i = 0; i < usersSnap.docs.length; i += chunkSize) {
    const chunk = usersSnap.docs.slice(i, i + chunkSize);
    const results = await Promise.all(
      chunk.map((userDoc) =>
        sendUserPush(
          userDoc.id,
          { title, body: message, channelId: "offers_channel" },
          { broadcastId: broadcastRef.id, type: "BROADCAST" }
        )
      )
    );
    results.forEach((r) => {
      totalSent += r.sent;
    });
  }

  return { success: true, broadcastId: broadcastRef.id, recipientsCount: usersSnap.size, totalSent };
});
