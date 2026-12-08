package com.example.ui.screens.partner

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.platform.LocalContext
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
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun formatIndianRupees(amount: Int): String {
  val format = NumberFormat.getCurrencyInstance(Locale("en", "IN"))
  format.maximumFractionDigits = 0
  return format.format(amount)
}

@Composable
fun PartnerCrmSection(
  viewModel: NandhiViewModel,
  modifier: Modifier = Modifier
) {
  val context = LocalContext.current
  val customers by viewModel.workshopCustomers.collectAsState()
  val reminderLeads by viewModel.serviceReminderLeads.collectAsState()
  val inquiries by viewModel.customerInquiries.collectAsState()
  val feedbacks by viewModel.customerFeedbacks.collectAsState()
  val employees by viewModel.workshopEmployees.collectAsState()
  val bookings by viewModel.bookings.collectAsState()
  val partnerWorkshopId by viewModel.partnerWorkshopId.collectAsState()
  val currentRole by viewModel.currentRole.collectAsState()

  // Auto-generate service reminders on initial load
  LaunchedEffect(partnerWorkshopId) {
    viewModel.autoGenerateServiceReminders(partnerWorkshopId)
  }

  var crmSubTab by remember { mutableStateOf(0) } // 0: Reminders, 1: Customers, 2: Inquiries, 3: Feedback
  var searchQuery by remember { mutableStateOf("") }
  var customerFilter by remember { mutableStateOf("ALL") } // ALL, PLATINUM, GOLD, FLEET, INDIVIDUAL, OUTSTANDING, DUE_SERVICE

  // Selected customer for 360° Profile
  var selected360Customer by remember { mutableStateOf<WorkshopCustomer?>(null) }

  // Dialog triggers (Add / Edit / Delete / View)
  var showAddCustomerDialog by remember { mutableStateOf(false) }
  var customerToEdit by remember { mutableStateOf<WorkshopCustomer?>(null) }
  var customerToDelete by remember { mutableStateOf<WorkshopCustomer?>(null) }

  var showAddReminderDialog by remember { mutableStateOf(false) }
  var reminderToView by remember { mutableStateOf<ServiceReminderLead?>(null) }
  var reminderToEdit by remember { mutableStateOf<ServiceReminderLead?>(null) }
  var reminderToDelete by remember { mutableStateOf<ServiceReminderLead?>(null) }

  var showAddInquiryDialog by remember { mutableStateOf(false) }
  var inquiryToView by remember { mutableStateOf<CustomerInquiryLead?>(null) }
  var inquiryToEdit by remember { mutableStateOf<CustomerInquiryLead?>(null) }
  var inquiryToDelete by remember { mutableStateOf<CustomerInquiryLead?>(null) }

  // Pre-calculate outstanding balances map: customerId/phone -> balance
  val customerOutstandingBalances = remember(customers, bookings) {
    customers.associate { c ->
      val balance = bookings
        .filter { (it.customerId == c.id || it.customerPhone == c.phone) && it.invoice != null && !it.invoice.isPaid }
        .sumOf { it.invoice?.grandTotal ?: 0 }
      c.id to balance
    }
  }

  // CRM Pro Analytics
  val activePipelineValue = remember(inquiries) {
    inquiries.filter { it.stage != LeadStage.LOST }.sumOf { it.estimatedQuote }
  }
  val conversionRate = remember(inquiries) {
    if (inquiries.isEmpty()) 0
    else (inquiries.count { it.stage == LeadStage.CONVERTED || it.stage == LeadStage.CONVERTED_JOB_CARD || it.stage == LeadStage.BOOKING_CREATED } * 100) / inquiries.size
  }
  val repeatRetentionRate = remember(customers) {
    if (customers.isEmpty()) 0 else (customers.count { it.totalVisits > 1 } * 100) / customers.size
  }

  Column(modifier = modifier.fillMaxSize()) {
    // CRM PRO Banner
    Surface(
      shape = RoundedCornerShape(14.dp),
      color = AutomotiveBlack,
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 6.dp)
        .testTag("crm_pro_banner")
    ) {
      Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Icon(Icons.Default.WorkspacePremium, contentDescription = null, tint = Color(0xFFFBBF24), modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              "CRM PRO SUITE",
              fontWeight = FontWeight.ExtraBold,
              fontSize = 13.sp,
              color = Color.White,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.width(6.dp))
            Surface(shape = RoundedCornerShape(4.dp), color = Color(0xFFFBBF24).copy(alpha = 0.2f)) {
              Text(
                "PRO",
                fontSize = 9.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color(0xFFFBBF24),
                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
              )
            }
          }
          OutlinedButton(
            onClick = {
              val csv = buildString {
                appendLine("CustomerID,Name,Phone,Tier,Type,TotalVisits,LifetimeSpend,NextDueService")
                customers.forEach { c ->
                  appendLine("${c.customerId},\"${c.name}\",${c.phone},${c.loyaltyTier.name},${c.customerType.name},${c.totalVisits},${c.totalSpend},\"${c.nextDueService}\"")
                }
              }
              val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
              cm.setPrimaryClip(ClipData.newPlainText("Nandhi CRM Customers CSV", csv))
              Toast.makeText(context, "CRM Pro CSV (${customers.size} customers) copied to clipboard", Toast.LENGTH_SHORT).show()
            },
            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
            border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.3f)),
            shape = RoundedCornerShape(8.dp),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
            modifier = Modifier.height(30.dp).testTag("crm_export_csv_btn")
          ) {
            Icon(Icons.Default.Download, contentDescription = "Export CSV", modifier = Modifier.size(13.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Export CSV", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
          }
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          ProMetricPill("Pipeline", formatIndianRupees(activePipelineValue), Color(0xFF34D399), Modifier.weight(1f))
          ProMetricPill("Conversion", "$conversionRate%", Color(0xFF60A5FA), Modifier.weight(1f))
          ProMetricPill("Retention", "$repeatRetentionRate%", Color(0xFFFBBF24), Modifier.weight(1f))
        }
      }
    }

    // CRM KPI Summary Row
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 4.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      CrmKpiCard(
        title = "Customers",
        value = "${customers.size}",
        icon = Icons.Default.People,
        color = StatusBlue,
        modifier = Modifier.weight(1f)
      )
      CrmKpiCard(
        title = "Reminders",
        value = "${reminderLeads.count { it.status == ReminderLeadStatus.DUE || it.status == ReminderLeadStatus.DUE_SOON || it.status == ReminderLeadStatus.OVERDUE }}",
        icon = Icons.Default.Alarm,
        color = StatusOrange,
        modifier = Modifier.weight(1f)
      )
      CrmKpiCard(
        title = "Leads",
        value = "${inquiries.count { it.stage != LeadStage.CONVERTED && it.stage != LeadStage.CONVERTED_JOB_CARD && it.stage != LeadStage.LOST }}",
        icon = Icons.Default.TrendingUp,
        color = StatusGreen,
        modifier = Modifier.weight(1f)
      )
      val avgRating = if (feedbacks.isNotEmpty()) "%.1f ★".format(feedbacks.map { it.rating }.average()) else "4.9 ★"
      CrmKpiCard(
        title = "Avg NPS",
        value = avgRating,
        icon = Icons.Default.Star,
        color = Color(0xFFD97706),
        modifier = Modifier.weight(1f)
      )
    }

    // Secondary Tabs (Reminders, Customers, Leads, NPS)
    ScrollableTabRow(
      selectedTabIndex = crmSubTab,
      edgePadding = 16.dp,
      containerColor = MaterialTheme.colorScheme.surface,
      contentColor = NandhiRed,
      modifier = Modifier.fillMaxWidth()
    ) {
      Tab(
        selected = crmSubTab == 0,
        onClick = { crmSubTab = 0 },
        text = { Text("Service Reminders (${reminderLeads.size})", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
      )
      Tab(
        selected = crmSubTab == 1,
        onClick = { crmSubTab = 1 },
        text = { Text("Customers (${customers.size})", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
      )
      Tab(
        selected = crmSubTab == 2,
        onClick = { crmSubTab = 2 },
        text = { Text("Leads Pipeline (${inquiries.size})", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
      )
      Tab(
        selected = crmSubTab == 3,
        onClick = { crmSubTab = 3 },
        text = { Text("Feedback & NPS (${feedbacks.size})", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
      )
    }

    // Content based on sub-tab
    when (crmSubTab) {
      0 -> ReminderLeadsSubTab(
        reminderLeads = reminderLeads,
        customers = customers,
        onUpdateStatus = { id, status, notes -> viewModel.updateReminderLeadStatus(id, status, notes) },
        onViewLead = { reminderToView = it },
        onEditLead = { reminderToEdit = it },
        onDeleteLead = { reminderToDelete = it },
        onAddNew = { showAddReminderDialog = true },
        onAutoGenerate = { viewModel.autoGenerateServiceReminders(partnerWorkshopId) }
      )
      1 -> CustomersDirectorySubTab(
        customers = customers,
        searchQuery = searchQuery,
        filter = customerFilter,
        outstandingMap = customerOutstandingBalances,
        onSearchChange = { searchQuery = it },
        onFilterChange = { customerFilter = it },
        onCustomerClick = { selected360Customer = it },
        onEditCustomer = { customerToEdit = it },
        onDeleteCustomer = { customerToDelete = it },
        onAddNew = { showAddCustomerDialog = true }
      )
      2 -> InquiriesPipelineSubTab(
        inquiries = inquiries,
        employees = employees,
        workshopId = partnerWorkshopId,
        onUpdateStage = { id, stage -> viewModel.updateInquiryStage(id, stage) },
        onConvertToJobCard = { inqId -> viewModel.convertInquiryToBookingOrJobCard(inqId, partnerWorkshopId, true) },
        onViewInquiry = { inquiryToView = it },
        onEditInquiry = { inquiryToEdit = it },
        onDeleteInquiry = { inquiryToDelete = it },
        onAddNew = { showAddInquiryDialog = true }
      )
      3 -> FeedbackSubTab(
        feedbacks = feedbacks,
        employees = employees,
        onReplyFeedback = { id, reply -> viewModel.replyToCustomerFeedback(id, reply) }
      )
    }
  }

  // 360° Profile Dialog
  if (selected360Customer != null) {
    Customer360ProfileDialog(
      customer = selected360Customer!!,
      viewModel = viewModel,
      onDismiss = { selected360Customer = null },
      onEditCustomer = { updated -> selected360Customer = updated }
    )
  }

  // Add Customer Dialog (with duplicate detection & merge offer)
  if (showAddCustomerDialog) {
    AddCustomerWithDuplicateDetectionDialog(
      workshopId = partnerWorkshopId.ifBlank { "ws_1" },
      existingCustomers = customers,
      currentRole = currentRole,
      onDismiss = { showAddCustomerDialog = false },
      onSave = { newCust ->
        viewModel.addWorkshopCustomer(newCust)
        showAddCustomerDialog = false
      },
      onOpenExisting = { existing ->
        showAddCustomerDialog = false
        selected360Customer = existing
      },
      onMerge = { duplicate, existing ->
        showAddCustomerDialog = false
        viewModel.mergeCustomers(duplicate.id, existing.id)
        selected360Customer = existing
      }
    )
  }

  if (customerToEdit != null) {
    EditCustomerDialog(
      customer = customerToEdit!!,
      onDismiss = { customerToEdit = null },
      onSave = { updated ->
        viewModel.updateWorkshopCustomer(updated)
        customerToEdit = null
      }
    )
  }

  if (customerToDelete != null) {
    AlertDialog(
      onDismissRequest = { customerToDelete = null },
      title = { Text("Delete Customer?", fontWeight = FontWeight.Bold) },
      text = { Text("Remove ${customerToDelete!!.name} (${customerToDelete!!.phone}) from CRM directory?") },
      confirmButton = {
        Button(
          onClick = {
            viewModel.deleteWorkshopCustomer(customerToDelete!!.id)
            customerToDelete = null
          },
          colors = ButtonDefaults.buttonColors(containerColor = NandhiRed)
        ) { Text("Delete", color = Color.White) }
      },
      dismissButton = { TextButton(onClick = { customerToDelete = null }) { Text("Cancel") } }
    )
  }

  if (showAddReminderDialog) {
    AddReminderLeadDialog(
      workshopId = partnerWorkshopId,
      customers = customers,
      onDismiss = { showAddReminderDialog = false },
      onSave = {
        viewModel.addServiceReminderLead(it)
        showAddReminderDialog = false
      }
    )
  }

  if (reminderToView != null) {
    val lead = reminderToView!!
    AlertDialog(
      onDismissRequest = { reminderToView = null },
      title = { Text(lead.customerName, fontWeight = FontWeight.Bold) },
      text = {
        Column(
          modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding(),
          verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          Text("Phone: ${lead.customerPhone}", fontSize = 13.sp)
          Text("Vehicle: ${lead.vehicleName}", fontSize = 13.sp)
          Text("Service Due: ${lead.serviceType}", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
          Text("Target Date: ${lead.dueDate}", fontSize = 13.sp)
          Text("Status: ${lead.status.displayName}", fontSize = 13.sp, color = NandhiRed, fontWeight = FontWeight.Bold)
          if (!lead.followUpNotes.isNullOrBlank()) {
            Text("Follow-up Notes: ${lead.followUpNotes}", fontSize = 12.sp, color = AutomotiveGray)
          }
        }
      },
      confirmButton = {
        Button(onClick = {
          reminderToEdit = lead
          reminderToView = null
        }, colors = ButtonDefaults.buttonColors(containerColor = NandhiRed)) {
          Text("Edit", color = Color.White)
        }
      },
      dismissButton = { TextButton(onClick = { reminderToView = null }) { Text("Close") } }
    )
  }

  if (reminderToEdit != null) {
    EditReminderLeadDialog(
      lead = reminderToEdit!!,
      onDismiss = { reminderToEdit = null },
      onSave = { updated ->
        viewModel.updateServiceReminderLead(updated)
        reminderToEdit = null
      }
    )
  }

  if (reminderToDelete != null) {
    AlertDialog(
      onDismissRequest = { reminderToDelete = null },
      title = { Text("Delete Reminder Lead?", fontWeight = FontWeight.Bold) },
      text = { Text("Remove service reminder for ${reminderToDelete!!.customerName} (${reminderToDelete!!.vehicleName})?") },
      confirmButton = {
        Button(
          onClick = {
            viewModel.deleteServiceReminderLead(reminderToDelete!!.id)
            reminderToDelete = null
          },
          colors = ButtonDefaults.buttonColors(containerColor = NandhiRed)
        ) { Text("Delete", color = Color.White) }
      },
      dismissButton = { TextButton(onClick = { reminderToDelete = null }) { Text("Cancel") } }
    )
  }

  if (showAddInquiryDialog) {
    AddInquiryDialog(
      workshopId = partnerWorkshopId,
      employees = employees,
      onDismiss = { showAddInquiryDialog = false },
      onSave = {
        viewModel.addCustomerInquiry(it)
        showAddInquiryDialog = false
      }
    )
  }

  if (inquiryToView != null) {
    val inq = inquiryToView!!
    val advisor = employees.find { it.id == inq.assignedEmployeeId }
    AlertDialog(
      onDismissRequest = { inquiryToView = null },
      title = { Text(inq.customerName, fontWeight = FontWeight.Bold) },
      text = {
        Column(
          modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding(),
          verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          Text("Phone: ${inq.customerPhone}", fontSize = 13.sp)
          Text("Vehicle: ${inq.vehicleDescription}", fontSize = 13.sp)
          Text("Service: ${inq.serviceRequested}", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
          Text("Estimated Quote: ${formatIndianRupees(inq.estimatedQuote)}", fontSize = 13.sp, color = StatusGreen, fontWeight = FontWeight.Bold)
          Text("Source: ${inq.leadSource} • Stage: ${inq.stage.displayName}", fontSize = 12.5.sp)
          if (advisor != null) Text("Advisor: ${advisor.name}", fontSize = 12.5.sp, color = StatusBlue)
          if (inq.nextFollowUpAt.isNotBlank()) Text("Next Follow-up: ${inq.nextFollowUpAt}", fontSize = 12.5.sp)
          if (inq.callNotes.isNotBlank()) Text("Call Notes: ${inq.callNotes}", fontSize = 12.sp, color = AutomotiveGray)
        }
      },
      confirmButton = {
        Button(onClick = {
          inquiryToEdit = inq
          inquiryToView = null
        }, colors = ButtonDefaults.buttonColors(containerColor = NandhiRed)) {
          Text("Edit", color = Color.White)
        }
      },
      dismissButton = { TextButton(onClick = { inquiryToView = null }) { Text("Close") } }
    )
  }

  if (inquiryToEdit != null) {
    EditInquiryDialog(
      inquiry = inquiryToEdit!!,
      employees = employees,
      onDismiss = { inquiryToEdit = null },
      onSave = { updated ->
        viewModel.updateCustomerInquiry(updated)
        inquiryToEdit = null
      }
    )
  }

  if (inquiryToDelete != null) {
    AlertDialog(
      onDismissRequest = { inquiryToDelete = null },
      title = { Text("Delete Inquiry Lead?", fontWeight = FontWeight.Bold) },
      text = { Text("Remove lead from ${inquiryToDelete!!.customerName} (${inquiryToDelete!!.serviceRequested})?") },
      confirmButton = {
        Button(
          onClick = {
            viewModel.deleteCustomerInquiry(inquiryToDelete!!.id)
            inquiryToDelete = null
          },
          colors = ButtonDefaults.buttonColors(containerColor = NandhiRed)
        ) { Text("Delete", color = Color.White) }
      },
      dismissButton = { TextButton(onClick = { inquiryToDelete = null }) { Text("Cancel") } }
    )
  }
}

// Service reminders and follow-ups
@Composable
private fun ReminderLeadsSubTab(
  reminderLeads: List<ServiceReminderLead>,
  customers: List<WorkshopCustomer>,
  onUpdateStatus: (String, ReminderLeadStatus, String?) -> Unit,
  onViewLead: (ServiceReminderLead) -> Unit,
  onEditLead: (ServiceReminderLead) -> Unit,
  onDeleteLead: (ServiceReminderLead) -> Unit,
  onAddNew: () -> Unit,
  onAutoGenerate: () -> Unit
) {
  val context = LocalContext.current
  var statusFilter by remember { mutableStateOf("ALL") }

  val filteredLeads = remember(reminderLeads, statusFilter) {
    when (statusFilter) {
      "DUE" -> reminderLeads.filter { it.status == ReminderLeadStatus.DUE || it.status == ReminderLeadStatus.DUE_SOON || it.status == ReminderLeadStatus.OVERDUE }
      "CONTACTED" -> reminderLeads.filter { it.status == ReminderLeadStatus.CONTACTED }
      "BOOKED" -> reminderLeads.filter { it.status == ReminderLeadStatus.BOOKED }
      "DISMISSED" -> reminderLeads.filter { it.status == ReminderLeadStatus.DISMISSED || it.status == ReminderLeadStatus.NOT_INTERESTED }
      else -> reminderLeads
    }
  }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp)
  ) {
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
          Text("Automated Service Due Leads", fontWeight = FontWeight.Bold, fontSize = 15.sp)
          Text("Rule-generated from service date, odometer & insurance", fontSize = 12.sp, color = AutomotiveGray)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          OutlinedButton(
            onClick = onAutoGenerate,
            shape = RoundedCornerShape(8.dp),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
          ) {
            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Sync Rules", fontSize = 11.5.sp)
          }

          Button(
            onClick = onAddNew,
            colors = ButtonDefaults.buttonColors(containerColor = NandhiRed),
            shape = RoundedCornerShape(8.dp),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
            modifier = Modifier.testTag("add_crm_reminder_btn")
          ) {
            Icon(Icons.Default.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("+ Reminder", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color.White)
          }
        }
      }
    }

    // Filter Chips
    item {
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        listOf("ALL" to "All", "DUE" to "Due", "CONTACTED" to "Contacted", "BOOKED" to "Booked", "DISMISSED" to "Dismissed").forEach { (code, label) ->
          FilterChip(
            selected = statusFilter == code,
            onClick = { statusFilter = code },
            label = { Text(label, fontSize = 11.5.sp) }
          )
        }
      }
    }

    if (filteredLeads.isEmpty()) {
      item {
        Card(
          shape = RoundedCornerShape(12.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(modifier = Modifier.padding(24.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = StatusGreen, modifier = Modifier.size(36.dp))
            Spacer(modifier = Modifier.height(8.dp))
            Text("No reminder leads in this category", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text("Tap 'Sync Rules' to scan customer fleet for upcoming service milestones", fontSize = 12.sp, color = AutomotiveGray)
          }
        }
      }
    }

    items(filteredLeads) { lead ->
      // Look up customer for consent checks
      val matchedCustomer = customers.find { it.phone == lead.customerPhone || it.id == lead.customerId }
      val consentWhatsApp = matchedCustomer?.consentWhatsApp ?: true
      val consentSms = matchedCustomer?.consentSms ?: true

      Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth().testTag("reminder_lead_${lead.id}")
      ) {
        Column(modifier = Modifier.padding(14.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Column(modifier = Modifier.weight(1f).padding(end = 6.dp)) {
              Text(lead.customerName, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
              Text("${lead.customerPhone} • ${lead.vehicleName}", fontSize = 12.sp, color = AutomotiveGray, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
              Surface(
                shape = RoundedCornerShape(6.dp),
                color = when (lead.status) {
                  ReminderLeadStatus.OVERDUE, ReminderLeadStatus.DUE -> Color(0xFFFEE2E2)
                  ReminderLeadStatus.DUE_SOON -> StatusOrangeBg
                  ReminderLeadStatus.BOOKED -> StatusGreenBg
                  ReminderLeadStatus.CONTACTED -> StatusBlueBg
                  ReminderLeadStatus.DISMISSED, ReminderLeadStatus.NOT_INTERESTED -> Color(0xFFF3F4F6)
                }
              ) {
                Text(
                  text = lead.status.displayName,
                  fontSize = 10.5.sp,
                  fontWeight = FontWeight.Bold,
                  maxLines = 1,
                  color = when (lead.status) {
                    ReminderLeadStatus.OVERDUE, ReminderLeadStatus.DUE -> NandhiRed
                    ReminderLeadStatus.DUE_SOON -> StatusOrange
                    ReminderLeadStatus.BOOKED -> StatusGreen
                    ReminderLeadStatus.CONTACTED -> StatusBlue
                    ReminderLeadStatus.DISMISSED, ReminderLeadStatus.NOT_INTERESTED -> Color.Gray
                  },
                  modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                )
              }
              IconButton(
                onClick = { onViewLead(lead) },
                modifier = Modifier.size(30.dp).testTag("view_reminder_${lead.id}")
              ) {
                Icon(Icons.Default.Visibility, contentDescription = "View Reminder", tint = StatusBlue, modifier = Modifier.size(16.dp))
              }
              IconButton(
                onClick = { onEditLead(lead) },
                modifier = Modifier.size(30.dp).testTag("edit_reminder_${lead.id}")
              ) {
                Icon(Icons.Default.Edit, contentDescription = "Edit Reminder", tint = AutomotiveGray, modifier = Modifier.size(16.dp))
              }
              IconButton(
                onClick = { onDeleteLead(lead) },
                modifier = Modifier.size(30.dp).testTag("delete_reminder_${lead.id}")
              ) {
                Icon(Icons.Default.DeleteOutline, contentDescription = "Delete Reminder", tint = NandhiRed, modifier = Modifier.size(16.dp))
              }
            }
          }

          Spacer(modifier = Modifier.height(8.dp))
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Build, contentDescription = null, tint = NandhiRed, modifier = Modifier.size(15.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(lead.serviceType, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
          }

          Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
            Icon(Icons.Default.CalendarToday, contentDescription = null, tint = AutomotiveGray, modifier = Modifier.size(13.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Target Due Date: ${lead.dueDate}", fontSize = 12.sp, color = AutomotiveGray)
          }

          // Consent badges
          Row(modifier = Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Surface(shape = RoundedCornerShape(4.dp), color = if (consentWhatsApp) StatusGreenBg else Color(0xFFF3F4F6)) {
              Text(
                text = if (consentWhatsApp) "WhatsApp: Consented" else "WhatsApp: Opted Out",
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (consentWhatsApp) StatusGreen else Color.Gray,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
              )
            }
          }

          if (lead.followUpNotes != null) {
            Spacer(modifier = Modifier.height(6.dp))
            Surface(
              shape = RoundedCornerShape(8.dp),
              color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
              modifier = Modifier.fillMaxWidth()
            ) {
              Text(
                text = "Log: ${lead.followUpNotes} (${lead.lastContactedAt ?: "Recently"})",
                fontSize = 11.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(8.dp)
              )
            }
          }

          Spacer(modifier = Modifier.height(10.dp))
          // Action Buttons: Open WhatsApp (if consented), Copy message, Dial, Mark Booked
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            val reminderMsg = "Dear ${lead.customerName}, your vehicle ${lead.vehicleName} is due for ${lead.serviceType} around ${lead.dueDate}. Please book your slot on NandhiApp or reply to confirm."

            // Copy Message Button
            OutlinedButton(
              onClick = {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("Service Reminder", reminderMsg))
                Toast.makeText(context, "Reminder message copied to clipboard", Toast.LENGTH_SHORT).show()
                onUpdateStatus(lead.id, ReminderLeadStatus.CONTACTED, "Message copied for manual dispatch")
              },
              shape = RoundedCornerShape(8.dp),
              contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
              modifier = Modifier.weight(1f)
            ) {
              Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(13.dp))
              Spacer(modifier = Modifier.width(3.dp))
              Text("Copy Msg", fontSize = 11.sp)
            }

            // WhatsApp Intent Button (Only if customer gave consent)
            if (consentWhatsApp) {
              Button(
                onClick = {
                  val cleanPhone = lead.customerPhone.filter { it.isDigit() }.let { if (it.length == 10) "91$it" else it }
                  val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$cleanPhone?text=${Uri.encode(reminderMsg)}"))
                  try {
                    context.startActivity(intent)
                    onUpdateStatus(lead.id, ReminderLeadStatus.CONTACTED, "WhatsApp chat opened")
                  } catch (_: Exception) {}
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF25D366)),
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                modifier = Modifier.weight(1f)
              ) {
                Icon(Icons.Default.Chat, contentDescription = null, modifier = Modifier.size(13.dp))
                Spacer(modifier = Modifier.width(3.dp))
                Text("WhatsApp", fontSize = 11.sp, fontWeight = FontWeight.Bold)
              }
            }

            // Mark Booked Button
            Button(
              onClick = {
                onUpdateStatus(lead.id, ReminderLeadStatus.BOOKED, "Customer confirmed booking appointment")
              },
              colors = ButtonDefaults.buttonColors(containerColor = StatusGreen),
              shape = RoundedCornerShape(8.dp),
              contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
              modifier = Modifier.weight(1f)
            ) {
              Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(13.dp))
              Spacer(modifier = Modifier.width(3.dp))
              Text("Booked", fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
          }
        }
      }
    }
  }
}

// Customer directory
@Composable
private fun CustomersDirectorySubTab(
  customers: List<WorkshopCustomer>,
  searchQuery: String,
  filter: String,
  outstandingMap: Map<String, Int>,
  onSearchChange: (String) -> Unit,
  onFilterChange: (String) -> Unit,
  onCustomerClick: (WorkshopCustomer) -> Unit,
  onEditCustomer: (WorkshopCustomer) -> Unit,
  onDeleteCustomer: (WorkshopCustomer) -> Unit,
  onAddNew: () -> Unit
) {
  val filteredCustomers = remember(customers, searchQuery, filter, outstandingMap) {
    customers.filter { c ->
      // Filter condition
      val matchesFilter = when (filter) {
        "PLATINUM" -> c.loyaltyTier == LoyaltyTier.PLATINUM
        "GOLD" -> c.loyaltyTier == LoyaltyTier.GOLD
        "FLEET" -> c.customerType == CustomerType.FLEET
        "INDIVIDUAL" -> c.customerType == CustomerType.INDIVIDUAL
        "OUTSTANDING" -> (outstandingMap[c.id] ?: 0) > 0
        "DUE_SERVICE" -> c.nextDueService.isNotBlank() && c.nextDueService != "In 3 Months"
        else -> true
      }
      // Search condition
      val matchesSearch = if (searchQuery.isBlank()) true else {
        c.name.contains(searchQuery, ignoreCase = true) ||
        c.phone.contains(searchQuery) ||
        c.customerId.contains(searchQuery, ignoreCase = true) ||
        c.vehicles.any { v -> v.contains(searchQuery, ignoreCase = true) }
      }
      matchesFilter && matchesSearch
    }
  }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp)
  ) {
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
          Text("Garage Customer Database", fontWeight = FontWeight.Bold, fontSize = 15.sp)
          Text("Tap any customer to open 360° vehicle & invoice profile", fontSize = 12.sp, color = AutomotiveGray)
        }
        Button(
          onClick = onAddNew,
          colors = ButtonDefaults.buttonColors(containerColor = NandhiRed),
          shape = RoundedCornerShape(8.dp),
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
          modifier = Modifier.testTag("add_crm_customer_btn")
        ) {
          Icon(Icons.Default.PersonAdd, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(4.dp))
          Text("+ Customer", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
        }
      }
    }

    // Search Bar
    item {
      OutlinedTextField(
        value = searchQuery,
        onValueChange = onSearchChange,
        placeholder = { Text("Search by name, phone, or Customer ID...") },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().testTag("crm_customer_search")
      )
    }

    // Filter Chips
    item {
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        listOf(
          "ALL" to "All (${customers.size})",
          "PLATINUM" to "Platinum VIP",
          "GOLD" to "Gold Priority",
          "FLEET" to "Fleet",
          "INDIVIDUAL" to "Individual",
          "OUTSTANDING" to "Outstanding",
          "DUE_SERVICE" to "Service Due"
        ).forEach { (code, label) ->
          FilterChip(
            selected = filter == code,
            onClick = { onFilterChange(code) },
            label = { Text(label, fontSize = 11.5.sp, maxLines = 1, softWrap = false) }
          )
        }
      }
    }

    if (filteredCustomers.isEmpty()) {
      item {
        Card(
          shape = RoundedCornerShape(12.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(modifier = Modifier.padding(24.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Default.PersonOff, contentDescription = null, tint = AutomotiveGray, modifier = Modifier.size(36.dp))
            Spacer(modifier = Modifier.height(8.dp))
            Text("No customer records match this search or filter", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text("Try clearing the search query or switching filter chips", fontSize = 12.sp, color = AutomotiveGray)
          }
        }
      }
    }

    items(filteredCustomers) { c ->
      val balance = outstandingMap[c.id] ?: 0

      Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
          .fillMaxWidth()
          .clickable { onCustomerClick(c) }
          .testTag("customer_card_${c.id}")
      ) {
        Column(modifier = Modifier.padding(14.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Text(c.name, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Spacer(modifier = Modifier.width(6.dp))
                Surface(
                  shape = RoundedCornerShape(4.dp),
                  color = if (c.customerType == CustomerType.FLEET) NandhiRed.copy(alpha = 0.15f) else StatusBlueBg
                ) {
                  Text(
                    text = c.customerType.displayName,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (c.customerType == CustomerType.FLEET) NandhiRed else StatusBlue,
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                  )
                }
              }
              Text("ID: ${c.customerId} • ${c.phone}", fontSize = 12.sp, color = AutomotiveGray)
            }
            Surface(
              shape = RoundedCornerShape(6.dp),
              color = when (c.loyaltyTier) {
                LoyaltyTier.PLATINUM -> Color(0xFFEDE9FE)
                LoyaltyTier.GOLD -> Color(0xFFFEF3C7)
                LoyaltyTier.SILVER -> Color(0xFFF1F5F9)
              }
            ) {
              Text(
                text = c.loyaltyTier.displayName,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = when (c.loyaltyTier) {
                  LoyaltyTier.PLATINUM -> Color(0xFF7C3AED)
                  LoyaltyTier.GOLD -> Color(0xFFD97706)
                  LoyaltyTier.SILVER -> Color(0xFF475569)
                },
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
              )
            }
          }

          Spacer(modifier = Modifier.height(8.dp))
          Text("Registered Vehicles:", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = AutomotiveGray)
          c.vehicles.take(2).forEach { v ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 1.dp)) {
              Icon(Icons.Default.DirectionsCar, contentDescription = null, tint = NandhiRed, modifier = Modifier.size(13.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text(v, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            }
          }
          if (c.vehicles.size > 2) {
            Text("+ ${c.vehicles.size - 2} more vehicles in 360° profile", fontSize = 11.sp, color = StatusBlue)
          }

          Spacer(modifier = Modifier.height(8.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Column {
              Text("Lifetime Spend", fontSize = 11.sp, color = AutomotiveGray)
              Text(formatIndianRupees(c.totalSpend), fontWeight = FontWeight.ExtraBold, fontSize = 13.5.sp, color = StatusGreen)
            }
            if (balance > 0) {
              Column {
                Text("Outstanding", fontSize = 11.sp, color = NandhiRed)
                Text(formatIndianRupees(balance), fontWeight = FontWeight.ExtraBold, fontSize = 13.5.sp, color = NandhiRed)
              }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
              IconButton(
                onClick = { onEditCustomer(c) },
                modifier = Modifier.size(30.dp).testTag("edit_customer_${c.id}")
              ) {
                Icon(Icons.Default.Edit, contentDescription = "Edit Customer", tint = AutomotiveGray, modifier = Modifier.size(16.dp))
              }
              IconButton(
                onClick = { onDeleteCustomer(c) },
                modifier = Modifier.size(30.dp).testTag("delete_customer_${c.id}")
              ) {
                Icon(Icons.Default.DeleteOutline, contentDescription = "Delete Customer", tint = NandhiRed, modifier = Modifier.size(16.dp))
              }
              Spacer(modifier = Modifier.width(4.dp))
              Row(verticalAlignment = Alignment.CenterVertically) {
                Text("360°", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = StatusBlue)
                Icon(Icons.Default.ChevronRight, contentDescription = null, tint = StatusBlue, modifier = Modifier.size(16.dp))
              }
            }
          }
        }
      }
    }
  }
}

// Leads and inquiry pipeline
@Composable
private fun InquiriesPipelineSubTab(
  inquiries: List<CustomerInquiryLead>,
  employees: List<WorkshopEmployee>,
  workshopId: String,
  onUpdateStage: (String, LeadStage) -> Unit,
  onConvertToJobCard: (String) -> Unit,
  onViewInquiry: (CustomerInquiryLead) -> Unit,
  onEditInquiry: (CustomerInquiryLead) -> Unit,
  onDeleteInquiry: (CustomerInquiryLead) -> Unit,
  onAddNew: () -> Unit
) {
  val totalValue = remember(inquiries) { inquiries.filter { it.stage != LeadStage.LOST }.sumOf { it.estimatedQuote } }
  val convertedCount = remember(inquiries) {
    inquiries.count { it.stage == LeadStage.CONVERTED || it.stage == LeadStage.CONVERTED_JOB_CARD || it.stage == LeadStage.BOOKING_CREATED }
  }
  val winRate = if (inquiries.isEmpty()) 0f else convertedCount.toFloat() / inquiries.size.toFloat()

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp)
  ) {
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
          Text("CRM Pro Inquiry Funnel", fontWeight = FontWeight.Bold, fontSize = 15.sp)
          Text("New → Contacted → Qualified → Booking → Converted", fontSize = 12.sp, color = AutomotiveGray)
        }
        Button(
          onClick = onAddNew,
          colors = ButtonDefaults.buttonColors(containerColor = NandhiRed),
          shape = RoundedCornerShape(8.dp),
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
          modifier = Modifier.testTag("add_crm_inquiry_btn")
        ) {
          Icon(Icons.Default.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(4.dp))
          Text("+ New Lead", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, softWrap = false)
        }
      }
    }

    // Pro Funnel Card
    item {
      Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Pipeline Value: ${formatIndianRupees(totalValue)}", fontWeight = FontWeight.Bold, fontSize = 12.5.sp, color = StatusGreen)
            Text("Win Rate: ${(winRate * 100).toInt()}% ($convertedCount/${inquiries.size})", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = StatusBlue)
          }
          LinearProgressIndicator(
            progress = { winRate.coerceIn(0f, 1f) },
            color = StatusGreen,
            trackColor = Color.Gray.copy(alpha = 0.2f),
            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))
          )
        }
      }
    }

    items(inquiries) { inq ->
      val assignedEmp = employees.find { it.id == inq.assignedEmployeeId }
      val isOverdueFollowUp = inq.nextFollowUpAt.isNotBlank() && inq.stage != LeadStage.CONVERTED && inq.stage != LeadStage.LOST

      Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth().testTag("inquiry_${inq.id}")
      ) {
        Column(modifier = Modifier.padding(14.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Column(modifier = Modifier.weight(1f).padding(end = 6.dp)) {
              Text(inq.customerName, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
              Text("${inq.customerPhone} • ${inq.vehicleDescription}", fontSize = 12.sp, color = AutomotiveGray, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
              Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                Text(
                  text = inq.leadSource,
                  fontSize = 10.sp,
                  fontWeight = FontWeight.SemiBold,
                  maxLines = 1,
                  modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                )
              }
              IconButton(
                onClick = { onViewInquiry(inq) },
                modifier = Modifier.size(30.dp).testTag("view_inquiry_${inq.id}")
              ) {
                Icon(Icons.Default.Visibility, contentDescription = "View Lead", tint = StatusBlue, modifier = Modifier.size(16.dp))
              }
              IconButton(
                onClick = { onEditInquiry(inq) },
                modifier = Modifier.size(30.dp).testTag("edit_inquiry_${inq.id}")
              ) {
                Icon(Icons.Default.Edit, contentDescription = "Edit Lead", tint = AutomotiveGray, modifier = Modifier.size(16.dp))
              }
              IconButton(
                onClick = { onDeleteInquiry(inq) },
                modifier = Modifier.size(30.dp).testTag("delete_inquiry_${inq.id}")
              ) {
                Icon(Icons.Default.DeleteOutline, contentDescription = "Delete Lead", tint = NandhiRed, modifier = Modifier.size(16.dp))
              }
            }
          }

          Spacer(modifier = Modifier.height(6.dp))
          Text("Requirement: ${inq.serviceRequested}", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
          Text("Estimated Quote: ${formatIndianRupees(inq.estimatedQuote)}", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = StatusGreen)

          if (assignedEmp != null) {
            Text("Assigned Advisor: ${assignedEmp.name} (${assignedEmp.role.displayName})", fontSize = 12.sp, color = StatusBlue)
          }

          if (inq.nextFollowUpAt.isNotBlank()) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
              Icon(Icons.Default.AccessTime, contentDescription = null, tint = if (isOverdueFollowUp) NandhiRed else AutomotiveGray, modifier = Modifier.size(13.dp))
              Spacer(modifier = Modifier.width(4.dp))
              Text(
                "Follow-up: ${inq.nextFollowUpAt}",
                fontSize = 12.sp,
                fontWeight = if (isOverdueFollowUp) FontWeight.Bold else FontWeight.Normal,
                color = if (isOverdueFollowUp) NandhiRed else AutomotiveGray
              )
            }
          }

          if (inq.callNotes.isNotBlank()) {
            Text("Call Log: ${inq.callNotes}", fontSize = 11.5.sp, color = AutomotiveGray, modifier = Modifier.padding(top = 2.dp))
          }

          // Realtime Pipeline Stages Row
          Spacer(modifier = Modifier.height(10.dp))
          Text("Update Stage:", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = AutomotiveGray)
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
          ) {
            listOf(
              LeadStage.NEW_INQUIRY,
              LeadStage.CONTACTED,
              LeadStage.QUALIFIED,
              LeadStage.BOOKING_CREATED,
              LeadStage.CONVERTED,
              LeadStage.LOST
            ).forEach { st ->
              FilterChip(
                selected = inq.stage == st,
                onClick = { onUpdateStage(inq.id, st) },
                label = { Text(st.displayName, fontSize = 10.5.sp) },
                modifier = Modifier.testTag("inquiry_${inq.id}_stage_${st.name}")
              )
            }
          }

          // Convert to Booking / Job Card Action
          if (inq.stage != LeadStage.CONVERTED && inq.stage != LeadStage.LOST) {
            Spacer(modifier = Modifier.height(8.dp))
            Button(
              onClick = { onConvertToJobCard(inq.id) },
              colors = ButtonDefaults.buttonColors(containerColor = StatusGreen),
              shape = RoundedCornerShape(8.dp),
              modifier = Modifier.fillMaxWidth().testTag("convert_lead_btn_${inq.id}")
            ) {
              Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(15.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Convert to Live Job Card", fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
            }
          }
        }
      }
    }
  }
}

