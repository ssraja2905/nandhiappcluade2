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
fun Customer360ProfileDialog(
  customer: WorkshopCustomer,
  viewModel: NandhiViewModel,
  onDismiss: () -> Unit,
  onEditCustomer: (WorkshopCustomer) -> Unit
) {
  val context = LocalContext.current
  val allVehicles by viewModel.vehicles.collectAsState()
  val allBookings by viewModel.bookings.collectAsState()
  val allJobCards by viewModel.jobCards.collectAsState()
  val allEstimates by viewModel.estimates.collectAsState()
  val allPayments by viewModel.payments.collectAsState()
  val allReminders by viewModel.serviceReminderLeads.collectAsState()
  val allFeedbacks by viewModel.customerFeedbacks.collectAsState()
  val currentRole by viewModel.currentRole.collectAsState()

  // Match entities linked by customerId, phone, or name
  val customerVehicles = remember(allVehicles, customer.id, customer.vehicles) {
    allVehicles.filter { v ->
      v.customerId == customer.id ||
      customer.vehicles.any { cv -> cv.contains(v.regNumber, ignoreCase = true) || cv.contains(v.registrationNumber, ignoreCase = true) }
    }
  }

  val customerBookings = remember(allBookings, customer.id, customer.phone) {
    allBookings.filter { b -> b.customerId == customer.id || b.customerPhone == customer.phone }
  }

  val customerJobCards = remember(allJobCards, customer.id, customer.phone) {
    allJobCards.filter { jc -> jc.customerId == customer.id || jc.customerPhone == customer.phone }
  }

  val customerJobCardIds = remember(customerJobCards) { customerJobCards.map { it.id }.toSet() }

  val customerEstimates = remember(allEstimates, customerJobCardIds) {
    allEstimates.filter { est -> est.jobCardId in customerJobCardIds }
  }

  val customerInvoices = remember(customerBookings, customerJobCards) {
    customerBookings.mapNotNull { it.invoice }
  }

  val invoiceNumbers = remember(customerInvoices) { customerInvoices.map { it.invoiceNumber }.toSet() }

  val customerPayments = remember(allPayments, invoiceNumbers) {
    allPayments.filter { p -> p.invoiceId in invoiceNumbers }
  }

  val outstandingBalance = remember(customerInvoices, customerPayments) {
    customerInvoices.filter { !it.isPaid }.sumOf { it.grandTotal }
  }

  val customerReminders = remember(allReminders, customer.id, customer.phone) {
    allReminders.filter { r -> r.customerId == customer.id || r.customerPhone == customer.phone }
  }

  val customerFeedbacksList = remember(allFeedbacks, customer.name) {
    allFeedbacks.filter { it.customerName.equals(customer.name, ignoreCase = true) }
  }

  var selectedTab by remember { mutableStateOf(0) } // 0: Overview, 1: Vehicles, 2: Jobs & Estimates, 3: Invoices & Payments, 4: History & Timeline
  var showAddVehicleDialog by remember { mutableStateOf(false) }
  var vehicleToUpdateOdometer by remember { mutableStateOf<Vehicle?>(null) }
  var showOdometerWarningDialog by remember { mutableStateOf<Pair<Vehicle, Int>?>(null) }
  var showNotesEditor by remember { mutableStateOf(false) }
  var editedNotes by remember { mutableStateOf(customer.notes) }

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
          tonalElevation = 2.dp,
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            IconButton(onClick = onDismiss, modifier = Modifier.testTag("customer_360_back_btn")) {
              Icon(Icons.Default.Close, contentDescription = "Close")
            }
            Column(modifier = Modifier.weight(1f)) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Text(customer.name, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Spacer(modifier = Modifier.width(6.dp))
                Surface(
                  shape = RoundedCornerShape(4.dp),
                  color = if (customer.customerType == CustomerType.FLEET) NandhiRed.copy(alpha = 0.15f) else StatusBlueBg
                ) {
                  Text(
                    text = customer.customerType.displayName,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (customer.customerType == CustomerType.FLEET) NandhiRed else StatusBlue,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                  )
                }
              }
              Text("ID: ${customer.customerId} • ${customer.phone}", fontSize = 12.sp, color = AutomotiveGray)
            }
            Surface(
              shape = RoundedCornerShape(8.dp),
              color = when (customer.loyaltyTier) {
                LoyaltyTier.PLATINUM -> Color(0xFFEDE9FE)
                LoyaltyTier.GOLD -> Color(0xFFFEF3C7)
                LoyaltyTier.SILVER -> Color(0xFFF1F5F9)
              }
            ) {
              Text(
                text = customer.loyaltyTier.displayName,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = when (customer.loyaltyTier) {
                  LoyaltyTier.PLATINUM -> Color(0xFF7C3AED)
                  LoyaltyTier.GOLD -> Color(0xFFD97706)
                  LoyaltyTier.SILVER -> Color(0xFF475569)
                },
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
              )
            }
          }
        }

        // Outstanding Balance Alert Banner (if > 0)
        if (outstandingBalance > 0) {
          Surface(
            color = Color(0xFFFEE2E2),
            modifier = Modifier.fillMaxWidth()
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Warning, contentDescription = null, tint = NandhiRed, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Outstanding Unpaid Invoices", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = NandhiRed)
              }
              Text(formatIndianRupees(outstandingBalance), fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, color = NandhiRed)
            }
          }
        }

        // Secondary Tab Row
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
            text = { Text("Overview & Consent", fontWeight = FontWeight.Bold, fontSize = 12.5.sp) }
          )
          Tab(
            selected = selectedTab == 1,
            onClick = { selectedTab = 1 },
            text = { Text("Vehicles (${customerVehicles.size})", fontWeight = FontWeight.Bold, fontSize = 12.5.sp) }
          )
          Tab(
            selected = selectedTab == 2,
            onClick = { selectedTab = 2 },
            text = { Text("Job Cards (${customerJobCards.size})", fontWeight = FontWeight.Bold, fontSize = 12.5.sp) }
          )
          Tab(
            selected = selectedTab == 3,
            onClick = { selectedTab = 3 },
            text = { Text("Invoices & Payments", fontWeight = FontWeight.Bold, fontSize = 12.5.sp) }
          )
          Tab(
            selected = selectedTab == 4,
            onClick = { selectedTab = 4 },
            text = { Text("Timeline & History", fontWeight = FontWeight.Bold, fontSize = 12.5.sp) }
          )
        }

        // Tab Content
        Box(modifier = Modifier.weight(1f)) {
          when (selectedTab) {
            0 -> CustomerOverviewSection(
              customer = customer,
              outstandingBalance = outstandingBalance,
              onOpenDialer = {
                val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${customer.phone}"))
                context.startActivity(intent)
              },
              onOpenWhatsApp = {
                if (!customer.consentWhatsApp) {
                  Toast.makeText(context, "Customer has not consented to WhatsApp messaging", Toast.LENGTH_SHORT).show()
                  return@CustomerOverviewSection
                }
                val cleanPhone = customer.phone.filter { it.isDigit() }.let { if (it.length == 10) "91$it" else it }
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$cleanPhone"))
                try { context.startActivity(intent) } catch (_: Exception) {}
              },
              onCopyContact = {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("Contact", "${customer.name}: ${customer.phone}"))
                Toast.makeText(context, "Contact copied to clipboard", Toast.LENGTH_SHORT).show()
              },
              onEditNotes = { showNotesEditor = true }
            )
            1 -> CustomerVehiclesSection(
              vehicles = customerVehicles,
              onAddNewVehicle = { showAddVehicleDialog = true },
              onUpdateOdometer = { vehicleToUpdateOdometer = it }
            )
            2 -> CustomerJobCardsSection(
              jobCards = customerJobCards,
              estimates = customerEstimates
            )
            3 -> CustomerInvoicesPaymentsSection(
              invoices = customerInvoices,
              payments = customerPayments,
              outstandingBalance = outstandingBalance
            )
            4 -> CustomerTimelineSection(
              customer = customer,
              bookings = customerBookings,
              jobCards = customerJobCards,
              feedbacks = customerFeedbacksList,
              reminders = customerReminders
            )
          }
        }
      }
    }
  }

  // Add Vehicle Dialog
  if (showAddVehicleDialog) {
    AddCustomerVehicleDialog(
      customerId = customer.id,
      existingVehicles = allVehicles,
      onDismiss = { showAddVehicleDialog = false },
      onSave = { newVehicle ->
        viewModel.addVehicle(newVehicle)
        // Also update customer vehicle list
        val updatedList = customer.vehicles + "${newVehicle.make} ${newVehicle.model} • ${newVehicle.regNumber}"
        viewModel.updateWorkshopCustomer(customer.copy(vehicles = updatedList))
        showAddVehicleDialog = false
      }
    )
  }

  // Update Odometer Dialog
  if (vehicleToUpdateOdometer != null) {
    val v = vehicleToUpdateOdometer!!
    UpdateOdometerDialog(
      vehicle = v,
      onDismiss = { vehicleToUpdateOdometer = null },
      onSubmitKm = { newKm ->
        if (newKm < v.odometerKm) {
          showOdometerWarningDialog = Pair(v, newKm)
        } else {
          val now = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date())
          viewModel.recordOdometerReading(
            OdometerReading(
              id = "odo_${System.currentTimeMillis()}",
              vehicleId = v.id,
              km = newKm,
              recordedAt = now
            )
          )
          vehicleToUpdateOdometer = null
        }
      }
    )
  }

  // Odometer Rollback Warning Confirmation
  if (showOdometerWarningDialog != null) {
    val (v, newKm) = showOdometerWarningDialog!!
    AlertDialog(
      onDismissRequest = { showOdometerWarningDialog = null },
      icon = { Icon(Icons.Default.Warning, contentDescription = null, tint = NandhiRed) },
      title = { Text("Odometer Rollback Warning", fontWeight = FontWeight.Bold) },
      text = {
        Text("The entered reading ($newKm KM) is lower than the previous recorded reading (${v.odometerKm} KM). Are you sure you want to proceed?")
      },
      confirmButton = {
        Button(
          onClick = {
            val now = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date())
            viewModel.recordOdometerReading(
              OdometerReading(
                id = "odo_${System.currentTimeMillis()}",
                vehicleId = v.id,
                km = newKm,
                recordedAt = now
              )
            )
            showOdometerWarningDialog = null
            vehicleToUpdateOdometer = null
          },
          colors = ButtonDefaults.buttonColors(containerColor = NandhiRed)
        ) {
          Text("Confirm Rollback")
        }
      },
      dismissButton = {
        TextButton(onClick = { showOdometerWarningDialog = null }) {
          Text("Cancel")
        }
      }
    )
  }

  // Edit Notes Dialog
  if (showNotesEditor) {
    AlertDialog(
      onDismissRequest = { showNotesEditor = false },
      title = { Text("Customer Preferences & Notes", fontWeight = FontWeight.Bold) },
      text = {
        Column(
          modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding()
        ) {
          OutlinedTextField(
            value = editedNotes,
            onValueChange = { editedNotes = it },
            label = { Text("Notes & Specific Preferences") },
            modifier = Modifier.fillMaxWidth()
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            val updated = customer.copy(notes = editedNotes)
            viewModel.updateWorkshopCustomer(updated)
            onEditCustomer(updated)
            showNotesEditor = false
          },
          colors = ButtonDefaults.buttonColors(containerColor = NandhiRed)
        ) {
          Text("Save")
        }
      },
      dismissButton = {
        TextButton(onClick = { showNotesEditor = false }) { Text("Cancel") }
      }
    )
  }
}

