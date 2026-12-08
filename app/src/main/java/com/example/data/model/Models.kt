package com.example.data.model

enum class UserRole {
  CUSTOMER,
  WORKSHOP_PARTNER,
  ADMIN
}

enum class AuthProvider {
  EMAIL_PASSWORD,
  GOOGLE,
  APPLE,
  PHONE
}

data class WorkshopBankingDetails(
  val accountHolderName: String,
  val bankName: String,
  val accountNumber: String,
  val ifscCode: String,
  val branchName: String,
  val upiId: String? = null,
  val isVerified: Boolean = true
) {
  val maskedAccountNumber: String
    get() {
      val trimmed = accountNumber.trim()
      return if (trimmed.length > 4) {
        "XXXX XXXX " + trimmed.takeLast(4)
      } else {
        "XXXX $trimmed"
      }
    }
}

data class User(
  val id: String,
  val name: String,
  val email: String,
  val phone: String,
  val role: UserRole,
  val workshopId: String? = null,
  val authProvider: AuthProvider = AuthProvider.EMAIL_PASSWORD,
  val profileImage: String? = null
)

data class AuthSession(
  val currentUser: User?,
  val isAuthenticated: Boolean = false,
  val token: String? = null
)

enum class ApprovalStatus(val display: String) {
  PENDING("Pending Approval"),
  APPROVED("Approved / Live"),
  REJECTED("Rejected")
}

enum class ApprovalRequestType(val display: String) {
  NEW_WORKSHOP("New Workshop Registration"),
  WORKSHOP_PROFILE_CHANGE("Workshop Profile Change"),
  NEW_SERVICE("New Service Addition"),
  SERVICE_CHANGE("Service Modification"),
  SERVICE_PRICE_CHANGE("Service Price Change"),
  NEW_OFFER("New Promotional Offer"),
  OFFER_CHANGE("Offer Modification")
}

data class WorkshopProfileUpdate(
  val name: String,
  val ownerName: String,
  val phone: String,
  val email: String,
  val address: String,
  val locality: String = "",
  val city: String,
  val state: String = "Tamil Nadu",
  val pincode: String = "641004",
  val latitude: Double? = null,
  val longitude: Double? = null,
  val openingHours: String,
  val weeklyHolidays: String,
  val about: String,
  val gstNumber: String,
  val amenities: List<String>,
  val isDoorstepAvailable: Boolean = true,
  val logoBase64: String? = null
)

data class WorkshopOffer(
  val id: String,
  val workshopId: String,
  val title: String,
  val description: String,
  val applicableServiceName: String,
  val originalPrice: Int,
  val offerPrice: Int,
  val discountPercent: Int,
  val startDate: String,
  val endDate: String,
  val terms: String,
  val status: ApprovalStatus = ApprovalStatus.PENDING,
  val isActive: Boolean = true,
  val rejectionReason: String? = null
)

data class ApprovalRequest(
  val id: String,
  val workshopId: String,
  val workshopName: String,
  val userId: String,
  val requestType: ApprovalRequestType,
  val entityId: String, // serviceId, offerId, or workshopId
  val title: String,
  val description: String,
  val previousValue: String? = null,
  val proposedValue: String,
  val status: ApprovalStatus = ApprovalStatus.PENDING,
  val adminComments: String? = null,
  val createdAt: String,
  val updatedAt: String,
  val servicePayload: WorkshopService? = null,
  val offerPayload: WorkshopOffer? = null,
  val profilePayload: WorkshopProfileUpdate? = null
)

data class WorkshopRegistrationRequest(
  val referenceNumber: String,
  val workshopName: String,
  val ownerName: String,
  val email: String,
  val phone: String,
  val address: String = "",
  val city: String = "Coimbatore",
  val state: String = "Tamil Nadu",
  val pincode: String = "",
  val gstNumber: String = "",
  val authProvider: String = "EMAIL_PASSWORD",
  val status: ApprovalStatus = ApprovalStatus.PENDING,
  val rejectionReason: String? = null,
  val emailNotificationStatus: String = "QUEUED",
  val createdAt: String = "Just now",
  val updatedAt: String = "Just now",
  val approvedWorkshopId: String? = null,
  val approvedUid: String? = null
)

data class AppNotification(
  val id: String,
  val recipientUserId: String? = null,
  val recipientRole: UserRole,
  val workshopId: String? = null,
  val title: String,
  val message: String,
  val type: String = "SYSTEM", // APPROVAL, BOOKING, SYSTEM, OFFER, JOB_CARD, ESTIMATE
  val timestamp: String,
  val isRead: Boolean = false
)

