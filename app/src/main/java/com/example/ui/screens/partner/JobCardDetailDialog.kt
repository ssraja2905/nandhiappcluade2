package com.example.ui.screens.partner

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ai.NandhiGeminiManager
import com.example.data.model.*
import com.example.ui.theme.*
import com.example.ui.viewmodel.NandhiViewModel
import com.example.util.InvoicePdfGenerator
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.util.Locale

private fun formatINR(amount: Int): String {
  val format = NumberFormat.getCurrencyInstance(Locale("en", "IN"))
  format.maximumFractionDigits = 0
  return format.format(amount)
}

@Composable
fun JobCardDetailDialog(
  jobCardId: String,
  viewModel: NandhiViewModel,
  onDismiss: () -> Unit
) {
  val context = LocalContext.current
  val allJobCards by viewModel.jobCards.collectAsState()
  val jobCard = allJobCards.find { it.id == jobCardId } ?: run {
    onDismiss()
    return
  }

  val estimates by viewModel.estimates.collectAsState()
  val existingEstimate = remember(estimates, jobCard.id) {
    estimates.find { it.jobCardId == jobCard.id }
  }

  val bookings by viewModel.bookings.collectAsState()
  val linkedBooking = remember(bookings, jobCard.bookingId, jobCard.vehicleRegNumber) {
    bookings.find { it.id == jobCard.bookingId || it.vehicle.regNumber == jobCard.vehicleRegNumber }
  }

  val payments by viewModel.payments.collectAsState()
  val invoice = linkedBooking?.invoice

  val invoicePayments = remember(payments, invoice?.invoiceNumber) {
    if (invoice != null) payments.filter { it.invoiceId == invoice.invoiceNumber } else emptyList()
  }

  val inventory by viewModel.inventoryItems.collectAsState()
  val workshop by viewModel.partnerWorkshop.collectAsState()
  val employees by viewModel.workshopEmployees.collectAsState()
  val bays by viewModel.workshopBays.collectAsState()
  val currentRole by viewModel.currentRole.collectAsState()

  var selectedTab by remember { mutableStateOf(0) } // 0: Overview & Workflow, 1: Estimate & Spares, 2: Invoice & Tax, 3: Payments

  // Dialog states
  var showStageReasonDialog by remember { mutableStateOf<JobCardStage?>(null) }
  var stageReasonText by remember { mutableStateOf("") }
  var showAddPartDialog by remember { mutableStateOf(false) }
  var showAddLaborDialog by remember { mutableStateOf(false) }
  var editingPartEntry by remember { mutableStateOf<Pair<Int, JobCardPartItem>?>(null) }
  var deletingPartEntry by remember { mutableStateOf<Pair<Int, JobCardPartItem>?>(null) }
  var editingLaborEntry by remember { mutableStateOf<Pair<Int, JobCardLaborItem>?>(null) }
  var deletingLaborEntry by remember { mutableStateOf<Pair<Int, JobCardLaborItem>?>(null) }
  var showPaymentDialog by remember { mutableStateOf(false) }
  var showAdditionalWorkDialog by remember { mutableStateOf(false) }
  var additionalWorkNote by remember { mutableStateOf("") }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false)
  ) {
    Surface(
      modifier = Modifier
        .fillMaxSize()
        .statusBarsPadding()
        .navigationBarsPadding(),
      color = MaterialTheme.colorScheme.background
    ) {
      Column(modifier = Modifier.fillMaxSize().imePadding()) {
        // Top Bar
        Surface(
          color = MaterialTheme.colorScheme.surface,
          tonalElevation = 3.dp,
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            IconButton(onClick = onDismiss, modifier = Modifier.testTag("close_jc_dialog_btn")) {
              Icon(Icons.Default.Close, contentDescription = "Close")
            }
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "${jobCard.jobCardNumber} • ${jobCard.vehicleRegNumber}",
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp
              )
              Text(
                text = "${jobCard.customerName} (${jobCard.customerPhone})",
                fontSize = 12.sp,
                color = AutomotiveGray
              )
            }
            IconButton(
              onClick = {
                if (invoice != null) {
                  InvoicePdfGenerator.generateAndShareInvoicePdf(context, invoice, jobCard, workshop)
                } else {
                  Toast.makeText(context, "Generate an invoice first to share PDF", Toast.LENGTH_SHORT).show()
                }
              },
              modifier = Modifier.testTag("share_invoice_pdf_btn")
            ) {
              Icon(Icons.Default.Share, contentDescription = "Share Invoice PDF", tint = NandhiRed)
            }
          }
        }

        // Status badges row
        Surface(
          color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 14.dp, vertical = 8.dp)
              .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            // Badge 1: Work Stage
            Surface(
              shape = RoundedCornerShape(6.dp),
              color = when (jobCard.stage) {
                JobCardStage.CLOSED, JobCardStage.DELIVERED -> StatusGreenBg
                JobCardStage.CANCELLED, JobCardStage.REJECTED -> Color(0xFFFEE2E2)
                JobCardStage.QUALITY_CHECK, JobCardStage.READY_FOR_DELIVERY -> Color(0xFFEDE9FE)
                else -> StatusBlueBg
              }
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
              ) {
                Icon(Icons.Default.Build, contentDescription = null, modifier = Modifier.size(12.dp), tint = StatusBlue)
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                  text = "Stage: ${jobCard.stage.displayName}",
                  fontSize = 11.5.sp,
                  fontWeight = FontWeight.Bold,
                  color = when (jobCard.stage) {
                    JobCardStage.CLOSED, JobCardStage.DELIVERED -> StatusGreen
                    JobCardStage.CANCELLED, JobCardStage.REJECTED -> NandhiRed
                    else -> StatusBlue
                  }
                )
              }
            }

            // Badge 2: Approval Status
            Surface(
              shape = RoundedCornerShape(6.dp),
              color = when (jobCard.approvalStatus) {
                JobCardApprovalStatus.APPROVED -> StatusGreenBg
                JobCardApprovalStatus.REJECTED -> Color(0xFFFEE2E2)
                JobCardApprovalStatus.PENDING_CUSTOMER -> StatusOrangeBg
                JobCardApprovalStatus.DRAFT -> Color(0xFFF3F4F6)
              }
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
              ) {
                Icon(Icons.Default.Verified, contentDescription = null, modifier = Modifier.size(12.dp), tint = Color(0xFFD97706))
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                  text = "Estimate: ${jobCard.approvalStatus.displayName}",
                  fontSize = 11.5.sp,
                  fontWeight = FontWeight.Bold,
                  color = when (jobCard.approvalStatus) {
                    JobCardApprovalStatus.APPROVED -> StatusGreen
                    JobCardApprovalStatus.REJECTED -> NandhiRed
                    JobCardApprovalStatus.PENDING_CUSTOMER -> StatusOrange
                    JobCardApprovalStatus.DRAFT -> AutomotiveGray
                  }
                )
              }
            }

            // Badge 3: Payment Status
            Surface(
              shape = RoundedCornerShape(6.dp),
              color = when (jobCard.paymentStatus) {
                JobCardPaymentStatus.PAID -> StatusGreenBg
                JobCardPaymentStatus.PARTIAL -> StatusOrangeBg
                JobCardPaymentStatus.PENDING -> Color(0xFFFEE2E2)
                JobCardPaymentStatus.REFUNDED -> Color(0xFFF3F4F6)
              }
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
              ) {
                Icon(Icons.Default.Payment, contentDescription = null, modifier = Modifier.size(12.dp), tint = NandhiRed)
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                  text = "Payment: ${jobCard.paymentStatus.displayName}",
                  fontSize = 11.5.sp,
                  fontWeight = FontWeight.Bold,
                  color = when (jobCard.paymentStatus) {
                    JobCardPaymentStatus.PAID -> StatusGreen
                    JobCardPaymentStatus.PARTIAL -> StatusOrange
                    JobCardPaymentStatus.PENDING -> NandhiRed
                    JobCardPaymentStatus.REFUNDED -> AutomotiveGray
                  }
                )
              }
            }
          }
        }

        // Additional work alert
        if (jobCard.isAdditionalWorkFlagged) {
          Surface(
            color = Color(0xFFFEF3C7),
            modifier = Modifier.fillMaxWidth()
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically
            ) {
              Icon(Icons.Default.Warning, contentDescription = null, tint = Color(0xFFD97706), modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = "⚠️ Additional Work Flagged: \"${jobCard.additionalWorkNotes}\" — Work must not start until customer approves.",
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFF92400E)
              )
            }
          }
        }

        // Secondary Tabs Row
        ScrollableTabRow(
          selectedTabIndex = selectedTab,
          edgePadding = 12.dp,
          containerColor = MaterialTheme.colorScheme.surface,
          contentColor = NandhiRed,
          modifier = Modifier.fillMaxWidth()
        ) {
          Tab(
            selected = selectedTab == 0,
            onClick = { selectedTab = 0 },
            text = { Text("Overview & Stages", fontWeight = FontWeight.Bold, fontSize = 12.5.sp) }
          )
          Tab(
            selected = selectedTab == 1,
            onClick = { selectedTab = 1 },
            text = { Text("Estimate & Spares (${jobCard.partsUsed.size + jobCard.laborItems.size})", fontWeight = FontWeight.Bold, fontSize = 12.5.sp) }
          )
          Tab(
            selected = selectedTab == 2,
            onClick = { selectedTab = 2 },
            text = { Text("Tax Invoice", fontWeight = FontWeight.Bold, fontSize = 12.5.sp) }
          )
          Tab(
            selected = selectedTab == 3,
            onClick = { selectedTab = 3 },
            text = { Text("Payments (${invoicePayments.size})", fontWeight = FontWeight.Bold, fontSize = 12.5.sp) }
          )
        }

        // Content
        Box(modifier = Modifier.weight(1f)) {
          when (selectedTab) {
            0 -> JobCardOverviewTab(
              jobCard = jobCard,
              employees = employees,
              bays = bays,
              onAdvanceStage = { targetStage ->
                // Check if backward transition or cancellation requires reason
                if (targetStage.stepOrder <= jobCard.stage.stepOrder || targetStage == JobCardStage.CANCELLED || targetStage == JobCardStage.REJECTED) {
                  showStageReasonDialog = targetStage
                } else {
                  viewModel.updateJobCardStage(jobCard.id, targetStage, who = "Service Advisor")
                }
              },
              onFlagAdditionalWork = { showAdditionalWorkDialog = true }
            )
            1 -> JobCardEstimateTab(
              jobCard = jobCard,
              estimate = existingEstimate,
              inventory = inventory,
              viewModel = viewModel,
              onAddPart = { showAddPartDialog = true },
              onEditPart = { idx, item -> editingPartEntry = idx to item },
              onDeletePart = { idx, item -> deletingPartEntry = idx to item },
              onAddLabor = { showAddLaborDialog = true },
              onEditLabor = { idx, item -> editingLaborEntry = idx to item },
              onDeleteLabor = { idx, item -> deletingLaborEntry = idx to item },
              onSendEstimate = { discountAmount ->
                val newVersion = (existingEstimate?.version ?: 0) + 1
                val totals = viewModel.calculateEstimateTotals(
                  labour = jobCard.laborItems,
                  parts = jobCard.partsUsed,
                  discount = discountAmount
                )
                val est = (existingEstimate ?: Estimate(
                  id = "est_${jobCard.id}",
                  jobCardId = jobCard.id
                )).copy(
                  version = newVersion,
                  partItems = jobCard.partsUsed,
                  labourItems = jobCard.laborItems,
                  discount = discountAmount,
                  gstAmount = totals.gstAmount,
                  cgst = totals.cgst,
                  sgst = totals.sgst,
                  igst = totals.igst,
                  total = totals.grandTotal,
                  status = EstimateStatus.SENT
                )
                viewModel.saveEstimate(est, who = "Service Advisor")
                Toast.makeText(context, "Estimate v$newVersion (₹${totals.grandTotal}) sent to customer in-app!", Toast.LENGTH_SHORT).show()
              }
            )
            2 -> JobCardInvoiceTab(
              jobCard = jobCard,
              invoice = invoice,
              onGenerateInvoice = { customerGst, isInterstate ->
                viewModel.generateInvoiceFromJobCard(jobCard.id, customerGst, isInterstate)
              },
              onSharePdf = {
                if (invoice != null) {
                  InvoicePdfGenerator.generateAndShareInvoicePdf(context, invoice, jobCard, workshop)
                }
              }
            )
            3 -> JobCardPaymentsTab(
              jobCard = jobCard,
              invoice = invoice,
              payments = invoicePayments,
              onRecordPayment = { showPaymentDialog = true }
            )
          }
        }
      }
    }
  }

  // Edit Spare Part Dialog
  editingPartEntry?.let { (idx, part) ->
    EditPartInJobDialog(
      part = part,
      onDismiss = { editingPartEntry = null },
      onSave = { updated ->
        val ok = viewModel.updatePartInJobCard(jobCard.id, idx, updated)
        if (ok) {
          Toast.makeText(context, "Updated ${updated.partName} (x${updated.quantity})", Toast.LENGTH_SHORT).show()
          editingPartEntry = null
        } else {
          Toast.makeText(context, "Insufficient inventory stock for increased quantity", Toast.LENGTH_LONG).show()
        }
      }
    )
  }

  // Delete Spare Part Confirmation
  deletingPartEntry?.let { (idx, part) ->
    AlertDialog(
      onDismissRequest = { deletingPartEntry = null },
      title = { Text("Delete Spare Part?", fontWeight = FontWeight.Bold) },
      text = {
        Text("Remove '${part.partName}' (Qty ${part.quantity}, ${formatINR(part.totalPrice)}) from this Job Card? Stock will be restored automatically.")
      },
      confirmButton = {
        Button(
          onClick = {
            viewModel.removePartFromJobCard(jobCard.id, idx)
            Toast.makeText(context, "Removed ${part.partName}", Toast.LENGTH_SHORT).show()
            deletingPartEntry = null
          },
          colors = ButtonDefaults.buttonColors(containerColor = NandhiRed),
          modifier = Modifier.testTag("confirm_delete_part_btn")
        ) {
          Text("Delete", color = Color.White)
        }
      },
      dismissButton = {
        TextButton(onClick = { deletingPartEntry = null }) { Text("Cancel") }
      }
    )
  }

  // Edit Labour Operation Dialog
  editingLaborEntry?.let { (idx, labor) ->
    EditLaborInJobDialog(
      labor = labor,
      onDismiss = { editingLaborEntry = null },
      onSave = { updated ->
        viewModel.updateLaborInJobCard(jobCard.id, idx, updated)
        Toast.makeText(context, "Updated ${updated.description}", Toast.LENGTH_SHORT).show()
        editingLaborEntry = null
      }
    )
  }

  // Delete Labour Operation Confirmation
  deletingLaborEntry?.let { (idx, labor) ->
    AlertDialog(
      onDismissRequest = { deletingLaborEntry = null },
      title = { Text("Delete Labour Charge?", fontWeight = FontWeight.Bold) },
      text = {
        Text("Remove '${labor.description}' (${formatINR(labor.charge)}) from this Job Card?")
      },
      confirmButton = {
        Button(
          onClick = {
            viewModel.removeLaborFromJobCard(jobCard.id, idx)
            Toast.makeText(context, "Removed ${labor.description}", Toast.LENGTH_SHORT).show()
            deletingLaborEntry = null
          },
          colors = ButtonDefaults.buttonColors(containerColor = NandhiRed),
          modifier = Modifier.testTag("confirm_delete_labor_btn")
        ) {
          Text("Delete", color = Color.White)
        }
      },
      dismissButton = {
        TextButton(onClick = { deletingLaborEntry = null }) { Text("Cancel") }
      }
    )
  }

  // Reason dialog for backward transition or cancellation
  if (showStageReasonDialog != null) {
    val target = showStageReasonDialog!!
    AlertDialog(
      onDismissRequest = { showStageReasonDialog = null },
      title = { Text("Stage Change Reason Required", fontWeight = FontWeight.Bold) },
      text = {
        Column(
          modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding(),
          verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Text("Moving to '${target.displayName}' requires a mandatory reason for the audit trail:")
          OutlinedTextField(
            value = stageReasonText,
            onValueChange = { stageReasonText = it },
            placeholder = { Text("e.g. Quality check re-inspection, customer requested scope change") },
            modifier = Modifier.fillMaxWidth().testTag("stage_change_reason_input")
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            if (stageReasonText.isNotBlank()) {
              viewModel.updateJobCardStage(jobCard.id, target, reason = stageReasonText.trim(), who = "Service Advisor")
              showStageReasonDialog = null
              stageReasonText = ""
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = NandhiRed)
        ) {
          Text("Confirm Transition")
        }
      },
      dismissButton = {
        TextButton(onClick = { showStageReasonDialog = null }) { Text("Cancel") }
      }
    )
  }

  // Add Part Modal
  if (showAddPartDialog) {
    AddPartToJobDialog(
      inventory = inventory,
      onDismiss = { showAddPartDialog = false },
      onConfirm = { partItem ->
        val success = viewModel.addPartToJobCard(jobCard.id, partItem)
        if (!success) {
          Toast.makeText(context, "Insufficient stock! Workshop policy blocks negative inventory.", Toast.LENGTH_LONG).show()
        } else {
          showAddPartDialog = false
        }
      }
    )
  }

  // Add Labor Modal
  if (showAddLaborDialog) {
    AddLaborToJobDialog(
      onDismiss = { showAddLaborDialog = false },
      onConfirm = { laborItem ->
        viewModel.addLaborToJobCard(jobCard.id, laborItem)
        showAddLaborDialog = false
      }
    )
  }

  // Flag Additional Work Modal
  if (showAdditionalWorkDialog) {
    AlertDialog(
      onDismissRequest = { showAdditionalWorkDialog = false },
      title = { Text("Flag Additional Work Required", fontWeight = FontWeight.Bold) },
      text = {
        Column(
          modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding(),
          verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Text("Detail the extra findings / parts discovered during bay inspection:")
          OutlinedTextField(
            value = additionalWorkNote,
            onValueChange = { additionalWorkNote = it },
            placeholder = { Text("e.g. Front brake pad worn to 2mm, disc rotor skim needed") },
            modifier = Modifier.fillMaxWidth().testTag("additional_work_input")
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            if (additionalWorkNote.isNotBlank()) {
              viewModel.flagAdditionalWork(jobCard.id, additionalWorkNote.trim())
              showAdditionalWorkDialog = false
              additionalWorkNote = ""
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = NandhiRed)
        ) {
          Text("Flag Work")
        }
      },
      dismissButton = {
        TextButton(onClick = { showAdditionalWorkDialog = false }) { Text("Cancel") }
      }
    )
  }

  // Payment Modal
  if (showPaymentDialog && invoice != null) {
    RecordPaymentModal(
      invoice = invoice,
      currentRole = currentRole,
      onDismiss = { showPaymentDialog = false },
      onSave = { payment, reason ->
        val error = viewModel.recordPayment(payment, reason = reason)
        if (error != null) {
          Toast.makeText(context, error, Toast.LENGTH_LONG).show()
        } else {
          showPaymentDialog = false
        }
      }
    )
  }
}

// Overview and workflow tab
@Composable
private fun JobCardOverviewTab(
  jobCard: JobCard,
  employees: List<WorkshopEmployee>,
  bays: List<WorkshopBay>,
  onAdvanceStage: (JobCardStage) -> Unit,
  onFlagAdditionalWork: () -> Unit
) {
  val validNextStages = remember(jobCard.stage) {
    when (jobCard.stage) {
      JobCardStage.DRAFT -> listOf(JobCardStage.CHECK_IN, JobCardStage.CANCELLED)
      JobCardStage.CHECK_IN -> listOf(JobCardStage.INSPECTION, JobCardStage.CANCELLED)
      JobCardStage.INSPECTION -> listOf(JobCardStage.ESTIMATE_PREPARED, JobCardStage.CANCELLED)
      JobCardStage.ESTIMATE_PREPARED -> listOf(JobCardStage.AWAITING_CUSTOMER_APPROVAL, JobCardStage.CANCELLED)
      JobCardStage.AWAITING_CUSTOMER_APPROVAL -> listOf(JobCardStage.APPROVED, JobCardStage.REJECTED, JobCardStage.CANCELLED)
      JobCardStage.APPROVED, JobCardStage.APPROVED_ESTIMATE -> listOf(JobCardStage.IN_PROGRESS, JobCardStage.CANCELLED)
      JobCardStage.IN_PROGRESS, JobCardStage.SPARES_FITTED -> listOf(JobCardStage.QUALITY_CHECK, JobCardStage.CANCELLED)
      JobCardStage.QUALITY_CHECK -> listOf(JobCardStage.READY_FOR_DELIVERY, JobCardStage.IN_PROGRESS, JobCardStage.CANCELLED)
      JobCardStage.READY_FOR_DELIVERY -> listOf(JobCardStage.DELIVERED, JobCardStage.CANCELLED)
      JobCardStage.DELIVERED -> listOf(JobCardStage.CLOSED)
      JobCardStage.CLOSED, JobCardStage.CANCELLED, JobCardStage.REJECTED -> emptyList()
    }
  }

  val assignedTech = employees.find { it.id == jobCard.technicianId || it.name.equals(jobCard.assignedTechnician, ignoreCase = true) }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp)
  ) {
    // Stage Progression Actions
    if (validNextStages.isNotEmpty()) {
      item {
        Card(
          shape = RoundedCornerShape(14.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
          Column(modifier = Modifier.padding(14.dp)) {
            Text("Workflow Progression", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Spacer(modifier = Modifier.height(8.dp))
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              validNextStages.forEach { next ->
                Button(
                  onClick = { onAdvanceStage(next) },
                  colors = ButtonDefaults.buttonColors(
                    containerColor = if (next == JobCardStage.CANCELLED || next == JobCardStage.REJECTED) Color(0xFFDC2626) else NandhiRed
                  ),
                  shape = RoundedCornerShape(8.dp),
                  modifier = Modifier.testTag("advance_stage_${next.name}")
                ) {
                  Text("→ Move to ${next.displayName}", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
              }
            }
          }
        }
      }
    }

    // Check-in details card
    item {
      Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Vehicle Check-in & Intake Audit", fontWeight = FontWeight.Bold, fontSize = 14.sp)
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Odometer Reading:", fontSize = 12.sp, color = AutomotiveGray)
            Text("${jobCard.odometerKm} KM", fontWeight = FontWeight.Bold, fontSize = 13.sp)
          }
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Fuel Level:", fontSize = 12.sp, color = AutomotiveGray)
            Text(jobCard.fuelLevel, fontWeight = FontWeight.Bold, fontSize = 13.sp)
          }
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Assigned Bay:", fontSize = 12.sp, color = AutomotiveGray)
            Text(jobCard.assignedBay, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
          }
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Assigned Technician:", fontSize = 12.sp, color = AutomotiveGray)
            Text(jobCard.assignedTechnician, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = StatusBlue)
          }

          Spacer(modifier = Modifier.height(4.dp))
          Text("Customer Complaints:", fontSize = 12.sp, fontWeight = FontWeight.Bold)
          Surface(
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            modifier = Modifier.fillMaxWidth()
          ) {
            Text(
              text = jobCard.customerComplaints,
              fontSize = 12.5.sp,
              modifier = Modifier.padding(10.dp)
            )
          }

          // Condition checklist
          Spacer(modifier = Modifier.height(6.dp))
          Text("Intake Condition Checklist:", fontSize = 12.sp, fontWeight = FontWeight.Bold)
          val checklistItems = listOf(
            "Scratches & Dents Inspected" to jobCard.scratchesReport.isNotBlank(),
            "Spare Wheel Present" to jobCard.spareWheelPresent,
            "Toolkit & Jack Present" to jobCard.toolkitPresent,
            "Floor Mats & Interior Checked" to jobCard.floorMatsPresent,
            "Audio / Dashcam Present" to jobCard.musicSystemPresent
          )
          checklistItems.forEach { (label, present) ->
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Text(label, fontSize = 12.sp, color = AutomotiveGray)
              Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                  if (present) Icons.Default.CheckCircle else Icons.Default.Cancel,
                  contentDescription = null,
                  tint = if (present) StatusGreen else AutomotiveGray,
                  modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(if (present) "OK / Recorded" else "Missing / None", fontSize = 11.sp, fontWeight = FontWeight.Medium)
              }
            }
          }
        }
      }
    }

    // Technician bay assignment and workload
    item {
      Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Technician Bay Actions", fontWeight = FontWeight.Bold, fontSize = 14.sp)
          if (assignedTech != null) {
            Text("Advisor: ${jobCard.serviceAdvisorName} • Technician: ${assignedTech.name} (${assignedTech.role.displayName})", fontSize = 12.sp, color = StatusBlue)
          }
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            OutlinedButton(
              onClick = onFlagAdditionalWork,
              shape = RoundedCornerShape(8.dp),
              modifier = Modifier.weight(1f).testTag("flag_additional_work_btn")
            ) {
              Icon(Icons.Default.Flag, contentDescription = null, modifier = Modifier.size(14.dp), tint = Color(0xFFD97706))
              Spacer(modifier = Modifier.width(4.dp))
              Text("Flag Extra Work", fontSize = 11.5.sp)
            }
          }
        }
      }
    }

    // Stage History Audit Trail
    if (jobCard.stageHistory.isNotEmpty()) {
      item {
        Text("Stage History Audit Log", fontWeight = FontWeight.Bold, fontSize = 14.sp)
      }
      items(jobCard.stageHistory) { h ->
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = MaterialTheme.colorScheme.surface,
          border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.15f)),
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(
            modifier = Modifier.padding(10.dp).fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            Column {
              Text("Stage: ${h.stage.displayName}", fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
              if (h.reason.isNotBlank()) {
                Text("Reason: ${h.reason}", fontSize = 11.5.sp, color = AutomotiveGray)
              }
            }
            Column(horizontalAlignment = Alignment.End) {
              Text(h.changedBy, fontSize = 11.5.sp, color = StatusBlue)
              Text(h.changedAt, fontSize = 10.5.sp, color = AutomotiveGray)
            }
          }
        }
      }
    }
  }
}