// Overview & consent section
@Composable
private fun CustomerOverviewSection(
  customer: WorkshopCustomer,
  outstandingBalance: Int,
  onOpenDialer: () -> Unit,
  onOpenWhatsApp: () -> Unit,
  onCopyContact: () -> Unit,
  onEditNotes: () -> Unit
) {
  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp)
  ) {
    // Communication & Quick Actions Card
    item {
      Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
      ) {
        Column(modifier = Modifier.padding(14.dp)) {
          Text("Quick Actions & Communication", fontWeight = FontWeight.Bold, fontSize = 14.sp)
          Spacer(modifier = Modifier.height(10.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            Button(
              onClick = onOpenDialer,
              colors = ButtonDefaults.buttonColors(containerColor = StatusBlue),
              shape = RoundedCornerShape(8.dp),
              modifier = Modifier.weight(1f)
            ) {
              Icon(Icons.Default.Phone, contentDescription = null, modifier = Modifier.size(15.dp))
              Spacer(modifier = Modifier.width(4.dp))
              Text("Call Dialer", fontSize = 12.sp)
            }

            Button(
              onClick = onOpenWhatsApp,
              enabled = customer.consentWhatsApp,
              colors = ButtonDefaults.buttonColors(
                containerColor = Color(0xFF25D366),
                disabledContainerColor = Color.LightGray
              ),
              shape = RoundedCornerShape(8.dp),
              modifier = Modifier.weight(1f)
            ) {
              Icon(Icons.Default.Chat, contentDescription = null, modifier = Modifier.size(15.dp))
              Spacer(modifier = Modifier.width(4.dp))
              Text("WhatsApp", fontSize = 12.sp)
            }

            OutlinedButton(
              onClick = onCopyContact,
              shape = RoundedCornerShape(8.dp),
              modifier = Modifier.weight(1f)
            ) {
              Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
              Spacer(modifier = Modifier.width(4.dp))
              Text("Copy Info", fontSize = 12.sp)
            }
          }
        }
      }
    }

    // Consent Status Card
    item {
      Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Customer Privacy & Marketing Consent", fontWeight = FontWeight.Bold, fontSize = 14.sp)

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(
                if (customer.consentWhatsApp) Icons.Default.CheckCircle else Icons.Default.Cancel,
                contentDescription = null,
                tint = if (customer.consentWhatsApp) StatusGreen else AutomotiveGray,
                modifier = Modifier.size(18.dp)
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text("WhatsApp Reminders & Estimates", fontSize = 13.sp)
            }
            Text(
              if (customer.consentWhatsApp) "OPTED IN" else "OPTED OUT",
              fontSize = 11.sp,
              fontWeight = FontWeight.Bold,
              color = if (customer.consentWhatsApp) StatusGreen else AutomotiveGray
            )
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(
                if (customer.consentSms) Icons.Default.CheckCircle else Icons.Default.Cancel,
                contentDescription = null,
                tint = if (customer.consentSms) StatusGreen else AutomotiveGray,
                modifier = Modifier.size(18.dp)
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text("SMS Notifications & Alerts", fontSize = 13.sp)
            }
            Text(
              if (customer.consentSms) "OPTED IN" else "OPTED OUT",
              fontSize = 11.sp,
              fontWeight = FontWeight.Bold,
              color = if (customer.consentSms) StatusGreen else AutomotiveGray
            )
          }
        }
      }
    }

    // Profile Details Card
    item {
      Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Account & Profile Details", fontWeight = FontWeight.Bold, fontSize = 14.sp)

          ProfileDetailRow("Customer ID", customer.customerId)
          ProfileDetailRow("Primary Phone", customer.phone)
          if (customer.altPhone.isNotBlank()) ProfileDetailRow("Alt Phone", customer.altPhone)
          ProfileDetailRow("Email", customer.email)
          ProfileDetailRow("Address", customer.address)
          ProfileDetailRow("Lead Source", customer.leadSource)
          ProfileDetailRow("Lifetime Spend", formatIndianRupees(customer.totalSpend))
          ProfileDetailRow("Total Visits", "${customer.totalVisits} Times")
          ProfileDetailRow("Last Visit", customer.lastVisitDate)
          ProfileDetailRow("Next Due Service", customer.nextDueService)
          if (customer.mergedInto != null) {
            ProfileDetailRow("Merged Into Record", customer.mergedInto)
          }
        }
      }
    }

    // Notes & Preferences Card
    item {
      Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
      ) {
        Column(modifier = Modifier.padding(14.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Text("Preferences & Notes", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            IconButton(onClick = onEditNotes, modifier = Modifier.size(24.dp)) {
              Icon(Icons.Default.Edit, contentDescription = "Edit Notes", tint = NandhiRed, modifier = Modifier.size(16.dp))
            }
          }
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            if (customer.notes.isNotBlank()) customer.notes else "No specific preferences logged. Tap edit to add instructions.",
            fontSize = 12.5.sp,
            color = if (customer.notes.isNotBlank()) MaterialTheme.colorScheme.onSurface else AutomotiveGray
          )
        }
      }
    }
  }
}

