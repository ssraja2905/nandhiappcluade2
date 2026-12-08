import * as admin from "firebase-admin";
import * as crypto from "crypto";
import { onCall, HttpsError } from "firebase-functions/v2/https";
import { onDocumentCreated } from "firebase-functions/v2/firestore";
import { isSecretConfigured, paymentGatewayKey, paymentGatewaySecret } from "./config";
import { FIRESTORE_DATABASE_ID, getAppFirestore } from "./db";
import {
  calculateCouponDiscount,
  calculateDeliveryCharge,
  calculateDiscountPercent,
  calculateLineGst,
  canCancelOrderStatus,
  normalizeSku,
  normalizeSlug,
  round2,
  ShopConfigInput,
  validateProductInput,
} from "./shopUtils";

const DEFAULT_SHOP_CONFIG: ShopConfigInput & {
  standardDeliveryEta: string;
  expressDeliveryEta: string;
  defaultReturnPolicyText: string;
  defaultWarrantyText: string;
  sellerLegalName: string;
  sellerGstin: string;
  sellerAddress: string;
  sellerState: string;
} = {
  freeDeliveryThreshold: 999,
  standardDeliveryCharge: 49,
  expressDeliveryCharge: 129,
  standardDeliveryEta: "2-4 business days",
  expressDeliveryEta: "Next business day",
  defaultReturnPolicyText: "7-day replacement for unused parts in original packaging.",
  defaultWarrantyText: "Manufacturer warranty applies as per brand policy.",
  sellerLegalName: "NandhiApp Automotive Commerce Pvt. Ltd.",
  sellerGstin: "33AABCN1234F1Z5",
  sellerAddress: "Avinashi Road, Peelamedu, Coimbatore, Tamil Nadu 641004",
  sellerState: "Tamil Nadu",
};

import { isAuthorizedAdmin, ROOT_ADMIN_EMAILS } from "./auth";

async function isAdminCaller(auth: { uid: string; token?: Record<string, unknown> } | undefined): Promise<boolean> {
  const res = await isAuthorizedAdmin(auth);
  if (res.ok) return true;
  if (!auth) return false;
  const email = String(auth.token?.email || "").toLowerCase();
  const emailVerified = Boolean(auth.token?.email_verified);
  return (ROOT_ADMIN_EMAILS as readonly string[]).includes(email) && emailVerified;
}

async function assertAdmin(auth: { uid: string; token?: Record<string, unknown> } | undefined): Promise<string> {
  if (!auth) {
    throw new HttpsError("unauthenticated", "Authentication required.");
  }
  const ok = await isAdminCaller(auth);
  if (!ok) {
    throw new HttpsError("permission-denied", "Only administrators can perform this action.");
  }
  return auth.uid;
}

async function loadShopConfig(db: admin.firestore.Firestore) {
  const snap = await db.collection("shopConfig").doc("default").get();
  if (!snap.exists) {
    return { ...DEFAULT_SHOP_CONFIG };
  }
  const d = snap.data() || {};
  return {
    freeDeliveryThreshold:
      typeof d.freeDeliveryThreshold === "number" ? d.freeDeliveryThreshold : DEFAULT_SHOP_CONFIG.freeDeliveryThreshold,
    standardDeliveryCharge:
      typeof d.standardDeliveryCharge === "number" ? d.standardDeliveryCharge : DEFAULT_SHOP_CONFIG.standardDeliveryCharge,
    expressDeliveryCharge:
      typeof d.expressDeliveryCharge === "number" ? d.expressDeliveryCharge : DEFAULT_SHOP_CONFIG.expressDeliveryCharge,
    standardDeliveryEta: String(d.standardDeliveryEta || DEFAULT_SHOP_CONFIG.standardDeliveryEta),
    expressDeliveryEta: String(d.expressDeliveryEta || DEFAULT_SHOP_CONFIG.expressDeliveryEta),
    defaultReturnPolicyText: String(d.defaultReturnPolicyText || DEFAULT_SHOP_CONFIG.defaultReturnPolicyText),
    defaultWarrantyText: String(d.defaultWarrantyText || DEFAULT_SHOP_CONFIG.defaultWarrantyText),
    sellerLegalName: String(d.sellerLegalName || DEFAULT_SHOP_CONFIG.sellerLegalName),
    sellerGstin: String(d.sellerGstin || DEFAULT_SHOP_CONFIG.sellerGstin),
    sellerAddress: String(d.sellerAddress || DEFAULT_SHOP_CONFIG.sellerAddress),
    sellerState: String(d.sellerState || DEFAULT_SHOP_CONFIG.sellerState),
  };
}

async function recordAdminAuditLog(
  db: admin.firestore.Firestore,
  actorUid: string,
  actionType: string,
  entityName: string,
  description: string,
  previousValue?: string,
  newValue?: string
) {
  const id = `audit_shop_${Date.now()}_${crypto.randomInt(100, 999)}`;
  await db.collection("adminAuditLogs").doc(id).set({
    id,
    actionType,
    actorName: actorUid,
    actorRole: "ADMIN",
    entityName,
    description,
    previousValue: previousValue || null,
    newValue: newValue || null,
    timestamp: new Date().toISOString(),
    createdAt: admin.firestore.FieldValue.serverTimestamp(),
  });
}

async function generateSequentialCode(
  db: admin.firestore.Firestore,
  counterDocId: string,
  prefix: string
): Promise<string> {
  const counterRef = db.collection("counters").doc(counterDocId);
  const nextVal = await db.runTransaction(async (tx) => {
    const snap = await tx.get(counterRef);
    const current = snap.exists ? Number(snap.data()?.seq || 0) : 0;
    const updated = current + 1;
    tx.set(counterRef, { seq: updated, updatedAt: admin.firestore.FieldValue.serverTimestamp() }, { merge: true });
    return updated;
  });
  const yr = new Date().getFullYear();
  return `${prefix}-${yr}-${String(nextVal).padStart(5, "0")}`;
}