// Estimate and spares tab
@Composable
private fun JobCardEstimateTab(
  jobCard: JobCard,
  estimate: Estimate?,
  inventory: List<SparePartInventoryItem>,
  viewModel: NandhiViewModel,
  onAddPart: () -> Unit,
  onEditPart: (Int, JobCardPartItem) -> Unit,
  onDeletePart: (Int, JobCardPartItem) -> Unit,
  onAddLabor: () -> Unit,
  onEditLabor: (Int, JobCardLaborItem) -> Unit,
  onDeleteLabor: (Int, JobCardLaborItem) -> Unit,
  onSendEstimate: (Int) -> Unit
) {
  val coroutineScope = rememberCoroutineScope()
  var showAiEstimateDialog by remember { mutableStateOf(false) }
  var aiEstimateLoading by remember { mutableStateOf(false) }
  var aiEstimateResult by remember { mutableStateOf<String?>(null) }
  var aiEstimateError by remember { mutableStateOf<String?>(null) }

  var discountStr by remember { mutableStateOf((estimate?.discount ?: 0).toString()) }
  val discount = discountStr.toIntOrNull() ?: 0
  val totals = viewModel.calculateEstimateTotals(
    labour = jobCard.laborItems,
    parts = jobCard.partsUsed,
    discount = discount
  )

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp)
  ) {
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Column {
          Text("Estimate v${estimate?.version ?: 1}", fontWeight = FontWeight.Bold, fontSize = 15.sp)
          Text("Status: ${estimate?.status?.displayName ?: "Draft"}", fontSize = 12.sp, color = StatusBlue)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
          OutlinedButton(
            onClick = {
              showAiEstimateDialog = true
              aiEstimateLoading = true
              aiEstimateResult = null
              aiEstimateError = null
              coroutineScope.launch {
                try {
                  val res = NandhiGeminiManager.generateJobCardEstimate(
                    vehicleInfo = "${jobCard.vehicleModel} (${jobCard.vehicleRegNumber})",
                    customerComplaints = jobCard.customerComplaints.ifBlank { "General maintenance, parts wear and safety inspection" }
                  )
                  aiEstimateResult = res
                } catch (e: Exception) {
                  aiEstimateError = e.localizedMessage ?: "Failed to generate estimate"
                } finally {
                  aiEstimateLoading = false
                }
              }
            },
            colors = ButtonDefaults.outlinedButtonColors(contentColor = NandhiRed),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.testTag("ai_estimate_btn")
          ) {
            Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(14.dp), tint = NandhiRed)
            Spacer(modifier = Modifier.width(4.dp))
            Text("AI Estimate", fontSize = 12.sp, fontWeight = FontWeight.Bold)
          }

          Button(
            onClick = { onSendEstimate(discount) },
            colors = ButtonDefaults.buttonColors(containerColor = NandhiRed),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.testTag("send_estimate_btn")
          ) {
            Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(14.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Send", fontSize = 12.sp, fontWeight = FontWeight.Bold)
          }
        }
      }
    }

    // Parts List
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text("Spare Parts & Consumables (${jobCard.partsUsed.size})", fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
        OutlinedButton(
          onClick = onAddPart,
          shape = RoundedCornerShape(6.dp),
          contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
          modifier = Modifier.testTag("add_part_line_btn")
        ) {
          Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(13.dp))
          Spacer(modifier = Modifier.width(2.dp))
          Text("+ Add Part", fontSize = 11.sp)
        }
      }
    }

    if (jobCard.partsUsed.isEmpty()) {
      item {
        Surface(
          shape = RoundedCornerShape(8.dp),
          color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
          modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
        ) {
          Text("No parts added yet. Tap '+ Add Part' to pick from stock.", fontSize = 12.sp, color = AutomotiveGray, modifier = Modifier.padding(12.dp))
        }
      }
    }

    itemsIndexed(jobCard.partsUsed) { index, p ->
      Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.15f)),
        modifier = Modifier.fillMaxWidth()
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp).fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Column(modifier = Modifier.weight(1f).padding(end = 6.dp)) {
            Text(p.partName, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
            Text("HSN: ${p.hsnSac} • Qty: ${p.quantity} @ ₹${p.unitPrice}", fontSize = 11.5.sp, color = AutomotiveGray)
          }
          Row(verticalAlignment = Alignment.CenterVertically) {
            Text(formatINR(p.totalPrice), fontWeight = FontWeight.Bold, fontSize = 13.sp)
            IconButton(
              onClick = { onEditPart(index, p) },
              modifier = Modifier.size(34.dp).testTag("edit_part_btn_$index")
            ) {
              Icon(Icons.Default.Edit, contentDescription = "Edit Part", tint = Color(0xFFD97706), modifier = Modifier.size(17.dp))
            }
            IconButton(
              onClick = { onDeletePart(index, p) },
              modifier = Modifier.size(34.dp).testTag("delete_part_btn_$index")
            ) {
              Icon(Icons.Default.DeleteOutline, contentDescription = "Delete Part", tint = NandhiRed, modifier = Modifier.size(18.dp))
            }
          }
        }
      }
    }

    // Labour List
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text("Labour & Service Operations (${jobCard.laborItems.size})", fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
        OutlinedButton(
          onClick = onAddLabor,
          shape = RoundedCornerShape(6.dp),
          contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
          modifier = Modifier.testTag("add_labor_line_btn")
        ) {
          Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(13.dp))
          Spacer(modifier = Modifier.width(2.dp))
          Text("+ Add Labour", fontSize = 11.sp)
        }
      }
    }

    if (jobCard.laborItems.isEmpty()) {
      item {
        Surface(
          shape = RoundedCornerShape(8.dp),
          color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
          modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
        ) {
          Text("No labour operations added yet.", fontSize = 12.sp, color = AutomotiveGray, modifier = Modifier.padding(12.dp))
        }
      }
    }

    itemsIndexed(jobCard.laborItems) { index, l ->
      Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.15f)),
        modifier = Modifier.fillMaxWidth()
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp).fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Column(modifier = Modifier.weight(1f).padding(end = 6.dp)) {
            Text(l.description, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
            Text("SAC: ${l.hsnSac} • ${l.hours} Hrs", fontSize = 11.5.sp, color = AutomotiveGray)
          }
          Row(verticalAlignment = Alignment.CenterVertically) {
            Text(formatINR(l.charge), fontWeight = FontWeight.Bold, fontSize = 13.sp)
            IconButton(
              onClick = { onEditLabor(index, l) },
              modifier = Modifier.size(34.dp).testTag("edit_labor_btn_$index")
            ) {
              Icon(Icons.Default.Edit, contentDescription = "Edit Labour", tint = Color(0xFFD97706), modifier = Modifier.size(17.dp))
            }
            IconButton(
              onClick = { onDeleteLabor(index, l) },
              modifier = Modifier.size(34.dp).testTag("delete_labor_btn_$index")
            ) {
              Icon(Icons.Default.DeleteOutline, contentDescription = "Delete Labour", tint = NandhiRed, modifier = Modifier.size(18.dp))
            }
          }
        }
      }
    }

    // Estimate Total Card (Computed in Repository)
    item {
      Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text("Estimate Breakdown (Repository Computed)", fontWeight = FontWeight.Bold, fontSize = 13.5.sp)

          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Parts Subtotal:", fontSize = 12.sp, color = AutomotiveGray)
            Text(formatINR(totals.partsTotal), fontSize = 12.sp)
          }
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Labour Subtotal:", fontSize = 12.sp, color = AutomotiveGray)
            Text(formatINR(totals.labourTotal), fontSize = 12.sp)
          }

          // Discount row
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Text("Discount (₹):", fontSize = 12.sp, color = AutomotiveGray)
            OutlinedTextField(
              value = discountStr,
              onValueChange = { discountStr = it },
              singleLine = true,
              modifier = Modifier.width(110.dp)
            )
          }

          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Taxable Subtotal:", fontSize = 12.sp, color = AutomotiveGray)
            Text(formatINR(totals.subtotal), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
          }

          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("GST (18% Split: CGST 9% + SGST 9%):", fontSize = 12.sp, color = AutomotiveGray)
            Text("${formatINR(totals.cgst)} + ${formatINR(totals.sgst)}", fontSize = 12.sp)
          }
          HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Total Estimated Amount:", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text(formatINR(totals.grandTotal), fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = StatusGreen)
          }
        }
      }
    }
  }

  if (showAiEstimateDialog) {
    AlertDialog(
      onDismissRequest = { showAiEstimateDialog = false },
      icon = {
        Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = NandhiRed, modifier = Modifier.size(28.dp))
      },
      title = {
        Text("Gemini AI Job Card Estimate", fontWeight = FontWeight.Bold, fontSize = 16.sp)
      },
      text = {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 350.dp)
            .verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          Text(
            text = "Vehicle: ${jobCard.vehicleModel} • ${jobCard.vehicleRegNumber}",
            fontWeight = FontWeight.SemiBold,
            fontSize = 12.5.sp,
            color = StatusBlue
          )
          if (aiEstimateLoading) {
            Box(
              modifier = Modifier
                .fillMaxWidth()
                .padding(32.dp),
              contentAlignment = Alignment.Center
            ) {
              Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CircularProgressIndicator(color = NandhiRed, modifier = Modifier.size(36.dp))
                Text("Analyzing vehicle & generating estimate...", fontSize = 12.sp, color = AutomotiveGray)
              }
            }
          } else if (aiEstimateError != null) {
            Text(
              text = "Error: $aiEstimateError",
              color = Color(0xFFDC2626),
              fontSize = 12.sp
            )
          } else if (aiEstimateResult != null) {
            Surface(
              shape = RoundedCornerShape(8.dp),
              color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
              modifier = Modifier.fillMaxWidth()
            ) {
              Text(
                text = aiEstimateResult ?: "",
                fontSize = 12.5.sp,
                lineHeight = 18.sp,
                modifier = Modifier.padding(12.dp)
              )
            }
          }
        }
      },
      confirmButton = {
        Button(
          onClick = { showAiEstimateDialog = false },
          colors = ButtonDefaults.buttonColors(containerColor = NandhiRed),
          shape = RoundedCornerShape(8.dp)
        ) {
          Text("Done", fontWeight = FontWeight.Bold)
        }
      }
    )
  }
}