enum class VehicleType {
  CAR,
  SUV,
  BIKE,
  COMMERCIAL
}

enum class FuelType {
  PETROL,
  DIESEL,
  CNG,
  EV,
  HYBRID
}

data class Vehicle(
  val id: String,
  val make: String,
  val model: String,
  val year: Int,
  val type: VehicleType,
  val fuelType: FuelType,
  val regNumber: String,
  val tyreSize: String = "195/65 R15",
  val odometerKm: Int = 24500,
  val lastServiceDate: String = "12 Aug 2026",
  val insuranceExpiryDate: String = "15 Nov 2026",
  val pollutionExpiryDate: String = "28 Oct 2026",
  val isDefault: Boolean = false,
  // CRM / ERP Garage Management Extensions
  val customerId: String = "",
  val variant: String = "",
  val odometerUpdatedAt: String = "",
  val insuranceExpiry: String = "",
  val nextServiceDate: String = "",
  val nextServiceKm: Int = 0,
  val photos: List<String> = emptyList(),
  val userId: String = customerId
) {
  val registrationNumber: String get() = regNumber.replace(" ", "").uppercase()
}

data class ServiceCategory(
  val id: String,
  val name: String,
  val iconName: String,
  val description: String,
  val startingPrice: Int,
  val isPopular: Boolean = false
)

data class WorkshopService(
  val id: String,
  val categoryId: String,
  val name: String,
  val description: String,
  val durationMinutes: Int,
  val standardPrice: Int,
  val offerPrice: Int? = null,
  val isAvailable: Boolean = true,
  val approvalStatus: ApprovalStatus = ApprovalStatus.APPROVED,
  val rejectionReason: String? = null,
  val isDeleted: Boolean = false
) {
  val effectivePrice: Int get() = offerPrice ?: standardPrice
  val discountPercent: Int get() = if (offerPrice != null && standardPrice > 0 && offerPrice < standardPrice) {
    (((standardPrice - offerPrice).toDouble() / standardPrice) * 100).toInt()
  } else 0
}

data class Workshop(
  val id: String,
  val name: String,
  val ownerName: String,
  val phone: String,
  val email: String = "support@nandhiapp.co.in",
  val address: String,
  val locality: String,
  val city: String = "Coimbatore",
  val state: String = "Tamil Nadu",
  val pincode: String = "641004",
  val latitude: Double,
  val longitude: Double,
  val distanceKm: Double,
  val geohash: String = "",
  val rating: Double,
  val reviewCount: Int,
  val startingPrice: Int,
  val isVerified: Boolean = true,
  val isOpen: Boolean = true,
  val openingHours: String = "08:30 AM - 08:30 PM",
  val weeklyHolidays: String = "None (Open 7 Days)",
  val about: String = "Premier automotive care centre equipped with 3D alignment sensors, nitrogen plant, foam detailing stations, and OEM diagnostic scanners.",
  val amenities: List<String> = listOf("AC Lounge", "Wi-Fi", "UPI / Card Accepted", "Customer CCTV View"),
  val categories: List<String>,
  val services: List<WorkshopService>,
  val offers: List<WorkshopOffer> = emptyList(),
  val activeOfferText: String? = null,
  val gstNumber: String = "",
  val isGstVerified: Boolean = false,
  val isGstUnregistered: Boolean = false,
  val unsettledEarnings: Int = 0,
  val approvalStatus: ApprovalStatus = ApprovalStatus.APPROVED,
  val bankingDetails: WorkshopBankingDetails? = null,
  val registrationDate: String = "15 Jan 2026",
  val isActive: Boolean = true,
  val isDoorstepAvailable: Boolean = true,
  val logoBase64: String? = null,
  val allowNegativeStock: Boolean = false,
  val upiId: String? = null,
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
  val ownerUserId: String = "",
  val isProEnabled: Boolean = false,
  val isShopEnabled: Boolean = false
) {
  val resolvedUpiId: String? get() = upiId ?: bankingDetails?.upiId
  val enabledTimeSlots: List<String> get() = availableTimeSlots.filterNot { disabledTimeSlots.contains(it) }
}

data class VahanVehicleDetails(
  val regNumber: String,
  val make: String,
  val model: String,
  val year: Int,
  val vehicleType: VehicleType,
  val fuelType: FuelType,
  val tyreSize: String,
  val registrationDate: String,
  val insuranceExpiryDate: String,
  val pollutionExpiryDate: String,
  val fitnessExpiryDate: String,
  val rtoOffice: String,
  val ownerNameMasked: String = "S**** P*******"
)

