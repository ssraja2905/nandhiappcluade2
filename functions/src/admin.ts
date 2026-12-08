import { onCall, HttpsError } from "firebase-functions/v2/https";
import { getAppFirestore } from "./db";
import { isAuthorizedAdmin } from "./auth";

/**
 * Server-side catalog seeding (Admin only).
 * Seeds default services and platform metadata into Firestore,
 * eliminating the need for client-side seeding in production.
 */
export const seedFirestoreCatalog = onCall({ cors: true }, async (request) => {
  const adminCheck = await isAuthorizedAdmin(request.auth);
  if (!adminCheck.ok) {
    throw new HttpsError("permission-denied", "Only administrators can run the seed script.");
  }

  const db = getAppFirestore();
  const batch = db.batch();

  const services = [
    {
      id: "srv_periodic_1",
      name: "Periodic Maintenance Service (PMS)",
      category: "PERIODIC_SERVICE",
      price: 1899,
      durationMinutes: 180,
      description: "Complete engine oil replacement, oil filter, air filter cleaning, 40-point vehicle check.",
      vehicleType: "FOUR_WHEELER",
      isPopular: true,
    },
    {
      id: "srv_wheel_align_1",
      name: "3D Wheel Alignment & Balancing",
      category: "WHEEL_CARE",
      price: 650,
      durationMinutes: 45,
      description: "Computerized 3D sensor wheel alignment, road-force balancing, steering geometry calibration.",
      vehicleType: "FOUR_WHEELER",
      isPopular: true,
    },
    {
      id: "srv_ac_1",
      name: "AC Deep Clean & Gas Recharge",
      category: "AC_REPAIR",
      price: 1499,
      durationMinutes: 90,
      description: "R134a refrigerant gas top-up, condenser coil foam washing, pollen cabin filter sanitization.",
      vehicleType: "FOUR_WHEELER",
      isPopular: false,
    },
    {
      id: "srv_foam_wash_1",
      name: "High-Pressure Snow Foam Wash",
      category: "CLEANING_DETAILING",
      price: 399,
      durationMinutes: 45,
      description: "Underbody wash, pH-neutral snow foam wash, interior vacuuming and dashboard shine.",
      vehicleType: "FOUR_WHEELER",
      isPopular: true,
    },
  ];

  services.forEach((srv) => {
    const ref = db.collection("services").doc(srv.id);
    batch.set(ref, srv, { merge: true });
  });

  await batch.commit();

  return { success: true, seededCount: services.length };
});
