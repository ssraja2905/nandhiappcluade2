# NandhiApp — Cross-Platform Flutter App (Android APK & iOS IPA)

Complete **Flutter** implementation of **NandhiApp** (*"Everything Automotive. One App"*), engineered with full feature parity across **Customer**, **Workshop Partner (CRM / ERP / HRMS Pro)**, **Online Shop**, and **Admin Master** portals, targeting both **Android** and **iOS** from a single shared Dart codebase.

---

## 1. Architecture & Native Platform Bridges

- **Shared Cross-Platform Bridge** (`lib/utils/platform_bridge.dart`, with backwards-compatible wrapper in `lib/utils/ios_native_bridge.dart`):
  - **Android** (`android/app/src/main/kotlin/com/kenvira/nandhiapp/MainActivity.kt` + `FileProvider` in `res/xml/file_paths.xml`): `LocationManager` GPS lookup, installed UPI app detection & checkout (`tez://`, `phonepe://`, `paytmmp://`, `bhim://`, `upi://`), native FileProvider PDF/Excel/CSV share sheet, dialer, external maps, WhatsApp deep links, and MediaStore base64 image/file picking.
  - **iOS** (`ios/Runner/AppDelegate.swift`): `CoreLocation` (`CLLocationManager`) real-time GPS authorization & coordinates, `UIActivityViewController` native file & text share sheet, `UIApplication.shared` UPI/WhatsApp/Tel/Maps deep links, clipboard copy, and `PHPickerViewController` / `UIDocumentPickerViewController` pickers.
- **Zero-API-Key Interactive Nearby Workshop Map** (`NearbyWorkshopsMapWidget` in `lib/widgets/brand_widgets.dart`):
  - Pan & zoom Tamil Nadu map (`InteractiveViewer` + `CustomPaint`) using real device GPS coordinates + Haversine distances (`LocationUtils`), live blue user location pin, clickable workshop markers with workshop name & live `km` distance, interactive callout card, turn-by-turn Apple Maps / Google Maps launch, and direct booking navigation.
- **No Dummy Controls**: Every button, dialog, filter, sort, pagination control, PDF generator, Excel/CSV importer/exporter, and state transition routes to live state updates in `NandhiRepository`, `AuthViewModel`, `AppViewModel`, and `ShopViewModel`.

---

## 2. Feature Summary Across All Roles

### Authentication & Onboarding
- Animated obsidian-crimson `NandhiStartupSplashScreen` (`3.4s`) + tap header logo badge anytime to replay splash cleanly.
- Sign In / Create Account tabs, Role selector (`Customer`, `Workshop`, `Admin`), Email/Password & Mobile OTP (with 60s resend countdown & number editing), Forgot Password reset dialog, Google/Apple sign-in handlers, and 1-tap role logins.

### Customer Portal & Service Marketplace
- **Top Bar**: Logo splash replay badge, City/Pincode & GPS location picker (`LocationUtils.tamilNaduCities`), live **Shop Cart** count badge (AI icon removed from top header; AI Diagnostics accessible from Home quick actions), SOS emergency call, and Light/Dark theme switch.
- **Home**: Vehicle Passport & switcher, instant search across workshops & services, live booking tracker, urgent maintenance reminders, promotional verified workshop offers, service categories grid, nearby workshops + interactive Map shortcut, and notifications center.
- **Explore Workshops**: List / Interactive Map segmented toggle, GPS refresh chip, Doorstep Pickup & Rating 4.5+ filters, sort by Distance / Rating / Price, and multi-service selection -> `BookingFlowScreen`.
- **Booking & Tracking**: Vehicle selector, holiday/working-day validation, workshop-configured time slots, doorstep pickup with Tamil Nadu locality autocomplete, coupon application, Pay at Workshop / Live UPI App Switch / Razorpay checkout, live status timeline, Reschedule dialog, Workshop Extra Estimate Approve/Decline, GST PDF Tax Invoice viewer & share, and multi-criteria Workshop Review.
- **Secondary Screens**: My Garage (Vahan lookup + Add/Edit/Primary/Delete), Rewards Wallet (UPI top-up, scratch cards, coupon copy), AI Vehicle Diagnostics, Customer Profile (Edit Profile, Service Bookings, Shop Orders, Saved Wishlist, 24x7 Support, Light/Dark contrast-safe `NandhiLogoBadge`).

