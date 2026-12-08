package com.example.data.model

// Workshop CRM models

enum class LoyaltyTier(val displayName: String) {
  SILVER("Silver Club"),
  GOLD("Gold Priority"),
  PLATINUM("Platinum VIP")
}

enum class CustomerType(val displayName: String) {
  INDIVIDUAL("Individual"),
  FLEET("Fleet")
}

data class WorkshopCustomer(
  val id: String,
  val workshopId: String,
  val name: String,
  val phone: String,
  val email: String,
  val address: String,
  val vehicles: List<String>,
  val totalVisits: Int,
  val totalSpend: Int,
  val loyaltyTier: LoyaltyTier,
  val lastVisitDate: String,
  val nextDueService: String,
  val notes: String = "",
  // Extended customer metadata
  val customerId: String = id,
  val altPhone: String = "",
  val customerType: CustomerType = CustomerType.INDIVIDUAL,
  val leadSource: String = "Walk-in",
  val consentWhatsApp: Boolean = true,
  val consentSms: Boolean = true,
  val createdAt: String = "",
  val mergedInto: String? = null
)

enum class ReminderLeadStatus(val displayName: String) {
  DUE("Due"),
  DUE_SOON("Due in 7 Days"),
  OVERDUE("Overdue"),
  CONTACTED("Contacted"),
  BOOKED("Booked"),
  DISMISSED("Dismissed"),
  NOT_INTERESTED("Declined / Later")
}

data class ServiceReminderLead(
  val id: String,
  val workshopId: String,
  val customerName: String,
  val customerPhone: String,
  val vehicleName: String,
  val serviceType: String,
  val dueDate: String,
  val status: ReminderLeadStatus,
  val lastContactedAt: String? = null,
  val followUpNotes: String? = null,
  val customerId: String = "",
  val vehicleId: String = "",
  val reminderType: String = serviceType
)

enum class LeadStage(val displayName: String) {
  NEW_INQUIRY("New"),
  CONTACTED("Contacted"),
  QUALIFIED("Qualified"),
  BOOKING_CREATED("Booking Created"),
  QUOTATION_SENT("Quotation Sent"),
  FOLLOW_UP("Follow Up Needed"),
  CONVERTED("Converted"),
  CONVERTED_JOB_CARD("Converted to Job"),
  LOST("Lost")
}

data class CustomerInquiryLead(
  val id: String,
  val workshopId: String,
  val customerName: String,
  val customerPhone: String,
  val vehicleDescription: String,
  val serviceRequested: String,
  val estimatedQuote: Int,
  val leadSource: String,
  val stage: LeadStage,
  val createdAt: String,
  val notes: String = "",
  val assignedEmployeeId: String = "",
  val nextFollowUpAt: String = "",
  val callNotes: String = "",
  val lostReason: String = ""
)

data class CustomerFeedbackRecord(
  val id: String,
  val workshopId: String,
  val customerName: String,
  val rating: Int,
  val serviceTaken: String,
  val feedbackText: String,
  val status: String,
  val date: String,
  val jobCardId: String = "",
  val technicianId: String = "",
  val technicianName: String = "",
  val ownerReply: String = "",
  val customerId: String = ""
)

// Workshop ERP models

data class SparePartInventoryItem(
  val id: String,
  val workshopId: String,
  val partNumber: String,
  val name: String,
  val category: String,
  val stockQuantity: Int,
  val minReorderThreshold: Int = 5,
  val costPrice: Int = 0,
  val sellingPrice: Int = 0,
  val supplierName: String = "",
  val shelfLocation: String = "",
  val lastRestockedDate: String = "",
  // Inventory metadata (SKU, barcode, supplier pricing, tax, and batch tracking)
  val sku: String = partNumber,
  val barcode: String = "",
  val brand: String = "",
  val unit: String = "Pcs",
  val compatibleVehicles: List<String> = emptyList(),
  val purchasePrice: Double = costPrice.toDouble(),
  val gstRate: Double = 18.0,
  val reorderLevel: Int = minReorderThreshold,
  val location: String = shelfLocation,
  val warrantyMonths: Int = 6,
  val batchOrSerial: String = ""
) {
  val isLowStock: Boolean get() = stockQuantity <= reorderLevel
  val profitMarginPercent: Int get() = if (purchasePrice > 0) (((sellingPrice - purchasePrice) / purchasePrice) * 100).toInt() else 0
}