// Customer feedback and NPS
@Composable
private fun FeedbackSubTab(
  feedbacks: List<CustomerFeedbackRecord>,
  employees: List<WorkshopEmployee>,
  onReplyFeedback: (String, String) -> Unit
) {
  var feedbackToReply by remember { mutableStateOf<CustomerFeedbackRecord?>(null) }

  // Aggregate feedback metrics & Pro NPS breakdown
  val promoters = remember(feedbacks) { feedbacks.count { it.rating >= 4 } }
  val passives = remember(feedbacks) { feedbacks.count { it.rating == 3 } }
  val detractors = remember(feedbacks) { feedbacks.count { it.rating <= 2 } }
  val npsScore = remember(feedbacks) {
    if (feedbacks.isEmpty()) 100 else ((promoters - detractors) * 100) / feedbacks.size
  }

  val techRatings = remember(feedbacks) {
    feedbacks
      .filter { it.technicianName.isNotBlank() }
      .groupBy { it.technicianName }
      .mapValues { (_, list) -> "%.1f ★ (%d)".format(list.map { it.rating }.average(), list.size) }
  }

  val serviceRatings = remember(feedbacks) {
    feedbacks
      .groupBy { it.serviceTaken }
      .mapValues { (_, list) -> "%.1f ★ (%d)".format(list.map { it.rating }.average(), list.size) }
  }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp)
  ) {
    item {
      Column {
        Text("Customer Feedback & Net Promoter Score", fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Text("CRM Pro NPS analytics with verified technician ratings & owner responses", fontSize = 12.sp, color = AutomotiveGray)
      }
    }

    // CRM Pro NPS Breakdown Card
    item {
      Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("NPS Score Breakdown", fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
            Surface(shape = RoundedCornerShape(6.dp), color = StatusGreenBg) {
              Text(
                "NPS $npsScore",
                fontWeight = FontWeight.ExtraBold,
                fontSize = 12.sp,
                color = StatusGreen,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
              )
            }
          }
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ProMetricPill("Promoters (4-5★)", "$promoters", StatusGreen, Modifier.weight(1f))
            ProMetricPill("Passives (3★)", "$passives", StatusOrange, Modifier.weight(1f))
            ProMetricPill("Detractors (1-2★)", "$detractors", NandhiRed, Modifier.weight(1f))
          }
        }
      }
    }

    // Technician Performance Rating Card
    if (techRatings.isNotEmpty()) {
      item {
        Card(
          shape = RoundedCornerShape(14.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Average Rating per Technician", fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
            techRatings.forEach { (tech, rating) ->
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
              ) {
                Text(tech, fontSize = 12.5.sp)
                Text(rating, fontWeight = FontWeight.Bold, fontSize = 12.5.sp, color = Color(0xFFD97706))
              }
            }
          }
        }
      }
    }

    // Service Type Rating Card
    if (serviceRatings.isNotEmpty()) {
      item {
        Card(
          shape = RoundedCornerShape(14.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Average Rating per Service Category", fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
            serviceRatings.forEach { (srv, rating) ->
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
              ) {
                Text(srv, fontSize = 12.5.sp)
                Text(rating, fontWeight = FontWeight.Bold, fontSize = 12.5.sp, color = StatusBlue)
              }
            }
          }
        }
      }
    }

    item {
      Text("Verified Feedback Records (${feedbacks.size})", fontWeight = FontWeight.Bold, fontSize = 14.sp)
    }

    items(feedbacks) { fb ->
      Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth().testTag("feedback_${fb.id}")
      ) {
        Column(modifier = Modifier.padding(14.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(fb.customerName, fontWeight = FontWeight.Bold, fontSize = 14.sp)
              Text("Service: ${fb.serviceTaken} • ${fb.date}", fontSize = 11.5.sp, color = AutomotiveGray)
            }
            Row {
              repeat(fb.rating) {
                Icon(Icons.Default.Star, contentDescription = null, tint = Color(0xFFF59E0B), modifier = Modifier.size(16.dp))
              }
            }
          }

          if (fb.technicianName.isNotBlank() || fb.jobCardId.isNotBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
              "Technician: ${if (fb.technicianName.isNotBlank()) fb.technicianName else "Workshop"} • Job Card: ${if (fb.jobCardId.isNotBlank()) fb.jobCardId else "Direct"}",
              fontSize = 11.sp,
              color = StatusBlue
            )
          }

          Spacer(modifier = Modifier.height(8.dp))
          Text("\"${fb.feedbackText}\"", fontSize = 13.sp, fontStyle = androidx.compose.ui.text.font.FontStyle.Italic)

          if (fb.ownerReply.isNotBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Surface(
              shape = RoundedCornerShape(8.dp),
              color = StatusGreenBg,
              modifier = Modifier.fillMaxWidth()
            ) {
              Column(modifier = Modifier.padding(10.dp)) {
                Text("Workshop Owner Reply", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = StatusGreen)
                Spacer(modifier = Modifier.height(2.dp))
                Text(fb.ownerReply, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface)
              }
            }
          }

          Spacer(modifier = Modifier.height(8.dp))
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            OutlinedButton(
              onClick = { feedbackToReply = fb },
              shape = RoundedCornerShape(8.dp),
              contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
              modifier = Modifier.height(34.dp).testTag("reply_feedback_${fb.id}")
            ) {
              Icon(Icons.Default.Reply, contentDescription = null, modifier = Modifier.size(14.dp))
              Spacer(modifier = Modifier.width(4.dp))
              Text(if (fb.ownerReply.isBlank()) "Reply as Owner" else "Edit Reply", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
            }
          }
        }
      }
    }
  }

  if (feedbackToReply != null) {
    var replyText by remember(feedbackToReply) { mutableStateOf(feedbackToReply!!.ownerReply) }
    AlertDialog(
      onDismissRequest = { feedbackToReply = null },
      title = { Text("Reply to ${feedbackToReply!!.customerName}", fontWeight = FontWeight.Bold) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("\"${feedbackToReply!!.feedbackText}\"", fontSize = 12.sp, color = AutomotiveGray)
          OutlinedTextField(
            value = replyText,
            onValueChange = { replyText = it },
            label = { Text("Workshop Owner Response") },
            minLines = 3,
            modifier = Modifier.fillMaxWidth().testTag("feedback_reply_input")
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            if (replyText.isNotBlank()) {
              onReplyFeedback(feedbackToReply!!.id, replyText.trim())
            }
            feedbackToReply = null
          },
          colors = ButtonDefaults.buttonColors(containerColor = NandhiRed)
        ) { Text("Send Reply", color = Color.White) }
      },
      dismissButton = { TextButton(onClick = { feedbackToReply = null }) { Text("Cancel") } }
    )
  }
}

