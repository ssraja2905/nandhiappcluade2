#!/usr/bin/env node
/**
 * Creates the Google Play / App Store REVIEW demo accounts in the LIVE Firebase project:
 *   - 1 demo customer (email + password)
 *   - 1 demo workshop partner (email + password) with an approved test workshop and services
 *
 * Run it yourself (it uses YOUR Google credentials; nothing is sent anywhere else):
 *   cd functions && npm ci
 *   gcloud auth application-default login          # or: export GOOGLE_APPLICATION_CREDENTIALS=/path/key.json
 *   DEMO_PASSWORD='Choose-A-Strong-Passw0rd!' node scripts/seed-demo-accounts.js
 *
 * Safe to re-run: existing users/docs are updated, not duplicated.
 */
const admin = require("firebase-admin");
const { getFirestore, FieldValue } = require("firebase-admin/firestore");

const PROJECT_ID = process.env.GCLOUD_PROJECT || "kenvira-nandhiapp";
const DATABASE_ID = process.env.FIRESTORE_DATABASE_ID || "nandhiapp-prod-db";
const PASSWORD = process.env.DEMO_PASSWORD;
const CUSTOMER_EMAIL = process.env.DEMO_CUSTOMER_EMAIL || "demo.customer@nandhiapp.co.in";
const PARTNER_EMAIL = process.env.DEMO_PARTNER_EMAIL || "demo.partner@nandhiapp.co.in";
const WORKSHOP_ID = "ws_demo_review";

if (!PASSWORD || PASSWORD.length < 10) {
  console.error("Set DEMO_PASSWORD (at least 10 characters) before running this script.");
  process.exit(1);
}

admin.initializeApp({ projectId: PROJECT_ID });
const db = getFirestore(admin.app(), DATABASE_ID);

function geohash(lat, lon, precision = 7) {
  const base32 = "0123456789bcdefghjkmnpqrstuvwxyz";
  let idx = 0, bit = 0, even = true, hash = "";
  let latR = [-90, 90], lonR = [-180, 180];
  while (hash.length < precision) {
    const r = even ? lonR : latR;
    const v = even ? lon : lat;
    const mid = (r[0] + r[1]) / 2;
    if (v > mid) { idx = idx * 2 + 1; r[0] = mid; } else { idx = idx * 2; r[1] = mid; }
    even = !even;
    if (++bit === 5) { hash += base32[idx]; bit = 0; idx = 0; }
  }
  return hash;
}

async function ensureUser(email, displayName) {
  try {
    const u = await admin.auth().getUserByEmail(email);
    await admin.auth().updateUser(u.uid, { password: PASSWORD, displayName, emailVerified: true });
    return u.uid;
  } catch (err) {
    if (err.code !== "auth/user-not-found") throw err;
    const u = await admin.auth().createUser({ email, password: PASSWORD, displayName, emailVerified: true });
    return u.uid;
  }
}

async function main() {
  // ---- Demo customer
  const customerUid = await ensureUser(CUSTOMER_EMAIL, "Demo Customer");
  await admin.auth().setCustomUserClaims(customerUid, { role: "customer" });
  await db.collection("users").doc(customerUid).set({
    uid: customerUid,
    name: "Demo Customer",
    email: CUSTOMER_EMAIL,
    role: "CUSTOMER",
    createdAt: FieldValue.serverTimestamp(),
    updatedAt: FieldValue.serverTimestamp(),
  }, { merge: true });

  // ---- Demo partner + approved test workshop
  const partnerUid = await ensureUser(PARTNER_EMAIL, "Demo Workshop Partner");
  await admin.auth().setCustomUserClaims(partnerUid, { role: "partner", workshopId: WORKSHOP_ID, partnerApproved: true });

  const lat = 11.0247, lon = 77.0114;
  const service = (id, categoryId, name, description, durationMinutes, standardPrice, offerPrice) => ({
    id, categoryId, name, description, durationMinutes, standardPrice, offerPrice,
    isAvailable: true, approvalStatus: "APPROVED", rejectionReason: null, isDeleted: false,
  });
  const services = [
    service("svc_demo_wash", "cat_wash", "Foam Wash & Interior Vacuum", "Exterior foam wash with interior vacuum cleaning.", 60, 499, 399),
    service("svc_demo_service", "cat_service", "Periodic Service (Oil + Filter)", "Engine oil, oil filter and 40-point inspection.", 120, 2499, null),
    service("svc_demo_align", "cat_align", "Wheel Alignment & Balancing", "Computerised alignment and balancing.", 90, 899, 799),
    service("svc_demo_ac", "cat_ac", "AC Check & Gas Top-up", "Cooling check with refrigerant top-up.", 75, 1499, null),
  ];
  await db.collection("workshops").doc(WORKSHOP_ID).set({
    id: WORKSHOP_ID,
    name: "Demo Auto Care (Test Workshop)",
    ownerName: "Demo Workshop Partner",
    ownerUserId: partnerUid,
    phone: "",
    email: PARTNER_EMAIL,
    address: "Test address, Avinashi Road",
    locality: "Peelamedu",
    city: "Coimbatore",
    state: "Tamil Nadu",
    pincode: "641004",
    latitude: lat,
    longitude: lon,
    geohash: geohash(lat, lon),
    distanceKm: 0,
    rating: 0,
    reviewCount: 0,
    startingPrice: 399,
    isVerified: true,
    isOpen: true,
    isActive: true,
    openingHours: "09:00 AM - 07:00 PM",
    weeklyHolidays: "Sunday",
    about: "Test workshop created for Google Play and App Store review.",
    amenities: ["Waiting lounge", "Wi-Fi"],
    categories: ["cat_wash", "cat_service", "cat_align", "cat_ac"],
    services,
    offers: [],
    approvalStatus: "APPROVED",
    isGstVerified: false,
    isGstUnregistered: true,
    gstNumber: "",
    unsettledEarnings: 0,
    isDoorstepAvailable: false,
    registrationDate: new Date().toISOString().slice(0, 10),
    createdAt: FieldValue.serverTimestamp(),
    updatedAt: FieldValue.serverTimestamp(),
  }, { merge: true });

  await db.collection("users").doc(partnerUid).set({
    uid: partnerUid,
    name: "Demo Workshop Partner",
    email: PARTNER_EMAIL,
    role: "WORKSHOP_PARTNER",
    workshopId: WORKSHOP_ID,
    workshopName: "Demo Auto Care (Test Workshop)",
    partnerApproved: true,
    createdAt: FieldValue.serverTimestamp(),
    updatedAt: FieldValue.serverTimestamp(),
  }, { merge: true });

  console.log("\nDemo accounts are ready in project", PROJECT_ID, "/ database", DATABASE_ID);
  console.log("  Customer :", CUSTOMER_EMAIL);
  console.log("  Partner  :", PARTNER_EMAIL);
  console.log("  Password : (the DEMO_PASSWORD you provided)");
  console.log("  Workshop :", WORKSHOP_ID, "(approved, 4 services)");
  console.log("\nPaste these credentials into App Store Connect 'Notes' and Play Console 'App access'.");
}

main().then(() => process.exit(0)).catch((err) => {
  console.error("Seeding failed:", err.message || err);
  process.exit(1);
});
