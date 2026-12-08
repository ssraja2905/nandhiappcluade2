package com.example.ui.screens.partner

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ApprovalStatus
import com.example.data.model.WorkshopService
import com.example.ui.theme.*
import com.example.ui.viewmodel.NandhiViewModel
import com.example.ui.viewmodel.Screen

@Composable
fun PartnerServicesScreen(
  viewModel: NandhiViewModel,
  modifier: Modifier = Modifier
) {
  BackHandler {
    viewModel.navigateTo(Screen.PartnerDashboard)
  }

  val workshop by viewModel.partnerWorkshop.collectAsState()
  val categories by viewModel.categories.collectAsState()
  val services = workshop?.services ?: emptyList()

  var editingService by remember { mutableStateOf<WorkshopService?>(null) }
  var deletingService by remember { mutableStateOf<WorkshopService?>(null) }
  var deleteWarningMessage by remember { mutableStateOf<String?>(null) }
  var showAddServiceDialog by remember { mutableStateOf(false) }

  Scaffold(
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    topBar = {
      Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 8.dp, vertical = 2.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          IconButton(onClick = { viewModel.navigateTo(Screen.PartnerDashboard) }) {
            Icon(Icons.Default.ArrowBack, contentDescription = "Back")
          }
          Text(
            "My Workshop Services & Rates",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontSize = 18.sp),
            modifier = Modifier.weight(1f)
          )
          IconButton(
            onClick = { showAddServiceDialog = true },
            modifier = Modifier.testTag("add_service_button")
          ) {
            Icon(Icons.Default.Add, contentDescription = "Add Service", tint = NandhiRed)
          }
        }
      }
    },
    floatingActionButton = {
      ExtendedFloatingActionButton(
        onClick = { showAddServiceDialog = true },
        icon = { Icon(Icons.Default.Add, contentDescription = null) },
        text = { Text("Add Service") },
        containerColor = NandhiRed,
        contentColor = Color.White,
        modifier = Modifier.testTag("partner_add_service_fab")
      )
    }
  ) { innerPadding ->
    LazyColumn(
      modifier = modifier
        .fillMaxSize()
        .padding(innerPadding)
        .background(MaterialTheme.colorScheme.background),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
      item {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = MaterialTheme.colorScheme.surfaceVariant,
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Info, contentDescription = null, tint = NandhiRed, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(10.dp))
            Text(
              "New services and price revisions require Admin approval before going live to customers.",
              style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp)
            )
          }
        }
      }

      items(services) { svc ->
        Card(
          shape = RoundedCornerShape(14.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
          modifier = Modifier.fillMaxWidth().testTag("partner_service_item_${svc.id}")
        ) {
          Column(modifier = Modifier.padding(16.dp)) {
            // Service Title and Status
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.Top
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(svc.name, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text(svc.description, fontSize = 12.sp, color = AutomotiveGray)
              }

              // Approval Status Badge
              Surface(
                shape = RoundedCornerShape(6.dp),
                color = when (svc.approvalStatus) {
                  ApprovalStatus.APPROVED -> StatusGreenBg
                  ApprovalStatus.PENDING -> StatusOrangeBg
                  ApprovalStatus.REJECTED -> Color(0xFFFEE2E2)
                }
              ) {
                Text(
                  text = when (svc.approvalStatus) {
                    ApprovalStatus.APPROVED -> "LIVE ✓"
                    ApprovalStatus.PENDING -> "PENDING ⏳"
                    ApprovalStatus.REJECTED -> "REJECTED ✕"
                  },
                  style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    color = when (svc.approvalStatus) {
                      ApprovalStatus.APPROVED -> StatusGreen
                      ApprovalStatus.PENDING -> StatusOrange
                      ApprovalStatus.REJECTED -> NandhiRed
                    }
                  ),
                  modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                )
              }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Pricing & Duration Row
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Column {
                Text("Standard: ₹${svc.standardPrice}", fontSize = 12.sp, color = AutomotiveGray)
                if (svc.offerPrice != null) {
                  Text("Offer Price: ₹${svc.offerPrice}", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = NandhiRed)
                }
                Text("Duration: ~${svc.durationMinutes} mins", fontSize = 11.sp, color = AutomotiveGray)
              }

              Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(
                  checked = svc.isAvailable,
                  onCheckedChange = { viewModel.toggleServiceAvailability(svc.id) }
                )
                Spacer(modifier = Modifier.width(6.dp))
                // Clearly visible EDIT button
                OutlinedButton(
                  onClick = { editingService = svc },
                  shape = RoundedCornerShape(8.dp),
                  colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.onSurface
                  ),
                  border = androidx.compose.foundation.BorderStroke(1.dp, AutomotiveBorder),
                  contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                  modifier = Modifier.testTag("edit_service_btn_${svc.id}")
                ) {
                  Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(12.dp), tint = MaterialTheme.colorScheme.onSurface)
                  Spacer(modifier = Modifier.width(4.dp))
                  Text("EDIT", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, softWrap = false)
                }
                Spacer(modifier = Modifier.width(4.dp))
                // Clearly visible DELETE button
                OutlinedButton(
                  onClick = { deletingService = svc },
                  shape = RoundedCornerShape(8.dp),
                  colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = NandhiRed
                  ),
                  border = androidx.compose.foundation.BorderStroke(1.dp, NandhiRed.copy(alpha = 0.5f)),
                  contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                  modifier = Modifier.testTag("delete_service_btn_${svc.id}")
                ) {
                  Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(12.dp), tint = NandhiRed)
                  Spacer(modifier = Modifier.width(4.dp))
                  Text("DELETE", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = NandhiRed, maxLines = 1, softWrap = false)
                }
              }
            }

            // Rejection reason banner
            if (svc.approvalStatus == ApprovalStatus.REJECTED && !svc.rejectionReason.isNullOrBlank()) {
              Spacer(modifier = Modifier.height(8.dp))
              Surface(
                shape = RoundedCornerShape(6.dp),
                color = Color(0xFFFEF2F2),
                modifier = Modifier.fillMaxWidth()
              ) {
                Text(
                  "Admin Rejection Reason: ${svc.rejectionReason}",
                  style = MaterialTheme.typography.labelSmall.copy(color = NandhiRed, fontWeight = FontWeight.SemiBold),
                  modifier = Modifier.padding(8.dp)
                )
              }
            }
          }
        }
      }
    }
  }

  // Add Service Dialog
  if (showAddServiceDialog) {
    var serviceName by remember { mutableStateOf("") }
    var serviceDesc by remember { mutableStateOf("") }
    var stdPriceText by remember { mutableStateOf("500") }
    var offerPriceText by remember { mutableStateOf("450") }
    var durationText by remember { mutableStateOf("45") }
    var selectedCatId by remember { mutableStateOf(categories.firstOrNull()?.id ?: "cat_align") }

    val commonSuggestions = listOf(
      "Wheel Alignment", "Wheel Balancing", "Nitrogen Filling",
      "Tyre Rotation", "Foam Water Wash", "Ceramic Coating",
      "Paint Protection Film (PPF)", "Denting & Painting",
      "Oil Change Service", "AC Gas Refill", "Battery Jumpstart"
    )

    AlertDialog(
      onDismissRequest = { showAddServiceDialog = false },
      confirmButton = {
        Button(
          onClick = {
            if (serviceName.isNotBlank()) {
              val newSvc = WorkshopService(
                id = "s_user_${System.currentTimeMillis()}",
                categoryId = selectedCatId,
                name = serviceName.trim(),
                description = if (serviceDesc.isNotBlank()) serviceDesc.trim() else "Professional automotive service with calibrated equipment.",
                durationMinutes = durationText.toIntOrNull() ?: 45,
                standardPrice = stdPriceText.toIntOrNull() ?: 500,
                offerPrice = offerPriceText.toIntOrNull(),
                approvalStatus = ApprovalStatus.PENDING
              )
              viewModel.submitNewService(newSvc)
              showAddServiceDialog = false
            }
          },
          enabled = serviceName.isNotBlank(),
          colors = ButtonDefaults.buttonColors(containerColor = NandhiRed),
          modifier = Modifier.testTag("submit_add_service_dialog")
        ) {
          Text("Submit for Approval")
        }
      },
      dismissButton = {
        TextButton(onClick = { showAddServiceDialog = false }) { Text("Cancel") }
      },
      title = { Text("Add Workshop Service", fontWeight = FontWeight.Bold) },
      text = {
        Column(
          modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding(),
          verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          Text("Quick Service Suggestions:", fontSize = 11.sp, color = AutomotiveGray)
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(commonSuggestions) { suggestion ->
              SuggestionChip(
                onClick = { serviceName = suggestion },
                label = { Text(suggestion, fontSize = 10.5.sp) }
              )
            }
          }

          OutlinedTextField(
            value = serviceName,
            onValueChange = { serviceName = it },
            label = { Text("Service Title") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("input_service_name")
          )

          OutlinedTextField(
            value = serviceDesc,
            onValueChange = { serviceDesc = it },
            label = { Text("Service Description") },
            minLines = 2,
            modifier = Modifier.fillMaxWidth()
          )

          Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
              value = stdPriceText,
              onValueChange = { stdPriceText = it },
              label = { Text("Regular Price (₹)") },
              singleLine = true,
              modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
              value = offerPriceText,
              onValueChange = { offerPriceText = it },
              label = { Text("Offer Price (₹)") },
              singleLine = true,
              modifier = Modifier.weight(1f)
            )
          }

          OutlinedTextField(
            value = durationText,
            onValueChange = { durationText = it },
            label = { Text("Duration (minutes)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
          )
        }
      }
    )
  }

  // Edit Service Dialog (Modifies Name, Description, Standard Price, Offer Price, Duration -> triggers Approval)
  if (editingService != null) {
    val svc = editingService!!
    var serviceName by remember(svc) { mutableStateOf(svc.name) }
    var serviceDesc by remember(svc) { mutableStateOf(svc.description) }
    var stdText by remember(svc) { mutableStateOf(svc.standardPrice.toString()) }
    var offerText by remember(svc) { mutableStateOf(svc.offerPrice?.toString() ?: "") }
    var durationText by remember(svc) { mutableStateOf(svc.durationMinutes.toString()) }

    AlertDialog(
      onDismissRequest = { editingService = null },
      confirmButton = {
        Button(
          onClick = {
            if (serviceName.isNotBlank()) {
              val updated = svc.copy(
                name = serviceName.trim(),
                description = serviceDesc.trim(),
                standardPrice = stdText.toIntOrNull() ?: svc.standardPrice,
                offerPrice = offerText.toIntOrNull(),
                durationMinutes = durationText.toIntOrNull() ?: svc.durationMinutes,
                approvalStatus = ApprovalStatus.PENDING
              )
              viewModel.submitServiceUpdate(updated)
              editingService = null
            }
          },
          enabled = serviceName.isNotBlank() && (stdText.toIntOrNull() ?: 0) > 0,
          colors = ButtonDefaults.buttonColors(containerColor = NandhiRed),
          modifier = Modifier.testTag("submit_edit_service_button")
        ) {
          Text("Save & Submit for Approval")
        }
      },
      dismissButton = {
        TextButton(onClick = { editingService = null }) { Text("Cancel") }
      },
      title = { Text("Edit Service: ${svc.name}", fontWeight = FontWeight.Bold) },
      text = {
        Column(
          modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding(),
          verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          Text(
            "Service updates require Admin approval before changes become visible to customers.",
            fontSize = 11.5.sp,
            color = AutomotiveGray
          )
          OutlinedTextField(
            value = serviceName,
            onValueChange = { serviceName = it },
            label = { Text("Service Name") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("input_edit_service_name")
          )
          OutlinedTextField(
            value = serviceDesc,
            onValueChange = { serviceDesc = it },
            label = { Text("Service Description") },
            minLines = 2,
            modifier = Modifier.fillMaxWidth().testTag("input_edit_service_desc")
          )
          Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
              value = stdText,
              onValueChange = { stdText = it },
              label = { Text("Regular Price (₹)") },
              singleLine = true,
              modifier = Modifier.weight(1f).testTag("input_edit_std_price")
            )
            OutlinedTextField(
              value = offerText,
              onValueChange = { offerText = it },
              label = { Text("Offer Price (₹)") },
              singleLine = true,
              modifier = Modifier.weight(1f).testTag("input_edit_offer_price")
            )
          }
          OutlinedTextField(
            value = durationText,
            onValueChange = { durationText = it },
            label = { Text("Duration (minutes)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("input_edit_duration")
          )
        }
      }
    )
  }

  // Delete Service Confirmation Dialog (Prevents accidental deletion, preserves active bookings)
  if (deletingService != null) {
    val svc = deletingService!!

    AlertDialog(
      onDismissRequest = { deletingService = null },
      confirmButton = {
        Button(
          onClick = {
            val result = viewModel.deleteService(svc.id)
            deletingService = null
            if (result is com.example.data.repository.NandhiRepository.DeleteServiceResult.InactiveOnly) {
              deleteWarningMessage = "Service '${svc.name}' is attached to ${result.activeBookingCount} active booking(s). It has been marked inactive for new bookings while preserving all existing job cards and historical records."
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = NandhiRed),
          modifier = Modifier.testTag("confirm_delete_service_button")
        ) {
          Text("DELETE")
        }
      },
      dismissButton = {
        TextButton(onClick = { deletingService = null }) {
          Text("CANCEL")
        }
      },
      title = {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Default.Warning, contentDescription = null, tint = NandhiRed, modifier = Modifier.size(22.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text("Delete Service?", fontWeight = FontWeight.Bold)
        }
      },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text("Are you sure you want to delete this service?", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
          Text(
            "Service: ${svc.name}\nExisting customer bookings and service history will remain safe and intact.",
            fontSize = 12.sp,
            color = AutomotiveGray
          )
        }
      }
    )
  }

  // Delete Warning / Notice Dialog
  if (deleteWarningMessage != null) {
    AlertDialog(
      onDismissRequest = { deleteWarningMessage = null },
      confirmButton = {
        Button(onClick = { deleteWarningMessage = null }) {
          Text("Understood")
        }
      },
      title = { Text("Safe Deletion Applied", fontWeight = FontWeight.Bold) },
      text = {
        Text(deleteWarningMessage!!, fontSize = 13.sp)
      }
    )
  }
}
