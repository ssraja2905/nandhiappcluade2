# NandhiApp – Firebase / Firestore / Google Cloud go-live guide
Project: `kenvira-nandhiapp` · Firestore database: `nandhiapp-prod-db` (named database) · Functions region: `us-central1`

## 0. Prerequisites
- Firebase project on the **Blaze** plan (needed for Cloud Functions and Secret Manager).
- Node 22, `npm i -g firebase-tools`, `firebase login`, `firebase use kenvira-nandhiapp`.

## 1. Firestore database (once)
Console -> Firestore -> Create database -> **Database ID `nandhiapp-prod-db`**, Native mode,
location `asia-south1` (Mumbai; cannot be changed later), production mode.
CLI alternative: `gcloud firestore databases create --database=nandhiapp-prod-db --location=asia-south1 --project=kenvira-nandhiapp`

## 2. Deploy rules + indexes (every rules/index change)
    firebase deploy --only firestore:rules,firestore:indexes --project kenvira-nandhiapp
    firebase deploy --only storage --project kenvira-nandhiapp
Wait until the 35 composite indexes show "Enabled" (Firestore -> Indexes) before testing queries.

## 3. Secrets then Cloud Functions
    firebase functions:secrets:set PAYMENT_GATEWAY_KEY        # Razorpay key id
    firebase functions:secrets:set PAYMENT_GATEWAY_SECRET     # Razorpay key secret
    firebase functions:secrets:set PAYMENT_WEBHOOK_SECRET
    firebase functions:secrets:set SMS_GATEWAY_KEY            # any placeholder if unused
    firebase functions:secrets:set WHATSAPP_API_TOKEN         # any placeholder if unused
    firebase functions:secrets:set VAHAN_API_KEY              # any placeholder if unused
    cd functions && npm ci && npm run build && cd ..
    firebase deploy --only functions --project kenvira-nandhiapp
Confirm `deleteMyAccount` appears in Console -> Functions (required for account deletion).
Razorpay dashboard -> Webhooks: point to the deployed payments webhook URL with the same webhook secret.

## 4. Authentication (Console -> Authentication -> Sign-in method)
- Enable **Email/Password**, **Phone**, **Google**. Anonymous is now disabled in `firebase.json` (the app does not use it).
- Phone: Settings -> SMS region policy -> allow **India (IN)**; add **test phone numbers** (+ fixed codes) for Google/Apple reviewers.
- Settings -> Authorized domains: add `www.nandhiapp.co.in`, `nandhiapp.co.in`.
- Project settings -> your Android apps -> add SHA-1 and SHA-256 for: debug key, upload key, **Play App Signing key** (Play Console -> App integrity). Re-download `google-services.json` if you use it.
- iOS: upload the APNs Auth Key (.p8) in Project settings -> Cloud Messaging.
- First admin: sign in once with the verified platform admin account so the server assigns the `admin` claim; create partner/admin accounts only from the Admin panel afterwards.

## 5. Google Cloud Console -> APIs & Services -> Credentials
- Maps key: restrict by Android package + SHA-1 / iOS bundle ID and to Maps SDK for Android/iOS only.
- Firebase web/REST `apiKey` used by the Flutter app (REST client sends no app-identity headers): **do not** use Android/iOS app restrictions on this key or sign-in breaks.
  Restrict by API instead: Identity Toolkit API, Token Service API, Cloud Firestore API (+ Cloud Functions / FCM if used).
- Enable APIs: Cloud Firestore, Identity Toolkit, Cloud Functions, Cloud Run, Secret Manager, Cloud Build, Artifact Registry, Firebase Cloud Messaging, Maps SDK Android/iOS, Places (if used).
- Set a **budget alert** (Billing -> Budgets) because Firestore reads are billed.

## 6. App Check (Console -> App Check)
Register Android (Play Integrity), iOS (App Attest) and the reCAPTCHA key. Start in **Monitor** mode.
Do NOT enforce Firestore/Storage/Functions until the Flutter REST client sends App Check tokens (it currently does not) -
enforcing now would block the Flutter app. Native Android already sends tokens.

## 7. Real-time sync behaviour (what to expect)
- **Native Android app:** Firestore snapshot listeners = true real time (changes appear in about a second on every signed-in device).
- **Flutter app (iOS and Flutter Android):** REST polling every **10 s** plus an immediate sync after each local change.
  Edit `Duration(seconds: 10)` in `nandhi_repository.dart` (`_startCloudAutoSyncTimer`) to trade freshness against Firestore read cost.
- Data is partitioned by the signed-in Firebase UID / role claim, so each login sees only its own bookings, garage, wallet and (for partners) workshop data.
- Offline edits are queued and flushed on the next sync.

## 8. Live test checklist (two devices)
1. Device A: customer login -> add vehicle -> book a service. Device B: partner login -> booking appears (<=10 s Flutter, ~1 s native).
2. Partner changes status -> customer device updates and receives a push notification.
3. Customer logs in on a second phone with the same account -> same vehicles/bookings/wallet.
4. Admin approves a workshop -> it appears in customer Explore.
5. Profile -> Delete My Account -> account removed in Authentication and `users/{uid}` gone in Firestore; bookings kept anonymised.
6. Firestore -> Usage tab: reads per day stay within your budget.
