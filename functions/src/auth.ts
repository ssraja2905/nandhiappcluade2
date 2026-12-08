import * as admin from "firebase-admin";
import * as crypto from "crypto";
import { onDocumentCreated, onDocumentUpdated } from "firebase-functions/v2/firestore";
import { onCall, HttpsError } from "firebase-functions/v2/https";
import { smsGatewayKey } from "./config";
import { FIRESTORE_DATABASE_ID, getAppFirestore } from "./db";
import { sendUserPush } from "./notifications";

export interface CustomClaims {
  role: "customer" | "partner" | "admin";
  workshopId?: string;
  partnerApproved?: boolean;
}

export const ROOT_ADMIN_EMAILS = [
  "ssraja2905@gmail.com",
  "nandhiapp@gmail.com",
  "support@nandhiapp.com",
] as const;

export function isRootAdminEmail(email?: string | null): boolean {
  const normalized = String(email || "").trim().toLowerCase();
  return (ROOT_ADMIN_EMAILS as readonly string[]).includes(normalized);
}

/**
 * Checks whether caller is any authorized platform Administrator (root owner/support email,
 * admin custom claim, or active record in `admin_accounts` / `users`).
 */
export async function isAuthorizedAdmin(
  contextAuth: { uid: string; token?: Record<string, unknown> } | undefined
): Promise<{ ok: boolean; isRoot: boolean; email: string }> {
  if (!contextAuth) {
    return { ok: false, isRoot: false, email: "" };
  }

  let email = String(contextAuth.token?.email || "").trim().toLowerCase();
  if (!email) {
    try {
      const authUser = await admin.auth().getUser(contextAuth.uid);
      email = String(authUser.email || "").trim().toLowerCase();
    } catch (_) {}
  }

  const isRoot = isRootAdminEmail(email);
  if (isRoot) {
    return { ok: true, isRoot: true, email };
  }

  const db = getAppFirestore();
  try {
    const adminAccSnap = await db.collection("admin_accounts").doc(contextAuth.uid).get();
    if (adminAccSnap.exists) {
      const d = adminAccSnap.data() || {};
      if (d.isActive !== false) {
        return { ok: true, isRoot: Boolean(d.isRootAdmin), email };
      }
      return { ok: false, isRoot: false, email };
    }
  } catch (_) {}

  const tokenRole = String(contextAuth.token?.role || "").toLowerCase();
  if (tokenRole === "admin") {
    return { ok: true, isRoot: false, email };
  }

  try {
    const userSnap = await db.collection("users").doc(contextAuth.uid).get();
    const docRole = String(userSnap.data()?.role || "").trim().toUpperCase();
    if (docRole === "ADMIN") {
      return { ok: true, isRoot: false, email };
    }
  } catch (_) {}

  return { ok: false, isRoot: false, email };
}

async function assertAdmin(
  contextAuth: { uid: string; token?: Record<string, unknown> } | undefined
): Promise<{ uid: string; isRoot: boolean; email: string }> {
  if (!contextAuth) {
    throw new HttpsError("unauthenticated", "Authentication required.");
  }
  const status = await isAuthorizedAdmin(contextAuth);
  if (!status.ok) {
    throw new HttpsError("permission-denied", "Only administrators can perform this action.");
  }
  return { uid: contextAuth.uid, ...status };
}

/**
 * Assigns or updates a user's role and custom claims.
 * Strictly callable by Admin only.
 */
export const setUserRole = onCall({ cors: true }, async (request) => {
  await assertAdmin(request.auth);

  const { targetUid, role, workshopId } = request.data as {
    targetUid: string;
    role: "customer" | "partner" | "admin";
    workshopId?: string;
  };

  if (!targetUid || !role) {
    throw new HttpsError("invalid-argument", "targetUid and role are mandatory.");
  }

  const claims: CustomClaims = {
    role,
    ...(workshopId ? { workshopId } : {}),
    partnerApproved: role === "partner",
  };

  await admin.auth().setCustomUserClaims(targetUid, claims);

  // Sync to users/{targetUid} document
  await getAppFirestore().collection("users").doc(targetUid).set(
    {
      role,
      ...(workshopId ? { workshopId } : {}),
      updatedAt: admin.firestore.FieldValue.serverTimestamp(),
    },
    { merge: true }
  );

  return { success: true, targetUid, claims };
});

/**
 * Approves a pending workshop application.
 * Sets the workshop status to 'APPROVED', finds the owner UID, and grants { role: 'partner', workshopId }.
 * Strictly callable by Admin only.
 */
export const approveWorkshop = onCall({ cors: true }, async (request) => {
  await assertAdmin(request.auth);

  const { workshopId } = request.data as { workshopId: string };
  if (!workshopId) {
    throw new HttpsError("invalid-argument", "workshopId is required.");
  }

  const db = getAppFirestore();
  const wsDocRef = db.collection("workshops").doc(workshopId);
  const wsDoc = await wsDocRef.get();

  if (!wsDoc.exists) {
    throw new HttpsError("not-found", `Workshop ${workshopId} not found.`);
  }

  const wsData = wsDoc.data() || {};
  const ownerUid = wsData.ownerUserId || wsData.ownerUid || wsDoc.id;

  // 1. Update workshop document status
  await wsDocRef.update({
    status: "APPROVED",
    approvalStatus: "APPROVED",
    isVerified: true,
    isActive: true,
    approvedAt: admin.firestore.FieldValue.serverTimestamp(),
    approvedBy: request.auth?.uid,
    updatedAt: admin.firestore.FieldValue.serverTimestamp(),
  });

  // 2. Set custom claims for the workshop owner
  if (ownerUid) {
    const claims: CustomClaims = {
      role: "partner",
      workshopId: workshopId,
      partnerApproved: true,
    };
    try {
      await admin.auth().setCustomUserClaims(ownerUid, claims);
      await db.collection("users").doc(ownerUid).set(
        {
          role: "partner",
          workshopId: workshopId,
          partnerApproved: true,
          updatedAt: admin.firestore.FieldValue.serverTimestamp(),
        },
        { merge: true }
      );
    } catch (e) {
      console.warn(`Could not set custom claims for owner ${ownerUid}:`, e);
    }
  }

  return { success: true, workshopId, ownerUid, status: "APPROVED" };
});

/**
 * Server-side Phone OTP dispatcher using Cloud Secret Manager SMS key.
 * Can be used as a backend OTP gateway for Indian mobile numbers (+91).
 */
export const sendOtp = onCall({ secrets: [smsGatewayKey] }, async (request) => {
  const { phone } = request.data as { phone: string };
  if (!phone || phone.length < 10) {
    throw new HttpsError("invalid-argument", "Valid Indian mobile number is required.");
  }

  const cleanPhone = phone.replace(/\D/g, "").slice(-10);
  const otpCode = crypto.randomInt(100000, 1000000).toString();
  const expiresAt = Date.now() + 5 * 60 * 1000; // 5 minutes

  await getAppFirestore().collection("phoneOtps").doc(cleanPhone).set({
    phone: cleanPhone,
    otpCode: otpCode,
    expiresAt: expiresAt,
    attempts: 0,
    createdAt: admin.firestore.FieldValue.serverTimestamp(),
  });

  // Customer phone login uses Firebase Phone Authentication (SMS delivered by Firebase).
  // This callable only stores a short-lived code; the code itself is never written to logs.
  console.log(`[SMS OTP DISPATCH] OTP issued for +91-${cleanPhone.slice(0, 2)}******${cleanPhone.slice(-2)}`);

  return { success: true, message: `OTP sent to +91-${cleanPhone}` };
});

/**
 * Server-side Phone OTP verifier.
 */
export const verifyOtp = onCall(async (request) => {
  const { phone, otp } = request.data as { phone: string; otp: string };
  if (!phone || !otp) {
    throw new HttpsError("invalid-argument", "Phone and OTP are required.");
  }

  const cleanPhone = phone.replace(/\D/g, "").slice(-10);
  const otpDocRef = getAppFirestore().collection("phoneOtps").doc(cleanPhone);
  const otpDoc = await otpDocRef.get();

  if (!otpDoc.exists) {
    throw new HttpsError("not-found", "No OTP requested for this phone number.");
  }

  const data = otpDoc.data()!;
  if (Date.now() > data.expiresAt) {
    await otpDocRef.delete();
    throw new HttpsError("deadline-exceeded", "OTP has expired. Please request a new one.");
  }

  const currentAttempts = data.attempts || 0;
  if (currentAttempts >= 5) {
    await otpDocRef.delete();
    throw new HttpsError("resource-exhausted", "Too many failed attempts. Please request a new OTP.");
  }

  if (data.otpCode !== otp.trim()) {
    const nextAttempts = currentAttempts + 1;
    if (nextAttempts >= 5) {
      await otpDocRef.delete();
      throw new HttpsError("resource-exhausted", "Too many failed attempts. Please request a new OTP.");
    }
    await otpDocRef.update({ attempts: nextAttempts });
    throw new HttpsError("invalid-argument", `Invalid OTP entered. ${5 - nextAttempts} attempts remaining.`);
  }

  await otpDocRef.delete();

  return { success: true, verified: true, phone: cleanPhone };
});

export interface NormalizedPhone {
  e164: string;
  digits10: string;
  variants: string[];
}

export interface UnifiedCandidate {
  uid: string;
  email?: string | null;
  displayName?: string | null;
  hasRealProfile?: boolean;
  createdAtMs?: number;
}

/**
 * Normalizes any phone string into canonical E.164 (`+91...`) and lookup variants.
 */
export function normalizePhoneVariants(rawPhone: string): NormalizedPhone {
  const trimmed = String(rawPhone || "").trim();
  const digits = trimmed.replace(/\D/g, "");
  if (!digits) {
    return { e164: "", digits10: "", variants: [] };
  }
  const digits10 = digits.length >= 10 ? digits.slice(-10) : digits;
  const e164 =
    trimmed.startsWith("+") && digits.length > 10 && !digits.startsWith("91")
      ? `+${digits}`
      : digits10.length === 10
        ? `+91${digits10}`
        : `+${digits}`;

  const set = new Set<string>([e164, digits10, `91${digits10}`, `+${digits}`, trimmed].filter(Boolean));
  return {
    e164,
    digits10,
    variants: Array.from(set),
  };
}

function isSyntheticPhoneEmail(email?: string | null): boolean {
  const lower = String(email || "").trim().toLowerCase();
  if (!lower) return true;
  return lower.endsWith("@nandhiapp.co.in") || lower.endsWith("@phone.nandhiapp.co.in");
}

/**
 * Picks the canonical primary UID when both an Email/Password (or Google) account
 * and a Phone OTP account share the same phone number.
 */
export function selectPrimaryUid(candidates: UnifiedCandidate[], fallbackUid: string): string {
  if (!candidates.length) return fallbackUid;
  const sorted = [...candidates].sort((a, b) => {
    const aRealEmail = !isSyntheticPhoneEmail(a.email);
    const bRealEmail = !isSyntheticPhoneEmail(b.email);
    if (aRealEmail !== bRealEmail) return aRealEmail ? -1 : 1;

    const aAnyEmail = Boolean(a.email && a.email.trim());
    const bAnyEmail = Boolean(b.email && b.email.trim());
    if (aAnyEmail !== bAnyEmail) return aAnyEmail ? -1 : 1;

    const aProfile = Boolean(a.hasRealProfile);
    const bProfile = Boolean(b.hasRealProfile);
    if (aProfile !== bProfile) return aProfile ? -1 : 1;

    const aTime = a.createdAtMs ?? Number.MAX_SAFE_INTEGER;
    const bTime = b.createdAtMs ?? Number.MAX_SAFE_INTEGER;
    return aTime - bTime;
  });
  return sorted[0]?.uid || fallbackUid;
}

