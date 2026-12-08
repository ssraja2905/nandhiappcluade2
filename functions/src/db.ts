import * as admin from "firebase-admin";
import { Firestore, getFirestore } from "firebase-admin/firestore";

/**
 * Provisioned Firestore Enterprise database ID for Kenvira NandhiApp.
 * Shared across Cloud Functions, Kotlin Android, Flutter Android/iOS, and Security Rules.
 */
export const FIRESTORE_DATABASE_ID =
  process.env.FIRESTORE_DATABASE_ID?.trim() || "nandhiapp-prod-db";

let cachedDb: Firestore | null = null;

/**
 * Returns a memoized Firestore handle pointing to the provisioned Enterprise database.
 */
export function getAppFirestore(): Firestore {
  if (!cachedDb) {
    cachedDb = getFirestore(admin.app(), FIRESTORE_DATABASE_ID);
  }
  return cachedDb;
}