### Online Shop (Amazon / Flipkart Style)
- **Shop Home**: Pull-to-refresh skeletons, search bar, promotional banner carousel (category/product/search routing), category grid, **Deals**, **New Arrivals**, **Best Sellers**, and strict `"No products yet"` empty state.
- **Catalog**: Search, Wishlist mode, Sort bottom sheet (`Relevance`, `Price Low-High`, `Price High-Low`, `Newest`, `Best Sellers`), Filters bottom sheet (Category, Multi-brand, Max Price, Rating, Discount %, In Stock Only) with active `InputChip` removal & Clear All, and 20-per-page `Load More` pagination.
- **Product Detail**: Pinch-to-zoom swipe image gallery, SKU/HSN/GST rate note, variant pills, quantity stepper capped by stock & `maxOrderQuantity`, **Add to Cart**, isolated **Buy Now** checkout, specifications table, compatible vehicles, store delivery/return policy, real reviews + Write Review, wishlist toggle, and Related Products.
- **Cart, Checkout & Orders**: Price/stock drift notices, qty steppers, Save for Later / Move to Cart, coupon apply/remove, GST/delivery breakdown, Delivery Address Add/Edit/Delete (6-digit pincode & 10-digit phone validation), Standard/Express delivery, Razorpay & UPI payment with retry on failure, 5-step order status timeline, cancel before dispatch w/ stock restoration, and native GST PDF Tax Invoice download/share (`ShopInvoicePdfGenerator`).

### Workshop Partner & Early Version CRM / ERP / HRMS (`PRO`)
- **Dashboard & Bookings**: KPI summary, search & status filter tabs, strict **Job Card Verification Gate** before `Vehicle Received`, payment guard before `Delivered & Closed`, Advisor assignment, Extra Estimate builder, branded A4 Job Card PDF + WhatsApp share (`JobCardPdfGenerator`), and Cancel w/ Remarks + 4-second **REVERT** banner.
- **Services, Offers & Availability**: Add/Edit Services & Promotional Offers (admin approval pushes approved offers to #1 in customer view), Working Days toggles, Time Slots CRUD, and Holiday Date blocker.
- **Profile & Settlements**: Base64 workshop logo upload, manual tap-to-drop + GPS Workshop Location Pin persistence, Verified Facilities checkboxes, Banking & UPI editor, and Payout Withdrawal requests.
- **CRM / ERP / HRMS Pro**: Customers CRUD + Customer 360 sheet, Inquiry Leads w/ 1-tap Convert to Booking, Service Reminders w/ WhatsApp & Call tracking, Customer Feedback replies, Bays allocation/release, Walk-In Job Cards w/ spare part deduction & labor items & PDF WhatsApp, Inventory stock +/- adjustments, Suppliers & Purchase Orders, Expenses log, Staff Check-In/Out attendance, and Leave Apply/Approve/Reject.

### Admin Master Portal
- Categorized 2-tier tabs (`Operations`, `Shop`, `Finance`, `Governance`) with swipe navigation:
  - **Approvals Queue**, **Workshops Directory** (Add/Edit, Dossier w/ bank details reveal, per-workshop service controls, Activate/Deactivate, Delete guard), **Shop Orders Fulfillment**, **Shop Products** (scroll-to-top fix, full specs/vehicles/image editor, **Excel `.xlsx`/`.csv` Import & Export + Sample Viewer**, `ProductExcelHelper`), **Categories, Banners, Delivery/GST Config & Coupons**, **Settlements** (UTR ref confirmation or reject & refund), **Audit Trail**, **Broadcast Dispatcher**, and **Admin Profile**.

---

## 3. Building for Android & iOS

> **Note on Container Environment:** The AI Studio container does not include the `flutter` CLI, Android Emulator, or macOS Xcode toolchain locally. Use the included GitHub Actions CI workflows or build on a local machine with Flutter SDK `>=3.19` installed:

### Build Locally
```bash
cd flutter_nandhiapp
flutter pub get

# Android APK (Debug / Release)
flutter build apk --release

# iOS IPA (requires macOS + Xcode)
cd ios && pod install && cd ..
flutter build ipa --export-method development
```

### Build via GitHub Actions (Included)
- **Android APK**: `.github/workflows/build_android_apk.yml` (runs on `ubuntu-latest`, exports `app-release.apk`).
- **iOS IPA**: `.github/workflows/build_ios_ipa.yml` (runs on `macos-latest`, installs CocoaPods, runs `flutter analyze` and produces `.ipa` artifacts).