async function migrateOwnedRecords(db: FirebaseFirestore.Firestore, fromUid: string, toUid: string): Promise<void> {
  if (!fromUid || !toUid || fromUid === toUid) return;
  const collectionsToMigrate: Array<{ col: string; field: string }> = [
    { col: "bookings", field: "customerId" },
    { col: "shopOrders", field: "customerId" },
    { col: "vehicles", field: "userId" },
    { col: "maintenanceReminders", field: "userId" },
  ];

  for (const { col, field } of collectionsToMigrate) {
    try {
      const snap = await db.collection(col).where(field, "==", fromUid).limit(50).get();
      if (snap.empty) continue;
      const batch = db.batch();
      for (const doc of snap.docs) {
        batch.set(doc.ref, { [field]: toUid, updatedAt: admin.firestore.FieldValue.serverTimestamp() }, { merge: true });
      }
      await batch.commit();
    } catch (e) {
      console.warn(`migrateOwnedRecords(${col}) skipped:`, e);
    }
  }
}

async function cleanupDuplicatePhoneAccount(
  db: FirebaseFirestore.Firestore,
  duplicateUid: string,
  primaryUid: string,
  e164: string
): Promise<void> {
  if (!duplicateUid || !primaryUid || duplicateUid === primaryUid) return;
  await migrateOwnedRecords(db, duplicateUid, primaryUid);

  try {
    const dupUser = await admin.auth().getUser(duplicateUid);
    const onlyPhone =
      isSyntheticPhoneEmail(dupUser.email) &&
      dupUser.providerData.every((p) => p.providerId === "phone");
    if (onlyPhone) {
      await admin.auth().deleteUser(duplicateUid);
    } else if (dupUser.phoneNumber === e164) {
      await admin.auth().updateUser(duplicateUid, { phoneNumber: null });
    }
  } catch (e) {
    console.warn(`cleanupDuplicatePhoneAccount auth cleanup warning for ${duplicateUid}:`, e);
  }

  try {
    const dupDoc = await db.collection("users").doc(duplicateUid).get();
    if (dupDoc.exists) {
      const data = dupDoc.data() || {};
      const dupName = String(data.name || "").trim();
      const dupEmail = String(data.email || "").trim();
      if (!dupEmail || dupName.startsWith("User ")) {
        await dupDoc.ref.delete();
      } else {
        await dupDoc.ref.set(
          { mergedIntoUid: primaryUid, updatedAt: admin.firestore.FieldValue.serverTimestamp() },
          { merge: true }
        );
      }
    }
  } catch (e) {
    console.warn(`cleanupDuplicatePhoneAccount doc cleanup warning for ${duplicateUid}:`, e);
  }
}

/**
 * Resolves a verified Phone OTP session into the user's unified Email+Phone Firebase UID
 * when the phone matches an existing account, merges/cleans up any newly created phone-only
 * duplicate UID, attaches the phone number on Firebase Auth, and returns a custom token.
 */
export const resolveUnifiedPhoneSession = onCall({ cors: true }, async (request) => {
  if (!request.auth) {
    throw new HttpsError("unauthenticated", "Authentication required.");
  }

  const db = getAppFirestore();
  const callerUid = request.auth.uid;
  const reqBody = (request.data || {}) as { phone?: string; role?: string; targetRole?: string };
  const requestedRole = normalizeAccountRole(reqBody.role || reqBody.targetRole);
  const requestedPhone = String(reqBody.phone || "").trim();
  const tokenPhone = String((request.auth.token as Record<string, unknown>)?.phone_number || "").trim();
  const norm = normalizePhoneVariants(tokenPhone || requestedPhone);

  if (!norm.e164) {
    const docSnap = await db.collection("users").doc(callerUid).get();
    return {
      primaryUid: callerUid,
      unified: false,
      customToken: null,
      profile: docSnap.exists ? docSnap.data() : { uid: callerUid },
    };
  }

  const candidateIds = new Set<string>([callerUid]);

  try {
    const authByPhone = await admin.auth().getUserByPhoneNumber(norm.e164);
    if (authByPhone?.uid) candidateIds.add(authByPhone.uid);
  } catch (_) {}

  try {
    const mapDocs = await Promise.all([
      db.collection("phone_mappings").doc(norm.e164).get(),
      db.collection("phone_mappings").doc(norm.digits10).get(),
    ]);
    for (const m of mapDocs) {
      const mUid = String(m.data()?.uid || "").trim();
      if (mUid) candidateIds.add(mUid);
    }
  } catch (_) {}

  try {
    if (norm.variants.length > 0) {
      const userSnap = await db
        .collection("users")
        .where("phone", "in", norm.variants.slice(0, 10))
        .limit(10)
        .get();
      for (const doc of userSnap.docs) {
        candidateIds.add(doc.id);
      }
    }
  } catch (_) {}

  const candidates: UnifiedCandidate[] = [];
  const docDataByUid = new Map<string, FirebaseFirestore.DocumentData>();
  const authByUid = new Map<string, admin.auth.UserRecord>();

  for (const uid of candidateIds) {
    let authUser: admin.auth.UserRecord | null = null;
    try {
      authUser = await admin.auth().getUser(uid);
      authByUid.set(uid, authUser);
    } catch (_) {
      continue;
    }

    let docData: FirebaseFirestore.DocumentData = {};
    try {
      const snap = await db.collection("users").doc(uid).get();
      if (snap.exists) {
        docData = snap.data() || {};
        docDataByUid.set(uid, docData);
      }
    } catch (_) {}

    const resolvedEmail = authUser.email || (typeof docData.email === "string" ? docData.email : null);
    const resolvedName = String(docData.name || authUser.displayName || "").trim();
    const hasRealProfile = Boolean(resolvedName && !resolvedName.startsWith("User "));
    const createdAtMs = authUser.metadata?.creationTime
      ? Date.parse(authUser.metadata.creationTime)
      : Number.MAX_SAFE_INTEGER;

    candidates.push({
      uid,
      email: resolvedEmail,
      displayName: resolvedName || null,
      hasRealProfile,
      createdAtMs: Number.isFinite(createdAtMs) ? createdAtMs : Number.MAX_SAFE_INTEGER,
    });
  }

  const primaryUid = selectPrimaryUid(candidates, callerUid);
  const unified = primaryUid !== callerUid;

  if (unified) {
    await cleanupDuplicatePhoneAccount(db, callerUid, primaryUid, norm.e164);
  }

  let primaryAuth = authByUid.get(primaryUid);
  try {
    if (!primaryAuth || primaryAuth.phoneNumber !== norm.e164) {
      primaryAuth = await admin.auth().updateUser(primaryUid, { phoneNumber: norm.e164 });
    }
  } catch (e) {
    console.warn(`Unable to attach ${norm.e164} to primaryUid ${primaryUid}:`, e);
  }

  const existingProfile = docDataByUid.get(primaryUid) || {};
  const callerProfile = docDataByUid.get(callerUid) || {};
  let existingRole =
    normalizeAccountRole(existingProfile.role) ||
    normalizeAccountRole(primaryAuth?.customClaims?.role) ||
    normalizeAccountRole(callerProfile.role);

  let staffEmployeeDoc: { id: string; data: FirebaseFirestore.DocumentData } | null = null;
  if (requestedRole === "WORKSHOP_PARTNER" && (!existingRole || existingRole === "WORKSHOP_STAFF")) {
    const empSnapByE164 = await db.collection("workshopEmployees").where("phone", "==", norm.e164).limit(3).get();
    const empSnapByDigits = empSnapByE164.empty
      ? await db.collection("workshopEmployees").where("phone", "==", norm.digits10).limit(3).get()
      : empSnapByE164;
    const activeEmp = empSnapByDigits.docs.find((d) => d.data()?.isActive !== false);
    if (activeEmp) {
      staffEmployeeDoc = { id: activeEmp.id, data: activeEmp.data() || {} };
      if (!existingRole) existingRole = "WORKSHOP_STAFF";
    }
  }

  if (requestedRole === "WORKSHOP_PARTNER" && existingRole === "CUSTOMER") {
    throw new HttpsError(
      "permission-denied",
      "This mobile number is already registered as a Customer account. One account cannot be used for both Customer and Workshop Partner logins."
    );
  }
  if (requestedRole === "CUSTOMER" && (existingRole === "WORKSHOP_PARTNER" || existingRole === "WORKSHOP_STAFF")) {
    throw new HttpsError(
      "permission-denied",
      "This mobile number is already registered as a Workshop Partner/Staff account. One account cannot be used for both Workshop and Customer logins."
    );
  }
  if (
    requestedRole === "WORKSHOP_PARTNER" &&
    existingRole !== "WORKSHOP_PARTNER" &&
    existingRole !== "WORKSHOP_STAFF" &&
    existingRole !== "ADMIN"
  ) {
    throw new HttpsError(
      "permission-denied",
      "No Admin-approved Workshop Partner or Staff account is linked to this mobile number. Please submit a Workshop Partner registration or ask your Workshop Owner to add you in HRMS."
    );
  }

  const resolvedEmail = String(
    primaryAuth?.email || existingProfile.email || callerProfile.email || staffEmployeeDoc?.data?.email || ""
  ).trim();
  const existingName = String(
    existingProfile.name || primaryAuth?.displayName || staffEmployeeDoc?.data?.name || ""
  ).trim();
  const callerName = String(callerProfile.name || "").trim();
  const resolvedName =
    existingName || (callerName && !callerName.startsWith("User ") ? callerName : "") || `User ${norm.digits10.slice(-4)}`;
  const resolvedRole = String(
    existingProfile.role || callerProfile.role || (staffEmployeeDoc ? "WORKSHOP_STAFF" : "CUSTOMER")
  );
  const resolvedWorkshopId = String(
    existingProfile.workshopId ||
      callerProfile.workshopId ||
      (primaryAuth?.customClaims?.workshopId as string) ||
      staffEmployeeDoc?.data?.workshopId ||
      ""
  ).trim();
  const resolvedEmployeeId = String(
    existingProfile.employeeId ||
      (primaryAuth?.customClaims?.employeeId as string) ||
      staffEmployeeDoc?.id ||
      ""
  ).trim();
  const resolvedEmployeeRole = String(
    existingProfile.employeeRole ||
      (primaryAuth?.customClaims?.employeeRole as string) ||
      staffEmployeeDoc?.data?.role ||
      ""
  ).trim();

  const mergedUserFields: Record<string, unknown> = {
    uid: primaryUid,
    name: resolvedName,
    phone: norm.e164,
    role: resolvedRole,
    updatedAt: admin.firestore.FieldValue.serverTimestamp(),
  };
  if (resolvedEmail) mergedUserFields.email = resolvedEmail.toLowerCase();
  if (resolvedWorkshopId) mergedUserFields.workshopId = resolvedWorkshopId;
  if (resolvedEmployeeId) mergedUserFields.employeeId = resolvedEmployeeId;
  if (resolvedEmployeeRole) mergedUserFields.employeeRole = resolvedEmployeeRole;
  if (resolvedRole === "WORKSHOP_STAFF") mergedUserFields.partnerApproved = true;
  if (!existingProfile.createdAt) {
    mergedUserFields.createdAt = admin.firestore.FieldValue.serverTimestamp();
  }

  await db.collection("users").doc(primaryUid).set(mergedUserFields, { merge: true });
  if (staffEmployeeDoc) {
    await db.collection("workshopEmployees").doc(staffEmployeeDoc.id).set(
      { authUid: primaryUid, loginProvisioned: true, updatedAt: admin.firestore.FieldValue.serverTimestamp() },
      { merge: true }
    );
  }
  if (resolvedRole === "WORKSHOP_STAFF" && resolvedWorkshopId) {
    await admin.auth().setCustomUserClaims(primaryUid, {
      ...(primaryAuth?.customClaims || {}),
      role: "WORKSHOP_STAFF",
      workshopId: resolvedWorkshopId,
      ...(resolvedEmployeeId ? { employeeId: resolvedEmployeeId } : {}),
      ...(resolvedEmployeeRole ? { employeeRole: resolvedEmployeeRole } : {}),
      partnerApproved: true,
    });
    primaryAuth = await admin.auth().getUser(primaryUid);
  }

  const mappingPayload = {
    uid: primaryUid,
    phone: norm.e164,
    ...(resolvedEmail ? { email: resolvedEmail.toLowerCase() } : {}),
    linkedAt: admin.firestore.FieldValue.serverTimestamp(),
  };
  await Promise.all([
    db.collection("phone_mappings").doc(norm.e164).set(mappingPayload, { merge: true }),
    db.collection("phone_mappings").doc(norm.digits10).set(mappingPayload, { merge: true }),
  ]);

  const customToken = await admin.auth().createCustomToken(primaryUid, primaryAuth?.customClaims || undefined);

  return {
    primaryUid,
    unified,
    customToken,
    profile: {
      uid: primaryUid,
      name: resolvedName,
      email: resolvedEmail,
      phone: norm.e164,
      role: resolvedRole,
      workshopId: resolvedWorkshopId || null,
    },
  };
});