export const upsertProduct = onCall(async (request) => {
  const adminUid = await assertAdmin(request.auth);
  const data = (request.data || {}) as Record<string, any>;
  const db = getAppFirestore();

  const productId = String(data.id || "").trim() || `prod_${Date.now()}_${crypto.randomInt(100, 999)}`;
  const productCode = normalizeSku(String(data.productCode || ""));
  const name = String(data.name || "").trim();
  const slug = normalizeSlug(String(data.slug || name)) || productId.toLowerCase();
  const brand = String(data.brand || "").trim();
  const categoryId = String(data.categoryId || "").trim();
  const categoryName = String(data.categoryName || "").trim();
  const price = Number(data.price);
  const mrp = Number(data.mrp ?? data.price);
  const gstRate = Number(data.gstRate ?? 18);
  const priceIncludesGst = data.priceIncludesGst !== false;
  const stockQty = Number(data.stockQty ?? 0);
  const lowStockThreshold = Number(data.lowStockThreshold ?? 5);
  const maxOrderQuantity = Number(data.maxOrderQuantity ?? 10);
  const status = String(data.status || "draft");
  const imageUrls = Array.isArray(data.imageUrls)
    ? data.imageUrls.map((u: unknown) => String(u).trim()).filter(Boolean)
    : [];

  const validationErrors = validateProductInput({
    productCode,
    name,
    slug,
    brand,
    categoryId,
    price,
    mrp,
    gstRate,
    stockQty,
    lowStockThreshold,
    maxOrderQuantity,
    status,
    imageUrls,
  });
  if (validationErrors.length > 0) {
    throw new HttpsError("invalid-argument", validationErrors.join(" "));
  }

  // Enforce SKU uniqueness
  const skuSnap = await db.collection("products").where("productCode", "==", productCode).get();
  const duplicateSku = skuSnap.docs.find((d) => d.id !== productId && d.data()?.status !== "archived");
  if (duplicateSku) {
    throw new HttpsError("already-exists", `SKU '${productCode}' is already assigned to another product.`);
  }

  // Enforce slug uniqueness
  const slugSnap = await db.collection("products").where("slug", "==", slug).get();
  const duplicateSlug = slugSnap.docs.find((d) => d.id !== productId && d.data()?.status !== "archived");
  if (duplicateSlug) {
    throw new HttpsError("already-exists", `Slug '${slug}' is already in use by another product.`);
  }

  const productRef = db.collection("products").doc(productId);
  const expectedVersion =
    data.expectedVersion !== undefined && data.expectedVersion !== null
      ? Number(data.expectedVersion)
      : null;

  const result = await db.runTransaction(async (tx) => {
    const existingSnap = await tx.get(productRef);
    const existingData = existingSnap.exists ? existingSnap.data()! : null;
    const currentVersion = existingData ? Number(existingData.version || 1) : 0;

    if (existingData && expectedVersion !== null && currentVersion !== expectedVersion) {
      throw new HttpsError(
        "aborted",
        "This product was changed by another user. Reload to see the changes."
      );
    }

    const nextVersion = existingData ? currentVersion + 1 : 1;
    const prevStock = existingData ? Number(existingData.stockQty || 0) : 0;
    const stockDelta = stockQty - prevStock;

    const payload: Record<string, any> = {
      id: productId,
      productCode,
      name,
      slug,
      brand,
      categoryId,
      categoryName,
      shortDescription: String(data.shortDescription || "").trim(),
      description: String(data.description || "").trim(),
      price: round2(price),
      mrp: round2(mrp),
      discountPercent: calculateDiscountPercent(price, mrp),
      gstRate,
      priceIncludesGst,
      hsnCode: String(data.hsnCode || "8708").trim(),
      stockQty,
      lowStockThreshold,
      maxOrderQuantity,
      status,
      isFeatured: Boolean(data.isFeatured),
      isDeal: Boolean(data.isDeal),
      isBestSeller: Boolean(data.isBestSeller),
      isNewArrival: Boolean(data.isNewArrival),
      imageUrls,
      thumbnailUrl: String(data.thumbnailUrl || imageUrls[0] || "").trim(),
      specifications: Array.isArray(data.specifications) ? data.specifications : [],
      compatibleVehicles: Array.isArray(data.compatibleVehicles) ? data.compatibleVehicles : [],
      warrantyText: String(data.warrantyText || "").trim(),
      returnPolicyText: String(data.returnPolicyText || "").trim(),
      deliveryEstimateText: String(data.deliveryEstimateText || "").trim(),
      ratingAvg: existingData ? Number(existingData.ratingAvg || 0) : 0,
      reviewCount: existingData ? Number(existingData.reviewCount || 0) : 0,
      version: nextVersion,
      updatedAt: admin.firestore.FieldValue.serverTimestamp(),
      updatedBy: adminUid,
      createdBy: existingData?.createdBy || adminUid,
      createdAt: existingData?.createdAt || admin.firestore.FieldValue.serverTimestamp(),
    };

    tx.set(productRef, payload, { merge: true });

    if (!existingData || stockDelta !== 0) {
      const movId = `ssm_${Date.now()}_${crypto.randomInt(100, 999)}`;
      tx.set(db.collection("shopStockMovements").doc(movId), {
        id: movId,
        productId,
        productCode,
        type: existingData ? "ADMIN_EDIT" : "OPENING",
        delta: existingData ? stockDelta : stockQty,
        previousStock: prevStock,
        newStock: stockQty,
        reason: existingData ? "Admin product update" : "Initial product creation",
        doneBy: adminUid,
        createdAt: admin.firestore.FieldValue.serverTimestamp(),
      });
    }

    return { productId, version: nextVersion, created: !existingData };
  });

  await recordAdminAuditLog(
    db,
    adminUid,
    result.created ? "SHOP_PRODUCT_CREATED" : "SHOP_PRODUCT_UPDATED",
    `${name} (${productCode})`,
    `Price ₹${price}, MRP ₹${mrp}, Stock ${stockQty}, Status ${status}, Version ${result.version}`
  );

  return { success: true, ...result };
});

export const deleteProduct = onCall(async (request) => {
  const adminUid = await assertAdmin(request.auth);
  const { productId, permanent, confirmCode } = (request.data || {}) as {
    productId?: string;
    permanent?: boolean;
    confirmCode?: string;
  };
  if (!productId) {
    throw new HttpsError("invalid-argument", "productId is required.");
  }

  const db = getAppFirestore();
  const ref = db.collection("products").doc(productId);
  const snap = await ref.get();
  if (!snap.exists) {
    throw new HttpsError("not-found", "Product not found.");
  }
  const prod = snap.data()!;
  const sku = String(prod.productCode || "");

  if (permanent) {
    if (normalizeSku(String(confirmCode || "")) !== normalizeSku(sku)) {
      throw new HttpsError(
        "failed-precondition",
        `Permanent delete requires typing exact SKU '${sku}'.`
      );
    }
    // Check whether any orders reference this product
    const ordersSnap = await db.collection("shopOrders").limit(500).get();
    const hasOrderRef = ordersSnap.docs.some((o) => {
      const items = o.data()?.items;
      return Array.isArray(items) && items.some((i: any) => i?.productId === productId);
    });
    if (hasOrderRef) {
      throw new HttpsError(
        "failed-precondition",
        "Cannot permanently delete product linked to existing customer orders. Deactivate it instead."
      );
    }

    await ref.delete();
    await recordAdminAuditLog(
      db,
      adminUid,
      "SHOP_PRODUCT_DELETED",
      `${prod.name} (${sku})`,
      "Permanently deleted unused product"
    );
    return { success: true, mode: "permanent", productId };
  }

  // Soft delete -> mark inactive/archived
  const nextVersion = Number(prod.version || 1) + 1;
  await ref.update({
    status: "inactive",
    version: nextVersion,
    updatedAt: admin.firestore.FieldValue.serverTimestamp(),
    updatedBy: adminUid,
  });
  await recordAdminAuditLog(
    db,
    adminUid,
    "SHOP_PRODUCT_DEACTIVATED",
    `${prod.name} (${sku})`,
    "Deactivated product from storefront",
    String(prod.status),
    "inactive"
  );
  return { success: true, mode: "deactivated", productId, version: nextVersion };
});

