package com.example.ui.screens.partner.erp

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.model.*
import com.example.ui.theme.*
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.*

private fun formatRupees(amount: Int): String {
  val fmt = NumberFormat.getCurrencyInstance(Locale("en", "IN"))
  fmt.maximumFractionDigits = 0
  return fmt.format(amount)
}

enum class DashboardDateFilter(val displayName: String) {
  TODAY("Today"),
  LAST_7_DAYS("Last 7 Days"),
  THIS_MONTH("This Month"),
  ALL_TIME("All Time")
}

data class DashboardDrillDownItem(
  val id: String,
  val title: String,
  val subtitle: String,
  val statusText: String,
  val statusColor: Color,
  val amountText: String? = null,
  val metaInfo: String? = null
)

data class DashboardDrillDownState(
  val title: String,
  val categoryKey: String,
  val items: List<DashboardDrillDownItem>,
  val targetTabIndex: Int,
  val targetFilterQuery: String? = null
)

@Composable
fun OperationsDashboardSubTab(
  jobCards: List<JobCard>,
  bookings: List<Booking>,
  inventory: List<SparePartInventoryItem>,
  suppliers: List<Supplier>,
  expenses: List<WorkshopExpense>,
  bays: List<WorkshopBay>,
  employees: List<WorkshopEmployee>,
  reminders: List<ServiceReminderLead>,
  inquiries: List<CustomerInquiryLead>,
  payments: List<Payment>,
  estimates: List<Estimate> = emptyList(),
  onNavigateToTab: (targetTabIndex: Int, filterQuery: String?) -> Unit,
  onRefresh: () -> Unit = {}
) {
  var selectedDateRange by remember { mutableStateOf(DashboardDateFilter.TODAY) }
  var isRefreshing by remember { mutableStateOf(false) }
  var trendDays by remember { mutableStateOf(7) } // 7 or 30 days
  var activeDrillDown by remember { mutableStateOf<DashboardDrillDownState?>(null) }

  // Refresh rotation animation
  val infiniteTransition = rememberInfiniteTransition(label = "refresh")
  val rotationAngle by infiniteTransition.animateFloat(
    initialValue = 0f,
    targetValue = 360f,
    animationSpec = infiniteRepeatable(
      animation = tween(800, easing = LinearEasing),
      repeatMode = RepeatMode.Restart
    ),
    label = "rotation"
  )

  val todayDateFormat = remember { SimpleDateFormat("dd MMM yyyy", Locale.getDefault()) }
  val todayStr = remember { todayDateFormat.format(Date()) }

  // Helper date parsing
  fun isWithinDateRange(dateString: String?): Boolean {
    if (dateString.isNullOrBlank()) return true
    if (selectedDateRange == DashboardDateFilter.ALL_TIME) return true
    return try {
      val df = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
      val parsedDate = df.parse(dateString.take(11)) ?: return true
      val now = Calendar.getInstance()
      val itemCal = Calendar.getInstance().apply { time = parsedDate }

      when (selectedDateRange) {
        DashboardDateFilter.TODAY -> {
          now.get(Calendar.YEAR) == itemCal.get(Calendar.YEAR) &&
            now.get(Calendar.DAY_OF_YEAR) == itemCal.get(Calendar.DAY_OF_YEAR)
        }
        DashboardDateFilter.LAST_7_DAYS -> {
          val diff = now.timeInMillis - itemCal.timeInMillis
          diff in 0..(7L * 24 * 3600 * 1000)
        }
        DashboardDateFilter.THIS_MONTH -> {
          now.get(Calendar.YEAR) == itemCal.get(Calendar.YEAR) &&
            now.get(Calendar.MONTH) == itemCal.get(Calendar.MONTH)
        }
        DashboardDateFilter.ALL_TIME -> true
      }
    } catch (_: Exception) {
      true
    }
  }

  // 1. Today's Bookings and Walk-ins
  val todayBookings = remember(bookings, selectedDateRange) {
    bookings.filter { isWithinDateRange(it.scheduledDate) }
  }
  val walkInJobCards = remember(jobCards, selectedDateRange) {
    jobCards.filter { it.source == JobCardSource.WALK_IN && isWithinDateRange(it.createdAt) }
  }
  val totalTodayBookingsAndWalkIns = todayBookings.size + walkInJobCards.size

  // 2. Vehicles currently in workshop
  val activeStages = remember {
    listOf(
      JobCardStage.CHECK_IN, JobCardStage.INSPECTION, JobCardStage.ESTIMATE_PREPARED,
      JobCardStage.AWAITING_CUSTOMER_APPROVAL, JobCardStage.APPROVED, JobCardStage.APPROVED_ESTIMATE,
      JobCardStage.IN_PROGRESS, JobCardStage.SPARES_FITTED, JobCardStage.QUALITY_CHECK,
      JobCardStage.READY_FOR_DELIVERY
    )
  }
  val vehiclesInWorkshop = remember(jobCards) {
    jobCards.filter { activeStages.contains(it.stage) }
  }

  // 3. Jobs awaiting stages
  val jobsAwaitingInspection = remember(jobCards) {
    jobCards.filter { it.stage == JobCardStage.CHECK_IN || it.stage == JobCardStage.INSPECTION }
  }
  val jobsAwaitingApproval = remember(jobCards) {
    jobCards.filter {
      it.stage == JobCardStage.AWAITING_CUSTOMER_APPROVAL ||
        it.approvalStatus == JobCardApprovalStatus.PENDING_CUSTOMER ||
        it.stage == JobCardStage.ESTIMATE_PREPARED
    }
  }
  val jobsAwaitingAssignment = remember(jobCards) {
    jobCards.filter {
      (it.assignedTechnician.isBlank() || it.technicianId.isBlank() || it.stage == JobCardStage.DRAFT) &&
        it.stage != JobCardStage.CLOSED && it.stage != JobCardStage.CANCELLED
    }
  }
  val jobsAwaitingCompletion = remember(jobCards) {
    jobCards.filter { it.stage == JobCardStage.IN_PROGRESS || it.stage == JobCardStage.SPARES_FITTED || it.stage == JobCardStage.QUALITY_CHECK }
  }

  // 4. Overdue Jobs (estimated delivery past current date/time)
  val overdueJobs = remember(jobCards) {
    val now = Date()
    val df = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
    jobCards.filter { jc ->
      if (!activeStages.contains(jc.stage)) false
      else {
        try {
          val estDate = df.parse(jc.estimatedDeliveryAt.take(11))
          estDate != null && estDate.before(now) && !jc.estimatedDeliveryAt.contains(todayStr)
        } catch (_: Exception) {
          false
        }
      }
    }
  }

  // 5. Pending Estimates
  val pendingEstimates = remember(estimates, jobCards) {
    val fromEstimates = estimates.filter { it.status == EstimateStatus.DRAFT || it.status == EstimateStatus.SENT }
    if (fromEstimates.isNotEmpty()) fromEstimates
    else jobCards.filter { it.approvalStatus == JobCardApprovalStatus.DRAFT || it.approvalStatus == JobCardApprovalStatus.PENDING_CUSTOMER }
      .map { Estimate(id = "est_${it.id}", jobCardId = it.id, total = it.totalEstimatedCost, status = EstimateStatus.SENT) }
  }

  // 6. Today's Invoices and Collections (paired with Bookings for customer info)
  val todayBookingsWithInvoice = remember(bookings, selectedDateRange) {
    bookings.filter { it.invoice != null && isWithinDateRange(it.invoice.issuedAt) }
  }
  val todayInvoicedAmount = remember(todayBookingsWithInvoice) { todayBookingsWithInvoice.sumOf { it.invoice?.grandTotal ?: 0 } }
  val todayPayments = remember(payments, selectedDateRange) {
    payments.filter { isWithinDateRange(it.receivedAt) }
  }
  val todayCollectionsAmount = remember(todayPayments) { todayPayments.sumOf { it.amount } }

  // 7. Outstanding Balances
  val outstandingBookings = remember(bookings) {
    bookings.filter { it.invoice != null && !it.invoice.isPaid && it.invoice.status != InvoiceStatus.CANCELLED }
  }
  val totalOutstandingBalance = remember(outstandingBookings) {
    outstandingBookings.sumOf { it.invoice?.balanceAmount ?: 0 }
  }

  // 8. Low-Stock Items
  val lowStockItems = remember(inventory) {
    inventory.filter { it.isLowStock || it.stockQuantity <= it.minReorderThreshold }
  }

  // 9. Supplier Bills Due
  val supplierBillsDue = remember(suppliers) {
    suppliers.filter { it.balancePayable > 0 }
  }
  val totalSupplierBillsDue = remember(supplierBillsDue) {
    supplierBillsDue.sumOf { it.balancePayable }
  }

  // 10. Technician Workload
  val technicians = remember(employees) {
    employees.filter {
      it.role == EmployeeRole.TECHNICIAN ||
        it.role == EmployeeRole.MASTER_TECHNICIAN ||
        it.role == EmployeeRole.AC_ELECTRICAL_SPECIALIST ||
        it.role == EmployeeRole.ALIGNMENT_TECHNICIAN
    }
  }
  val busyTechniciansCount = remember(technicians, jobCards) {
    technicians.count { tech ->
      jobCards.any { activeStages.contains(it.stage) && (it.technicianId == tech.id || it.assignedTechnician == tech.name) }
    }
  }

  // 11. Reminders Due
  val remindersDue = remember(reminders) {
    reminders.filter { it.status == ReminderLeadStatus.DUE || it.status == ReminderLeadStatus.OVERDUE || it.status == ReminderLeadStatus.DUE_SOON }
  }

  // 12. Follow-ups Overdue
  val followUpsOverdue = remember(inquiries) {
    inquiries.filter { it.stage == LeadStage.FOLLOW_UP || it.stage == LeadStage.NEW_INQUIRY }
  }

  LazyColumn(
    modifier = Modifier
      .fillMaxSize()
      .testTag("operations_dashboard_scroll"),
    contentPadding = PaddingValues(14.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp)
  ) {
    // Header & filter bar
    item {
      Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Column {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                  modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(StatusGreen)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Operations Command Center", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
              }
              Text("Live Workshop Floor & Financial Metrics • $todayStr", fontSize = 11.5.sp, color = AutomotiveGray)
            }

            // Pull-to-refresh button
            IconButton(
              onClick = {
                isRefreshing = true
                onRefresh()
              },
              modifier = Modifier.testTag("dashboard_refresh_btn")
            ) {
              Icon(
                Icons.Default.Refresh,
                contentDescription = "Refresh Dashboard",
                tint = NandhiRed,
                modifier = if (isRefreshing) Modifier.rotate(rotationAngle) else Modifier
              )
            }
          }

          // Date Filter Chips
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            DashboardDateFilter.values().forEach { filter ->
              FilterChip(
                selected = selectedDateRange == filter,
                onClick = { selectedDateRange = filter },
                label = { Text(filter.displayName, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) },
                colors = FilterChipDefaults.filterChipColors(
                  selectedContainerColor = NandhiRedSoft,
                  selectedLabelColor = NandhiRed
                )
              )
            }
          }
        }
      }
    }

    // Primary live cards grid (vehicles & flow)
    item {
      Text("Active Workshop Flow & Floor Load", fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
      Spacer(modifier = Modifier.height(6.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        DashboardMetricCard(
          title = "Today's Bookings & Walk-ins",
          primaryValue = "$totalTodayBookingsAndWalkIns",
          subValue = "${todayBookings.size} App / ${walkInJobCards.size} Walk-in",
          icon = Icons.Default.DirectionsCar,
          color = StatusBlue,
          badge = "LIVE",
          modifier = Modifier.weight(1f),
          onClick = {
            activeDrillDown = DashboardDrillDownState(
              title = "Today's Bookings & Walk-ins",
              categoryKey = "bookings_walkins",
              items = todayBookings.map {
                DashboardDrillDownItem(
                  id = it.id,
                  title = "${it.vehicle.make} ${it.vehicle.model} (${it.vehicle.regNumber})",
                  subtitle = "${it.customerName} • ${it.services.firstOrNull()?.name ?: "General Service"}",
                  statusText = it.status.name,
                  statusColor = StatusBlue,
                  amountText = "₹${it.totalAmount}",
                  metaInfo = "Time: ${it.scheduledTimeSlot}"
                )
              } + walkInJobCards.map {
                DashboardDrillDownItem(
                  id = it.id,
                  title = "${it.vehicleMakeModel} (${it.vehicleRegNumber})",
                  subtitle = "${it.customerName} • Walk-in",
                  statusText = it.stage.displayName,
                  statusColor = NandhiRed,
                  amountText = "₹${it.totalEstimatedCost}",
                  metaInfo = "JC: ${it.jobCardNumber}"
                )
              },
              targetTabIndex = 3 // Live Job Cards tab
            )
          }
        )

        val occupiedBayCount = bays.count { it.isEffectivelyOccupied(jobCards) }
        DashboardMetricCard(
          title = "Vehicles in Workshop",
          primaryValue = "${vehiclesInWorkshop.size}",
          subValue = "$occupiedBayCount in bays, ${(vehiclesInWorkshop.size - occupiedBayCount).coerceAtLeast(0)} floor",
          icon = Icons.Default.Garage,
          color = StatusGreen,
          badge = "${bays.size} BAYS",
          modifier = Modifier.weight(1f),
          onClick = {
            activeDrillDown = DashboardDrillDownState(
              title = "Vehicles Currently in Workshop",
              categoryKey = "vehicles_in_workshop",
              items = vehiclesInWorkshop.map {
                DashboardDrillDownItem(
                  id = it.id,
                  title = "${it.vehicleMakeModel} (${it.vehicleRegNumber})",
                  subtitle = "Tech: ${it.assignedTechnician.ifBlank { "Unassigned" }} • Bay: ${it.assignedBay}",
                  statusText = it.stage.displayName,
                  statusColor = StatusGreen,
                  amountText = "₹${it.totalEstimatedCost}",
                  metaInfo = "Est. Delivery: ${it.estimatedDeliveryAt}"
                )
              },
              targetTabIndex = 1 // Service Bays
            )
          }
        )
      }
    }

    // Job cards pipeline queue cards
    item {
      Text("Job Cards Action Queue", fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
      Spacer(modifier = Modifier.height(6.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        DashboardMetricCard(
          title = "Awaiting Inspection",
          primaryValue = "${jobsAwaitingInspection.size}",
          subValue = "Pending initial check",
          icon = Icons.Default.Search,
          color = Color(0xFFD97706),
          modifier = Modifier.weight(1f),
          onClick = {
            activeDrillDown = DashboardDrillDownState(
              title = "Jobs Awaiting Inspection",
              categoryKey = "inspection_queue",
              items = jobsAwaitingInspection.map {
                DashboardDrillDownItem(
                  id = it.id,
                  title = "${it.vehicleMakeModel} (${it.vehicleRegNumber})",
                  subtitle = "${it.customerName} • ${it.customerComplaints.take(35)}",
                  statusText = it.stage.displayName,
                  statusColor = Color(0xFFD97706),
                  metaInfo = it.jobCardNumber
                )
              },
              targetTabIndex = 3
            )
          }
        )

        DashboardMetricCard(
          title = "Awaiting Approval",
          primaryValue = "${jobsAwaitingApproval.size}",
          subValue = "Estimates sent to client",
          icon = Icons.Default.HourglassTop,
          color = Color(0xFF7C3AED),
          modifier = Modifier.weight(1f),
          onClick = {
            activeDrillDown = DashboardDrillDownState(
              title = "Jobs Awaiting Customer Approval",
              categoryKey = "approval_queue",
              items = jobsAwaitingApproval.map {
                DashboardDrillDownItem(
                  id = it.id,
                  title = "${it.vehicleMakeModel} (${it.vehicleRegNumber})",
                  subtitle = "${it.customerName} • ${it.customerPhone}",
                  statusText = it.stage.displayName,
                  statusColor = Color(0xFF7C3AED),
                  amountText = "₹${it.totalEstimatedCost}",
                  metaInfo = it.jobCardNumber
                )
              },
              targetTabIndex = 3
            )
          }
        )
      }

      Spacer(modifier = Modifier.height(8.dp))

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        DashboardMetricCard(
          title = "Awaiting Assignment",
          primaryValue = "${jobsAwaitingAssignment.size}",
          subValue = "No mechanic assigned",
          icon = Icons.Default.PersonSearch,
          color = NandhiRed,
          modifier = Modifier.weight(1f),
          onClick = {
            activeDrillDown = DashboardDrillDownState(
              title = "Jobs Awaiting Technician Assignment",
              categoryKey = "assignment_queue",
              items = jobsAwaitingAssignment.map {
                DashboardDrillDownItem(
                  id = it.id,
                  title = "${it.vehicleMakeModel} (${it.vehicleRegNumber})",
                  subtitle = "${it.customerName} • Needs Mechanic Allocation",
                  statusText = "UNASSIGNED",
                  statusColor = NandhiRed,
                  metaInfo = it.jobCardNumber
                )
              },
              targetTabIndex = 3
            )
          }
        )

        DashboardMetricCard(
          title = "Awaiting Completion",
          primaryValue = "${jobsAwaitingCompletion.size}",
          subValue = "Active on workshop lift",
          icon = Icons.Default.BuildCircle,
          color = StatusBlue,
          modifier = Modifier.weight(1f),
          onClick = {
            activeDrillDown = DashboardDrillDownState(
              title = "Jobs in Progress / Awaiting Completion",
              categoryKey = "completion_queue",
              items = jobsAwaitingCompletion.map {
                DashboardDrillDownItem(
                  id = it.id,
                  title = "${it.vehicleMakeModel} (${it.vehicleRegNumber})",
                  subtitle = "Tech: ${it.assignedTechnician} • Bay: ${it.assignedBay}",
                  statusText = it.stage.displayName,
                  statusColor = StatusBlue,
                  metaInfo = "Delivery: ${it.estimatedDeliveryAt}"
                )
              },
              targetTabIndex = 3
            )
          }
        )
      }
    }

    // Overdue and pending estimate alerts
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        DashboardMetricCard(
          title = "Overdue Work Orders",
          primaryValue = "${overdueJobs.size}",
          subValue = if (overdueJobs.isNotEmpty()) "⚠️ Immediate action required" else "All jobs on track",
          icon = Icons.Default.AlarmOn,
          color = if (overdueJobs.isNotEmpty()) NandhiRed else StatusGreen,
          badge = if (overdueJobs.isNotEmpty()) "ALERT" else "OK",
          modifier = Modifier.weight(1f),
          onClick = {
            activeDrillDown = DashboardDrillDownState(
              title = "Overdue Work Orders (Past Delivery Deadline)",
              categoryKey = "overdue_jobs",
              items = overdueJobs.map {
                DashboardDrillDownItem(
                  id = it.id,
                  title = "${it.vehicleMakeModel} (${it.vehicleRegNumber})",
                  subtitle = "Assigned: ${it.assignedTechnician} • Due: ${it.estimatedDeliveryAt}",
                  statusText = "OVERDUE",
                  statusColor = NandhiRed,
                  metaInfo = it.jobCardNumber
                )
              },
              targetTabIndex = 3
            )
          }
        )

        DashboardMetricCard(
          title = "Pending Estimates",
          primaryValue = "${pendingEstimates.size}",
          subValue = "Draft / Sent for sign-off",
          icon = Icons.Default.Description,
          color = Color(0xFFD97706),
          modifier = Modifier.weight(1f),
          onClick = {
            activeDrillDown = DashboardDrillDownState(
              title = "Pending Estimates",
              categoryKey = "pending_estimates",
              items = pendingEstimates.map { est ->
                DashboardDrillDownItem(
                  id = est.id,
                  title = "Estimate #${est.id.takeLast(6).uppercase()}",
                  subtitle = "Job Card: ${est.jobCardId} • Version ${est.version}",
                  statusText = est.status.displayName,
                  statusColor = Color(0xFFD97706),
                  amountText = "₹${est.total}"
                )
              },
              targetTabIndex = 3
            )
          }
        )
      }
    }

    // Financial & cash position row
    item {
      Text("Financial & Receivables Position", fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
      Spacer(modifier = Modifier.height(6.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        DashboardMetricCard(
          title = "Today's Invoices & Cash",
          primaryValue = formatRupees(todayCollectionsAmount),
          subValue = "Billed: ${formatRupees(todayInvoicedAmount)} (${todayBookingsWithInvoice.size} inv)",
          icon = Icons.Default.AccountBalanceWallet,
          color = StatusGreen,
          modifier = Modifier.weight(1f),
          onClick = {
            activeDrillDown = DashboardDrillDownState(
              title = "Today's Invoices & Collections",
              categoryKey = "today_invoices",
              items = todayBookingsWithInvoice.mapNotNull { b ->
                val inv = b.invoice ?: return@mapNotNull null
                DashboardDrillDownItem(
                  id = inv.invoiceNumber,
                  title = "Invoice ${inv.invoiceNumber}",
                  subtitle = "Customer: ${b.customerName} • ${inv.issuedAt}",
                  statusText = if (inv.isPaid) "PAID" else "PENDING",
                  statusColor = if (inv.isPaid) StatusGreen else Color(0xFFD97706),
                  amountText = "₹${inv.grandTotal}"
                )
              },
              targetTabIndex = 5 // Expenses & Cash / Reports
            )
          }
        )

        DashboardMetricCard(
          title = "Outstanding Balances",
          primaryValue = formatRupees(totalOutstandingBalance),
          subValue = "${outstandingBookings.size} unpaid customer bills",
          icon = Icons.Default.MoneyOff,
          color = Color(0xFFDC2626),
          badge = "DUE",
          modifier = Modifier.weight(1f),
          onClick = {
            activeDrillDown = DashboardDrillDownState(
              title = "Outstanding Customer Balances",
              categoryKey = "outstanding_balances",
              items = outstandingBookings.mapNotNull { b ->
                val inv = b.invoice ?: return@mapNotNull null
                DashboardDrillDownItem(
                  id = inv.invoiceNumber,
                  title = "${b.customerName} • ${b.customerPhone}",
                  subtitle = "Invoice: ${inv.invoiceNumber} • Issued: ${inv.issuedAt}",
                  statusText = "DUE",
                  statusColor = Color(0xFFDC2626),
                  amountText = "₹${inv.balanceAmount}"
                )
              },
              targetTabIndex = 5
            )
          }
        )
      }
    }

    // Inventory & supplier payables
    item {
      Text("Inventory & Procurement Status", fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
      Spacer(modifier = Modifier.height(6.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        DashboardMetricCard(
          title = "Low-Stock Items",
          primaryValue = "${lowStockItems.size}",
          subValue = if (lowStockItems.isNotEmpty()) "Reorder alerts active" else "Sufficient inventory",
          icon = Icons.Default.Inventory2,
          color = if (lowStockItems.isNotEmpty()) NandhiRed else StatusGreen,
          badge = if (lowStockItems.isNotEmpty()) "REORDER" else "STOCKED",
          modifier = Modifier.weight(1f),
          onClick = {
            activeDrillDown = DashboardDrillDownState(
              title = "Low-Stock Spare Parts Alert",
              categoryKey = "low_stock",
              items = lowStockItems.map { part ->
                DashboardDrillDownItem(
                  id = part.id,
                  title = part.name,
                  subtitle = "SKU: ${part.sku.ifBlank { part.partNumber }} • ${part.category}",
                  statusText = "${part.stockQuantity} left",
                  statusColor = NandhiRed,
                  amountText = "Reorder: ${part.reorderLevel}",
                  metaInfo = "Location: ${part.shelfLocation}"
                )
              },
              targetTabIndex = 2 // Spares & Inventory
            )
          }
        )

        DashboardMetricCard(
          title = "Supplier Bills Due",
          primaryValue = formatRupees(totalSupplierBillsDue),
          subValue = "${supplierBillsDue.size} vendors pending pay",
          icon = Icons.Default.LocalShipping,
          color = Color(0xFFD97706),
          modifier = Modifier.weight(1f),
          onClick = {
            activeDrillDown = DashboardDrillDownState(
              title = "Supplier Payables Due",
              categoryKey = "supplier_bills",
              items = supplierBillsDue.map { sup ->
                DashboardDrillDownItem(
                  id = sup.id,
                  title = sup.name,
                  subtitle = "GSTIN: ${sup.gstin} • Terms: ${sup.paymentTermsDays} days",
                  statusText = "PAYABLE",
                  statusColor = Color(0xFFD97706),
                  amountText = "₹${sup.balancePayable}"
                )
              },
              targetTabIndex = 4 // Suppliers & PO
            )
          }
        )
      }
    }

    // Workshop capacity & CRM follow-ups
    item {
      Text("Team Capacity & CRM Engagements", fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
      Spacer(modifier = Modifier.height(6.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        DashboardMetricCard(
          title = "Technician Workload",
          primaryValue = "$busyTechniciansCount / ${technicians.size}",
          subValue = "${technicians.size - busyTechniciansCount} available for lift",
          icon = Icons.Default.Engineering,
          color = StatusBlue,
          modifier = Modifier.weight(1f),
          onClick = {
            activeDrillDown = DashboardDrillDownState(
              title = "Technician Workload & Bay Allocations",
              categoryKey = "tech_workload",
              items = technicians.map { tech ->
                val activeJobs = jobCards.filter { activeStages.contains(it.stage) && (it.technicianId == tech.id || it.assignedTechnician == tech.name) }
                DashboardDrillDownItem(
                  id = tech.id,
                  title = "${tech.name} (${tech.employeeId})",
                  subtitle = "Shift: ${tech.shift} • Bay: ${tech.currentBay ?: "General Lift"}",
                  statusText = if (activeJobs.isNotEmpty()) "${activeJobs.size} Active Jobs" else "AVAILABLE",
                  statusColor = if (activeJobs.isNotEmpty()) StatusBlue else StatusGreen,
                  metaInfo = "Rating: ${tech.customerRating} ★"
                )
              },
              targetTabIndex = 1 // Floor & bays
            )
          }
        )

        DashboardMetricCard(
          title = "Reminders & Leads",
          primaryValue = "${remindersDue.size + followUpsOverdue.size}",
          subValue = "${remindersDue.size} reminders, ${followUpsOverdue.size} follow-ups",
          icon = Icons.Default.Campaign,
          color = Color(0xFF7C3AED),
          modifier = Modifier.weight(1f),
          onClick = {
            activeDrillDown = DashboardDrillDownState(
              title = "Reminders Due & Overdue CRM Leads",
              categoryKey = "crm_due",
              items = remindersDue.map { rem ->
                DashboardDrillDownItem(
                  id = rem.id,
                  title = "${rem.customerName} (${rem.vehicleName})",
                  subtitle = "Service: ${rem.serviceType} • Due: ${rem.dueDate}",
                  statusText = rem.status.displayName,
                  statusColor = StatusBlue
                )
              } + followUpsOverdue.map { inq ->
                DashboardDrillDownItem(
                  id = inq.id,
                  title = "${inq.customerName} (${inq.serviceRequested})",
                  subtitle = "Vehicle: ${inq.vehicleDescription} • ${inq.notes.take(30)}",
                  statusText = inq.stage.displayName,
                  statusColor = Color(0xFF7C3AED)
                )
              },
              targetTabIndex = 0 // CRM Hub
            )
          }
        )
      }
    }

    // Revenue trend chart (7 vs 30 days)
    item {
      DashboardRevenueTrendCard(
        trendDays = trendDays,
        onToggleDays = { trendDays = it },
        bookings = bookings,
        payments = payments
      )
    }
  }

  // Drill-down dialog
  activeDrillDown?.let { drillDown ->
    Dialog(onDismissRequest = { activeDrillDown = null }) {
      Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
          .fillMaxWidth(0.96f)
          .padding(vertical = 12.dp)
          .testTag("dashboard_drilldown_dialog")
      ) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(18.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(drillDown.title, fontWeight = FontWeight.Bold, fontSize = 15.5.sp)
              Text("Filtered records count: ${drillDown.items.size}", fontSize = 11.5.sp, color = AutomotiveGray)
            }
            IconButton(onClick = { activeDrillDown = null }) {
              Icon(Icons.Default.Close, contentDescription = "Close")
            }
          }

          if (drillDown.items.isEmpty()) {
            Box(
              modifier = Modifier
                .fillMaxWidth()
                .padding(32.dp),
              contentAlignment = Alignment.Center
            ) {
              Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = StatusGreen, modifier = Modifier.size(36.dp))
                Spacer(modifier = Modifier.height(8.dp))
                Text("Zero pending items!", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text("All operational milestones are clean for this category.", fontSize = 12.sp, color = AutomotiveGray)
              }
            }
          } else {
            LazyColumn(
              modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 340.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              items(drillDown.items) { item ->
                Surface(
                  shape = RoundedCornerShape(10.dp),
                  color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                  modifier = Modifier.fillMaxWidth()
                ) {
                  Row(
                    modifier = Modifier
                      .fillMaxWidth()
                      .padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    Column(modifier = Modifier.weight(1f)) {
                      Text(item.title, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                      Text(item.subtitle, fontSize = 11.5.sp, color = AutomotiveGray)
                      if (!item.metaInfo.isNullOrBlank()) {
                        Text(item.metaInfo, fontSize = 10.5.sp, color = StatusBlue, fontWeight = FontWeight.Medium)
                      }
                    }

                    Column(horizontalAlignment = Alignment.End) {
                      Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = item.statusColor.copy(alpha = 0.15f)
                      ) {
                        Text(
                          item.statusText,
                          fontSize = 10.sp,
                          fontWeight = FontWeight.ExtraBold,
                          color = item.statusColor,
                          modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                      }
                      if (!item.amountText.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(item.amountText, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                      }
                    }
                  }
                }
              }
            }
          }

          // Action button to jump directly to section
          Button(
            onClick = {
              val tab = drillDown.targetTabIndex
              val filter = drillDown.targetFilterQuery
              activeDrillDown = null
              onNavigateToTab(tab, filter)
            },
            colors = ButtonDefaults.buttonColors(containerColor = NandhiRed),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("drilldown_navigate_button")
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Text("Go to Relevant Section", fontWeight = FontWeight.Bold, fontSize = 13.sp)
              Spacer(modifier = Modifier.width(6.dp))
              Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
            }
          }
        }
      }
    }
  }
}

@Composable
private fun DashboardMetricCard(
  title: String,
  primaryValue: String,
  subValue: String,
  icon: ImageVector,
  color: Color,
  modifier: Modifier = Modifier,
  badge: String? = null,
  onClick: () -> Unit
) {
  Card(
    shape = RoundedCornerShape(14.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    modifier = modifier
      .clickable(onClick = onClick)
      .testTag("dashboard_card_${title.replace(" ", "_").lowercase()}")
  ) {
    Column(modifier = Modifier.padding(12.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Box(
          modifier = Modifier
            .size(32.dp)
            .clip(CircleShape)
            .background(color.copy(alpha = 0.12f)),
          contentAlignment = Alignment.Center
        ) {
          Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
        }

        if (!badge.isNullOrBlank()) {
          Surface(
            shape = RoundedCornerShape(4.dp),
            color = color.copy(alpha = 0.12f)
          ) {
            Text(
              badge,
              fontSize = 9.5.sp,
              fontWeight = FontWeight.ExtraBold,
              color = color,
              modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(8.dp))
      Text(primaryValue, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
      Spacer(modifier = Modifier.height(2.dp))
      Text(title, fontWeight = FontWeight.SemiBold, fontSize = 11.5.sp, maxLines = 1)
      Text(subValue, fontSize = 10.5.sp, color = AutomotiveGray, maxLines = 1)
    }
  }
}

@Composable
private fun DashboardRevenueTrendCard(
  trendDays: Int,
  onToggleDays: (Int) -> Unit,
  bookings: List<Booking>,
  payments: List<Payment>
) {
  // Aggregate daily totals for the chosen window (7 vs 30 days)
  val dailyStats = remember(bookings, payments, trendDays) {
    val cal = Calendar.getInstance()
    val df = SimpleDateFormat("dd MMM", Locale.getDefault())
    val fullDf = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())

    (trendDays - 1 downTo 0).map { offset ->
      val dayCal = Calendar.getInstance().apply {
        time = Date()
        add(Calendar.DAY_OF_YEAR, -offset)
      }
      val dateStr = fullDf.format(dayCal.time)
      val label = df.format(dayCal.time)

      val billed = bookings.mapNotNull { it.invoice }
        .filter { it.issuedAt.contains(dateStr) && it.status != InvoiceStatus.CANCELLED }
        .sumOf { it.grandTotal }

      val collected = payments
        .filter { it.receivedAt.contains(dateStr) }
        .sumOf { it.amount }

      Triple(label, billed, collected)
    }
  }

  val maxRevenue = remember(dailyStats) {
    dailyStats.maxOfOrNull { maxOf(it.second, it.third) }?.coerceAtLeast(10000) ?: 10000
  }
  val totalBilledInPeriod = remember(dailyStats) { dailyStats.sumOf { it.second } }
  val totalCollectedInPeriod = remember(dailyStats) { dailyStats.sumOf { it.third } }

  Card(
    shape = RoundedCornerShape(16.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("dashboard_revenue_trend_card")
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Column {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.TrendingUp, contentDescription = null, tint = StatusGreen, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Revenue & Cash Flow Trend", fontWeight = FontWeight.Bold, fontSize = 14.sp)
          }
          Text("Billed: ${formatRupees(totalBilledInPeriod)} • Collected: ${formatRupees(totalCollectedInPeriod)}", fontSize = 11.5.sp, color = AutomotiveGray)
        }

        // 7 vs 30 Days Toggle
        Row(
          modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Surface(
            color = if (trendDays == 7) NandhiRed else Color.Transparent,
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.clickable { onToggleDays(7) }
          ) {
            Text(
              "7D",
              fontSize = 11.sp,
              fontWeight = FontWeight.Bold,
              color = if (trendDays == 7) Color.White else AutomotiveGray,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
          }
          Surface(
            color = if (trendDays == 30) NandhiRed else Color.Transparent,
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.clickable { onToggleDays(30) }
          ) {
            Text(
              "30D",
              fontSize = 11.sp,
              fontWeight = FontWeight.Bold,
              color = if (trendDays == 30) Color.White else AutomotiveGray,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
          }
        }
      }

      // Legend
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(NandhiRed))
          Spacer(modifier = Modifier.width(4.dp))
          Text("Invoiced (Billed)", fontSize = 10.5.sp, color = AutomotiveGray)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
          Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(StatusGreen))
          Spacer(modifier = Modifier.width(4.dp))
          Text("Cash Collected", fontSize = 10.5.sp, color = AutomotiveGray)
        }
      }

      // Bar Chart Visualization
      LazyRow(
        modifier = Modifier
          .fillMaxWidth()
          .height(110.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Bottom
      ) {
        items(dailyStats) { (dayLabel, billed, collected) ->
          val billedHeight = ((billed.toFloat() / maxRevenue) * 80).coerceIn(4f, 80f)
          val collectedHeight = ((collected.toFloat() / maxRevenue) * 80).coerceIn(4f, 80f)

          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.width(36.dp)
          ) {
            Row(
              horizontalArrangement = Arrangement.spacedBy(2.dp),
              verticalAlignment = Alignment.Bottom
            ) {
              Box(
                modifier = Modifier
                  .width(8.dp)
                  .height(billedHeight.dp)
                  .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                  .background(NandhiRed)
              )
              Box(
                modifier = Modifier
                  .width(8.dp)
                  .height(collectedHeight.dp)
                  .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                  .background(StatusGreen)
              )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(dayLabel, fontSize = 9.sp, color = AutomotiveGray, maxLines = 1)
          }
        }
      }
    }
  }
}
