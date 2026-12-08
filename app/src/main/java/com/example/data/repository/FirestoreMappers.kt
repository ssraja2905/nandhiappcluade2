package com.example.data.repository

import com.example.data.model.*
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue

// Parsing helpers

private inline fun <reified T : Enum<T>> safeEnum(raw: Any?, fallback: T): T {
  val s = (raw as? String)?.trim() ?: return fallback
  val compact = s.replace("_", "")
  return enumValues<T>().firstOrNull {
    it.name.equals(s, ignoreCase = true) || it.name.replace("_", "").equals(compact, ignoreCase = true)
  } ?: fallback
}

private fun Any?.asInt(default: Int = 0): Int = when (this) {
  is Number -> this.toInt()
  is String -> this.toIntOrNull() ?: default
  else -> default
}

private fun Any?.asDouble(default: Double = 0.0): Double = when (this) {
  is Number -> this.toDouble()
  is String -> this.toDoubleOrNull() ?: default
  else -> default
}

private fun Any?.asBool(default: Boolean = false): Boolean = when (this) {
  is Boolean -> this
  is String -> this.equals("true", ignoreCase = true)
  else -> default
}

private fun Any?.asStr(default: String = ""): String = this as? String ?: default

private fun Any?.asNullableStr(): String? = (this as? String)?.takeIf { it.isNotBlank() }

private fun Any?.asStrList(): List<String> =
  (this as? List<*>)?.mapNotNull { it?.toString() } ?: emptyList()

private fun Any?.asMapList(): List<Map<*, *>> =
  (this as? List<*>)?.mapNotNull { it as? Map<*, *> } ?: emptyList()

internal fun cleanMap(vararg pairs: Pair<String, Any?>): Map<String, Any> {
  val out = HashMap<String, Any>(pairs.size)
  for ((k, v) in pairs) {
    if (v != null) out[k] = v
  }
  return out
}

// Garage vehicles

fun Vehicle.toFirestoreMap(overrideOwnerUid: String? = null): Map<String, Any> {
  val owner = overrideOwnerUid?.takeIf { it.isNotBlank() }
    ?: userId.takeIf { it.isNotBlank() }
    ?: customerId
  return cleanMap(
    "id" to id,
    "userId" to owner,
    "customerId" to (customerId.ifBlank { owner }),
    "make" to make,
    "model" to model,
    "year" to year,
    "type" to type.name,
    "fuelType" to fuelType.name,
    "regNumber" to regNumber,
    "tyreSize" to tyreSize,
    "odometerKm" to odometerKm,
    "lastServiceDate" to lastServiceDate,
    "insuranceExpiryDate" to insuranceExpiryDate,
    "pollutionExpiryDate" to pollutionExpiryDate,
    "isDefault" to isDefault,
    "variant" to variant,
    "odometerUpdatedAt" to odometerUpdatedAt,
    "insuranceExpiry" to insuranceExpiry,
    "nextServiceDate" to nextServiceDate,
    "nextServiceKm" to nextServiceKm,
    "photos" to photos,
    "updatedAt" to FieldValue.serverTimestamp()
  )
}

fun Map<*, *>.toVehicle(fallbackId: String = ""): Vehicle = Vehicle(
  id = this["id"].asStr(fallbackId),
  make = this["make"].asStr(""),
  model = this["model"].asStr(""),
  year = this["year"].asInt(2023),
  type = safeEnum(this["type"], VehicleType.CAR),
  fuelType = safeEnum(this["fuelType"], FuelType.PETROL),
  regNumber = this["regNumber"].asStr(""),
  tyreSize = this["tyreSize"].asStr("195/65 R15"),
  odometerKm = this["odometerKm"].asInt(0),
  lastServiceDate = this["lastServiceDate"].asStr(""),
  insuranceExpiryDate = this["insuranceExpiryDate"].asStr(""),
  pollutionExpiryDate = this["pollutionExpiryDate"].asStr(""),
  isDefault = this["isDefault"].asBool(false),
  customerId = this["customerId"].asStr(this["userId"].asStr("")),
  variant = this["variant"].asStr(""),
  odometerUpdatedAt = this["odometerUpdatedAt"].asStr(""),
  insuranceExpiry = this["insuranceExpiry"].asStr(""),
  nextServiceDate = this["nextServiceDate"].asStr(""),
  nextServiceKm = this["nextServiceKm"].asInt(0),
  photos = this["photos"].asStrList(),
  userId = this["userId"].asStr(this["customerId"].asStr(""))
)

fun DocumentSnapshot.toVehicleOrNull(): Vehicle? = data?.toVehicle(id)

// Workshops, services, offers, and time slots

fun WorkshopService.toFirestoreMap(): Map<String, Any> = cleanMap(
  "id" to id,
  "categoryId" to categoryId,
  "name" to name,
  "description" to description,
  "durationMinutes" to durationMinutes,
  "standardPrice" to standardPrice,
  "offerPrice" to offerPrice,
  "effectivePrice" to effectivePrice,
  "isAvailable" to isAvailable,
  "approvalStatus" to approvalStatus.name,
  "rejectionReason" to rejectionReason,
  "isDeleted" to isDeleted,
  "updatedAt" to FieldValue.serverTimestamp()
)

fun WorkshopService.toEmbeddedMap(): Map<String, Any> = cleanMap(
  "id" to id,
  "categoryId" to categoryId,
  "name" to name,
  "description" to description,
  "durationMinutes" to durationMinutes,
  "standardPrice" to standardPrice,
  "offerPrice" to offerPrice,
  "isAvailable" to isAvailable,
  "approvalStatus" to approvalStatus.name,
  "rejectionReason" to rejectionReason,
  "isDeleted" to isDeleted
)

fun Map<*, *>.toWorkshopService(fallbackId: String = ""): WorkshopService = WorkshopService(
  id = this["id"].asStr(fallbackId),
  categoryId = this["categoryId"].asStr("cat_service"),
  name = this["name"].asStr("Service"),
  description = this["description"].asStr(""),
  durationMinutes = this["durationMinutes"].asInt(30),
  standardPrice = this["standardPrice"].asInt(0),
  offerPrice = (this["offerPrice"] as? Number)?.toInt(),
  isAvailable = this["isAvailable"].asBool(true),
  approvalStatus = safeEnum(this["approvalStatus"], ApprovalStatus.APPROVED),
  rejectionReason = this["rejectionReason"].asNullableStr(),
  isDeleted = this["isDeleted"].asBool(false)
)

fun WorkshopOffer.toEmbeddedMap(): Map<String, Any> = cleanMap(
  "id" to id,
  "workshopId" to workshopId,
  "title" to title,
  "description" to description,
  "applicableServiceName" to applicableServiceName,
  "originalPrice" to originalPrice,
  "offerPrice" to offerPrice,
  "discountPercent" to discountPercent,
  "startDate" to startDate,
  "endDate" to endDate,
  "terms" to terms,
  "status" to status.name,
  "isActive" to isActive,
  "rejectionReason" to rejectionReason
)

fun Map<*, *>.toWorkshopOffer(): WorkshopOffer = WorkshopOffer(
  id = this["id"].asStr(""),
  workshopId = this["workshopId"].asStr(""),
  title = this["title"].asStr(""),
  description = this["description"].asStr(""),
  applicableServiceName = this["applicableServiceName"].asStr(""),
  originalPrice = this["originalPrice"].asInt(0),
  offerPrice = this["offerPrice"].asInt(0),
  discountPercent = this["discountPercent"].asInt(0),
  startDate = this["startDate"].asStr(""),
  endDate = this["endDate"].asStr(""),
  terms = this["terms"].asStr(""),
  status = safeEnum(this["status"], ApprovalStatus.APPROVED),
  isActive = this["isActive"].asBool(true),
  rejectionReason = this["rejectionReason"].asNullableStr()
)

fun WorkshopBankingDetails.toEmbeddedMap(): Map<String, Any> = cleanMap(
  "accountHolderName" to accountHolderName,
  "bankName" to bankName,
  "accountNumber" to accountNumber,
  "ifscCode" to ifscCode,
  "branchName" to branchName,
  "upiId" to upiId,
  "isVerified" to isVerified
)

fun Map<*, *>.toBankingDetails(): WorkshopBankingDetails = WorkshopBankingDetails(
  accountHolderName = this["accountHolderName"].asStr(""),
  bankName = this["bankName"].asStr(""),
  accountNumber = this["accountNumber"].asStr(""),
  ifscCode = this["ifscCode"].asStr(""),
  branchName = this["branchName"].asStr(""),
  upiId = this["upiId"].asNullableStr(),
  isVerified = this["isVerified"].asBool(true)
)

fun Workshop.toFirestoreMap(): Map<String, Any> = cleanMap(
  "id" to id,
  "name" to name,
  "ownerName" to ownerName,
  "phone" to phone,
  "email" to email,
  "address" to address,
  "locality" to locality,
  "city" to city,
  "state" to state,
  "pincode" to pincode,
  "latitude" to latitude,
  "longitude" to longitude,
  "distanceKm" to distanceKm,
  "geohash" to geohash,
  "rating" to rating,
  "reviewCount" to reviewCount,
  "startingPrice" to startingPrice,
  "isVerified" to isVerified,
  "isOpen" to isOpen,
  "openingHours" to openingHours,
  "weeklyHolidays" to weeklyHolidays,
  "about" to about,
  "amenities" to amenities,
  "verifiedFacilities" to amenities,
  "categories" to categories,
  "services" to services.map { it.toEmbeddedMap() },
  "offers" to offers.map { it.toEmbeddedMap() },
  "activeOfferText" to activeOfferText,
  "gstNumber" to gstNumber,
  "isGstVerified" to isGstVerified,
  "isGstUnregistered" to isGstUnregistered,
  "unsettledEarnings" to unsettledEarnings,
  "approvalStatus" to approvalStatus.name,
  "bankingDetails" to bankingDetails?.toEmbeddedMap(),
  "registrationDate" to registrationDate,
  "isActive" to isActive,
  "isDoorstepAvailable" to isDoorstepAvailable,
  "logoBase64" to logoBase64,
  "allowNegativeStock" to allowNegativeStock,
  "upiId" to upiId,
  "workingDays" to workingDays,
  "availableTimeSlots" to availableTimeSlots,
  "disabledTimeSlots" to disabledTimeSlots,
  "holidayDates" to holidayDates,
  "ownerUserId" to ownerUserId,
  "isProEnabled" to isProEnabled,
  "isShopEnabled" to isShopEnabled,
  "updatedAt" to FieldValue.serverTimestamp()
)

