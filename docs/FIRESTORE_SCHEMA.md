# NandhiApp Firestore Data Schema (`kenvira-nandhiapp` / `nandhiapp-prod-db`)

All collections reside in Cloud Firestore database `nandhiapp-prod-db` under project `kenvira-nandhiapp`.

---

## 1. Workshops (`workshops/{workshopId}`)

| Field | Type | Required | Description |
| :--- | :--- | :---: | :--- |
| `id` | `string` | Yes | Unique workshop ID (e.g. `ws_1`, `ws_nwp_YYYYMMDD_XXXXXX`). |
| `name` | `string` | Yes | Workshop display name (2–120 chars). |
| `ownerName` | `string` | Yes | Owner / Managing Partner full name. |
| `ownerUserId` | `string` | Yes | Firebase Auth UID of the workshop owner (`request.auth.uid` on create; admin-locked on update). |
| `phone` | `string` | Yes | Primary contact phone (E.164 or 10-digit). |
| `email` | `string` | Yes | Workshop business email. |
| `address` | `string` | Yes | Full street address. |
| `locality` | `string` | No | Neighborhood / area name. |
| `city` | `string` | Yes | City (e.g. `Coimbatore`, `Chennai`). |
| `state` | `string` | Yes | State (default `Tamil Nadu`). |
| `pincode` | `string` | Yes | 6-digit postal PIN code. |
| `latitude` | `number` | Yes | WGS84 latitude (`-90..90`). |
| `longitude` | `number` | Yes | WGS84 longitude (`-180..180`). |
| `geohash` | `string` | No | Geohash for proximity search. |
| `distanceKm` | `number` | No | Computed distance from customer reference point. |
| `rating` | `number` | No | Average rating (`0..5`, admin/system-managed). |
| `reviewCount` | `integer` | No | Total reviews (`>= 0`, admin/system-managed). |
| `startingPrice` | `number` | No | Starting service price in INR. |
| `isVerified` | `boolean` | Yes | Admin-verified badge (`false` on client create). |
| `isOpen` | `boolean` | Yes | Live open/closed toggle. |
| `isActive` | `boolean` | Yes | Active workshop flag. |
| `isDoorstepAvailable` | `boolean` | No | Doorstep pickup/service toggle. |
| `openingHours` | `string` | No | Working hours label (e.g. `09:00 AM - 08:00 PM`). |
| `weeklyHolidays` | `string` | No | Weekly holiday label (e.g. `Sunday`). |
| `about` | `string` | No | Garage description (max 2000 chars). |
| `amenities` | `array<string>` | No | Verified facilities on site (e.g. `AC Customer Lounge`, `CCTV Live Bay`). |
| `verifiedFacilities` | `array<string>` | No | Optional verified facilities list. |
| `categories` | `array<string>` | No | Supported service categories. |
| `services` | `array<map>` | No | Embedded service summaries synced alongside subcollection `services`. |
| `offers` | `array<map>` | No | Active workshop offers/promotions. |
| `activeOfferText` | `string` | No | Highlighted offer banner text. |
| `gstNumber` | `string` | No | GSTIN (if registered). |
| `isGstVerified` | `boolean` | No | Admin-verified GST flag. |
| `isGstUnregistered` | `boolean` | No | Exempt/unregistered GST declaration. |
| `unsettledEarnings` | `number` | No | Pending payout balance in INR (admin/server-managed). |
| `approvalStatus` | `string` | Yes | `PENDING` \| `APPROVED` \| `REJECTED`. |
| `status` | `string` | Yes | `PENDING` \| `APPROVED` \| `REJECTED` \| `SUSPENDED` \| `ACTIVE` \| `INACTIVE`. |
| `approvedAt` | `timestamp\|string` | No | Approval timestamp. |
| `approvedBy` | `string` | No | Admin UID that approved the workshop. |
| `verificationReference` | `string` | No | Registration reference ID (`NWP-...`). |
| `bankingDetails` | `map` | No | `{ accountHolderName, bankName, accountNumber, ifscCode, branchName, upiId, isVerified }`. |
| `upiId` | `string` | No | Workshop UPI VPA. |
| `logoBase64` | `string` | No | Base64-encoded workshop logo (`<= 900000` bytes). |
| `logoUrl` | `string` | No | Firebase Storage HTTPS URL (`workshops/{workshopId}/logo/...`). |
| `workingDays` | `array<string>` | No | Active days of the week (max 7). |
| `availableTimeSlots` | `array<string>` | No | Enabled booking slots (max 32). |
| `disabledTimeSlots` | `array<string>` | No | Disabled booking slots (max 32). |
| `holidayDates` | `array<string>` | No | Specific closed dates (`YYYY-MM-DD`, max 366). |
| `isProEnabled` | `boolean` | No | CRM/ERP/HRMS Pro module flag (admin-managed). |
| `isShopEnabled` | `boolean` | No | Spare parts shop module flag (admin-managed). |
| `createdAt` | `timestamp` | Yes | Server creation timestamp. |
| `updatedAt` | `timestamp` | Yes | Server last-update timestamp. |

---

## 2. Services (`workshops/{workshopId}/services/{serviceId}`)

Subcollection under each `workshops/{workshopId}` document.

