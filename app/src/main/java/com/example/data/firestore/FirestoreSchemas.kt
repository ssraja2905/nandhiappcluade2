package com.example.data.firestore

import androidx.annotation.Keep
import com.example.data.model.ApprovalStatus
import com.example.data.model.AuthProvider
import com.example.data.model.ServiceCategory
import com.example.data.model.User
import com.example.data.model.UserRole
import com.example.data.model.Workshop
import com.example.data.model.WorkshopService
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PropertyName
import com.google.firebase.firestore.ServerTimestamp

// Firestore collection and subcollection paths.
object FirestoreCollections {
  const val USERS = "users"
  const val WORKSHOPS = "workshops"
  const val SERVICES = "services"
  const val WORKSHOP_SERVICES = "services"
  const val PRODUCTS = "products"
  const val CARTS = "carts"
  const val SHOP_ORDERS = "shopOrders"
  const val BOOKINGS = "bookings"

  fun userPath(userId: String): String = "$USERS/$userId"
  fun workshopPath(workshopId: String): String = "$WORKSHOPS/$workshopId"
  fun workshopServicesPath(workshopId: String): String = "$WORKSHOPS/$workshopId/$WORKSHOP_SERVICES"
  fun workshopServicePath(workshopId: String, serviceId: String): String =
    "$WORKSHOPS/$workshopId/$WORKSHOP_SERVICES/$serviceId"
  fun platformServicePath(serviceId: String): String = "$SERVICES/$serviceId"
  fun productPath(productId: String): String = "$PRODUCTS/$productId"
  fun cartPath(uid: String): String = "$CARTS/$uid"
  fun shopOrderPath(orderId: String): String = "$SHOP_ORDERS/$orderId"
  fun bookingPath(bookingId: String): String = "$BOOKINGS/$bookingId"
}

// Client-side bounds checks matching Firestore security rules so bad inputs fail early.
object FirestoreSchemaValidator {
  private val ID_REGEX = Regex("^[a-zA-Z0-9_\\-]+$")
  private val VALID_USER_ROLES = setOf("CUSTOMER", "WORKSHOP_PARTNER", "ADMIN")
  private val VALID_AUTH_PROVIDERS = setOf("GOOGLE", "PHONE", "APPLE", "EMAIL_PASSWORD")
  private val VALID_APPROVAL_STATUSES = setOf("PENDING", "APPROVED", "REJECTED")

  fun requireValidId(id: String, label: String = "Document ID") {
    require(id.isNotBlank() && id.length <= 128 && ID_REGEX.matches(id)) {
      "$label must be 1-128 alphanumeric, underscore, or hyphen characters."
    }
  }

  fun validateUser(doc: UserDocument) {
    require(doc.name.trim().length in 1..120) { "User name must be between 1 and 120 characters." }
    require(doc.email.length <= 160) { "User email must be at most 160 characters." }
    require(doc.phone.length <= 24) { "User phone must be at most 24 characters." }
    require(doc.role in VALID_USER_ROLES) { "Invalid user role: ${doc.role}" }
    require(doc.authProvider in VALID_AUTH_PROVIDERS) { "Invalid auth provider: ${doc.authProvider}" }
    doc.workshopId?.let { require(it.length <= 128) { "workshopId must be at most 128 characters." } }
    doc.workshopName?.let { require(it.length <= 120) { "workshopName must be at most 120 characters." } }
    doc.profileImage?.let { require(it.length <= 2048) { "profileImage URL must be at most 2048 characters." } }
  }

  fun validateWorkshop(doc: WorkshopDocument) {
    require(doc.name.trim().length in 2..120) { "Workshop name must be between 2 and 120 characters." }
    require(doc.ownerName.length <= 100) { "Owner name must be at most 100 characters." }
    require(doc.phone.length <= 24) { "Workshop phone must be at most 24 characters." }
    require(doc.email.length <= 160) { "Workshop email must be at most 160 characters." }
    require(doc.address.length <= 300) { "Workshop address must be at most 300 characters." }
    require(doc.locality.length <= 120) { "Locality must be at most 120 characters." }
    require(doc.city.length <= 80) { "City must be at most 80 characters." }
    require(doc.state.length <= 80) { "State must be at most 80 characters." }
    require(doc.pincode.length <= 12) { "Pincode must be at most 12 characters." }
    require(doc.latitude in -90.0..90.0) { "Latitude must be within -90..90." }
    require(doc.longitude in -180.0..180.0) { "Longitude must be within -180..180." }
    require(doc.rating in 0.0..5.0) { "Rating must be within 0..5." }
    require(doc.reviewCount >= 0) { "Review count must be non-negative." }
    require(doc.startingPrice >= 0) { "Starting price must be non-negative." }
    require(doc.about.length <= 2000) { "About description must be at most 2000 characters." }
    require(doc.amenities.size <= 30) { "Amenities cannot exceed 30 entries." }
    require(doc.categories.size <= 30) { "Categories cannot exceed 30 entries." }
    require(doc.workingDays.size <= 7) { "Working days cannot exceed 7 entries." }
    require(doc.availableTimeSlots.size <= 32) { "Available time slots cannot exceed 32 entries." }
    require(doc.disabledTimeSlots.size <= 32) { "Disabled time slots cannot exceed 32 entries." }
    require(doc.holidayDates.size <= 60) { "Holiday dates cannot exceed 60 entries." }
    require(doc.approvalStatus in VALID_APPROVAL_STATUSES) {
      "Invalid approval status: ${doc.approvalStatus}"
    }
  }