fun DocumentSnapshot.toWorkshopOrNull(): Workshop? {
  val d = data ?: return null
  val defaultSlots = listOf(
    "09:30 AM - 10:30 AM",
    "11:30 AM - 12:30 PM",
    "02:00 PM - 03:00 PM",
    "03:30 PM - 04:30 PM",
    "05:00 PM - 06:00 PM"
  )
  val parsedSlots = d["availableTimeSlots"].asStrList().ifEmpty { defaultSlots }
  val parsedWorkingDays = d["workingDays"].asStrList().ifEmpty {
    listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")
  }
  return Workshop(
    id = d["id"].asStr(id),
    name = d["name"].asStr("Workshop"),
    ownerName = d["ownerName"].asStr(""),
    phone = d["phone"].asStr(""),
    email = d["email"].asStr("support@nandhiapp.co.in"),
    address = d["address"].asStr(""),
    locality = d["locality"].asStr(""),
    city = d["city"].asStr("Coimbatore"),
    state = d["state"].asStr("Tamil Nadu"),
    pincode = d["pincode"].asStr("641004"),
    latitude = d["latitude"].asDouble(11.0168),
    longitude = d["longitude"].asDouble(76.9558),
    distanceKm = d["distanceKm"].asDouble(2.0),
    geohash = d["geohash"].asStr(""),
    rating = d["rating"].asDouble(4.8),
    reviewCount = d["reviewCount"].asInt(0),
    startingPrice = d["startingPrice"].asInt(299),
    isVerified = d["isVerified"].asBool(true),
    isOpen = d["isOpen"].asBool(true),
    openingHours = d["openingHours"].asStr("08:30 AM - 08:30 PM"),
    weeklyHolidays = d["weeklyHolidays"].asStr("None (Open 7 Days)"),
    about = d["about"].asStr(""),
    amenities = d["amenities"].asStrList().ifEmpty { d["verifiedFacilities"].asStrList() },
    categories = d["categories"].asStrList(),
    services = d["services"].asMapList().map { it.toWorkshopService() },
    offers = d["offers"].asMapList().map { it.toWorkshopOffer() },
    activeOfferText = d["activeOfferText"].asNullableStr(),
    gstNumber = d["gstNumber"].asStr(""),
    isGstVerified = d["isGstVerified"].asBool(false),
    isGstUnregistered = d["isGstUnregistered"].asBool(false),
    unsettledEarnings = d["unsettledEarnings"].asInt(0),
    approvalStatus = safeEnum(d["approvalStatus"], ApprovalStatus.APPROVED),
    bankingDetails = (d["bankingDetails"] as? Map<*, *>)?.toBankingDetails(),
    registrationDate = d["registrationDate"].asStr("15 Jan 2026"),
    isActive = d["isActive"].asBool(true),
    isDoorstepAvailable = d["isDoorstepAvailable"].asBool(true),
    logoBase64 = d["logoBase64"].asNullableStr(),
    allowNegativeStock = d["allowNegativeStock"].asBool(false),
    upiId = d["upiId"].asNullableStr(),
    workingDays = parsedWorkingDays,
    availableTimeSlots = parsedSlots,
    disabledTimeSlots = d["disabledTimeSlots"].asStrList(),
    holidayDates = d["holidayDates"].asStrList(),
    ownerUserId = d["ownerUserId"].asStr("").ifBlank { d["ownerUid"].asStr("") },
    isProEnabled = d["isProEnabled"].asBool(false),
    isShopEnabled = d["isShopEnabled"].asBool(false)
  )
}

// Invoices and bookings

fun InvoiceItemDetail.toEmbeddedMap(): Map<String, Any> = cleanMap(
  "itemId" to itemId,
  "description" to description,
  "quantity" to quantity,
  "unitPrice" to unitPrice,
  "total" to total,
  "itemType" to itemType,
  "hsnSac" to hsnSac,
  "gstRate" to gstRate
)

fun Map<*, *>.toInvoiceItemDetail(): InvoiceItemDetail = InvoiceItemDetail(
  itemId = this["itemId"].asStr(""),
  description = this["description"].asStr(""),
  quantity = this["quantity"].asDouble(1.0),
  unitPrice = this["unitPrice"].asInt(0),
  total = this["total"].asInt(0),
  itemType = this["itemType"].asStr("PART"),
  hsnSac = this["hsnSac"].asStr("8708"),
  gstRate = this["gstRate"].asInt(18)
)

fun Invoice.toFirestoreMap(): Map<String, Any> = cleanMap(
  "invoiceNumber" to invoiceNumber,
  "date" to date,
  "partsTotal" to partsTotal,
  "labourTotal" to labourTotal,
  "discountTotal" to discountTotal,
  "gstAmount" to gstAmount,
  "grandTotal" to grandTotal,
  "paymentMode" to paymentMode,
  "isPaid" to isPaid,
  "jobCardId" to jobCardId,
  "customerId" to customerId,
  "workshopId" to workshopId,
  "items" to items.map { it.toEmbeddedMap() },
  "subtotal" to subtotal,
  "discount" to discount,
  "cgst" to cgst,
  "sgst" to sgst,
  "igst" to igst,
  "total" to total,
  "status" to status.name,
  "issuedAt" to issuedAt,
  "workshopGstin" to workshopGstin,
  "customerGstin" to customerGstin,
  "paidAmount" to paidAmount,
  "updatedAt" to FieldValue.serverTimestamp()
)

fun Invoice.toEmbeddedMap(): Map<String, Any> = cleanMap(
  "invoiceNumber" to invoiceNumber,
  "date" to date,
  "partsTotal" to partsTotal,
  "labourTotal" to labourTotal,
  "discountTotal" to discountTotal,
  "gstAmount" to gstAmount,
  "grandTotal" to grandTotal,
  "paymentMode" to paymentMode,
  "isPaid" to isPaid,
  "jobCardId" to jobCardId,
  "customerId" to customerId,
  "workshopId" to workshopId,
  "items" to items.map { it.toEmbeddedMap() },
  "subtotal" to subtotal,
  "discount" to discount,
  "cgst" to cgst,
  "sgst" to sgst,
  "igst" to igst,
  "total" to total,
  "status" to status.name,
  "issuedAt" to issuedAt,
  "workshopGstin" to workshopGstin,
  "customerGstin" to customerGstin,
  "paidAmount" to paidAmount
)

fun Map<*, *>.toInvoice(fallbackId: String = ""): Invoice {
  val grand = this["grandTotal"].asInt(this["total"].asInt(0))
  val paid = this["isPaid"].asBool(false)
  val parts = this["partsTotal"].asInt(0)
  val labour = this["labourTotal"].asInt(0)
  val gst = this["gstAmount"].asInt(0)
  return Invoice(
    invoiceNumber = this["invoiceNumber"].asStr(fallbackId),
    date = this["date"].asStr(""),
    partsTotal = parts,
    labourTotal = labour,
    discountTotal = this["discountTotal"].asInt(this["discount"].asInt(0)),
    gstAmount = gst,
    grandTotal = grand,
    paymentMode = this["paymentMode"].asStr("Pay at Workshop"),
    isPaid = paid,
    jobCardId = this["jobCardId"].asStr(""),
    customerId = this["customerId"].asStr(""),
    items = this["items"].asMapList().map { it.toInvoiceItemDetail() },
    subtotal = this["subtotal"].asInt(parts + labour),
    discount = this["discount"].asInt(this["discountTotal"].asInt(0)),
    cgst = this["cgst"].asInt(gst / 2),
    sgst = this["sgst"].asInt(gst / 2),
    igst = this["igst"].asInt(0),
    total = this["total"].asInt(grand),
    status = safeEnum(this["status"], if (paid) InvoiceStatus.ISSUED else InvoiceStatus.DRAFT),
    issuedAt = this["issuedAt"].asStr(this["date"].asStr("")),
    workshopGstin = this["workshopGstin"].asStr(""),
    customerGstin = this["customerGstin"].asStr(""),
    paidAmount = this["paidAmount"].asInt(if (paid) grand else 0),
    workshopId = this["workshopId"].asStr("ws_1")
  )
}

fun BookingTimelineItem.toEmbeddedMap(): Map<String, Any> = cleanMap(
  "status" to status.name,
  "title" to title,
  "time" to time,
  "note" to note,
  "isCompleted" to isCompleted,
  "serviceAdvisor" to serviceAdvisor
)

fun Map<*, *>.toBookingTimelineItem(): BookingTimelineItem = BookingTimelineItem(
  status = safeEnum(this["status"], BookingStatus.REQUESTED),
  title = this["title"].asStr(""),
  time = this["time"].asStr(""),
  note = this["note"].asStr(""),
  isCompleted = this["isCompleted"].asBool(false),
  serviceAdvisor = this["serviceAdvisor"].asNullableStr()
)

