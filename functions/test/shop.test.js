const { test } = require("node:test");
const assert = require("node:assert/strict");
const {
  round2,
  normalizeSku,
  normalizeSlug,
  calculateDiscountPercent,
  validateProductInput,
  calculateLineGst,
  calculateCouponDiscount,
  calculateDeliveryCharge,
  canCancelOrderStatus,
} = require("../lib/shopUtils");

test("normalizeSku and normalizeSlug clean formatting", () => {
  assert.equal(normalizeSku("  bos 10w40  "), "BOS-10W40");
  assert.equal(normalizeSlug(" Castrol Edge 5W-30! "), "castrol-edge-5w-30");
});

test("calculateDiscountPercent handles valid and zero/negative discounts", () => {
  assert.equal(calculateDiscountPercent(750, 1000), 25);
  assert.equal(calculateDiscountPercent(1000, 1000), 0);
  assert.equal(calculateDiscountPercent(1200, 1000), 0);
});

test("validateProductInput rejects invalid price, mrp < price, gst, and > 8 images", () => {
  const errors = validateProductInput({
    name: "A",
    productCode: "X",
    brand: "",
    categoryId: "",
    price: 500,
    mrp: 400,
    gstRate: 14,
    stockQty: -2,
    imageUrls: new Array(9).fill("https://example.com/a.jpg"),
  });
  assert.ok(errors.some((e) => e.includes("name")));
  assert.ok(errors.some((e) => e.includes("MRP must be greater than or equal")));
  assert.ok(errors.some((e) => e.includes("GST rate")));
  assert.ok(errors.some((e) => e.includes("Stock quantity")));
  assert.ok(errors.some((e) => e.includes("Maximum 8 product images")));

  const ok = validateProductInput({
    name: "Castrol Power1 10W40",
    productCode: "CAS-10W40",
    brand: "Castrol",
    categoryId: "pcat_oil",
    price: 680,
    mrp: 850,
    gstRate: 18,
    stockQty: 25,
    status: "active",
  });
  assert.deepEqual(ok, []);
});

test("calculateLineGst splits inclusive and exclusive 18% GST into CGST and SGST accurately", () => {
  const inclusive = calculateLineGst(1180, 2, 18, true, 1400);
  assert.equal(inclusive.lineTotal, 2360);
  assert.equal(inclusive.lineTaxableAmount, 2000);
  assert.equal(inclusive.lineGstAmount, 360);
  assert.equal(inclusive.cgstAmount, 180);
  assert.equal(inclusive.sgstAmount, 180);

  const exclusive = calculateLineGst(1000, 1, 18, false, 1200);
  assert.equal(exclusive.lineTaxableAmount, 1000);
  assert.equal(exclusive.lineGstAmount, 180);
  assert.equal(exclusive.cgstAmount, 90);
  assert.equal(exclusive.sgstAmount, 90);
  assert.equal(exclusive.lineTotal, 1180);
});

test("calculateCouponDiscount respects percentage caps, min order, and expiration", () => {
  const validPct = calculateCouponDiscount(2000, {
    code: "AUTO20",
    discountType: "PERCENT",
    discountValue: 20,
    maxDiscount: 250,
    minOrderAmount: 1000,
    isActive: true,
  });
  assert.equal(validPct.valid, true);
  assert.equal(validPct.discountAmount, 250);

  const lowSubtotal = calculateCouponDiscount(500, {
    code: "AUTO20",
    discountType: "FIXED",
    discountValue: 100,
    minOrderAmount: 1000,
    isActive: true,
  });
  assert.equal(lowSubtotal.valid, false);
  assert.equal(lowSubtotal.discountAmount, 0);

  const expired = calculateCouponDiscount(2000, {
    code: "OLD",
    discountType: "FIXED",
    discountValue: 100,
    expiresAtMs: 1000,
    isActive: true,
  }, 5000);
  assert.equal(expired.valid, false);
});

test("calculateDeliveryCharge applies free delivery threshold and express override", () => {
  const cfg = {
    freeDeliveryThreshold: 999,
    standardDeliveryCharge: 49,
    expressDeliveryCharge: 129,
  };
  assert.equal(calculateDeliveryCharge(800, "STANDARD", cfg), 49);
  assert.equal(calculateDeliveryCharge(999, "STANDARD", cfg), 0);
  assert.equal(calculateDeliveryCharge(2500, "EXPRESS", cfg), 129);
  assert.equal(round2(calculateDeliveryCharge(0, "STANDARD", cfg)), 0);
});

test("canCancelOrderStatus permits cancellation only before SHIPPED", () => {
  assert.equal(canCancelOrderStatus("PENDING_PAYMENT"), true);
  assert.equal(canCancelOrderStatus("PLACED"), true);
  assert.equal(canCancelOrderStatus("CONFIRMED"), true);
  assert.equal(canCancelOrderStatus("PACKED"), true);
  assert.equal(canCancelOrderStatus("SHIPPED"), false);
  assert.equal(canCancelOrderStatus("DELIVERED"), false);
  assert.equal(canCancelOrderStatus("CANCELLED"), false);
});