@Composable
private fun ProfileDetailRow(label: String, value: String) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween
  ) {
    Text(label, fontSize = 12.5.sp, color = AutomotiveGray)
    Text(value, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
  }
}

// Vehicles section
@Composable
private fun CustomerVehiclesSection(
  vehicles: List<Vehicle>,
  onAddNewVehicle: () -> Unit,
  onUpdateOdometer: (Vehicle) -> Unit
) {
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
        Text("Customer Garage (${vehicles.size})", fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Button(
          onClick = onAddNewVehicle,
          colors = ButtonDefaults.buttonColors(containerColor = NandhiRed),
          shape = RoundedCornerShape(8.dp),
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
        ) {
          Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(14.dp))
          Spacer(modifier = Modifier.width(4.dp))
          Text("+ Add Vehicle", fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
      }
    }

    if (vehicles.isEmpty()) {
      item {
        Card(
          shape = RoundedCornerShape(12.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(
            modifier = Modifier.padding(24.dp).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
          ) {
            Icon(Icons.Default.DirectionsCar, contentDescription = null, tint = AutomotiveGray, modifier = Modifier.size(36.dp))
            Spacer(modifier = Modifier.height(8.dp))
            Text("No vehicle records directly attached", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text("Tap '+ Add Vehicle' above to register customer car or bike", fontSize = 12.sp, color = AutomotiveGray)
          }
        }
      }
    }

    items(vehicles) { v ->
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
            Column {
              Text("${v.make} ${v.model} ${v.variant}", fontWeight = FontWeight.Bold, fontSize = 15.sp)
              Text("Reg: ${v.registrationNumber} • Year: ${v.year}", fontSize = 12.sp, color = AutomotiveGray)
            }
            Surface(shape = RoundedCornerShape(6.dp), color = StatusBlueBg) {
              Text(
                v.fuelType.name,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold,
                color = StatusBlue,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
              )
            }
          }

          Spacer(modifier = Modifier.height(10.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            Column {
              Text("Odometer KM", fontSize = 11.sp, color = AutomotiveGray)
              Text("${v.odometerKm} KM", fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
            Column {
              Text("Next Service", fontSize = 11.sp, color = AutomotiveGray)
              Text(if (v.nextServiceDate.isNotBlank()) v.nextServiceDate else "Due Soon", fontWeight = FontWeight.Medium, fontSize = 13.sp)
            }
            Column {
              Text("Insurance Till", fontSize = 11.sp, color = AutomotiveGray)
              Text(v.insuranceExpiryDate, fontWeight = FontWeight.Medium, fontSize = 13.sp)
            }
          }

          Spacer(modifier = Modifier.height(10.dp))
          OutlinedButton(
            onClick = { onUpdateOdometer(v) },
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.fillMaxWidth()
          ) {
            Icon(Icons.Default.Speed, contentDescription = null, modifier = Modifier.size(14.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Update Odometer (Log Reading)", fontSize = 12.sp)
          }
        }
      }
    }
  }
}

// Job cards & estimates section
@Composable
private fun CustomerJobCardsSection(
  jobCards: List<JobCard>,
  estimates: List<Estimate>
) {
  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp)
  ) {
    item {
      Text("Job Cards & Estimates History (${jobCards.size})", fontWeight = FontWeight.Bold, fontSize = 15.sp)
    }

    if (jobCards.isEmpty()) {
      item {
        Card(
          shape = RoundedCornerShape(12.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(modifier = Modifier.padding(24.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Default.Assignment, contentDescription = null, tint = AutomotiveGray, modifier = Modifier.size(36.dp))
            Spacer(modifier = Modifier.height(8.dp))
            Text("No job cards created for this customer yet", fontWeight = FontWeight.Bold, fontSize = 13.sp)
          }
        }
      }
    }

    items(jobCards) { jc ->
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
            Column {
              Text(jc.jobCardNumber, fontWeight = FontWeight.Bold, fontSize = 15.sp)
              Text("${jc.vehicleMakeModel} • ${jc.vehicleRegNumber}", fontSize = 12.sp, color = AutomotiveGray)
            }
            Surface(shape = RoundedCornerShape(6.dp), color = StatusOrangeBg) {
              Text(
                jc.stage.displayName,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = StatusOrange,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
              )
            }
          }

          Spacer(modifier = Modifier.height(8.dp))
          Text("Complaints: ${jc.customerComplaints}", fontSize = 12.5.sp)
          Text("Technician: ${jc.assignedTechnician} • Bay: ${jc.assignedBay}", fontSize = 12.sp, color = AutomotiveGray)
          Text("Total Billed: ${formatIndianRupees(jc.calculatedTotalCost)}", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = StatusGreen)

          // Linked Estimate
          val linkedEst = estimates.find { it.jobCardId == jc.id }
          if (linkedEst != null) {
            Spacer(modifier = Modifier.height(6.dp))
            Surface(
              shape = RoundedCornerShape(8.dp),
              color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
              modifier = Modifier.fillMaxWidth()
            ) {
              Row(
                modifier = Modifier.padding(8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Text("Estimate v${linkedEst.version}: ${formatIndianRupees(linkedEst.calculatedTotal)}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Text(linkedEst.status.displayName, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = NandhiRed)
              }
            }
          }
        }
      }
    }
  }
}

// Invoices & payments section
@Composable
private fun CustomerInvoicesPaymentsSection(
  invoices: List<Invoice>,
  payments: List<Payment>,
  outstandingBalance: Int
) {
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
        Text("Invoices & Payment Records", fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Text("Balance: ${formatIndianRupees(outstandingBalance)}", fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, color = if (outstandingBalance > 0) NandhiRed else StatusGreen)
      }
    }

    if (invoices.isEmpty()) {
      item {
        Card(
          shape = RoundedCornerShape(12.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(modifier = Modifier.padding(24.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Default.Receipt, contentDescription = null, tint = AutomotiveGray, modifier = Modifier.size(36.dp))
            Spacer(modifier = Modifier.height(8.dp))
            Text("No invoices generated yet for this customer", fontWeight = FontWeight.Bold, fontSize = 13.sp)
          }
        }
      }
    }

    items(invoices) { inv ->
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
            Column {
              Text(inv.invoiceNumber, fontWeight = FontWeight.Bold, fontSize = 14.sp)
              Text("Date: ${inv.date}", fontSize = 12.sp, color = AutomotiveGray)
            }
            Surface(
              shape = RoundedCornerShape(6.dp),
              color = if (inv.isPaid) StatusGreenBg else Color(0xFFFEE2E2)
            ) {
              Text(
                if (inv.isPaid) "PAID" else "UNPAID",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = if (inv.isPaid) StatusGreen else NandhiRed,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
              )
            }
          }

          Spacer(modifier = Modifier.height(8.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            Text("Spares: ${formatIndianRupees(inv.partsTotal)} | Labour: ${formatIndianRupees(inv.labourTotal)}", fontSize = 12.sp, color = AutomotiveGray)
            Text(formatIndianRupees(inv.grandTotal), fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, color = StatusBlue)
          }
        }
      }
    }

    if (payments.isNotEmpty()) {
      item {
        Spacer(modifier = Modifier.height(6.dp))
        Text("Payment Transactions (${payments.size})", fontWeight = FontWeight.Bold, fontSize = 14.sp)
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
              Text("Ref: ${if (p.reference.isNotBlank()) p.reference else "Cash Desk"} • ${p.receivedAt}", fontSize = 11.5.sp, color = AutomotiveGray)
            }
            Text(formatIndianRupees(p.amount), fontWeight = FontWeight.Bold, fontSize = 14.sp, color = StatusGreen)
          }
        }
      }
    }
  }
}