// Add customer dialog with duplicate detection and merge
@Composable
private fun AddCustomerWithDuplicateDetectionDialog(
  workshopId: String,
  existingCustomers: List<WorkshopCustomer>,
  currentRole: UserRole,
  onDismiss: () -> Unit,
  onSave: (WorkshopCustomer) -> Unit,
  onOpenExisting: (WorkshopCustomer) -> Unit,
  onMerge: (WorkshopCustomer, WorkshopCustomer) -> Unit
) {
  var name by remember { mutableStateOf("") }
  var phone by remember { mutableStateOf("") }
  var altPhone by remember { mutableStateOf("") }
  var email by remember { mutableStateOf("") }
  var vehicle by remember { mutableStateOf("") }
  var customerType by remember { mutableStateOf(CustomerType.INDIVIDUAL) }
  var consentWhatsApp by remember { mutableStateOf(true) }
  var consentSms by remember { mutableStateOf(true) }
  var notes by remember { mutableStateOf("") }

  var phoneError by remember { mutableStateOf<String?>(null) }
  var duplicateCustomer by remember { mutableStateOf<WorkshopCustomer?>(null) }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false)
  ) {
    Card(
      shape = RoundedCornerShape(16.dp),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
      modifier = Modifier.fillMaxWidth(0.92f).imePadding()
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Text("Add New Garage Customer", fontWeight = FontWeight.Bold, fontSize = 16.sp)

        OutlinedTextField(
          value = name,
          onValueChange = { name = it },
          label = { Text("Customer Name *") },
          modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
          value = phone,
          onValueChange = { input ->
            phone = input
            val clean = input.filter { it.isDigit() }
            phoneError = if (clean.length != 10 && clean.isNotEmpty()) "Must be exactly 10 digits" else null
            val match = existingCustomers.find { it.phone == clean }
            duplicateCustomer = match
          },
          label = { Text("Mobile Number (10 digits) *") },
          isError = phoneError != null || duplicateCustomer != null,
          supportingText = {
            if (duplicateCustomer != null) {
              Text("Customer with this phone already exists: ${duplicateCustomer!!.name} (${duplicateCustomer!!.customerId})", color = NandhiRed, fontWeight = FontWeight.Bold)
            } else if (phoneError != null) {
              Text(phoneError!!, color = NandhiRed)
            }
          },
          modifier = Modifier.fillMaxWidth().testTag("add_customer_phone_input")
        )

        // Duplicate Banner with Open Existing or Merge Options
        if (duplicateCustomer != null) {
          Surface(
            shape = RoundedCornerShape(8.dp),
            color = Color(0xFFFEE2E2),
            modifier = Modifier.fillMaxWidth()
          ) {
            Column(modifier = Modifier.padding(10.dp)) {
              Text("Duplicate Detected!", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = NandhiRed)
              Spacer(modifier = Modifier.height(6.dp))
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                  onClick = { onOpenExisting(duplicateCustomer!!) },
                  colors = ButtonDefaults.buttonColors(containerColor = StatusBlue),
                  shape = RoundedCornerShape(6.dp),
                  contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                ) {
                  Text("Open Existing", fontSize = 11.sp)
                }

                // Merge option only for Owner or Manager
                if (currentRole == UserRole.WORKSHOP_PARTNER || currentRole == UserRole.ADMIN) {
                  Button(
                    onClick = {
                      val tempDuplicate = WorkshopCustomer(
                        id = "wc_${System.currentTimeMillis()}",
                        workshopId = workshopId,
                        name = name.ifBlank { "Duplicate" },
                        phone = phone.filter { it.isDigit() },
                        email = email,
                        address = "Tamil Nadu",
                        vehicles = listOf(vehicle),
                        totalVisits = 0,
                        totalSpend = 0,
                        loyaltyTier = LoyaltyTier.SILVER,
                        lastVisitDate = "Today",
                        nextDueService = ""
                      )
                      onMerge(tempDuplicate, duplicateCustomer!!)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NandhiRed),
                    shape = RoundedCornerShape(6.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                  ) {
                    Text("Merge Records", fontSize = 11.sp)
                  }
                }
              }
            }
          }
        }

        OutlinedTextField(
          value = vehicle,
          onValueChange = { vehicle = it },
          label = { Text("Primary Vehicle (Make/Model & Reg Plate) *") },
          placeholder = { Text("e.g. Creta • TN 38 BZ 4090") },
          modifier = Modifier.fillMaxWidth()
        )

        // Customer Type
        Row(verticalAlignment = Alignment.CenterVertically) {
          Text("Account Type:", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = AutomotiveGray)
          Spacer(modifier = Modifier.width(8.dp))
          FilterChip(
            selected = customerType == CustomerType.INDIVIDUAL,
            onClick = { customerType = CustomerType.INDIVIDUAL },
            label = { Text("Individual") }
          )
          Spacer(modifier = Modifier.width(6.dp))
          FilterChip(
            selected = customerType == CustomerType.FLEET,
            onClick = { customerType = CustomerType.FLEET },
            label = { Text("Fleet") }
          )
        }

        // Consent Checkboxes
        Row(verticalAlignment = Alignment.CenterVertically) {
          Checkbox(checked = consentWhatsApp, onCheckedChange = { consentWhatsApp = it })
          Text("WhatsApp Consent (Estimates & Reminders)", fontSize = 12.sp)
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
          Checkbox(checked = consentSms, onCheckedChange = { consentSms = it })
          Text("SMS Consent (Status Updates)", fontSize = 12.sp)
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
          TextButton(onClick = onDismiss) { Text("Cancel") }
          Spacer(modifier = Modifier.width(8.dp))
          Button(
            onClick = {
              val cleanPhone = phone.filter { it.isDigit() }
              if (name.isNotBlank() && cleanPhone.length == 10) {
                val newCust = WorkshopCustomer(
                  id = "wc_${System.currentTimeMillis()}",
                  workshopId = workshopId,
                  name = name.trim(),
                  phone = cleanPhone,
                  altPhone = altPhone.trim(),
                  email = if (email.isBlank()) "$cleanPhone@customer.nandhi.in" else email.trim(),
                  address = "Tamil Nadu",
                  vehicles = listOf(if (vehicle.isBlank()) "Generic Vehicle" else vehicle.trim()),
                  totalVisits = 1,
                  totalSpend = 0,
                  loyaltyTier = LoyaltyTier.SILVER,
                  lastVisitDate = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date()),
                  nextDueService = "In 3 Months",
                  notes = notes,
                  customerType = customerType,
                  consentWhatsApp = consentWhatsApp,
                  consentSms = consentSms,
                  createdAt = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date())
                )
                onSave(newCust)
              }
            },
            colors = ButtonDefaults.buttonColors(containerColor = NandhiRed),
            enabled = name.isNotBlank() && phone.filter { it.isDigit() }.length == 10
          ) {
            Text("Save Customer")
          }
        }
      }
    }
  }
}

