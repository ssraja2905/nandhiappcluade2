package com.example.ui.screens.partner

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.*
import com.example.ui.theme.*
import com.example.ui.viewmodel.NandhiViewModel

@Composable
fun PartnerErpSection(
  viewModel: NandhiViewModel,
  modifier: Modifier = Modifier
) {
  val rawInventory by viewModel.inventoryItems.collectAsState()
  val rawBays by viewModel.workshopBays.collectAsState()
  val rawJobCards by viewModel.jobCards.collectAsState()
  val rawExpenses by viewModel.workshopExpenses.collectAsState()
  val customers by viewModel.workshopCustomers.collectAsState()
  val bookings by viewModel.bookings.collectAsState()
  val rawEmployees by viewModel.workshopEmployees.collectAsState()
  val partnerWorkshopId by viewModel.partnerWorkshopId.collectAsState()

  // ERP state flows
  val rawSuppliers by viewModel.suppliers.collectAsState()
  val rawPurchaseOrders by viewModel.purchaseOrders.collectAsState()
  val goodsReceipts by viewModel.goodsReceipts.collectAsState()
  val supplierPayments by viewModel.supplierPayments.collectAsState()
  val rawStockMovements by viewModel.stockMovements.collectAsState()

  val inventory = remember(rawInventory, partnerWorkshopId) {
    if (partnerWorkshopId.isBlank()) rawInventory else rawInventory.filter { it.workshopId == partnerWorkshopId }
  }
  val bays = remember(rawBays, partnerWorkshopId) {
    if (partnerWorkshopId.isBlank()) rawBays else rawBays.filter { it.workshopId == partnerWorkshopId }
  }
  val jobCards = remember(rawJobCards, partnerWorkshopId) {
    if (partnerWorkshopId.isBlank()) rawJobCards else rawJobCards.filter { it.workshopId == partnerWorkshopId }
  }
  val expenses = remember(rawExpenses, partnerWorkshopId) {
    if (partnerWorkshopId.isBlank()) rawExpenses else rawExpenses.filter { it.workshopId == partnerWorkshopId }
  }
  val employees = remember(rawEmployees, partnerWorkshopId) {
    if (partnerWorkshopId.isBlank()) rawEmployees else rawEmployees.filter { it.workshopId == partnerWorkshopId }
  }
  val suppliers = remember(rawSuppliers, partnerWorkshopId) {
    if (partnerWorkshopId.isBlank()) rawSuppliers else rawSuppliers.filter { it.workshopId == partnerWorkshopId }
  }
  val purchaseOrders = remember(rawPurchaseOrders, partnerWorkshopId) {
    if (partnerWorkshopId.isBlank()) rawPurchaseOrders else rawPurchaseOrders.filter { it.workshopId == partnerWorkshopId }
  }
  val stockMovements = remember(rawStockMovements, partnerWorkshopId) {
    if (partnerWorkshopId.isBlank()) rawStockMovements else rawStockMovements.filter { it.workshopId == partnerWorkshopId }
  }
  val customerInquiries by viewModel.customerInquiries.collectAsState()
  val serviceReminderLeads by viewModel.serviceReminderLeads.collectAsState()
  val payments by viewModel.payments.collectAsState()
  val estimates by viewModel.estimates.collectAsState()
  val currentRole by viewModel.activeStaffRole.collectAsState()
  val currentEmployeeId by viewModel.activeEmployeeId.collectAsState()

  val currentEmployee = employees.find { it.id == currentEmployeeId }
    ?: employees.firstOrNull { it.role == currentRole }

  val isTechnician = currentRole == EmployeeRole.TECHNICIAN ||
    currentRole == EmployeeRole.MASTER_TECHNICIAN ||
    currentRole == EmployeeRole.AC_ELECTRICAL_SPECIALIST ||
    currentRole == EmployeeRole.ALIGNMENT_TECHNICIAN

  val effectiveJobCards = remember(jobCards, isTechnician, currentEmployee) {
    if (isTechnician && currentEmployee != null) {
      jobCards.filter {
        it.technicianId == currentEmployee.id ||
          it.assignedTechnician.equals(currentEmployee.name, ignoreCase = true)
      }
    } else {
      jobCards
    }
  }

  var erpSubTab by remember { mutableStateOf(if (isTechnician) 1 else 0) } // Default to Assigned Jobs for Tech
  LaunchedEffect(isTechnician) {
    erpSubTab = if (isTechnician) 1 else 0
  }
  var partsSearchQuery by remember { mutableStateOf("") }

  // Dialog triggers
  var showCreateJobCardDialog by remember { mutableStateOf(false) }
  var selectedJobCardForSpares by remember { mutableStateOf<JobCard?>(null) }
  var selectedJobCardDetailId by remember { mutableStateOf<String?>(null) }

  val partnerBookings = remember(bookings, partnerWorkshopId) {
    bookings.filter { it.workshopId == partnerWorkshopId }
  }
  val unlinkedActiveBookings = remember(partnerBookings, jobCards) {
    partnerBookings.filter { b ->
      b.status != BookingStatus.DELIVERED &&
        b.status != BookingStatus.CANCELLED &&
        jobCards.none { jc ->
          jc.bookingId == b.id ||
            jc.id == b.jobCardId ||
            (b.vehicle.regNumber.isNotBlank() &&
              jc.vehicleRegNumber.equals(b.vehicle.regNumber, ignoreCase = true) &&
              jc.stage.isActiveFloorStage())
        }
    }
  }

  val lowStockCount = inventory.count { it.isLowStock }
  val activeBaysCount = bays.count { it.isEffectivelyOccupied(jobCards) }
  val activeJobCardsCount = effectiveJobCards.count { it.stage != JobCardStage.CLOSED && it.stage != JobCardStage.CANCELLED } +
    if (isTechnician) 0 else unlinkedActiveBookings.size
  val totalExpensesToday = expenses.sumOf { it.amount }

  Column(modifier = modifier.fillMaxSize()) {
    // Role Switcher Bar (Technician / Manager Simulation)
    com.example.ui.screens.partner.hrms.StaffRoleSwitcherBar(
      currentRole = currentRole,
      currentEmployeeId = currentEmployeeId,
      employees = employees,
      onRoleSelected = { role, empId ->
        viewModel.setActiveStaffRole(role, empId)
      }
    )

    // Technician Restricted Notice Banner
    if (isTechnician) {
      Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color(0xFF0369A1),
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 14.dp, vertical = 4.dp)
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Icon(Icons.Default.Build, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              "Technician Workspace • ${currentEmployee?.name ?: "Mechanic"}",
              color = Color.White,
              fontWeight = FontWeight.Bold,
              fontSize = 12.sp,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
            Text(
              "Showing ${effectiveJobCards.size} assigned job cards & parts requisition.",
              color = Color(0xFFE0F2FE),
              fontSize = 10.5.sp,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
          }
        }
      }
    }

    // ERP KPI Summary Row
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 14.dp, vertical = 6.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      ErpKpiCard(
        title = "Active Bays",
        value = "$activeBaysCount / ${bays.size}",
        icon = Icons.Default.Garage,
        color = StatusBlue,
        modifier = Modifier.weight(1f)
      )
      ErpKpiCard(
        title = if (isTechnician) "My Jobs" else "Live Jobs",
        value = "$activeJobCardsCount Live",
        icon = Icons.Default.ReceiptLong,
        color = NandhiRed,
        modifier = Modifier.weight(1f)
      )
      ErpKpiCard(
        title = "Low Spares",
        value = "$lowStockCount Alerts",
        icon = Icons.Default.Warning,
        color = if (lowStockCount > 0) NandhiRed else StatusGreen,
        modifier = Modifier.weight(1f)
      )
      if (!isTechnician) {
        ErpKpiCard(
          title = "Expenses",
          value = "₹$totalExpensesToday",
          icon = Icons.Default.AccountBalanceWallet,
          color = Color(0xFFD97706),
          modifier = Modifier.weight(1f)
        )
      }
    }

    val safeTabIndex = if (isTechnician) erpSubTab.coerceIn(0, 2) else erpSubTab.coerceIn(0, 6)

    // Secondary Tabs (Gated by Technician Permission)
    ScrollableTabRow(
      selectedTabIndex = safeTabIndex,
      edgePadding = 14.dp,
      containerColor = MaterialTheme.colorScheme.surface,
      contentColor = NandhiRed,
      modifier = Modifier.fillMaxWidth()
    ) {
      if (isTechnician) {
        Tab(
          selected = safeTabIndex == 0,
          onClick = { erpSubTab = 0 },
          text = { Text("Service Bays ($activeBaysCount/${bays.size})", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
        )
        Tab(
          selected = safeTabIndex == 1,
          onClick = { erpSubTab = 1 },
          text = { Text("My Assigned Jobs (${effectiveJobCards.size})", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
        )
        Tab(
          selected = safeTabIndex == 2,
          onClick = { erpSubTab = 2 },
          text = { Text("Parts Requisition (${inventory.size})", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
        )
      } else {
        Tab(
          selected = safeTabIndex == 0,
          onClick = { erpSubTab = 0 },
          text = { Text("📊 Dashboard", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) },
          modifier = Modifier.testTag("tab_erp_dashboard")
        )
        Tab(
          selected = safeTabIndex == 1,
          onClick = { erpSubTab = 1 },
          text = { Text("Service Bays ($activeBaysCount/${bays.size})", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
        )
        Tab(
          selected = safeTabIndex == 2,
          onClick = { erpSubTab = 2 },
          text = { Text("Spares & Inventory (${inventory.size})", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
        )
        Tab(
          selected = safeTabIndex == 3,
          onClick = { erpSubTab = 3 },
          text = { Text("Live Job Cards ($activeJobCardsCount)", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
        )
        Tab(
          selected = safeTabIndex == 4,
          onClick = { erpSubTab = 4 },
          text = { Text("Suppliers & PO (${suppliers.size})", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
        )
        Tab(
          selected = safeTabIndex == 5,
          onClick = { erpSubTab = 5 },
          text = { Text("Expenses & Cash (${expenses.size})", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
        )
        Tab(
          selected = safeTabIndex == 6,
          onClick = { erpSubTab = 6 },
          text = { Text("Reports & Analytics", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
        )
      }
    }

    // Content based on sub-tab
    val effectiveSubTab = if (isTechnician) {
      when (safeTabIndex) {
        0 -> 1 // Service Bays
        1 -> 3 // Job Cards (Assigned Only)
        2 -> 2 // Inventory (Parts Requisition)
        else -> 3
      }
    } else safeTabIndex

    when (effectiveSubTab) {
      0 -> com.example.ui.screens.partner.erp.OperationsDashboardSubTab(
        jobCards = jobCards,
        bookings = bookings,
        inventory = inventory,
        suppliers = suppliers,
        expenses = expenses,
        bays = bays,
        employees = employees,
        reminders = serviceReminderLeads,
        inquiries = customerInquiries,
        payments = payments,
        estimates = estimates,
        onNavigateToTab = { targetTab, _ ->
          erpSubTab = targetTab
        },
        onRefresh = { }
      )
      1 -> ServiceBaysSubTab(
        workshopId = partnerWorkshopId,
        bays = bays,
        jobCards = jobCards,
        employees = employees,
        isTechnician = isTechnician,
        onUpdateBay = { id, occ, jc, reg, tech, note ->
          viewModel.updateBayAllocation(id, occ, jc, reg, tech, note)
        },
        onAddBay = { viewModel.addWorkshopBay(it) },
        onEditBay = { viewModel.updateWorkshopBay(it) },
        onDeleteBay = { viewModel.deleteWorkshopBay(it) }
      )
      2 -> com.example.ui.screens.partner.erp.InventorySubTab(
        workshopId = partnerWorkshopId.ifBlank { "ws_1" },
        inventory = inventory,
        stockMovements = stockMovements,
        searchQuery = partsSearchQuery,
        isTechnician = isTechnician,
        onSearchChange = { partsSearchQuery = it },
        onRecordAdjustment = { partId, delta, reason, who ->
          viewModel.recordStockAdjustment(partId, delta, reason, who)
        },
        onAddNewPart = { viewModel.addInventoryItem(it) },
        onUpdatePart = { updated ->
          val prev = inventory.find { it.id == updated.id }
          viewModel.updateInventoryItem(updated)
          if (prev != null && updated.stockQuantity != prev.stockQuantity) {
            val delta = updated.stockQuantity - prev.stockQuantity
            viewModel.recordStockAdjustment(updated.id, delta, "Direct edit in inventory master record", currentEmployee?.name ?: "Workshop Manager")
          }
        },
        onDeletePart = { viewModel.deleteInventoryItem(it) },
        onPostPhysicalCount = { counts, memo ->
          counts.forEach { (partId, count) ->
            val part = inventory.find { it.id == partId }
            if (part != null) {
              val delta = count - part.stockQuantity
              if (delta != 0) {
                viewModel.recordStockAdjustment(partId, delta, "Physical Stock Count audit: counted $count vs system ${part.stockQuantity} ($memo)", "Workshop Manager")
              }
            }
          }
        }
      )
      3 -> JobCardsSubTab(
        jobCards = effectiveJobCards,
        activeUnlinkedBookings = if (isTechnician) emptyList() else unlinkedActiveBookings,
        employees = employees,
        bays = bays,
        inventory = inventory,
        viewModel = viewModel,
        isTechnician = isTechnician,
        activeTechEmployeeId = currentEmployee?.id,
        onAdvanceStage = { id, nextStage -> viewModel.updateJobCardStage(id, nextStage) },
        onIssueSpares = { selectedJobCardForSpares = it },
        onJobCardClick = { selectedJobCardDetailId = it.id },
        onOpenBookingAsJobCard = { booking ->
          val jc = viewModel.createJobCardFromBooking(booking)
          selectedJobCardDetailId = jc.id
        },
        onUpdateJobCard = { viewModel.updateJobCard(it) },
        onDeleteJobCard = { viewModel.deleteJobCard(it) },
        onAddNew = { showCreateJobCardDialog = true }
      )
      4 -> com.example.ui.screens.partner.erp.SuppliersSubTab(
        workshopId = partnerWorkshopId.ifBlank { "ws_1" },
        suppliers = suppliers,
        purchaseOrders = purchaseOrders,
        goodsReceipts = goodsReceipts,
        supplierPayments = supplierPayments,
        inventory = inventory,
        onAddSupplier = { viewModel.addSupplier(it) },
        onUpdateSupplier = { viewModel.updateSupplier(it) },
        onDeleteSupplier = { viewModel.deleteSupplier(it) },
        onCreatePurchaseOrder = { viewModel.createPurchaseOrder(it) },
        onUpdatePurchaseOrder = { viewModel.updatePurchaseOrder(it) },
        onDeletePurchaseOrder = { viewModel.deletePurchaseOrder(it) },
        onRecordGoodsReceipt = { grn, invNum, invAmt -> viewModel.recordGoodsReceipt(grn, invNum, invAmt) },
        onRecordSupplierPayment = { viewModel.recordSupplierPayment(it) },
        onRecordPurchaseReturn = { supId, partId, qty, reason -> viewModel.recordPurchaseReturn(supId, partId, qty, reason) },
        onRecordSupplierBill = { supId, invNum, amt, notes -> viewModel.recordSupplierBill(supId, invNum, amt, notes) }
      )
      5 -> com.example.ui.screens.partner.erp.ExpensesSubTab(
        workshopId = partnerWorkshopId.ifBlank { "ws_1" },
        expenses = expenses,
        onAddExpense = { viewModel.addWorkshopExpense(it) },
        onUpdateExpense = { viewModel.updateWorkshopExpense(it) },
        onDeleteExpense = { viewModel.deleteWorkshopExpense(it) },
        onApproveReject = { expId, isApproved, reason ->
          viewModel.updateExpenseApproval(expId, isApproved, "Workshop Owner", reason)
        }
      )
      6 -> com.example.ui.screens.partner.erp.ReportsSubTab(
        jobCards = jobCards,
        bookings = bookings,
        inventory = inventory,
        suppliers = suppliers,
        expenses = expenses,
        stockMovements = stockMovements,
        customers = customers,
        employees = employees,
        inquiries = customerInquiries,
        reminders = serviceReminderLeads
      )
    }
  }

  // Dialogs

  if (showCreateJobCardDialog) {
    CreateJobCardDialog(
      bays = bays,
      employees = employees,
      customers = customers,
      bookings = bookings,
      jobCards = jobCards,
      workshopId = partnerWorkshopId,
      onDismiss = { showCreateJobCardDialog = false },
      onSave = {
        viewModel.createJobCard(it)
        showCreateJobCardDialog = false
      }
    )
  }

  if (selectedJobCardDetailId != null) {
    JobCardDetailDialog(
      jobCardId = selectedJobCardDetailId!!,
      viewModel = viewModel,
      onDismiss = { selectedJobCardDetailId = null }
    )
  }

  if (selectedJobCardForSpares != null) {
    IssueSparesDialog(
      jobCard = selectedJobCardForSpares!!,
      inventory = inventory,
      onDismiss = { selectedJobCardForSpares = null },
      onIssuePart = { partItem ->
        viewModel.addPartToJobCard(selectedJobCardForSpares!!.id, partItem)
        selectedJobCardForSpares = null
      }
    )
  }
}

// Service bays and live floor status
@Composable
private fun ServiceBaysSubTab(
  workshopId: String,
  bays: List<WorkshopBay>,
  jobCards: List<JobCard>,
  employees: List<WorkshopEmployee>,
  isTechnician: Boolean,
  onUpdateBay: (String, Boolean, String?, String?, String?, String) -> Unit,
  onAddBay: (WorkshopBay) -> Unit,
  onEditBay: (WorkshopBay) -> Unit,
  onDeleteBay: (String) -> Unit
) {
  var showAddBayDialog by remember { mutableStateOf(false) }
  var selectedBayForView by remember { mutableStateOf<WorkshopBay?>(null) }
  var selectedBayForEdit by remember { mutableStateOf<WorkshopBay?>(null) }
  var selectedBayForDelete by remember { mutableStateOf<WorkshopBay?>(null) }

  val activeStages = remember {
    listOf(
      JobCardStage.DRAFT, JobCardStage.CHECK_IN, JobCardStage.INSPECTION,
      JobCardStage.ESTIMATE_PREPARED, JobCardStage.AWAITING_CUSTOMER_APPROVAL,
      JobCardStage.APPROVED, JobCardStage.APPROVED_ESTIMATE,
      JobCardStage.IN_PROGRESS, JobCardStage.SPARES_FITTED, JobCardStage.QUALITY_CHECK,
      JobCardStage.READY_FOR_DELIVERY
    )
  }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(14.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp)
  ) {
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
          Text("Workshop Bay Floor Management", fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
          Text("Real-time lift allocation & occupancy", fontSize = 12.sp, color = AutomotiveGray, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (!isTechnician) {
          Button(
            onClick = { showAddBayDialog = true },
            colors = ButtonDefaults.buttonColors(containerColor = NandhiRed),
            shape = RoundedCornerShape(8.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            modifier = Modifier.testTag("add_service_bay_btn")
          ) {
            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Add Bay", fontSize = 12.sp, maxLines = 1, softWrap = false)
          }
        }
      }
    }

    items(bays) { bay ->
      val activeJobsForBay = remember(jobCards, bay.id, bay.name, bay.bayNumber, bay.currentJobCardNumber) {
        jobCards.filter { it.stage.isActiveFloorStage() && bay.matchesJobCard(it) }
      }

      val hasConflict = activeJobsForBay.size > 1
      val isBayOccupied = bay.isEffectivelyOccupied(jobCards)

      Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth().testTag("bay_card_${bay.id}")
      ) {
        Column(modifier = Modifier.padding(14.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
              Box(
                modifier = Modifier
                  .size(32.dp)
                  .clip(CircleShape)
                  .background(
                    when {
                      hasConflict -> Color(0xFFFEE2E2)
                      isBayOccupied -> StatusBlue.copy(alpha = 0.15f)
                      else -> StatusGreen.copy(alpha = 0.15f)
                    }
                  ),
                contentAlignment = Alignment.Center
              ) {
                Icon(
                  Icons.Default.Garage,
                  contentDescription = null,
                  tint = when {
                    hasConflict -> NandhiRed
                    isBayOccupied -> StatusBlue
                    else -> StatusGreen
                  },
                  modifier = Modifier.size(18.dp)
                )
              }
              Spacer(modifier = Modifier.width(10.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(bay.name, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                  text = when {
                    hasConflict -> "⚠️ Conflict (${activeJobsForBay.size} Jobs)"
                    isBayOccupied -> "Bay #${bay.bayNumber} Active (${activeJobsForBay.size} Job)"
                    else -> "Bay #${bay.bayNumber} • Ready / Empty"
                  },
                  fontSize = 11.5.sp,
                  color = when {
                    hasConflict -> NandhiRed
                    isBayOccupied -> StatusBlue
                    else -> StatusGreen
                  },
                  fontWeight = if (hasConflict) FontWeight.Bold else FontWeight.Normal,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
                )
              }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
              Surface(
                shape = RoundedCornerShape(6.dp),
                color = when {
                  hasConflict -> Color(0xFFFEE2E2)
                  isBayOccupied -> StatusOrangeBg
                  else -> StatusGreenBg
                }
              ) {
                Text(
                  text = when {
                    hasConflict -> "CONFLICT"
                    isBayOccupied -> "OCCUPIED"
                    else -> "AVAILABLE"
                  },
                  fontSize = 10.sp,
                  fontWeight = FontWeight.ExtraBold,
                  color = when {
                    hasConflict -> NandhiRed
                    isBayOccupied -> StatusOrange
                    else -> StatusGreen
                  },
                  modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                )
              }
              IconButton(
                onClick = { selectedBayForView = bay },
                modifier = Modifier.size(32.dp).testTag("view_bay_btn_${bay.id}")
              ) {
                Icon(Icons.Default.Visibility, contentDescription = "View Bay", tint = StatusBlue, modifier = Modifier.size(17.dp))
              }
              if (!isTechnician) {
                IconButton(
                  onClick = { selectedBayForEdit = bay },
                  modifier = Modifier.size(32.dp).testTag("edit_bay_btn_${bay.id}")
                ) {
                  Icon(Icons.Default.Edit, contentDescription = "Edit Bay", tint = Color(0xFFD97706), modifier = Modifier.size(17.dp))
                }
                IconButton(
                  onClick = { selectedBayForDelete = bay },
                  modifier = Modifier.size(32.dp).testTag("delete_bay_btn_${bay.id}")
                ) {
                  Icon(Icons.Default.DeleteOutline, contentDescription = "Delete Bay", tint = NandhiRed, modifier = Modifier.size(17.dp))
                }
              }
            }
          }

          Spacer(modifier = Modifier.height(10.dp))

          if (hasConflict) {
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = Color(0xFFFEF2F2),
              modifier = Modifier.fillMaxWidth().testTag("bay_conflict_alert_${bay.id}")
            ) {
              Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Icon(Icons.Default.Warning, contentDescription = null, tint = NandhiRed, modifier = Modifier.size(18.dp))
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("⚠️ BAY OCCUPANCY CONFLICT", fontWeight = FontWeight.ExtraBold, fontSize = 12.sp, color = NandhiRed)
                }
                activeJobsForBay.forEach { jc ->
                  Text(
                    text = "• ${jc.jobCardNumber}: ${jc.vehicleRegNumber} - Tech: ${jc.assignedTechnician}",
                    fontSize = 11.sp,
                    color = Color(0xFF7F1D1D)
                  )
                }
              }
            }
          } else if (activeJobsForBay.size == 1) {
            val primaryJob = activeJobsForBay.first()
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
              modifier = Modifier.fillMaxWidth()
            ) {
              Column(modifier = Modifier.padding(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Icon(Icons.Default.DirectionsCar, contentDescription = null, tint = NandhiRed, modifier = Modifier.size(15.dp))
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("Vehicle: ${primaryJob.vehicleRegNumber} (${primaryJob.jobCardNumber})", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
                Spacer(modifier = Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Icon(Icons.Default.Engineering, contentDescription = null, tint = StatusBlue, modifier = Modifier.size(15.dp))
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("Mechanic: ${primaryJob.assignedTechnician} • ${primaryJob.stage.displayName}", fontSize = 12.sp)
                }
              }
            }
          } else if (bay.isOccupied) {
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
              modifier = Modifier.fillMaxWidth()
            ) {
              Column(modifier = Modifier.padding(10.dp)) {
                Text("Vehicle: ${bay.currentVehicleReg ?: "Walk-in"} (${bay.currentJobCardNumber ?: "N/A"})", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text("Mechanic: ${bay.assignedTechnicianName ?: "Master Tech"} • ${bay.statusNote}", fontSize = 12.sp, color = AutomotiveGray)
              }
            }
          } else {
            Text(bay.statusNote.ifBlank { "Ready for next vehicle inspection, alignment or quick service." }, fontSize = 12.sp, color = AutomotiveGray)
          }

          if (!isTechnician) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              if (isBayOccupied) {
                OutlinedButton(
                  onClick = { onUpdateBay(bay.id, false, null, null, null, "Cleaned & free for next allocation") },
                  shape = RoundedCornerShape(8.dp),
                  modifier = Modifier.weight(1f).height(40.dp)
                ) {
                  Text("Release Bay", fontSize = 12.sp, maxLines = 1, softWrap = false)
                }
              } else {
                Button(
                  onClick = { onUpdateBay(bay.id, true, "JC-MANUAL", "Walk-in Inspection", "Floor Mechanic", "Inspection started") },
                  colors = ButtonDefaults.buttonColors(containerColor = StatusBlue),
                  shape = RoundedCornerShape(8.dp),
                  modifier = Modifier.weight(1f).height(40.dp)
                ) {
                  Text("Allocate Walk-in", fontSize = 12.sp, maxLines = 1, softWrap = false)
                }
              }
            }
          }
        }
      }
    }
  }

  // Add / Edit Bay Dialogs
  if (showAddBayDialog) {
    BayEditorDialog(
      workshopId = workshopId,
      nextBayNumber = (bays.maxOfOrNull { it.bayNumber } ?: 0) + 1,
      employees = employees,
      onDismiss = { showAddBayDialog = false },
      onSave = {
        showAddBayDialog = false
        onAddBay(it)
      }
    )
  }

  selectedBayForEdit?.let { bay ->
    BayEditorDialog(
      workshopId = workshopId,
      existingBay = bay,
      nextBayNumber = bay.bayNumber,
      employees = employees,
      onDismiss = { selectedBayForEdit = null },
      onSave = { updated ->
        selectedBayForEdit = null
        onEditBay(updated)
      }
    )
  }

  selectedBayForView?.let { bay ->
    AlertDialog(
      onDismissRequest = { selectedBayForView = null },
      title = { Text("${bay.name} (Bay #${bay.bayNumber})", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text("Occupancy: ${if (bay.isOccupied) "Occupied" else "Available"}", fontWeight = FontWeight.Bold, color = if (bay.isOccupied) StatusOrange else StatusGreen)
          Text("Active Job Card: ${bay.currentJobCardNumber ?: "None"}", fontSize = 13.sp)
          Text("Vehicle Reg: ${bay.currentVehicleReg ?: "None"}", fontSize = 13.sp)
          Text("Assigned Technician: ${bay.assignedTechnicianName ?: "Unassigned"}", fontSize = 13.sp)
          Text("Status Note: ${bay.statusNote}", fontSize = 12.5.sp, color = AutomotiveGray)
        }
      },
      confirmButton = {
        if (!isTechnician) {
          Button(
            onClick = {
              selectedBayForView = null
              selectedBayForEdit = bay
            },
            colors = ButtonDefaults.buttonColors(containerColor = NandhiRed)
          ) { Text("Edit Bay") }
        }
      },
      dismissButton = {
        TextButton(onClick = { selectedBayForView = null }) { Text("Close") }
      }
    )
  }

  selectedBayForDelete?.let { bay ->
    AlertDialog(
      onDismissRequest = { selectedBayForDelete = null },
      title = { Text("Delete Service Bay?", fontWeight = FontWeight.Bold) },
      text = { Text("Remove '${bay.name}' (Bay #${bay.bayNumber}) from workshop floor configuration?") },
      confirmButton = {
        Button(
          onClick = {
            onDeleteBay(bay.id)
            selectedBayForDelete = null
          },
          colors = ButtonDefaults.buttonColors(containerColor = NandhiRed)
        ) { Text("Delete") }
      },
      dismissButton = {
        TextButton(onClick = { selectedBayForDelete = null }) { Text("Cancel") }
      }
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BayEditorDialog(
  workshopId: String,
  existingBay: WorkshopBay? = null,
  nextBayNumber: Int,
  employees: List<WorkshopEmployee>,
  onDismiss: () -> Unit,
  onSave: (WorkshopBay) -> Unit
) {
  var name by remember(existingBay) { mutableStateOf(existingBay?.name ?: "Bay $nextBayNumber (General Lift)") }
  var bayNumberStr by remember(existingBay) { mutableStateOf((existingBay?.bayNumber ?: nextBayNumber).toString()) }
  var isOccupied by remember(existingBay) { mutableStateOf(existingBay?.isOccupied ?: false) }
  var jcNo by remember(existingBay) { mutableStateOf(existingBay?.currentJobCardNumber ?: "") }
  var regNo by remember(existingBay) { mutableStateOf(existingBay?.currentVehicleReg ?: "") }
  var techName by remember(existingBay) { mutableStateOf(existingBay?.assignedTechnicianName ?: "") }
  var statusNote by remember(existingBay) { mutableStateOf(existingBay?.statusNote ?: "Ready for allocation") }
  var techDropdownExpanded by remember { mutableStateOf(false) }

  val availableTechnicians = remember(employees) {
    val activeStaff = employees.filter { it.isActive }
    val techRoles = setOf(
      EmployeeRole.TECHNICIAN,
      EmployeeRole.MASTER_TECHNICIAN,
      EmployeeRole.AC_ELECTRICAL_SPECIALIST,
      EmployeeRole.ALIGNMENT_TECHNICIAN,
      EmployeeRole.DETAILER_WASHER
    )
    val techsFirst = activeStaff.sortedBy { if (techRoles.contains(it.role)) 0 else 1 }
    techsFirst.ifEmpty { employees }
  }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false)
  ) {
    Card(
      shape = RoundedCornerShape(16.dp),
      modifier = Modifier
        .fillMaxWidth(0.92f)
        .imePadding()
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Text(if (existingBay != null) "Edit Service Bay" else "Add New Service Bay", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Bay Name *") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = bayNumberStr, onValueChange = { bayNumberStr = it.filter { ch -> ch.isDigit() } }, label = { Text("Bay Number *") }, modifier = Modifier.fillMaxWidth())

        // Technician Picker Dropdown pulled live from HRMS Staff Directory
        ExposedDropdownMenuBox(
          expanded = techDropdownExpanded,
          onExpandedChange = { techDropdownExpanded = !techDropdownExpanded },
          modifier = Modifier.fillMaxWidth()
        ) {
          OutlinedTextField(
            value = techName.ifBlank { "Unassigned" },
            onValueChange = {},
            readOnly = true,
            label = { Text("Assigned Technician (HRMS)") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = techDropdownExpanded) },
            colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors(),
            modifier = Modifier
              .menuAnchor()
              .fillMaxWidth()
              .testTag("bay_technician_dropdown")
          )
          ExposedDropdownMenu(
            expanded = techDropdownExpanded,
            onDismissRequest = { techDropdownExpanded = false }
          ) {
            DropdownMenuItem(
              text = { Text("Unassigned", fontSize = 13.sp, color = AutomotiveGray) },
              onClick = {
                techName = ""
                techDropdownExpanded = false
              }
            )
            availableTechnicians.forEach { emp ->
              DropdownMenuItem(
                text = {
                  Column {
                    Text(emp.name, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    Text(
                      "${emp.role.displayName} • ${emp.status.displayName}",
                      fontSize = 11.sp,
                      color = AutomotiveGray
                    )
                  }
                },
                onClick = {
                  techName = emp.name
                  techDropdownExpanded = false
                }
              )
            }
          }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
          Text("Mark Bay Occupied", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
          Switch(checked = isOccupied, onCheckedChange = { isOccupied = it })
        }
        if (isOccupied) {
          OutlinedTextField(value = jcNo, onValueChange = { jcNo = it }, label = { Text("Current Job Card #") }, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = regNo, onValueChange = { regNo = it }, label = { Text("Vehicle Registration #") }, modifier = Modifier.fillMaxWidth())
        }
        OutlinedTextField(value = statusNote, onValueChange = { statusNote = it }, label = { Text("Status Note") }, modifier = Modifier.fillMaxWidth())
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
          TextButton(onClick = onDismiss) { Text("Cancel") }
          Spacer(modifier = Modifier.width(8.dp))
          Button(
            onClick = {
              if (name.isNotBlank()) {
                onSave(
                  WorkshopBay(
                    id = existingBay?.id ?: "bay_${System.currentTimeMillis()}",
                    workshopId = existingBay?.workshopId ?: workshopId,
                    bayNumber = bayNumberStr.toIntOrNull() ?: nextBayNumber,
                    name = name.trim(),
                    isOccupied = isOccupied,
                    currentJobCardNumber = if (isOccupied) jcNo.trim().ifBlank { null } else null,
                    currentVehicleReg = if (isOccupied) regNo.trim().ifBlank { null } else null,
                    assignedTechnicianName = techName.trim().ifBlank { null },
                    statusNote = statusNote.trim().ifBlank { "Ready for allocation" }
                  )
                )
              }
            },
            colors = ButtonDefaults.buttonColors(containerColor = NandhiRed)
          ) {
            Text(if (existingBay != null) "Update Bay" else "Save Bay")
          }
        }
      }
    }
  }
}

// Digital job cards and work orders
@Composable
private fun JobCardsSubTab(
  jobCards: List<JobCard>,
  activeUnlinkedBookings: List<Booking>,
  employees: List<WorkshopEmployee>,
  bays: List<WorkshopBay>,
  inventory: List<SparePartInventoryItem>,
  viewModel: NandhiViewModel,
  isTechnician: Boolean,
  activeTechEmployeeId: String?,
  onAdvanceStage: (String, JobCardStage) -> Unit,
  onIssueSpares: (JobCard) -> Unit,
  onJobCardClick: (JobCard) -> Unit,
  onOpenBookingAsJobCard: (Booking) -> Unit,
  onUpdateJobCard: (JobCard) -> Unit,
  onDeleteJobCard: (String) -> Unit,
  onAddNew: () -> Unit
) {
  var viewMode by remember { mutableStateOf(if (isTechnician) 1 else 0) } // 0: Floor View, 1: Technician View
  LaunchedEffect(isTechnician) {
    viewMode = if (isTechnician) 1 else 0
  }

  val technicians = remember(employees) {
    employees.filter {
      it.role == EmployeeRole.TECHNICIAN ||
        it.role == EmployeeRole.MASTER_TECHNICIAN ||
        it.role == EmployeeRole.AC_ELECTRICAL_SPECIALIST ||
        it.role == EmployeeRole.ALIGNMENT_TECHNICIAN ||
        it.role == EmployeeRole.DETAILER_WASHER
    }.ifEmpty { employees }
  }
  var selectedTechId by remember(technicians, activeTechEmployeeId) {
    mutableStateOf(activeTechEmployeeId ?: technicians.firstOrNull()?.id ?: "")
  }
  LaunchedEffect(activeTechEmployeeId, isTechnician) {
    if (isTechnician && !activeTechEmployeeId.isNullOrBlank()) {
      selectedTechId = activeTechEmployeeId
    }
  }
  val activeTech = technicians.find { it.id == selectedTechId } ?: technicians.firstOrNull()

  var selectedJobCardForEdit by remember { mutableStateOf<JobCard?>(null) }
  var selectedJobCardForDelete by remember { mutableStateOf<JobCard?>(null) }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(14.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp)
  ) {
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
          Text(
            if (isTechnician) "My Assigned Job Cards" else "Digital Job Cards & Floor Control",
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
          Text(
            if (isTechnician) "Bay task actions, inspection notes & spare requisitions" else "Live garage operations, bay actions & invoicing",
            fontSize = 12.sp,
            color = AutomotiveGray,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
        if (!isTechnician) {
          Button(
            onClick = onAddNew,
            colors = ButtonDefaults.buttonColors(containerColor = NandhiRed),
            shape = RoundedCornerShape(8.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            modifier = Modifier.testTag("add_erp_job_card_btn")
          ) {
            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Create JC", fontSize = 12.sp, maxLines = 1, softWrap = false)
          }
        }
      }
    }

    // View Mode Toggle (only shown when NOT already locked in Technician RBAC persona)
    if (!isTechnician) {
      item {
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          FilterChip(
            selected = viewMode == 0,
            onClick = { viewMode = 0 },
            label = { Text("Floor View (${jobCards.size})", fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1, softWrap = false) },
            leadingIcon = { Icon(Icons.Default.Dashboard, contentDescription = null, modifier = Modifier.size(14.dp)) },
            modifier = Modifier.testTag("view_mode_floor")
          )
          FilterChip(
            selected = viewMode == 1,
            onClick = { viewMode = 1 },
            label = { Text("Technician View", fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1, softWrap = false) },
            leadingIcon = { Icon(Icons.Default.Engineering, contentDescription = null, modifier = Modifier.size(14.dp)) },
            modifier = Modifier.testTag("view_mode_technician")
          )
        }
      }
    }

    // Technician Selector when in Floor's Tech Preview mode
    if (viewMode == 1 && !isTechnician) {
      item {
        Card(
          shape = RoundedCornerShape(12.dp),
          colors = CardDefaults.cardColors(containerColor = StatusBlueBg.copy(alpha = 0.5f))
        ) {
          Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Select Technician:", fontWeight = FontWeight.Bold, fontSize = 12.5.sp, color = StatusBlue)
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
              technicians.forEach { tech ->
                FilterChip(
                  selected = tech.id == selectedTechId,
                  onClick = { selectedTechId = tech.id },
                  label = { Text(tech.name, fontSize = 11.5.sp, maxLines = 1, softWrap = false) }
                )
              }
            }
          }
        }
      }
    }

    val displayedJobCards = if (viewMode == 0 || isTechnician) {
      jobCards
    } else {
      jobCards.filter { jc ->
        jc.technicianId == selectedTechId ||
          (activeTech != null && jc.assignedTechnician.equals(activeTech.name, ignoreCase = true))
      }
    }

    if (displayedJobCards.isEmpty() && activeUnlinkedBookings.isEmpty()) {
      item {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
          modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)
        ) {
          Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
          ) {
            Icon(Icons.Default.AssignmentLate, contentDescription = null, tint = AutomotiveGray, modifier = Modifier.size(36.dp))
            Spacer(modifier = Modifier.height(8.dp))
            Text(
              text = if (viewMode == 1) "No jobs currently assigned to ${activeTech?.name ?: "this technician"}." else "No job cards available.",
              color = AutomotiveGray,
              fontSize = 13.sp
            )
          }
        }
      }
    }

    if (viewMode == 0 && activeUnlinkedBookings.isNotEmpty()) {
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Default.EventAvailable, contentDescription = null, tint = StatusBlue, modifier = Modifier.size(16.dp))
            Text(
              "Active Workshop Jobs (${activeUnlinkedBookings.size})",
              fontWeight = FontWeight.ExtraBold,
              fontSize = 13.5.sp,
              color = StatusBlue
            )
          }
          Text("Synced from Jobs tab", fontSize = 11.sp, color = AutomotiveGray)
        }
      }

      items(activeUnlinkedBookings, key = { "active_booking_${it.id}" }) { b ->
        Card(
          shape = RoundedCornerShape(14.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
          modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpenBookingAsJobCard(b) }
            .testTag("erp_active_booking_${b.id}")
        ) {
          Column(modifier = Modifier.padding(14.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(b.bookingNumber, fontWeight = FontWeight.ExtraBold, fontSize = 14.5.sp)
                Surface(shape = RoundedCornerShape(6.dp), color = StatusBlueBg) {
                  Text(
                    text = "WORKSHOP JOB",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = StatusBlue,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                  )
                }
              }
              Surface(shape = RoundedCornerShape(6.dp), color = StatusOrangeBg) {
                Text(
                  text = b.status.display,
                  fontSize = 11.sp,
                  fontWeight = FontWeight.Bold,
                  color = StatusOrange,
                  modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                )
              }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text("${b.customerName} • ${b.customerPhone}", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
            Text("Vehicle: ${b.vehicle.make} ${b.vehicle.model} • ${b.vehicle.regNumber}", fontSize = 12.sp, color = AutomotiveGray)
            Text("Services: ${b.services.joinToString { it.name }.ifBlank { "General Service" }}", fontSize = 12.sp, color = AutomotiveGray)
            Spacer(modifier = Modifier.height(8.dp))
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Column {
                Text("Slot: ${b.scheduledDate} • ${b.scheduledTimeSlot}", fontSize = 11.sp, color = AutomotiveGray)
                Text("Est: ₹${b.totalAmount}", fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = StatusBlue)
              }
              Button(
                onClick = { onOpenBookingAsJobCard(b) },
                colors = ButtonDefaults.buttonColors(containerColor = NandhiRed),
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier.testTag("open_booking_as_jc_${b.id}")
              ) {
                Icon(Icons.Default.Assignment, contentDescription = null, modifier = Modifier.size(14.dp), tint = Color.White)
                Spacer(modifier = Modifier.width(4.dp))
                Text("Open Live Job Card", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, softWrap = false)
              }
            }
          }
        }
      }
    }

    items(displayedJobCards) { jc ->
      Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
          .fillMaxWidth()
          .clickable { onJobCardClick(jc) }
          .testTag("job_card_${jc.id}")
      ) {
        Column(modifier = Modifier.padding(14.dp)) {
          // Card Header: Number, Customer Info & View / Edit / Delete Icons
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(jc.jobCardNumber, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                  Text(
                    text = jc.source.displayName,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = AutomotiveGray,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                  )
                }
              }
              Text("${jc.customerName} • ${jc.customerPhone}", fontSize = 12.sp, color = AutomotiveGray, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
              IconButton(
                onClick = { onJobCardClick(jc) },
                modifier = Modifier.size(32.dp).testTag("view_jc_btn_${jc.id}")
              ) {
                Icon(Icons.Default.Visibility, contentDescription = "View Job Card", tint = StatusBlue, modifier = Modifier.size(17.dp))
              }
              if (!isTechnician) {
                IconButton(
                  onClick = { selectedJobCardForEdit = jc },
                  modifier = Modifier.size(32.dp).testTag("edit_jc_btn_${jc.id}")
                ) {
                  Icon(Icons.Default.Edit, contentDescription = "Edit Job Card", tint = Color(0xFFD97706), modifier = Modifier.size(17.dp))
                }
                IconButton(
                  onClick = { selectedJobCardForDelete = jc },
                  modifier = Modifier.size(32.dp).testTag("delete_jc_btn_${jc.id}")
                ) {
                  Icon(Icons.Default.DeleteOutline, contentDescription = "Delete Job Card", tint = NandhiRed, modifier = Modifier.size(17.dp))
                }
              }
            }
          }

          Spacer(modifier = Modifier.height(6.dp))

          // Three Status Badges
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            Surface(
              shape = RoundedCornerShape(6.dp),
              color = when (jc.stage) {
                JobCardStage.CLOSED, JobCardStage.DELIVERED -> StatusGreenBg
                JobCardStage.CANCELLED, JobCardStage.REJECTED -> Color(0xFFFEE2E2)
                JobCardStage.QUALITY_CHECK, JobCardStage.READY_FOR_DELIVERY -> Color(0xFFEDE9FE)
                else -> StatusBlueBg
              }
            ) {
              Text(
                text = "Stage: ${jc.stage.displayName}",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
                color = when (jc.stage) {
                  JobCardStage.CLOSED, JobCardStage.DELIVERED -> StatusGreen
                  JobCardStage.CANCELLED, JobCardStage.REJECTED -> NandhiRed
                  else -> StatusBlue
                },
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
              )
            }

            Surface(
              shape = RoundedCornerShape(6.dp),
              color = when (jc.approvalStatus) {
                JobCardApprovalStatus.APPROVED -> StatusGreenBg
                JobCardApprovalStatus.REJECTED -> Color(0xFFFEE2E2)
                JobCardApprovalStatus.PENDING_CUSTOMER -> StatusOrangeBg
                JobCardApprovalStatus.DRAFT -> Color(0xFFF3F4F6)
              }
            ) {
              Text(
                text = "Approval: ${jc.approvalStatus.displayName}",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
                color = when (jc.approvalStatus) {
                  JobCardApprovalStatus.APPROVED -> StatusGreen
                  JobCardApprovalStatus.REJECTED -> NandhiRed
                  JobCardApprovalStatus.PENDING_CUSTOMER -> StatusOrange
                  JobCardApprovalStatus.DRAFT -> AutomotiveGray
                },
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
              )
            }

            Surface(
              shape = RoundedCornerShape(6.dp),
              color = when (jc.paymentStatus) {
                JobCardPaymentStatus.PAID -> StatusGreenBg
                JobCardPaymentStatus.PARTIAL -> StatusOrangeBg
                JobCardPaymentStatus.PENDING -> Color(0xFFFEE2E2)
                JobCardPaymentStatus.REFUNDED -> Color(0xFFF3F4F6)
              }
            ) {
              Text(
                text = "Billing: ${jc.paymentStatus.displayName}",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
                color = when (jc.paymentStatus) {
                  JobCardPaymentStatus.PAID -> StatusGreen
                  JobCardPaymentStatus.PARTIAL -> StatusOrange
                  JobCardPaymentStatus.PENDING -> NandhiRed
                  JobCardPaymentStatus.REFUNDED -> AutomotiveGray
                },
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
              )
            }
          }

          Spacer(modifier = Modifier.height(8.dp))
          Text("Vehicle: ${jc.vehicleMakeModel} • ${jc.vehicleRegNumber}", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
          Text("Bay: ${jc.assignedBay} | Technician: ${jc.assignedTechnician}", fontSize = 12.sp, color = AutomotiveGray)
          Text("Complaints: ${jc.customerComplaints}", fontSize = 12.sp, color = AutomotiveGray)

          if (jc.partsUsed.isNotEmpty()) {
            Spacer(modifier = Modifier.height(6.dp))
            Surface(
              shape = RoundedCornerShape(8.dp),
              color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
              modifier = Modifier.fillMaxWidth()
            ) {
              Column(modifier = Modifier.padding(8.dp)) {
                Text("Spares Consumed (${jc.partsUsed.size} parts):", fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
                jc.partsUsed.take(3).forEach { p ->
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                  ) {
                    Text("• ${p.partName} (x${p.quantity})", fontSize = 11.5.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("₹${p.totalPrice}", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                  }
                }
                if (jc.partsUsed.size > 3) {
                  Text("+ ${jc.partsUsed.size - 3} more parts", fontSize = 10.5.sp, color = AutomotiveGray)
                }
              }
            }
          }

          if (jc.technicianObservations.isNotBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Surface(
              shape = RoundedCornerShape(8.dp),
              color = StatusBlueBg.copy(alpha = 0.4f),
              modifier = Modifier.fillMaxWidth()
            ) {
              Row(modifier = Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.RemoveRedEye, contentDescription = null, tint = StatusBlue, modifier = Modifier.size(13.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Observation: ${jc.technicianObservations}", fontSize = 11.5.sp, color = StatusBlue)
              }
            }
          }

          Spacer(modifier = Modifier.height(8.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Column {
              Text("Total Value", fontSize = 11.sp, color = AutomotiveGray)
              Text("₹${jc.calculatedTotalCost.takeIf { it > 0 } ?: jc.totalEstimatedCost}", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = StatusGreen)
            }
            Text("Est. Delivery: ${jc.estimatedDeliveryTime}", fontSize = 11.5.sp, color = AutomotiveGray)
          }

          Spacer(modifier = Modifier.height(10.dp))

          if (viewMode == 0 && !isTechnician) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              OutlinedButton(
                onClick = { onIssueSpares(jc) },
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                modifier = Modifier.weight(1f).height(40.dp)
              ) {
                Icon(Icons.Default.AddShoppingCart, contentDescription = null, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Issue Spares", fontSize = 11.5.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
              }

              val nextStage = when (jc.stage) {
                JobCardStage.DRAFT -> JobCardStage.CHECK_IN
                JobCardStage.CHECK_IN -> JobCardStage.INSPECTION
                JobCardStage.INSPECTION -> JobCardStage.ESTIMATE_PREPARED
                JobCardStage.ESTIMATE_PREPARED -> JobCardStage.AWAITING_CUSTOMER_APPROVAL
                JobCardStage.AWAITING_CUSTOMER_APPROVAL -> JobCardStage.APPROVED
                JobCardStage.APPROVED, JobCardStage.APPROVED_ESTIMATE -> JobCardStage.IN_PROGRESS
                JobCardStage.IN_PROGRESS, JobCardStage.SPARES_FITTED -> JobCardStage.QUALITY_CHECK
                JobCardStage.QUALITY_CHECK -> JobCardStage.READY_FOR_DELIVERY
                JobCardStage.READY_FOR_DELIVERY -> JobCardStage.DELIVERED
                JobCardStage.DELIVERED -> JobCardStage.CLOSED
                JobCardStage.CLOSED, JobCardStage.CANCELLED, JobCardStage.REJECTED -> null
              }

              if (nextStage != null) {
                Button(
                  onClick = { onAdvanceStage(jc.id, nextStage) },
                  colors = ButtonDefaults.buttonColors(containerColor = NandhiRed),
                  shape = RoundedCornerShape(8.dp),
                  contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                  modifier = Modifier.weight(1f).height(40.dp)
                ) {
                  Text("→ ${nextStage.displayName}", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
              }
            }
          } else {
            // Technician Mode Actions (Even, aligned 2x2 grid)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              var showObsInput by remember { mutableStateOf(false) }
              var obsText by remember { mutableStateOf(jc.technicianObservations) }

              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
              ) {
                if (jc.stage.stepOrder < JobCardStage.IN_PROGRESS.stepOrder) {
                  Button(
                    onClick = { onAdvanceStage(jc.id, JobCardStage.IN_PROGRESS) },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusGreen),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier.weight(1f).height(40.dp).testTag("tech_start_work_${jc.id}")
                  ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Start Work", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                  }
                } else {
                  OutlinedButton(
                    onClick = { onAdvanceStage(jc.id, JobCardStage.INSPECTION) },
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier.weight(1f).height(40.dp)
                  ) {
                    Icon(Icons.Default.Pause, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Pause Work", fontSize = 11.5.sp, maxLines = 1, softWrap = false)
                  }
                }

                Button(
                  onClick = {
                    viewModel.submitJobCardForQualityCheck(jc.id, activeTech?.name ?: "Technician")
                  },
                  colors = ButtonDefaults.buttonColors(containerColor = NandhiRed),
                  shape = RoundedCornerShape(8.dp),
                  contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                  modifier = Modifier.weight(1f).height(40.dp).testTag("tech_submit_qc_${jc.id}")
                ) {
                  Icon(Icons.Default.Verified, contentDescription = null, modifier = Modifier.size(14.dp))
                  Spacer(modifier = Modifier.width(4.dp))
                  Text("Submit QC", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                }
              }

              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
              ) {
                OutlinedButton(
                  onClick = { showObsInput = !showObsInput },
                  shape = RoundedCornerShape(8.dp),
                  contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                  modifier = Modifier.weight(1f).height(40.dp).testTag("tech_observations_btn")
                ) {
                  Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(13.dp))
                  Spacer(modifier = Modifier.width(4.dp))
                  Text("Observations", fontSize = 11.5.sp, maxLines = 1, softWrap = false)
                }

                OutlinedButton(
                  onClick = { onIssueSpares(jc) },
                  shape = RoundedCornerShape(8.dp),
                  contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                  modifier = Modifier.weight(1f).height(40.dp).testTag("tech_request_spares_btn")
                ) {
                  Icon(Icons.Default.AddShoppingCart, contentDescription = null, modifier = Modifier.size(13.dp))
                  Spacer(modifier = Modifier.width(4.dp))
                  Text("Request Parts", fontSize = 11.5.sp, maxLines = 1, softWrap = false)
                }
              }

              if (showObsInput) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  OutlinedTextField(
                    value = obsText,
                    onValueChange = { obsText = it },
                    placeholder = { Text("Enter bay observations & findings...") },
                    modifier = Modifier.weight(1f),
                    singleLine = true
                  )
                  Button(
                    onClick = {
                      viewModel.updateJobCardObservations(jc.id, obsText.trim())
                      showObsInput = false
                    },
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = StatusBlue)
                  ) {
                    Text("Save", fontSize = 11.sp)
                  }
                }
              }
            }
          }
        }
      }
    }
  }

  selectedJobCardForEdit?.let { jc ->
    EditJobCardDialog(
      jobCard = jc,
      bays = bays,
      employees = employees,
      onDismiss = { selectedJobCardForEdit = null },
      onSave = { updated ->
        selectedJobCardForEdit = null
        onUpdateJobCard(updated)
      }
    )
  }

  selectedJobCardForDelete?.let { jc ->
    AlertDialog(
      onDismissRequest = { selectedJobCardForDelete = null },
      title = { Text("Delete Job Card?", fontWeight = FontWeight.Bold) },
      text = { Text("Are you sure you want to delete ${jc.jobCardNumber} for ${jc.customerName} (${jc.vehicleRegNumber})?") },
      confirmButton = {
        Button(
          onClick = {
            onDeleteJobCard(jc.id)
            selectedJobCardForDelete = null
          },
          colors = ButtonDefaults.buttonColors(containerColor = NandhiRed)
        ) { Text("Delete") }
      },
      dismissButton = {
        TextButton(onClick = { selectedJobCardForDelete = null }) { Text("Cancel") }
      }
    )
  }
}