export const updateProductStock = onCall(async (request) => {
  const adminUid = await assertAdmin(request.auth);
  const { productId, delta, newStockQty, reason } = (request.data || {}) as {
    productId?: string;
    delta?: number;
    newStockQty?: number;
    reason?: string;
  };
  if (!productId) {
    throw new HttpsError("invalid-argument", "productId is required.");
  }

  const db = getAppFirestore();
  const ref = db.collection("products").doc(productId);
  const res = await db.runTransaction(async (tx) => {
    const snap = await tx.get(ref);
    if (!snap.exists) {
      throw new HttpsError("not-found", "Product not found.");
    }
    const prod = snap.data()!;
    const prevStock = Number(prod.stockQty || 0);
    const updatedStock =
      typeof newStockQty === "number" ? Math.floor(newStockQty) : prevStock + Math.floor(delta || 0);

    if (updatedStock < 0) {
      throw new HttpsError("failed-precondition", "Stock cannot become negative.");
    }

    const nextVersion = Number(prod.version || 1) + 1;
    tx.update(ref, {
      stockQty: updatedStock,
      version: nextVersion,
      updatedAt: admin.firestore.FieldValue.serverTimestamp(),
      updatedBy: adminUid,
    });

    const movId = `ssm_${Date.now()}_${crypto.randomInt(100, 999)}`;
    tx.set(db.collection("shopStockMovements").doc(movId), {
      id: movId,
      productId,
      productCode: prod.productCode || "",
      type: "ADMIN_ADJUSTMENT",
      delta: updatedStock - prevStock,
      previousStock: prevStock,
      newStock: updatedStock,
      reason: String(reason || "Manual admin stock update"),
      doneBy: adminUid,
      createdAt: admin.firestore.FieldValue.serverTimestamp(),
    });

    return { prevStock, updatedStock, version: nextVersion, name: prod.name, sku: prod.productCode };
  });

  await recordAdminAuditLog(
    db,
    adminUid,
    "SHOP_STOCK_UPDATED",
    `${res.name} (${res.sku})`,
    reason || "Admin stock adjustment",
    String(res.prevStock),
    String(res.updatedStock)
  );

  return { success: true, productId, stockQty: res.updatedStock, version: res.version };
});

export const upsertProductCategory = onCall(async (request) => {
  const adminUid = await assertAdmin(request.auth);
  const data = (request.data || {}) as Record<string, any>;
  const name = String(data.name || "").trim();
  if (name.length < 2) {
    throw new HttpsError("invalid-argument", "Category name must be at least 2 characters.");
  }
  const id = String(data.id || "").trim() || `pcat_${Date.now()}_${crypto.randomInt(100, 999)}`;
  const slug = normalizeSlug(String(data.slug || name)) || id;
  const db = getAppFirestore();

  const existing = await db.collection("productCategories").where("slug", "==", slug).get();
  if (existing.docs.some((d) => d.id !== id)) {
    throw new HttpsError("already-exists", `Category slug '${slug}' already exists.`);
  }

  await db.collection("productCategories").doc(id).set(
    {
      id,
      name,
      slug,
      iconName: String(data.iconName || "category").trim(),
      sortOrder: Number(data.sortOrder ?? 0),
      isActive: data.isActive !== false,
      updatedBy: adminUid,
      updatedAt: admin.firestore.FieldValue.serverTimestamp(),
    },
    { merge: true }
  );

  return { success: true, id, slug };
});

export const upsertShopBanner = onCall(async (request) => {
  const adminUid = await assertAdmin(request.auth);
  const data = (request.data || {}) as Record<string, any>;
  const title = String(data.title || "").trim();
  if (title.length < 2) {
    throw new HttpsError("invalid-argument", "Banner title must be at least 2 characters.");
  }
  const id = String(data.id || "").trim() || `banner_${Date.now()}_${crypto.randomInt(100, 999)}`;
  await getAppFirestore().collection("banners").doc(id).set(
    {
      id,
      title,
      subtitle: String(data.subtitle || "").trim(),
      imageUrl: String(data.imageUrl || "").trim(),
      actionType: String(data.actionType || "NONE"),
      actionTarget: String(data.actionTarget || "").trim(),
      badgeText: String(data.badgeText || "").trim(),
      sortOrder: Number(data.sortOrder ?? 0),
      active: data.active !== false,
      updatedBy: adminUid,
      updatedAt: admin.firestore.FieldValue.serverTimestamp(),
    },
    { merge: true }
  );

  return { success: true, id };
});

export const updateShopConfig = onCall(async (request) => {
  const adminUid = await assertAdmin(request.auth);
  const data = (request.data || {}) as Record<string, any>;
  const freeThreshold = Number(data.freeDeliveryThreshold ?? DEFAULT_SHOP_CONFIG.freeDeliveryThreshold);
  const stdCharge = Number(data.standardDeliveryCharge ?? DEFAULT_SHOP_CONFIG.standardDeliveryCharge);
  const expCharge = Number(data.expressDeliveryCharge ?? DEFAULT_SHOP_CONFIG.expressDeliveryCharge);
  if (freeThreshold < 0 || stdCharge < 0 || expCharge < 0) {
    throw new HttpsError("invalid-argument", "Delivery thresholds and charges cannot be negative.");
  }

  await getAppFirestore().collection("shopConfig").doc("default").set(
    {
      id: "default",
      freeDeliveryThreshold: freeThreshold,
      standardDeliveryCharge: stdCharge,
      expressDeliveryCharge: expCharge,
      standardDeliveryEta: String(data.standardDeliveryEta || DEFAULT_SHOP_CONFIG.standardDeliveryEta),
      expressDeliveryEta: String(data.expressDeliveryEta || DEFAULT_SHOP_CONFIG.expressDeliveryEta),
      defaultReturnPolicyText: String(data.defaultReturnPolicyText || DEFAULT_SHOP_CONFIG.defaultReturnPolicyText),
      defaultWarrantyText: String(data.defaultWarrantyText || DEFAULT_SHOP_CONFIG.defaultWarrantyText),
      sellerLegalName: String(data.sellerLegalName || DEFAULT_SHOP_CONFIG.sellerLegalName),
      sellerGstin: String(data.sellerGstin || DEFAULT_SHOP_CONFIG.sellerGstin),
      sellerAddress: String(data.sellerAddress || DEFAULT_SHOP_CONFIG.sellerAddress),
      sellerState: String(data.sellerState || DEFAULT_SHOP_CONFIG.sellerState),
      updatedBy: adminUid,
      updatedAt: admin.firestore.FieldValue.serverTimestamp(),
    },
    { merge: true }
  );

  return { success: true };
});

