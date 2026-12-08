package com.example.ui.screens.partner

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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.*
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun CreateJobCardDialog(
  bays: List<WorkshopBay>,
  employees: List<WorkshopEmployee>,
  customers: List<WorkshopCustomer>,
  bookings: List<Booking>,
  jobCards: List<JobCard>,
  workshopId: String,
  onDismiss: () -> Unit,
  onSave: (JobCard) -> Unit
) {
  var modeTab by remember { mutableStateOf(0) } // 0: From Booking, 1: Walk-in

  // Filter confirmed/in-progress bookings that don't have a job card yet
  val unassignedBookings = remember(bookings, jobCards) {
    val existingBookingIds = jobCards.mapNotNull { it.bookingId }.toSet()
    val existingRegs = jobCards.map { it.vehicleRegNumber }.toSet()
    bookings.filter { b ->
      b.id !in existingBookingIds &&
      b.vehicle.regNumber !in existingRegs &&
      (b.status == BookingStatus.REQUESTED || b.status == BookingStatus.ACCEPTED || b.status == BookingStatus.VEHICLE_RECEIVED || b.status == BookingStatus.SERVICE_STARTED)
    }
  }

  // Selected Booking (for Mode 0)
  var selectedBooking by remember { mutableStateOf<Booking?>(unassignedBookings.firstOrNull()) }

  // Walk-in fields (for Mode 1)
  var custName by remember { mutableStateOf("") }
  var custPhone by remember { mutableStateOf("") }
  var vehicleReg by remember { mutableStateOf("") }
  var vehicleModel by remember { mutableStateOf("") }
  var selectedCustomer by remember { mutableStateOf<WorkshopCustomer?>(null) }

  // Intake check-in fields (Common)
  var odometerKmStr by remember { mutableStateOf("32000") }
  var fuelLevel by remember { mutableStateOf("1/2") }
  var complaints by remember { mutableStateOf("") }
  var scratchesReport by remember { mutableStateOf("Inspected: minor road scratches on rear bumper") }
  var dentsPresent by remember { mutableStateOf(false) }
  var lightsFunctional by remember { mutableStateOf(true) }
  var tyresOk by remember { mutableStateOf(true) }
  var wipersFunctional by remember { mutableStateOf(true) }
  var spareWheelPresent by remember { mutableStateOf(true) }
  var toolkitPresent by remember { mutableStateOf(true) }
  var floorMatsPresent by remember { mutableStateOf(true) }
  var musicSystemPresent by remember { mutableStateOf(true) }
  var customerSignature by remember { mutableStateOf("") }
  var photosList by remember { mutableStateOf(listOf("front_bay_inspection.jpg", "odometer_cluster.jpg")) }
  var photoWarning by remember { mutableStateOf<String?>(null) }

  // Service Advisors (from CRM/HRMS staff)
  val serviceAdvisors = remember(employees) {
    employees.filter {
      it.role == EmployeeRole.SERVICE_ADVISOR ||
      it.role == EmployeeRole.MANAGER ||
      it.role == EmployeeRole.OWNER ||
      it.role == EmployeeRole.FLOOR_SUPERVISOR
    }.ifEmpty { employees }
  }

  // Technicians (active master or specialist technicians)
  val technicians = remember(employees) {
    employees.filter {
      it.role == EmployeeRole.MASTER_TECHNICIAN ||
      it.role == EmployeeRole.AC_ELECTRICAL_SPECIALIST ||
      it.role == EmployeeRole.ALIGNMENT_TECHNICIAN ||
      it.role == EmployeeRole.DETAILER_WASHER
    }
  }

  var selectedBay by remember { mutableStateOf(bays.firstOrNull()) }
  var selectedAdvisor by remember(serviceAdvisors) { mutableStateOf(serviceAdvisors.firstOrNull()) }
  var selectedTech by remember { mutableStateOf(technicians.firstOrNull()) }

  // Workload calculation: count active jobs for selected technician
  val techWorkload = remember(jobCards, selectedTech) {
    if (selectedTech == null) 0 else {
      jobCards.count {
        (it.technicianId == selectedTech!!.id || it.assignedTechnician.equals(selectedTech!!.name, ignoreCase = true)) &&
        it.stage != JobCardStage.CLOSED && it.stage != JobCardStage.CANCELLED
      }
    }
  }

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
        // Header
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
            IconButton(onClick = onDismiss, modifier = Modifier.testTag("close_create_jc_btn")) {
              Icon(Icons.Default.Close, contentDescription = "Close")
            }
            Text("Create Digital Job Card & Check-in", fontWeight = FontWeight.Bold, fontSize = 16.sp)
          }
        }

        // Mode Tab Row (From Confirmed Booking vs Walk-in)
        TabRow(
          selectedTabIndex = modeTab,
          containerColor = MaterialTheme.colorScheme.surface,
          contentColor = NandhiRed,
          modifier = Modifier.fillMaxWidth()
        ) {
          Tab(
            selected = modeTab == 0,
            onClick = { modeTab = 0 },
            text = { Text("From Confirmed Booking (${unassignedBookings.size})", fontWeight = FontWeight.Bold, fontSize = 13.sp) },
            modifier = Modifier.testTag("mode_from_booking_tab")
          )
          Tab(
            selected = modeTab == 1,
            onClick = { modeTab = 1 },
            text = { Text("Walk-in Customer", fontWeight = FontWeight.Bold, fontSize = 13.sp) },
            modifier = Modifier.testTag("mode_walkin_tab")
          )
        }

        LazyColumn(
          modifier = Modifier.weight(1f),
          contentPadding = PaddingValues(16.dp),
          verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
          if (modeTab == 0) {
            // Select Confirmed Booking
            item {
              Text("Select Confirmed Customer Booking:", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }

            if (unassignedBookings.isEmpty()) {
              item {
                Surface(
                  shape = RoundedCornerShape(10.dp),
                  color = MaterialTheme.colorScheme.surfaceVariant,
                  modifier = Modifier.fillMaxWidth()
                ) {
                  Text(
                    text = "No pending confirmed bookings without a job card. Use the 'Walk-in Customer' tab to create a direct garage work order.",
                    fontSize = 12.5.sp,
                    color = AutomotiveGray,
                    modifier = Modifier.padding(16.dp)
                  )
                }
              }
            } else {
              items(unassignedBookings) { b ->
                val isSelected = selectedBooking?.id == b.id
                val serviceNames = b.services.joinToString { it.name }.ifBlank { "Vehicle General Service" }
                Card(
                  shape = RoundedCornerShape(12.dp),
                  colors = CardDefaults.cardColors(
                    containerColor = if (isSelected) Color(0xFFFEE2E2) else MaterialTheme.colorScheme.surface
                  ),
                  border = if (isSelected) androidx.compose.foundation.BorderStroke(1.5.dp, NandhiRed) else null,
                  modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                      selectedBooking = b
                      odometerKmStr = b.vehicle.odometerKm.toString()
                      complaints = serviceNames
                    }
                    .testTag("select_booking_${b.id}")
                ) {
                  Row(
                    modifier = Modifier.padding(12.dp).fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    RadioButton(
                      selected = isSelected,
                      onClick = {
                        selectedBooking = b
                        odometerKmStr = b.vehicle.odometerKm.toString()
                        complaints = serviceNames
                      }
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                      Text("#${b.bookingNumber} • ${b.vehicle.make} ${b.vehicle.model}", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                      Text("${b.customerName} (${b.customerPhone}) • ${b.vehicle.regNumber}", fontSize = 12.sp, color = AutomotiveGray)
                      Text("Services: $serviceNames • ₹${b.totalAmount}", fontSize = 12.sp, color = StatusGreen, fontWeight = FontWeight.SemiBold)
                    }
                  }
                }
              }
            }
          } else {
            // Walk-in Customer Form
            item {
              Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
              ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                  Text("Customer & Vehicle Details", fontWeight = FontWeight.Bold, fontSize = 14.sp)

                  // Fast pick from existing customers
                  if (customers.isNotEmpty()) {
                    Text("Or Select Existing Customer:", fontSize = 11.5.sp, color = AutomotiveGray)
                    Row(
                      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                      horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                      customers.take(5).forEach { c ->
                        FilterChip(
                          selected = selectedCustomer?.id == c.id,
                          onClick = {
                            selectedCustomer = c
                            custName = c.name
                            custPhone = c.phone
                            if (c.vehicles.isNotEmpty()) {
                              val firstV = c.vehicles.first()
                              vehicleModel = firstV
                            }
                          },
                          label = { Text(c.name, fontSize = 11.sp) }
                        )
                      }
                    }
                  }

                  OutlinedTextField(
                    value = custName,
                    onValueChange = { custName = it },
                    label = { Text("Customer Name *") },
                    modifier = Modifier.fillMaxWidth().testTag("walkin_cust_name")
                  )

                  OutlinedTextField(
                    value = custPhone,
                    onValueChange = { custPhone = it },
                    label = { Text("Customer Mobile Number (10 Digits) *") },
                    modifier = Modifier.fillMaxWidth().testTag("walkin_cust_phone")
                  )

                  OutlinedTextField(
                    value = vehicleReg,
                    onValueChange = { vehicleReg = it },
                    label = { Text("Vehicle Registration Plate (e.g. TN 38 AB 1234) *") },
                    modifier = Modifier.fillMaxWidth().testTag("walkin_vehicle_reg")
                  )

                  OutlinedTextField(
                    value = vehicleModel,
                    onValueChange = { vehicleModel = it },
                    label = { Text("Make & Model (e.g. Hyundai Creta SX) *") },
                    modifier = Modifier.fillMaxWidth().testTag("walkin_vehicle_model")
                  )
                }
              }
            }
          }

          // Intake checklist & condition section
          item {
            Card(
              shape = RoundedCornerShape(14.dp),
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
              elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
              Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Intake Inspection & Condition Checklist", fontWeight = FontWeight.Bold, fontSize = 14.sp)

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                  OutlinedTextField(
                    value = odometerKmStr,
                    onValueChange = { odometerKmStr = it },
                    label = { Text("Odometer KM *") },
                    modifier = Modifier.weight(1f).testTag("jc_odometer_input")
                  )

                  OutlinedTextField(
                    value = fuelLevel,
                    onValueChange = { fuelLevel = it },
                    label = { Text("Fuel (1/4, 1/2, Full)") },
                    modifier = Modifier.weight(1f).testTag("jc_fuel_input")
                  )
                }

                OutlinedTextField(
                  value = complaints,
                  onValueChange = { complaints = it },
                  label = { Text("Customer Complaints & Reported Faults *") },
                  modifier = Modifier.fillMaxWidth().testTag("jc_complaints_input")
                )

                OutlinedTextField(
                  value = scratchesReport,
                  onValueChange = { scratchesReport = it },
                  label = { Text("Exterior Scratches / Dents Observation") },
                  modifier = Modifier.fillMaxWidth()
                )

                Text("Vehicle Condition Checklist:", fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp)
                data class CheckItem(val label: String, val checked: Boolean, val onToggle: (Boolean) -> Unit)
                val conditionItems = listOf(
                  CheckItem("Dents / Scratches Inspected", dentsPresent) { dentsPresent = it },
                  CheckItem("Lights & Indicators Functional", lightsFunctional) { lightsFunctional = it },
                  CheckItem("Tyres & Tread Condition OK", tyresOk) { tyresOk = it },
                  CheckItem("Wipers & Windshield Clear", wipersFunctional) { wipersFunctional = it },
                  CheckItem("Spare Tyre & Jack Present", spareWheelPresent) { spareWheelPresent = it },
                  CheckItem("Toolkit & Triangle Present", toolkitPresent) { toolkitPresent = it },
                  CheckItem("Floor Mats & Cabin Trim", floorMatsPresent) { floorMatsPresent = it },
                  CheckItem("Audio System / Dashcam Functional", musicSystemPresent) { musicSystemPresent = it }
                )
                conditionItems.forEach { item ->
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    Text(item.label, fontSize = 12.sp, color = AutomotiveGray)
                    Switch(
                      checked = item.checked,
                      onCheckedChange = item.onToggle
                    )
                  }
                }

                // Check-in photo upload section
                Spacer(modifier = Modifier.height(4.dp))
                Text("Check-in Photos (Firebase Storage, Max 5MB per photo):", fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp)
                Row(
                  modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  photosList.forEach { photoName ->
                    Surface(
                      shape = RoundedCornerShape(8.dp),
                      color = MaterialTheme.colorScheme.surfaceVariant,
                      border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                    ) {
                      Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                      ) {
                        Icon(Icons.Default.PhotoCamera, contentDescription = null, modifier = Modifier.size(13.dp), tint = StatusBlue)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(photoName, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                      }
                    }
                  }

                  OutlinedButton(
                    onClick = {
                      if (photosList.size < 5) {
                        photosList = photosList + listOf("intake_img_${System.currentTimeMillis().toString().takeLast(4)}.jpg")
                        photoWarning = null
                      } else {
                        photoWarning = "Maximum 5 check-in inspection photos allowed."
                      }
                    },
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                  ) {
                    Icon(Icons.Default.AddAPhoto, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("+ Add Photo", fontSize = 11.sp)
                  }
                }
                if (photoWarning != null) {
                  Text(photoWarning!!, fontSize = 11.sp, color = NandhiRed)
                }

                OutlinedTextField(
                  value = customerSignature,
                  onValueChange = { customerSignature = it },
                  label = { Text("Customer Intake Sign / Authorised Name (Optional)") },
                  modifier = Modifier.fillMaxWidth()
                )
              }
            }
          }

          // Bay & technician assignment with workload warning
          item {
            Card(
              shape = RoundedCornerShape(14.dp),
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
              elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
              Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Bay & Technician Allocation", fontWeight = FontWeight.Bold, fontSize = 14.sp)

                Text("Allocate Service Bay:", fontSize = 12.sp, color = AutomotiveGray)
                Row(
                  modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                  horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                  bays.forEach { b ->
                    FilterChip(
                      selected = selectedBay?.id == b.id,
                      onClick = { selectedBay = b },
                      label = { Text("${b.name} (${if (b.isOccupied) "Occupied" else "Free"})", fontSize = 11.5.sp) }
                    )
                  }
                }

                Text("Service Advisor (from CRM/HRMS):", fontSize = 12.sp, color = AutomotiveGray)
                Row(
                  modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                  horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                  serviceAdvisors.forEach { adv ->
                    FilterChip(
                      selected = selectedAdvisor?.id == adv.id,
                      onClick = { selectedAdvisor = adv },
                      label = { Text("${adv.name} (${adv.role.displayName})", fontSize = 11.5.sp) }
                    )
                  }
                }

                Text("Assign Technician:", fontSize = 12.sp, color = AutomotiveGray)
                Row(
                  modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                  horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                  technicians.forEach { tech ->
                    FilterChip(
                      selected = selectedTech?.id == tech.id,
                      onClick = { selectedTech = tech },
                      label = { Text(tech.name, fontSize = 11.5.sp) }
                    )
                  }
                }

                // Workload indicator & warning
                if (selectedTech != null) {
                  Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (techWorkload >= 2) Color(0xFFFEF3C7) else StatusGreenBg,
                    modifier = Modifier.fillMaxWidth()
                  ) {
                    Row(
                      modifier = Modifier.padding(10.dp),
                      verticalAlignment = Alignment.CenterVertically
                    ) {
                      Icon(
                        if (techWorkload >= 2) Icons.Default.Warning else Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = if (techWorkload >= 2) Color(0xFFD97706) else StatusGreen,
                        modifier = Modifier.size(16.dp)
                      )
                      Spacer(modifier = Modifier.width(6.dp))
                      Text(
                        text = if (techWorkload >= 2) {
                          "⚠️ Workload Warning: ${selectedTech!!.name} has $techWorkload active jobs in bay (Over Capacity)!"
                        } else {
                          "Workload Normal: ${selectedTech!!.name} has $techWorkload active jobs in bay."
                        },
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (techWorkload >= 2) Color(0xFF92400E) else StatusGreen
                      )
                    }
                  }
                }
              }
            }
          }
        }

        // Bottom Actions
        Surface(
          color = MaterialTheme.colorScheme.surface,
          tonalElevation = 4.dp,
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(16.dp),
            horizontalArrangement = Arrangement.End
          ) {
            TextButton(onClick = onDismiss) { Text("Cancel") }
            Spacer(modifier = Modifier.width(10.dp))
            Button(
              onClick = {
                val now = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date())
                val odo = odometerKmStr.toIntOrNull() ?: 30000
                val jcNo = "JC-2026-${(1000..9999).random()}"

                if (modeTab == 0 && selectedBooking != null) {
                  val b = selectedBooking!!
                  val newJc = JobCard(
                    id = "jc_${System.currentTimeMillis()}",
                    jobCardNumber = jcNo,
                    workshopId = workshopId,
                    customerName = b.customerName,
                    customerPhone = b.customerPhone,
                    vehicleRegNumber = b.vehicle.regNumber,
                    vehicleMakeModel = "${b.vehicle.make} ${b.vehicle.model}",
                    odometerKm = odo,
                    fuelLevel = fuelLevel,
                    assignedBay = selectedBay?.name ?: "Bay 1",
                    assignedTechnician = selectedTech?.name ?: "Santhosh Raj",
                    serviceAdvisorName = selectedAdvisor?.name ?: "Santhosh Raj",
                    serviceAdvisorId = selectedAdvisor?.id ?: "",
                    stage = JobCardStage.CHECK_IN,
                    customerComplaints = complaints.ifBlank { b.services.joinToString { it.name }.ifBlank { "General Check-up & Service" } },
                    estimatedDeliveryTime = "${b.scheduledDate}, 6:00 PM",
                    createdAt = now,
                    totalEstimatedCost = b.totalAmount,
                    customerId = b.customerId,
                    vehicleId = b.vehicle.id,
                    bookingId = b.id,
                    source = JobCardSource.BOOKING,
                    technicianId = selectedTech?.id ?: "",
                    bayId = selectedBay?.id ?: "",
                    scratchesReport = scratchesReport,
                    spareWheelPresent = spareWheelPresent,
                    toolkitPresent = toolkitPresent,
                    floorMatsPresent = floorMatsPresent,
                    musicSystemPresent = musicSystemPresent,
                    customerSignature = customerSignature.ifBlank { null },
                    photos = photosList,
                    conditionChecklist = mapOf(
                      "dents" to dentsPresent,
                      "lights" to lightsFunctional,
                      "tyres" to tyresOk,
                      "wipers" to wipersFunctional,
                      "spareWheel" to spareWheelPresent,
                      "toolkit" to toolkitPresent,
                      "mats" to floorMatsPresent,
                      "music" to musicSystemPresent
                    )
                  )
                  onSave(newJc)
                } else if (modeTab == 1 && custName.isNotBlank() && vehicleReg.isNotBlank()) {
                  val newJc = JobCard(
                    id = "jc_${System.currentTimeMillis()}",
                    jobCardNumber = jcNo,
                    workshopId = workshopId,
                    customerName = custName.trim(),
                    customerPhone = custPhone.trim(),
                    vehicleRegNumber = vehicleReg.trim(),
                    vehicleMakeModel = vehicleModel.ifBlank { "Vehicle" },
                    odometerKm = odo,
                    fuelLevel = fuelLevel,
                    assignedBay = selectedBay?.name ?: "Bay 1",
                    assignedTechnician = selectedTech?.name ?: "Santhosh Raj",
                    serviceAdvisorName = selectedAdvisor?.name ?: "Santhosh Raj",
                    serviceAdvisorId = selectedAdvisor?.id ?: "",
                    stage = JobCardStage.CHECK_IN,
                    customerComplaints = complaints.ifBlank { "General Check-up & Service" },
                    estimatedDeliveryTime = "Today, 6:00 PM",
                    createdAt = now,
                    totalEstimatedCost = 2500,
                    customerId = selectedCustomer?.id ?: "wc_${System.currentTimeMillis()}",
                    vehicleId = "veh_${System.currentTimeMillis()}",
                    source = JobCardSource.WALK_IN,
                    technicianId = selectedTech?.id ?: "",
                    bayId = selectedBay?.id ?: "",
                    scratchesReport = scratchesReport,
                    spareWheelPresent = spareWheelPresent,
                    toolkitPresent = toolkitPresent,
                    floorMatsPresent = floorMatsPresent,
                    musicSystemPresent = musicSystemPresent,
                    customerSignature = customerSignature.ifBlank { null },
                    photos = photosList,
                    conditionChecklist = mapOf(
                      "dents" to dentsPresent,
                      "lights" to lightsFunctional,
                      "tyres" to tyresOk,
                      "wipers" to wipersFunctional,
                      "spareWheel" to spareWheelPresent,
                      "toolkit" to toolkitPresent,
                      "mats" to floorMatsPresent,
                      "music" to musicSystemPresent
                    )
                  )
                  onSave(newJc)
                }
              },
              colors = ButtonDefaults.buttonColors(containerColor = NandhiRed),
              shape = RoundedCornerShape(8.dp),
              modifier = Modifier.testTag("submit_create_job_card_btn")
            ) {
              Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Create Job Card", fontWeight = FontWeight.Bold)
            }
          }
        }
      }
    }
  }
}