// Invoice and tax billing tab
@Composable
private fun JobCardInvoiceTab(
  jobCard: JobCard,
  invoice: Invoice?,
  onGenerateInvoice: (String, Boolean) -> Unit,
  onSharePdf: () -> Unit
) {
  var customerGst by remember { mutableStateOf("") }
  var isInterstate by remember { mutableStateOf(false) }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp)
  ) {
    if (invoice == null) {
      item {
        Card(
          shape = RoundedCornerShape(14.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Generate Tax Invoice", fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Text("Compiles all approved estimate and fitted spare parts into a GST invoice.", fontSize = 12.sp, color = AutomotiveGray)

            OutlinedTextField(
              value = customerGst,
              onValueChange = { customerGst = it },
              label = { Text("Customer GSTIN (Optional B2B)") },
              modifier = Modifier.fillMaxWidth()
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
              Checkbox(checked = isInterstate, onCheckedChange = { isInterstate = it })
              Spacer(modifier = Modifier.width(4.dp))
              Text("Interstate supply (Charge IGST 18% instead of CGST+SGST)", fontSize = 12.5.sp)
            }

            Button(
              onClick = { onGenerateInvoice(customerGst.trim(), isInterstate) },
              colors = ButtonDefaults.buttonColors(containerColor = StatusGreen),
              shape = RoundedCornerShape(8.dp),
              modifier = Modifier.fillMaxWidth().testTag("generate_invoice_btn")
            ) {
              Icon(Icons.Default.Receipt, contentDescription = null, modifier = Modifier.size(15.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Generate Tax Invoice", fontWeight = FontWeight.Bold)
            }
          }
        }
      }
    } else {
      item {
        Card(
          shape = RoundedCornerShape(14.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Column {
                Text("Tax Invoice #${invoice.invoiceNumber}", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                Text("Date: ${invoice.date}", fontSize = 11.5.sp, color = AutomotiveGray)
              }
              Surface(
                shape = RoundedCornerShape(6.dp),
                color = if (invoice.isPaid) StatusGreenBg else Color(0xFFFEE2E2)
              ) {
                Text(
                  text = if (invoice.isPaid) "PAID" else "PAYMENT DUE",
                  fontSize = 11.sp,
                  fontWeight = FontWeight.Bold,
                  color = if (invoice.isPaid) StatusGreen else NandhiRed,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
              }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
              Text("Workshop GSTIN:", fontSize = 12.sp, color = AutomotiveGray)
              Text(invoice.workshopGstin, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
            }
            if (invoice.customerGstin.isNotBlank()) {
              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Customer GSTIN:", fontSize = 12.sp, color = AutomotiveGray)
                Text(invoice.customerGstin, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
              }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
              Text("Parts Subtotal:", fontSize = 12.sp, color = AutomotiveGray)
              Text(formatINR(invoice.partsTotal), fontSize = 12.sp)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
              Text("Labour Subtotal:", fontSize = 12.sp, color = AutomotiveGray)
              Text(formatINR(invoice.labourTotal), fontSize = 12.sp)
            }
            if (invoice.igst > 0) {
              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("IGST (18%):", fontSize = 12.sp, color = AutomotiveGray)
                Text(formatINR(invoice.igst), fontSize = 12.sp)
              }
            } else {
              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("CGST (9%) + SGST (9%):", fontSize = 12.sp, color = AutomotiveGray)
                Text("${formatINR(invoice.cgst)} + ${formatINR(invoice.sgst)}", fontSize = 12.sp)
              }
            }
            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
              Text("Grand Total:", fontWeight = FontWeight.Bold, fontSize = 14.sp)
              Text(formatINR(invoice.grandTotal), fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = StatusBlue)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
              Text("Amount Paid:", fontSize = 12.5.sp, color = StatusGreen)
              Text(formatINR(invoice.paidAmount), fontWeight = FontWeight.Bold, fontSize = 13.sp, color = StatusGreen)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
              Text("Balance Due:", fontSize = 12.5.sp, color = NandhiRed)
              Text(formatINR(invoice.balanceAmount), fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, color = NandhiRed)
            }

            Spacer(modifier = Modifier.height(6.dp))
            Button(
              onClick = onSharePdf,
              colors = ButtonDefaults.buttonColors(containerColor = NandhiRed),
              shape = RoundedCornerShape(8.dp),
              modifier = Modifier.fillMaxWidth().testTag("print_invoice_pdf_btn")
            ) {
              Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Generate & Share PDF Bill", fontWeight = FontWeight.Bold)
            }
          }
        }
      }
    }

    // GST compliance note
    item {
      Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(modifier = Modifier.padding(12.dp)) {
          Text("Tax Compliance Notice:", fontWeight = FontWeight.Bold, fontSize = 11.5.sp, color = AutomotiveGray)
          Text(
            text = "Automated tax invoice generated by NandhiApp suite. Please verify all HSN/SAC codes and tax returns with your Chartered Accountant (CA).",
            fontSize = 11.5.sp,
            color = AutomotiveGray
          )
        }
      }
    }
  }
}