// Timeline & history section
@Composable
private fun CustomerTimelineSection(
  customer: WorkshopCustomer,
  bookings: List<Booking>,
  jobCards: List<JobCard>,
  feedbacks: List<CustomerFeedbackRecord>,
  reminders: List<ServiceReminderLead>
) {
  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp)
  ) {
    item {
      Text("Complete Service History Timeline", fontWeight = FontWeight.Bold, fontSize = 15.sp)
    }

    // Customer Bookings Timeline Items
    items(bookings) { b ->
      TimelineEntryCard(
        title = "Service Booking #${b.bookingNumber}",
        subtitle = "${b.vehicle.make} ${b.vehicle.model} • ${b.status.display}",
        timestamp = "${b.scheduledDate} (${b.scheduledTimeSlot})",
        icon = Icons.Default.CalendarMonth,
        iconTint = NandhiRed
      )
    }

    // Job Cards Timeline Items
    items(jobCards) { jc ->
      TimelineEntryCard(
        title = "Job Card ${jc.jobCardNumber}",
        subtitle = "${jc.stage.displayName} • Tech: ${jc.assignedTechnician} • ${jc.customerComplaints}",
        timestamp = jc.createdAt,
        icon = Icons.Default.Build,
        iconTint = StatusBlue
      )
    }

    // Reminders Timeline Items
    items(reminders) { rem ->
      TimelineEntryCard(
        title = "Service Reminder: ${rem.serviceType}",
        subtitle = "Due: ${rem.dueDate} • Status: ${rem.status.displayName}",
        timestamp = rem.lastContactedAt ?: "Scheduled",
        icon = Icons.Default.Alarm,
        iconTint = StatusOrange
      )
    }

    // Feedback Timeline Items
    items(feedbacks) { fb ->
      TimelineEntryCard(
        title = "Customer Feedback: ${fb.rating} ★",
        subtitle = "\"${fb.feedbackText}\" (${fb.serviceTaken})",
        timestamp = fb.date,
        icon = Icons.Default.Star,
        iconTint = Color(0xFFF59E0B)
      )
    }
  }
}

