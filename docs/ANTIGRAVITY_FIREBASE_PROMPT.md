# Prompt for Antigravity (paste everything below the line)

---
You are my DevOps assistant. Configure the live Firebase / Google Cloud project for my app NandhiApp. I am already signed in to the Google account that owns the project; use my signed-in browser session and terminal. Work step by step and report after each step.

## Project facts
- Firebase / GCP project ID: `kenvira-nandhiapp` (project number 95313141951)
- Firestore **named** database ID: `nandhiapp-prod-db` (Native mode). Preferred location `asia-south1` (Mumbai) if it must be created.
- Cloud Functions region: `us-central1` (do not change)
- Android package / iOS bundle ID: `com.kenvira.nandhiapp`
- Repo root (this workspace) contains `firebase.json`, `firestore.rules`, `firestore.indexes.json`, `storage.rules`, `functions/`, and the guide `docs/FIREBASE_SETUP.md`.

## Hard safety rules
1. NEVER print, paste, commit or log passwords, API keys, secrets, service-account JSON or one-time codes. If a secret is needed, ask ME to type it into the secure prompt.
2. Ask for my confirmation before anything destructive or billable: deleting data/users/databases, changing billing, disabling APIs, enforcing App Check, or restricting API keys.
3. Do not edit app source code. Only configure the cloud console and deploy existing files.
4. If a step fails, show the error (with secrets removed) and propose a fix; do not guess.

## Tasks (in order)
1. **Verify access:** run `firebase use kenvira-nandhiapp` and confirm the project is on the Blaze plan.
2. **Firestore database:** confirm database `nandhiapp-prod-db` exists (Native mode). If missing, ask me, then create it in `asia-south1`.
3. **Deploy rules and indexes:**
   `firebase deploy --only firestore:rules,firestore:indexes --project kenvira-nandhiapp`
   then `firebase deploy --only storage --project kenvira-nandhiapp`. Wait until all composite indexes show Enabled.
4. **Secrets:** for each of PAYMENT_GATEWAY_KEY, PAYMENT_GATEWAY_SECRET, PAYMENT_WEBHOOK_SECRET, SMS_GATEWAY_KEY, WHATSAPP_API_TOKEN, VAHAN_API_KEY run `firebase functions:secrets:set <NAME>` and let ME enter each value (use the word `placeholder` for the unused ones: SMS_GATEWAY_KEY, VAHAN_API_KEY). The Razorpay values come from my Razorpay dashboard; the secret must only live in Secret Manager.
5. **Deploy functions:** `cd functions && npm ci && npm run build && cd ..` then `firebase deploy --only functions --project kenvira-nandhiapp`. Confirm these functions exist: `deleteMyAccount`, `ensureWorkshopPartnerProfile`, `submitWorkshopRegistration`, `approveWorkshopRegistration`, `verifyAdminSession`.
6. **Authentication (console):** enable providers Email/Password, Phone, Google, **Apple**; make sure **Anonymous is disabled**. Under Phone: SMS region policy -> allow India (IN); add Firebase **test phone numbers** (ask me for the numbers and fixed codes). Add authorized domains `www.nandhiapp.co.in` and `nandhiapp.co.in`.
7. **App fingerprints:** in Project settings -> Android app `com.kenvira.nandhiapp`, ensure SHA-1 and SHA-256 exist for debug, upload and the Play App Signing key (I will paste the Play App Signing fingerprints when asked).
8. **Apple / push:** in Project settings -> Cloud Messaging, check an APNs Authentication Key (.p8) is uploaded for the iOS app; if not, tell me what to upload.
9. **Google Cloud Console -> APIs & Services:** enable Cloud Firestore, Identity Toolkit, Token Service, Cloud Functions, Cloud Run, Cloud Build, Artifact Registry, Secret Manager, Firebase Cloud Messaging, Maps SDK for Android and iOS. Then review API keys: restrict the Maps key to the Android package + SHA-1 / iOS bundle ID and Maps SDKs only. For the Firebase `apiKey` used by the Flutter app, restrict by API ONLY (Identity Toolkit, Token Service, Cloud Firestore, Cloud Functions) - do NOT add Android/iOS application restrictions to that key. Show me the plan and ask before applying.
10. **App Check:** register the Android (Play Integrity) and iOS (App Attest) apps in **Monitor mode only**. Do NOT enforce Firestore, Storage or Functions.
11. **Budget alert:** create a Billing budget with email alerts at 50%, 90% and 100% (ask me for the monthly amount).
12. **Demo review accounts:** in `functions/`, with my Google application-default login, run
    `DEMO_PASSWORD=<ask me to type it> node scripts/seed-demo-accounts.js`
    and confirm in Authentication that `demo.customer@nandhiapp.co.in` and `demo.partner@nandhiapp.co.in` exist and that the Firestore doc `workshops/ws_demo_review` has approvalStatus APPROVED.
13. **Smoke test:** (a) sign in to the app with the demo customer, (b) confirm the demo workshop is listed, (c) book a service, (d) confirm the booking appears on the demo partner account, (e) open Profile -> Delete My Account on a throwaway test user and confirm the Auth user and `users/{uid}` document are removed.

## Final report
List each task as Done / Needs my input / Failed, with exact console links, and give me a short checklist of anything I must do by hand (Apple Developer portal -> enable "Sign in with Apple" for `com.kenvira.nandhiapp`; Play Console -> Data safety; App Store Connect -> App Privacy).
---
