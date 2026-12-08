import * as admin from "firebase-admin";
import { onCall, HttpsError } from "firebase-functions/v2/https";
import { isAuthorizedAdmin } from "./auth";
import { getAppFirestore } from "./db";

/**
 * Collections whose documents are owned by a customer and are fully erased with the account.
 * Each entry is [collection, field holding the owner's Firebase Auth UID].
 */
const OWNED_COLLECTIONS: ReadonlyArray<readonly [string, string]> = [
  ["vehicles", "userId"],
  ["vehicles", "customerId"],
  ["vehicles", "ownerId"],
  ["maintenanceReminders", "userId"],
  ["maintenanceReminders", "customerId"],
  ["notifications", "recipientUserId"],
  ["phone_mappings", "uid"],
  ["email_mappings", "uid"],
];

/**
 * Orders, bookings and invoices must be retained for tax / warranty records, so personal
 * identifiers on them are anonymised instead of deleting the business record.
 */
const RETAINED_COLLECTIONS: ReadonlyArray<readonly [string, string]> = [
  ["bookings", "customerId"],
  ["jobCards", "customerId"],
  ["invoices", "customerId"],
];

const PII_FIELDS_TO_CLEAR = [
  "customerPhone",
  "customerEmail",
  "customerAddress",
  "phone",
  "email",
] as const;

async function eraseOwnedDocuments(uid: string): Promise<void> {
  const db = getAppFirestore();
  for (const [collection, field] of OWNED_COLLECTIONS) {
    const snap = await db.collection(collection).where(field, "==", uid).get();
    for (const doc of snap.docs) {
      await db.recursiveDelete(doc.ref);
    }
  }
}

async function anonymiseRetainedRecords(uid: string): Promise<void> {
  const db = getAppFirestore();
  for (const [collection, field] of RETAINED_COLLECTIONS) {
    const snap = await db.collection(collection).where(field, "==", uid).get();
    for (const doc of snap.docs) {
      const data = doc.data();
      const update: Record<string, unknown> = {
        personalDataRemovedAt: admin.firestore.FieldValue.serverTimestamp(),
      };
      if (typeof data.customerName === "string") {
        update.customerName = "Deleted user";
      }
      for (const key of PII_FIELDS_TO_CLEAR) {
        if (key in data) {
          update[key] = admin.firestore.FieldValue.delete();
        }
      }
      await doc.ref.update(update);
    }
  }
}

async function closeOwnedWorkshops(uid: string): Promise<void> {
  const db = getAppFirestore();
  const snap = await db.collection("workshops").where("ownerUserId", "==", uid).get();
  for (const doc of snap.docs) {
    await doc.ref.update({
      isOpen: false,
      isVerified: false,
      accountClosedAt: admin.firestore.FieldValue.serverTimestamp(),
    });
  }
}

/**
 * Permanently deletes the calling user's account: Firebase Authentication user, profile,
 * devices, wallet, garage, reminders, notifications and sign-in mappings. Business records
 * (bookings, job cards, invoices) are anonymised and retained. Administrator accounts cannot
 * be self-deleted and must be closed by another administrator.
 *
 * Required by Google Play (Account Deletion policy) and Apple App Store Guideline 5.1.1(v).
 */
export const deleteMyAccount = onCall({ cors: true }, async (request) => {
  if (!request.auth) {
    throw new HttpsError("unauthenticated", "Please sign in again to delete your account.");
  }
  const uid = request.auth.uid;

  const adminStatus = await isAuthorizedAdmin(request.auth);
  if (adminStatus.ok) {
    throw new HttpsError(
      "failed-precondition",
      "Administrator accounts cannot be deleted from the app. Contact another administrator."
    );
  }

  const db = getAppFirestore();
  const userRef = db.collection("users").doc(uid);
  const userSnap = await userRef.get();
  const role = String(userSnap.data()?.role || "").toUpperCase();

  if (role === "WORKSHOP_PARTNER" || role === "WORKSHOP_STAFF") {
    await closeOwnedWorkshops(uid);
  }

  await anonymiseRetainedRecords(uid);
  await eraseOwnedDocuments(uid);
  await db.recursiveDelete(db.collection("wallets").doc(uid));
  await db.recursiveDelete(db.collection("userPreferences").doc(uid));
  await db.recursiveDelete(userRef);

  try {
    await admin.auth().deleteUser(uid);
  } catch (err) {
    const code = (err as { code?: string }).code;
    if (code !== "auth/user-not-found") {
      throw new HttpsError("internal", "Could not remove the sign-in account. Please try again.");
    }
  }

  return { success: true };
});