@Composable
private fun TimelineEntryCard(
  title: String,
  subtitle: String,
  timestamp: String,
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  iconTint: Color
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(10.dp)
  ) {
    Box(
      modifier = Modifier
        .size(32.dp)
        .clip(CircleShape)
        .background(iconTint.copy(alpha = 0.15f)),
      contentAlignment = Alignment.Center
    ) {
      Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(16.dp))
    }
    Column(modifier = Modifier.weight(1f)) {
      Text(title, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
      Text(subtitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
      Text(timestamp, fontSize = 11.sp, color = AutomotiveGray)
    }
  }
}

// Add vehicle dialog with duplicate plate detection
@Composable
private fun AddCustomerVehicleDialog(
  customerId: String,
  existingVehicles: List<Vehicle>,
  onDismiss: () -> Unit,
  onSave: (Vehicle) -> Unit
) {
  var make by remember { mutableStateOf("") }
  var model by remember { mutableStateOf("") }
  var regNumber by remember { mutableStateOf("") }
  var yearStr by remember { mutableStateOf("2022") }
  var odometerStr by remember { mutableStateOf("30000") }
  var fuelType by remember { mutableStateOf(FuelType.PETROL) }
  var duplicateWarning by remember { mutableStateOf<String?>(null) }
  var regError by remember { mutableStateOf<String?>(null) }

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
        Text("Add Vehicle to Customer", fontWeight = FontWeight.Bold, fontSize = 16.sp)

        OutlinedTextField(
          value = make,
          onValueChange = { make = it },
          label = { Text("Vehicle Make (e.g. Hyundai, Tata)") },
          modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
          value = model,
          onValueChange = { model = it },
          label = { Text("Vehicle Model (e.g. Creta, Nexon)") },
          modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
          value = regNumber,
          onValueChange = { input ->
            regNumber = input.uppercase()
            val norm = input.replace(" ", "").uppercase()
            regError = if (norm.length < 5) "Registration number must be at least 5 chars" else null
            val match = existingVehicles.find { it.registrationNumber == norm }
            duplicateWarning = if (match != null) "Vehicle $norm already registered!" else null
          },
          label = { Text("Registration Number (e.g. TN 38 BZ 4090)") },
          isError = regError != null || duplicateWarning != null,
          supportingText = {
            if (duplicateWarning != null) {
              Text(duplicateWarning!!, color = NandhiRed, fontWeight = FontWeight.Bold)
            } else if (regError != null) {
              Text(regError!!, color = NandhiRed)
            }
          },
          modifier = Modifier.fillMaxWidth()
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = yearStr,
            onValueChange = { yearStr = it },
            label = { Text("Year") },
            modifier = Modifier.weight(1f)
          )
          OutlinedTextField(
            value = odometerStr,
            onValueChange = { odometerStr = it },
            label = { Text("Odometer KM") },
            modifier = Modifier.weight(1f)
          )
        }

        // Fuel Type selector
        Text("Fuel Type:", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = AutomotiveGray)
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
          listOf(FuelType.PETROL, FuelType.DIESEL, FuelType.EV, FuelType.CNG).forEach { ft ->
            FilterChip(
              selected = fuelType == ft,
              onClick = { fuelType = ft },
              label = { Text(ft.name, fontSize = 11.sp) }
            )
          }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
          TextButton(onClick = onDismiss) { Text("Cancel") }
          Spacer(modifier = Modifier.width(8.dp))
          Button(
            onClick = {
              val norm = regNumber.replace(" ", "").uppercase()
              if (make.isNotBlank() && model.isNotBlank() && norm.isNotBlank()) {
                val newVeh = Vehicle(
                  id = "veh_${System.currentTimeMillis()}",
                  make = make.trim(),
                  model = model.trim(),
                  year = yearStr.toIntOrNull() ?: 2022,
                  type = VehicleType.CAR,
                  fuelType = fuelType,
                  regNumber = norm,
                  odometerKm = odometerStr.toIntOrNull() ?: 30000,
                  customerId = customerId,
                  insuranceExpiryDate = "15 Nov 2026",
                  nextServiceDate = "15 Dec 2026"
                )
                onSave(newVeh)
              }
            },
            colors = ButtonDefaults.buttonColors(containerColor = NandhiRed)
          ) {
            Text("Register Vehicle")
          }
        }
      }
    }
  }
}