fun StatusHistoryItem.toEmbeddedMap(): Map<String, Any> = cleanMap(
  "previousStatus" to previousStatus?.name,
  "newStatus" to newStatus.name,
  "date" to date,
  "time" to time,
  "changedBy" to changedBy,
  "serviceAdvisor" to serviceAdvisor
)

fun Map<*, *>.toStatusHistoryItem(): StatusHistoryItem = StatusHistoryItem(
  previousStatus = this["previousStatus"].asNullableStr()?.let { raw ->
    enumValues<BookingStatus>().firstOrNull { it.name.equals(raw, ignoreCase = true) }
  },
  newStatus = safeEnum(this["newStatus"], BookingStatus.REQUESTED),
  date = this["date"].asStr(""),
  time = this["time"].asStr(""),
  changedBy = this["changedBy"].asStr(""),
  serviceAdvisor = this["serviceAdvisor"].asNullableStr()
)

fun Booking.toFirestoreMap(includeCreatedTimestamp: Boolean = false): Map<String, Any> = cleanMap(
  "id" to id,
  "bookingNumber" to bookingNumber,
  "customerId" to customerId.ifBlank { null },
  "customerName" to customerName,
  "customerPhone" to customerPhone,
  "workshopId" to workshopId.ifBlank { null },
  "workshopName" to workshopName,
  "workshopPhone" to workshopPhone,
  "workshopLocality" to workshopLocality,
  "vehicleReg" to vehicle.regNumber,
  "vehicleModel" to "${vehicle.make} ${vehicle.model}".trim(),
  "vehicle" to vehicle.toFirestoreMap(customerId).filterKeys { it != "updatedAt" },
  "services" to services.map { it.toEmbeddedMap() },
  "scheduledDate" to scheduledDate,
  "scheduledTimeSlot" to scheduledTimeSlot,
  "isPickupRequired" to isPickupRequired,
  "pickupAddress" to pickupAddress,
  "customerNotes" to customerNotes,
  "subtotal" to subtotal,
  "discountAmount" to discountAmount,
  "totalAmount" to totalAmount,
  "paymentMethod" to paymentMethod,
  "isPaid" to isPaid,
  "paymentStatus" to if (isPaid) "PAID" else "PENDING",
  "paidAmount" to if (isPaid) totalAmount else (invoice?.paidAmount ?: 0),
  "status" to status.name,
  "previousStatus" to previousStatus?.name,
  "timeline" to timeline.map { it.toEmbeddedMap() },
  "createdAtLabel" to createdAt,
  "createdAt" to if (includeCreatedTimestamp) FieldValue.serverTimestamp() else null,
  "invoice" to invoice?.toEmbeddedMap(),
  "hasReview" to hasReview,
  "serviceAdvisor" to serviceAdvisor,
  "technicianName" to technicianName,
  "statusHistory" to statusHistory.map { it.toEmbeddedMap() },
  "jobCardId" to jobCardId,
  "updatedAt" to FieldValue.serverTimestamp()
)

fun DocumentSnapshot.toBookingOrNull(): Booking? {
  val d = data ?: return null
  val vehicleMap = d["vehicle"] as? Map<*, *>
  val custId = d["customerId"].asStr("")
  val parsedVehicle = vehicleMap?.toVehicle() ?: Vehicle(
    id = "veh_${id}",
    make = d["vehicleModel"].asStr("Vehicle").substringBefore(" "),
    model = d["vehicleModel"].asStr("Vehicle").substringAfter(" ", ""),
    year = 2023,
    type = VehicleType.CAR,
    fuelType = FuelType.PETROL,
    regNumber = d["vehicleReg"].asStr(""),
    customerId = custId,
    userId = custId
  )
  val rawCreated = d["createdAtLabel"].asNullableStr()
    ?: (d["createdAt"] as? com.google.firebase.Timestamp)?.let { ts ->
      java.text.SimpleDateFormat("dd MMM, hh:mm a", java.util.Locale.getDefault()).format(ts.toDate())
    }
    ?: d["createdAt"].asStr("")
  return Booking(
    id = d["id"].asStr(id),
    bookingNumber = d["bookingNumber"].asStr(id),
    customerName = d["customerName"].asStr(""),
    customerPhone = d["customerPhone"].asStr(""),
    workshopId = d["workshopId"].asStr("ws_1"),
    workshopName = d["workshopName"].asStr(""),
    workshopPhone = d["workshopPhone"].asStr(""),
    workshopLocality = d["workshopLocality"].asStr(""),
    vehicle = parsedVehicle,
    services = d["services"].asMapList().map { it.toWorkshopService() },
    scheduledDate = d["scheduledDate"].asStr(""),
    scheduledTimeSlot = d["scheduledTimeSlot"].asStr(""),
    isPickupRequired = d["isPickupRequired"].asBool(false),
    pickupAddress = d["pickupAddress"].asStr(""),
    customerNotes = d["customerNotes"].asStr(""),
    subtotal = d["subtotal"].asInt(0),
    discountAmount = d["discountAmount"].asInt(0),
    totalAmount = d["totalAmount"].asInt(0),
    paymentMethod = d["paymentMethod"].asStr("Pay at Workshop"),
    isPaid = d["isPaid"].asBool(false),
    status = safeEnum(d["status"], BookingStatus.REQUESTED),
    timeline = d["timeline"].asMapList().map { it.toBookingTimelineItem() },
    createdAt = rawCreated,
    invoice = (d["invoice"] as? Map<*, *>)?.toInvoice(),
    hasReview = d["hasReview"].asBool(false),
    serviceAdvisor = d["serviceAdvisor"].asNullableStr(),
    technicianName = d["technicianName"].asNullableStr(),
    previousStatus = d["previousStatus"].asNullableStr()?.let { raw ->
      safeEnum(raw, BookingStatus.REQUESTED)
    },
    statusHistory = d["statusHistory"].asMapList().map { it.toStatusHistoryItem() },
    customerId = custId,
    jobCardId = d["jobCardId"].asNullableStr()
  )
}

// Reminders, reviews, approvals, notifications, and broadcasts

fun MaintenanceReminder.toFirestoreMap(overrideUid: String? = null): Map<String, Any> {
  val owner = overrideUid?.takeIf { it.isNotBlank() } ?: userId
  return cleanMap(
    "id" to id,
    "userId" to owner,
    "vehicleId" to vehicleId,
    "vehicleName" to vehicleName,
    "type" to type.name,
    "title" to title,
    "dueInfo" to dueInfo,
    "isUrgent" to isUrgent,
    "isDismissed" to isDismissed,
    "updatedAt" to FieldValue.serverTimestamp()
  )
}

fun DocumentSnapshot.toMaintenanceReminderOrNull(): MaintenanceReminder? {
  val d = data ?: return null
  return MaintenanceReminder(
    id = d["id"].asStr(id),
    vehicleId = d["vehicleId"].asStr(""),
    vehicleName = d["vehicleName"].asStr(""),
    type = safeEnum(d["type"], ReminderType.ENGINE_OIL),
    title = d["title"].asStr(""),
    dueInfo = d["dueInfo"].asStr(""),
    isUrgent = d["isUrgent"].asBool(false),
    isDismissed = d["isDismissed"].asBool(false),
    userId = d["userId"].asStr("")
  )
}

fun Review.toFirestoreMap(): Map<String, Any> = cleanMap(
  "id" to id,
  "bookingId" to bookingId,
  "workshopId" to workshopId,
  "customerId" to customerId,
  "customerName" to customerName,
  "date" to date,
  "ratingQuality" to ratingQuality,
  "ratingCleanliness" to ratingCleanliness,
  "ratingBehaviour" to ratingBehaviour,
  "ratingPrice" to ratingPrice,
  "overallRating" to overallRating,
  "comment" to comment,
  "updatedAt" to FieldValue.serverTimestamp()
)

fun DocumentSnapshot.toReviewOrNull(): Review? {
  val d = data ?: return null
  return Review(
    id = d["id"].asStr(id),
    bookingId = d["bookingId"].asStr(""),
    workshopId = d["workshopId"].asStr(""),
    customerName = d["customerName"].asStr(""),
    date = d["date"].asStr(""),
    ratingQuality = d["ratingQuality"].asInt(5),
    ratingCleanliness = d["ratingCleanliness"].asInt(5),
    ratingBehaviour = d["ratingBehaviour"].asInt(5),
    ratingPrice = d["ratingPrice"].asInt(5),
    overallRating = d["overallRating"].asDouble(5.0),
    comment = d["comment"].asStr(""),
    customerId = d["customerId"].asStr("")
  )
}

fun WorkshopProfileUpdate.toEmbeddedMap(): Map<String, Any> = cleanMap(
  "name" to name,
  "ownerName" to ownerName,
  "phone" to phone,
  "email" to email,
  "address" to address,
  "locality" to locality,
  "city" to city,
  "state" to state,
  "pincode" to pincode,
  "latitude" to latitude,
  "longitude" to longitude,
  "openingHours" to openingHours,
  "weeklyHolidays" to weeklyHolidays,
  "about" to about,
  "gstNumber" to gstNumber,
  "amenities" to amenities,
  "isDoorstepAvailable" to isDoorstepAvailable,
  "logoBase64" to logoBase64
)