export const applyCoupon = onCall(async (request) => {
  if (!request.auth) {
    throw new HttpsError("unauthenticated", "User must be authenticated.");
  }
  const { couponCode, bookingAmount, subtotal } = (request.data || {}) as {
    couponCode?: string;
    bookingAmount?: number;
    subtotal?: number;
  };
  const cleanCode = String(couponCode || "").trim().toUpperCase();
  const baseAmount = Number(subtotal ?? bookingAmount ?? 0);
  if (!cleanCode || baseAmount <= 0) {
    throw new HttpsError("invalid-argument", "Coupon code and positive amount are required.");
  }

  const db = getAppFirestore();
  const snap = await db.collection("coupons").where("code", "==", cleanCode).limit(1).get();
  if (snap.empty) {
    const byId = await db.collection("coupons").doc(cleanCode).get();
    if (!byId.exists) {
      throw new HttpsError("not-found", `Coupon '${cleanCode}' not found.`);
    }
    const cData = byId.data()!;
    const evalRes = calculateCouponDiscount(baseAmount, {
      code: cleanCode,
      discountType: cData.discountType,
      discountValue: cData.discountValue,
      discountPercent: cData.discountPercent,
      minOrderAmount: cData.minOrderAmount,
      maxDiscount: cData.maxDiscount,
      isActive: cData.isActive,
      expiresAtMs: cData.expiresAtMs,
    });
    if (!evalRes.valid) {
      throw new HttpsError("failed-precondition", evalRes.reason || "Coupon cannot be applied.");
    }
    return {
      valid: true,
      couponCode: cleanCode,
      discountAmount: evalRes.discountAmount,
      title: cData.title || cleanCode,
      description: cData.description || "",
    };
  }

  const cData = snap.docs[0].data();
  const evalRes = calculateCouponDiscount(baseAmount, {
    code: cleanCode,
    discountType: cData.discountType,
    discountValue: cData.discountValue,
    discountPercent: cData.discountPercent,
    minOrderAmount: cData.minOrderAmount,
    maxDiscount: cData.maxDiscount,
    isActive: cData.isActive,
    expiresAtMs: cData.expiresAtMs,
  });
  if (!evalRes.valid) {
    throw new HttpsError("failed-precondition", evalRes.reason || "Coupon cannot be applied.");
  }
  return {
    valid: true,
    couponCode: cleanCode,
    discountAmount: evalRes.discountAmount,
    title: cData.title || cleanCode,
    description: cData.description || "",
  };
});

interface RequestedOrderItem {
  productId: string;
  variant?: string;
  quantity: number;
}

async function computeAuthoritativePricing(
  db: admin.firestore.Firestore,
  requestedItems: RequestedOrderItem[],
  couponCode: string | null | undefined,
  deliveryMethod: "STANDARD" | "EXPRESS"
) {
  if (!Array.isArray(requestedItems) || requestedItems.length === 0) {
    throw new HttpsError("invalid-argument", "Cart is empty.");
  }
  if (requestedItems.length > 50) {
    throw new HttpsError("invalid-argument", "Maximum 50 line items allowed per order.");
  }

  const shopConfig = await loadShopConfig(db);
  const productDocs = await Promise.all(
    requestedItems.map((item) => db.collection("products").doc(item.productId).get())
  );

  let subtotal = 0;
  let totalTaxableAmount = 0;
  let totalGstAmount = 0;
  let totalCgst = 0;
  let totalSgst = 0;
  let itemsGrandTotal = 0;

  const frozenItems = requestedItems.map((reqItem, index) => {
    const snap = productDocs[index];
    if (!snap.exists) {
      throw new HttpsError("not-found", `Product ${reqItem.productId} no longer exists.`);
    }
    const p = snap.data()!;
    if (p.status !== "active") {
      throw new HttpsError("failed-precondition", `${p.name || "Product"} is not currently available.`);
    }
    const qty = Math.floor(Number(reqItem.quantity));
    if (!Number.isInteger(qty) || qty < 1) {
      throw new HttpsError("invalid-argument", `Invalid quantity for ${p.name}.`);
    }
    const maxPerOrder = Number(p.maxOrderQuantity || 10);
    if (qty > maxPerOrder) {
      throw new HttpsError("failed-precondition", `Max ${maxPerOrder} units allowed per order for ${p.name}.`);
    }
    const stock = Number(p.stockQty || 0);
    if (qty > stock) {
      throw new HttpsError("failed-precondition", `Insufficient stock for ${p.name} (Available: ${stock}).`);
    }

    const calc = calculateLineGst(
      Number(p.price || 0),
      qty,
      Number(p.gstRate ?? 18),
      p.priceIncludesGst !== false,
      Number(p.mrp ?? p.price ?? 0)
    );

    subtotal = round2(subtotal + calc.lineSubtotal);
    totalTaxableAmount = round2(totalTaxableAmount + calc.lineTaxableAmount);
    totalGstAmount = round2(totalGstAmount + calc.lineGstAmount);
    totalCgst = round2(totalCgst + calc.cgstAmount);
    totalSgst = round2(totalSgst + calc.sgstAmount);
    itemsGrandTotal = round2(itemsGrandTotal + calc.lineTotal);

    return {
      productId: snap.id,
      productCode: String(p.productCode || ""),
      name: String(p.name || ""),
      brand: String(p.brand || ""),
      imageUrl: String(p.thumbnailUrl || (Array.isArray(p.imageUrls) ? p.imageUrls[0] : "") || ""),
      variant: String(reqItem.variant || ""),
      quantity: qty,
      unitPrice: calc.unitPrice,
      mrp: calc.mrp,
      gstRate: calc.gstRate,
      priceIncludesGst: calc.priceIncludesGst,
      hsnCode: String(p.hsnCode || "8708"),
      lineSubtotal: calc.lineSubtotal,
      lineTaxableAmount: calc.lineTaxableAmount,
      lineGstAmount: calc.lineGstAmount,
      cgstAmount: calc.cgstAmount,
      sgstAmount: calc.sgstAmount,
      lineTotal: calc.lineTotal,
    };
  });

  let discountAmount = 0;
  let appliedCoupon: string | null = null;
  if (couponCode && couponCode.trim().length > 0) {
    const cleanCode = couponCode.trim().toUpperCase();
    const couponQuery = await db.collection("coupons").where("code", "==", cleanCode).limit(1).get();
    const couponSnap = !couponQuery.empty
      ? couponQuery.docs[0]
      : await db.collection("coupons").doc(cleanCode).get();
    if (!couponSnap.exists) {
      throw new HttpsError("not-found", `Coupon '${cleanCode}' not found.`);
    }
    const c = couponSnap.data()!;
    const evalRes = calculateCouponDiscount(subtotal, {
      code: cleanCode,
      discountType: c.discountType,
      discountValue: c.discountValue,
      discountPercent: c.discountPercent,
      minOrderAmount: c.minOrderAmount,
      maxDiscount: c.maxDiscount,
      isActive: c.isActive,
      expiresAtMs: c.expiresAtMs,
    });
    if (!evalRes.valid) {
      throw new HttpsError("failed-precondition", evalRes.reason || "Coupon cannot be applied.");
    }
    discountAmount = evalRes.discountAmount;
    appliedCoupon = cleanCode;
  }

  const netBeforeDelivery = round2(Math.max(0, itemsGrandTotal - discountAmount));
  const deliveryCharge = calculateDeliveryCharge(netBeforeDelivery, deliveryMethod, shopConfig);
  const totalAmount = round2(netBeforeDelivery + deliveryCharge);

  return {
    frozenItems,
    subtotal,
    totalTaxableAmount,
    discountAmount,
    appliedCoupon,
    gstAmount: totalGstAmount,
    cgstAmount: totalCgst,
    sgstAmount: totalSgst,
    deliveryCharge,
    totalAmount,
    deliveryEstimateText:
      deliveryMethod === "EXPRESS" ? shopConfig.expressDeliveryEta : shopConfig.standardDeliveryEta,
    shopConfig,
  };
}