  fun validateWorkshopService(doc: WorkshopServiceDocument) {
    require(doc.name.trim().length in 2..120) { "Service name must be between 2 and 120 characters." }
    require(doc.categoryId.trim().length in 1..64) { "Category ID must be between 1 and 64 characters." }
    require(doc.description.length <= 1000) { "Description must be at most 1000 characters." }
    require(doc.durationMinutes in 5..14400) { "Duration must be between 5 and 14400 minutes." }
    require(doc.standardPrice in 0..1_000_000) { "Standard price must be between 0 and 1,000,000." }
    doc.offerPrice?.let { offer ->
      require(offer in 0..doc.standardPrice) {
        "Offer price ($offer) must be non-negative and not exceed standard price (${doc.standardPrice})."
      }
    }
    require(doc.approvalStatus in VALID_APPROVAL_STATUSES) {
      "Invalid approval status: ${doc.approvalStatus}"
    }
    doc.rejectionReason?.let {
      require(it.length <= 500) { "Rejection reason must be at most 500 characters." }
    }
  }

  fun validatePlatformService(doc: PlatformServiceDocument) {
    require(doc.name.trim().length in 2..100) { "Platform service name must be between 2 and 100 characters." }
    require(doc.iconName.length <= 64) { "Icon name must be at most 64 characters." }
    require(doc.description.length <= 500) { "Description must be at most 500 characters." }
    require(doc.startingPrice in 0..1_000_000) { "Starting price must be between 0 and 1,000,000." }
    require(doc.sortOrder in 0..1000) { "Sort order must be between 0 and 1000." }
  }
}

// User document (/users/{userId})

@Keep
@IgnoreExtraProperties
data class UserDocument(
  @DocumentId val documentId: String = "",
  val uid: String = "",
  val name: String = "",
  val email: String = "",
  val phone: String = "",
  val role: String = UserRole.CUSTOMER.name,
  val workshopId: String? = null,
  val workshopName: String? = null,
  val authProvider: String = AuthProvider.GOOGLE.name,
  val profileImage: String? = null,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null
) {
  fun resolvedId(): String = documentId.ifBlank { uid }

  fun toCreateMap(ownerUid: String): Map<String, Any> = linkedMapOf<String, Any?>(
    "uid" to ownerUid,
    "name" to name.trim(),
    "email" to email.trim(),
    "phone" to phone.trim(),
    "role" to role,
    "workshopId" to workshopId?.takeIf { it.isNotBlank() },
    "workshopName" to workshopName?.takeIf { it.isNotBlank() },
    "authProvider" to authProvider,
    "profileImage" to profileImage?.takeIf { it.isNotBlank() },
    "createdAt" to FieldValue.serverTimestamp(),
    "updatedAt" to FieldValue.serverTimestamp()
  ).filterValues { it != null }.mapValues { it.value!! }

  fun toDomain(): User = User(
    id = resolvedId(),
    name = name,
    email = email,
    phone = phone,
    role = enumValues<UserRole>().firstOrNull { it.name.equals(role, ignoreCase = true) }
      ?: UserRole.CUSTOMER,
    workshopId = workshopId,
    authProvider = enumValues<AuthProvider>().firstOrNull { it.name.equals(authProvider, ignoreCase = true) }
      ?: AuthProvider.GOOGLE,
    profileImage = profileImage
  )

  companion object {
    fun fromDomain(user: User): UserDocument = UserDocument(
      documentId = user.id,
      uid = user.id,
      name = user.name,
      email = user.email,
      phone = user.phone,
      role = user.role.name,
      workshopId = user.workshopId,
      authProvider = user.authProvider.name,
      profileImage = user.profileImage
    )
  }
}

