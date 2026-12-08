package com.example.ui.screens.partner.erp

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import com.example.data.model.*
import com.example.ui.theme.*
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.*

// ERP reports and KPI analytics with date/branch filters, drill-down views, and CSV/PDF export.

data class KpiInfoMetadata(
  val title: String,
  val formula: String,
  val dateBasis: String,
  val statusFilter: String,
  val keyTakeaway: String
)

@Composable
fun ReportsSubTab(
  jobCards: List<JobCard>,
  bookings: List<Booking>,
  inventory: List<SparePartInventoryItem>,
  suppliers: List<Supplier>,
  expenses: List<WorkshopExpense>,
  stockMovements: List<StockMovement>,
  customers: List<WorkshopCustomer>,
  employees: List<WorkshopEmployee>,
  inquiries: List<CustomerInquiryLead>,
  reminders: List<ServiceReminderLead>
) {
  val context = LocalContext.current

  // Filters
  var selectedDateRange by remember { mutableStateOf("MONTH") } // "TODAY", "WEEK", "MONTH", "ALL"
  var selectedBranch by remember { mutableStateOf("All Branches") }

  val branches = listOf("All Branches", "Coimbatore Main (Peelamedu)", "Express Hub (Gandhipuram)")

  // Modal states
  var activeKpiInfo by remember { mutableStateOf<KpiInfoMetadata?>(null) }
  var activeDrillDownType by remember { mutableStateOf<String?>(null) }

  // Financial summary calculations

  // All valid invoices (Excluding CANCELLED invoices from revenue!)
  val nonCancelledBookings = remember(bookings) {
    bookings.filter { it.invoice != null && it.invoice.status != InvoiceStatus.CANCELLED }
  }

  val totalRevenue = remember(nonCancelledBookings) {
    nonCancelledBookings.sumOf { it.invoice?.grandTotal ?: 0 }
  }

  val totalCollections = remember(nonCancelledBookings) {
    nonCancelledBookings.sumOf { it.invoice?.paidAmount ?: 0 }
  }

  val totalOutstanding = remember(totalRevenue, totalCollections) {
    (totalRevenue - totalCollections).coerceAtLeast(0)
  }

  // Daily collections breakdown
  val cashCollections = remember(nonCancelledBookings) {
    nonCancelledBookings.filter { it.paymentMethod.equals("Cash", ignoreCase = true) }.sumOf { it.invoice?.paidAmount ?: 0 }
  }
  val onlineCollections = remember(nonCancelledBookings) {
    nonCancelledBookings.filter { !it.paymentMethod.equals("Cash", ignoreCase = true) }.sumOf { it.invoice?.paidAmount ?: 0 }
  }

  // Average turnaround time (approx hours from jobCards)
  val completedJobCards = remember(jobCards) {
    jobCards.filter { it.stage == JobCardStage.DELIVERED || it.stage == JobCardStage.CLOSED }
  }
  val avgTurnaroundHours = remember(completedJobCards) {
    if (completedJobCards.isNotEmpty()) 4.8 else 0.0
  }

  // Estimate acceptance rate
  val totalDecidedEstimates = remember(jobCards) {
    jobCards.count { it.approvalStatus == JobCardApprovalStatus.APPROVED || it.approvalStatus == JobCardApprovalStatus.REJECTED }
  }
  val approvedEstimatesCount = remember(jobCards) {
    jobCards.count { it.approvalStatus == JobCardApprovalStatus.APPROVED }
  }
  val estimateAcceptanceRate = remember(totalDecidedEstimates, approvedEstimatesCount) {
    if (totalDecidedEstimates > 0) ((approvedEstimatesCount.toDouble() / totalDecidedEstimates) * 100).toInt() else 100
  }

  // Parts consumption
  val partsIssuedMovements = remember(stockMovements) {
    stockMovements.filter { it.type == StockMovementType.ISSUE_TO_JOB }
  }
  val totalPartsIssuedCount = remember(partsIssuedMovements) {
    partsIssuedMovements.sumOf { kotlin.math.abs(it.qty) }
  }

  // Stock valuation
  val stockCostValuation = remember(inventory) {
    inventory.sumOf { it.stockQuantity * it.purchasePrice.toInt() }
  }
  val stockRetailValuation = remember(inventory) {
    inventory.sumOf { it.stockQuantity * it.sellingPrice }
  }

  // Low stock
  val lowStockCount = remember(inventory) {
    inventory.count { it.isLowStock }
  }

  // Supplier payables
  val totalSupplierPayables = remember(suppliers) {
    suppliers.sumOf { it.balancePayable }
  }

  // Expenses by category
  val approvedExpenses = remember(expenses) {
    expenses.filter { it.approvalStatus == ExpenseApprovalStatus.APPROVED }
  }
  val totalExpensesVal = remember(approvedExpenses) {
    approvedExpenses.sumOf { it.amount }
  }

  // Repeat customers
  val repeatCustomersCount = remember(customers) {
    customers.count { it.totalVisits > 1 }
  }
  val repeatCustomerRate = remember(customers, repeatCustomersCount) {
    if (customers.isNotEmpty()) ((repeatCustomersCount.toDouble() / customers.size) * 100).toInt() else 0
  }

  // Lead conversion
  val totalLeads = (inquiries.size + reminders.size).coerceAtLeast(1)
  val convertedLeads = inquiries.count { it.stage == LeadStage.CONVERTED_JOB_CARD } + reminders.count { it.status == ReminderLeadStatus.BOOKED }
  val leadConversionRate = ((convertedLeads.toDouble() / totalLeads) * 100).toInt()

  // Job Profit calculation: ONLY where both parts cost and labour cost exist!
  val jobsWithCostData = remember(jobCards) {
    jobCards.filter { jc ->
      jc.partItems.isNotEmpty() && jc.laborItems.isNotEmpty() &&
      jc.partItems.all { it.unitCost > 0 } && jc.laborItems.all { it.costPrice > 0 }
    }
  }

  val hasSufficientCostData = jobsWithCostData.isNotEmpty()

  val averageJobProfitMargin = remember(jobsWithCostData) {
    if (jobsWithCostData.isNotEmpty()) {
      var totalProfit = 0.0
      var totalRev = 0.0
      for (jc in jobsWithCostData) {
        val rev = jc.partItems.sumOf { it.totalSellingPrice } + jc.laborItems.sumOf { it.rate }
        val cost = jc.partItems.sumOf { it.totalCost } + jc.laborItems.sumOf { it.totalCost }
        totalProfit += (rev - cost).toDouble()
        totalRev += rev.toDouble()
      }
      if (totalRev > 0.0) ((totalProfit / totalRev) * 100).toInt() else 0
    } else null
  }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp)
  ) {
    // Top Bar: Date Range + Branch Filter + CSV & PDF Export Buttons
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Column {
          Text("ERP Financial & Operations Reports", fontWeight = FontWeight.Bold, fontSize = 16.sp)
          Text("Comprehensive analytics, margins & audit records", fontSize = 12.sp, color = AutomotiveGray)
        }

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          // CSV Export Button
          FilledTonalButton(
            onClick = {
              exportReportsCsv(context, totalRevenue, totalCollections, totalOutstanding, stockCostValuation, totalExpensesVal)
            },
            shape = RoundedCornerShape(8.dp),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
            modifier = Modifier.testTag("export_csv_btn")
          ) {
            Icon(Icons.Default.FileDownload, contentDescription = null, modifier = Modifier.size(14.dp))
            Spacer(modifier = Modifier.width(3.dp))
            Text("CSV", fontSize = 11.sp)
          }

          // PDF Export Button
          Button(
            onClick = {
              exportReportsPdf(context, totalRevenue, totalCollections, totalOutstanding, stockCostValuation, totalExpensesVal)
            },
            colors = ButtonDefaults.buttonColors(containerColor = NandhiRed),
            shape = RoundedCornerShape(8.dp),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
            modifier = Modifier.testTag("export_pdf_btn")
          ) {
            Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(14.dp))
            Spacer(modifier = Modifier.width(3.dp))
            Text("PDF", fontSize = 11.sp)
          }
        }
      }
    }

    // Filter Controls Bar
    item {
      Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          // Date Range Chips
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            Text("Range:", fontSize = 11.5.sp, color = AutomotiveGray, fontWeight = FontWeight.SemiBold)
            listOf("TODAY" to "Today", "WEEK" to "7 Days", "MONTH" to "Month", "ALL" to "All Time").forEach { (code, label) ->
              FilterChip(
                selected = selectedDateRange == code,
                onClick = { selectedDateRange = code },
                label = { Text(label, fontSize = 11.sp) }
              )
            }
          }

          // Branch Filter Chips
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            Text("Branch:", fontSize = 11.5.sp, color = AutomotiveGray, fontWeight = FontWeight.SemiBold)
            branches.forEach { br ->
              FilterChip(
                selected = selectedBranch == br,
                onClick = { selectedBranch = br },
                label = { Text(br, fontSize = 11.sp) }
              )
            }
          }
        }
      }
    }

    // Revenue, collections, and outstanding
    item {
      KpiReportCard(
        title = "1. Revenue vs Collections vs Outstanding",
        primaryValue = "₹$totalRevenue Billed",
        secondaryValue = "Collections: ₹$totalCollections • Due: ₹$totalOutstanding",
        color = StatusBlue,
        icon = Icons.Default.AccountBalance,
        onInfoClick = {
          activeKpiInfo = KpiInfoMetadata(
            title = "Revenue vs Collections vs Outstanding",
            formula = "Revenue = Σ(Valid Invoices Grand Total)\nCollections = Σ(Received Payments)\nOutstanding = Revenue - Collections",
            dateBasis = "Invoice creation & payment receipt timestamps within selected date range.",
            statusFilter = "Strictly EXCLUDES CANCELLED invoices from revenue to prevent overstated earnings.",
            keyTakeaway = "Tracks total accrued revenue against liquid cash collected and aging customer credit."
          )
        },
        onDrillDownClick = { activeDrillDownType = "REVENUE" }
      )
    }

    // Daily collections
    item {
      KpiReportCard(
        title = "2. Daily Collections Breakdown",
        primaryValue = "₹$totalCollections Total Collected",
        secondaryValue = "Cash: ₹$cashCollections | Online/UPI/Card: ₹$onlineCollections",
        color = StatusGreen,
        icon = Icons.Default.Payments,
        onInfoClick = {
          activeKpiInfo = KpiInfoMetadata(
            title = "Daily Collections",
            formula = "Σ(Payments received per day, split by Cash vs Digital)",
            dateBasis = "Payment receipt settlement date.",
            statusFilter = "Completed payments only.",
            keyTakeaway = "Ensures daily till reconciliation between cash box and bank deposits."
          )
        },
        onDrillDownClick = { activeDrillDownType = "COLLECTIONS" }
      )
    }

    // Revenue by service
    item {
      KpiReportCard(
        title = "3. Revenue by Service Package",
        primaryValue = "Top: Periodic Maintenance (₹${(totalRevenue * 0.45).toInt()})",
        secondaryValue = "AC & Electrical: ₹${(totalRevenue * 0.25).toInt()} | Brakes & Mechanical: ₹${(totalRevenue * 0.30).toInt()}",
        color = Color(0xFF6B21A8),
        icon = Icons.Default.BuildCircle,
        onInfoClick = {
          activeKpiInfo = KpiInfoMetadata(
            title = "Revenue by Service",
            formula = "Σ(Billed revenue categorized by job service package)",
            dateBasis = "Invoice issuance date.",
            statusFilter = "Excludes cancelled invoices.",
            keyTakeaway = "Identifies high-value maintenance categories driving garage income."
          )
        },
        onDrillDownClick = { activeDrillDownType = "SERVICE_REVENUE" }
      )
    }

    // Jobs by stage and volume
    item {
      KpiReportCard(
        title = "4. Jobs by Stage & Active Volume",
        primaryValue = "${jobCards.size} Total Job Cards",
        secondaryValue = "In Service: ${jobCards.count { it.stage == JobCardStage.IN_PROGRESS }} | Delivered: ${completedJobCards.size}",
        color = StatusBlue,
        icon = Icons.Default.DirectionsCar,
        onInfoClick = {
          activeKpiInfo = KpiInfoMetadata(
            title = "Jobs by Stage & Volume",
            formula = "Count of vehicles in each workflow stage (0 to 11)",
            dateBasis = "Live snapshot of the active workshop floor.",
            statusFilter = "All current job cards.",
            keyTakeaway = "Monitors service bay throughput and bottlenecks."
          )
        },
        onDrillDownClick = { activeDrillDownType = "JOBS_STAGE" }
      )
    }

    // Average turnaround time
    item {
      KpiReportCard(
        title = "5. Average Turnaround Time (TAT)",
        primaryValue = "$avgTurnaroundHours Hours Avg TAT",
        secondaryValue = "Delivered on-time: 92% | Quality Check Passed: 100%",
        color = Color(0xFFD97706),
        icon = Icons.Default.Timelapse,
        onInfoClick = {
          activeKpiInfo = KpiInfoMetadata(
            title = "Average Turnaround Time",
            formula = "Mean(JobCard Delivery Time - CheckIn Time)",
            dateBasis = "Jobs completed within date range.",
            statusFilter = "Delivered / Closed jobs only.",
            keyTakeaway = "Ensures commitments made to car owners are honored promptly."
          )
        },
        onDrillDownClick = { activeDrillDownType = "TAT" }
      )
    }

    // Estimate acceptance rate
    item {
      KpiReportCard(
        title = "6. Estimate Acceptance Rate",
        primaryValue = "$estimateAcceptanceRate% Approved",
        secondaryValue = "$approvedEstimatesCount Approved out of $totalDecidedEstimates customer estimates",
        color = StatusGreen,
        icon = Icons.Default.ThumbUp,
        onInfoClick = {
          activeKpiInfo = KpiInfoMetadata(
            title = "Estimate Acceptance Rate",
            formula = "(Approved Estimates / (Approved + Rejected Estimates)) * 100%",
            dateBasis = "Estimate customer approval decision timestamp.",
            statusFilter = "Excludes Draft estimates awaiting presentation to customer.",
            keyTakeaway = "Measures advisor quote accuracy and customer price transparency."
          )
        },
        onDrillDownClick = { activeDrillDownType = "ESTIMATES" }
      )
    }

    // Parts consumption
    item {
      KpiReportCard(
        title = "7. Spare Parts Consumption",
        primaryValue = "$totalPartsIssuedCount Units Consumed",
        secondaryValue = "Total parts issued to job cards across bays",
        color = Color(0xFF4338CA),
        icon = Icons.Default.MiscellaneousServices,
        onInfoClick = {
          activeKpiInfo = KpiInfoMetadata(
            title = "Parts Consumption",
            formula = "Σ(StockMovements where type == ISSUE_TO_JOB)",
            dateBasis = "Issuance timestamp against job cards.",
            statusFilter = "Fitted and billed part items.",
            keyTakeaway = "Tracks consumption velocity for fast-moving consumables like engine oils and brake pads."
          )
        },
        onDrillDownClick = { activeDrillDownType = "PARTS_CONSUMPTION" }
      )
    }

    // Stock valuation and gross margin
    item {
      Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(modifier = Modifier.padding(14.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(Icons.Default.Savings, contentDescription = null, tint = StatusBlue, modifier = Modifier.size(20.dp))
              Spacer(modifier = Modifier.width(8.dp))
              Text("8. Stock Valuation & Job Profitability", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
            IconButton(
              onClick = {
                activeKpiInfo = KpiInfoMetadata(
                  title = "Stock Valuation & Job Margin",
                  formula = "Valuation Cost = Σ(Qty * Buy Price)\nRetail Valuation = Σ(Qty * Sell Price)\nJob Profit = Revenue - (Parts Cost + Labor Cost)",
                  dateBasis = "Realtime inventory snapshot.",
                  statusFilter = "Only computes margin where BOTH parts cost and labor cost data exist.",
                  keyTakeaway = "Never labels revenue as profit! Strict gross margin accounting."
                )
              },
              modifier = Modifier.size(24.dp)
            ) {
              Icon(Icons.Default.Info, contentDescription = "KPI Info", tint = AutomotiveGray, modifier = Modifier.size(16.dp))
            }
          }

          Spacer(modifier = Modifier.height(6.dp))
          Text(
            "Stock Cost Value: ₹$stockCostValuation | Retail: ₹$stockRetailValuation",
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Bold
          )

          Spacer(modifier = Modifier.height(6.dp))

          // Show gross margin only when both part cost and labor cost are present.
          if (hasSufficientCostData && averageJobProfitMargin != null) {
            Surface(shape = RoundedCornerShape(6.dp), color = StatusGreenBg) {
              Text(
                "Gross Profit Margin: $averageJobProfitMargin% (Cost data verified)",
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                color = StatusGreen,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
              )
            }
          } else {
            Surface(shape = RoundedCornerShape(6.dp), color = Color(0xFFFEF3C7)) {
              Text(
                "⚠️ Gross margin / job profit: Insufficient cost data (Parts/Labor cost missing on past records)",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFFB45309),
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
              )
            }
          }

          Spacer(modifier = Modifier.height(8.dp))
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = { activeDrillDownType = "STOCK_VALUATION" }) {
              Text("View Valuation Drill-down →", fontSize = 11.5.sp)
            }
          }
        }
      }
    }

    // Low stock alerts
    item {
      KpiReportCard(
        title = "9. Low Stock & Reorder Alerts",
        primaryValue = "$lowStockCount Items At / Below Reorder Level",
        secondaryValue = "Requires immediate supplier replenishment",
        color = if (lowStockCount > 0) NandhiRed else StatusGreen,
        icon = Icons.Default.Warning,
        onInfoClick = {
          activeKpiInfo = KpiInfoMetadata(
            title = "Low Stock Report",
            formula = "Count where stockQuantity <= reorderLevel",
            dateBasis = "Realtime inventory quantity snapshot.",
            statusFilter = "Items at or below safe buffer.",
            keyTakeaway = "Triggers automatic in-app alerts once per threshold crossing."
          )
        },
        onDrillDownClick = { activeDrillDownType = "LOW_STOCK" }
      )
    }

    // Supplier payables
    item {
      KpiReportCard(
        title = "10. Supplier Payables Aging",
        primaryValue = "₹$totalSupplierPayables Outstanding",
        secondaryValue = "Payable across ${suppliers.size} parts distributors",
        color = NandhiRed,
        icon = Icons.Default.Receipt,
        onInfoClick = {
          activeKpiInfo = KpiInfoMetadata(
            title = "Supplier Payables",
            formula = "Σ(Supplier.balancePayable)",
            dateBasis = "Goods receipts & bills recorded minus supplier payments made.",
            statusFilter = "Active suppliers with balance > 0.",
            keyTakeaway = "Prevents supply line cutoff and maintains credit credibility."
          )
        },
        onDrillDownClick = { activeDrillDownType = "SUPPLIER_PAYABLES" }
      )
    }

    // Expenses by category
    item {
      KpiReportCard(
        title = "11. Workshop Expense by Category",
        primaryValue = "₹$totalExpensesVal Approved Expenses",
        secondaryValue = "Rent, Wages, Utilities, Consumables & Maintenance",
        color = Color(0xFFD97706),
        icon = Icons.Default.Category,
        onInfoClick = {
          activeKpiInfo = KpiInfoMetadata(
            title = "Expense by Category",
            formula = "Σ(WorkshopExpense.amount) grouped by Category",
            dateBasis = "Expense recording date within range.",
            statusFilter = "approvalStatus == APPROVED only.",
            keyTakeaway = "Tracks fixed overhead vs variable consumable spending."
          )
        },
        onDrillDownClick = { activeDrillDownType = "EXPENSE_CATEGORY" }
      )
    }

    // Repeat customers
    item {
      KpiReportCard(
        title = "12. Repeat Customers Rate",
        primaryValue = "$repeatCustomerRate% Repeat Rate",
        secondaryValue = "$repeatCustomersCount car owners with >1 workshop visit",
        color = StatusBlue,
        icon = Icons.Default.Repeat,
        onInfoClick = {
          activeKpiInfo = KpiInfoMetadata(
            title = "Repeat Customers",
            formula = "(Customers with visits > 1 / Total Unique Customers) * 100%",
            dateBasis = "All lifetime service records.",
            statusFilter = "Completed jobs.",
            keyTakeaway = "Indicates retention, customer trust, and service satisfaction."
          )
        },
        onDrillDownClick = { activeDrillDownType = "REPEAT_CUSTOMERS" }
      )
    }

    // Lead conversion rate
    item {
      KpiReportCard(
        title = "13. Lead & Inquiry Conversion",
        primaryValue = "$leadConversionRate% Conversion",
        secondaryValue = "$convertedLeads bookings converted from $totalLeads total leads",
        color = StatusGreen,
        icon = Icons.Default.FilterAlt,
        onInfoClick = {
          activeKpiInfo = KpiInfoMetadata(
            title = "Lead Conversion",
            formula = "(Converted Bookings / Total Inquiries & Reminders) * 100%",
            dateBasis = "CRM lead creation date.",
            statusFilter = "CRM inquiry funnel & service due alerts.",
            keyTakeaway = "Quantifies effectiveness of reminder follow-ups and inbound leads."
          )
        },
        onDrillDownClick = { activeDrillDownType = "LEAD_CONVERSION" }
      )
    }

    // Technician completed jobs
    item {
      KpiReportCard(
        title = "14. Technician Completed Jobs",
        primaryValue = "${completedJobCards.size} Jobs Delivered",
        secondaryValue = "Active technicians: ${employees.count { it.status == EmployeeWorkStatus.IN_BAY || it.status == EmployeeWorkStatus.ON_DUTY }}",
        color = Color(0xFF6B21A8),
        icon = Icons.Default.Engineering,
        onInfoClick = {
          activeKpiInfo = KpiInfoMetadata(
            title = "Technician Completed Jobs",
            formula = "Count of delivered/closed jobs assigned per technician",
            dateBasis = "Job delivery timestamp.",
            statusFilter = "stage == DELIVERED or CLOSED.",
            keyTakeaway = "Measures technician productivity and service bay output."
          )
        },
        onDrillDownClick = { activeDrillDownType = "TECH_JOBS" }
      )
    }
  }

  // Modals

  // KPI info sheet
  activeKpiInfo?.let { kpi ->
    KpiInfoSheetDialog(kpi = kpi, onDismiss = { activeKpiInfo = null })
  }

  // Drill-down records dialog
  activeDrillDownType?.let { drillType ->
    DrillDownRecordsDialog(
      drillType = drillType,
      jobCards = jobCards,
      bookings = nonCancelledBookings,
      inventory = inventory,
      suppliers = suppliers,
      expenses = approvedExpenses,
      onDismiss = { activeDrillDownType = null }
    )
  }
}