@Composable
private fun AddReminderLeadDialog(
  workshopId: String,
  customers: List<WorkshopCustomer>,
  onDismiss: () -> Unit,
  onSave: (ServiceReminderLead) -> Unit
) {
  var name by remember { mutableStateOf("") }
  var phone by remember { mutableStateOf("") }
  var vehicle by remember { mutableStateOf("") }
  var serviceType by remember { mutableStateOf("Engine Oil & Filter Service") }
  var dueDate by remember { mutableStateOf("In 7 Days") }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false)
  ) {
    Card(
      shape = RoundedCornerShape(16.dp),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
      modifier = Modifier.fillMaxWidth(0.92f).imePadding()
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Text("Schedule Service Due Reminder", fontWeight = FontWeight.Bold, fontSize = 16.sp)

        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Customer Name *") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Mobile Number (10 digits) *") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = vehicle, onValueChange = { vehicle = it }, label = { Text("Vehicle Make & Reg Number *") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = serviceType, onValueChange = { serviceType = it }, label = { Text("Service Type *") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = dueDate, onValueChange = { dueDate = it }, label = { Text("Target Due Date") }, modifier = Modifier.fillMaxWidth())

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
          TextButton(onClick = onDismiss) { Text("Cancel") }
          Spacer(modifier = Modifier.width(8.dp))
          Button(
            onClick = {
              val cleanPhone = phone.filter { it.isDigit() }
              if (name.isNotBlank() && cleanPhone.length == 10) {
                val lead = ServiceReminderLead(
                  id = "srl_${System.currentTimeMillis()}",
                  workshopId = workshopId,
                  customerName = name.trim(),
                  customerPhone = cleanPhone,
                  vehicleName = vehicle.trim(),
                  serviceType = serviceType.trim(),
                  dueDate = dueDate.trim(),
                  status = ReminderLeadStatus.DUE
                )
                onSave(lead)
              }
            },
            colors = ButtonDefaults.buttonColors(containerColor = NandhiRed)
          ) {
            Text("Add Lead")
          }
        }
      }
    }
  }
}