export const previewShopOrder = onCall(async (request) => {
  if (!request.auth) {
    throw new HttpsError("unauthenticated", "User must be authenticated.");
  }
  const { items, couponCode, deliveryMethod } = (request.data || {}) as {
    items?: RequestedOrderItem[];
    couponCode?: string;
    deliveryMethod?: "STANDARD" | "EXPRESS";
  };
  const db = getAppFirestore();
  const pricing = await computeAuthoritativePricing(
    db,
    items || [],
    couponCode,
    deliveryMethod === "EXPRESS" ? "EXPRESS" : "STANDARD"
  );
  return {
    subtotal: pricing.subtotal,
    discountAmount: pricing.discountAmount,
    couponCode: pricing.appliedCoupon,
    gstAmount: pricing.gstAmount,
    cgstAmount: pricing.cgstAmount,
    sgstAmount: pricing.sgstAmount,
    deliveryCharge: pricing.deliveryCharge,
    totalAmount: pricing.totalAmount,
    deliveryEstimateText: pricing.deliveryEstimateText,
  };
});

export const createShopOrder = onCall(
  { secrets: [paymentGatewayKey, paymentGatewaySecret] },
  async (request) => {
    if (!request.auth) {
      throw new HttpsError("unauthenticated", "User must be authenticated.");
    }
    const uid = request.auth.uid;
    const {
      items,
      couponCode,
      deliveryMethod,
      deliveryAddress,
      customerName,
      customerPhone,
      customerEmail,
    } = (request.data || {}) as {
      items?: RequestedOrderItem[];
      couponCode?: string;
      deliveryMethod?: "STANDARD" | "EXPRESS";
      deliveryAddress?: Record<string, any>;
      customerName?: string;
      customerPhone?: string;
      customerEmail?: string;
    };

    if (!deliveryAddress || !deliveryAddress.line1 || !deliveryAddress.pincode || !deliveryAddress.phone) {
      throw new HttpsError("invalid-argument", "Complete delivery address is required.");
    }

    const db = getAppFirestore();
    const method: "STANDARD" | "EXPRESS" = deliveryMethod === "EXPRESS" ? "EXPRESS" : "STANDARD";

    // Read requested items from payload or fallback to user cart
    let requestedItems = items || [];
    if (requestedItems.length === 0) {
      const cartSnap = await db.collection("carts").doc(uid).get();
      const cartData = cartSnap.data();
      if (cartData && Array.isArray(cartData.items)) {
        requestedItems = cartData.items.map((c: any) => ({
          productId: String(c.productId),
          variant: String(c.variant || ""),
          quantity: Number(c.quantity || 1),
        }));
      }
    }

    const initialCalc = await computeAuthoritativePricing(db, requestedItems, couponCode, method);
    const shopOrderId = `sord_${Date.now()}_${crypto.randomInt(100, 999)}`;
    const orderNumber = await generateSequentialCode(db, "shopOrderSeq", "ORD");

    // Create Razorpay order for server-computed totalAmount
    const keyId = paymentGatewayKey.value();
    const keySecret = paymentGatewaySecret.value();
    let razorpayOrderId: string;

    if (isSecretConfigured(keyId) && isSecretConfigured(keySecret)) {
      const basicAuth = Buffer.from(`${keyId}:${keySecret}`).toString("base64");
      const rzpResponse = await fetch("https://api.razorpay.com/v1/orders", {
        method: "POST",
        headers: {
          Authorization: `Basic ${basicAuth}`,
          "Content-Type": "application/json",
        },
        body: JSON.stringify({
          amount: Math.round(initialCalc.totalAmount * 100),
          currency: "INR",
          receipt: orderNumber,
          notes: {
            shopOrderId,
            userId: uid,
          },
        }),
      });
      if (!rzpResponse.ok) {
        const errText = await rzpResponse.text();
        throw new HttpsError("internal", `Payment gateway error: ${errText}`);
      }
      const rzpOrder = (await rzpResponse.json()) as { id: string };
      razorpayOrderId = rzpOrder.id;
    } else {
      razorpayOrderId = `order_shop_${Date.now()}_${crypto.randomInt(1000, 9999)}`;
    }

    // Atomic transaction: re-read each product inside transaction, reserve stock, create order
    await db.runTransaction(async (tx) => {
      const prodSnaps = await Promise.all(
        initialCalc.frozenItems.map((fi) => tx.get(db.collection("products").doc(fi.productId)))
      );

      for (let i = 0; i < prodSnaps.length; i++) {
        const pSnap = prodSnaps[i];
        const fi = initialCalc.frozenItems[i];
        if (!pSnap.exists) {
          throw new HttpsError("not-found", `Product ${fi.name} is missing.`);
        }
        const pData = pSnap.data()!;
        if (pData.status !== "active") {
          throw new HttpsError("failed-precondition", `${fi.name} is no longer active.`);
        }
        const liveStock = Number(pData.stockQty || 0);
        if (fi.quantity > liveStock) {
          throw new HttpsError("failed-precondition", `Insufficient stock for ${fi.name}.`);
        }

        tx.update(pSnap.ref, {
          stockQty: liveStock - fi.quantity,
          updatedAt: admin.firestore.FieldValue.serverTimestamp(),
        });

        const movId = `ssm_${Date.now()}_${i}_${crypto.randomInt(100, 999)}`;
        tx.set(db.collection("shopStockMovements").doc(movId), {
          id: movId,
          productId: fi.productId,
          productCode: fi.productCode,
          shopOrderId,
          type: "ORDER_RESERVE",
          delta: -fi.quantity,
          previousStock: liveStock,
          newStock: liveStock - fi.quantity,
          reason: `Reserved for Order ${orderNumber}`,
          doneBy: uid,
          createdAt: admin.firestore.FieldValue.serverTimestamp(),
        });
      }

      tx.set(db.collection("shopOrders").doc(shopOrderId), {
        id: shopOrderId,
        orderNumber,
        customerId: uid,
        customerName: String(customerName || deliveryAddress.recipientName || "Customer"),
        customerPhone: String(customerPhone || deliveryAddress.phone || ""),
        customerEmail: String(customerEmail || request.auth?.token?.email || ""),
        items: initialCalc.frozenItems,
        subtotal: initialCalc.subtotal,
        taxableAmount: initialCalc.totalTaxableAmount,
        discountAmount: initialCalc.discountAmount,
        couponCode: initialCalc.appliedCoupon,
        gstAmount: initialCalc.gstAmount,
        cgstAmount: initialCalc.cgstAmount,
        sgstAmount: initialCalc.sgstAmount,
        deliveryCharge: initialCalc.deliveryCharge,
        totalAmount: initialCalc.totalAmount,
        deliveryMethod: method,
        deliveryEstimateText: initialCalc.deliveryEstimateText,
        deliveryAddress,
        status: "PENDING_PAYMENT",
        paymentStatus: "PENDING",
        razorpayOrderId,
        razorpayPaymentId: "",
        invoiceNumber: "",
        invoiceUrl: "",
        cancellationReason: "",
        stockAlreadyReserved: true,
        timeline: [
          {
            status: "PENDING_PAYMENT",
            title: "Order Initiated",
            note: "Awaiting Razorpay payment confirmation",
            at: new Date().toISOString(),
          },
        ],
        createdAt: admin.firestore.FieldValue.serverTimestamp(),
        updatedAt: admin.firestore.FieldValue.serverTimestamp(),
      });

      tx.set(db.collection("paymentOrders").doc(razorpayOrderId), {
        orderId: razorpayOrderId,
        amount: initialCalc.totalAmount,
        currency: "INR",
        status: "CREATED",
        userId: uid,
        shopOrderId,
        createdAt: admin.firestore.FieldValue.serverTimestamp(),
      });
    });

    return {
      shopOrderId,
      orderNumber,
      razorpayOrderId,
      amount: initialCalc.totalAmount,
      subtotal: initialCalc.subtotal,
      discountAmount: initialCalc.discountAmount,
      gstAmount: initialCalc.gstAmount,
      deliveryCharge: initialCalc.deliveryCharge,
      currency: "INR",
      keyId: keyId || "rzp_test_1DP5mmOlF5G5ag",
    };
  }
);