data class UserProfileUpdateRequest(
  val name: String? = null,
  val email: String? = null,
  val phone: String? = null,
  val authProvider: String? = null,
  val profileImage: String? = null,
  val workshopName: String? = null
) {
  fun toUpdateMap(): Map<String, Any> {
    val map = linkedMapOf<String, Any>()
    name?.let {
      val trimmed = it.trim()
      require(trimmed.length in 1..120) { "User name must be between 1 and 120 characters." }
      map["name"] = trimmed
    }
    email?.let {
      val trimmed = it.trim()
      require(trimmed.length <= 160) { "User email must be at most 160 characters." }
      map["email"] = trimmed
    }
    phone?.let {
      val trimmed = it.trim()
      require(trimmed.length <= 24) { "User phone must be at most 24 characters." }
      map["phone"] = trimmed
    }
    authProvider?.let { map["authProvider"] = it }
    profileImage?.let {
      require(it.length <= 2048) { "Profile image URL must be at most 2048 characters." }
      map["profileImage"] = it
    }
    workshopName?.let {
      require(it.length <= 120) { "Workshop name must be at most 120 characters." }
      map["workshopName"] = it.trim()
    }
    require(map.isNotEmpty()) { "At least one field must be provided for user update." }
    map["updatedAt"] = FieldValue.serverTimestamp()
    return map
  }
}

// Workshop document (/workshops/{workshopId})