@Composable
private fun AddInquiryDialog(
  workshopId: String,
  employees: List<WorkshopEmployee>,
  onDismiss: () -> Unit,
  onSave: (CustomerInquiryLead) -> Unit
) {
  var name by remember { mutableStateOf("") }
  var phone by remember { mutableStateOf("") }
  var vehicle by remember { mutableStateOf("") }
  var service by remember { mutableStateOf("") }
  var quote by remember { mutableStateOf("2500") }
  var source by remember { mutableStateOf("Walk-in") }
  var selectedEmployeeId by remember { mutableStateOf(employees.firstOrNull()?.id ?: "") }
  var followUpAt by remember { mutableStateOf("Tomorrow, 10:00 AM") }
  var callNotes by remember { mutableStateOf("") }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false)
  ) {
    Card(
      shape = RoundedCornerShape(16.dp),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
      modifier = Modifier.fillMaxWidth(0.92f).imePadding()
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Text("Add New Inbound Lead / Inquiry", fontWeight = FontWeight.Bold, fontSize = 16.sp)

        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Customer Name *") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Phone Number (10 digits) *") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = vehicle, onValueChange = { vehicle = it }, label = { Text("Vehicle Description *") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = service, onValueChange = { service = it }, label = { Text("Service Requested *") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = quote, onValueChange = { quote = it }, label = { Text("Estimated Quote (₹)") }, modifier = Modifier.fillMaxWidth())

        // Lead Source
        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
          listOf("Walk-in", "Call", "WhatsApp", "Nandhi App", "Referral").forEach { src ->
            FilterChip(
              selected = source == src,
              onClick = { source = src },
              label = { Text(src, fontSize = 11.sp) }
            )
          }
        }

        OutlinedTextField(value = followUpAt, onValueChange = { followUpAt = it }, label = { Text("Next Follow-up Date/Time") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = callNotes, onValueChange = { callNotes = it }, label = { Text("Call / Conversation Notes") }, modifier = Modifier.fillMaxWidth())

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
          TextButton(onClick = onDismiss) { Text("Cancel") }
          Spacer(modifier = Modifier.width(8.dp))
          Button(
            onClick = {
              val cleanPhone = phone.filter { it.isDigit() }
              if (name.isNotBlank() && cleanPhone.length == 10) {
                val inq = CustomerInquiryLead(
                  id = "inq_${System.currentTimeMillis()}",
                  workshopId = workshopId,
                  customerName = name.trim(),
                  customerPhone = cleanPhone,
                  vehicleDescription = vehicle.trim(),
                  serviceRequested = service.trim(),
                  estimatedQuote = quote.toIntOrNull() ?: 2000,
                  leadSource = source,
                  stage = LeadStage.NEW_INQUIRY,
                  createdAt = "Just now",
                  assignedEmployeeId = selectedEmployeeId,
                  nextFollowUpAt = followUpAt,
                  callNotes = callNotes
                )
                onSave(inq)
              }
            },
            colors = ButtonDefaults.buttonColors(containerColor = NandhiRed)
          ) {
            Text("Create Lead")
          }
        }
      }
    }
  }
}