async function issueShopInvoiceInternal(
  db: admin.firestore.Firestore,
  shopOrderId: string
): Promise<{ invoiceNumber: string; invoiceData: Record<string, any> }> {
  const orderRef = db.collection("shopOrders").doc(shopOrderId);
  const orderSnap = await orderRef.get();
  if (!orderSnap.exists) {
    throw new HttpsError("not-found", "Shop order not found.");
  }
  const order = orderSnap.data()!;
  if (order.invoiceNumber) {
    const invSnap = await db.collection("shopInvoices").doc(shopOrderId).get();
    return {
      invoiceNumber: String(order.invoiceNumber),
      invoiceData: invSnap.exists ? invSnap.data()! : {},
    };
  }

  const invoiceNumber = await generateSequentialCode(db, "shopInvoiceSeq", "INV-SHP");
  const config = await loadShopConfig(db);

  const invoiceData = {
    id: shopOrderId,
    invoiceNumber,
    shopOrderId,
    orderNumber: order.orderNumber || shopOrderId,
    customerId: order.customerId,
    customerName: order.customerName || "",
    customerPhone: order.customerPhone || "",
    billingAddress: order.deliveryAddress || {},
    sellerLegalName: config.sellerLegalName,
    sellerGstin: config.sellerGstin,
    sellerAddress: config.sellerAddress,
    sellerState: config.sellerState,
    items: order.items || [],
    subtotal: Number(order.subtotal || 0),
    discountAmount: Number(order.discountAmount || 0),
    taxableAmount: Number(order.taxableAmount || 0),
    cgstAmount: Number(order.cgstAmount || 0),
    sgstAmount: Number(order.sgstAmount || 0),
    gstAmount: Number(order.gstAmount || 0),
    deliveryCharge: Number(order.deliveryCharge || 0),
    totalAmount: Number(order.totalAmount || 0),
    paymentStatus: order.paymentStatus || "PAID",
    razorpayPaymentId: order.razorpayPaymentId || "",
    issuedAt: new Date().toISOString(),
    createdAt: admin.firestore.FieldValue.serverTimestamp(),
  };

  await db.collection("shopInvoices").doc(shopOrderId).set(invoiceData, { merge: true });
  await orderRef.update({
    invoiceNumber,
    updatedAt: admin.firestore.FieldValue.serverTimestamp(),
  });

  return { invoiceNumber, invoiceData };
}

export async function finalizeShopOrderPaid(
  db: admin.firestore.Firestore,
  shopOrderId: string,
  razorpayOrderId: string,
  paymentId: string
): Promise<{ alreadyProcessed: boolean; invoiceNumber: string; totalAmount: number }> {
  const orderRef = db.collection("shopOrders").doc(shopOrderId);
  const orderSnap = await orderRef.get();
  if (!orderSnap.exists) {
    throw new HttpsError("not-found", `Shop order ${shopOrderId} not found.`);
  }
  const orderData = orderSnap.data()!;
  if (orderData.paymentStatus === "PAID") {
    return {
      alreadyProcessed: true,
      invoiceNumber: String(orderData.invoiceNumber || ""),
      totalAmount: Number(orderData.totalAmount || 0),
    };
  }

  const timeline = Array.isArray(orderData.timeline) ? [...orderData.timeline] : [];
  timeline.push({
    status: "PLACED",
    title: "Order Placed & Paid",
    note: `Verified payment ${paymentId}`,
    at: new Date().toISOString(),
  });

  await orderRef.update({
    status: "PLACED",
    paymentStatus: "PAID",
    razorpayOrderId,
    razorpayPaymentId: paymentId,
    timeline,
    updatedAt: admin.firestore.FieldValue.serverTimestamp(),
  });

  if (razorpayOrderId) {
    await db
      .collection("paymentOrders")
      .doc(razorpayOrderId)
      .set(
        {
          status: "PAID",
          paymentId,
          paidAt: admin.firestore.FieldValue.serverTimestamp(),
        },
        { merge: true }
      );
  }

  await db.collection("payments").doc(paymentId).set(
    {
      id: paymentId,
      orderId: razorpayOrderId,
      shopOrderId,
      customerId: orderData.customerId || "",
      amount: Number(orderData.totalAmount || 0),
      currency: "INR",
      method: "RAZORPAY_ONLINE",
      type: "SHOP_ORDER",
      status: "SUCCESS",
      signatureVerified: true,
      receivedAt: new Date().toISOString(),
      createdAt: admin.firestore.FieldValue.serverTimestamp(),
    },
    { merge: true }
  );

  // Clear customer's cart items once payment succeeds
  if (orderData.customerId) {
    await db
      .collection("carts")
      .doc(String(orderData.customerId))
      .set(
        {
          uid: String(orderData.customerId),
          items: [],
          couponCode: null,
          updatedAt: admin.firestore.FieldValue.serverTimestamp(),
        },
        { merge: true }
      );
  }

  const inv = await issueShopInvoiceInternal(db, shopOrderId);
  return {
    alreadyProcessed: false,
    invoiceNumber: inv.invoiceNumber,
    totalAmount: Number(orderData.totalAmount || 0),
  };
}