fun Map<*, *>.toWorkshopProfileUpdate(): WorkshopProfileUpdate = WorkshopProfileUpdate(
  name = this["name"].asStr(""),
  ownerName = this["ownerName"].asStr(""),
  phone = this["phone"].asStr(""),
  email = this["email"].asStr(""),
  address = this["address"].asStr(""),
  locality = this["locality"].asStr(""),
  city = this["city"].asStr(""),
  state = this["state"].asStr("Tamil Nadu"),
  pincode = this["pincode"].asStr("641004"),
  latitude = (this["latitude"] as? Number)?.toDouble(),
  longitude = (this["longitude"] as? Number)?.toDouble(),
  openingHours = this["openingHours"].asStr(""),
  weeklyHolidays = this["weeklyHolidays"].asStr(""),
  about = this["about"].asStr(""),
  gstNumber = this["gstNumber"].asStr(""),
  amenities = this["amenities"].asStrList(),
  isDoorstepAvailable = this["isDoorstepAvailable"].asBool(true),
  logoBase64 = this["logoBase64"].asNullableStr()
)

fun ApprovalRequest.toFirestoreMap(): Map<String, Any> = cleanMap(
  "id" to id,
  "workshopId" to workshopId,
  "workshopName" to workshopName,
  "userId" to userId,
  "requestType" to requestType.name,
  "entityId" to entityId,
  "title" to title,
  "description" to description,
  "previousValue" to previousValue,
  "proposedValue" to proposedValue,
  "status" to status.name,
  "adminComments" to adminComments,
  "createdAt" to createdAt,
  "updatedAt" to updatedAt,
  "servicePayload" to servicePayload?.toEmbeddedMap(),
  "offerPayload" to offerPayload?.toEmbeddedMap(),
  "profilePayload" to profilePayload?.toEmbeddedMap(),
  "serverUpdatedAt" to FieldValue.serverTimestamp()
)

fun DocumentSnapshot.toApprovalRequestOrNull(): ApprovalRequest? {
  val d = data ?: return null
  return ApprovalRequest(
    id = d["id"].asStr(id),
    workshopId = d["workshopId"].asStr(""),
    workshopName = d["workshopName"].asStr(""),
    userId = d["userId"].asStr(""),
    requestType = safeEnum(d["requestType"], ApprovalRequestType.NEW_SERVICE),
    entityId = d["entityId"].asStr(""),
    title = d["title"].asStr(""),
    description = d["description"].asStr(""),
    previousValue = d["previousValue"].asNullableStr(),
    proposedValue = d["proposedValue"].asStr(""),
    status = safeEnum(d["status"], ApprovalStatus.PENDING),
    adminComments = d["adminComments"].asNullableStr(),
    createdAt = d["createdAt"].asStr(""),
    updatedAt = d["updatedAt"].asStr(""),
    servicePayload = (d["servicePayload"] as? Map<*, *>)?.toWorkshopService(),
    offerPayload = (d["offerPayload"] as? Map<*, *>)?.toWorkshopOffer(),
    profilePayload = (d["profilePayload"] as? Map<*, *>)?.toWorkshopProfileUpdate()
  )
}

fun AppNotification.toFirestoreMap(): Map<String, Any> = cleanMap(
  "id" to id,
  "recipientUserId" to recipientUserId,
  "recipientRole" to recipientRole.name,
  "workshopId" to workshopId,
  "title" to title,
  "message" to message,
  "type" to type,
  "timestamp" to timestamp,
  "isRead" to isRead,
  "updatedAt" to FieldValue.serverTimestamp()
)

fun DocumentSnapshot.toAppNotificationOrNull(): AppNotification? {
  val d = data ?: return null
  return AppNotification(
    id = d["id"].asStr(id),
    recipientUserId = d["recipientUserId"].asNullableStr(),
    recipientRole = safeEnum(d["recipientRole"], UserRole.CUSTOMER),
    workshopId = d["workshopId"].asNullableStr(),
    title = d["title"].asStr(""),
    message = d["message"].asStr(""),
    type = d["type"].asStr("SYSTEM"),
    timestamp = d["timestamp"].asStr(""),
    isRead = d["isRead"].asBool(false)
  )
}

fun DocumentSnapshot.toBroadcastNotificationOrNull(): BroadcastNotification? {
  val d = data ?: return null
  return BroadcastNotification(
    id = d["id"].asStr(id),
    title = d["title"].asStr(""),
    message = d["message"].asStr(""),
    targetAudience = safeEnum(d["targetAudience"], BroadcastAudience.ALL_USERS),
    category = safeEnum(d["category"], BroadcastCategory.NEWS_FEED),
    senderName = d["senderName"].asStr("Kenvira Platform Master"),
    timestamp = d["timestamp"].asStr(""),
    promoCode = d["promoCode"].asNullableStr(),
    recipientCount = d["recipientCount"].asInt(0)
  )
}

// Workshop CRM models

fun WorkshopCustomer.toFirestoreMap(): Map<String, Any> = cleanMap(
  "id" to id,
  "workshopId" to workshopId,
  "name" to name,
  "phone" to phone,
  "email" to email,
  "address" to address,
  "vehicles" to vehicles,
  "totalVisits" to totalVisits,
  "totalSpend" to totalSpend,
  "loyaltyTier" to loyaltyTier.name,
  "lastVisitDate" to lastVisitDate,
  "nextDueService" to nextDueService,
  "notes" to notes,
  "customerId" to customerId,
  "altPhone" to altPhone,
  "customerType" to customerType.name,
  "leadSource" to leadSource,
  "consentWhatsApp" to consentWhatsApp,
  "consentSms" to consentSms,
  "createdAt" to createdAt,
  "mergedInto" to mergedInto,
  "updatedAt" to FieldValue.serverTimestamp()
)

fun DocumentSnapshot.toWorkshopCustomerOrNull(): WorkshopCustomer? {
  val d = data ?: return null
  val docId = d["id"].asStr(id)
  return WorkshopCustomer(
    id = docId,
    workshopId = d["workshopId"].asStr("ws_1"),
    name = d["name"].asStr(""),
    phone = d["phone"].asStr(""),
    email = d["email"].asStr(""),
    address = d["address"].asStr(""),
    vehicles = d["vehicles"].asStrList(),
    totalVisits = d["totalVisits"].asInt(0),
    totalSpend = d["totalSpend"].asInt(0),
    loyaltyTier = safeEnum(d["loyaltyTier"], LoyaltyTier.SILVER),
    lastVisitDate = d["lastVisitDate"].asStr(""),
    nextDueService = d["nextDueService"].asStr(""),
    notes = d["notes"].asStr(""),
    customerId = d["customerId"].asStr(docId),
    altPhone = d["altPhone"].asStr(""),
    customerType = safeEnum(d["customerType"], CustomerType.INDIVIDUAL),
    leadSource = d["leadSource"].asStr("Walk-in"),
    consentWhatsApp = d["consentWhatsApp"].asBool(true),
    consentSms = d["consentSms"].asBool(true),
    createdAt = d["createdAt"].asStr(""),
    mergedInto = d["mergedInto"].asNullableStr()
  )
}

fun ServiceReminderLead.toFirestoreMap(): Map<String, Any> = cleanMap(
  "id" to id,
  "workshopId" to workshopId,
  "customerName" to customerName,
  "customerPhone" to customerPhone,
  "vehicleName" to vehicleName,
  "serviceType" to serviceType,
  "dueDate" to dueDate,
  "status" to status.name,
  "lastContactedAt" to lastContactedAt,
  "followUpNotes" to followUpNotes,
  "customerId" to customerId,
  "vehicleId" to vehicleId,
  "reminderType" to reminderType,
  "updatedAt" to FieldValue.serverTimestamp()
)

fun DocumentSnapshot.toServiceReminderLeadOrNull(): ServiceReminderLead? {
  val d = data ?: return null
  val svcType = d["serviceType"].asStr("")
  return ServiceReminderLead(
    id = d["id"].asStr(id),
    workshopId = d["workshopId"].asStr("ws_1"),
    customerName = d["customerName"].asStr(""),
    customerPhone = d["customerPhone"].asStr(""),
    vehicleName = d["vehicleName"].asStr(""),
    serviceType = svcType,
    dueDate = d["dueDate"].asStr(""),
    status = safeEnum(d["status"], ReminderLeadStatus.DUE),
    lastContactedAt = d["lastContactedAt"].asNullableStr(),
    followUpNotes = d["followUpNotes"].asNullableStr(),
    customerId = d["customerId"].asStr(""),
    vehicleId = d["vehicleId"].asStr(""),
    reminderType = d["reminderType"].asStr(svcType)
  )
}

fun CustomerInquiryLead.toFirestoreMap(): Map<String, Any> = cleanMap(
  "id" to id,
  "workshopId" to workshopId,
  "customerName" to customerName,
  "customerPhone" to customerPhone,
  "vehicleDescription" to vehicleDescription,
  "serviceRequested" to serviceRequested,
  "estimatedQuote" to estimatedQuote,
  "leadSource" to leadSource,
  "stage" to stage.name,
  "createdAt" to createdAt,
  "notes" to notes,
  "assignedEmployeeId" to assignedEmployeeId,
  "nextFollowUpAt" to nextFollowUpAt,
  "callNotes" to callNotes,
  "lostReason" to lostReason,
  "updatedAt" to FieldValue.serverTimestamp()
)