@Composable
private fun ProMetricPill(
  label: String,
  value: String,
  color: Color,
  modifier: Modifier = Modifier
) {
  Surface(
    shape = RoundedCornerShape(8.dp),
    color = color.copy(alpha = 0.14f),
    modifier = modifier
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
      horizontalAlignment = Alignment.CenterHorizontally
    ) {
      Text(label, fontSize = 9.5.sp, color = Color.LightGray, maxLines = 1, overflow = TextOverflow.Ellipsis)
      Text(value, fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
  }
}

@Composable
private fun EditCustomerDialog(
  customer: WorkshopCustomer,
  onDismiss: () -> Unit,
  onSave: (WorkshopCustomer) -> Unit
) {
  var name by remember { mutableStateOf(customer.name) }
  var phone by remember { mutableStateOf(customer.phone) }
  var email by remember { mutableStateOf(customer.email) }
  var address by remember { mutableStateOf(customer.address) }
  var nextDue by remember { mutableStateOf(customer.nextDueService) }
  var tier by remember { mutableStateOf(customer.loyaltyTier) }
  var customerType by remember { mutableStateOf(customer.customerType) }
  var notes by remember { mutableStateOf(customer.notes) }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false)
  ) {
    Card(
      shape = RoundedCornerShape(16.dp),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
      modifier = Modifier.fillMaxWidth(0.92f).imePadding()
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        Text("Edit Customer Profile", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name *") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Phone *") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Email") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("Address") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = nextDue, onValueChange = { nextDue = it }, label = { Text("Next Due Service") }, modifier = Modifier.fillMaxWidth())
        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          LoyaltyTier.entries.forEach { t ->
            FilterChip(
              selected = tier == t,
              onClick = { tier = t },
              label = { Text(t.displayName, fontSize = 11.sp, maxLines = 1, softWrap = false) }
            )
          }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          CustomerType.entries.forEach { ct ->
            FilterChip(
              selected = customerType == ct,
              onClick = { customerType = ct },
              label = { Text(ct.displayName, fontSize = 11.sp) }
            )
          }
        }
        OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes") }, modifier = Modifier.fillMaxWidth())
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
          TextButton(onClick = onDismiss) { Text("Cancel") }
          Spacer(modifier = Modifier.width(8.dp))
          Button(
            onClick = {
              if (name.isNotBlank() && phone.isNotBlank()) {
                onSave(
                  customer.copy(
                    name = name.trim(),
                    phone = phone.trim(),
                    email = email.trim(),
                    address = address.trim(),
                    nextDueService = nextDue.trim(),
                    loyaltyTier = tier,
                    customerType = customerType,
                    notes = notes.trim()
                  )
                )
              }
            },
            colors = ButtonDefaults.buttonColors(containerColor = NandhiRed)
          ) { Text("Save", color = Color.White) }
        }
      }
    }
  }
}