// Payments tab
@Composable
private fun JobCardPaymentsTab(
  jobCard: JobCard,
  invoice: Invoice?,
  payments: List<Payment>,
  onRecordPayment: () -> Unit
) {
  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp)
  ) {
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Column {
          Text("Payment Transactions", fontWeight = FontWeight.Bold, fontSize = 15.sp)
          if (invoice != null) {
            Text("Balance Due: ${formatINR(invoice.balanceAmount)}", fontSize = 12.sp, color = if (invoice.balanceAmount > 0) NandhiRed else StatusGreen, fontWeight = FontWeight.Bold)
          }
        }
        if (invoice != null && invoice.balanceAmount > 0) {
          Button(
            onClick = onRecordPayment,
            colors = ButtonDefaults.buttonColors(containerColor = NandhiRed),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.testTag("record_payment_btn")
          ) {
            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(14.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Record Payment", fontSize = 12.sp, fontWeight = FontWeight.Bold)
          }
        }
      }
    }

    if (payments.isEmpty()) {
      item {
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
          modifier = Modifier.fillMaxWidth()
        ) {
          Text(
            text = if (invoice == null) "Generate an invoice to start recording advance and final payments." else "No payment entries recorded yet.",
            fontSize = 12.sp,
            color = AutomotiveGray,
            modifier = Modifier.padding(16.dp)
          )
        }
      }
    }

    items(payments) { p ->
      Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.15f)),
        modifier = Modifier.fillMaxWidth()
      ) {
        Row(
          modifier = Modifier.padding(12.dp).fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Column {
            Text("${p.type.displayName} via ${p.method.displayName}", fontWeight = FontWeight.Bold, fontSize = 13.sp)
            Text("Ref: ${p.reference.ifBlank { "Cash Desk" }} • ${p.receivedAt}", fontSize = 11.5.sp, color = AutomotiveGray)
            if (p.notes.isNotBlank()) {
              Text("Note: ${p.notes}", fontSize = 11.sp, color = AutomotiveGray)
            }
          }
          Text(
            text = formatINR(p.amount),
            fontWeight = FontWeight.ExtraBold,
            fontSize = 14.sp,
            color = if (p.type == PaymentType.REFUND) NandhiRed else StatusGreen
          )
        }
      }
    }
  }
}