fun DocumentSnapshot.toCustomerInquiryLeadOrNull(): CustomerInquiryLead? {
  val d = data ?: return null
  return CustomerInquiryLead(
    id = d["id"].asStr(id),
    workshopId = d["workshopId"].asStr("ws_1"),
    customerName = d["customerName"].asStr(""),
    customerPhone = d["customerPhone"].asStr(""),
    vehicleDescription = d["vehicleDescription"].asStr(""),
    serviceRequested = d["serviceRequested"].asStr(""),
    estimatedQuote = d["estimatedQuote"].asInt(0),
    leadSource = d["leadSource"].asStr("Walk-in"),
    stage = safeEnum(d["stage"], LeadStage.NEW_INQUIRY),
    createdAt = d["createdAt"].asStr(""),
    notes = d["notes"].asStr(""),
    assignedEmployeeId = d["assignedEmployeeId"].asStr(""),
    nextFollowUpAt = d["nextFollowUpAt"].asStr(""),
    callNotes = d["callNotes"].asStr(""),
    lostReason = d["lostReason"].asStr("")
  )
}

fun CustomerFeedbackRecord.toFirestoreMap(): Map<String, Any> = cleanMap(
  "id" to id,
  "workshopId" to workshopId,
  "customerId" to customerId,
  "customerName" to customerName,
  "rating" to rating,
  "serviceTaken" to serviceTaken,
  "feedbackText" to feedbackText,
  "status" to status,
  "date" to date,
  "jobCardId" to jobCardId,
  "technicianId" to technicianId,
  "technicianName" to technicianName,
  "ownerReply" to ownerReply,
  "updatedAt" to FieldValue.serverTimestamp()
)

fun DocumentSnapshot.toCustomerFeedbackRecordOrNull(): CustomerFeedbackRecord? {
  val d = data ?: return null
  return CustomerFeedbackRecord(
    id = d["id"].asStr(id),
    workshopId = d["workshopId"].asStr("ws_1"),
    customerName = d["customerName"].asStr(""),
    rating = d["rating"].asInt(5),
    serviceTaken = d["serviceTaken"].asStr(""),
    feedbackText = d["feedbackText"].asStr(""),
    status = d["status"].asStr("Submitted"),
    date = d["date"].asStr(""),
    jobCardId = d["jobCardId"].asStr(""),
    technicianId = d["technicianId"].asStr(""),
    technicianName = d["technicianName"].asStr(""),
    ownerReply = d["ownerReply"].asStr(""),
    customerId = d["customerId"].asStr("")
  )
}

// Workshop ERP models

fun SparePartInventoryItem.toFirestoreMap(): Map<String, Any> = cleanMap(
  "id" to id,
  "workshopId" to workshopId,
  "partNumber" to partNumber,
  "name" to name,
  "category" to category,
  "stockQuantity" to stockQuantity,
  "minReorderThreshold" to minReorderThreshold,
  "costPrice" to costPrice,
  "sellingPrice" to sellingPrice,
  "supplierName" to supplierName,
  "shelfLocation" to shelfLocation,
  "lastRestockedDate" to lastRestockedDate,
  "sku" to sku,
  "barcode" to barcode,
  "brand" to brand,
  "unit" to unit,
  "compatibleVehicles" to compatibleVehicles,
  "purchasePrice" to purchasePrice,
  "gstRate" to gstRate,
  "reorderLevel" to reorderLevel,
  "location" to location,
  "warrantyMonths" to warrantyMonths,
  "batchOrSerial" to batchOrSerial,
  "updatedAt" to FieldValue.serverTimestamp()
)

fun DocumentSnapshot.toSparePartInventoryItemOrNull(): SparePartInventoryItem? {
  val d = data ?: return null
  val partNo = d["partNumber"].asStr("")
  val cost = d["costPrice"].asInt(0)
  val reorder = d["minReorderThreshold"].asInt(5)
  val shelf = d["shelfLocation"].asStr("")
  return SparePartInventoryItem(
    id = d["id"].asStr(id),
    workshopId = d["workshopId"].asStr("ws_1"),
    partNumber = partNo,
    name = d["name"].asStr(""),
    category = d["category"].asStr(""),
    stockQuantity = d["stockQuantity"].asInt(0),
    minReorderThreshold = reorder,
    costPrice = cost,
    sellingPrice = d["sellingPrice"].asInt(0),
    supplierName = d["supplierName"].asStr(""),
    shelfLocation = shelf,
    lastRestockedDate = d["lastRestockedDate"].asStr(""),
    sku = d["sku"].asStr(partNo),
    barcode = d["barcode"].asStr(""),
    brand = d["brand"].asStr(""),
    unit = d["unit"].asStr("Pcs"),
    compatibleVehicles = d["compatibleVehicles"].asStrList(),
    purchasePrice = d["purchasePrice"].asDouble(cost.toDouble()),
    gstRate = d["gstRate"].asDouble(18.0),
    reorderLevel = d["reorderLevel"].asInt(reorder),
    location = d["location"].asStr(shelf),
    warrantyMonths = d["warrantyMonths"].asInt(6),
    batchOrSerial = d["batchOrSerial"].asStr("")
  )
}

fun WorkshopBay.toFirestoreMap(): Map<String, Any> = cleanMap(
  "id" to id,
  "workshopId" to workshopId,
  "bayNumber" to bayNumber,
  "name" to name,
  "isOccupied" to isOccupied,
  "currentJobCardNumber" to currentJobCardNumber,
  "currentVehicleReg" to currentVehicleReg,
  "assignedTechnicianName" to assignedTechnicianName,
  "statusNote" to statusNote,
  "updatedAt" to FieldValue.serverTimestamp()
)

fun DocumentSnapshot.toWorkshopBayOrNull(): WorkshopBay? {
  val d = data ?: return null
  return WorkshopBay(
    id = d["id"].asStr(id),
    workshopId = d["workshopId"].asStr("ws_1"),
    bayNumber = d["bayNumber"].asInt(1),
    name = d["name"].asStr(""),
    isOccupied = d["isOccupied"].asBool(false),
    currentJobCardNumber = d["currentJobCardNumber"].asNullableStr(),
    currentVehicleReg = d["currentVehicleReg"].asNullableStr(),
    assignedTechnicianName = d["assignedTechnicianName"].asNullableStr(),
    statusNote = d["statusNote"].asStr("Ready for allocation")
  )
}

fun JobCardPartItem.toEmbeddedMap(): Map<String, Any> = cleanMap(
  "partId" to partId,
  "partName" to partName,
  "quantity" to quantity,
  "unitPrice" to unitPrice,
  "gstRate" to gstRate,
  "hsnSac" to hsnSac,
  "unitCost" to unitCost
)

fun Map<*, *>.toJobCardPartItem(): JobCardPartItem = JobCardPartItem(
  partId = this["partId"].asStr(""),
  partName = this["partName"].asStr(""),
  quantity = this["quantity"].asInt(1),
  unitPrice = this["unitPrice"].asInt(0),
  gstRate = this["gstRate"].asInt(18),
  hsnSac = this["hsnSac"].asStr("8708"),
  unitCost = this["unitCost"].asInt(0)
)

fun JobCardLaborItem.toEmbeddedMap(): Map<String, Any> = cleanMap(
  "description" to description,
  "hours" to hours,
  "charge" to charge,
  "gstRate" to gstRate,
  "hsnSac" to hsnSac,
  "costPrice" to costPrice
)

fun Map<*, *>.toJobCardLaborItem(): JobCardLaborItem = JobCardLaborItem(
  description = this["description"].asStr(""),
  hours = this["hours"].asDouble(1.0),
  charge = this["charge"].asInt(0),
  gstRate = this["gstRate"].asInt(18),
  hsnSac = this["hsnSac"].asStr("9987"),
  costPrice = this["costPrice"].asInt(0)
)

fun JobCardStageHistoryItem.toEmbeddedMap(): Map<String, Any> = cleanMap(
  "stage" to stage.name,
  "changedBy" to changedBy,
  "changedAt" to changedAt,
  "reason" to reason
)

fun Map<*, *>.toJobCardStageHistoryItem(): JobCardStageHistoryItem = JobCardStageHistoryItem(
  stage = safeEnum(this["stage"], JobCardStage.DRAFT),
  changedBy = this["changedBy"].asStr(""),
  changedAt = this["changedAt"].asStr(""),
  reason = this["reason"].asStr("")
)

fun JobCard.toFirestoreMap(): Map<String, Any> = cleanMap(
  "id" to id,
  "jobCardNumber" to jobCardNumber,
  "workshopId" to workshopId,
  "customerName" to customerName,
  "customerPhone" to customerPhone,
  "vehicleRegNumber" to vehicleRegNumber,
  "vehicleMakeModel" to vehicleMakeModel,
  "odometerKm" to odometerKm,
  "fuelLevel" to fuelLevel,
  "assignedBay" to assignedBay,
  "assignedTechnician" to assignedTechnician,
  "stage" to stage.name,
  "partsUsed" to partsUsed.map { it.toEmbeddedMap() },
  "laborItems" to laborItems.map { it.toEmbeddedMap() },
  "customerComplaints" to customerComplaints,
  "estimatedDeliveryTime" to estimatedDeliveryTime,
  "createdAt" to createdAt,
  "totalEstimatedCost" to totalEstimatedCost,
  "serviceAdvisorName" to serviceAdvisorName,
  "vinNumber" to vinNumber,
  "engineNumber" to engineNumber,
  "fuelLevelGauge" to fuelLevelGauge,
  "spareWheelPresent" to spareWheelPresent,
  "toolkitPresent" to toolkitPresent,
  "floorMatsPresent" to floorMatsPresent,
  "musicSystemPresent" to musicSystemPresent,
  "scratchesReport" to scratchesReport,
  "deliveryNotes" to deliveryNotes,
  "customerId" to customerId,
  "vehicleId" to vehicleId,
  "bookingId" to bookingId,
  "source" to source.name,
  "checkInAt" to checkInAt,
  "conditionNotes" to conditionNotes,
  "photos" to photos,
  "serviceAdvisorId" to serviceAdvisorId,
  "technicianId" to technicianId,
  "bayId" to bayId,
  "approvalStatus" to approvalStatus.name,
  "paymentStatus" to paymentStatus.name,
  "estimatedDeliveryAt" to estimatedDeliveryAt,
  "internalNotes" to internalNotes,
  "stageHistory" to stageHistory.map { it.toEmbeddedMap() },
  "currentEstimateVersion" to currentEstimateVersion,
  "conditionChecklist" to conditionChecklist,
  "customerSignature" to customerSignature,
  "isAdditionalWorkFlagged" to isAdditionalWorkFlagged,
  "additionalWorkNotes" to additionalWorkNotes,
  "technicianObservations" to technicianObservations,
  "updatedAt" to FieldValue.serverTimestamp()
)