@Composable
private fun EditJobCardDialog(
  jobCard: JobCard,
  bays: List<WorkshopBay>,
  employees: List<WorkshopEmployee>,
  onDismiss: () -> Unit,
  onSave: (JobCard) -> Unit
) {
  var customerName by remember(jobCard) { mutableStateOf(jobCard.customerName) }
  var customerPhone by remember(jobCard) { mutableStateOf(jobCard.customerPhone) }
  var vehicleReg by remember(jobCard) { mutableStateOf(jobCard.vehicleRegNumber) }
  var vehicleModel by remember(jobCard) { mutableStateOf(jobCard.vehicleMakeModel) }
  var odometerStr by remember(jobCard) { mutableStateOf(jobCard.odometerKm.toString()) }
  var assignedBay by remember(jobCard) { mutableStateOf(jobCard.assignedBay) }
  var assignedTech by remember(jobCard) { mutableStateOf(jobCard.assignedTechnician) }
  var complaints by remember(jobCard) { mutableStateOf(jobCard.customerComplaints) }
  var deliveryTime by remember(jobCard) { mutableStateOf(jobCard.estimatedDeliveryTime) }
  var estimatedCostStr by remember(jobCard) { mutableStateOf(jobCard.totalEstimatedCost.toString()) }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false)
  ) {
    Card(
      shape = RoundedCornerShape(16.dp),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
      modifier = Modifier
        .fillMaxWidth(0.92f)
        .imePadding()
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        Text("Edit ${jobCard.jobCardNumber}", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        OutlinedTextField(value = customerName, onValueChange = { customerName = it }, label = { Text("Customer Name") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = customerPhone, onValueChange = { customerPhone = it }, label = { Text("Customer Phone") }, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(value = vehicleReg, onValueChange = { vehicleReg = it }, label = { Text("Reg No") }, modifier = Modifier.weight(1f))
          OutlinedTextField(value = odometerStr, onValueChange = { odometerStr = it.filter { ch -> ch.isDigit() } }, label = { Text("Odo KM") }, modifier = Modifier.weight(0.8f))
        }
        OutlinedTextField(value = vehicleModel, onValueChange = { vehicleModel = it }, label = { Text("Vehicle Make & Model") }, modifier = Modifier.fillMaxWidth())

        Text("Bay Allocation:", fontSize = 11.sp, color = AutomotiveGray)
        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          bays.forEach { b ->
            FilterChip(
              selected = assignedBay.equals(b.name, ignoreCase = true),
              onClick = { assignedBay = b.name },
              label = { Text(b.name, fontSize = 10.5.sp) }
            )
          }
        }

        Text("Technician:", fontSize = 11.sp, color = AutomotiveGray)
        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          employees.filter {
            it.role == EmployeeRole.TECHNICIAN || it.role == EmployeeRole.MASTER_TECHNICIAN ||
              it.role == EmployeeRole.AC_ELECTRICAL_SPECIALIST || it.role == EmployeeRole.ALIGNMENT_TECHNICIAN
          }.forEach { emp ->
            FilterChip(
              selected = assignedTech.equals(emp.name, ignoreCase = true),
              onClick = { assignedTech = emp.name },
              label = { Text(emp.name, fontSize = 10.5.sp) }
            )
          }
        }

        OutlinedTextField(value = complaints, onValueChange = { complaints = it }, label = { Text("Customer Complaints / Scope") }, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(value = deliveryTime, onValueChange = { deliveryTime = it }, label = { Text("Est. Delivery") }, modifier = Modifier.weight(1f))
          OutlinedTextField(value = estimatedCostStr, onValueChange = { estimatedCostStr = it.filter { ch -> ch.isDigit() } }, label = { Text("Est. ₹") }, modifier = Modifier.weight(0.8f))
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
          TextButton(onClick = onDismiss) { Text("Cancel") }
          Spacer(modifier = Modifier.width(8.dp))
          Button(
            onClick = {
              val matchingBay = bays.find { it.name.equals(assignedBay, ignoreCase = true) }
              val matchingTech = employees.find { it.name.equals(assignedTech, ignoreCase = true) }
              onSave(
                jobCard.copy(
                  customerName = customerName.trim(),
                  customerPhone = customerPhone.trim(),
                  vehicleRegNumber = vehicleReg.trim(),
                  vehicleMakeModel = vehicleModel.trim(),
                  odometerKm = odometerStr.toIntOrNull() ?: jobCard.odometerKm,
                  assignedBay = assignedBay.trim(),
                  bayId = matchingBay?.id ?: jobCard.bayId,
                  assignedTechnician = assignedTech.trim(),
                  technicianId = matchingTech?.id ?: jobCard.technicianId,
                  customerComplaints = complaints.trim(),
                  estimatedDeliveryTime = deliveryTime.trim(),
                  totalEstimatedCost = estimatedCostStr.toIntOrNull() ?: jobCard.totalEstimatedCost
                )
              )
            },
            colors = ButtonDefaults.buttonColors(containerColor = NandhiRed)
          ) { Text("Save Changes") }
        }
      }
    }
  }
}