// Helper dialogs
@Composable
private fun AddPartToJobDialog(
  inventory: List<SparePartInventoryItem>,
  onDismiss: () -> Unit,
  onConfirm: (JobCardPartItem) -> Unit
) {
  var selectedPart by remember { mutableStateOf(inventory.firstOrNull()) }
  var quantityStr by remember { mutableStateOf("1") }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false)
  ) {
    Card(
      shape = RoundedCornerShape(16.dp),
      modifier = Modifier.fillMaxWidth(0.92f).imePadding()
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Text("Add Spare Part to Job Card", fontWeight = FontWeight.Bold, fontSize = 16.sp)

        Text("Select Part from Stock:", fontSize = 12.sp, color = AutomotiveGray)
        inventory.forEach { part ->
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .clickable { selectedPart = part }
              .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            RadioButton(selected = selectedPart?.id == part.id, onClick = { selectedPart = part })
            Spacer(modifier = Modifier.width(4.dp))
            Column {
              Text(part.name, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
              Text("Stock: ${part.stockQuantity} | ₹${part.sellingPrice}", fontSize = 11.5.sp, color = AutomotiveGray)
            }
          }
        }

        OutlinedTextField(
          value = quantityStr,
          onValueChange = { quantityStr = it },
          label = { Text("Quantity") },
          modifier = Modifier.fillMaxWidth()
        )

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
          TextButton(onClick = onDismiss) { Text("Cancel") }
          Spacer(modifier = Modifier.width(8.dp))
          Button(
            onClick = {
              val part = selectedPart ?: return@Button
              val qty = quantityStr.toIntOrNull() ?: 1
              onConfirm(
                JobCardPartItem(
                  partId = part.id,
                  partName = part.name,
                  quantity = qty,
                  unitPrice = part.sellingPrice,
                  gstRate = 18,
                  hsnSac = "8708"
                )
              )
            },
            colors = ButtonDefaults.buttonColors(containerColor = NandhiRed)
          ) {
            Text("Issue Part")
          }
        }
      }
    }
  }
}

