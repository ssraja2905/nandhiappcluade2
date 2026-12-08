# Data Safety (Google Play) and App Privacy (Apple) – ready-to-enter answers
Prepared from what the code actually does. YOU must enter these in Play Console / App Store Connect (nobody else can submit them for you).
Re-check any "CONFIRM" row against your real setup before submitting - wrong answers are a top rejection cause.

## A. Google Play Console -> App content -> Data safety
**Does your app collect or share any of the required user data types?** Yes
**Is all of the user data collected by your app encrypted in transit?** Yes (HTTPS / Firebase)
**Do you provide a way for users to request that their data be deleted?** Yes
- Delete-account URL: https://www.nandhiapp.co.in/delete-account
- In-app: Profile -> Delete My Account
**Privacy policy URL:** https://www.nandhiapp.co.in/privacy  (must be the full app policy, not a placeholder)

| Data type | Collected | Shared | Required / optional | Purposes |
|---|---|---|---|---|
| Name | Yes | No | Required | App functionality, Account management |
| Email address | Yes | No | Required (email/Google/Apple login) | App functionality, Account management |
| Phone number | Yes | No | Required for OTP login / bookings | App functionality, Account management |
| User IDs (Firebase UID) | Yes | No | Required | App functionality, Account management |
| Address (saved service/pickup address) | Yes | No | Optional | App functionality |
| Precise location | Yes (foreground only) | No* | Optional | App functionality (nearby workshops) |
| Approximate location | Yes | No* | Optional | App functionality |
| Photos | Yes (user-selected) | No | Optional | App functionality |
| Purchase history (bookings, orders, invoices) | Yes | No | Required to book | App functionality |
| Other user-generated content (vehicle details, notes, reviews/feedback) | Yes | No | Optional | App functionality |
| Device or other IDs (FCM push token) | Yes | No | Required for notifications | App functionality |
| Crash logs / diagnostics | CONFIRM (only if Crashlytics/Analytics is on) | No | - | Analytics |
| Payment info (card/UPI details) | **No** - entered in Razorpay/UPI app, never received by NandhiApp | - | - | - |

\* Maps and Firebase act as service providers processing data on your behalf, which Play does not count as "sharing". Razorpay receives order/payment data to complete payments: if you prefer to be conservative, mark Purchase history as **Shared** with Razorpay for App functionality.
**AI features (native Android, Firebase AI Logic / Gemini):** user prompts are sent to Google to produce answers. Declare under "Other user-generated content" and mention it in the privacy policy. CONFIRM the feature is enabled in your release build.
**Not collected:** Health, Financial account numbers, Contacts, Calendar, Messages (SMS/email content), Audio, Files, Web browsing, Installed apps.
**Other declarations:** Not designed for children (target audience 18+). Ads: No ads. Government app: No. Financial features: no loans/crypto.
**Permissions to justify in Play Console:** Location (foreground only: nearby workshops), Camera / photo picker (vehicle & workshop photos), Notifications, Phone dialer (SOS/support call).

## B. Apple App Store Connect -> App Privacy
**Do you or your third-party partners collect data from this app?** Yes. **Tracking:** No (do not show the ATT prompt; no cross-app tracking, no data brokers).

| Apple data type | Linked to user | Used for tracking | Purpose |
|---|---|---|---|
| Contact Info: Name, Email Address, Phone Number | Yes | No | App Functionality |
| Contact Info: Physical Address (saved addresses) | Yes | No | App Functionality |
| Location: Precise Location | Yes | No | App Functionality |
| User Content: Photos or Videos | Yes | No | App Functionality |
| User Content: Other User Content (vehicle data, notes, feedback) | Yes | No | App Functionality |
| Identifiers: User ID, Device ID (push token) | Yes | No | App Functionality |
| Purchases: Purchase History | Yes | No | App Functionality |
| Diagnostics: Crash Data / Performance Data | CONFIRM (only if enabled) | No | App Functionality |
Payment Info: not collected by the app (Razorpay/UPI handle it). This matches `ios/Runner/PrivacyInfo.xcprivacy`.

**Other App Store Connect answers**
- Age rating: no mature content, no user-to-user chat, no unrestricted web access -> 4+ (answer the 2026 questionnaire honestly; "social features: none").
- Sign in with Apple: implemented (shown next to Google on iOS).
- Account deletion: in-app (Profile -> Delete My Account) + web page.
- Export compliance: HTTPS only -> ITSAppUsesNonExemptEncryption = NO (already set).
- Review notes + demo logins: see `STORE_SUBMISSION_NOTES.md`.
- Privacy Policy URL: https://www.nandhiapp.co.in/privacy ; Support URL: https://www.nandhiapp.co.in