/**
 * Links an Email/Password (or Google) account with the user's mobile phone number in
 * Firebase Auth + Firestore `/users/{uid}` + `phone_mappings` so subsequent Phone OTP
 * logins open the exact same account.
 */
export const syncPhoneWithEmailAccount = onCall({ cors: true }, async (request) => {
  if (!request.auth) {
    throw new HttpsError("unauthenticated", "Authentication required.");
  }

  const db = getAppFirestore();
  const uid = request.auth.uid;
  const body = (request.data || {}) as {
    phone?: string;
    name?: string;
    role?: string;
    workshopName?: string;
  };
  const norm = normalizePhoneVariants(String(body.phone || ""));
  if (!norm.e164 || norm.digits10.length < 10) {
    throw new HttpsError("invalid-argument", "Valid 10-digit mobile number is required.");
  }

  const callerAuth = await admin.auth().getUser(uid);
  let linkedOnAuth = false;

  try {
    const existingPhoneUser = await admin.auth().getUserByPhoneNumber(norm.e164);
    if (existingPhoneUser.uid === uid) {
      linkedOnAuth = true;
    } else if (isSyntheticPhoneEmail(existingPhoneUser.email)) {
      await cleanupDuplicatePhoneAccount(db, existingPhoneUser.uid, uid, norm.e164);
      await admin.auth().updateUser(uid, { phoneNumber: norm.e164 });
      linkedOnAuth = true;
    }
  } catch (lookupErr: unknown) {
    const code = (lookupErr as { code?: string })?.code;
    if (code === "auth/user-not-found") {
      try {
        await admin.auth().updateUser(uid, { phoneNumber: norm.e164 });
        linkedOnAuth = true;
      } catch (updErr) {
        console.warn(`syncPhoneWithEmailAccount updateUser warning for ${uid}:`, updErr);
      }
    } else {
      console.warn(`syncPhoneWithEmailAccount lookup warning for ${uid}:`, lookupErr);
    }
  }

  const emailLower = String(callerAuth.email || "").trim().toLowerCase();
  const cleanName = String(body.name || callerAuth.displayName || emailLower.split("@")[0] || "User").trim();

  await db.collection("users").doc(uid).set(
    {
      uid,
      name: cleanName,
      ...(emailLower ? { email: emailLower } : {}),
      phone: norm.e164,
      updatedAt: admin.firestore.FieldValue.serverTimestamp(),
    },
    { merge: true }
  );

  const mappingPayload = {
    uid,
    phone: norm.e164,
    ...(emailLower ? { email: emailLower } : {}),
    linkedAt: admin.firestore.FieldValue.serverTimestamp(),
  };
  await Promise.all([
    db.collection("phone_mappings").doc(norm.e164).set(mappingPayload, { merge: true }),
    db.collection("phone_mappings").doc(norm.digits10).set(mappingPayload, { merge: true }),
  ]);

  return {
    success: true,
    uid,
    phone: norm.e164,
    linkedOnAuth,
  };
});

/**
 * Ensures an authenticated Workshop Partner account has valid `WORKSHOP_PARTNER` role,
 * an owned `workshops/{workshopId}` document, `users/{uid}` profile, and Firebase Auth
 * custom claims so Firestore rules `isWorkshopStaff(workshopId)` succeed reliably.
 */
export const ensureWorkshopPartnerProfile = onCall({ cors: true }, async (request) => {
  if (!request.auth) {
    throw new HttpsError("unauthenticated", "Authentication required.");
  }

  const db = getAppFirestore();
  const uid = request.auth.uid;
  const authUser = await admin.auth().getUser(uid);
  const body = (request.data || {}) as {
    name?: string;
    workshopName?: string;
    phone?: string;
    preferredWorkshopId?: string;
  };

  const userRef = db.collection("users").doc(uid);
  const userSnap = await userRef.get();
  const userData = userSnap.data() || {};
  const existingRole = String(userData.role || "").trim().toUpperCase();

  // Partner access must be approved by a NandhiApp admin first (submitWorkshopRegistration ->
  // approveWorkshopRegistration). This function only serves partners/admins who are already approved.
  const claimRole = String(authUser.customClaims?.role || "").trim().toLowerCase();
  const claimApproved = authUser.customClaims?.partnerApproved === true;
  const isAdminCaller = existingRole === "ADMIN" || claimRole === "admin";
  const isApprovedPartner =
    (existingRole === "WORKSHOP_PARTNER" || existingRole === "WORKSHOP_STAFF") &&
    (userData.partnerApproved === true || claimApproved);
  if (!isAdminCaller && !isApprovedPartner) {
    throw new HttpsError(
      "failed-precondition",
      "Your workshop partner registration is pending admin approval. You can sign in as a partner once NandhiApp approves it."
    );
  }

  let workshopId = String(userData.workshopId || authUser.customClaims?.workshopId || "").trim();

  const preferredId = String(body.preferredWorkshopId || "ws_1").trim() || "ws_1";
  if (!workshopId) {
    const preferredDoc = await db.collection("workshops").doc(preferredId).get();
    const preferredOwner = String(preferredDoc.data()?.ownerUserId || "").trim();
    if (!preferredDoc.exists || !preferredOwner || preferredOwner === uid) {
      workshopId = preferredId;
    } else {
      workshopId = `ws_${uid.slice(0, 12)}`;
    }
  }

  const resolvedOwnerName =
    String(body.name || userData.name || authUser.displayName || authUser.email?.split("@")[0] || "Workshop Partner").trim();
  const resolvedWsName =
    String(body.workshopName || userData.workshopName || (workshopId === "ws_1" ? "Sri Nandhi Automotive Hub" : `${resolvedOwnerName} Motors`)).trim();
  const normPhone = normalizePhoneVariants(String(body.phone || userData.phone || authUser.phoneNumber || ""));
  const resolvedEmail = String(authUser.email || userData.email || "").trim().toLowerCase();

  const wsRef = db.collection("workshops").doc(workshopId);
  const wsSnap = await wsRef.get();
  if (!wsSnap.exists) {
    await wsRef.set(
      {
        id: workshopId,
        name: resolvedWsName,
        ownerName: resolvedOwnerName,
        ownerUserId: uid,
        email: resolvedEmail,
        phone: normPhone.e164 || "",
        address: "Peelamedu, Avinashi Road",
        locality: "Peelamedu",
        city: "Coimbatore",
        state: "Tamil Nadu",
        pincode: "641004",
        latitude: 11.0247,
        longitude: 77.0114,
        startingPrice: 399,
        isVerified: true,
        isOpen: true,
        isActive: true,
        approvalStatus: "APPROVED",
        createdAt: admin.firestore.FieldValue.serverTimestamp(),
        updatedAt: admin.firestore.FieldValue.serverTimestamp(),
      },
      { merge: true }
    );
  } else {
    const existingWs = wsSnap.data() || {};
    const wsPatch: Record<string, unknown> = {};
    if (!existingWs.ownerUserId) wsPatch.ownerUserId = uid;
    const existingWsPhone = String(existingWs.phone || "").trim();
    const isSeedPhone = existingWsPhone === "" || existingWsPhone.includes("7708044044");
    if (normPhone.e164 && isSeedPhone) {
      wsPatch.phone = normPhone.e164;
    }
    if (body.workshopName && String(body.workshopName).trim()) {
      wsPatch.name = String(body.workshopName).trim();
    }
    if (!existingWs.email && resolvedEmail) {
      wsPatch.email = resolvedEmail;
    }
    if (Object.keys(wsPatch).length > 0) {
      wsPatch.updatedAt = admin.firestore.FieldValue.serverTimestamp();
      await wsRef.set(wsPatch, { merge: true });
    }
  }

  const latestWsSnap = await wsRef.get();
  const latestWsData = latestWsSnap.exists ? latestWsSnap.data() || null : null;

  const finalRoleClaim = existingRole === "ADMIN" ? "admin" : "partner";
  const finalUserRole = existingRole === "ADMIN" ? "ADMIN" : "WORKSHOP_PARTNER";
  const claims: CustomClaims = {
    role: finalRoleClaim,
    workshopId,
    partnerApproved: true,
  };
  await admin.auth().setCustomUserClaims(uid, claims);

  await userRef.set(
    {
      uid,
      name: resolvedOwnerName,
      ...(resolvedEmail ? { email: resolvedEmail } : {}),
      ...(normPhone.e164 ? { phone: normPhone.e164 } : {}),
      role: finalUserRole,
      workshopId,
      workshopName: resolvedWsName,
      partnerApproved: true,
      ...(userData.createdAt ? {} : { createdAt: admin.firestore.FieldValue.serverTimestamp() }),
      updatedAt: admin.firestore.FieldValue.serverTimestamp(),
    },
    { merge: true }
  );

  const customToken = await admin.auth().createCustomToken(uid, claims);
  return {
    success: true,
    uid,
    role: finalUserRole,
    workshopId,
    workshopName: resolvedWsName,
    name: resolvedOwnerName,
    phone: normPhone.e164 || String(userData.phone || ""),
    workshop: latestWsData,
    customToken,
  };
});

/**
 * Verifies an authenticated session for the Admin portal.
 * Only allows:
 * 1. The 3 platform owner/support master emails (ssraja2905@gmail.com, nandhiapp@gmail.com, support@nandhiapp.com)
 * 2. Active admin accounts created by a master admin (`admin_accounts/{uid}` / `users/{uid}.role == ADMIN`).
 */
export const verifyAdminSession = onCall({ cors: true }, async (request) => {
  if (!request.auth) {
    throw new HttpsError("unauthenticated", "Authentication required.");
  }

  const db = getAppFirestore();
  const uid = request.auth.uid;
  const authUser = await admin.auth().getUser(uid);
  const emailLower = String(authUser.email || "").trim().toLowerCase();
  const isRoot = isRootAdminEmail(emailLower);

  const [userSnap, adminAccSnap] = await Promise.all([
    db.collection("users").doc(uid).get(),
    db.collection("admin_accounts").doc(uid).get(),
  ]);
  const userData = userSnap.data() || {};
  const adminAccData = adminAccSnap.data() || {};

  const docRole = String(userData.role || "").trim().toUpperCase();
  const claimRole = String(authUser.customClaims?.role || "").trim().toLowerCase();
  const hasActiveAdminDoc = adminAccSnap.exists && adminAccData.isActive !== false;
  const isDisabledAdmin = adminAccSnap.exists && adminAccData.isActive === false && !isRoot;

  if (isDisabledAdmin || (!isRoot && !hasActiveAdminDoc && docRole !== "ADMIN" && claimRole !== "admin")) {
    throw new HttpsError(
      "permission-denied",
      "Access denied. Admin access is restricted to authorized NandhiApp administrators only."
    );
  }

  // Ensure Firebase Auth custom claim and Firestore admin_accounts / users doc reflect admin access
  const mergedClaims: Record<string, unknown> = {
    ...(authUser.customClaims || {}),
    role: "admin",
  };
  await admin.auth().setCustomUserClaims(uid, mergedClaims);

  const resolvedName = String(
    adminAccData.name || userData.name || authUser.displayName || emailLower.split("@")[0] || "NandhiApp Admin"
  ).trim();
  const resolvedPhone = String(adminAccData.phone || userData.phone || authUser.phoneNumber || "").trim();

  await db.collection("admin_accounts").doc(uid).set(
    {
      uid,
      email: emailLower,
      name: resolvedName,
      ...(resolvedPhone ? { phone: resolvedPhone } : {}),
      role: "ADMIN",
      isRootAdmin: isRoot,
      canCreateAdmins: isRoot,
      isActive: true,
      ...(adminAccSnap.exists ? {} : { createdAt: admin.firestore.FieldValue.serverTimestamp() }),
      updatedAt: admin.firestore.FieldValue.serverTimestamp(),
    },
    { merge: true }
  );

  // Preserve customer-friendly display fields on users/{uid}, adding ADMIN role metadata
  await db.collection("users").doc(uid).set(
    {
      uid,
      email: emailLower,
      ...(resolvedName && !userData.name ? { name: resolvedName } : {}),
      ...(resolvedPhone && !userData.phone ? { phone: resolvedPhone } : {}),
      role: "ADMIN",
      isRootAdmin: isRoot,
      updatedAt: admin.firestore.FieldValue.serverTimestamp(),
    },
    { merge: true }
  );

  const customToken = await admin.auth().createCustomToken(uid, mergedClaims);
  return {
    authorized: true,
    uid,
    email: emailLower,
    name: resolvedName,
    phone: resolvedPhone,
    role: "ADMIN",
    isRootAdmin: isRoot,
    canCreateAdmins: isRoot,
    customToken,
  };
});