@Composable
private fun AddLaborToJobDialog(
  onDismiss: () -> Unit,
  onConfirm: (JobCardLaborItem) -> Unit
) {
  var desc by remember { mutableStateOf("") }
  var hoursStr by remember { mutableStateOf("1.0") }
  var chargeStr by remember { mutableStateOf("500") }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false)
  ) {
    Card(
      shape = RoundedCornerShape(16.dp),
      modifier = Modifier.fillMaxWidth(0.92f).imePadding()
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Text("Add Labour Operation", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Operation Description") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = hoursStr, onValueChange = { hoursStr = it }, label = { Text("Hours") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = chargeStr, onValueChange = { chargeStr = it }, label = { Text("Labour Charge (₹)") }, modifier = Modifier.fillMaxWidth())

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
          TextButton(onClick = onDismiss) { Text("Cancel") }
          Spacer(modifier = Modifier.width(8.dp))
          Button(
            onClick = {
              if (desc.isNotBlank()) {
                onConfirm(
                  JobCardLaborItem(
                    description = desc.trim(),
                    hours = hoursStr.toDoubleOrNull() ?: 1.0,
                    charge = chargeStr.toIntOrNull() ?: 500,
                    gstRate = 18,
                    hsnSac = "9987"
                  )
                )
              }
            },
            colors = ButtonDefaults.buttonColors(containerColor = NandhiRed)
          ) {
            Text("Add Labour")
          }
        }
      }
    }
  }
}