fun DocumentSnapshot.toJobCardOrNull(): JobCard? {
  val d = data ?: return null
  val created = d["createdAt"].asStr("")
  val scratches = d["scratchesReport"].asStr("")
  val estTime = d["estimatedDeliveryTime"].asStr("")
  val bkId = d["bookingId"].asNullableStr()
  val rawChecklist = (d["conditionChecklist"] as? Map<*, *>)
    ?.entries
    ?.mapNotNull { (k, v) -> (k as? String)?.let { it to v.asBool(false) } }
    ?.toMap() ?: emptyMap()
  return JobCard(
    id = d["id"].asStr(id),
    jobCardNumber = d["jobCardNumber"].asStr(id),
    workshopId = d["workshopId"].asStr("ws_1"),
    customerName = d["customerName"].asStr(""),
    customerPhone = d["customerPhone"].asStr(""),
    vehicleRegNumber = d["vehicleRegNumber"].asStr(""),
    vehicleMakeModel = d["vehicleMakeModel"].asStr(""),
    odometerKm = d["odometerKm"].asInt(0),
    fuelLevel = d["fuelLevel"].asStr("1/2"),
    assignedBay = d["assignedBay"].asStr(""),
    assignedTechnician = d["assignedTechnician"].asStr(""),
    stage = safeEnum(d["stage"], JobCardStage.CHECK_IN),
    partsUsed = d["partsUsed"].asMapList().map { it.toJobCardPartItem() },
    laborItems = d["laborItems"].asMapList().map { it.toJobCardLaborItem() },
    customerComplaints = d["customerComplaints"].asStr(""),
    estimatedDeliveryTime = estTime,
    createdAt = created,
    totalEstimatedCost = d["totalEstimatedCost"].asInt(0),
    serviceAdvisorName = d["serviceAdvisorName"].asStr("Service Advisor"),
    vinNumber = d["vinNumber"].asStr(""),
    engineNumber = d["engineNumber"].asStr(""),
    fuelLevelGauge = d["fuelLevelGauge"].asStr("1/2"),
    spareWheelPresent = d["spareWheelPresent"].asBool(true),
    toolkitPresent = d["toolkitPresent"].asBool(true),
    floorMatsPresent = d["floorMatsPresent"].asBool(true),
    musicSystemPresent = d["musicSystemPresent"].asBool(true),
    scratchesReport = scratches,
    deliveryNotes = d["deliveryNotes"].asStr(""),
    customerId = d["customerId"].asStr(""),
    vehicleId = d["vehicleId"].asStr(""),
    bookingId = bkId,
    source = safeEnum(d["source"], if (bkId.isNullOrBlank()) JobCardSource.WALK_IN else JobCardSource.BOOKING),
    checkInAt = d["checkInAt"].asStr(created),
    conditionNotes = d["conditionNotes"].asStr(scratches),
    photos = d["photos"].asStrList(),
    serviceAdvisorId = d["serviceAdvisorId"].asStr(""),
    technicianId = d["technicianId"].asStr(""),
    bayId = d["bayId"].asStr(""),
    approvalStatus = safeEnum(d["approvalStatus"], JobCardApprovalStatus.DRAFT),
    paymentStatus = safeEnum(d["paymentStatus"], JobCardPaymentStatus.PENDING),
    estimatedDeliveryAt = d["estimatedDeliveryAt"].asStr(estTime),
    internalNotes = d["internalNotes"].asStr(""),
    stageHistory = d["stageHistory"].asMapList().map { it.toJobCardStageHistoryItem() },
    currentEstimateVersion = d["currentEstimateVersion"].asInt(1),
    conditionChecklist = rawChecklist,
    customerSignature = d["customerSignature"].asNullableStr(),
    isAdditionalWorkFlagged = d["isAdditionalWorkFlagged"].asBool(false),
    additionalWorkNotes = d["additionalWorkNotes"].asStr(""),
    technicianObservations = d["technicianObservations"].asStr("")
  )
}

fun WorkshopExpense.toFirestoreMap(): Map<String, Any> = cleanMap(
  "id" to id,
  "workshopId" to workshopId,
  "title" to title,
  "category" to category,
  "amount" to amount,
  "date" to date,
  "paidBy" to paidBy,
  "paymentMethod" to paymentMethod.name,
  "reference" to reference,
  "receiptPhotoUrl" to receiptPhotoUrl,
  "isApproved" to isApproved,
  "approvedBy" to approvedBy,
  "approvalStatus" to approvalStatus.name,
  "rejectionReason" to rejectionReason,
  "updatedAt" to FieldValue.serverTimestamp()
)

fun DocumentSnapshot.toWorkshopExpenseOrNull(): WorkshopExpense? {
  val d = data ?: return null
  val approved = d["isApproved"].asBool(true)
  return WorkshopExpense(
    id = d["id"].asStr(id),
    workshopId = d["workshopId"].asStr("ws_1"),
    title = d["title"].asStr(""),
    category = d["category"].asStr("Other"),
    amount = d["amount"].asInt(0),
    date = d["date"].asStr(""),
    paidBy = d["paidBy"].asStr(""),
    paymentMethod = safeEnum(d["paymentMethod"], PaymentMethod.CASH),
    reference = d["reference"].asStr(""),
    receiptPhotoUrl = d["receiptPhotoUrl"].asNullableStr(),
    isApproved = approved,
    approvedBy = d["approvedBy"].asNullableStr(),
    approvalStatus = safeEnum(d["approvalStatus"], if (approved) ExpenseApprovalStatus.APPROVED else ExpenseApprovalStatus.PENDING_APPROVAL),
    rejectionReason = d["rejectionReason"].asNullableStr()
  )
}

// HRMS models

fun WorkshopEmployee.toFirestoreMap(): Map<String, Any> = cleanMap(
  "id" to id,
  "workshopId" to workshopId,
  "name" to name,
  "role" to role.name,
  "phone" to phone,
  "email" to email,
  "monthlySalary" to monthlySalary,
  "commissionPercent" to commissionPercent,
  "status" to status.name,
  "currentBay" to currentBay,
  "jobsCompletedThisMonth" to jobsCompletedThisMonth,
  "efficiencyScore" to efficiencyScore,
  "skills" to skills,
  "joinedDate" to joinedDate,
  "employeeId" to employeeId,
  "isActive" to isActive,
  "branchId" to branchId,
  "shift" to shift,
  "leaveBalance" to leaveBalance,
  "averageTimePerJobHours" to averageTimePerJobHours,
  "customerRating" to customerRating,
  "reworkCount" to reworkCount,
  "authUid" to authUid,
  "loginEnabled" to loginEnabled,
  "updatedAt" to FieldValue.serverTimestamp()
)

fun DocumentSnapshot.toWorkshopEmployeeOrNull(): WorkshopEmployee? {
  val d = data ?: return null
  val docId = d["id"].asStr(id)
  return WorkshopEmployee(
    id = docId,
    workshopId = d["workshopId"].asStr("ws_1"),
    name = d["name"].asStr(""),
    role = safeEnum(d["role"], EmployeeRole.TECHNICIAN),
    phone = d["phone"].asStr(""),
    email = d["email"].asStr(""),
    monthlySalary = d["monthlySalary"].asInt(0),
    commissionPercent = d["commissionPercent"].asDouble(0.0),
    status = safeEnum(d["status"], EmployeeWorkStatus.ON_DUTY),
    currentBay = d["currentBay"].asNullableStr(),
    jobsCompletedThisMonth = d["jobsCompletedThisMonth"].asInt(0),
    efficiencyScore = d["efficiencyScore"].asInt(95),
    skills = d["skills"].asStrList(),
    joinedDate = d["joinedDate"].asStr("01 Jan 2025"),
    employeeId = d["employeeId"].asStr("EMP-${docId.takeLast(4).uppercase()}"),
    isActive = d["isActive"].asBool(true),
    branchId = d["branchId"].asStr("BR-01"),
    shift = d["shift"].asStr("General (9 AM - 6 PM)"),
    leaveBalance = d["leaveBalance"].asInt(18),
    averageTimePerJobHours = d["averageTimePerJobHours"].asDouble(2.4),
    customerRating = d["customerRating"].asDouble(4.8),
    reworkCount = d["reworkCount"].asInt(0),
    authUid = d["authUid"].asNullableStr(),
    loginEnabled = d["loginEnabled"].asBool(true)
  )
}

fun DailyAttendanceRecord.toFirestoreMap(): Map<String, Any> = cleanMap(
  "id" to id,
  "workshopId" to workshopId,
  "employeeId" to employeeId,
  "employeeName" to employeeName,
  "role" to role,
  "date" to date,
  "checkInTime" to checkInTime,
  "checkOutTime" to checkOutTime,
  "status" to status.name,
  "shift" to shift,
  "notes" to notes,
  "updatedAt" to FieldValue.serverTimestamp()
)

