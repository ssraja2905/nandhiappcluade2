package com.example.ui.screens.admin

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
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.*
import com.example.data.repository.NandhiRepository
import com.example.ui.theme.*
import com.example.ui.viewmodel.NandhiViewModel
import com.example.util.ValidationUtils

@Composable
fun AdminWorkshopsManagement(
  viewModel: NandhiViewModel,
  modifier: Modifier = Modifier
) {
  val allWorkshops by viewModel.workshops.collectAsState()
  val allBookings by viewModel.bookings.collectAsState()
  val categories by viewModel.categories.collectAsState()

  var searchQuery by remember { mutableStateOf("") }
  var filterStatus by remember { mutableStateOf("ALL") } // ALL, ACTIVE, INACTIVE, PENDING

  // Dialog states
  var viewingWorkshop by remember { mutableStateOf<Workshop?>(null) }
  var editingWorkshop by remember { mutableStateOf<Workshop?>(null) }
  var isAddingNewWorkshop by remember { mutableStateOf(false) }
  var deletingWorkshop by remember { mutableStateOf<Workshop?>(null) }
  var deleteNoticeMessage by remember { mutableStateOf<String?>(null) }

  // Services Under Workshop management state
  var managingServicesWorkshop by remember { mutableStateOf<Workshop?>(null) }
  var editingService by remember { mutableStateOf<WorkshopService?>(null) }
  var isAddingNewService by remember { mutableStateOf(false) }
  var deletingService by remember { mutableStateOf<WorkshopService?>(null) }
  var serviceDeleteNotice by remember { mutableStateOf<String?>(null) }

  val filteredWorkshops = remember(allWorkshops, searchQuery, filterStatus) {
    var list = allWorkshops
    if (searchQuery.isNotBlank()) {
      list = list.filter {
        it.name.contains(searchQuery, ignoreCase = true) ||
        it.ownerName.contains(searchQuery, ignoreCase = true) ||
        it.locality.contains(searchQuery, ignoreCase = true) ||
        it.city.contains(searchQuery, ignoreCase = true) ||
        it.phone.contains(searchQuery, ignoreCase = true)
      }
    }
    when (filterStatus) {
      "ACTIVE" -> list.filter { it.isActive && it.approvalStatus == ApprovalStatus.APPROVED }
      "INACTIVE" -> list.filter { !it.isActive }
      "PENDING" -> list.filter { it.approvalStatus == ApprovalStatus.PENDING }
      else -> list
    }
  }

  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(12.dp)
  ) {
    // Header with Stats & Add Workshop Button
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically
    ) {
      Column {
        Text("Workshop & Service Network", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        Text("${allWorkshops.size} registered garages across Tamil Nadu", fontSize = 11.5.sp, color = AutomotiveGray)
      }

      Button(
        onClick = { isAddingNewWorkshop = true },
        colors = ButtonDefaults.buttonColors(
          containerColor = NandhiRed,
          contentColor = Color.White
        ),
        shape = RoundedCornerShape(8.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        modifier = Modifier.testTag("admin_add_workshop_button")
      ) {
        Icon(Icons.Default.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(4.dp))
        Text("+ Add Workshop", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, softWrap = false)
      }
    }

    // Search and Status Filter Chips
    OutlinedTextField(
      value = searchQuery,
      onValueChange = { searchQuery = it },
      placeholder = { Text("Search by workshop name, owner, locality, phone...") },
      leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = AutomotiveGray) },
      trailingIcon = {
        if (searchQuery.isNotEmpty()) {
          IconButton(onClick = { searchQuery = "" }) {
            Icon(Icons.Default.Clear, contentDescription = "Clear", tint = AutomotiveGray)
          }
        }
      },
      singleLine = true,
      shape = RoundedCornerShape(10.dp),
      modifier = Modifier.fillMaxWidth().testTag("admin_workshop_search_input")
    )

    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      listOf("ALL" to "All (${allWorkshops.size})", "ACTIVE" to "Active (${allWorkshops.count { it.isActive && it.approvalStatus == ApprovalStatus.APPROVED }})", "PENDING" to "Pending (${allWorkshops.count { it.approvalStatus == ApprovalStatus.PENDING }})", "INACTIVE" to "Inactive (${allWorkshops.count { !it.isActive }})").forEach { (key, label) ->
        FilterChip(
          selected = filterStatus == key,
          onClick = { filterStatus = key },
          label = { Text(label, fontSize = 11.sp) }
        )
      }
    }

    if (deleteNoticeMessage != null) {
      Surface(shape = RoundedCornerShape(8.dp), color = Color(0xFFFEF3C7)) {
        Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Default.Info, contentDescription = null, tint = Color(0xFFB45309), modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text(deleteNoticeMessage!!, fontSize = 12.sp, color = Color(0xFFB45309), modifier = Modifier.weight(1f))
          IconButton(onClick = { deleteNoticeMessage = null }, modifier = Modifier.size(20.dp)) {
            Icon(Icons.Default.Close, contentDescription = null, tint = Color(0xFFB45309))
          }
        }
      }
    }

    // Workshop List
    if (filteredWorkshops.isEmpty()) {
      Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
        Text("No workshops found matching filter criteria.", modifier = Modifier.padding(16.dp), color = AutomotiveGray, fontSize = 13.sp)
      }
    } else {
      filteredWorkshops.forEach { ws ->
        val bookingCount = allBookings.count { it.workshopId == ws.id }
        Card(
          shape = RoundedCornerShape(14.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
          modifier = Modifier.fillMaxWidth().testTag("admin_workshop_card_${ws.id}")
        ) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // Row 1: Name and Status Badges
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.Top
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Text(ws.name, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                  if (ws.isVerified) {
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(Icons.Default.Verified, contentDescription = "Verified", tint = StatusBlue, modifier = Modifier.size(16.dp))
                  }
                }
                Text("Owner: ${ws.ownerName} • ${ws.phone}", fontSize = 12.sp, color = AutomotiveGray)
                Text("${ws.locality}, ${ws.city} • GST: ${ws.gstNumber}", fontSize = 11.5.sp, color = AutomotiveGray)
              }

              Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Surface(
                  shape = RoundedCornerShape(6.dp),
                  color = when (ws.approvalStatus) {
                    ApprovalStatus.APPROVED -> StatusGreenBg
                    ApprovalStatus.PENDING -> StatusOrangeBg
                    ApprovalStatus.REJECTED -> Color(0xFFFEE2E2)
                  }
                ) {
                  Text(
                    ws.approvalStatus.name,
                    style = MaterialTheme.typography.labelSmall.copy(
                      fontWeight = FontWeight.Bold,
                      color = when (ws.approvalStatus) {
                        ApprovalStatus.APPROVED -> StatusGreen
                        ApprovalStatus.PENDING -> StatusOrange
                        ApprovalStatus.REJECTED -> NandhiRed
                      }
                    ),
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                  )
                }

                Surface(
                  shape = RoundedCornerShape(6.dp),
                  color = if (ws.isActive) Color(0xFFEFF6FF) else Color(0xFFF1F5F9)
                ) {
                  Text(
                    if (ws.isActive) "ACTIVE" else "INACTIVE",
                    style = MaterialTheme.typography.labelSmall.copy(
                      fontWeight = FontWeight.Bold,
                      color = if (ws.isActive) StatusBlue else AutomotiveGray
                    ),
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                  )
                }
              }
            }

            // Row 2: Metrics Strip
            Surface(
              shape = RoundedCornerShape(8.dp),
              color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
              modifier = Modifier.fillMaxWidth()
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween
              ) {
                Text("Services: ${ws.services.count { !it.isDeleted }}", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Text("Bookings: $bookingCount", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Text("Rating: ${ws.rating}★", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = NandhiRed)
                Text("Reg: ${ws.registrationDate}", fontSize = 11.sp, color = AutomotiveGray)
              }
            }

            // Row 2b: Admin Authorization for PRO Version & Workshop My Shop (PRO)
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = if (ws.isProEnabled) Color(0xFFEEF2FF) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
              modifier = Modifier.fillMaxWidth()
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                  modifier = Modifier.weight(1f)
                ) {
                  Icon(
                    imageVector = if (ws.isProEnabled) Icons.Default.WorkspacePremium else Icons.Default.Lock,
                    contentDescription = null,
                    tint = if (ws.isProEnabled) StatusBlue else AutomotiveGray,
                    modifier = Modifier.size(16.dp)
                  )
                  Column {
                    Text(
                      text = if (ws.isProEnabled) "PRO Version Plan: Enabled" else "PRO Version Plan: Locked",
                      fontSize = 11.5.sp,
                      fontWeight = FontWeight.Bold,
                      color = if (ws.isProEnabled) StatusBlue else MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                      text = if (ws.isProEnabled) "CRM Pro, ERP Floor, HRMS & My Shop unlocked" else "Standard tier only (CRM/ERP/My Shop locked)",
                      fontSize = 10.sp,
                      color = AutomotiveGray
                    )
                  }
                }
                Switch(
                  checked = ws.isProEnabled,
                  onCheckedChange = { enabled -> viewModel.toggleWorkshopProEnabled(ws.id, enabled) },
                  modifier = Modifier.testTag("toggle_pro_${ws.id}")
                )
              }
            }

            Surface(
              shape = RoundedCornerShape(10.dp),
              color = if (ws.isShopEnabled) StatusGreenBg.copy(alpha = 0.7f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
              modifier = Modifier.fillMaxWidth()
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                  modifier = Modifier.weight(1f)
                ) {
                  Icon(
                    imageVector = if (ws.isShopEnabled) Icons.Default.Storefront else Icons.Default.Lock,
                    contentDescription = null,
                    tint = if (ws.isShopEnabled) StatusGreen else AutomotiveGray,
                    modifier = Modifier.size(16.dp)
                  )
                  Column {
                    Text(
                      text = if (ws.isShopEnabled) "My Shop (PRO): Authorized" else "My Shop (PRO): Locked",
                      fontSize = 11.5.sp,
                      fontWeight = FontWeight.Bold,
                      color = if (ws.isShopEnabled) StatusGreen else MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                      text = if (ws.isShopEnabled) "Workshop can publish & sell inside CRM/ERP PRO → My Shop" else "Enable to authorize My Shop for this PRO workshop",
                      fontSize = 10.sp,
                      color = AutomotiveGray
                    )
                  }
                }
                Switch(
                  checked = ws.isShopEnabled,
                  onCheckedChange = { enabled -> viewModel.toggleWorkshopShopEnabled(ws.id, enabled) },
                  modifier = Modifier.testTag("toggle_shop_${ws.id}")
                )
              }
            }

            // Row 3: Action Buttons (View, Services, Activate/Deactivate, Edit, Delete)
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              verticalAlignment = Alignment.CenterVertically
            ) {
              OutlinedButton(
                onClick = { viewingWorkshop = ws },
                colors = ButtonDefaults.outlinedButtonColors(contentColor = NandhiRed),
                border = androidx.compose.foundation.BorderStroke(1.dp, NandhiRed.copy(alpha = 0.5f)),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                modifier = Modifier.weight(1f).testTag("view_workshop_${ws.id}")
              ) {
                Text("View", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = NandhiRed, maxLines = 1, softWrap = false)
              }

              Button(
                onClick = { managingServicesWorkshop = ws },
                colors = ButtonDefaults.buttonColors(
                  containerColor = StatusBlue,
                  contentColor = Color.White
                ),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                modifier = Modifier.weight(1.3f).testTag("manage_services_${ws.id}")
              ) {
                Icon(Icons.Default.Build, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
                Spacer(modifier = Modifier.width(3.dp))
                Text("Services (${ws.services.count { !it.isDeleted }})", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
              }

              IconButton(
                onClick = { viewModel.toggleWorkshopActive(ws.id) },
                modifier = Modifier.size(34.dp).testTag("toggle_active_${ws.id}")
              ) {
                Icon(
                  imageVector = if (ws.isActive) Icons.Default.CheckCircle else Icons.Default.Block,
                  contentDescription = if (ws.isActive) "Deactivate" else "Activate",
                  tint = if (ws.isActive) StatusGreen else AutomotiveGray,
                  modifier = Modifier.size(20.dp)
                )
              }

              IconButton(
                onClick = { editingWorkshop = ws },
                modifier = Modifier.size(34.dp).testTag("edit_workshop_${ws.id}")
              ) {
                Icon(Icons.Default.Edit, contentDescription = "Edit", tint = AutomotiveGray, modifier = Modifier.size(18.dp))
              }

              IconButton(
                onClick = { deletingWorkshop = ws },
                modifier = Modifier.size(34.dp).testTag("delete_workshop_${ws.id}")
              ) {
                Icon(Icons.Default.DeleteOutline, contentDescription = "Delete", tint = NandhiRed, modifier = Modifier.size(18.dp))
              }
            }
          }
        }
      }
    }
  }

  // Workshop details dialog
  if (viewingWorkshop != null) {
    val ws = viewingWorkshop!!
    var showFullAccount by remember { mutableStateOf(false) }

    AlertDialog(
      onDismissRequest = { viewingWorkshop = null },
      confirmButton = {
        Button(
          onClick = { viewingWorkshop = null },
          colors = ButtonDefaults.buttonColors(containerColor = NandhiRed)
        ) {
          Text("Close")
        }
      },
      title = {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Default.Storefront, contentDescription = null, tint = NandhiRed)
          Spacer(modifier = Modifier.width(8.dp))
          Text(ws.name, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        }
      },
      text = {
        Column(
          modifier = Modifier
            .verticalScroll(rememberScrollState())
            .fillMaxWidth()
            .imePadding(),
          verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          DossierItem("Owner / Partner", ws.ownerName)
          DossierItem("Mobile Number", ws.phone)
          DossierItem("Email", ws.email)
          DossierItem("Address", "${ws.address}, ${ws.locality}, ${ws.city}, ${ws.state} - ${ws.pincode}")
          DossierItem("GPS Coordinates", "Lat: ${ws.latitude}, Long: ${ws.longitude}")
          DossierItem("GSTIN", ws.gstNumber)
          DossierItem("Hours & Holidays", "${ws.openingHours} • ${ws.weeklyHolidays}")
          DossierItem("Registration Date", ws.registrationDate)
          DossierItem("Approval Status", ws.approvalStatus.name)
          DossierItem("Platform Active", if (ws.isActive) "ACTIVE" else "INACTIVE")
          DossierItem("PRO Version Plan", if (ws.isProEnabled) "ENABLED (CRM/ERP/HRMS)" else "STANDARD (LOCKED)")
          DossierItem("My Shop (PRO) Feature", if (ws.isShopEnabled) "AUTHORIZED (ENABLED)" else "LOCKED (ADMIN APPROVAL REQUIRED)")

          // Banking details where permitted
          Surface(
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.fillMaxWidth()
          ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Text("Banking Details (Pmt Gateway):", fontWeight = FontWeight.Bold, fontSize = 12.sp)
              if (ws.bankingDetails != null) {
                val b = ws.bankingDetails!!
                Text("Holder: ${b.accountHolderName}", fontSize = 11.5.sp)
                Text("Bank: ${b.bankName} • ${b.branchName}", fontSize = 11.5.sp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Text("Account: ${if (showFullAccount) b.accountNumber else b.maskedAccountNumber}", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                  Spacer(modifier = Modifier.width(6.dp))
                  IconButton(onClick = { showFullAccount = !showFullAccount }, modifier = Modifier.size(20.dp)) {
                    Icon(if (showFullAccount) Icons.Default.VisibilityOff else Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(14.dp))
                  }
                }
                Text("IFSC: ${b.ifscCode}", fontSize = 11.5.sp)
                if (!b.upiId.isNullOrBlank()) Text("UPI ID: ${b.upiId}", fontSize = 11.5.sp, color = StatusBlue)
              } else {
                Text("No banking details added yet.", fontSize = 11.5.sp, color = AutomotiveGray)
              }
            }
          }

          DossierItem("About", ws.about)
        }
      }
    )
  }

  // Add / edit workshop dialog
  if (isAddingNewWorkshop || editingWorkshop != null) {
    val isEdit = editingWorkshop != null
    val target = editingWorkshop

    var formName by remember { mutableStateOf(target?.name ?: "") }
    var formOwner by remember { mutableStateOf(target?.ownerName ?: "") }
    var formPhone by remember { mutableStateOf(target?.phone ?: "") }
    var formEmail by remember { mutableStateOf(target?.email ?: "") }
    var formAddress by remember { mutableStateOf(target?.address ?: "Cross Cut Road, Gandhipuram") }
    var formLocality by remember { mutableStateOf(target?.locality ?: "Gandhipuram") }
    var formCity by remember { mutableStateOf(target?.city ?: "Coimbatore") }
    var formState by remember { mutableStateOf(target?.state ?: "Tamil Nadu") }
    var formPincode by remember { mutableStateOf(target?.pincode ?: "641012") }
    var formGst by remember { mutableStateOf(target?.gstNumber ?: "33AABCN1234F1Z0") }
    var formHours by remember { mutableStateOf(target?.openingHours ?: "08:30 AM - 08:30 PM") }
    var formProEnabled by remember { mutableStateOf(target?.isProEnabled ?: false) }
    var formShopEnabled by remember { mutableStateOf(target?.isShopEnabled ?: false) }
    var formError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
      onDismissRequest = {
        isAddingNewWorkshop = false
        editingWorkshop = null
      },
      confirmButton = {
        Button(
          onClick = {
            if (formName.isBlank() || formOwner.isBlank() || formPhone.isBlank() || formEmail.isBlank()) {
              formError = "Please complete all mandatory workshop fields."
              return@Button
            }

            val phoneVal = ValidationUtils.validateIndianMobile(formPhone)
            if (!phoneVal.isValid) {
              formError = phoneVal.errorMessage
              return@Button
            }

            val emailVal = ValidationUtils.validateEmail(formEmail)
            if (!emailVal.isValid) {
              formError = emailVal.errorMessage
              return@Button
            }

            if (isEdit && target != null) {
              val updated = target.copy(
                name = formName.trim(),
                ownerName = formOwner.trim(),
                phone = formPhone.trim(),
                email = formEmail.trim(),
                address = formAddress.trim(),
                locality = formLocality.trim(),
                city = formCity.trim(),
                state = formState.trim(),
                pincode = formPincode.trim(),
                gstNumber = formGst.trim(),
                openingHours = formHours.trim(),
                isProEnabled = formProEnabled || formShopEnabled,
                isShopEnabled = formShopEnabled
              )
              viewModel.updateWorkshop(updated)
              viewModel.toggleWorkshopProEnabled(updated.id, formProEnabled || formShopEnabled)
              viewModel.toggleWorkshopShopEnabled(updated.id, formShopEnabled)
            } else {
              val newWs = Workshop(
                id = "ws_${System.currentTimeMillis()}",
                name = formName.trim(),
                ownerName = formOwner.trim(),
                phone = formPhone.trim(),
                email = formEmail.trim(),
                address = formAddress.trim(),
                locality = formLocality.trim(),
                city = formCity.trim(),
                state = formState.trim(),
                pincode = formPincode.trim(),
                latitude = 11.0182,
                longitude = 76.9674,
                distanceKm = 2.0,
                rating = 5.0,
                reviewCount = 0,
                startingPrice = 299,
                isVerified = true,
                isOpen = true,
                openingHours = formHours.trim(),
                gstNumber = formGst.trim(),
                categories = listOf("cat_align", "cat_tyre", "cat_wash"),
                services = listOf(
                  WorkshopService("s_init_${System.currentTimeMillis()}", "cat_align", "3D Wheel Alignment", "Precision computer calibration", 30, 450, 399)
                ),
                approvalStatus = ApprovalStatus.APPROVED,
                registrationDate = "Today, 10:00 AM",
                isActive = true,
                isProEnabled = formProEnabled || formShopEnabled,
                isShopEnabled = formShopEnabled
              )
              viewModel.addWorkshop(newWs)
            }

            isAddingNewWorkshop = false
            editingWorkshop = null
          },
          colors = ButtonDefaults.buttonColors(containerColor = NandhiRed)
        ) {
          Text(if (isEdit) "Save Changes" else "Add Workshop")
        }
      },
      dismissButton = {
        TextButton(onClick = {
          isAddingNewWorkshop = false
          editingWorkshop = null
        }) { Text("Cancel") }
      },
      title = { Text(if (isEdit) "Edit Workshop Details" else "+ Add New Workshop", fontWeight = FontWeight.Bold) },
      text = {
        Column(
          modifier = Modifier
            .verticalScroll(rememberScrollState())
            .fillMaxWidth()
            .imePadding(),
          verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          if (formError != null) {
            Surface(shape = RoundedCornerShape(8.dp), color = Color(0xFFFEE2E2)) {
              Text(formError!!, color = NandhiRed, fontSize = 12.sp, modifier = Modifier.padding(8.dp))
            }
          }

          OutlinedTextField(
            value = formName,
            onValueChange = { formName = it },
            label = { Text("Workshop Name *") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("admin_ws_name_input")
          )

          OutlinedTextField(
            value = formOwner,
            onValueChange = { formOwner = it },
            label = { Text("Owner / Managing Partner *") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("admin_ws_owner_input")
          )

          OutlinedTextField(
            value = formPhone,
            onValueChange = { if (it.all { ch -> ch.isDigit() }) formPhone = it },
            label = { Text("Mobile Number (10 digits) *") },
            prefix = { Text("+91 ") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("admin_ws_phone_input")
          )

          OutlinedTextField(
            value = formEmail,
            onValueChange = { formEmail = it },
            label = { Text("Email Address *") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("admin_ws_email_input")
          )

          OutlinedTextField(
            value = formAddress,
            onValueChange = { formAddress = it },
            label = { Text("Street Address") },
            modifier = Modifier.fillMaxWidth()
          )

          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(
              value = formLocality,
              onValueChange = { formLocality = it },
              label = { Text("Locality") },
              modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
              value = formCity,
              onValueChange = { formCity = it },
              label = { Text("City") },
              modifier = Modifier.weight(1f)
            )
          }

          OutlinedTextField(
            value = formGst,
            onValueChange = { formGst = it },
            label = { Text("GSTIN") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
          )

          Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text("PRO Version Access (CRM/ERP/HRMS)", fontWeight = FontWeight.Bold, fontSize = 13.sp)
              Text("Unlocks CRM Pro, ERP Floor, HRMS & My Shop eligibility", fontSize = 11.sp, color = AutomotiveGray)
            }
            Switch(
              checked = formProEnabled,
              onCheckedChange = {
                formProEnabled = it
                if (!it) formShopEnabled = false
              }
            )
          }

          Row(
            modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text("Authorize My Shop Feature", fontWeight = FontWeight.Bold, fontSize = 13.sp)
              Text("Enable PRO + let workshop sell inside CRM/ERP PRO → My Shop", fontSize = 11.sp, color = AutomotiveGray)
            }
            Switch(
              checked = formShopEnabled,
              onCheckedChange = {
                formShopEnabled = it
                if (it) formProEnabled = true
              }
            )
          }
        }
      }
    )
  }

  // Delete Workshop Confirmation Dialog
  if (deletingWorkshop != null) {
    val ws = deletingWorkshop!!
    AlertDialog(
      onDismissRequest = { deletingWorkshop = null },
      confirmButton = {
        Button(
          onClick = {
            val result = viewModel.deleteWorkshop(ws.id)
            deletingWorkshop = null
            when (result) {
              is NandhiRepository.DeleteWorkshopResult.Deleted -> {
                deleteNoticeMessage = "Workshop '${ws.name}' was permanently removed."
              }
              is NandhiRepository.DeleteWorkshopResult.DeactivatedDueToBookings -> {
                deleteNoticeMessage = "Workshop '${ws.name}' has ${result.bookingCount} historical/active bookings. Safely deactivated to preserve customer booking history."
              }
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = NandhiRed)
        ) {
          Text("Confirm Delete")
        }
      },
      dismissButton = {
        TextButton(onClick = { deletingWorkshop = null }) { Text("Cancel") }
      },
      title = { Text("Delete Workshop?", fontWeight = FontWeight.Bold) },
      text = {
        Text("Are you sure you want to delete '${ws.name}'? If bookings or job cards exist, it will be soft-deactivated to preserve historical records.")
      }
    )
  }

  // Services list for the selected workshop
  if (managingServicesWorkshop != null) {
    val activeWsId = managingServicesWorkshop!!.id
    val currentWs = allWorkshops.find { it.id == activeWsId } ?: managingServicesWorkshop!!
    val activeServices = currentWs.services.filter { !it.isDeleted }

    AlertDialog(
      onDismissRequest = { managingServicesWorkshop = null },
      confirmButton = {
        Button(
          onClick = { managingServicesWorkshop = null },
          colors = ButtonDefaults.buttonColors(containerColor = NandhiRed)
        ) {
          Text("Done")
        }
      },
      title = {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text("Services Catalog", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text(currentWs.name, fontSize = 12.sp, color = AutomotiveGray)
          }

          Button(
            onClick = { isAddingNewService = true },
            colors = ButtonDefaults.buttonColors(containerColor = StatusGreen),
            shape = RoundedCornerShape(8.dp),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
            modifier = Modifier.testTag("admin_add_service_button")
          ) {
            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(14.dp))
            Spacer(modifier = Modifier.width(3.dp))
            Text("Add Service", fontSize = 11.5.sp)
          }
        }
      },
      text = {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 480.dp)
            .verticalScroll(rememberScrollState())
            .imePadding(),
          verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          if (serviceDeleteNotice != null) {
            Surface(shape = RoundedCornerShape(6.dp), color = Color(0xFFFEF3C7)) {
              Text(serviceDeleteNotice!!, color = Color(0xFFB45309), fontSize = 11.sp, modifier = Modifier.padding(6.dp))
            }
          }

          if (activeServices.isEmpty()) {
            Text("No services listed yet under this workshop.", color = AutomotiveGray, fontSize = 12.sp)
          } else {
            activeServices.forEach { svc ->
              Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
              ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                  ) {
                    Column(modifier = Modifier.weight(1f)) {
                      Text(svc.name, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                      Text(svc.description, fontSize = 11.sp, color = AutomotiveGray, maxLines = 2)
                    }

                    Surface(
                      shape = RoundedCornerShape(4.dp),
                      color = if (svc.isAvailable) StatusGreenBg else Color(0xFFFEE2E2)
                    ) {
                      Text(
                        if (svc.isAvailable) "LIVE" else "PAUSED",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (svc.isAvailable) StatusGreen else NandhiRed,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                      )
                    }
                  }

                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                      Text("₹${svc.effectivePrice}", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = NandhiRed)
                      if (svc.offerPrice != null) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Reg: ₹${svc.standardPrice}", fontSize = 11.sp, color = AutomotiveGray)
                      }
                      Spacer(modifier = Modifier.width(8.dp))
                      Text("(${svc.durationMinutes} min)", fontSize = 11.sp, color = AutomotiveGray)
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                      // Toggle Active
                      IconButton(
                        onClick = { viewModel.adminToggleServiceActive(currentWs.id, svc.id) },
                        modifier = Modifier.size(28.dp)
                      ) {
                        Icon(
                          if (svc.isAvailable) Icons.Default.ToggleOn else Icons.Default.ToggleOff,
                          contentDescription = "Toggle availability",
                          tint = if (svc.isAvailable) StatusGreen else AutomotiveGray
                        )
                      }

                      // Edit Service
                      IconButton(
                        onClick = { editingService = svc },
                        modifier = Modifier.size(28.dp)
                      ) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit", tint = AutomotiveGray, modifier = Modifier.size(16.dp))
                      }

                      // Delete Service
                      IconButton(
                        onClick = { deletingService = svc },
                        modifier = Modifier.size(28.dp)
                      ) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = "Delete", tint = NandhiRed, modifier = Modifier.size(16.dp))
                      }
                    }
                  }
                }
              }
            }
          }
        }
      }
    )
  }

  // Add / edit service dialog
  if (isAddingNewService || editingService != null) {
    val targetWs = managingServicesWorkshop
    val isEdit = editingService != null
    val targetSvc = editingService

    var svcName by remember { mutableStateOf(targetSvc?.name ?: "") }
    var svcDesc by remember { mutableStateOf(targetSvc?.description ?: "") }
    var svcStdPrice by remember { mutableStateOf(targetSvc?.standardPrice?.toString() ?: "500") }
    var svcOfferPrice by remember { mutableStateOf(targetSvc?.offerPrice?.toString() ?: "") }
    var svcDuration by remember { mutableStateOf(targetSvc?.durationMinutes?.toString() ?: "30") }
    var svcCatId by remember { mutableStateOf(targetSvc?.categoryId ?: "cat_align") }
    var svcError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
      onDismissRequest = {
        isAddingNewService = false
        editingService = null
      },
      confirmButton = {
        Button(
          onClick = {
            if (svcName.isBlank() || svcStdPrice.isBlank() || targetWs == null) {
              svcError = "Service name and standard price are required."
              return@Button
            }

            val std = svcStdPrice.toIntOrNull() ?: 500
            val off = svcOfferPrice.toIntOrNull()
            val dur = svcDuration.toIntOrNull() ?: 30

            if (isEdit && targetSvc != null) {
              val updated = targetSvc.copy(
                name = svcName.trim(),
                description = svcDesc.trim(),
                categoryId = svcCatId,
                standardPrice = std,
                offerPrice = off,
                durationMinutes = dur
              )
              viewModel.adminUpdateService(targetWs.id, updated)
            } else {
              val newSvc = WorkshopService(
                id = "s_adm_${System.currentTimeMillis()}",
                categoryId = svcCatId,
                name = svcName.trim(),
                description = svcDesc.trim(),
                durationMinutes = dur,
                standardPrice = std,
                offerPrice = off,
                isAvailable = true,
                approvalStatus = ApprovalStatus.APPROVED
              )
              viewModel.adminAddService(targetWs.id, newSvc)
            }

            isAddingNewService = false
            editingService = null
          },
          colors = ButtonDefaults.buttonColors(containerColor = NandhiRed)
        ) {
          Text(if (isEdit) "Update Service" else "Add Service")
        }
      },
      dismissButton = {
        TextButton(onClick = {
          isAddingNewService = false
          editingService = null
        }) { Text("Cancel") }
      },
      title = { Text(if (isEdit) "Edit Workshop Service" else "+ Add Service to Workshop", fontWeight = FontWeight.Bold) },
      text = {
        Column(
          modifier = Modifier
            .verticalScroll(rememberScrollState())
            .fillMaxWidth()
            .imePadding(),
          verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          if (svcError != null) {
            Text(svcError!!, color = NandhiRed, fontSize = 11.sp)
          }

          OutlinedTextField(
            value = svcName,
            onValueChange = { svcName = it },
            label = { Text("Service Name (e.g. 3D Wheel Alignment) *") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("admin_svc_name_input")
          )

          OutlinedTextField(
            value = svcDesc,
            onValueChange = { svcDesc = it },
            label = { Text("Service Description") },
            minLines = 2,
            modifier = Modifier.fillMaxWidth()
          )

          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(
              value = svcStdPrice,
              onValueChange = { if (it.all { ch -> ch.isDigit() }) svcStdPrice = it },
              label = { Text("Regular Price (₹) *") },
              singleLine = true,
              modifier = Modifier.weight(1f).testTag("admin_svc_std_price_input")
            )

            OutlinedTextField(
              value = svcOfferPrice,
              onValueChange = { if (it.all { ch -> ch.isDigit() }) svcOfferPrice = it },
              label = { Text("Offer Price (₹)") },
              singleLine = true,
              modifier = Modifier.weight(1f)
            )
          }

          OutlinedTextField(
            value = svcDuration,
            onValueChange = { if (it.all { ch -> ch.isDigit() }) svcDuration = it },
            label = { Text("Duration (Minutes)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
          )
        }
      }
    )
  }

  // Delete Service Confirmation (Soft-Delete preservation)
  if (deletingService != null && managingServicesWorkshop != null) {
    val svc = deletingService!!
    val ws = managingServicesWorkshop!!

    AlertDialog(
      onDismissRequest = { deletingService = null },
      confirmButton = {
        Button(
          onClick = {
            val result = viewModel.adminDeleteService(ws.id, svc.id)
            deletingService = null
            when (result) {
              is NandhiRepository.DeleteServiceResult.Success -> {
                serviceDeleteNotice = "Service '${svc.name}' removed from active offerings."
              }
              is NandhiRepository.DeleteServiceResult.InactiveOnly -> {
                serviceDeleteNotice = "Service '${svc.name}' has historical bookings. Soft-deleted/deactivated to preserve invoice and job-card records."
              }
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = NandhiRed)
        ) {
          Text("Confirm Delete")
        }
      },
      dismissButton = {
        TextButton(onClick = { deletingService = null }) { Text("Cancel") }
      },
      title = { Text("Delete Service?", fontWeight = FontWeight.Bold) },
      text = {
        Text("Deleting '${svc.name}' will NOT destroy customer invoices or active booking records (soft-deletion is automatically applied if references exist).")
      }
    )
  }
}

@Composable
private fun DossierItem(label: String, value: String) {
  Column {
    Text(label, fontSize = 11.sp, color = AutomotiveGray, fontWeight = FontWeight.SemiBold)
    Text(value, fontSize = 13.sp, fontWeight = FontWeight.Normal)
  }
}