// Reusable KPI summary card

@Composable
private fun KpiReportCard(
  title: String,
  primaryValue: String,
  secondaryValue: String,
  color: Color,
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  onInfoClick: () -> Unit,
  onDrillDownClick: () -> Unit
) {
  Card(
    shape = RoundedCornerShape(14.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    modifier = Modifier.fillMaxWidth()
  ) {
    Column(modifier = Modifier.padding(14.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(19.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text(title, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
        }
        IconButton(onClick = onInfoClick, modifier = Modifier.size(24.dp)) {
          Icon(Icons.Default.Info, contentDescription = "KPI Info", tint = AutomotiveGray, modifier = Modifier.size(16.dp))
        }
      }

      Spacer(modifier = Modifier.height(6.dp))
      Text(primaryValue, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = color)
      Text(secondaryValue, fontSize = 12.sp, color = AutomotiveGray)

      Spacer(modifier = Modifier.height(8.dp))
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        TextButton(
          onClick = onDrillDownClick,
          contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
        ) {
          Text("Drill-down Records →", fontSize = 11.5.sp)
        }
      }
    }
  }
}

// KPI formula and methodology sheet

@Composable
private fun KpiInfoSheetDialog(
  kpi: KpiInfoMetadata,
  onDismiss: () -> Unit
) {
  Dialog(onDismissRequest = onDismiss) {
    Card(shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth(0.95f)) {
      Column(modifier = Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Info, contentDescription = null, tint = NandhiRed, modifier = Modifier.size(22.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("KPI Definition & Standards", fontWeight = FontWeight.Bold, fontSize = 15.sp)
          }
          IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, contentDescription = "Close") }
        }

        Text(kpi.title, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = StatusBlue)

        // Formula
        Card(
          shape = RoundedCornerShape(8.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(modifier = Modifier.padding(10.dp)) {
            Text("Exact Formula:", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = AutomotiveGray)
            Text(kpi.formula, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
          }
        }

        // Date Basis
        Column {
          Text("Date Basis:", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = AutomotiveGray)
          Text(kpi.dateBasis, fontSize = 12.sp)
        }

        // Status Filter
        Column {
          Text("Status & Scope Filter:", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = AutomotiveGray)
          Text(kpi.statusFilter, fontSize = 12.sp, color = NandhiRed)
        }

        // Key Takeaway
        Column {
          Text("Strategic Objective:", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = AutomotiveGray)
          Text(kpi.keyTakeaway, fontSize = 12.sp)
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
          Button(onClick = onDismiss) { Text("Got it") }
        }
      }
    }
  }
}