@Composable
private fun RecordPaymentModal(
  invoice: Invoice,
  currentRole: UserRole,
  onDismiss: () -> Unit,
  onSave: (Payment, String) -> Unit
) {
  var amountStr by remember { mutableStateOf(invoice.balanceAmount.toString()) }
  var method by remember { mutableStateOf(PaymentMethod.UPI) }
  var type by remember { mutableStateOf(PaymentType.FINAL) }
  var reference by remember { mutableStateOf("") }
  var reason by remember { mutableStateOf("") }
  val idempotencyKey = remember { "idemp_${invoice.invoiceNumber}_${System.currentTimeMillis()}" }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false)
  ) {
    Card(
      shape = RoundedCornerShape(16.dp),
      modifier = Modifier.fillMaxWidth(0.92f).imePadding()
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Text("Record Payment Receipt", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        Text("Invoice Balance: ${formatINR(invoice.balanceAmount)}", fontSize = 12.sp, color = AutomotiveGray)

        OutlinedTextField(
          value = amountStr,
          onValueChange = { amountStr = it },
          label = { Text("Payment Amount (₹) *") },
          modifier = Modifier.fillMaxWidth()
        )

        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          PaymentMethod.values().forEach { m ->
            FilterChip(
              selected = method == m,
              onClick = { method = m },
              label = { Text(m.displayName, fontSize = 11.sp) }
            )
          }
        }

        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          PaymentType.values().forEach { t ->
            FilterChip(
              selected = type == t,
              onClick = { type = t },
              label = { Text(t.displayName, fontSize = 11.sp) }
            )
          }
        }

        OutlinedTextField(
          value = reference,
          onValueChange = { reference = it },
          label = { Text("Reference # / UPI Ref (Optional)") },
          modifier = Modifier.fillMaxWidth()
        )

        if (type == PaymentType.REFUND || type == PaymentType.CREDIT_NOTE) {
          OutlinedTextField(
            value = reason,
            onValueChange = { reason = it },
            label = { Text("Mandatory Reason for Refund / Credit Note *") },
            modifier = Modifier.fillMaxWidth()
          )
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
          TextButton(onClick = onDismiss) { Text("Cancel") }
          Spacer(modifier = Modifier.width(8.dp))
          Button(
            onClick = {
              val amt = amountStr.toIntOrNull() ?: 0
              if (amt > 0) {
                val now = java.text.SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(java.util.Date())
                val payment = Payment(
                  id = "pay_${System.currentTimeMillis()}",
                  invoiceId = invoice.invoiceNumber,
                  amount = amt,
                  method = method,
                  type = type,
                  reference = reference.trim(),
                  receivedAt = now,
                  receivedBy = "Cash Desk",
                  notes = reason.trim(),
                  idempotencyKey = idempotencyKey
                )
                onSave(payment, reason)
              }
            },
            colors = ButtonDefaults.buttonColors(containerColor = NandhiRed)
          ) {
            Text("Save Payment")
          }
        }
      }
    }
  }
}