data class WorkshopBay(
  val id: String,
  val workshopId: String,
  val bayNumber: Int,
  val name: String,
  val isOccupied: Boolean,
  val currentJobCardNumber: String? = null,
  val currentVehicleReg: String? = null,
  val assignedTechnicianName: String? = null,
  val statusNote: String = "Ready for allocation"
)

fun JobCardStage.isActiveFloorStage(): Boolean =
  this != JobCardStage.DELIVERED &&
    this != JobCardStage.CLOSED &&
    this != JobCardStage.CANCELLED &&
    this != JobCardStage.REJECTED

fun WorkshopBay.matchesJobCard(jc: JobCard): Boolean {
  if (jc.workshopId != workshopId) return false
  if (jc.bayId.isNotBlank() && jc.bayId == id) return true
  if (bayNumber > 0 && jc.assignedBay.contains("Bay $bayNumber", ignoreCase = true)) return true
  if (jc.assignedBay.isNotBlank() && jc.assignedBay.equals(name, ignoreCase = true)) return true
  return !currentJobCardNumber.isNullOrBlank() && currentJobCardNumber == jc.jobCardNumber
}

fun WorkshopBay.isEffectivelyOccupied(jobCards: List<JobCard>): Boolean =
  isOccupied || jobCards.any { it.stage.isActiveFloorStage() && matchesJobCard(it) }

enum class JobCardStage(val displayName: String, val stepOrder: Int) {
  DRAFT("Draft", 0),
  CHECK_IN("Checked In", 1),
  INSPECTION("Inspection", 2),
  ESTIMATE_PREPARED("Estimate Prepared", 3),
  AWAITING_CUSTOMER_APPROVAL("Awaiting Customer Approval", 4),
  APPROVED("Customer Approved", 5),
  APPROVED_ESTIMATE("Estimate Approved", 5), // Backward compatibility
  IN_PROGRESS("In Progress", 6),
  SPARES_FITTED("Spares & Consumables Issued", 7), // Backward compatibility
  QUALITY_CHECK("Quality Check", 8),
  READY_FOR_DELIVERY("Ready for Delivery", 9),
  DELIVERED("Delivered", 10),
  CLOSED("Closed", 11),
  CANCELLED("Cancelled", 99),
  REJECTED("Rejected", 99)
}

data class JobCardPartItem(
  val partId: String,
  val partName: String,
  val quantity: Int,
  val unitPrice: Int,
  val gstRate: Int = 18,
  val hsnSac: String = "8708",
  val unitCost: Int = 0
) {
  val totalPrice: Int get() = quantity * unitPrice
  val totalCost: Int get() = quantity * unitCost
  val totalSellingPrice: Int get() = totalPrice
}

data class JobCardLaborItem(
  val description: String,
  val hours: Double,
  val charge: Int,
  val gstRate: Int = 18,
  val hsnSac: String = "9987",
  val costPrice: Int = 0
) {
  val rate: Int get() = charge
  val totalCost: Int get() = costPrice
}

enum class JobCardSource(val displayName: String) {
  BOOKING("Booking"),
  WALK_IN("Walk-in")
}

enum class JobCardApprovalStatus(val displayName: String) {
  DRAFT("Draft Estimate"),
  PENDING_CUSTOMER("Pending Approval"),
  APPROVED("Customer Approved"),
  REJECTED("Rejected")
}

enum class JobCardPaymentStatus(val displayName: String) {
  PENDING("Unpaid"),
  PARTIAL("Partially Paid"),
  PAID("Fully Paid"),
  REFUNDED("Refunded")
}

data class JobCardStageHistoryItem(
  val stage: JobCardStage,
  val changedBy: String,
  val changedAt: String,
  val reason: String = ""
)