@Composable
private fun EditReminderLeadDialog(
  lead: ServiceReminderLead,
  onDismiss: () -> Unit,
  onSave: (ServiceReminderLead) -> Unit
) {
  var name by remember { mutableStateOf(lead.customerName) }
  var phone by remember { mutableStateOf(lead.customerPhone) }
  var vehicle by remember { mutableStateOf(lead.vehicleName) }
  var serviceType by remember { mutableStateOf(lead.serviceType) }
  var dueDate by remember { mutableStateOf(lead.dueDate) }
  var notes by remember { mutableStateOf(lead.followUpNotes ?: "") }
  var status by remember { mutableStateOf(lead.status) }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false)
  ) {
    Card(
      shape = RoundedCornerShape(16.dp),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
      modifier = Modifier.fillMaxWidth(0.92f).imePadding()
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        Text("Edit Service Reminder", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Customer Name *") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Mobile Number *") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = vehicle, onValueChange = { vehicle = it }, label = { Text("Vehicle *") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = serviceType, onValueChange = { serviceType = it }, label = { Text("Service Type *") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = dueDate, onValueChange = { dueDate = it }, label = { Text("Due Date") }, modifier = Modifier.fillMaxWidth())
        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
          listOf(ReminderLeadStatus.DUE, ReminderLeadStatus.DUE_SOON, ReminderLeadStatus.OVERDUE, ReminderLeadStatus.CONTACTED, ReminderLeadStatus.BOOKED, ReminderLeadStatus.DISMISSED).forEach { st ->
            FilterChip(
              selected = status == st,
              onClick = { status = st },
              label = { Text(st.displayName, fontSize = 10.5.sp, maxLines = 1, softWrap = false) }
            )
          }
        }
        OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Follow-up Notes") }, modifier = Modifier.fillMaxWidth())
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
          TextButton(onClick = onDismiss) { Text("Cancel") }
          Spacer(modifier = Modifier.width(8.dp))
          Button(
            onClick = {
              if (name.isNotBlank() && phone.isNotBlank()) {
                onSave(
                  lead.copy(
                    customerName = name.trim(),
                    customerPhone = phone.trim(),
                    vehicleName = vehicle.trim(),
                    serviceType = serviceType.trim(),
                    dueDate = dueDate.trim(),
                    status = status,
                    followUpNotes = notes.trim().ifBlank { null }
                  )
                )
              }
            },
            colors = ButtonDefaults.buttonColors(containerColor = NandhiRed)
          ) { Text("Save", color = Color.White) }
        }
      }
    }
  }
}