enum class BookingStatus(val display: String) {
  REQUESTED("Pending Confirmation"),
  ACCEPTED("Workshop Accepted"),
  VEHICLE_RECEIVED("Vehicle Received"),
  SERVICE_STARTED("Service in Progress"),
  SERVICE_COMPLETED("Service Completed"),
  READY_FOR_PICKUP("Ready for Pickup"),
  DELIVERED("Delivered & Closed"),
  CANCELLED("Cancelled")
}

data class StatusHistoryItem(
  val previousStatus: BookingStatus?,
  val newStatus: BookingStatus,
  val date: String,
  val time: String,
  val changedBy: String,
  val serviceAdvisor: String? = null
)

data class BookingTimelineItem(
  val status: BookingStatus,
  val title: String,
  val time: String,
  val note: String,
  val isCompleted: Boolean,
  val serviceAdvisor: String? = null
)

data class Invoice(
  val invoiceNumber: String,
  val date: String,
  val partsTotal: Int,
  val labourTotal: Int,
  val discountTotal: Int,
  val gstAmount: Int, // 18%
  val grandTotal: Int,
  val paymentMode: String,
  val isPaid: Boolean,
  // CRM / ERP Garage Management Extensions
  val jobCardId: String = "",
  val customerId: String = "",
  val items: List<InvoiceItemDetail> = emptyList(),
  val subtotal: Int = partsTotal + labourTotal,
  val discount: Int = discountTotal,
  val cgst: Int = gstAmount / 2,
  val sgst: Int = gstAmount / 2,
  val igst: Int = 0,
  val total: Int = grandTotal,
  val status: InvoiceStatus = if (isPaid) InvoiceStatus.ISSUED else InvoiceStatus.DRAFT,
  val issuedAt: String = date,
  val workshopGstin: String = "",
  val customerGstin: String = "",
  val paidAmount: Int = if (isPaid) grandTotal else 0,
  val workshopId: String = "ws_1"
) {
  val balanceAmount: Int get() = (grandTotal - paidAmount).coerceAtLeast(0)
}

data class InvoiceItemDetail(
  val itemId: String = "",
  val description: String,
  val quantity: Double = 1.0,
  val unitPrice: Int,
  val total: Int,
  val itemType: String = "PART", // PART or LABOUR
  val hsnSac: String = if (itemType == "PART") "8708" else "9987",
  val gstRate: Int = 18
)

enum class InvoiceStatus(val displayName: String) {
  DRAFT("Draft"),
  ISSUED("Issued"),
  CANCELLED("Cancelled")
}

data class Booking(
  val id: String,
  val bookingNumber: String,
  val customerName: String,
  val customerPhone: String,
  val workshopId: String,
  val workshopName: String,
  val workshopPhone: String,
  val workshopLocality: String,
  val vehicle: Vehicle,
  val services: List<WorkshopService>,
  val scheduledDate: String,
  val scheduledTimeSlot: String,
  val isPickupRequired: Boolean = false,
  val pickupAddress: String = "",
  val customerNotes: String = "",
  val subtotal: Int,
  val discountAmount: Int = 0,
  val totalAmount: Int,
  val paymentMethod: String = "Pay at Workshop",
  val isPaid: Boolean = false,
  val status: BookingStatus = BookingStatus.REQUESTED,
  val timeline: List<BookingTimelineItem>,
  val createdAt: String,
  val invoice: Invoice? = null,
  val hasReview: Boolean = false,
  val serviceAdvisor: String? = null,
  val technicianName: String? = null,
  val previousStatus: BookingStatus? = null,
  val statusHistory: List<StatusHistoryItem> = emptyList(),
  val customerId: String = "",
  val jobCardId: String? = null
) {
  val vehicleModel: String get() = "${vehicle.make} ${vehicle.model}".trim()
}

enum class ReminderType {
  ENGINE_OIL,
  WHEEL_ALIGNMENT,
  TYRE_ROTATION,
  BATTERY_CHECK,
  INSURANCE_RENEWAL,
  POLLUTION_CERTIFICATE,
  AC_DISINFECTION,
  BRAKE_PADS
}

data class MaintenanceReminder(
  val id: String,
  val vehicleId: String,
  val vehicleName: String,
  val type: ReminderType,
  val title: String,
  val dueInfo: String,
  val isUrgent: Boolean = false,
  val isDismissed: Boolean = false,
  val userId: String = ""
)

