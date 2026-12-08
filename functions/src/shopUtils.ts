export const ALLOWED_GST_RATES = [0, 5, 12, 18, 28] as const;
export const ALLOWED_PRODUCT_STATUSES = ["draft", "active", "inactive", "archived"] as const;
export type ProductStatus = (typeof ALLOWED_PRODUCT_STATUSES)[number];

export const CANCELLABLE_ORDER_STATUSES = [
  "PENDING_PAYMENT",
  "PLACED",
  "CONFIRMED",
  "PACKED",
] as const;

export interface ProductValidationInput {
  productCode?: string;
  name?: string;
  slug?: string;
  brand?: string;
  categoryId?: string;
  price?: number;
  mrp?: number;
  gstRate?: number;
  stockQty?: number;
  lowStockThreshold?: number;
  maxOrderQuantity?: number;
  status?: string;
  imageUrls?: string[];
}

export interface LineTaxCalculation {
  quantity: number;
  unitPrice: number;
  mrp: number;
  gstRate: number;
  priceIncludesGst: boolean;
  lineSubtotal: number;
  lineTaxableAmount: number;
  lineGstAmount: number;
  cgstAmount: number;
  sgstAmount: number;
  lineTotal: number;
}

export interface CouponInput {
  code?: string;
  discountType?: string; // "FIXED" | "PERCENT"
  discountValue?: number;
  discountPercent?: number;
  minOrderAmount?: number;
  maxDiscount?: number;
  isActive?: boolean;
  expiresAtMs?: number;
}

export interface ShopConfigInput {
  freeDeliveryThreshold: number;
  standardDeliveryCharge: number;
  expressDeliveryCharge: number;
}

export function round2(value: number): number {
  return Math.round((value + Number.EPSILON) * 100) / 100;
}

export function normalizeSku(code: string): string {
  return code.trim().toUpperCase().replace(/\s+/g, "-");
}

export function normalizeSlug(raw: string): string {
  return raw
    .trim()
    .toLowerCase()
    .replace(/[^a-z0-9\s-]/g, "")
    .replace(/\s+/g, "-")
    .replace(/-+/g, "-")
    .replace(/^-|-$/g, "");
}

export function calculateDiscountPercent(price: number, mrp: number): number {
  if (!Number.isFinite(price) || !Number.isFinite(mrp) || mrp <= 0 || mrp <= price) {
    return 0;
  }
  return Math.round(((mrp - price) / mrp) * 100);
}

export function validateProductInput(input: ProductValidationInput): string[] {
  const errors: string[] = [];
  if (!input.name || input.name.trim().length < 2) {
    errors.push("Product name must be at least 2 characters.");
  }
  if (!input.productCode || normalizeSku(input.productCode).length < 2) {
    errors.push("Product SKU/code is required.");
  }
  if (!input.brand || input.brand.trim().length < 1) {
    errors.push("Brand is required.");
  }
  if (!input.categoryId || input.categoryId.trim().length < 1) {
    errors.push("Category is required.");
  }
  if (typeof input.price !== "number" || !Number.isFinite(input.price) || input.price < 0) {
    errors.push("Price must be a valid non-negative number.");
  }
  if (typeof input.mrp !== "number" || !Number.isFinite(input.mrp) || input.mrp < 0) {
    errors.push("MRP must be a valid non-negative number.");
  }
  if (
    typeof input.price === "number" &&
    typeof input.mrp === "number" &&
    input.mrp < input.price
  ) {
    errors.push("MRP must be greater than or equal to selling price.");
  }
  if (
    typeof input.gstRate !== "number" ||
    !(ALLOWED_GST_RATES as readonly number[]).includes(input.gstRate)
  ) {
    errors.push("GST rate must be one of 0, 5, 12, 18, or 28.");
  }
  if (
    typeof input.stockQty !== "number" ||
    !Number.isInteger(input.stockQty) ||
    input.stockQty < 0
  ) {
    errors.push("Stock quantity must be a non-negative integer.");
  }
  if (
    input.lowStockThreshold !== undefined &&
    (!Number.isInteger(input.lowStockThreshold) || input.lowStockThreshold < 0)
  ) {
    errors.push("Low stock threshold must be a non-negative integer.");
  }
  if (
    input.maxOrderQuantity !== undefined &&
    (!Number.isInteger(input.maxOrderQuantity) || input.maxOrderQuantity < 1)
  ) {
    errors.push("Max order quantity must be at least 1.");
  }
  if (
    input.status !== undefined &&
    !(ALLOWED_PRODUCT_STATUSES as readonly string[]).includes(input.status)
  ) {
    errors.push("Status must be draft, active, inactive, or archived.");
  }
  if (Array.isArray(input.imageUrls) && input.imageUrls.length > 8) {
    errors.push("Maximum 8 product images allowed.");
  }
  return errors;
}