@Composable
private fun EditInquiryDialog(
  inquiry: CustomerInquiryLead,
  employees: List<WorkshopEmployee>,
  onDismiss: () -> Unit,
  onSave: (CustomerInquiryLead) -> Unit
) {
  var name by remember { mutableStateOf(inquiry.customerName) }
  var phone by remember { mutableStateOf(inquiry.customerPhone) }
  var vehicle by remember { mutableStateOf(inquiry.vehicleDescription) }
  var service by remember { mutableStateOf(inquiry.serviceRequested) }
  var quote by remember { mutableStateOf(inquiry.estimatedQuote.toString()) }
  var source by remember { mutableStateOf(inquiry.leadSource) }
  var selectedEmployeeId by remember { mutableStateOf(inquiry.assignedEmployeeId) }
  var followUpAt by remember { mutableStateOf(inquiry.nextFollowUpAt) }
  var callNotes by remember { mutableStateOf(inquiry.callNotes) }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false)
  ) {
    Card(
      shape = RoundedCornerShape(16.dp),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
      modifier = Modifier.fillMaxWidth(0.92f).imePadding()
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        Text("Edit Lead / Inquiry", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Customer Name *") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Phone *") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = vehicle, onValueChange = { vehicle = it }, label = { Text("Vehicle Description *") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = service, onValueChange = { service = it }, label = { Text("Service Requested *") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = quote, onValueChange = { quote = it }, label = { Text("Estimated Quote (₹)") }, modifier = Modifier.fillMaxWidth())
        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
          listOf("Walk-in", "Call", "WhatsApp", "Nandhi App", "Referral").forEach { src ->
            FilterChip(
              selected = source == src,
              onClick = { source = src },
              label = { Text(src, fontSize = 11.sp) }
            )
          }
        }
        if (employees.isNotEmpty()) {
          Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            employees.forEach { emp ->
              FilterChip(
                selected = selectedEmployeeId == emp.id,
                onClick = { selectedEmployeeId = emp.id },
                label = { Text(emp.name, fontSize = 10.5.sp) }
              )
            }
          }
        }
        OutlinedTextField(value = followUpAt, onValueChange = { followUpAt = it }, label = { Text("Next Follow-up") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = callNotes, onValueChange = { callNotes = it }, label = { Text("Call Notes") }, modifier = Modifier.fillMaxWidth())
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
          TextButton(onClick = onDismiss) { Text("Cancel") }
          Spacer(modifier = Modifier.width(8.dp))
          Button(
            onClick = {
              if (name.isNotBlank() && phone.isNotBlank()) {
                onSave(
                  inquiry.copy(
                    customerName = name.trim(),
                    customerPhone = phone.trim(),
                    vehicleDescription = vehicle.trim(),
                    serviceRequested = service.trim(),
                    estimatedQuote = quote.toIntOrNull() ?: inquiry.estimatedQuote,
                    leadSource = source,
                    assignedEmployeeId = selectedEmployeeId,
                    nextFollowUpAt = followUpAt.trim(),
                    callNotes = callNotes.trim()
                  )
                )
              }
            },
            colors = ButtonDefaults.buttonColors(containerColor = NandhiRed)
          ) { Text("Save", color = Color.White) }
        }
      }
    }
  }
}

@Composable
private fun CrmKpiCard(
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
    Column(modifier = Modifier.padding(10.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text(
          title,
          fontSize = 10.sp,
          fontWeight = FontWeight.SemiBold,
          color = AutomotiveGray,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f)
        )
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(15.dp))
      }
      Spacer(modifier = Modifier.height(4.dp))
      Text(value, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
  }
}