@Keep
@IgnoreExtraProperties
data class WorkshopDocument(
  @DocumentId val documentId: String = "",
  val name: String = "",
  val ownerName: String = "",
  val ownerUserId: String = "",
  val phone: String = "",
  val email: String = "",
  val address: String = "",
  val locality: String = "",
  val city: String = "Coimbatore",
  val state: String = "Tamil Nadu",
  val pincode: String = "641004",
  val latitude: Double = 11.0168,
  val longitude: Double = 76.9558,
  val geohash: String = "",
  val rating: Double = 0.0,
  val reviewCount: Int = 0,
  val startingPrice: Int = 0,
  @get:PropertyName("isVerified") @PropertyName("isVerified") val isVerified: Boolean = false,
  @get:PropertyName("isOpen") @PropertyName("isOpen") val isOpen: Boolean = true,
  @get:PropertyName("isActive") @PropertyName("isActive") val isActive: Boolean = true,
  @get:PropertyName("isDoorstepAvailable") @PropertyName("isDoorstepAvailable") val isDoorstepAvailable: Boolean = true,
  val openingHours: String = "08:30 AM - 08:30 PM",
  val weeklyHolidays: String = "None (Open 7 Days)",
  val about: String = "",
  val amenities: List<String> = emptyList(),
  val categories: List<String> = emptyList(),
  val gstNumber: String = "",
  val upiId: String? = null,
  val approvalStatus: String = ApprovalStatus.PENDING.name,
  val workingDays: List<String> = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday"),
  val availableTimeSlots: List<String> = listOf(
    "09:30 AM - 10:30 AM",
    "11:30 AM - 12:30 PM",
    "02:00 PM - 03:00 PM",
    "03:30 PM - 04:30 PM",
    "05:00 PM - 06:00 PM"
  ),
  val disabledTimeSlots: List<String> = emptyList(),
  val holidayDates: List<String> = emptyList(),
  @get:PropertyName("isProEnabled") @PropertyName("isProEnabled") val isProEnabled: Boolean = false,
  @get:PropertyName("isShopEnabled") @PropertyName("isShopEnabled") val isShopEnabled: Boolean = false,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null
) {
  fun toCreateMap(resolvedOwnerUid: String, resolvedApprovalStatus: String = approvalStatus): Map<String, Any> =
    linkedMapOf<String, Any?>(
      "name" to name.trim(),
      "ownerName" to ownerName.trim(),
      "ownerUserId" to resolvedOwnerUid,
      "phone" to phone.trim(),
      "email" to email.trim(),
      "address" to address.trim(),
      "locality" to locality.trim(),
      "city" to city.trim(),
      "state" to state.trim(),
      "pincode" to pincode.trim(),
      "latitude" to latitude,
      "longitude" to longitude,
      "geohash" to geohash.trim(),
      "rating" to rating,
      "reviewCount" to reviewCount,
      "startingPrice" to startingPrice,
      "isVerified" to isVerified,
      "isOpen" to isOpen,
      "isActive" to isActive,
      "isDoorstepAvailable" to isDoorstepAvailable,
      "openingHours" to openingHours.trim(),
      "weeklyHolidays" to weeklyHolidays.trim(),
      "about" to about.trim(),
      "amenities" to amenities,
      "categories" to categories,
      "gstNumber" to gstNumber.trim(),
      "upiId" to upiId?.takeIf { it.isNotBlank() },
      "approvalStatus" to resolvedApprovalStatus,
      "workingDays" to workingDays,
      "availableTimeSlots" to availableTimeSlots,
      "disabledTimeSlots" to disabledTimeSlots,
      "holidayDates" to holidayDates,
      "isProEnabled" to isProEnabled,
      "isShopEnabled" to isShopEnabled,
      "createdAt" to FieldValue.serverTimestamp(),
      "updatedAt" to FieldValue.serverTimestamp()
    ).filterValues { it != null }.mapValues { it.value!! }

  fun toDomain(services: List<WorkshopService> = emptyList()): Workshop = Workshop(
    id = documentId,
    name = name,
    ownerName = ownerName,
    phone = phone,
    email = email.ifBlank { "support@nandhiapp.co.in" },
    address = address,
    locality = locality,
    city = city,
    state = state,
    pincode = pincode,
    latitude = latitude,
    longitude = longitude,
    distanceKm = 0.0,
    geohash = geohash,
    rating = rating,
    reviewCount = reviewCount,
    startingPrice = startingPrice,
    isVerified = isVerified,
    isOpen = isOpen,
    openingHours = openingHours,
    weeklyHolidays = weeklyHolidays,
    about = about,
    amenities = amenities,
    categories = categories,
    services = services,
    gstNumber = gstNumber,
    approvalStatus = enumValues<ApprovalStatus>().firstOrNull {
      it.name.equals(approvalStatus, ignoreCase = true)
    } ?: ApprovalStatus.PENDING,
    isActive = isActive,
    isDoorstepAvailable = isDoorstepAvailable,
    upiId = upiId,
    workingDays = workingDays,
    availableTimeSlots = availableTimeSlots,
    disabledTimeSlots = disabledTimeSlots,
    holidayDates = holidayDates,
    ownerUserId = ownerUserId,
    isProEnabled = isProEnabled,
    isShopEnabled = isShopEnabled
  )

  companion object {
    fun fromDomain(workshop: Workshop): WorkshopDocument = WorkshopDocument(
      documentId = workshop.id,
      name = workshop.name,
      ownerName = workshop.ownerName,
      ownerUserId = workshop.ownerUserId,
      phone = workshop.phone,
      email = workshop.email,
      address = workshop.address,
      locality = workshop.locality,
      city = workshop.city,
      state = workshop.state,
      pincode = workshop.pincode,
      latitude = workshop.latitude,
      longitude = workshop.longitude,
      geohash = workshop.geohash,
      rating = workshop.rating,
      reviewCount = workshop.reviewCount,
      startingPrice = workshop.startingPrice,
      isVerified = workshop.isVerified,
      isOpen = workshop.isOpen,
      isActive = workshop.isActive,
      isDoorstepAvailable = workshop.isDoorstepAvailable,
      openingHours = workshop.openingHours,
      weeklyHolidays = workshop.weeklyHolidays,
      about = workshop.about,
      amenities = workshop.amenities,
      categories = workshop.categories,
      gstNumber = workshop.gstNumber,
      upiId = workshop.upiId,
      approvalStatus = workshop.approvalStatus.name,
      workingDays = workshop.workingDays,
      availableTimeSlots = workshop.availableTimeSlots,
      disabledTimeSlots = workshop.disabledTimeSlots,
      holidayDates = workshop.holidayDates,
      isProEnabled = workshop.isProEnabled,
      isShopEnabled = workshop.isShopEnabled
    )
  }
}