data class JobCard(
  val id: String,
  val jobCardNumber: String,
  val workshopId: String,
  val customerName: String,
  val customerPhone: String,
  val vehicleRegNumber: String,
  val vehicleMakeModel: String,
  val odometerKm: Int,
  val fuelLevel: String,
  val assignedBay: String,
  val assignedTechnician: String,
  val stage: JobCardStage,
  val partsUsed: List<JobCardPartItem> = emptyList(),
  val laborItems: List<JobCardLaborItem> = emptyList(),
  val customerComplaints: String,
  val estimatedDeliveryTime: String,
  val createdAt: String,
  val totalEstimatedCost: Int,
  val serviceAdvisorName: String = "Santhosh Raj",
  val vinNumber: String = "MALC381CLNM092817",
  val engineNumber: String = "G4FLN782190",
  val fuelLevelGauge: String = "1/2",
  val spareWheelPresent: Boolean = true,
  val toolkitPresent: Boolean = true,
  val floorMatsPresent: Boolean = true,
  val musicSystemPresent: Boolean = true,
  val scratchesReport: String = "Minor scratches on rear bumper",
  val deliveryNotes: String = "",
  // Linked record references
  val customerId: String = "",
  val vehicleId: String = "",
  val bookingId: String? = null,
  val source: JobCardSource = if (bookingId.isNullOrBlank()) JobCardSource.WALK_IN else JobCardSource.BOOKING,
  val checkInAt: String = createdAt,
  val conditionNotes: String = scratchesReport,
  val photos: List<String> = emptyList(),
  val serviceAdvisorId: String = "",
  val technicianId: String = "",
  val bayId: String = "",
  val approvalStatus: JobCardApprovalStatus = JobCardApprovalStatus.DRAFT,
  val paymentStatus: JobCardPaymentStatus = JobCardPaymentStatus.PENDING,
  val estimatedDeliveryAt: String = estimatedDeliveryTime,
  val internalNotes: String = "",
  val stageHistory: List<JobCardStageHistoryItem> = emptyList(),
  val currentEstimateVersion: Int = 1,
  val conditionChecklist: Map<String, Boolean> = emptyMap(),
  val customerSignature: String? = null,
  val isAdditionalWorkFlagged: Boolean = false,
  val additionalWorkNotes: String = "",
  val technicianObservations: String = ""
) {
  val partItems: List<JobCardPartItem> get() = partsUsed
  val vehicleRegistration: String get() = vehicleRegNumber
  val vehicleModel: String get() = vehicleMakeModel

  val calculatedTotalCost: Int
    get() {
      val sum = partsUsed.sumOf { it.totalPrice } + laborItems.sumOf { it.charge }
      return if (sum > 0) sum else totalEstimatedCost
    }

  fun generateWhatsAppShareText(workshopName: String, workshopPhone: String): String {
    val partsSummary = if (partsUsed.isEmpty()) "• General Inspection & Standard Consumables" else partsUsed.joinToString("\n") { "• ${it.partName} (x${it.quantity}) - ₹${it.totalPrice}" }
    val laborSummary = if (laborItems.isEmpty()) "• Service Labor - ₹${(calculatedTotalCost * 0.35).toInt()}" else laborItems.joinToString("\n") { "• ${it.description} - ₹${it.charge}" }

    return """
🚗 *${workshopName.uppercase()}*
📋 *OFFICIAL VEHICLE JOB CARD*
=================================
*Job Card #:* $jobCardNumber
*Customer:* $customerName
*Vehicle:* $vehicleMakeModel
*Reg Number:* $vehicleRegNumber
*Odometer:* $odometerKm KM | *Fuel:* $fuelLevel

*Status:* ${stage.displayName}
*Assigned Technician:* $assignedTechnician
*Service Advisor:* $serviceAdvisorName
*Assigned Bay:* $assignedBay

*Customer Complaints / Scope:*
$customerComplaints

*Inventory Check:*
Spare Wheel: ${if (spareWheelPresent) "✓ Yes" else "✗ No"} | Toolkit: ${if (toolkitPresent) "✓ Yes" else "✗ No"} | Mats: ${if (floorMatsPresent) "✓ Yes" else "✗ No"}

*Spares & Parts:*
$partsSummary

*Labor Operations:*
$laborSummary

=================================
*Total Estimate / Bill:* ₹$calculatedTotalCost
*Promised Delivery:* $estimatedDeliveryTime
=================================

_Thank you for choosing $workshopName! For any updates or inquiries, please contact us at $workshopPhone or track live on your NandhiApp._
    """.trimIndent()
  }
}

enum class ExpenseApprovalStatus(val displayName: String) {
  APPROVED("Approved"),
  PENDING_APPROVAL("Pending Approval"),
  REJECTED("Rejected")
}

data class WorkshopExpense(
  val id: String,
  val workshopId: String,
  val title: String,
  val category: String, // Rent, Wages, Utilities, Consumables, Maintenance, Other
  val amount: Int,
  val date: String,
  val paidBy: String,
  val paymentMethod: PaymentMethod = PaymentMethod.CASH,
  val reference: String = "",
  val receiptPhotoUrl: String? = null,
  val isApproved: Boolean = true,
  val approvedBy: String? = null,
  val approvalStatus: ExpenseApprovalStatus = ExpenseApprovalStatus.APPROVED,
  val rejectionReason: String? = null
)

