# NandhiApp – Store Submission Notes (Google Play & Apple App Store)

## Notes for App Review (paste into App Store Connect "Notes" and Play Console "App access")

NandhiApp is a marketplace for booking physical vehicle services from partner workshops and buying
physical auto parts. All payments (Razorpay / UPI) are for real-world goods and services
(Apple Guideline 3.1.5(a); Google Play physical goods & services). No digital goods or in-app
currency are sold. Wallet credits and rewards are earned through referrals/offers and cannot be purchased.

- Customer demo account: `<email>` / `<password>` (pre-populated vehicle and booking, no 2FA).
- Workshop Partner demo account: `<email>` / `<password>` (partner accounts are normally approved after GSTIN/licence verification).
- Admin tools are internal and require authorised credentials issued by the NandhiApp team.
- SOS button dials the support helpline 77080 44044. Location is used only to show nearby workshops.
- Account deletion: Profile -> "Delete My Account" (deletes the sign-in account and personal data in-app;
  bookings/invoices are retained without personal details for tax records).
- Sign-in: mobile OTP (Firebase Phone Auth), email/password, Google, and Sign in with Apple (iOS).

## Google Play – Data safety (declare all)
Phone number, email, name, precise location, photos, vehicle details, order/purchase history,
user ID / device ID (FCM token), payment info (processed by Razorpay), crash/diagnostics (if enabled),
AI prompts (Firebase AI Logic / Gemini). Data is encrypted in transit; users can request deletion
(in-app + web: https://www.nandhiapp.co.in/delete-account).

## Pre-submission checklist
- [ ] Upload `store_metadata/website/privacy.html` as https://www.nandhiapp.co.in/privacy (replaces the placeholder). Re-check it matches your Data Safety / App Privacy answers.
- [x] Web account-deletion page live at https://www.nandhiapp.co.in/delete-account - paste it into Play Console -> Data safety -> Delete account URL.
- [ ] Release signing keystore configured; set `REQUIRE_RELEASE_SIGNING=true` in the Play upload workflow.
- [ ] Rotate any credential that was ever committed or shipped in a build (e.g. old SMS-provider tokens).
- [ ] Restrict Maps / Firebase API keys (package + SHA-1, iOS bundle ID) in Google Cloud.
- [ ] Deploy Cloud Functions (`firebase deploy --only functions`) so `deleteMyAccount` exists before review.
- [ ] Add Play App Signing SHA-1/SHA-256 to Firebase for Google sign-in.
- [ ] Play closed test (12 testers x 14 days) if using a new personal developer account.
- [ ] App Store age rating, App Privacy answers matching `PrivacyInfo.xcprivacy`, real screenshots.

## Open items (need testing / your input)
- [x] Sample/demo seed data removed: both apps now start empty and load real data from Firestore. Create your demo accounts + a test workshop in the live backend so reviewers see content.
- [ ] Optional verified links: see `store_metadata/well-known/` (needs Play App Signing SHA-256 and Apple Team ID).
- [ ] Test a release build with R8 enabled (native app) before uploading: login, maps, payments, push, invoices.
- [ ] Restore Credentials (Credential Manager) before April 2027; accessibility clean-up (48dp targets, VoiceOver labels).

## Demo accounts (create them with the script)
    cd functions && npm ci
    gcloud auth application-default login
    DEMO_PASSWORD='<strong password>' node scripts/seed-demo-accounts.js
Creates demo.customer@nandhiapp.co.in and demo.partner@nandhiapp.co.in plus an approved test workshop (4 services).
Also add Firebase test phone numbers (Authentication -> Sign-in method -> Phone) for reviewers who use OTP.

## Partner approval
`ensureWorkshopPartnerProfile` now refuses anyone who is not an admin or an already-approved partner. New partners register
(`submitWorkshopRegistration`), then an admin approves them (`approveWorkshopRegistration`). The demo partner is pre-approved by the seed script.