data class WorkshopUpdateRequest(
  val name: String? = null,
  val ownerName: String? = null,
  val phone: String? = null,
  val email: String? = null,
  val address: String? = null,
  val locality: String? = null,
  val city: String? = null,
  val state: String? = null,
  val pincode: String? = null,
  val latitude: Double? = null,
  val longitude: Double? = null,
  val startingPrice: Int? = null,
  val isOpen: Boolean? = null,
  val isActive: Boolean? = null,
  val isDoorstepAvailable: Boolean? = null,
  val openingHours: String? = null,
  val weeklyHolidays: String? = null,
  val about: String? = null,
  val amenities: List<String>? = null,
  val categories: List<String>? = null,
  val gstNumber: String? = null,
  val upiId: String? = null,
  val workingDays: List<String>? = null,
  val availableTimeSlots: List<String>? = null,
  val disabledTimeSlots: List<String>? = null,
  val holidayDates: List<String>? = null
) {
  fun toUpdateMap(): Map<String, Any> {
    val map = linkedMapOf<String, Any>()
    name?.let {
      val trimmed = it.trim()
      require(trimmed.length in 2..120) { "Workshop name must be between 2 and 120 characters." }
      map["name"] = trimmed
    }
    ownerName?.let {
      require(it.length <= 100) { "Owner name must be at most 100 characters." }
      map["ownerName"] = it.trim()
    }
    phone?.let {
      require(it.length <= 24) { "Phone must be at most 24 characters." }
      map["phone"] = it.trim()
    }
    email?.let {
      require(it.length <= 160) { "Email must be at most 160 characters." }
      map["email"] = it.trim()
    }
    address?.let {
      require(it.length <= 300) { "Address must be at most 300 characters." }
      map["address"] = it.trim()
    }
    locality?.let {
      require(it.length <= 120) { "Locality must be at most 120 characters." }
      map["locality"] = it.trim()
    }
    city?.let {
      require(it.length <= 80) { "City must be at most 80 characters." }
      map["city"] = it.trim()
    }
    state?.let {
      require(it.length <= 80) { "State must be at most 80 characters." }
      map["state"] = it.trim()
    }
    pincode?.let {
      require(it.length <= 12) { "Pincode must be at most 12 characters." }
      map["pincode"] = it.trim()
    }
    latitude?.let {
      require(it in -90.0..90.0) { "Latitude must be within -90..90." }
      map["latitude"] = it
    }
    longitude?.let {
      require(it in -180.0..180.0) { "Longitude must be within -180..180." }
      map["longitude"] = it
    }
    startingPrice?.let {
      require(it >= 0) { "Starting price must be non-negative." }
      map["startingPrice"] = it
    }
    isOpen?.let { map["isOpen"] = it }
    isActive?.let { map["isActive"] = it }
    isDoorstepAvailable?.let { map["isDoorstepAvailable"] = it }
    openingHours?.let {
      require(it.length <= 100) { "Opening hours must be at most 100 characters." }
      map["openingHours"] = it.trim()
    }
    weeklyHolidays?.let {
      require(it.length <= 100) { "Weekly holidays must be at most 100 characters." }
      map["weeklyHolidays"] = it.trim()
    }
    about?.let {
      require(it.length <= 2000) { "About must be at most 2000 characters." }
      map["about"] = it.trim()
    }
    amenities?.let {
      require(it.size <= 30) { "Amenities cannot exceed 30 entries." }
      map["amenities"] = it
    }
    categories?.let {
      require(it.size <= 30) { "Categories cannot exceed 30 entries." }
      map["categories"] = it
    }
    gstNumber?.let {
      require(it.length <= 24) { "GST number must be at most 24 characters." }
      map["gstNumber"] = it.trim()
    }
    upiId?.let {
      require(it.length <= 100) { "UPI ID must be at most 100 characters." }
      map["upiId"] = it.trim()
    }
    workingDays?.let {
      require(it.size <= 7) { "Working days cannot exceed 7 entries." }
      map["workingDays"] = it
    }
    availableTimeSlots?.let {
      require(it.size <= 32) { "Available time slots cannot exceed 32 entries." }
      map["availableTimeSlots"] = it
    }
    disabledTimeSlots?.let {
      require(it.size <= 32) { "Disabled time slots cannot exceed 32 entries." }
      map["disabledTimeSlots"] = it
    }
    holidayDates?.let {
      require(it.size <= 60) { "Holiday dates cannot exceed 60 entries." }
      map["holidayDates"] = it
    }
    require(map.isNotEmpty()) { "At least one field must be provided for workshop update." }
    map["updatedAt"] = FieldValue.serverTimestamp()
    return map
  }
}

// Workshop service document (/workshops/{workshopId}/services/{serviceId})