fun DocumentSnapshot.toDailyAttendanceRecordOrNull(): DailyAttendanceRecord? {
  val d = data ?: return null
  return DailyAttendanceRecord(
    id = d["id"].asStr(id),
    workshopId = d["workshopId"].asStr("ws_1"),
    employeeId = d["employeeId"].asStr(""),
    employeeName = d["employeeName"].asStr(""),
    role = d["role"].asStr("Technician"),
    date = d["date"].asStr(""),
    checkInTime = d["checkInTime"].asNullableStr(),
    checkOutTime = d["checkOutTime"].asNullableStr(),
    status = safeEnum(d["status"], AttendanceStatus.PRESENT),
    shift = d["shift"].asStr("General (9 AM - 6 PM)"),
    notes = d["notes"].asNullableStr()
  )
}

fun LeaveApplication.toFirestoreMap(): Map<String, Any> = cleanMap(
  "id" to id,
  "workshopId" to workshopId,
  "employeeId" to employeeId,
  "employeeName" to employeeName,
  "leaveType" to leaveType,
  "startDate" to startDate,
  "endDate" to endDate,
  "reason" to reason,
  "status" to status.name,
  "leaveBalanceRemaining" to leaveBalanceRemaining,
  "appliedAt" to appliedAt,
  "reviewedBy" to reviewedBy,
  "reviewReason" to reviewReason,
  "updatedAt" to FieldValue.serverTimestamp()
)

fun DocumentSnapshot.toLeaveApplicationOrNull(): LeaveApplication? {
  val d = data ?: return null
  return LeaveApplication(
    id = d["id"].asStr(id),
    workshopId = d["workshopId"].asStr("ws_1"),
    employeeId = d["employeeId"].asStr(""),
    employeeName = d["employeeName"].asStr(""),
    leaveType = d["leaveType"].asStr("Casual Leave"),
    startDate = d["startDate"].asStr(""),
    endDate = d["endDate"].asStr(""),
    reason = d["reason"].asStr(""),
    status = safeEnum(d["status"], ApprovalStatus.PENDING),
    leaveBalanceRemaining = d["leaveBalanceRemaining"].asInt(16),
    appliedAt = d["appliedAt"].asStr(""),
    reviewedBy = d["reviewedBy"].asNullableStr(),
    reviewReason = d["reviewReason"].asNullableStr()
  )
}

// Estimates, payments, stock movements, suppliers, purchase orders, and audit logs

fun Estimate.toFirestoreMap(): Map<String, Any> = cleanMap(
  "id" to id,
  "jobCardId" to jobCardId,
  "workshopId" to workshopId,
  "customerId" to customerId,
  "version" to version,
  "labourItems" to labourItems.map { it.toEmbeddedMap() },
  "partItems" to partItems.map { it.toEmbeddedMap() },
  "discount" to discount,
  "gstAmount" to gstAmount,
  "cgst" to cgst,
  "sgst" to sgst,
  "igst" to igst,
  "total" to total,
  "validTill" to validTill,
  "status" to status.name,
  "approvedAt" to approvedAt,
  "approvedBy" to approvedBy,
  "additionalWork" to additionalWork,
  "approvedAmount" to approvedAmount,
  "updatedAt" to FieldValue.serverTimestamp()
)

fun DocumentSnapshot.toEstimateOrNull(): Estimate? {
  val d = data ?: return null
  return Estimate(
    id = d["id"].asStr(id),
    jobCardId = d["jobCardId"].asStr(""),
    version = d["version"].asInt(1),
    labourItems = d["labourItems"].asMapList().map { it.toJobCardLaborItem() },
    partItems = d["partItems"].asMapList().map { it.toJobCardPartItem() },
    discount = d["discount"].asInt(0),
    gstAmount = d["gstAmount"].asInt(0),
    cgst = d["cgst"].asInt(0),
    sgst = d["sgst"].asInt(0),
    igst = d["igst"].asInt(0),
    total = d["total"].asInt(0),
    validTill = d["validTill"].asStr(""),
    status = safeEnum(d["status"], EstimateStatus.DRAFT),
    approvedAt = d["approvedAt"].asNullableStr(),
    approvedBy = d["approvedBy"].asNullableStr(),
    additionalWork = d["additionalWork"].asBool(false),
    approvedAmount = d["approvedAmount"].asInt(0),
    workshopId = d["workshopId"].asStr("ws_1"),
    customerId = d["customerId"].asStr("")
  )
}

fun Payment.toFirestoreMap(): Map<String, Any> = cleanMap(
  "id" to id,
  "invoiceId" to invoiceId,
  "workshopId" to workshopId,
  "customerId" to customerId,
  "amount" to amount,
  "method" to method.name,
  "reference" to reference,
  "receivedAt" to receivedAt,
  "receivedBy" to receivedBy,
  "type" to type.name,
  "notes" to notes,
  "idempotencyKey" to idempotencyKey,
  "updatedAt" to FieldValue.serverTimestamp()
)

fun DocumentSnapshot.toPaymentOrNull(): Payment? {
  val d = data ?: return null
  return Payment(
    id = d["id"].asStr(id),
    invoiceId = d["invoiceId"].asStr(""),
    amount = d["amount"].asInt(0),
    method = safeEnum(d["method"], PaymentMethod.CASH),
    reference = d["reference"].asStr(""),
    receivedAt = d["receivedAt"].asStr(""),
    receivedBy = d["receivedBy"].asStr(""),
    type = safeEnum(d["type"], PaymentType.FINAL),
    notes = d["notes"].asStr(""),
    idempotencyKey = d["idempotencyKey"].asStr(""),
    workshopId = d["workshopId"].asStr("ws_1"),
    customerId = d["customerId"].asStr("")
  )
}

fun StockMovement.toFirestoreMap(): Map<String, Any> = cleanMap(
  "id" to id,
  "workshopId" to workshopId,
  "partId" to partId,
  "type" to type.name,
  "qty" to qty,
  "reason" to reason,
  "jobCardId" to jobCardId,
  "purchaseId" to purchaseId,
  "doneBy" to doneBy,
  "at" to at,
  "previousQty" to previousQty,
  "newQty" to newQty,
  "referenceNumber" to referenceNumber,
  "createdAt" to FieldValue.serverTimestamp()
)

fun DocumentSnapshot.toStockMovementOrNull(): StockMovement? {
  val d = data ?: return null
  return StockMovement(
    id = d["id"].asStr(id),
    partId = d["partId"].asStr(""),
    type = safeEnum(d["type"], StockMovementType.ADJUSTMENT),
    qty = d["qty"].asInt(0),
    reason = d["reason"].asStr(""),
    jobCardId = d["jobCardId"].asNullableStr(),
    purchaseId = d["purchaseId"].asNullableStr(),
    doneBy = d["doneBy"].asStr(""),
    at = d["at"].asStr(""),
    previousQty = d["previousQty"].asInt(0),
    newQty = d["newQty"].asInt(0),
    referenceNumber = d["referenceNumber"].asStr(""),
    workshopId = d["workshopId"].asStr("ws_1")
  )
}

fun Supplier.toFirestoreMap(): Map<String, Any> = cleanMap(
  "id" to id,
  "workshopId" to workshopId,
  "name" to name,
  "phone" to phone,
  "email" to email,
  "gstin" to gstin,
  "address" to address,
  "city" to city,
  "paymentTermsDays" to paymentTermsDays,
  "balancePayable" to balancePayable,
  "isActive" to isActive,
  "notes" to notes,
  "products" to products,
  "updatedAt" to FieldValue.serverTimestamp()
)

fun DocumentSnapshot.toSupplierOrNull(): Supplier? {
  val d = data ?: return null
  return Supplier(
    id = d["id"].asStr(id),
    workshopId = d["workshopId"].asStr("ws_1"),
    name = d["name"].asStr(""),
    phone = d["phone"].asStr(""),
    email = d["email"].asStr(""),
    gstin = d["gstin"].asStr(""),
    address = d["address"].asStr(""),
    city = d["city"].asStr(""),
    paymentTermsDays = d["paymentTermsDays"].asInt(30),
    balancePayable = d["balancePayable"].asInt(0),
    isActive = d["isActive"].asBool(true),
    notes = d["notes"].asStr(""),
    products = d["products"].asStrList()
  )
}

fun PurchaseOrderItem.toEmbeddedMap(): Map<String, Any> = cleanMap(
  "partId" to partId,
  "partName" to partName,
  "orderQuantity" to orderQuantity,
  "unitCost" to unitCost,
  "receivedQuantity" to receivedQuantity
)

fun Map<*, *>.toPurchaseOrderItem(): PurchaseOrderItem = PurchaseOrderItem(
  partId = this["partId"].asStr(""),
  partName = this["partName"].asStr(""),
  orderQuantity = this["orderQuantity"].asInt(0),
  unitCost = this["unitCost"].asInt(0),
  receivedQuantity = this["receivedQuantity"].asInt(0)
)

fun PurchaseOrder.toFirestoreMap(): Map<String, Any> = cleanMap(
  "id" to id,
  "poNumber" to poNumber,
  "workshopId" to workshopId,
  "supplierId" to supplierId,
  "supplierName" to supplierName,
  "items" to items.map { it.toEmbeddedMap() },
  "subtotal" to subtotal,
  "taxAmount" to taxAmount,
  "totalAmount" to totalAmount,
  "status" to status.name,
  "orderedAt" to orderedAt,
  "expectedDeliveryAt" to expectedDeliveryAt,
  "createdBy" to createdBy,
  "notes" to notes,
  "updatedAt" to FieldValue.serverTimestamp()
)