// Workshop HRMS models

enum class EmployeeRole(val displayName: String) {
  OWNER("Owner"),
  MANAGER("Manager"),
  SERVICE_ADVISOR("Service Advisor"),
  TECHNICIAN("Technician"),
  INVENTORY_MANAGER("Inventory Manager"),
  ACCOUNTANT("Accountant"),
  HELPER("Helper"),
  // Legacy field aliases
  MASTER_TECHNICIAN("Technician"),
  AC_ELECTRICAL_SPECIALIST("Technician"),
  ALIGNMENT_TECHNICIAN("Technician"),
  DETAILER_WASHER("Helper"),
  FLOOR_SUPERVISOR("Manager")
}

enum class EmployeeWorkStatus(val displayName: String) {
  ON_DUTY("On Duty"),
  IN_BAY("In Service Bay"),
  ON_LEAVE("On Leave"),
  OFF_DUTY("Off Duty")
}

data class WorkshopEmployee(
  val id: String,
  val workshopId: String,
  val name: String,
  val role: EmployeeRole,
  val phone: String,
  val email: String,
  val monthlySalary: Int,
  val commissionPercent: Double,
  val status: EmployeeWorkStatus,
  val currentBay: String? = null,
  val jobsCompletedThisMonth: Int = 0,
  val efficiencyScore: Int = 95,
  val skills: List<String> = emptyList(),
  val joinedDate: String = "01 Jan 2025",
  val employeeId: String = "EMP-${id.takeLast(4).uppercase()}",
  val isActive: Boolean = true,
  val branchId: String = "BR-01",
  val shift: String = "General (9 AM - 6 PM)",
  val leaveBalance: Int = 18,
  val averageTimePerJobHours: Double = 2.4,
  val customerRating: Double = 4.8,
  val reworkCount: Int = 0,
  val authUid: String? = null,
  val loginEnabled: Boolean = true
)

enum class AttendanceStatus(val displayName: String) {
  PRESENT("Present"),
  LATE("Late"),
  HALF_DAY("Half Day"),
  ABSENT("Absent"),
  ON_LEAVE("Approved Leave")
}

data class DailyAttendanceRecord(
  val id: String,
  val workshopId: String,
  val employeeId: String,
  val employeeName: String,
  val role: String,
  val date: String,
  val checkInTime: String?,
  val checkOutTime: String? = null,
  val status: AttendanceStatus,
  val shift: String = "General (9 AM - 6 PM)",
  val notes: String? = null
)

data class LeaveApplication(
  val id: String,
  val workshopId: String,
  val employeeId: String,
  val employeeName: String,
  val leaveType: String,
  val startDate: String,
  val endDate: String,
  val reason: String,
  val status: ApprovalStatus = ApprovalStatus.PENDING,
  val leaveBalanceRemaining: Int = 16,
  val appliedAt: String = "Today",
  val reviewedBy: String? = null,
  val reviewReason: String? = null
)


// Estimates, payments, suppliers, purchase orders, and audit models

data class OdometerReading(
  val id: String = "",
  val vehicleId: String,
  val km: Int,
  val recordedAt: String,
  val jobCardId: String? = null,
  val customerId: String = "",
  val workshopId: String = "ws_1"
)

enum class EstimateStatus(val displayName: String) {
  DRAFT("Draft"),
  SENT("Sent"),
  APPROVED("Approved"),
  REJECTED("Rejected"),
  EXPIRED("Expired")
}

data class Estimate(
  val id: String,
  val jobCardId: String,
  val version: Int = 1,
  val labourItems: List<JobCardLaborItem> = emptyList(),
  val partItems: List<JobCardPartItem> = emptyList(),
  val discount: Int = 0,
  val gstAmount: Int = 0,
  val cgst: Int = 0,
  val sgst: Int = 0,
  val igst: Int = 0,
  val total: Int = 0,
  val validTill: String = "",
  val status: EstimateStatus = EstimateStatus.DRAFT,
  val approvedAt: String? = null,
  val approvedBy: String? = null,
  val additionalWork: Boolean = false,
  val approvedAmount: Int = 0,
  val workshopId: String = "ws_1",
  val customerId: String = ""
) {
  val calculatedTotal: Int
    get() {
      val partsSum = partItems.sumOf { it.totalPrice }
      val labourSum = labourItems.sumOf { it.charge }
      val sub = (partsSum + labourSum - discount).coerceAtLeast(0)
      return sub + gstAmount
    }
}