@Keep
@IgnoreExtraProperties
data class WorkshopServiceDocument(
  @DocumentId val documentId: String = "",
  val workshopId: String = "",
  val categoryId: String = "",
  val name: String = "",
  val description: String = "",
  val durationMinutes: Int = 30,
  val standardPrice: Int = 0,
  val offerPrice: Int? = null,
  val effectivePrice: Int = offerPrice ?: standardPrice,
  @get:PropertyName("isAvailable") @PropertyName("isAvailable") val isAvailable: Boolean = true,
  val approvalStatus: String = ApprovalStatus.APPROVED.name,
  val rejectionReason: String? = null,
  @get:PropertyName("isDeleted") @PropertyName("isDeleted") val isDeleted: Boolean = false,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null
) {
  fun toCreateMap(parentWorkshopId: String): Map<String, Any> {
    val computedEffective = offerPrice ?: standardPrice
    return linkedMapOf<String, Any?>(
      "workshopId" to parentWorkshopId,
      "categoryId" to categoryId.trim(),
      "name" to name.trim(),
      "description" to description.trim(),
      "durationMinutes" to durationMinutes,
      "standardPrice" to standardPrice,
      "offerPrice" to offerPrice,
      "effectivePrice" to computedEffective,
      "isAvailable" to isAvailable,
      "approvalStatus" to approvalStatus,
      "rejectionReason" to rejectionReason?.takeIf { it.isNotBlank() },
      "isDeleted" to isDeleted,
      "createdAt" to FieldValue.serverTimestamp(),
      "updatedAt" to FieldValue.serverTimestamp()
    ).filterValues { it != null }.mapValues { it.value!! }
  }

  fun toDomain(): WorkshopService = WorkshopService(
    id = documentId,
    categoryId = categoryId,
    name = name,
    description = description,
    durationMinutes = durationMinutes,
    standardPrice = standardPrice,
    offerPrice = offerPrice,
    isAvailable = isAvailable,
    approvalStatus = enumValues<ApprovalStatus>().firstOrNull {
      it.name.equals(approvalStatus, ignoreCase = true)
    } ?: ApprovalStatus.APPROVED,
    rejectionReason = rejectionReason,
    isDeleted = isDeleted
  )

  companion object {
    fun fromDomain(workshopId: String, service: WorkshopService): WorkshopServiceDocument =
      WorkshopServiceDocument(
        documentId = service.id,
        workshopId = workshopId,
        categoryId = service.categoryId,
        name = service.name,
        description = service.description,
        durationMinutes = service.durationMinutes,
        standardPrice = service.standardPrice,
        offerPrice = service.offerPrice,
        effectivePrice = service.effectivePrice,
        isAvailable = service.isAvailable,
        approvalStatus = service.approvalStatus.name,
        rejectionReason = service.rejectionReason,
        isDeleted = service.isDeleted
      )
  }
}

data class WorkshopServiceUpdateRequest(
  val categoryId: String? = null,
  val name: String? = null,
  val description: String? = null,
  val durationMinutes: Int? = null,
  val standardPrice: Int? = null,
  val offerPrice: Int? = null,
  val clearOfferPrice: Boolean = false,
  val isAvailable: Boolean? = null,
  val approvalStatus: ApprovalStatus? = null,
  val rejectionReason: String? = null,
  val isDeleted: Boolean? = null
) {
  fun toUpdateMap(): Map<String, Any> {
    val map = linkedMapOf<String, Any>()
    categoryId?.let {
      val trimmed = it.trim()
      require(trimmed.length in 1..64) { "Category ID must be between 1 and 64 characters." }
      map["categoryId"] = trimmed
    }
    name?.let {
      val trimmed = it.trim()
      require(trimmed.length in 2..120) { "Service name must be between 2 and 120 characters." }
      map["name"] = trimmed
    }
    description?.let {
      require(it.length <= 1000) { "Description must be at most 1000 characters." }
      map["description"] = it.trim()
    }
    durationMinutes?.let {
      require(it in 5..14400) { "Duration must be between 5 and 14400 minutes." }
      map["durationMinutes"] = it
    }
    standardPrice?.let {
      require(it in 0..1_000_000) { "Standard price must be between 0 and 1,000,000." }
      map["standardPrice"] = it
    }
    if (clearOfferPrice) {
      map["offerPrice"] = FieldValue.delete()
      standardPrice?.let { map["effectivePrice"] = it }
    } else if (offerPrice != null) {
      require(offerPrice in 0..1_000_000) { "Offer price must be between 0 and 1,000,000." }
      standardPrice?.let { std ->
        require(offerPrice <= std) { "Offer price ($offerPrice) cannot exceed standard price ($std)." }
      }
      map["offerPrice"] = offerPrice
      map["effectivePrice"] = offerPrice
    } else if (standardPrice != null) {
      map["effectivePrice"] = standardPrice
    }
    isAvailable?.let { map["isAvailable"] = it }
    approvalStatus?.let { map["approvalStatus"] = it.name }
    rejectionReason?.let {
      require(it.length <= 500) { "Rejection reason must be at most 500 characters." }
      map["rejectionReason"] = it.trim()
    }
    isDeleted?.let { map["isDeleted"] = it }
    require(map.isNotEmpty()) { "At least one field must be provided for service update." }
    map["updatedAt"] = FieldValue.serverTimestamp()
    return map
  }
}