export function calculateLineGst(
  unitPrice: number,
  quantity: number,
  gstRate: number,
  priceIncludesGst: boolean,
  mrp: number = unitPrice
): LineTaxCalculation {
  const safeQty = Math.max(0, Math.floor(quantity));
  const safePrice = Math.max(0, unitPrice);
  const safeRate = Math.max(0, gstRate);
  const gross = round2(safePrice * safeQty);

  if (safeRate === 0) {
    return {
      quantity: safeQty,
      unitPrice: round2(safePrice),
      mrp: round2(Math.max(safePrice, mrp)),
      gstRate: safeRate,
      priceIncludesGst,
      lineSubtotal: gross,
      lineTaxableAmount: gross,
      lineGstAmount: 0,
      cgstAmount: 0,
      sgstAmount: 0,
      lineTotal: gross,
    };
  }

  let taxable: number;
  let gst: number;
  let total: number;

  if (priceIncludesGst) {
    total = gross;
    taxable = round2(gross / (1 + safeRate / 100));
    gst = round2(total - taxable);
  } else {
    taxable = gross;
    gst = round2((gross * safeRate) / 100);
    total = round2(taxable + gst);
  }

  const cgst = round2(gst / 2);
  const sgst = round2(gst - cgst);

  return {
    quantity: safeQty,
    unitPrice: round2(safePrice),
    mrp: round2(Math.max(safePrice, mrp)),
    gstRate: safeRate,
    priceIncludesGst,
    lineSubtotal: gross,
    lineTaxableAmount: taxable,
    lineGstAmount: gst,
    cgstAmount: cgst,
    sgstAmount: sgst,
    lineTotal: total,
  };
}

export function calculateCouponDiscount(
  subtotal: number,
  coupon: CouponInput | null | undefined,
  nowMs: number = Date.now()
): { valid: boolean; discountAmount: number; reason?: string } {
  if (!coupon || subtotal <= 0) {
    return { valid: false, discountAmount: 0, reason: "Invalid order or coupon." };
  }
  if (coupon.isActive === false) {
    return { valid: false, discountAmount: 0, reason: "Coupon is inactive." };
  }
  if (typeof coupon.expiresAtMs === "number" && coupon.expiresAtMs > 0 && nowMs > coupon.expiresAtMs) {
    return { valid: false, discountAmount: 0, reason: "Coupon has expired." };
  }
  const minOrder = Number(coupon.minOrderAmount || 0);
  if (subtotal < minOrder) {
    return {
      valid: false,
      discountAmount: 0,
      reason: `Minimum order value of ₹${minOrder} required for this coupon.`,
    };
  }

  let rawDiscount = 0;
  const dtype = (coupon.discountType || "").toUpperCase();
  const value = Number(coupon.discountValue || 0);
  const pct = Number(coupon.discountPercent || 0);

  if (dtype === "PERCENT" || (dtype === "" && pct > 0)) {
    const effectivePct = pct > 0 ? pct : value;
    rawDiscount = (subtotal * effectivePct) / 100;
  } else {
    rawDiscount = value;
  }

  const maxCap = Number(coupon.maxDiscount || 0);
  if (maxCap > 0 && rawDiscount > maxCap) {
    rawDiscount = maxCap;
  }
  const clamped = round2(Math.min(subtotal, Math.max(0, rawDiscount)));
  return { valid: clamped > 0, discountAmount: clamped };
}

export function calculateDeliveryCharge(
  orderAmountAfterDiscount: number,
  deliveryMethod: "STANDARD" | "EXPRESS",
  config: ShopConfigInput
): number {
  if (orderAmountAfterDiscount <= 0) return 0;
  if (deliveryMethod === "EXPRESS") {
    return round2(Math.max(0, config.expressDeliveryCharge));
  }
  if (orderAmountAfterDiscount >= config.freeDeliveryThreshold) {
    return 0;
  }
  return round2(Math.max(0, config.standardDeliveryCharge));
}

export function canCancelOrderStatus(status: string): boolean {
  return (CANCELLABLE_ORDER_STATUSES as readonly string[]).includes(status);
}