/**
 * Creates a new platform administrator account.
 * Strictly restricted to logged-in Root Admin emails:
 * ssraja2905@gmail.com, nandhiapp@gmail.com, support@nandhiapp.com.
 */
export const createAdminAccount = onCall({ cors: true }, async (request) => {
  const caller = await assertAdmin(request.auth);
  if (!caller.isRoot) {
    throw new HttpsError(
      "permission-denied",
      "Only owner and support master admin accounts can create new admin logins."
    );
  }

  const body = (request.data || {}) as {
    email?: string;
    password?: string;
    name?: string;
    phone?: string;
  };
  const email = String(body.email || "").trim().toLowerCase();
  const password = String(body.password || "");
  const name = String(body.name || "").trim() || email.split("@")[0];
  const normPhone = normalizePhoneVariants(String(body.phone || ""));

  if (!email || !email.includes("@")) {
    throw new HttpsError("invalid-argument", "Valid admin email address is required.");
  }
  if (password.length < 6) {
    throw new HttpsError("invalid-argument", "Admin password must be at least 6 characters.");
  }

  let targetAuth: admin.auth.UserRecord;
  try {
    targetAuth = await admin.auth().getUserByEmail(email);
    throw new HttpsError(
      "already-exists",
      `An account with email '${email}' already exists. Please use a new email address.`
    );
  } catch (err: unknown) {
    if (err instanceof HttpsError) throw err;
    const createPayload: admin.auth.CreateRequest = {
      email,
      password,
      displayName: name,
      emailVerified: true,
      disabled: false,
    };
    if (normPhone.e164 && normPhone.digits10.length === 10) {
      try {
        await admin.auth().getUserByPhoneNumber(normPhone.e164);
      } catch (_) {
        createPayload.phoneNumber = normPhone.e164;
      }
    }
    targetAuth = await admin.auth().createUser(createPayload);
  }

  await admin.auth().setCustomUserClaims(targetAuth.uid, { role: "admin" });

  const db = getAppFirestore();
  const accountDoc = {
    uid: targetAuth.uid,
    id: targetAuth.uid,
    email,
    name,
    phone: normPhone.e164 || "",
    role: "ADMIN",
    isRootAdmin: isRootAdminEmail(email),
    canCreateAdmins: isRootAdminEmail(email),
    isActive: true,
    createdByUid: caller.uid,
    createdByEmail: caller.email,
    createdAt: admin.firestore.FieldValue.serverTimestamp(),
    updatedAt: admin.firestore.FieldValue.serverTimestamp(),
  };

  await Promise.all([
    db.collection("admin_accounts").doc(targetAuth.uid).set(accountDoc, { merge: true }),
    db.collection("users").doc(targetAuth.uid).set(
      {
        uid: targetAuth.uid,
        id: targetAuth.uid,
        name,
        email,
        phone: normPhone.e164 || "",
        role: "ADMIN",
        authProvider: "EMAIL_PASSWORD",
        createdAt: admin.firestore.FieldValue.serverTimestamp(),
        updatedAt: admin.firestore.FieldValue.serverTimestamp(),
      },
      { merge: true }
    ),
    db.collection("adminAuditLogs").doc(`audit_admin_${Date.now()}`).set({
      id: `audit_admin_${Date.now()}`,
      actionType: "ADMIN_ACCOUNT_CREATED",
      actorName: caller.email || caller.uid,
      actorRole: "ADMIN",
      entityName: email,
      description: `Created sub-admin login ${email} (${name})`,
      timestamp: new Date().toISOString(),
      createdAt: admin.firestore.FieldValue.serverTimestamp(),
    }),
  ]);

  if (normPhone.e164) {
    const mapPayload = {
      uid: targetAuth.uid,
      phone: normPhone.e164,
      email,
      linkedAt: admin.firestore.FieldValue.serverTimestamp(),
    };
    await Promise.all([
      db.collection("phone_mappings").doc(normPhone.e164).set(mapPayload, { merge: true }),
      db.collection("phone_mappings").doc(normPhone.digits10).set(mapPayload, { merge: true }),
    ]);
  }

  return {
    success: true,
    account: {
      uid: targetAuth.uid,
      email,
      name,
      phone: normPhone.e164 || "",
      role: "ADMIN",
      isRootAdmin: isRootAdminEmail(email),
      canCreateAdmins: isRootAdminEmail(email),
      isActive: true,
      createdByEmail: caller.email,
    },
  };
});

/**
 * Lists all platform admin accounts for authorized administrators.
 */
export const listAdminAccounts = onCall({ cors: true }, async (request) => {
  await assertAdmin(request.auth);
  const db = getAppFirestore();
  const snap = await db.collection("admin_accounts").get();
  const accounts = snap.docs
    .map((d) => ({ uid: d.id, ...d.data() }))
    .sort((a: Record<string, unknown>, b: Record<string, unknown>) => {
      const aRoot = Boolean(a.isRootAdmin);
      const bRoot = Boolean(b.isRootAdmin);
      if (aRoot !== bRoot) return aRoot ? -1 : 1;
      return String(a.email || "").localeCompare(String(b.email || ""));
    });
  return { accounts };
});

/**
 * Enables or disables a created secondary admin login. Restricted to Root Admins.
 */
export const toggleAdminAccountStatus = onCall({ cors: true }, async (request) => {
  const caller = await assertAdmin(request.auth);
  if (!caller.isRoot) {
    throw new HttpsError("permission-denied", "Only master owner/support admins can update admin account status.");
  }
  const { targetUid, isActive } = (request.data || {}) as { targetUid?: string; isActive?: boolean };
  if (!targetUid || typeof isActive !== "boolean") {
    throw new HttpsError("invalid-argument", "targetUid and isActive are required.");
  }

  const targetAuth = await admin.auth().getUser(targetUid);
  if (isRootAdminEmail(targetAuth.email)) {
    throw new HttpsError("failed-precondition", "Cannot disable a master owner or support admin account.");
  }

  await admin.auth().updateUser(targetUid, { disabled: !isActive });
  await admin.auth().setCustomUserClaims(targetUid, isActive ? { role: "admin" } : { role: "customer" });

  const db = getAppFirestore();
  await Promise.all([
    db.collection("admin_accounts").doc(targetUid).set(
      { isActive, updatedAt: admin.firestore.FieldValue.serverTimestamp() },
      { merge: true }
    ),
    db.collection("users").doc(targetUid).set(
      { role: isActive ? "ADMIN" : "CUSTOMER", updatedAt: admin.firestore.FieldValue.serverTimestamp() },
      { merge: true }
    ),
  ]);

  return { success: true, targetUid, isActive };
});

/**
 * Safely updates a workshop's PRO/Shop/Approval flags from Admin login without overwriting
 * workshop branding/logo/services/facilities/offers, updates owner custom claims if approved,
 * and pushes a real-time notification + FCM alert to the workshop owner.
 */
export const adminUpdateWorkshopModules = onCall({ cors: true }, async (request) => {
  const caller = await assertAdmin(request.auth);
  const body = (request.data || {}) as {
    workshopId?: string;
    isProEnabled?: boolean;
    isShopEnabled?: boolean;
    isVerified?: boolean;
    isActive?: boolean;
    approvalStatus?: string;
    rejectionReason?: string;
  };
  const workshopId = String(body.workshopId || "").trim();
  if (!workshopId) {
    throw new HttpsError("invalid-argument", "workshopId is required.");
  }

  const db = getAppFirestore();
  const wsRef = db.collection("workshops").doc(workshopId);
  const wsSnap = await wsRef.get();
  if (!wsSnap.exists) {
    throw new HttpsError("not-found", `Workshop ${workshopId} not found.`);
  }
  const wsData = wsSnap.data() || {};
  const patch: Record<string, unknown> = {
    updatedAt: admin.firestore.FieldValue.serverTimestamp(),
  };

  if (typeof body.isProEnabled === "boolean") patch.isProEnabled = body.isProEnabled;
  if (typeof body.isShopEnabled === "boolean") patch.isShopEnabled = body.isShopEnabled;
  if (typeof body.isVerified === "boolean") patch.isVerified = body.isVerified;
  if (typeof body.isActive === "boolean") patch.isActive = body.isActive;
  if (typeof body.approvalStatus === "string" && ["PENDING", "APPROVED", "REJECTED"].includes(body.approvalStatus)) {
    patch.approvalStatus = body.approvalStatus;
    patch.status = body.approvalStatus;
    if (body.approvalStatus === "APPROVED") {
      patch.isVerified = true;
      patch.isActive = true;
      patch.approvedBy = caller.email || caller.uid;
      patch.approvedAt = admin.firestore.FieldValue.serverTimestamp();
    }
  }

  await wsRef.set(patch, { merge: true });

  const ownerUid = String(wsData.ownerUserId || wsData.ownerUid || "").trim();
  if (ownerUid && typeof body.approvalStatus === "string") {
    const approved = body.approvalStatus === "APPROVED";
    try {
      await admin.auth().setCustomUserClaims(ownerUid, {
        role: "partner",
        workshopId,
        partnerApproved: approved,
      });
      await db.collection("users").doc(ownerUid).set(
        { role: "WORKSHOP_PARTNER", workshopId, partnerApproved: approved, updatedAt: admin.firestore.FieldValue.serverTimestamp() },
        { merge: true }
      );
    } catch (e) {
      console.warn(`Unable to sync owner claims for ${ownerUid}:`, e);
    }
  }

  // Send notification to workshop partner
  const changedParts: string[] = [];
  if (typeof body.isProEnabled === "boolean") {
    changedParts.push(`CRM/ERP PRO ${body.isProEnabled ? "Enabled" : "Disabled"}`);
  }
  if (typeof body.isShopEnabled === "boolean") {
    changedParts.push(`My Shop PRO ${body.isShopEnabled ? "Authorized" : "Locked"}`);
  }
  if (typeof body.approvalStatus === "string") {
    changedParts.push(`Workshop ${body.approvalStatus}`);
  }
  const summaryTitle = changedParts.length > 0 ? changedParts.join(" • ") : "Workshop Plan Updated";
  const summaryBody = body.rejectionReason
    ? `${summaryTitle}. Note: ${body.rejectionReason}`
    : `${summaryTitle} by Admin (${caller.email || "Admin"}).`;

  await db.collection("notifications").doc(`notif_ws_${Date.now()}_${crypto.randomInt(100, 999)}`).set({
    id: `notif_ws_${Date.now()}`,
    workshopId,
    ...(ownerUid ? { recipientUserId: ownerUid } : {}),
    recipientRole: "WORKSHOP_PARTNER",
    title: summaryTitle,
    body: summaryBody,
    isRead: false,
    timestamp: new Date().toISOString(),
    createdAt: admin.firestore.FieldValue.serverTimestamp(),
  });

  if (ownerUid) {
    await sendUserPush(
      ownerUid,
      { title: summaryTitle, body: summaryBody, channelId: "bookings_channel" },
      { workshopId, type: "WORKSHOP_MODULES_UPDATED" }
    );
  }

  const latestSnap = await wsRef.get();
  return {
    success: true,
    workshopId,
    workshop: latestSnap.exists ? latestSnap.data() : null,
  };
});