| Field | Type | Required | Description |
| :--- | :--- | :---: | :--- |
| `id` | `string` | Yes | Unique service ID. |
| `workshopId` | `string` | Yes | Parent `workshopId` (immutable). |
| `categoryId` | `string` | Yes | Service category ID (1–64 chars). |
| `name` | `string` | Yes | Service title (2–120 chars). |
| `description` | `string` | No | Service details (max 1000 chars). |
| `durationMinutes` | `integer` | Yes | Estimated duration (`5..14400`). |
| `standardPrice` | `integer` | Yes | Base price in INR (`0..1000000`). |
| `offerPrice` | `integer\|null` | No | Discounted price (`0..standardPrice`). |
| `effectivePrice` | `integer` | No | Final payable price (`0..standardPrice`). |
| `isAvailable` | `boolean` | Yes | Active toggle for customer booking. |
| `approvalStatus` | `string` | No | `PENDING` \| `APPROVED` \| `REJECTED`. |
| `rejectionReason` | `string\|null` | No | Optional rejection reason (max 500 chars). |
| `isDeleted` | `boolean` | No | Soft-delete flag. |
| `createdAt` | `timestamp` | Yes | Server creation timestamp (immutable). |
| `updatedAt` | `timestamp` | Yes | Server last-update timestamp. |

---

## 3. Users (`users/{uid}`)

| Field | Type | Required | Description |
| :--- | :--- | :---: | :--- |
| `id` | `string` | No | Optional mirror of `uid`. |
| `uid` | `string` | Yes | Firebase Auth UID (immutable). |
| `name` | `string` | Yes | Full name (synced with `ownerName` for workshop owners). |
| `email` | `string` | No | Lowercase email address. |
| `phone` | `string` | No | E.164 phone number (`+91...`). |
| `role` | `string` | Yes | `CUSTOMER` \| `WORKSHOP_PARTNER` \| `WORKSHOP_STAFF` \| `ADMIN`. |
| `workshopId` | `string\|null` | No | Assigned workshop ID for Partner/Staff accounts. |
| `workshopName` | `string` | No | Assigned workshop display name. |
| `employeeId` | `string` | No | Linked `workshopEmployees/{employeeId}` ID for staff. |
| `employeeRole` | `string` | No | `OWNER` \| `MANAGER` \| `SERVICE_ADVISOR` \| `TECHNICIAN` \| `INVENTORY_MANAGER` \| `ACCOUNTANT` \| `HELPER`. |
| `partnerApproved` | `boolean` | No | Approval status for partner/staff login. |
| `isActive` | `boolean` | No | Active account flag. |
| `photoUrl` | `string` | No | Avatar URL. |
| `fcmToken` | `string` | No | Latest Firebase Cloud Messaging token. |
| `createdAt` | `timestamp` | Yes | Server creation timestamp (immutable). |
| `updatedAt` | `timestamp` | Yes | Server last-update timestamp. |

---

## 4. HRMS Staff & Cloud Login Directory (`workshopEmployees/{employeeId}` & `staff_access/{employeeId}`)

- `workshopEmployees/{employeeId}` stores full HRMS profile (`workshopId`, `employeeId`, `name`, `role`, `phone`, `email`, `monthlySalary`, `commissionPercent`, `status`, `skills`, `shift`, `branchId`, `isActive`, `authUid`, `loginProvisioned`).
- `staff_access/{employeeId}` mirrors cloud login resolution metadata (`id`, `employeeId`, `workshopId`, `workshopName`, `authUid`, `name`, `email`, `phone`, `role`, `userRole`, `isActive`, `updatedAt`) managed by Cloud Functions `provisionWorkshopStaffAccess` and `resolveWorkshopStaffSession`.

---

## 5. Customer Garage Vehicles (`vehicles/{vehicleId}`)

Owned by `userId` / `customerId` / `ownerId` (`request.auth.uid`) or Admin. Supports full Add, Edit, Primary selection, and Delete with confirmation.

| Field | Type | Required | Description |
| :--- | :--- | :---: | :--- |
| `id` | `string` | Yes | Unique vehicle ID (`veh_...`). |
| `userId` | `string` | Yes | Owner Firebase Auth UID. |
| `customerId` | `string` | Yes | Customer Firebase Auth UID. |
| `regNumber` | `string` | Yes | Uppercase vehicle registration number. |
| `type` | `string` | Yes | `CAR` \| `SUV` \| `BIKE` \| `COMMERCIAL`. |
| `make` | `string` | Yes | Manufacturer (e.g. `Hyundai`, `Tata`). |
| `model` | `string` | Yes | Model name (e.g. `Creta`, `Nexon`). |
| `variant` | `string` | No | Trim/variant name. |
| `year` | `integer` | Yes | Manufacturing year. |
| `odometerKm` | `integer` | Yes | Current odometer reading in km. |
| `tyreSize` | `string` | No | Tyre specification (e.g. `205/60 R16`). |
| `fuelType` | `string` | Yes | `PETROL` \| `DIESEL` \| `CNG` \| `EV` \| `HYBRID`. |
| `lastServiceDate` | `string` | No | Last recorded service date. |
| `insuranceExpiryDate` | `string` | No | Insurance expiry date. |
| `pollutionExpiryDate` | `string` | No | PUC expiry date. |
| `isDefault` | `boolean` | Yes | Primary vehicle flag for bookings. |
| `updatedAt` | `timestamp` | Yes | Server last-update timestamp. |