@Composable
private fun EditPartInJobDialog(
  part: JobCardPartItem,
  onDismiss: () -> Unit,
  onSave: (JobCardPartItem) -> Unit
) {
  var name by remember { mutableStateOf(part.partName) }
  var qtyStr by remember { mutableStateOf(part.quantity.toString()) }
  var unitPriceStr by remember { mutableStateOf(part.unitPrice.toString()) }
  var hsn by remember { mutableStateOf(part.hsnSac) }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false)
  ) {
    Card(
      shape = RoundedCornerShape(16.dp),
      modifier = Modifier.fillMaxWidth(0.92f).imePadding()
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Text("Edit Spare Part Line", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        OutlinedTextField(
          value = name,
          onValueChange = { name = it },
          label = { Text("Part Name *") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("edit_part_name_input")
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = qtyStr,
            onValueChange = { qtyStr = it },
            label = { Text("Qty *") },
            singleLine = true,
            modifier = Modifier.weight(1f).testTag("edit_part_qty_input")
          )
          OutlinedTextField(
            value = unitPriceStr,
            onValueChange = { unitPriceStr = it },
            label = { Text("Unit Price (₹) *") },
            singleLine = true,
            modifier = Modifier.weight(1f).testTag("edit_part_price_input")
          )
        }
        OutlinedTextField(
          value = hsn,
          onValueChange = { hsn = it },
          label = { Text("HSN / SAC Code") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth()
        )
        val previewQty = qtyStr.toIntOrNull()?.coerceAtLeast(1) ?: 1
        val previewPrice = unitPriceStr.toIntOrNull()?.coerceAtLeast(0) ?: 0
        Text(
          "Line Total: ${formatINR(previewQty * previewPrice)}",
          fontWeight = FontWeight.Bold,
          color = StatusGreen,
          fontSize = 13.sp
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
          TextButton(onClick = onDismiss) { Text("Cancel") }
          Spacer(modifier = Modifier.width(8.dp))
          Button(
            onClick = {
              val qty = qtyStr.toIntOrNull() ?: 0
              val price = unitPriceStr.toIntOrNull() ?: 0
              if (name.isNotBlank() && qty > 0 && price >= 0) {
                onSave(
                  part.copy(
                    partName = name.trim(),
                    quantity = qty,
                    unitPrice = price,
                    hsnSac = hsn.trim().ifBlank { "8708" }
                  )
                )
              }
            },
            colors = ButtonDefaults.buttonColors(containerColor = NandhiRed),
            modifier = Modifier.testTag("save_edited_part_btn")
          ) {
            Text("Save Changes", color = Color.White)
          }
        }
      }
    }
  }
}

@Composable
private fun EditLaborInJobDialog(
  labor: JobCardLaborItem,
  onDismiss: () -> Unit,
  onSave: (JobCardLaborItem) -> Unit
) {
  var desc by remember { mutableStateOf(labor.description) }
  var hoursStr by remember { mutableStateOf(labor.hours.toString()) }
  var chargeStr by remember { mutableStateOf(labor.charge.toString()) }
  var sac by remember { mutableStateOf(labor.hsnSac) }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false)
  ) {
    Card(
      shape = RoundedCornerShape(16.dp),
      modifier = Modifier.fillMaxWidth(0.92f).imePadding()
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Text("Edit Labour Charge", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        OutlinedTextField(
          value = desc,
          onValueChange = { desc = it },
          label = { Text("Operation Description *") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("edit_labor_desc_input")
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = hoursStr,
            onValueChange = { hoursStr = it },
            label = { Text("Hours") },
            singleLine = true,
            modifier = Modifier.weight(1f).testTag("edit_labor_hours_input")
          )
          OutlinedTextField(
            value = chargeStr,
            onValueChange = { chargeStr = it },
            label = { Text("Charge (₹) *") },
            singleLine = true,
            modifier = Modifier.weight(1f).testTag("edit_labor_charge_input")
          )
        }
        OutlinedTextField(
          value = sac,
          onValueChange = { sac = it },
          label = { Text("SAC Code") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth()
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
          TextButton(onClick = onDismiss) { Text("Cancel") }
          Spacer(modifier = Modifier.width(8.dp))
          Button(
            onClick = {
              val hrs = hoursStr.toDoubleOrNull()?.coerceAtLeast(0.1) ?: 1.0
              val chg = chargeStr.toIntOrNull() ?: 0
              if (desc.isNotBlank() && chg >= 0) {
                onSave(
                  labor.copy(
                    description = desc.trim(),
                    hours = hrs,
                    charge = chg,
                    hsnSac = sac.trim().ifBlank { "9987" }
                  )
                )
              }
            },
            colors = ButtonDefaults.buttonColors(containerColor = NandhiRed),
            modifier = Modifier.testTag("save_edited_labor_btn")
          ) {
            Text("Save Changes", color = Color.White)
          }
        }
      }
    }
  }
}