data class Review(
  val id: String,
  val bookingId: String,
  val workshopId: String,
  val customerName: String,
  val date: String,
  val ratingQuality: Int,
  val ratingCleanliness: Int,
  val ratingBehaviour: Int,
  val ratingPrice: Int,
  val overallRating: Double,
  val comment: String,
  val customerId: String = ""
)

data class OfferCoupon(
  val id: String,
  val code: String,
  val title: String,
  val description: String,
  val discountPercent: Int,
  val maxDiscount: Int,
  val minSpend: Int,
  val expiryDate: String
)

data class ScratchCard(
  val id: String,
  val title: String,
  val rewardText: String,
  val rewardAmount: Int,
  val isScratched: Boolean = false
)

data class PlatformStats(
  val totalWorkshops: Int = 18,
  val activeWorkshops: Int = 15,
  val pendingApprovals: Int = 3,
  val totalCustomers: Int = 1420,
  val totalBookings: Int = 385,
  val totalPlatformRevenue: Int = 542000,
  val platformCommissionEarned: Int = 54200
)

data class PendingPartnerApplication(
  val id: String,
  val businessName: String,
  val ownerName: String,
  val phone: String,
  val address: String,
  val categories: List<String>,
  val gstNumber: String,
  val appliedDate: String,
  val status: String = "UNDER_REVIEW"
)

enum class BroadcastAudience(val display: String) {
  ALL_USERS("All App Users"),
  CUSTOMERS_ONLY("Customers Only"),
  WORKSHOPS_ONLY("Workshops Only")
}

enum class BroadcastCategory(val display: String) {
  SPECIAL_OFFER("Special Offer / Discount"),
  SYSTEM_UPDATE("Platform Update"),
  NEWS_FEED("Automotive News & Tips"),
  CRITICAL_ALERT("Urgent Broadcast")
}

data class BroadcastNotification(
  val id: String,
  val title: String,
  val message: String,
  val targetAudience: BroadcastAudience,
  val category: BroadcastCategory,
  val senderName: String = "Kenvira Platform Master",
  val timestamp: String,
  val promoCode: String? = null,
  val recipientCount: Int = 1438
)

enum class AuditActionType(val display: String) {
  WORKSHOP_CREATED("Workshop Created"),
  WORKSHOP_APPROVED("Workshop Approved"),
  WORKSHOP_REJECTED("Workshop Rejected"),
  WORKSHOP_PROFILE_UPDATED("Profile Edited"),
  SERVICE_ADDED("Service Added"),
  SERVICE_MODIFIED("Service Modified"),
  SERVICE_DELETED("Service Deleted"),
  PAYOUT_REQUESTED("Payout Requested"),
  PAYMENT_PROCESSED("Payment Processed"),
  BOOKING_STATUS_CHANGED("Booking Status Changed"),
  BROADCAST_SENT("Broadcast Dispatched"),
  BANKING_DETAILS_MODIFIED("Banking Details Changed"),
  WORKSHOP_PRO_TOGGLED("PRO Access Toggled"),
  WORKSHOP_SHOP_TOGGLED("Shop Publishing Toggled")
}

data class AdminAuditLog(
  val id: String,
  val actionType: AuditActionType,
  val actorName: String,
  val actorRole: UserRole,
  val entityName: String,
  val description: String,
  val timestamp: String,
  val previousValue: String? = null,
  val newValue: String? = null
)

data class Wallet(
  val balance: Double = 0.0,
  val currency: String = "INR",
  val transactions: List<WalletTransaction> = emptyList()
)

data class WalletTransaction(
  val id: String = "",
  val type: String = "CREDIT",
  val amount: Double = 0.0,
  val source: String = "TOPUP",
  val description: String = "",
  val createdAt: Long = System.currentTimeMillis(),
  val expiresAt: Long? = null
)

enum class SettlementWithdrawalStatus(val display: String) {
  PENDING_CONFIRMATION("Pending Confirmation"),
  CONFIRMED("Confirmed & Paid"),
  REJECTED("Rejected")
}

data class SettlementWithdrawal(
  val id: String,
  val workshopId: String,
  val workshopName: String,
  val amount: Int,
  val status: SettlementWithdrawalStatus = SettlementWithdrawalStatus.PENDING_CONFIRMATION,
  val bankName: String = "",
  val accountNumberMasked: String = "",
  val ifscCode: String = "",
  val accountHolderName: String = "",
  val upiId: String? = null,
  val requestedBy: String = "Workshop Owner",
  val createdAt: String = "",
  val confirmedAt: String? = null,
  val confirmedBy: String? = null,
  val transactionRef: String? = null,
  val adminNote: String? = null
)