export const verifyShopPayment = onCall(
  { secrets: [paymentGatewaySecret] },
  async (request) => {
    if (!request.auth) {
      throw new HttpsError("unauthenticated", "User must be authenticated.");
    }
    const { shopOrderId, orderId, paymentId, signature } = (request.data || {}) as {
      shopOrderId?: string;
      orderId?: string;
      paymentId?: string;
      signature?: string;
    };

    if (!shopOrderId || !orderId || !paymentId || !signature) {
      throw new HttpsError(
        "invalid-argument",
        "shopOrderId, orderId, paymentId, and signature are required."
      );
    }

    const db = getAppFirestore();
    const orderSnap = await db.collection("shopOrders").doc(shopOrderId).get();
    if (!orderSnap.exists) {
      throw new HttpsError("not-found", "Shop order not found.");
    }
    const orderData = orderSnap.data()!;
    const isAdmin = await isAdminCaller(request.auth);
    if (orderData.customerId !== request.auth.uid && !isAdmin) {
      throw new HttpsError("permission-denied", "Unauthorized access to order.");
    }

    if (orderData.paymentStatus === "PAID") {
      return {
        verified: true,
        alreadyProcessed: true,
        shopOrderId,
        invoiceNumber: orderData.invoiceNumber || "",
      };
    }

    const secret = paymentGatewaySecret.value();
    if (!isSecretConfigured(secret)) {
      throw new HttpsError("failed-precondition", "Payment gateway secret is unconfigured on server.");
    }

    const expectedSig = crypto
      .createHmac("sha256", secret)
      .update(`${orderId}|${paymentId}`)
      .digest("hex");

    const expectedBuf = Buffer.from(expectedSig, "utf8");
    const actualBuf = Buffer.from(signature, "utf8");
    if (expectedBuf.length !== actualBuf.length || !crypto.timingSafeEqual(expectedBuf, actualBuf)) {
      throw new HttpsError("permission-denied", "Invalid Razorpay payment signature.");
    }

    if (orderData.razorpayOrderId && orderData.razorpayOrderId !== orderId) {
      throw new HttpsError("permission-denied", "Razorpay order mismatch.");
    }

    const result = await finalizeShopOrderPaid(db, shopOrderId, orderId, paymentId);
    return {
      verified: true,
      alreadyProcessed: result.alreadyProcessed,
      shopOrderId,
      paymentId,
      invoiceNumber: result.invoiceNumber,
      totalAmount: result.totalAmount,
    };
  }
);

export const cancelShopOrder = onCall(async (request) => {
  if (!request.auth) {
    throw new HttpsError("unauthenticated", "User must be authenticated.");
  }
  const { shopOrderId, reason } = (request.data || {}) as {
    shopOrderId?: string;
    reason?: string;
  };
  if (!shopOrderId) {
    throw new HttpsError("invalid-argument", "shopOrderId is required.");
  }

  const db = getAppFirestore();
  const isAdmin = await isAdminCaller(request.auth);
  const orderRef = db.collection("shopOrders").doc(shopOrderId);

  const outcome = await db.runTransaction(async (tx) => {
    const snap = await tx.get(orderRef);
    if (!snap.exists) {
      throw new HttpsError("not-found", "Order not found.");
    }
    const order = snap.data()!;
    if (order.customerId !== request.auth!.uid && !isAdmin) {
      throw new HttpsError("permission-denied", "Unauthorized to cancel this order.");
    }
    if (!canCancelOrderStatus(String(order.status || ""))) {
      throw new HttpsError(
        "failed-precondition",
        `Order in status '${order.status}' can no longer be cancelled.`
      );
    }

    const items = Array.isArray(order.items) ? order.items : [];
    const prodSnaps = await Promise.all(
      items.map((item: any) => tx.get(db.collection("products").doc(String(item.productId))))
    );

    for (let i = 0; i < prodSnaps.length; i++) {
      const pSnap = prodSnaps[i];
      const item = items[i];
      if (pSnap.exists) {
        const curStock = Number(pSnap.data()?.stockQty || 0);
        const qty = Number(item.quantity || 0);
        tx.update(pSnap.ref, {
          stockQty: curStock + qty,
          updatedAt: admin.firestore.FieldValue.serverTimestamp(),
        });
        const movId = `ssm_can_${Date.now()}_${i}_${crypto.randomInt(100, 999)}`;
        tx.set(db.collection("shopStockMovements").doc(movId), {
          id: movId,
          productId: String(item.productId),
          productCode: String(item.productCode || ""),
          shopOrderId,
          type: "ORDER_CANCEL_RESTORE",
          delta: qty,
          previousStock: curStock,
          newStock: curStock + qty,
          reason: `Order ${order.orderNumber} cancelled`,
          doneBy: request.auth!.uid,
          createdAt: admin.firestore.FieldValue.serverTimestamp(),
        });
      }
    }

    const timeline = Array.isArray(order.timeline) ? [...order.timeline] : [];
    timeline.push({
      status: "CANCELLED",
      title: "Order Cancelled",
      note: reason || "Cancelled before dispatch",
      at: new Date().toISOString(),
    });

    const nextPaymentStatus = order.paymentStatus === "PAID" ? "REFUNDED" : order.paymentStatus;
    tx.update(orderRef, {
      status: "CANCELLED",
      paymentStatus: nextPaymentStatus,
      cancellationReason: String(reason || "Cancelled by requester"),
      timeline,
      updatedAt: admin.firestore.FieldValue.serverTimestamp(),
    });

    return { orderNumber: order.orderNumber, paymentStatus: nextPaymentStatus };
  });

  return { success: true, shopOrderId, ...outcome };
});