/**
 * Updates the signed-in user's password in Firebase Auth and records timestamp in Firestore,
 * making the new password immediately effective across all Android/iOS devices.
 */
export const updateAccountPassword = onCall({ cors: true }, async (request) => {
  if (!request.auth) {
    throw new HttpsError("unauthenticated", "Authentication required.");
  }

  const { newPassword } = (request.data || {}) as { newPassword?: string };
  const cleanPassword = String(newPassword || "");
  if (cleanPassword.length < 6) {
    throw new HttpsError("invalid-argument", "New password must be at least 6 characters.");
  }

  const uid = request.auth.uid;
  const authUser = await admin.auth().getUser(uid);
  await admin.auth().updateUser(uid, { password: cleanPassword });

  const db = getAppFirestore();
  await db.collection("users").doc(uid).set(
    {
      passwordUpdatedAt: admin.firestore.FieldValue.serverTimestamp(),
      updatedAt: admin.firestore.FieldValue.serverTimestamp(),
    },
    { merge: true }
  );

  return {
    success: true,
    uid,
    email: authUser.email || null,
  };
});

function normalizeAccountRole(raw?: unknown): "CUSTOMER" | "WORKSHOP_PARTNER" | "WORKSHOP_STAFF" | "ADMIN" | undefined {
  const s = String(raw || "").trim().toUpperCase();
  if (s === "CUSTOMER") return "CUSTOMER";
  if (s === "WORKSHOP_PARTNER" || s === "PARTNER" || s === "WORKSHOP") return "WORKSHOP_PARTNER";
  if (s === "WORKSHOP_STAFF" || s === "STAFF") return "WORKSHOP_STAFF";
  if (s === "ADMIN") return "ADMIN";
  return undefined;
}

function safeEmailMappingKey(email: string): string {
  return email.trim().toLowerCase().replace(/\./g, "_at_").replace(/@/g, "_domain_");
}