// Platform service catalog (/services/{serviceId})

@Keep
@IgnoreExtraProperties
data class PlatformServiceDocument(
  @DocumentId val documentId: String = "",
  val name: String = "",
  val iconName: String = "",
  val description: String = "",
  val startingPrice: Int = 0,
  @get:PropertyName("isPopular") @PropertyName("isPopular") val isPopular: Boolean = false,
  @get:PropertyName("isActive") @PropertyName("isActive") val isActive: Boolean = true,
  val sortOrder: Int = 0,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null
) {
  fun toCreateMap(): Map<String, Any> = linkedMapOf<String, Any?>(
    "name" to name.trim(),
    "iconName" to iconName.trim(),
    "description" to description.trim(),
    "startingPrice" to startingPrice,
    "isPopular" to isPopular,
    "isActive" to isActive,
    "sortOrder" to sortOrder,
    "createdAt" to FieldValue.serverTimestamp(),
    "updatedAt" to FieldValue.serverTimestamp()
  ).filterValues { it != null }.mapValues { it.value!! }

  fun toDomain(): ServiceCategory = ServiceCategory(
    id = documentId,
    name = name,
    iconName = iconName,
    description = description,
    startingPrice = startingPrice,
    isPopular = isPopular
  )

  companion object {
    fun fromDomain(category: ServiceCategory, sortOrder: Int = 0): PlatformServiceDocument =
      PlatformServiceDocument(
        documentId = category.id,
        name = category.name,
        iconName = category.iconName,
        description = category.description,
        startingPrice = category.startingPrice,
        isPopular = category.isPopular,
        isActive = true,
        sortOrder = sortOrder
      )
  }
}

data class PlatformServiceUpdateRequest(
  val name: String? = null,
  val iconName: String? = null,
  val description: String? = null,
  val startingPrice: Int? = null,
  val isPopular: Boolean? = null,
  val isActive: Boolean? = null,
  val sortOrder: Int? = null
) {
  fun toUpdateMap(): Map<String, Any> {
    val map = linkedMapOf<String, Any>()
    name?.let {
      val trimmed = it.trim()
      require(trimmed.length in 2..100) { "Platform service name must be between 2 and 100 characters." }
      map["name"] = trimmed
    }
    iconName?.let {
      require(it.length <= 64) { "Icon name must be at most 64 characters." }
      map["iconName"] = it.trim()
    }
    description?.let {
      require(it.length <= 500) { "Description must be at most 500 characters." }
      map["description"] = it.trim()
    }
    startingPrice?.let {
      require(it in 0..1_000_000) { "Starting price must be between 0 and 1,000,000." }
      map["startingPrice"] = it
    }
    isPopular?.let { map["isPopular"] = it }
    isActive?.let { map["isActive"] = it }
    sortOrder?.let {
      require(it in 0..1000) { "Sort order must be between 0 and 1000." }
      map["sortOrder"] = it
    }
    require(map.isNotEmpty()) { "At least one field must be provided for platform service update." }
    map["updatedAt"] = FieldValue.serverTimestamp()
    return map
  }
}

// DocumentSnapshot mapping helpers

private fun Any?.safeInt(default: Int = 0): Int = (this as? Number)?.toInt() ?: default
private fun Any?.safeDouble(default: Double = 0.0): Double = (this as? Number)?.toDouble() ?: default
private fun Any?.safeBool(default: Boolean = false): Boolean = this as? Boolean ?: default
private fun Any?.safeStr(default: String = ""): String = this as? String ?: default
private fun Any?.safeNullableStr(): String? = (this as? String)?.takeIf { it.isNotBlank() }
private fun Any?.safeStrList(): List<String> = (this as? List<*>)?.mapNotNull { it as? String } ?: emptyList()

fun DocumentSnapshot.toUserDocumentOrNull(): UserDocument? {
  val data = getData(DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) ?: return null
  return UserDocument(
    documentId = id,
    uid = data["uid"].safeStr(id),
    name = data["name"].safeStr(""),
    email = data["email"].safeStr(""),
    phone = data["phone"].safeStr(""),
    role = data["role"].safeStr(UserRole.CUSTOMER.name).uppercase(),
    workshopId = data["workshopId"].safeNullableStr(),
    workshopName = data["workshopName"].safeNullableStr(),
    authProvider = data["authProvider"].safeStr(AuthProvider.GOOGLE.name).uppercase(),
    profileImage = data["profileImage"].safeNullableStr(),
    createdAt = data["createdAt"] as? Timestamp,
    updatedAt = data["updatedAt"] as? Timestamp
  )
}