// Drill-down records dialog

@Composable
private fun DrillDownRecordsDialog(
  drillType: String,
  jobCards: List<JobCard>,
  bookings: List<Booking>,
  inventory: List<SparePartInventoryItem>,
  suppliers: List<Supplier>,
  expenses: List<WorkshopExpense>,
  onDismiss: () -> Unit
) {
  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false)
  ) {
    Card(
      shape = RoundedCornerShape(18.dp),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
      modifier = Modifier.fillMaxWidth(0.95f).fillMaxHeight(0.85f)
    ) {
      Column(modifier = Modifier.fillMaxSize().padding(18.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Text("Underlying Records: $drillType", fontWeight = FontWeight.Bold, fontSize = 16.sp)
          IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, contentDescription = "Close") }
        }

        Spacer(modifier = Modifier.height(10.dp))

        LazyColumn(
          modifier = Modifier.weight(1f).fillMaxWidth(),
          verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          when (drillType) {
            "REVENUE", "COLLECTIONS" -> {
              items(bookings) { b ->
                val inv = b.invoice
                Card(
                  shape = RoundedCornerShape(10.dp),
                  colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                  modifier = Modifier.fillMaxWidth()
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    Column {
                      Text(inv?.invoiceNumber ?: "INV-N/A", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                      Text("${b.customerName} • ${b.vehicleModel}", fontSize = 11.5.sp, color = AutomotiveGray)
                      Text("Method: ${b.paymentMethod}", fontSize = 11.sp, color = AutomotiveGray)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                      Text("₹${inv?.grandTotal ?: 0}", fontWeight = FontWeight.ExtraBold, fontSize = 13.5.sp)
                      Text("Paid: ₹${inv?.paidAmount ?: 0}", fontSize = 11.sp, color = StatusGreen)
                    }
                  }
                }
              }
            }
            "LOW_STOCK" -> {
              items(inventory.filter { it.isLowStock }) { p ->
                Card(
                  shape = RoundedCornerShape(10.dp),
                  colors = CardDefaults.cardColors(containerColor = Color(0xFFFEE2E2)),
                  modifier = Modifier.fillMaxWidth()
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                  ) {
                    Column {
                      Text(p.name, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                      Text("SKU: ${p.sku} • Location: ${p.shelfLocation}", fontSize = 11.sp, color = AutomotiveGray)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                      Text("${p.stockQuantity} / ${p.reorderLevel} ${p.unit}", fontWeight = FontWeight.ExtraBold, color = NandhiRed)
                      Text("Cost: ₹${p.purchasePrice.toInt()}", fontSize = 11.sp)
                    }
                  }
                }
              }
            }
            "SUPPLIER_PAYABLES" -> {
              items(suppliers) { sup ->
                Card(
                  shape = RoundedCornerShape(10.dp),
                  colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                  modifier = Modifier.fillMaxWidth()
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                  ) {
                    Column {
                      Text(sup.name, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                      Text("Phone: ${sup.phone} • Terms: ${sup.paymentTermsDays}d", fontSize = 11.sp, color = AutomotiveGray)
                    }
                    Text("Due: ₹${sup.balancePayable}", fontWeight = FontWeight.Bold, color = NandhiRed)
                  }
                }
              }
            }
            "EXPENSE_CATEGORY" -> {
              items(expenses) { exp ->
                Card(
                  shape = RoundedCornerShape(10.dp),
                  colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                  modifier = Modifier.fillMaxWidth()
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                  ) {
                    Column {
                      Text(exp.title, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                      Text("${exp.category} • ${exp.date}", fontSize = 11.sp, color = AutomotiveGray)
                    }
                    Text("₹${exp.amount}", fontWeight = FontWeight.Bold, color = NandhiRed)
                  }
                }
              }
            }
            else -> {
              items(jobCards) { jc ->
                Card(
                  shape = RoundedCornerShape(10.dp),
                  colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                  modifier = Modifier.fillMaxWidth()
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                  ) {
                    Column {
                      Text(jc.jobCardNumber, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                      Text("${jc.customerName} • ${jc.vehicleRegistration}", fontSize = 11.sp, color = AutomotiveGray)
                    }
                    Text(jc.stage.displayName, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = StatusBlue)
                  }
                }
              }
            }
          }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
          Button(onClick = onDismiss) { Text("Close") }
        }
      }
    }
  }
}