function escapeHtml(value: string): string {
  return value
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;")
    .replace(/'/g, "&#39;");
}

function generateWorkshopVerificationRef(): string {
  const now = new Date();
  const y = now.getUTCFullYear();
  const m = String(now.getUTCMonth() + 1).padStart(2, "0");
  const d = String(now.getUTCDate()).padStart(2, "0");
  const rand = crypto.randomInt(100000, 1000000).toString();
  return `NWP-${y}${m}${d}-${rand}`;
}

interface RoleConflictResult {
  allowed: boolean;
  existingRole?: "CUSTOMER" | "WORKSHOP_PARTNER" | "WORKSHOP_STAFF" | "ADMIN";
  pendingReferenceNumber?: string;
  reason?: string;
}

/**
 * Enforces strict 1-role exclusivity across email and phone number:
 * An email or mobile number can belong to either CUSTOMER or WORKSHOP_PARTNER, never both.
 */
async function evaluateRoleExclusivity(
  db: FirebaseFirestore.Firestore,
  email: string,
  phone: string,
  targetRole: "CUSTOMER" | "WORKSHOP_PARTNER",
  mode: "SIGN_IN" | "SIGN_UP",
  excludeUid?: string
): Promise<RoleConflictResult> {
  const cleanEmail = String(email || "").trim().toLowerCase();
  const normPhone = normalizePhoneVariants(phone);
  const discoveredRoles = new Set<"CUSTOMER" | "WORKSHOP_PARTNER" | "WORKSHOP_STAFF" | "ADMIN">();
  let pendingRef: string | undefined;

  const inspectUidRole = async (uid: string) => {
    if (!uid || (excludeUid && uid === excludeUid)) return;
    try {
      const [uSnap, authRec] = await Promise.all([
        db.collection("users").doc(uid).get(),
        admin.auth().getUser(uid).catch(() => null),
      ]);
      const docRole = normalizeAccountRole(uSnap.data()?.role);
      const claimRole = normalizeAccountRole(authRec?.customClaims?.role);
      if (docRole) discoveredRoles.add(docRole);
      if (claimRole) discoveredRoles.add(claimRole);
    } catch (_) {}
  };

  if (cleanEmail && !isSyntheticPhoneEmail(cleanEmail)) {
    try {
      const eMap = await db.collection("email_mappings").doc(safeEmailMappingKey(cleanEmail)).get();
      if (eMap.exists) {
        const mappedRole = normalizeAccountRole(eMap.data()?.role);
        const mappedUid = String(eMap.data()?.uid || "").trim();
        if (mappedRole && (!excludeUid || mappedUid !== excludeUid)) {
          discoveredRoles.add(mappedRole);
        } else if (mappedUid) {
          await inspectUidRole(mappedUid);
        }
      }
    } catch (_) {}

    try {
      const userByEmail = await db.collection("users").where("email", "==", cleanEmail).limit(5).get();
      for (const doc of userByEmail.docs) {
        if (excludeUid && doc.id === excludeUid) continue;
        const r = normalizeAccountRole(doc.data()?.role);
        if (r) discoveredRoles.add(r);
      }
    } catch (_) {}

    try {
      const authByEmail = await admin.auth().getUserByEmail(cleanEmail);
      await inspectUidRole(authByEmail.uid);
    } catch (_) {}

    try {
      const regByEmail = await db
        .collection("workshopRegistrations")
        .where("email", "==", cleanEmail)
        .limit(5)
        .get();
      for (const doc of regByEmail.docs) {
        const status = String(doc.data()?.status || "").toUpperCase();
        if (status === "PENDING_VERIFICATION" || status === "PENDING") {
          pendingRef = String(doc.data()?.referenceNumber || doc.id);
          discoveredRoles.add("WORKSHOP_PARTNER");
        } else if (status === "APPROVED") {
          discoveredRoles.add("WORKSHOP_PARTNER");
        }
      }
    } catch (_) {}
  }

  if (normPhone.e164) {
    try {
      const [pMapE164, pMap10] = await Promise.all([
        db.collection("phone_mappings").doc(normPhone.e164).get(),
        normPhone.digits10 ? db.collection("phone_mappings").doc(normPhone.digits10).get() : Promise.resolve(null),
      ]);
      for (const snap of [pMapE164, pMap10]) {
        if (snap && snap.exists) {
          const mappedRole = normalizeAccountRole(snap.data()?.role);
          const mappedUid = String(snap.data()?.uid || "").trim();
          if (mappedRole && (!excludeUid || mappedUid !== excludeUid)) {
            discoveredRoles.add(mappedRole);
          } else if (mappedUid) {
            await inspectUidRole(mappedUid);
          }
        }
      }
    } catch (_) {}

    try {
      if (normPhone.variants.length > 0) {
        const userByPhone = await db
          .collection("users")
          .where("phone", "in", normPhone.variants.slice(0, 10))
          .limit(5)
          .get();
        for (const doc of userByPhone.docs) {
          if (excludeUid && doc.id === excludeUid) continue;
          const r = normalizeAccountRole(doc.data()?.role);
          if (r) discoveredRoles.add(r);
        }
      }
    } catch (_) {}

    try {
      const authByPhone = await admin.auth().getUserByPhoneNumber(normPhone.e164);
      await inspectUidRole(authByPhone.uid);
    } catch (_) {}

    try {
      if (normPhone.variants.length > 0) {
        const regByPhone = await db
          .collection("workshopRegistrations")
          .where("phone", "in", normPhone.variants.slice(0, 10))
          .limit(5)
          .get();
        for (const doc of regByPhone.docs) {
          const status = String(doc.data()?.status || "").toUpperCase();
          if (status === "PENDING_VERIFICATION" || status === "PENDING") {
            pendingRef = pendingRef || String(doc.data()?.referenceNumber || doc.id);
            discoveredRoles.add("WORKSHOP_PARTNER");
          } else if (status === "APPROVED") {
            discoveredRoles.add("WORKSHOP_PARTNER");
          }
        }
      }
    } catch (_) {}
  }

  if (targetRole === "WORKSHOP_PARTNER") {
    if (discoveredRoles.has("CUSTOMER")) {
      return {
        allowed: false,
        existingRole: "CUSTOMER",
        reason:
          "This email address or mobile number is already registered as a Customer account. One account cannot be used for both Customer and Workshop Partner logins.",
      };
    }
    if (pendingRef) {
      return {
        allowed: false,
        existingRole: "WORKSHOP_PARTNER",
        pendingReferenceNumber: pendingRef,
        reason: `Your workshop account application (Ref: ${pendingRef}) is currently under Admin background verification. You will receive an email once approved.`,
      };
    }
    if (mode === "SIGN_UP" && discoveredRoles.has("WORKSHOP_PARTNER")) {
      return {
        allowed: false,
        existingRole: "WORKSHOP_PARTNER",
        reason: "A Workshop Partner account with this email or mobile number already exists. Please sign in instead.",
      };
    }
  }

  if (targetRole === "CUSTOMER") {
    if (discoveredRoles.has("WORKSHOP_PARTNER")) {
      return {
        allowed: false,
        existingRole: "WORKSHOP_PARTNER",
        pendingReferenceNumber: pendingRef,
        reason:
          "This email address or mobile number is already registered under a Workshop Partner account. One account cannot be used for both Workshop Partner and Customer logins.",
      };
    }
  }

  return { allowed: true };
}

/**
 * Checks whether an email/phone can be used under the requested Customer or Workshop Partner role.
 */
export const checkRoleExclusivity = onCall({ cors: true }, async (request) => {
  const body = (request.data || {}) as {
    email?: string;
    phone?: string;
    targetRole?: string;
    mode?: string;
  };
  const targetRole = normalizeAccountRole(body.targetRole);
  if (targetRole !== "CUSTOMER" && targetRole !== "WORKSHOP_PARTNER") {
    throw new HttpsError("invalid-argument", "targetRole must be CUSTOMER or WORKSHOP_PARTNER.");
  }
  const mode = String(body.mode || "SIGN_IN").toUpperCase() === "SIGN_UP" ? "SIGN_UP" : "SIGN_IN";
  const db = getAppFirestore();
  return evaluateRoleExclusivity(
    db,
    String(body.email || ""),
    String(body.phone || ""),
    targetRole,
    mode,
    request.auth?.uid
  );
});

/**
 * Submits a new Workshop Partner account registration for Admin background verification.
 * Does NOT create a live Firebase Auth account or `/workshops` listing until approved.
 */
export const submitWorkshopRegistration = onCall({ cors: true }, async (request) => {
  const body = (request.data || {}) as {
    workshopName?: string;
    ownerName?: string;
    email?: string;
    phone?: string;
    password?: string;
    address?: string;
    city?: string;
    state?: string;
    pincode?: string;
    gstNumber?: string;
    authProvider?: string;
    preVerifiedUid?: string;
  };

  const workshopName = String(body.workshopName || "").trim();
  const ownerName = String(body.ownerName || "").trim();
  const cleanEmail = String(body.email || "").trim().toLowerCase();
  const normPhone = normalizePhoneVariants(String(body.phone || ""));
  const password = String(body.password || "");
  const authProvider = String(body.authProvider || "EMAIL_PASSWORD").trim().toUpperCase();
  const preVerifiedUid = String(body.preVerifiedUid || request.auth?.uid || "").trim();

  if (workshopName.length < 2) {
    throw new HttpsError("invalid-argument", "Workshop / Garage name is required.");
  }
  if (ownerName.length < 2) {
    throw new HttpsError("invalid-argument", "Owner full name is required.");
  }
  if (!cleanEmail || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(cleanEmail)) {
    throw new HttpsError("invalid-argument", "A valid email address is required.");
  }
  if (!normPhone.e164 || normPhone.digits10.length < 10) {
    throw new HttpsError("invalid-argument", "A valid 10-digit mobile number is required.");
  }
  if (authProvider === "EMAIL_PASSWORD" && password.length < 6) {
    throw new HttpsError("invalid-argument", "Password must be at least 6 characters.");
  }

  const db = getAppFirestore();
  const conflict = await evaluateRoleExclusivity(
    db,
    cleanEmail,
    normPhone.e164,
    "WORKSHOP_PARTNER",
    "SIGN_UP",
    preVerifiedUid || undefined
  );
  if (!conflict.allowed) {
    throw new HttpsError("already-exists", conflict.reason || "This email or mobile number cannot be registered as a Workshop Partner.");
  }

  let referenceNumber = generateWorkshopVerificationRef();
  const existingRefSnap = await db.collection("workshopRegistrations").doc(referenceNumber).get();
  if (existingRefSnap.exists) {
    referenceNumber = generateWorkshopVerificationRef();
  }

  const address = String(body.address || "").trim();
  const city = String(body.city || "Coimbatore").trim() || "Coimbatore";
  const state = String(body.state || "Tamil Nadu").trim() || "Tamil Nadu";
  const pincode = String(body.pincode || "").trim();
  const gstNumber = String(body.gstNumber || "").trim().toUpperCase();

  const regRef = db.collection("workshopRegistrations").doc(referenceNumber);
  const secretRef = db.collection("workshopRegistrationSecrets").doc(referenceNumber);
  const mailRef = db.collection("mail").doc(`reg_pending_${referenceNumber}`);

  const batch = db.batch();
  batch.set(regRef, {
    referenceNumber,
    workshopName,
    ownerName,
    email: cleanEmail,
    phone: normPhone.e164,
    address,
    city,
    state,
    pincode,
    gstNumber,
    authProvider,
    ...(preVerifiedUid ? { preVerifiedUid } : {}),
    status: "PENDING_VERIFICATION",
    emailNotificationStatus: "QUEUED",
    createdAt: admin.firestore.FieldValue.serverTimestamp(),
    updatedAt: admin.firestore.FieldValue.serverTimestamp(),
  });

  if (authProvider === "EMAIL_PASSWORD" && password.length >= 6) {
    batch.set(secretRef, {
      referenceNumber,
      initialPassword: password,
      createdAt: admin.firestore.FieldValue.serverTimestamp(),
    });
  }

  const emailSubject = `NandhiApp Workshop Verification Under Review — Ref ${referenceNumber}`;
  const emailText = [
    `Dear ${ownerName},`,
    "",
    `Thank you for applying to register "${workshopName}" as a NandhiApp Workshop Partner.`,
    "",
    `Verification Reference Number: ${referenceNumber}`,
    `Registered Email: ${cleanEmail}`,
    `Registered Mobile: ${normPhone.e164}`,
    "",
    "Your workshop account is currently under background verification by the NandhiApp Admin team to confirm workshop authenticity.",
    "Your live cloud account and workshop listing will be created and activated once verification is approved.",
    "",
    "Regards,",
    "NandhiApp Partner Verification Team",
  ].join("\n");

  const safeOwnerHtml = escapeHtml(ownerName);
  const safeWorkshopHtml = escapeHtml(workshopName);
  const safeRefHtml = escapeHtml(referenceNumber);
  const emailHtml = `<div style="font-family: Arial, sans-serif; max-width: 600px; margin: 0 auto; color: #1f2937;"><h2 style="color: #B91C1C;">NandhiApp Workshop Verification Received</h2><p>Dear <strong>${safeOwnerHtml}</strong>,</p><p>Thank you for registering <strong>${safeWorkshopHtml}</strong> with NandhiApp.</p><div style="background: #FEF2F2; border: 1px solid #FCA5A5; border-radius: 8px; padding: 14px; margin: 16px 0;"><div style="font-size: 12px; color: #7F1D1D; text-transform: uppercase;">Verification Reference Number</div><div style="font-size: 20px; font-weight: bold; color: #B91C1C; letter-spacing: 1px;">${safeRefHtml}</div></div><p>Your account is currently <strong>under background verification</strong> by our Admin team to confirm that this is an authentic automotive workshop.</p><p>Once approved, your NandhiApp Workshop Partner account will be created on our cloud platform and published live online.</p></div>`;

  batch.set(mailRef, {
    to: [cleanEmail],
    referenceNumber,
    type: "WORKSHOP_VERIFICATION_PENDING",
    message: { subject: emailSubject, text: emailText, html: emailHtml },
    createdAt: admin.firestore.FieldValue.serverTimestamp(),
  });

  batch.set(db.collection("notifications").doc(`notif_wsreg_${referenceNumber}`), {
    id: `notif_wsreg_${referenceNumber}`,
    recipientRole: "ADMIN",
    recipientUserId: "admin_broadcast",
    title: "New Workshop Verification Request",
    message: `${workshopName} (Owner: ${ownerName}, ${cleanEmail}) submitted for background verification. Ref: ${referenceNumber}`,
    type: "APPROVAL",
    referenceNumber,
    isRead: false,
    timestamp: "Just now",
    createdAt: admin.firestore.FieldValue.serverTimestamp(),
  });

  await batch.commit();

  return {
    success: true,
    referenceNumber,
    workshopName,
    ownerName,
    email: cleanEmail,
    phone: normPhone.e164,
    status: "PENDING_VERIFICATION",
    emailNotificationStatus: "QUEUED",
    message: `Workshop application submitted for Admin background verification. Reference Number: ${referenceNumber}. Confirmation email queued to ${cleanEmail}.`,
  };
});

/**
 * Admin verifies and approves a pending Workshop Partner registration.
 */
export const approveWorkshopRegistration = onCall({ cors: true }, async (request) => {
  await assertAdmin(request.auth);

  const { referenceNumber } = (request.data || {}) as { referenceNumber?: string };
  const refId = String(referenceNumber || "").trim();
  if (!refId) {
    throw new HttpsError("invalid-argument", "referenceNumber is required.");
  }

  const db = getAppFirestore();
  const regRef = db.collection("workshopRegistrations").doc(refId);
  const secretRef = db.collection("workshopRegistrationSecrets").doc(refId);

  const regSnap = await regRef.get();
  if (!regSnap.exists) {
    throw new HttpsError("not-found", `Workshop registration ${refId} not found.`);
  }

  const regData = regSnap.data() || {};
  const currentStatus = String(regData.status || "").toUpperCase();
  if (currentStatus === "APPROVED") {
    return {
      success: true,
      referenceNumber: refId,
      workshopId: regData.approvedWorkshopId || "",
      uid: regData.approvedUid || "",
      status: "APPROVED",
    };
  }
  if (currentStatus !== "PENDING_VERIFICATION" && currentStatus !== "PENDING") {
    throw new HttpsError("failed-precondition", `Registration ${refId} is already ${currentStatus}.`);
  }

  const workshopName = String(regData.workshopName || "").trim();
  const ownerName = String(regData.ownerName || "").trim();
  const cleanEmail = String(regData.email || "").trim().toLowerCase();
  const normPhone = normalizePhoneVariants(String(regData.phone || ""));
  const authProvider = String(regData.authProvider || "EMAIL_PASSWORD").toUpperCase();
  const preVerifiedUid = String(regData.preVerifiedUid || "").trim();

  const conflict = await evaluateRoleExclusivity(
    db,
    cleanEmail,
    normPhone.e164,
    "WORKSHOP_PARTNER",
    "SIGN_IN",
    preVerifiedUid || undefined
  );
  if (!conflict.allowed && conflict.existingRole === "CUSTOMER") {
    throw new HttpsError("failed-precondition", conflict.reason || "Account conflicts with an existing Customer login.");
  }

  const secretSnap = await secretRef.get();
  const initialPassword = String(secretSnap.data()?.initialPassword || "");

  let liveUid = preVerifiedUid;
  if (liveUid) {
    try {
      const existingAuth = await admin.auth().getUser(liveUid);
      const updatePayload: admin.auth.UpdateRequest = {};
      if (!existingAuth.displayName && ownerName) updatePayload.displayName = ownerName;
      if (!existingAuth.phoneNumber && normPhone.e164) updatePayload.phoneNumber = normPhone.e164;
      if (Object.keys(updatePayload).length > 0) {
        await admin.auth().updateUser(liveUid, updatePayload);
      }
    } catch (_) {
      liveUid = "";
    }
  }

  if (!liveUid) {
    try {
      const existingByEmail = await admin.auth().getUserByEmail(cleanEmail);
      liveUid = existingByEmail.uid;
    } catch (_) {
      const createRequest: admin.auth.CreateRequest = {
        email: cleanEmail,
        displayName: ownerName,
        emailVerified: false,
      };
      if (normPhone.e164) createRequest.phoneNumber = normPhone.e164;
      createRequest.password = initialPassword.length >= 6 ? initialPassword : crypto.randomBytes(16).toString("hex");
      const createdUser = await admin.auth().createUser(createRequest);
      liveUid = createdUser.uid;
    }
  }

  const workshopId = `ws_${refId.toLowerCase().replace(/[^a-z0-9]/g, "_")}`;
  await admin.auth().setCustomUserClaims(liveUid, {
    role: "partner",
    workshopId,
    partnerApproved: true,
  });

  const address = String(regData.address || "Main Road").trim() || "Main Road";
  const city = String(regData.city || "Coimbatore").trim() || "Coimbatore";
  const state = String(regData.state || "Tamil Nadu").trim() || "Tamil Nadu";
  const pincode = String(regData.pincode || "641004").trim() || "641004";
  const gstNumber = String(regData.gstNumber || "").trim();

  const batch = db.batch();
  batch.set(db.collection("workshops").doc(workshopId), {
    id: workshopId,
    name: workshopName,
    ownerName,
    ownerUserId: liveUid,
    email: cleanEmail,
    phone: normPhone.e164,
    address,
    locality: city,
    city,
    state,
    pincode,
    gstNumber,
    latitude: 11.0168,
    longitude: 76.9558,
    startingPrice: 399,
    rating: 5.0,
    reviewCount: 0,
    isVerified: true,
    isOpen: true,
    isActive: true,
    approvalStatus: "APPROVED",
    verificationReference: refId,
    approvedBy: request.auth?.uid,
    approvedAt: admin.firestore.FieldValue.serverTimestamp(),
    createdAt: admin.firestore.FieldValue.serverTimestamp(),
    updatedAt: admin.firestore.FieldValue.serverTimestamp(),
  });

  batch.set(
    db.collection("users").doc(liveUid),
    {
      uid: liveUid,
      name: ownerName,
      email: cleanEmail,
      phone: normPhone.e164,
      role: "WORKSHOP_PARTNER",
      workshopId,
      workshopName,
      authProvider,
      partnerApproved: true,
      verificationReference: refId,
      createdAt: admin.firestore.FieldValue.serverTimestamp(),
      updatedAt: admin.firestore.FieldValue.serverTimestamp(),
    },
    { merge: true }
  );

  const mappingPayload = {
    uid: liveUid,
    email: cleanEmail,
    phone: normPhone.e164,
    role: "WORKSHOP_PARTNER",
    workshopId,
    linkedAt: admin.firestore.FieldValue.serverTimestamp(),
  };
  batch.set(db.collection("email_mappings").doc(safeEmailMappingKey(cleanEmail)), mappingPayload, { merge: true });
  if (normPhone.e164) batch.set(db.collection("phone_mappings").doc(normPhone.e164), mappingPayload, { merge: true });
  if (normPhone.digits10) batch.set(db.collection("phone_mappings").doc(normPhone.digits10), mappingPayload, { merge: true });

  batch.set(
    regRef,
    {
      status: "APPROVED",
      approvedWorkshopId: workshopId,
      approvedUid: liveUid,
      reviewedBy: request.auth?.uid,
      reviewedAt: admin.firestore.FieldValue.serverTimestamp(),
      updatedAt: admin.firestore.FieldValue.serverTimestamp(),
    },
    { merge: true }
  );

  if (secretSnap.exists) batch.delete(secretRef);

  batch.set(db.collection("mail").doc(`reg_approved_${refId}`), {
    to: [cleanEmail],
    referenceNumber: refId,
    type: "WORKSHOP_VERIFICATION_APPROVED",
    message: {
      subject: `NandhiApp Workshop Account Approved & Live — Ref ${refId}`,
      text: `Dear ${ownerName},\n\nCongratulations! Your workshop "${workshopName}" (Ref: ${refId}) has passed background verification and is now live online on NandhiApp.\n\nYou can now sign in to the Workshop Partner portal using your registered email (${cleanEmail}).\n\nRegards,\nNandhiApp Team`,
      html: `<div style="font-family: Arial, sans-serif; max-width: 600px;"><h2 style="color: #15803D;">Workshop Account Approved &amp; Live!</h2><p>Dear <strong>${escapeHtml(ownerName)}</strong>,</p><p>Your workshop <strong>${escapeHtml(workshopName)}</strong> (Ref: <strong>${escapeHtml(refId)}</strong>) has been verified by our Admin team and is now live online on NandhiApp.</p><p>You may now sign in to the Workshop Partner portal using <strong>${escapeHtml(cleanEmail)}</strong>.</p></div>`,
    },
    createdAt: admin.firestore.FieldValue.serverTimestamp(),
  });

  batch.set(db.collection("adminAuditLogs").doc(`audit_reg_approve_${refId}`), {
    actionType: "WORKSHOP_REGISTRATION_APPROVED",
    referenceNumber: refId,
    workshopId,
    workshopName,
    ownerEmail: cleanEmail,
    actorUid: request.auth?.uid,
    createdAt: admin.firestore.FieldValue.serverTimestamp(),
  });

  await batch.commit();
  return { success: true, referenceNumber: refId, workshopId, uid: liveUid, status: "APPROVED" };
});

/**
 * Admin rejects a pending Workshop Partner registration.
 */
export const rejectWorkshopRegistration = onCall({ cors: true }, async (request) => {
  await assertAdmin(request.auth);

  const { referenceNumber, rejectionReason, reason: legacyReason } = (request.data || {}) as {
    referenceNumber?: string;
    rejectionReason?: string;
    reason?: string;
  };
  const refId = String(referenceNumber || "").trim();
  const reason = String(rejectionReason || legacyReason || "").trim();
  if (!refId) throw new HttpsError("invalid-argument", "referenceNumber is required.");
  if (!reason) throw new HttpsError("invalid-argument", "A rejection reason is required.");

  const db = getAppFirestore();
  const regRef = db.collection("workshopRegistrations").doc(refId);
  const secretRef = db.collection("workshopRegistrationSecrets").doc(refId);
  const regSnap = await regRef.get();
  if (!regSnap.exists) throw new HttpsError("not-found", `Workshop registration ${refId} not found.`);

  const regData = regSnap.data() || {};
  const cleanEmail = String(regData.email || "").trim().toLowerCase();
  const ownerName = String(regData.ownerName || "Workshop Owner").trim();
  const workshopName = String(regData.workshopName || "Workshop").trim();

  const batch = db.batch();
  batch.set(
    regRef,
    {
      status: "REJECTED",
      rejectionReason: reason,
      reviewedBy: request.auth?.uid,
      reviewedAt: admin.firestore.FieldValue.serverTimestamp(),
      updatedAt: admin.firestore.FieldValue.serverTimestamp(),
    },
    { merge: true }
  );
  batch.delete(secretRef);

  if (cleanEmail) {
    batch.set(db.collection("mail").doc(`reg_rejected_${refId}`), {
      to: [cleanEmail],
      referenceNumber: refId,
      type: "WORKSHOP_VERIFICATION_REJECTED",
      message: {
        subject: `NandhiApp Workshop Verification Update — Ref ${refId}`,
        text: `Dear ${ownerName},\n\nWe could not approve your workshop registration for "${workshopName}" (Ref: ${refId}) at this time.\n\nReason: ${reason}\n\nRegards,\nNandhiApp Team`,
        html: `<div style="font-family: Arial, sans-serif; max-width: 600px;"><h2 style="color: #B91C1C;">Workshop Verification Update</h2><p>Dear <strong>${escapeHtml(ownerName)}</strong>,</p><p>Your workshop registration for <strong>${escapeHtml(workshopName)}</strong> (Ref: <strong>${escapeHtml(refId)}</strong>) could not be approved.</p><p><strong>Reason:</strong> ${escapeHtml(reason)}</p></div>`,
      },
      createdAt: admin.firestore.FieldValue.serverTimestamp(),
    });
  }

  batch.set(db.collection("adminAuditLogs").doc(`audit_reg_reject_${refId}`), {
    actionType: "WORKSHOP_REGISTRATION_REJECTED",
    referenceNumber: refId,
    workshopName,
    ownerEmail: cleanEmail,
    reason,
    actorUid: request.auth?.uid,
    createdAt: admin.firestore.FieldValue.serverTimestamp(),
  });

  await batch.commit();
  return { success: true, referenceNumber: refId, status: "REJECTED" };
});

export const onWorkshopRegistrationCreated = onDocumentCreated(
  { document: "workshopRegistrations/{refId}", database: FIRESTORE_DATABASE_ID },
  async (event) => {
    const snap = event.data;
    if (!snap) return;
    const data = snap.data() || {};
    const refId = String(data.referenceNumber || event.params.refId || "").trim();
    const workshopName = String(data.workshopName || "Workshop").trim();
    const ownerName = String(data.ownerName || "Workshop Owner").trim();
    const cleanEmail = String(data.email || "").trim().toLowerCase();
    const phone = String(data.phone || "").trim();
    if (!refId || !cleanEmail) return;

    const db = getAppFirestore();
    const mailRef = db.collection("mail").doc(`reg_pending_${refId}`);
    const notifRef = db.collection("notifications").doc(`notif_wsreg_${refId}`);

    const [mailSnap, notifSnap] = await Promise.all([mailRef.get(), notifRef.get()]);
    const batch = db.batch();
    let hasWrites = false;

    if (!mailSnap.exists) {
      batch.set(mailRef, {
        to: [cleanEmail],
        referenceNumber: refId,
        type: "WORKSHOP_VERIFICATION_PENDING",
        message: {
          subject: `NandhiApp Workshop Verification Under Review — Ref ${refId}`,
          text: `Dear ${ownerName},\n\nThank you for registering "${workshopName}".\n\nVerification Reference Number: ${refId}\nRegistered Email: ${cleanEmail}\nRegistered Mobile: ${phone}\n\nYour workshop account is under Admin background verification.\n\nRegards,\nNandhiApp Team`,
          html: `<div style="font-family: Arial, sans-serif; max-width: 600px;"><h2 style="color: #B91C1C;">NandhiApp Workshop Verification Received</h2><p>Dear <strong>${escapeHtml(ownerName)}</strong>,</p><p>Thank you for registering <strong>${escapeHtml(workshopName)}</strong>.</p><p><strong>Verification Reference Number:</strong> ${escapeHtml(refId)}</p><p>Your account is currently under background verification by our Admin team.</p></div>`,
        },
        createdAt: admin.firestore.FieldValue.serverTimestamp(),
      });
      hasWrites = true;
    }

    if (!notifSnap.exists) {
      batch.set(notifRef, {
        id: `notif_wsreg_${refId}`,
        recipientRole: "ADMIN",
        recipientUserId: "admin_broadcast",
        title: "New Workshop Verification Request",
        message: `${workshopName} (Owner: ${ownerName}, ${cleanEmail}) submitted for background verification. Ref: ${referenceNumberOr(refId)}`,
        type: "APPROVAL",
        referenceNumber: refId,
        isRead: false,
        timestamp: "Just now",
        createdAt: admin.firestore.FieldValue.serverTimestamp(),
      });
      hasWrites = true;
    }

    if (hasWrites) await batch.commit();
  }
);

function referenceNumberOr(refId: string): string {
  return refId;
}

export const onWorkshopRegistrationUpdated = onDocumentUpdated(
  { document: "workshopRegistrations/{refId}", database: FIRESTORE_DATABASE_ID },
  async (event) => {
    const before = event.data?.before?.data() || {};
    const after = event.data?.after?.data() || {};
    if (String(before.status || "").toUpperCase() === String(after.status || "").toUpperCase()) return;
    const nextStatus = String(after.status || "").toUpperCase();
    const refId = String(after.referenceNumber || event.params.refId || "").trim();
    const cleanEmail = String(after.email || "").trim().toLowerCase();
    const ownerName = String(after.ownerName || "Workshop Owner").trim();
    const workshopName = String(after.workshopName || "Workshop").trim();
    if (!refId || !cleanEmail) return;

    const db = getAppFirestore();
    if (nextStatus === "APPROVED") {
      const mailRef = db.collection("mail").doc(`reg_approved_${refId}`);
      if (!(await mailRef.get()).exists) {
        await mailRef.set({
          to: [cleanEmail],
          referenceNumber: refId,
          type: "WORKSHOP_VERIFICATION_APPROVED",
          message: {
            subject: `NandhiApp Workshop Account Approved & Live — Ref ${refId}`,
            text: `Dear ${ownerName},\n\nYour workshop "${workshopName}" (Ref: ${refId}) is approved and live online.\n\nRegards,\nNandhiApp Team`,
            html: `<div style="font-family: Arial, sans-serif; max-width: 600px;"><h2 style="color: #15803D;">Workshop Account Approved &amp; Live!</h2><p>Dear <strong>${escapeHtml(ownerName)}</strong>,</p><p>Your workshop <strong>${escapeHtml(workshopName)}</strong> (Ref: <strong>${escapeHtml(refId)}</strong>) is now live online on NandhiApp.</p></div>`,
          },
          createdAt: admin.firestore.FieldValue.serverTimestamp(),
        });
      }
    } else if (nextStatus === "REJECTED") {
      const reason = String(after.rejectionReason || "Verification criteria not met.").trim();
      const mailRef = db.collection("mail").doc(`reg_rejected_${refId}`);
      if (!(await mailRef.get()).exists) {
        await mailRef.set({
          to: [cleanEmail],
          referenceNumber: refId,
          type: "WORKSHOP_VERIFICATION_REJECTED",
          message: {
            subject: `NandhiApp Workshop Verification Update — Ref ${refId}`,
            text: `Dear ${ownerName},\n\nYour workshop registration for "${workshopName}" (Ref: ${refId}) could not be approved.\nReason: ${reason}`,
            html: `<div style="font-family: Arial, sans-serif; max-width: 600px;"><h2 style="color: #B91C1C;">Workshop Verification Update</h2><p>Dear <strong>${escapeHtml(ownerName)}</strong>,</p><p>Your workshop registration for <strong>${escapeHtml(workshopName)}</strong> (Ref: <strong>${escapeHtml(refId)}</strong>) could not be approved. Reason: ${escapeHtml(reason)}</p></div>`,
          },
          createdAt: admin.firestore.FieldValue.serverTimestamp(),
        });
      }
    }
  }
);

/**
 * Provisions or updates a Firebase Auth login + `/users/{uid}` + custom claims for a
 * workshop staff/mechanic added/edited in HRMS (`workshopEmployees`), so staff can sign in
 * on any device with their own Email/Password or Phone OTP and access their assigned workshop.
 */
export const provisionWorkshopStaffAccess = onCall({ cors: true }, async (request) => {
  if (!request.auth) {
    throw new HttpsError("unauthenticated", "Authentication required.");
  }

  const db = getAppFirestore();
  const callerUid = request.auth.uid;
  const body = (request.data || {}) as {
    workshopId?: string;
    employeeId?: string;
    name?: string;
    email?: string;
    phone?: string;
    employeeRole?: string;
    isActive?: boolean;
  };

  const workshopId = String(body.workshopId || "").trim();
  const employeeId = String(body.employeeId || "").trim();
  const staffName = String(body.name || "").trim();
  const cleanEmail = String(body.email || "").trim().toLowerCase();
  const rawPhone = String(body.phone || "").trim();
  const employeeRole = String(body.employeeRole || "TECHNICIAN").trim().toUpperCase();
  const isActive = body.isActive !== false;

  if (!workshopId || !employeeId) {
    throw new HttpsError("invalid-argument", "workshopId and employeeId are required.");
  }

  const [callerAuth, callerUserSnap, wsSnap, callerEmpSnap] = await Promise.all([
    admin.auth().getUser(callerUid),
    db.collection("users").doc(callerUid).get(),
    db.collection("workshops").doc(workshopId).get(),
    db.collection("workshopEmployees").doc(callerUid).get(),
  ]);
  const callerUser = callerUserSnap.data() || {};
  const wsData = wsSnap.data() || {};
  const callerEmp = callerEmpSnap.data() || {};
  const callerRole = String(callerUser.role || "").trim().toUpperCase();
  const callerClaimRole = String(callerAuth.customClaims?.role || "").trim().toLowerCase();
  const isCallerAdmin =
    isRootAdminEmail(callerAuth.email || "") || callerRole === "ADMIN" || callerClaimRole === "admin";
  const isCallerPartner =
    ((callerRole === "WORKSHOP_PARTNER" || callerClaimRole === "partner") &&
      String(callerUser.workshopId || callerAuth.customClaims?.workshopId || "") === workshopId) ||
    String(wsData.ownerUserId || "") === callerUid;
  const isCallerManager =
    callerEmpSnap.exists &&
    String(callerEmp.workshopId || "") === workshopId &&
    callerEmp.isActive !== false &&
    ["OWNER", "MANAGER", "FLOOR_SUPERVISOR"].includes(String(callerEmp.role || "").toUpperCase());

  if (!isCallerAdmin && !isCallerPartner && !isCallerManager) {
    throw new HttpsError("permission-denied", "Only Admin, Workshop Owner, or Manager can provision staff access.");
  }

  const empRef = db.collection("workshopEmployees").doc(employeeId);
  const empSnap = await empRef.get();
  const existingEmp = empSnap.data() || {};

  let normPhoneE164 = "";
  let normDigits10 = "";
  if (rawPhone) {
    try {
      const n = normalizePhoneVariants(rawPhone);
      normPhoneE164 = n.e164;
      normDigits10 = n.digits10;
    } catch {
      normPhoneE164 = "";
    }
  }

  if (!cleanEmail && !normPhoneE164) {
    return { success: true, provisioned: false, reason: "Email or valid mobile number required for login provisioning." };
  }

  let staffAuth: admin.auth.UserRecord | null = null;
  let createdNewAuth = false;
  let tempPassword = "";

  const existingAuthUid = String(existingEmp.authUid || "").trim();
  if (existingAuthUid) {
    try {
      staffAuth = await admin.auth().getUser(existingAuthUid);
    } catch {
      staffAuth = null;
    }
  }
  if (!staffAuth && cleanEmail) {
    try {
      staffAuth = await admin.auth().getUserByEmail(cleanEmail);
    } catch {
      staffAuth = null;
    }
  }
  if (!staffAuth && normPhoneE164) {
    try {
      staffAuth = await admin.auth().getUserByPhoneNumber(normPhoneE164);
    } catch {
      staffAuth = null;
    }
  }

  if (!staffAuth && isActive) {
    tempPassword = `Nandhi@${(normDigits10 || employeeId).slice(-4)}#${Math.floor(1000 + Math.random() * 9000)}`;
    staffAuth = await admin.auth().createUser({
      ...(cleanEmail ? { email: cleanEmail, emailVerified: true } : {}),
      ...(normPhoneE164 ? { phoneNumber: normPhoneE164 } : {}),
      ...(staffName ? { displayName: staffName } : {}),
      password: tempPassword,
      disabled: false,
    });
    createdNewAuth = true;
  } else if (staffAuth) {
    const updatePayload: admin.auth.UpdateRequest = { disabled: !isActive };
    if (staffName && staffAuth.displayName !== staffName) updatePayload.displayName = staffName;
    if (cleanEmail && staffAuth.email?.toLowerCase() !== cleanEmail) updatePayload.email = cleanEmail;
    if (normPhoneE164 && staffAuth.phoneNumber !== normPhoneE164) {
      try {
        await admin.auth().updateUser(staffAuth.uid, { phoneNumber: normPhoneE164 });
      } catch {
        // Ignore if phone number is already attached to another Auth record
      }
    }
    await admin.auth().updateUser(staffAuth.uid, updatePayload);
  }

  if (!staffAuth) {
    return { success: true, provisioned: false, reason: "Staff is inactive and has no linked Auth user." };
  }

  const staffUid = staffAuth.uid;
  const staffUserSnap = await db.collection("users").doc(staffUid).get();
  const staffUserData = staffUserSnap.data() || {};
  const existingStaffRole = normalizeAccountRole(staffUserData.role);
  if (existingStaffRole === "CUSTOMER") {
    throw new HttpsError(
      "failed-precondition",
      "This email or mobile number is already registered as a Customer account and cannot be linked to Workshop Staff."
    );
  }

  const isOwnerOrManagerRole = ["OWNER", "MANAGER", "FLOOR_SUPERVISOR"].includes(employeeRole);
  const userRoleValue =
    existingStaffRole === "ADMIN"
      ? "ADMIN"
      : existingStaffRole === "WORKSHOP_PARTNER" || isOwnerOrManagerRole
        ? "WORKSHOP_PARTNER"
        : "WORKSHOP_STAFF";
  const claimRoleValue =
    userRoleValue === "ADMIN" ? "admin" : userRoleValue === "WORKSHOP_PARTNER" ? "partner" : "WORKSHOP_STAFF";

  const claims: Record<string, unknown> = {
    ...(staffAuth.customClaims || {}),
    role: claimRoleValue,
    workshopId,
    employeeId,
    employeeRole,
    partnerApproved: isActive,
  };
  await admin.auth().setCustomUserClaims(staffUid, claims);

  const workshopName = String(wsData.name || body.workshopId || "").trim();
  await db.collection("users").doc(staffUid).set(
    {
      uid: staffUid,
      name: staffName || String(staffUserData.name || staffAuth.displayName || "Workshop Staff"),
      ...(cleanEmail ? { email: cleanEmail } : {}),
      ...(normPhoneE164 ? { phone: normPhoneE164 } : {}),
      role: userRoleValue,
      workshopId,
      workshopName,
      employeeId,
      employeeRole,
      isActive,
      partnerApproved: isActive,
      ...(staffUserData.createdAt ? {} : { createdAt: admin.firestore.FieldValue.serverTimestamp() }),
      updatedAt: admin.firestore.FieldValue.serverTimestamp(),
    },
    { merge: true }
  );

  await empRef.set(
    {
      authUid: staffUid,
      loginProvisioned: true,
      updatedAt: admin.firestore.FieldValue.serverTimestamp(),
    },
    { merge: true }
  );

  await db.collection("staff_access").doc(employeeId).set(
    {
      id: employeeId,
      employeeId,
      workshopId,
      workshopName,
      authUid: staffUid,
      name: staffName || String(staffUserData.name || staffAuth.displayName || "Workshop Staff"),
      ...(cleanEmail ? { email: cleanEmail } : {}),
      ...(normPhoneE164 ? { phone: normPhoneE164 } : {}),
      role: employeeRole,
      userRole: userRoleValue,
      isActive,
      updatedAt: admin.firestore.FieldValue.serverTimestamp(),
    },
    { merge: true }
  );

  if (cleanEmail) {
    await db
      .collection("email_mappings")
      .doc(safeEmailMappingKey(cleanEmail))
      .set(
        {
          uid: staffUid,
          email: cleanEmail,
          role: userRoleValue,
          workshopId,
          updatedAt: admin.firestore.FieldValue.serverTimestamp(),
        },
        { merge: true }
      );
  }
  if (normPhoneE164 && normDigits10) {
    const phoneMap = {
      uid: staffUid,
      phone: normPhoneE164,
      ...(cleanEmail ? { email: cleanEmail } : {}),
      linkedAt: admin.firestore.FieldValue.serverTimestamp(),
    };
    await Promise.all([
      db.collection("phone_mappings").doc(normPhoneE164).set(phoneMap, { merge: true }),
      db.collection("phone_mappings").doc(normDigits10).set(phoneMap, { merge: true }),
    ]);
  }

  return {
    success: true,
    provisioned: true,
    staffUid,
    workshopId,
    employeeId,
    employeeRole,
    created: createdNewAuth,
    ...(createdNewAuth && tempPassword ? { tempPassword } : {}),
  };
});

/**
 * Resolves an authenticated Email/Password or Google sign-in into a Workshop Staff session
 * if the user matches an active `workshopEmployees` record (by authUid, email, or phone).
 */
export const resolveWorkshopStaffSession = onCall({ cors: true }, async (request) => {
  if (!request.auth) {
    throw new HttpsError("unauthenticated", "Authentication required.");
  }

  const db = getAppFirestore();
  const uid = request.auth.uid;
  const authUser = await admin.auth().getUser(uid);
  const emailLower = String(authUser.email || "").trim().toLowerCase();
  const phoneE164 = String(authUser.phoneNumber || "").trim();

  let empDoc: FirebaseFirestore.QueryDocumentSnapshot | FirebaseFirestore.DocumentSnapshot | null = null;
  const byAuthSnap = await db.collection("workshopEmployees").where("authUid", "==", uid).limit(3).get();
  empDoc = byAuthSnap.docs.find((d) => d.data()?.isActive !== false) || null;

  if (!empDoc && emailLower) {
    const byEmailSnap = await db.collection("workshopEmployees").where("email", "==", emailLower).limit(3).get();
    empDoc = byEmailSnap.docs.find((d) => d.data()?.isActive !== false) || null;
  }
  if (!empDoc && phoneE164) {
    const byPhoneSnap = await db.collection("workshopEmployees").where("phone", "==", phoneE164).limit(3).get();
    empDoc = byPhoneSnap.docs.find((d) => d.data()?.isActive !== false) || null;
  }

  if (!empDoc) {
    return { authorized: false };
  }

  const empData = empDoc.data() || {};
  const workshopId = String(empData.workshopId || "").trim();
  const employeeRole = String(empData.role || "TECHNICIAN").trim().toUpperCase();
  if (!workshopId) {
    return { authorized: false };
  }

  const wsSnap = await db.collection("workshops").doc(workshopId).get();
  const wsData = wsSnap.exists ? wsSnap.data() || null : null;
  const workshopName = String(wsData?.name || "").trim();

  const isOwnerOrManagerRole = ["OWNER", "MANAGER", "FLOOR_SUPERVISOR"].includes(employeeRole);
  const userRoleValue = isOwnerOrManagerRole ? "WORKSHOP_PARTNER" : "WORKSHOP_STAFF";
  const claimRoleValue = isOwnerOrManagerRole ? "partner" : "WORKSHOP_STAFF";

  const claims: Record<string, unknown> = {
    ...(authUser.customClaims || {}),
    role: claimRoleValue,
    workshopId,
    employeeId: empDoc.id,
    employeeRole,
    partnerApproved: true,
  };
  await admin.auth().setCustomUserClaims(uid, claims);

  await db.collection("users").doc(uid).set(
    {
      uid,
      name: String(empData.name || authUser.displayName || "Workshop Staff").trim(),
      ...(emailLower ? { email: emailLower } : {}),
      ...(phoneE164 ? { phone: phoneE164 } : {}),
      role: userRoleValue,
      workshopId,
      workshopName,
      employeeId: empDoc.id,
      employeeRole,
      isActive: true,
      partnerApproved: true,
      updatedAt: admin.firestore.FieldValue.serverTimestamp(),
    },
    { merge: true }
  );

  await db.collection("workshopEmployees").doc(empDoc.id).set(
    { authUid: uid, loginProvisioned: true, updatedAt: admin.firestore.FieldValue.serverTimestamp() },
    { merge: true }
  );

  await db.collection("staff_access").doc(empDoc.id).set(
    {
      id: empDoc.id,
      employeeId: empDoc.id,
      workshopId,
      workshopName,
      authUid: uid,
      name: String(empData.name || authUser.displayName || "Workshop Staff").trim(),
      ...(emailLower ? { email: emailLower } : {}),
      ...(phoneE164 ? { phone: phoneE164 } : {}),
      role: employeeRole,
      userRole: userRoleValue,
      isActive: true,
      updatedAt: admin.firestore.FieldValue.serverTimestamp(),
    },
    { merge: true }
  );

  const customToken = await admin.auth().createCustomToken(uid, claims);
  return {
    authorized: true,
    uid,
    role: userRoleValue,
    workshopId,
    workshopName,
    employeeId: empDoc.id,
    employeeRole,
    name: String(empData.name || authUser.displayName || "Workshop Staff").trim(),
    workshop: wsData,
    customToken,
  };
});