fun DocumentSnapshot.toWorkshopDocumentOrNull(): WorkshopDocument? {
  val data = getData(DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) ?: return null
  return WorkshopDocument(
    documentId = id,
    name = data["name"].safeStr(""),
    ownerName = data["ownerName"].safeStr(""),
    ownerUserId = data["ownerUserId"].safeStr(""),
    phone = data["phone"].safeStr(""),
    email = data["email"].safeStr(""),
    address = data["address"].safeStr(""),
    locality = data["locality"].safeStr(""),
    city = data["city"].safeStr("Coimbatore"),
    state = data["state"].safeStr("Tamil Nadu"),
    pincode = data["pincode"].safeStr("641004"),
    latitude = data["latitude"].safeDouble(11.0168),
    longitude = data["longitude"].safeDouble(76.9558),
    geohash = data["geohash"].safeStr(""),
    rating = data["rating"].safeDouble(0.0),
    reviewCount = data["reviewCount"].safeInt(0),
    startingPrice = data["startingPrice"].safeInt(0),
    isVerified = data["isVerified"].safeBool(false),
    isOpen = data["isOpen"].safeBool(true),
    isActive = data["isActive"].safeBool(true),
    isDoorstepAvailable = data["isDoorstepAvailable"].safeBool(true),
    openingHours = data["openingHours"].safeStr("08:30 AM - 08:30 PM"),
    weeklyHolidays = data["weeklyHolidays"].safeStr("None (Open 7 Days)"),
    about = data["about"].safeStr(""),
    amenities = data["amenities"].safeStrList(),
    categories = data["categories"].safeStrList(),
    gstNumber = data["gstNumber"].safeStr(""),
    upiId = data["upiId"].safeNullableStr(),
    approvalStatus = data["approvalStatus"].safeStr(ApprovalStatus.PENDING.name).uppercase(),
    workingDays = data["workingDays"].safeStrList().ifEmpty {
      listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")
    },
    availableTimeSlots = data["availableTimeSlots"].safeStrList(),
    disabledTimeSlots = data["disabledTimeSlots"].safeStrList(),
    holidayDates = data["holidayDates"].safeStrList(),
    isProEnabled = data["isProEnabled"].safeBool(false),
    isShopEnabled = data["isShopEnabled"].safeBool(false),
    createdAt = data["createdAt"] as? Timestamp,
    updatedAt = data["updatedAt"] as? Timestamp
  )
}

fun DocumentSnapshot.toWorkshopServiceDocumentOrNull(fallbackWorkshopId: String = ""): WorkshopServiceDocument? {
  val data = getData(DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) ?: return null
  val stdPrice = data["standardPrice"].safeInt(0)
  val offer = (data["offerPrice"] as? Number)?.toInt()
  return WorkshopServiceDocument(
    documentId = id,
    workshopId = data["workshopId"].safeStr(fallbackWorkshopId),
    categoryId = data["categoryId"].safeStr("cat_service"),
    name = data["name"].safeStr(""),
    description = data["description"].safeStr(""),
    durationMinutes = data["durationMinutes"].safeInt(30),
    standardPrice = stdPrice,
    offerPrice = offer,
    effectivePrice = data["effectivePrice"].safeInt(offer ?: stdPrice),
    isAvailable = data["isAvailable"].safeBool(true),
    approvalStatus = data["approvalStatus"].safeStr(ApprovalStatus.APPROVED.name).uppercase(),
    rejectionReason = data["rejectionReason"].safeNullableStr(),
    isDeleted = data["isDeleted"].safeBool(false),
    createdAt = data["createdAt"] as? Timestamp,
    updatedAt = data["updatedAt"] as? Timestamp
  )
}

fun DocumentSnapshot.toPlatformServiceDocumentOrNull(): PlatformServiceDocument? {
  val data = getData(DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) ?: return null
  return PlatformServiceDocument(
    documentId = id,
    name = data["name"].safeStr(""),
    iconName = data["iconName"].safeStr(""),
    description = data["description"].safeStr(""),
    startingPrice = data["startingPrice"].safeInt(0),
    isPopular = data["isPopular"].safeBool(false),
    isActive = data["isActive"].safeBool(true),
    sortOrder = data["sortOrder"].safeInt(0),
    createdAt = data["createdAt"] as? Timestamp,
    updatedAt = data["updatedAt"] as? Timestamp
  )
}