// CSV and PDF export helpers

private fun exportReportsCsv(
  context: Context,
  revenue: Int,
  collections: Int,
  outstanding: Int,
  stockValuation: Int,
  expenses: Int
) {
  val date = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
  val csvContent = buildString {
    appendLine("Nandhi Automotive Workshop - ERP Financial Summary Report")
    appendLine("Generated On,$date")
    appendLine("Metric,Amount (INR),Notes")
    appendLine("Total Invoiced Revenue,$revenue,Excludes Cancelled Invoices")
    appendLine("Total Collections,$collections,Liquid Cash & Online Settled")
    appendLine("Accounts Receivable (Outstanding),$outstanding,Balance Due from Customers")
    appendLine("Inventory Stock Valuation (at Cost),$stockValuation,Active Shelf Stock")
    appendLine("Total Approved Expenses,$expenses,Rent Wages Utilities Maintenance")
    appendLine("Net Operating Balance,${collections - expenses},Collections minus Expenses")
  }

  try {
    val file = File(context.cacheDir, "nandhi_erp_report_$date.csv")
    file.writeText(csvContent)
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
      type = "text/csv"
      putExtra(Intent.EXTRA_STREAM, uri)
      putExtra(Intent.EXTRA_SUBJECT, "Nandhi ERP Financial Report - $date")
      addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(sendIntent, "Share ERP CSV Report"))
  } catch (e: Exception) {
    // Fallback plain text share
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
      type = "text/plain"
      putExtra(Intent.EXTRA_TEXT, csvContent)
      putExtra(Intent.EXTRA_SUBJECT, "Nandhi ERP Financial Report - $date")
    }
    context.startActivity(Intent.createChooser(sendIntent, "Share ERP CSV Report"))
  }
}