// Update odometer dialog
@Composable
private fun UpdateOdometerDialog(
  vehicle: Vehicle,
  onDismiss: () -> Unit,
  onSubmitKm: (Int) -> Unit
) {
  var kmInput by remember { mutableStateOf(vehicle.odometerKm.toString()) }
  var error by remember { mutableStateOf<String?>(null) }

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
        Text("Update Odometer Reading", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        Text("Vehicle: ${vehicle.make} ${vehicle.model} (${vehicle.registrationNumber})", fontSize = 12.sp, color = AutomotiveGray)
        Text("Last Recorded: ${vehicle.odometerKm} KM", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = StatusBlue)

        OutlinedTextField(
          value = kmInput,
          onValueChange = {
            kmInput = it
            error = if (it.toIntOrNull() == null) "Enter a valid positive integer" else null
          },
          label = { Text("New Odometer (KM)") },
          isError = error != null,
          supportingText = { if (error != null) Text(error!!, color = NandhiRed) },
          modifier = Modifier.fillMaxWidth()
        )

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
          TextButton(onClick = onDismiss) { Text("Cancel") }
          Spacer(modifier = Modifier.width(8.dp))
          Button(
            onClick = {
              val km = kmInput.toIntOrNull()
              if (km != null && km >= 0) {
                onSubmitKm(km)
              }
            },
            colors = ButtonDefaults.buttonColors(containerColor = NandhiRed)
          ) {
            Text("Save Reading")
          }
        }
      }
    }
  }
}