fun DocumentSnapshot.toPurchaseOrderOrNull(): PurchaseOrder? {
  val d = data ?: return null
  return PurchaseOrder(
    id = d["id"].asStr(id),
    poNumber = d["poNumber"].asStr(id),
    workshopId = d["workshopId"].asStr("ws_1"),
    supplierId = d["supplierId"].asStr(""),
    supplierName = d["supplierName"].asStr(""),
    items = d["items"].asMapList().map { it.toPurchaseOrderItem() },
    subtotal = d["subtotal"].asInt(0),
    taxAmount = d["taxAmount"].asInt(0),
    totalAmount = d["totalAmount"].asInt(0),
    status = safeEnum(d["status"], PurchaseOrderStatus.DRAFT),
    orderedAt = d["orderedAt"].asStr(""),
    expectedDeliveryAt = d["expectedDeliveryAt"].asStr(""),
    createdBy = d["createdBy"].asStr(""),
    notes = d["notes"].asStr("")
  )
}

fun GoodsReceipt.toFirestoreMap(): Map<String, Any> = cleanMap(
  "id" to id,
  "grnNumber" to grnNumber,
  "purchaseOrderId" to purchaseOrderId,
  "supplierId" to supplierId,
  "workshopId" to workshopId,
  "itemsReceived" to itemsReceived.map { it.toEmbeddedMap() },
  "receivedAt" to receivedAt,
  "receivedBy" to receivedBy,
  "invoiceNumber" to invoiceNumber,
  "invoiceAmount" to invoiceAmount,
  "updatedAt" to FieldValue.serverTimestamp()
)

fun DocumentSnapshot.toGoodsReceiptOrNull(): GoodsReceipt? {
  val d = data ?: return null
  return GoodsReceipt(
    id = d["id"].asStr(id),
    grnNumber = d["grnNumber"].asStr(id),
    purchaseOrderId = d["purchaseOrderId"].asStr(""),
    supplierId = d["supplierId"].asStr(""),
    workshopId = d["workshopId"].asStr("ws_1"),
    itemsReceived = d["itemsReceived"].asMapList().map { it.toPurchaseOrderItem() },
    receivedAt = d["receivedAt"].asStr(""),
    receivedBy = d["receivedBy"].asStr(""),
    invoiceNumber = d["invoiceNumber"].asStr(""),
    invoiceAmount = d["invoiceAmount"].asInt(0)
  )
}

fun SupplierPayment.toFirestoreMap(): Map<String, Any> = cleanMap(
  "id" to id,
  "supplierId" to supplierId,
  "workshopId" to workshopId,
  "amount" to amount,
  "method" to method.name,
  "reference" to reference,
  "paidAt" to paidAt,
  "paidBy" to paidBy,
  "purchaseOrderId" to purchaseOrderId,
  "notes" to notes,
  "updatedAt" to FieldValue.serverTimestamp()
)

fun DocumentSnapshot.toSupplierPaymentOrNull(): SupplierPayment? {
  val d = data ?: return null
  return SupplierPayment(
    id = d["id"].asStr(id),
    supplierId = d["supplierId"].asStr(""),
    workshopId = d["workshopId"].asStr("ws_1"),
    amount = d["amount"].asInt(0),
    method = safeEnum(d["method"], PaymentMethod.BANK_TRANSFER),
    reference = d["reference"].asStr(""),
    paidAt = d["paidAt"].asStr(""),
    paidBy = d["paidBy"].asStr(""),
    purchaseOrderId = d["purchaseOrderId"].asNullableStr(),
    notes = d["notes"].asStr("")
  )
}

fun AuditEvent.toFirestoreMap(): Map<String, Any> = cleanMap(
  "id" to id,
  "workshopId" to workshopId,
  "who" to who,
  "action" to action,
  "entityType" to entityType,
  "entityId" to entityId,
  "reason" to reason,
  "at" to at,
  "previousState" to previousState,
  "newState" to newState,
  "createdAt" to FieldValue.serverTimestamp()
)

fun DocumentSnapshot.toAuditEventOrNull(): AuditEvent? {
  val d = data ?: return null
  return AuditEvent(
    id = d["id"].asStr(id),
    who = d["who"].asStr(""),
    action = d["action"].asStr(""),
    entityType = d["entityType"].asStr(""),
    entityId = d["entityId"].asStr(""),
    reason = d["reason"].asStr(""),
    at = d["at"].asStr(""),
    previousState = d["previousState"].asNullableStr(),
    newState = d["newState"].asNullableStr(),
    workshopId = d["workshopId"].asStr("ws_1")
  )
}

fun OdometerReading.toFirestoreMap(): Map<String, Any> = cleanMap(
  "id" to id,
  "vehicleId" to vehicleId,
  "customerId" to customerId,
  "workshopId" to workshopId,
  "km" to km,
  "recordedAt" to recordedAt,
  "jobCardId" to jobCardId,
  "updatedAt" to FieldValue.serverTimestamp()
)

fun DocumentSnapshot.toOdometerReadingOrNull(): OdometerReading? {
  val d = data ?: return null
  return OdometerReading(
    id = d["id"].asStr(id),
    vehicleId = d["vehicleId"].asStr(""),
    km = d["km"].asInt(0),
    recordedAt = d["recordedAt"].asStr(""),
    jobCardId = d["jobCardId"].asNullableStr(),
    customerId = d["customerId"].asStr(""),
    workshopId = d["workshopId"].asStr("ws_1")
  )
}

fun SettlementWithdrawal.toFirestoreMap(): Map<String, Any> = cleanMap(
  "id" to id,
  "workshopId" to workshopId,
  "workshopName" to workshopName,
  "amount" to amount,
  "status" to status.name,
  "bankName" to bankName,
  "accountNumberMasked" to accountNumberMasked,
  "ifscCode" to ifscCode,
  "accountHolderName" to accountHolderName,
  "upiId" to upiId,
  "requestedBy" to requestedBy,
  "createdAt" to createdAt,
  "confirmedAt" to confirmedAt,
  "confirmedBy" to confirmedBy,
  "transactionRef" to transactionRef,
  "adminNote" to adminNote,
  "updatedAt" to FieldValue.serverTimestamp()
)

fun DocumentSnapshot.toSettlementWithdrawalOrNull(): SettlementWithdrawal? {
  val d = data ?: return null
  val rawStatus = (d["status"] as? String)?.trim()?.uppercase() ?: ""
  val mappedStatus = when (rawStatus) {
    "CONFIRMED" -> SettlementWithdrawalStatus.CONFIRMED
    "REJECTED" -> SettlementWithdrawalStatus.REJECTED
    else -> SettlementWithdrawalStatus.PENDING_CONFIRMATION
  }
  val createdStr = when (val rawCreated = d["createdAt"]) {
    is String -> rawCreated
    is com.google.firebase.Timestamp -> java.text.SimpleDateFormat("dd MMM yyyy, hh:mm a", java.util.Locale.getDefault()).format(rawCreated.toDate())
    else -> d["createdAtText"].asStr("Just now")
  }
  return SettlementWithdrawal(
    id = d["id"].asStr(id),
    workshopId = d["workshopId"].asStr("ws_1"),
    workshopName = d["workshopName"].asStr("Workshop Partner"),
    amount = d["amount"].asInt(0),
    status = mappedStatus,
    bankName = d["bankName"].asStr(""),
    accountNumberMasked = d["accountNumberMasked"].asStr(""),
    ifscCode = d["ifscCode"].asStr(""),
    accountHolderName = d["accountHolderName"].asStr(""),
    upiId = d["upiId"].asNullableStr(),
    requestedBy = d["requestedBy"].asStr("Workshop Owner"),
    createdAt = createdStr,
    confirmedAt = d["confirmedAt"].asNullableStr(),
    confirmedBy = d["confirmedBy"].asNullableStr(),
    transactionRef = d["transactionRef"].asNullableStr(),
    adminNote = d["adminNote"].asNullableStr()
  )
}

fun DocumentSnapshot.toAdminAuditLogOrNull(): AdminAuditLog? {
  val d = data ?: return null
  return AdminAuditLog(
    id = d["id"].asStr(id),
    actionType = safeEnum(d["actionType"], AuditActionType.WORKSHOP_PROFILE_UPDATED),
    actorName = d["actorName"].asStr("Platform Admin"),
    actorRole = safeEnum(d["actorRole"], UserRole.ADMIN),
    entityName = d["entityName"].asStr(""),
    description = d["description"].asStr(""),
    timestamp = d["timestamp"].asStr("Just now"),
    previousValue = d["previousValue"].asNullableStr(),
    newValue = d["newValue"].asNullableStr()
  )
}

fun OfferCoupon.toFirestoreMap(): Map<String, Any> = cleanMap(
  "id" to id,
  "code" to code,
  "title" to title,
  "description" to description,
  "discountPercent" to discountPercent,
  "maxDiscount" to maxDiscount,
  "minSpend" to minSpend,
  "expiryDate" to expiryDate,
  "updatedAt" to FieldValue.serverTimestamp()
)

fun DocumentSnapshot.toOfferCouponOrNull(): OfferCoupon? {
  val d = data ?: return null
  val code = d["code"].asStr("")
  if (code.isBlank()) return null
  return OfferCoupon(
    id = d["id"].asStr(id),
    code = code,
    title = d["title"].asStr(code),
    description = d["description"].asStr(""),
    discountPercent = d["discountPercent"].asInt(10),
    maxDiscount = d["maxDiscount"].asInt(500),
    minSpend = d["minSpend"].asInt(0),
    expiryDate = d["expiryDate"].asStr("31 Dec 2026")
  )
}