@Composable
private fun IssueSparesDialog(
  jobCard: JobCard,
  inventory: List<SparePartInventoryItem>,
  onDismiss: () -> Unit,
  onIssuePart: (JobCardPartItem) -> Unit
) {
  var selectedPart by remember { mutableStateOf(inventory.firstOrNull()) }
  var quantity by remember { mutableStateOf("1") }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false)
  ) {
    Card(
      shape = RoundedCornerShape(16.dp),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
      modifier = Modifier
        .fillMaxWidth(0.92f)
        .imePadding()
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        Text("Issue Spare Part to ${jobCard.jobCardNumber}", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        Text("Select parts from live inventory. Stock will automatically decrease in realtime.", fontSize = 12.sp, color = AutomotiveGray)

        Text("Select Part:", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
        inventory.forEach { part ->
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(8.dp))
              .background(if (selectedPart?.id == part.id) NandhiRedSoft else Color.Transparent)
              .clickable { selectedPart = part }
              .padding(8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(part.name, fontSize = 13.sp, fontWeight = FontWeight.Medium)
              Text("In Stock: ${part.stockQuantity} | ₹${part.sellingPrice}", fontSize = 11.5.sp, color = AutomotiveGray)
            }
            if (selectedPart?.id == part.id) {
              Icon(Icons.Default.Check, contentDescription = null, tint = NandhiRed, modifier = Modifier.size(16.dp))
            }
          }
        }

        OutlinedTextField(
          value = quantity,
          onValueChange = { quantity = it },
          label = { Text("Quantity to Issue") },
          modifier = Modifier.fillMaxWidth()
        )

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
          TextButton(onClick = onDismiss) { Text("Cancel") }
          Spacer(modifier = Modifier.width(8.dp))
          Button(
            onClick = {
              val part = selectedPart
              val qtyInt = quantity.toIntOrNull() ?: 1
              if (part != null && qtyInt > 0) {
                val partItem = JobCardPartItem(
                  partId = part.id,
                  partName = part.name,
                  quantity = qtyInt,
                  unitPrice = part.sellingPrice
                )
                onIssuePart(partItem)
              }
            },
            colors = ButtonDefaults.buttonColors(containerColor = StatusGreen)
          ) {
            Text("Issue & Deduct Stock")
          }
        }
      }
    }
  }
}

@Composable
private fun ErpKpiCard(
  title: String,
  value: String,
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  color: Color,
  modifier: Modifier = Modifier
) {
  Card(
    shape = RoundedCornerShape(12.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    modifier = modifier.heightIn(min = 72.dp)
  ) {
    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.SpaceBetween) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text(
          text = title,
          fontSize = 10.sp,
          fontWeight = FontWeight.SemiBold,
          color = AutomotiveGray,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(15.dp))
      }
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = value,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 14.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )
    }
  }
}