enum class PaymentMethod(val displayName: String) {
  CASH("Cash"),
  UPI("UPI"),
  CARD("Debit/Credit Card"),
  BANK_TRANSFER("Bank Transfer"),
  CHEQUE("Cheque")
}

enum class PaymentType(val displayName: String) {
  ADVANCE("Advance"),
  PART("Part Payment"),
  FINAL("Final Settlement"),
  REFUND("Refund"),
  CREDIT_NOTE("Credit Note")
}

data class Payment(
  val id: String,
  val invoiceId: String,
  val amount: Int,
  val method: PaymentMethod = PaymentMethod.CASH,
  val reference: String = "",
  val receivedAt: String = "",
  val receivedBy: String = "",
  val type: PaymentType = PaymentType.FINAL,
  val notes: String = "",
  val idempotencyKey: String = "",
  val workshopId: String = "ws_1",
  val customerId: String = ""
)

enum class StockMovementType(val displayName: String, val multiplier: Int) {
  OPENING("Opening Stock", 1),
  PURCHASE("Purchase Inward (GRN)", 1),
  ISSUE_TO_JOB("Issue to Job Card", -1),
  RETURN("Return from Job Card", 1),
  ADJUSTMENT("Stock Adjustment", 1),
  TRANSFER("Bay / Branch Transfer", -1),
  PURCHASE_RETURN("Purchase Return to Supplier", -1)
}

data class StockMovement(
  val id: String,
  val partId: String,
  val type: StockMovementType,
  val qty: Int,
  val reason: String = "",
  val jobCardId: String? = null,
  val purchaseId: String? = null,
  val doneBy: String = "",
  val at: String = "",
  val previousQty: Int = 0,
  val newQty: Int = 0,
  val referenceNumber: String = "",
  val workshopId: String = "ws_1"
)

data class Supplier(
  val id: String,
  val workshopId: String,
  val name: String,
  val phone: String,
  val email: String = "",
  val gstin: String = "",
  val address: String = "",
  val city: String = "",
  val paymentTermsDays: Int = 30,
  val balancePayable: Int = 0,
  val isActive: Boolean = true,
  val notes: String = "",
  val products: List<String> = emptyList()
)

enum class PurchaseOrderStatus(val displayName: String) {
  DRAFT("Draft"),
  ORDERED("Ordered"),
  PARTIALLY_RECEIVED("Partially Received"),
  RECEIVED("Received in Full"),
  CANCELLED("Cancelled")
}

data class PurchaseOrderItem(
  val partId: String,
  val partName: String,
  val orderQuantity: Int,
  val unitCost: Int,
  val receivedQuantity: Int = 0
) {
  val totalPrice: Int get() = orderQuantity * unitCost
}

data class PurchaseOrder(
  val id: String,
  val poNumber: String,
  val workshopId: String,
  val supplierId: String,
  val supplierName: String,
  val items: List<PurchaseOrderItem> = emptyList(),
  val subtotal: Int = 0,
  val taxAmount: Int = 0,
  val totalAmount: Int = 0,
  val status: PurchaseOrderStatus = PurchaseOrderStatus.DRAFT,
  val orderedAt: String = "",
  val expectedDeliveryAt: String = "",
  val createdBy: String = "",
  val notes: String = ""
)

data class GoodsReceipt(
  val id: String,
  val grnNumber: String,
  val purchaseOrderId: String,
  val supplierId: String,
  val workshopId: String,
  val itemsReceived: List<PurchaseOrderItem> = emptyList(),
  val receivedAt: String = "",
  val receivedBy: String = "",
  val invoiceNumber: String = "",
  val invoiceAmount: Int = 0
)

data class SupplierPayment(
  val id: String,
  val supplierId: String,
  val workshopId: String,
  val amount: Int,
  val method: PaymentMethod = PaymentMethod.BANK_TRANSFER,
  val reference: String = "",
  val paidAt: String = "",
  val paidBy: String = "",
  val purchaseOrderId: String? = null,
  val notes: String = ""
)

data class AuditEvent(
  val id: String = "",
  val who: String,
  val action: String,
  val entityType: String,
  val entityId: String,
  val reason: String = "",
  val at: String = "",
  val previousState: String? = null,
  val newState: String? = null,
  val workshopId: String = "ws_1"
)