export const updateShopOrderStatus = onCall({ cors: true }, async (request) => {
  if (!request.auth) {
    throw new HttpsError("unauthenticated", "Authentication required.");
  }
  const { shopOrderId, status, note } = (request.data || {}) as {
    shopOrderId?: string;
    status?: string;
    note?: string;
  };
  const validStatuses = ["PLACED", "CONFIRMED", "PACKED", "SHIPPED", "OUT_FOR_DELIVERY", "DELIVERED", "RETURNED", "CANCELLED"];
  if (!shopOrderId || !status || !validStatuses.includes(status)) {
    throw new HttpsError("invalid-argument", "Valid shopOrderId and status are required.");
  }

  const db = getAppFirestore();
  const orderRef = db.collection("shopOrders").doc(shopOrderId);
  const snap = await orderRef.get();
  if (!snap.exists) {
    throw new HttpsError("not-found", "Order not found.");
  }
  const order = snap.data()!;

  const isAdmin = await isAdminCaller(request.auth);
  let authorizedWorkshopPartner = false;
  if (!isAdmin) {
    const userSnap = await db.collection("users").doc(request.auth.uid).get();
    const userWsId = String(userSnap.data()?.workshopId || request.auth.token?.workshopId || "").trim();
    const orderSellerWs = String(order.sellerWorkshopId || "").trim();
    const items = Array.isArray(order.items) ? order.items : [];
    const hasWorkshopItem = Boolean(
      userWsId &&
        (orderSellerWs === userWsId ||
          items.some((item: any) => String(item?.workshopId || item?.sellerWorkshopId || "").trim() === userWsId))
    );
    if (hasWorkshopItem) {
      authorizedWorkshopPartner = true;
    }
  }
  if (!isAdmin && !authorizedWorkshopPartner) {
    throw new HttpsError("permission-denied", "Only admins or the order's workshop seller can update this order.");
  }

  const timeline = Array.isArray(order.timeline) ? [...order.timeline] : [];
  timeline.push({
    status,
    title: `Order ${status.charAt(0) + status.slice(1).toLowerCase().replace(/_/g, " ")}`,
    note: note || `Updated by ${isAdmin ? "Admin" : "Workshop"} ${request.auth.uid}`,
    at: new Date().toISOString(),
  });

  await orderRef.update({
    status,
    timeline,
    updatedAt: admin.firestore.FieldValue.serverTimestamp(),
  });

  return { success: true, shopOrderId, status };
});

export const generateShopInvoice = onCall(async (request) => {
  if (!request.auth) {
    throw new HttpsError("unauthenticated", "User must be authenticated.");
  }
  const { shopOrderId } = (request.data || {}) as { shopOrderId?: string };
  if (!shopOrderId) {
    throw new HttpsError("invalid-argument", "shopOrderId is required.");
  }

  const db = getAppFirestore();
  const orderSnap = await db.collection("shopOrders").doc(shopOrderId).get();
  if (!orderSnap.exists) {
    throw new HttpsError("not-found", "Shop order not found.");
  }
  const order = orderSnap.data()!;
  const isAdmin = await isAdminCaller(request.auth);
  if (order.customerId !== request.auth.uid && !isAdmin) {
    throw new HttpsError("permission-denied", "Unauthorized access to invoice.");
  }

  const inv = await issueShopInvoiceInternal(db, shopOrderId);
  return { success: true, ...inv };
});

/**
 * Ensures direct client-created Shop Orders (e.g. Flutter REST checkout) atomically
 * decrement product stockQty and record sellerWorkshopIds for multi-device Workshop sync.
 */
export const onShopOrderCreatedSync = onDocumentCreated(
  { document: "shopOrders/{orderId}", database: FIRESTORE_DATABASE_ID },
  async (event) => {
    const order = event.data?.data();
    if (!order) return;

    const db = getAppFirestore();
    const orderRef = event.data!.ref;
    const items = Array.isArray(order.items) ? order.items : [];
    if (items.length === 0) return;

    const sellerIds = new Set<string>();
    if (typeof order.sellerWorkshopId === "string" && order.sellerWorkshopId.trim()) {
      sellerIds.add(order.sellerWorkshopId.trim());
    }
    for (const item of items) {
      const ws = String(item?.workshopId || item?.sellerWorkshopId || "").trim();
      if (ws) sellerIds.add(ws);
    }

    if (order.stockAlreadyReserved === true) {
      if (sellerIds.size > 0 && !Array.isArray(order.sellerWorkshopIds)) {
        await orderRef.set(
          {
            sellerWorkshopIds: Array.from(sellerIds),
            ...(sellerIds.size === 1 && !order.sellerWorkshopId
              ? { sellerWorkshopId: Array.from(sellerIds)[0] }
              : {}),
          },
          { merge: true }
        );
      }
      return;
    }

    await db.runTransaction(async (tx) => {
      const freshSnap = await tx.get(orderRef);
      if (!freshSnap.exists) return;
      const freshOrder = freshSnap.data()!;
      if (freshOrder.stockAlreadyReserved === true) return;

      const prodSnaps = await Promise.all(
        items.map((item: any) =>
          item?.productId ? tx.get(db.collection("products").doc(String(item.productId))) : Promise.resolve(null)
        )
      );

      for (let i = 0; i < prodSnaps.length; i++) {
        const pSnap = prodSnaps[i];
        const item = items[i];
        if (!pSnap || !pSnap.exists) continue;
        const pData = pSnap.data()!;
        const ws = String(pData.workshopId || "").trim();
        if (ws) sellerIds.add(ws);

        const curStock = Number(pData.stockQty || 0);
        const qty = Number(item?.quantity || 0);
        if (qty > 0) {
          const nextStock = Math.max(0, curStock - qty);
          tx.update(pSnap.ref, {
            stockQty: nextStock,
            updatedAt: admin.firestore.FieldValue.serverTimestamp(),
          });
          const movId = `ssm_dir_${Date.now()}_${i}_${crypto.randomInt(100, 999)}`;
          tx.set(db.collection("shopStockMovements").doc(movId), {
            id: movId,
            productId: String(item.productId),
            productCode: String(item.productCode || pData.productCode || ""),
            shopOrderId: event.params.orderId,
            type: "ORDER_RESERVE",
            delta: -qty,
            previousStock: curStock,
            newStock: nextStock,
            reason: `Reserved for Order ${freshOrder.orderNumber || event.params.orderId}`,
            doneBy: String(freshOrder.customerId || "system"),
            createdAt: admin.firestore.FieldValue.serverTimestamp(),
          });
        }
      }

      const sellerList = Array.from(sellerIds);
      tx.set(
        orderRef,
        {
          stockAlreadyReserved: true,
          sellerWorkshopIds: sellerList,
          ...(sellerList.length > 0 && !freshOrder.sellerWorkshopId
            ? { sellerWorkshopId: sellerList[0] }
            : {}),
        },
        { merge: true }
      );
    });
  }
);