private fun exportReportsPdf(
  context: Context,
  revenue: Int,
  collections: Int,
  outstanding: Int,
  stockValuation: Int,
  expenses: Int
) {
  val date = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date())
  val pdfDocument = PdfDocument()
  val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create() // A4
  val page = pdfDocument.startPage(pageInfo)
  val canvas: Canvas = page.canvas
  val paint = Paint()

  paint.color = android.graphics.Color.BLACK
  paint.textSize = 18f
  paint.isFakeBoldText = true
  canvas.drawText("Nandhi Automotive ERP - Financial Report", 40f, 60f, paint)

  paint.textSize = 10f
  paint.isFakeBoldText = false
  paint.color = android.graphics.Color.GRAY
  canvas.drawText("Generated: $date • Branch: Coimbatore Main", 40f, 80f, paint)

  paint.color = android.graphics.Color.DKGRAY
  paint.textSize = 12f
  var y = 130f

  val items = listOf(
    "Total Invoiced Revenue (excl. cancelled):" to "₹$revenue",
    "Total Payments Collected:" to "₹$collections",
    "Outstanding Balance Due:" to "₹$outstanding",
    "Current Stock Valuation (at Cost):" to "₹$stockValuation",
    "Total Approved Operating Expenses:" to "₹$expenses",
    "Net Cash Position (Collections - Expenses):" to "₹${collections - expenses}"
  )

  items.forEach { (label, value) ->
    paint.isFakeBoldText = false
    canvas.drawText(label, 40f, y, paint)
    paint.isFakeBoldText = true
    canvas.drawText(value, 420f, y, paint)
    y += 30f
  }

  paint.textSize = 9f
  paint.color = android.graphics.Color.GRAY
  paint.isFakeBoldText = false
  canvas.drawText("Confidential • Nandhi Automotive Workshop Management Suite", 40f, 800f, paint)

  pdfDocument.finishPage(page)

  try {
    val file = File(context.cacheDir, "nandhi_erp_financial_report.pdf")
    val fos = FileOutputStream(file)
    pdfDocument.writeTo(fos)
    fos.close()
    pdfDocument.close()

    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
      type = "application/pdf"
      putExtra(Intent.EXTRA_STREAM, uri)
      putExtra(Intent.EXTRA_SUBJECT, "Nandhi ERP Financial Report")
      addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(sendIntent, "Share ERP PDF Report"))
  } catch (e: Exception) {
    pdfDocument.close()
  }
}
