package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.*
import com.example.data.repository.VahanDatabase
import com.example.ui.theme.*
import com.example.util.LocationUtils
import com.example.util.ValidationUtils

@Composable
fun EmergencyAssistanceDialog(
  onDismiss: () -> Unit
) {
  val context = LocalContext.current
  val hotline = "7708044044"

  AlertDialog(
    onDismissRequest = onDismiss,
    confirmButton = {
      Button(
        onClick = {
          val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$hotline"))
          context.startActivity(intent)
        },
        colors = ButtonDefaults.buttonColors(
          containerColor = NandhiRed,
          contentColor = Color.White
        ),
        modifier = Modifier.testTag("dial_emergency_button")
      ) {
        Icon(Icons.Default.Phone, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text("Call Hotline 77080 44044", color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text("Close")
      }
    },
    title = {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
          modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(NandhiRedSoft),
          contentAlignment = Alignment.Center
        ) {
          Icon(Icons.Default.Warning, contentDescription = null, tint = NandhiRed)
        }
        Spacer(modifier = Modifier.width(10.dp))
        Text("24/7 Roadside Assistance", fontWeight = FontWeight.Bold, fontSize = 18.sp)
      }
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = "NandhiApp emergency network operates across Tamil Nadu. Immediate dispatch for:",
          style = MaterialTheme.typography.bodyMedium
        )
        val assistanceTypes = listOf(
          "🔋 Battery Jumpstart & Mobile Replacement",
          "🛞 Flat Tyre Puncture & Stepney Change",
          "⛽ Emergency Fuel Delivery",
          "🪝 Safe Flatbed Towing to nearest verified workshop"
        )
        assistanceTypes.forEach { item ->
          Surface(
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.fillMaxWidth()
          ) {
            Text(
              text = item,
              style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
              modifier = Modifier.padding(10.dp)
            )
          }
        }
        Text(
          text = "Official Support: 77080 44044 • www.nandhiapp.co.in",
          style = MaterialTheme.typography.labelSmall.copy(color = AutomotiveGray)
        )
      }
    }
  )
}

@Composable
fun LocationPickerDialog(
  currentLocation: String,
  workshops: List<Workshop> = emptyList(),
  onSelectLocation: (String) -> Unit,
  onDismiss: () -> Unit
) {
  var searchQuery by remember { mutableStateOf("") }
  val workshopHubs = remember(workshops) {
    workshops
      .filter { it.approvalStatus == ApprovalStatus.APPROVED && it.isActive }
      .mapNotNull { ws ->
        val loc = listOf(ws.locality.trim(), ws.city.trim())
          .filter { it.isNotBlank() }
          .distinct()
          .joinToString(", ")
        loc.ifBlank { null }
      }
      .distinct()
  }
  val tnCities = remember(workshopHubs) {
    LocationUtils.tamilNaduCities
      .map { it.name }
      .filter { cityName -> workshopHubs.none { it.equals(cityName, ignoreCase = true) } }
  }
  val filteredHubs = remember(searchQuery, workshopHubs) {
    if (searchQuery.isBlank()) workshopHubs
    else workshopHubs.filter { it.contains(searchQuery.trim(), ignoreCase = true) }
  }
  val filteredCities = remember(searchQuery, tnCities) {
    if (searchQuery.isBlank()) tnCities
    else tnCities.filter { it.contains(searchQuery.trim(), ignoreCase = true) }
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    confirmButton = {},
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
    },
    title = {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.LocationOn, contentDescription = null, tint = NandhiRed)
        Spacer(modifier = Modifier.width(8.dp))
        Text("Select Tamil Nadu Location", fontWeight = FontWeight.Bold)
      }
    },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(max = 420.dp)
          .imePadding()
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        OutlinedTextField(
          value = searchQuery,
          onValueChange = { searchQuery = it },
          placeholder = { Text("Search workshop area or TN city...") },
          leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("location_picker_search")
        )

        if (filteredHubs.isNotEmpty()) {
          Text("Active Workshop Locations", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = NandhiRed)
          filteredHubs.forEach { loc ->
            val isSelected = currentLocation.equals(loc, ignoreCase = true) ||
              (loc.contains(",") && currentLocation.startsWith(loc.substringBefore(","), ignoreCase = true))
            Surface(
              shape = RoundedCornerShape(8.dp),
              color = if (isSelected) NandhiRedSoft else MaterialTheme.colorScheme.surfaceVariant,
              modifier = Modifier
                .fillMaxWidth()
                .clickable {
                  onSelectLocation(loc)
                  onDismiss()
                }
            ) {
              Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
              ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                  Icon(Icons.Default.Storefront, contentDescription = null, tint = if (isSelected) NandhiRed else AutomotiveGray, modifier = Modifier.size(16.dp))
                  Spacer(modifier = Modifier.width(8.dp))
                  Text(
                    text = loc,
                    style = MaterialTheme.typography.bodyMedium.copy(
                      fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                      color = if (isSelected) NandhiRed else MaterialTheme.colorScheme.onSurface
                    )
                  )
                }
                if (isSelected) {
                  Icon(Icons.Default.Check, contentDescription = null, tint = NandhiRed, modifier = Modifier.size(18.dp))
                }
              }
            }
          }
        }

        if (filteredCities.isNotEmpty()) {
          Text("All Tamil Nadu Cities", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = AutomotiveGray)
          filteredCities.forEach { cityName ->
            val isSelected = currentLocation.equals(cityName, ignoreCase = true) ||
              currentLocation.endsWith(", $cityName", ignoreCase = true)
            Surface(
              shape = RoundedCornerShape(8.dp),
              color = if (isSelected) NandhiRedSoft else MaterialTheme.colorScheme.surfaceVariant,
              modifier = Modifier
                .fillMaxWidth()
                .clickable {
                  onSelectLocation(cityName)
                  onDismiss()
                }
            ) {
              Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
              ) {
                Text(
                  text = cityName,
                  style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                    color = if (isSelected) NandhiRed else MaterialTheme.colorScheme.onSurface
                  )
                )
                if (isSelected) {
                  Icon(Icons.Default.Check, contentDescription = null, tint = NandhiRed, modifier = Modifier.size(18.dp))
                }
              }
            }
          }
        }
      }
    }
  )
}

@Composable
fun RoleSwitcherDialog(
  currentRole: UserRole,
  onSelectRole: (UserRole) -> Unit,
  onDismiss: () -> Unit
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    confirmButton = {},
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    title = {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.SwapHoriz, contentDescription = null, tint = NandhiRed)
        Spacer(modifier = Modifier.width(8.dp))
        Text("Switch Role / Portal", fontWeight = FontWeight.Bold)
      }
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Experience all three sides of the NandhiApp marketplace:", style = MaterialTheme.typography.bodySmall)

        // Customer Option
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = if (currentRole == UserRole.CUSTOMER) NandhiRedSoft else MaterialTheme.colorScheme.surfaceVariant,
          border = if (currentRole == UserRole.CUSTOMER) androidx.compose.foundation.BorderStroke(1.5.dp, NandhiRed) else null,
          modifier = Modifier
            .fillMaxWidth()
            .clickable {
              onSelectRole(UserRole.CUSTOMER)
              onDismiss()
            }
            .testTag("switch_to_customer_role")
        ) {
          Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Person, contentDescription = null, tint = NandhiRed)
            Spacer(modifier = Modifier.width(10.dp))
            Column {
              Text("Customer Mobile App", fontWeight = FontWeight.Bold, fontSize = 14.sp)
              Text("Discover workshops, book services, track live status & garage", style = MaterialTheme.typography.bodySmall, color = AutomotiveGray)
            }
          }
        }

        // Workshop Partner Option
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = if (currentRole == UserRole.WORKSHOP_PARTNER) Color(0xFFEFF6FF) else MaterialTheme.colorScheme.surfaceVariant,
          border = if (currentRole == UserRole.WORKSHOP_PARTNER) androidx.compose.foundation.BorderStroke(1.5.dp, StatusBlue) else null,
          modifier = Modifier
            .fillMaxWidth()
            .clickable {
              onSelectRole(UserRole.WORKSHOP_PARTNER)
              onDismiss()
            }
            .testTag("switch_to_partner_role")
        ) {
          Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Build, contentDescription = null, tint = StatusBlue)
            Spacer(modifier = Modifier.width(10.dp))
            Column {
              Text("Workshop Partner Portal", fontWeight = FontWeight.Bold, fontSize = 14.sp)
              Text("Manage bay jobs, pricing, accept bookings, revenue & settlement", style = MaterialTheme.typography.bodySmall, color = AutomotiveGray)
            }
          }
        }

        // Admin (Kenvira) Option
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = if (currentRole == UserRole.ADMIN) Color(0xFFFAF5FF) else MaterialTheme.colorScheme.surfaceVariant,
          border = if (currentRole == UserRole.ADMIN) androidx.compose.foundation.BorderStroke(1.5.dp, Color(0xFF9333EA)) else null,
          modifier = Modifier
            .fillMaxWidth()
            .clickable {
              onSelectRole(UserRole.ADMIN)
              onDismiss()
            }
            .testTag("switch_to_admin_role")
        ) {
          Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.AdminPanelSettings, contentDescription = null, tint = Color(0xFF9333EA))
            Spacer(modifier = Modifier.width(10.dp))
            Column {
              Text("Platform Admin Panel (Kenvira)", fontWeight = FontWeight.Bold, fontSize = 14.sp)
              Text("Platform oversight, approve workshops, commission & analytics", style = MaterialTheme.typography.bodySmall, color = AutomotiveGray)
            }
          }
        }
      }
    }
  )
}

@Composable
fun AddVehicleDialog(
  onDismiss: () -> Unit,
  onAddVehicle: (Vehicle) -> Unit,
  existingVehicle: Vehicle? = null
) {
  val isEditMode = existingVehicle != null
  var make by remember(existingVehicle?.id) { mutableStateOf(existingVehicle?.make ?: "") }
  var model by remember(existingVehicle?.id) { mutableStateOf(existingVehicle?.model ?: "") }
  var variant by remember(existingVehicle?.id) { mutableStateOf(existingVehicle?.variant ?: "") }
  var yearText by remember(existingVehicle?.id) { mutableStateOf(existingVehicle?.year?.toString() ?: "2024") }
  var regNumber by remember(existingVehicle?.id) { mutableStateOf(existingVehicle?.regNumber ?: "") }
  var tyreSize by remember(existingVehicle?.id) { mutableStateOf(existingVehicle?.tyreSize ?: "205/60 R16") }
  var odometerText by remember(existingVehicle?.id) { mutableStateOf(existingVehicle?.odometerKm?.toString() ?: "15000") }
  var selectedType by remember(existingVehicle?.id) { mutableStateOf(existingVehicle?.type ?: VehicleType.CAR) }
  var selectedFuel by remember(existingVehicle?.id) { mutableStateOf(existingVehicle?.fuelType ?: FuelType.PETROL) }
  var lastServiceDate by remember(existingVehicle?.id) { mutableStateOf(existingVehicle?.lastServiceDate?.ifBlank { "15 Jun 2026" } ?: "15 Jun 2026") }
  var insuranceExpiryDate by remember(existingVehicle?.id) { mutableStateOf(existingVehicle?.insuranceExpiryDate?.ifBlank { "14 Mar 2027" } ?: "14 Mar 2027") }
  var pollutionExpiryDate by remember(existingVehicle?.id) { mutableStateOf(existingVehicle?.pollutionExpiryDate?.ifBlank { "15 Oct 2026" } ?: "15 Oct 2026") }
  var isDefault by remember(existingVehicle?.id) { mutableStateOf(existingVehicle?.isDefault ?: false) }

  // Vahan Integration States
  var isFetchingVahan by remember { mutableStateOf(false) }
  var vahanVerifiedDetails by remember { mutableStateOf<VahanVehicleDetails?>(null) }
  var vahanError by remember { mutableStateOf<String?>(null) }

  fun fetchFromVahan() {
    vahanError = null
    val regVal = ValidationUtils.validateVehicleRegNumber(regNumber)
    if (!regVal.isValid) {
      vahanError = regVal.errorMessage
      return
    }

    isFetchingVahan = true
    val details = VahanDatabase.lookup(regNumber)
    vahanVerifiedDetails = details
    make = details.make
    model = details.model
    yearText = details.year.toString()
    regNumber = details.regNumber
    selectedType = details.vehicleType
    selectedFuel = details.fuelType
    tyreSize = details.tyreSize
    if (details.registrationDate.isNotBlank()) lastServiceDate = details.registrationDate
    if (details.insuranceExpiryDate.isNotBlank()) insuranceExpiryDate = details.insuranceExpiryDate
    if (details.pollutionExpiryDate.isNotBlank()) pollutionExpiryDate = details.pollutionExpiryDate
    isFetchingVahan = false
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    confirmButton = {
      Button(
        onClick = {
          if (make.isNotBlank() && model.isNotBlank() && regNumber.isNotBlank()) {
            val cleanedInsurance = insuranceExpiryDate.trim().ifBlank { "14 Mar 2027" }
            val cleanedPuc = pollutionExpiryDate.trim().ifBlank { "15 Oct 2026" }
            val cleanedLastService = lastServiceDate.trim().ifBlank { "15 Jun 2026" }
            val v = if (existingVehicle != null) {
              existingVehicle.copy(
                make = make.trim(),
                model = model.trim(),
                variant = variant.trim(),
                year = yearText.trim().toIntOrNull() ?: existingVehicle.year,
                type = selectedType,
                fuelType = selectedFuel,
                regNumber = regNumber.trim().uppercase(),
                tyreSize = tyreSize.trim().ifBlank { "195/65 R15" },
                odometerKm = odometerText.trim().toIntOrNull() ?: existingVehicle.odometerKm,
                lastServiceDate = cleanedLastService,
                insuranceExpiryDate = cleanedInsurance,
                insuranceExpiry = cleanedInsurance,
                pollutionExpiryDate = cleanedPuc,
                isDefault = isDefault
              )
            } else {
              Vehicle(
                id = "veh_${System.currentTimeMillis()}",
                make = make.trim(),
                model = model.trim(),
                variant = variant.trim(),
                year = yearText.trim().toIntOrNull() ?: 2024,
                type = selectedType,
                fuelType = selectedFuel,
                regNumber = regNumber.trim().uppercase(),
                tyreSize = tyreSize.trim().ifBlank { "195/65 R15" },
                odometerKm = odometerText.trim().toIntOrNull() ?: 10000,
                lastServiceDate = cleanedLastService,
                insuranceExpiryDate = cleanedInsurance,
                insuranceExpiry = cleanedInsurance,
                pollutionExpiryDate = cleanedPuc,
                isDefault = isDefault
              )
            }
            onAddVehicle(v)
            onDismiss()
          }
        },
        enabled = make.isNotBlank() && model.isNotBlank() && regNumber.isNotBlank(),
        colors = ButtonDefaults.buttonColors(
          containerColor = NandhiRed,
          contentColor = Color.White
        ),
        modifier = Modifier.testTag(if (isEditMode) "submit_edit_vehicle_button" else "submit_add_vehicle_button")
      ) {
        Text(
          if (isEditMode) "Save Changes" else "Add to Garage",
          color = Color.White,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
          softWrap = false
        )
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
    },
    title = {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
          imageVector = if (isEditMode) Icons.Default.Edit else Icons.Default.DirectionsCar,
          contentDescription = null,
          tint = NandhiRed
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(if (isEditMode) "Edit Vehicle Details" else "Add Vehicle to Garage", fontWeight = FontWeight.Bold)
      }
    },
    text = {
      Column(
        modifier = Modifier
          .verticalScroll(rememberScrollState())
          .imePadding()
          .fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        // Fast Vahan Lookup Section
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = MaterialTheme.colorScheme.surfaceVariant,
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(Icons.Default.Speed, contentDescription = null, tint = NandhiRed, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Vahan / Parivahan Quick Fetch", fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              OutlinedTextField(
                value = regNumber,
                onValueChange = {
                  regNumber = it.uppercase()
                  vahanError = null
                },
                label = { Text("Registration No *") },
                placeholder = { Text("e.g. TN 38 AB 1234") },
                singleLine = true,
                modifier = Modifier.weight(1f).testTag("vehicle_reg_input")
              )

              Button(
                onClick = { fetchFromVahan() },
                enabled = regNumber.isNotBlank() && !isFetchingVahan,
                colors = ButtonDefaults.buttonColors(
                  containerColor = NandhiRed,
                  contentColor = Color.White
                ),
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                modifier = Modifier.testTag("vahan_fetch_button")
              ) {
                if (isFetchingVahan) {
                  CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                } else {
                  Icon(Icons.Default.Search, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                  Spacer(modifier = Modifier.width(4.dp))
                  Text("Fetch", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                }
              }
            }

            if (vahanError != null) {
              Text(vahanError!!, color = NandhiRed, fontSize = 11.sp, fontWeight = FontWeight.Medium)
            }

            if (vahanVerifiedDetails != null) {
              val det = vahanVerifiedDetails!!
              Surface(
                shape = RoundedCornerShape(8.dp),
                color = StatusGreenBg,
                modifier = Modifier.fillMaxWidth()
              ) {
                Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                  Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Verified, contentDescription = null, tint = StatusGreen, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Verified with Vahan Portal", fontWeight = FontWeight.Bold, color = StatusGreen, fontSize = 11.5.sp)
                  }
                  Text("${det.rtoOffice} • ${det.ownerNameMasked}", fontSize = 10.5.sp, color = AutomotiveGray)
                  Text("Insurance Expiry: ${det.insuranceExpiryDate} • PUC: ${det.pollutionExpiryDate}", fontSize = 10.sp, color = AutomotiveGray)
                }
              }
            }
          }
        }

        // Vehicle Type Selector Chips
        Text("Vehicle Type", fontWeight = FontWeight.Bold, fontSize = 12.sp)
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          VehicleType.values().forEach { t ->
            val label = when (t) {
              VehicleType.CAR -> "🚗 Car"
              VehicleType.SUV -> "🚙 SUV"
              VehicleType.BIKE -> "🏍️ Bike"
              VehicleType.COMMERCIAL -> "🚚 Commercial"
            }
            FilterChip(
              selected = selectedType == t,
              onClick = { selectedType = t },
              label = { Text(label, fontSize = 11.5.sp, maxLines = 1, softWrap = false) }
            )
          }
        }

        OutlinedTextField(
          value = make,
          onValueChange = { make = it },
          label = { Text("Make (e.g. Hyundai, Tata, Honda) *") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("vehicle_make_input")
        )

        OutlinedTextField(
          value = model,
          onValueChange = { model = it },
          label = { Text("Model (e.g. Creta, Nexon, City) *") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("vehicle_model_input")
        )

        OutlinedTextField(
          value = variant,
          onValueChange = { variant = it },
          label = { Text("Variant / Trim (Optional, e.g. SX(O), ZXi+)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("vehicle_variant_input")
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = yearText,
            onValueChange = { if (it.length <= 4 && it.all { ch -> ch.isDigit() }) yearText = it },
            label = { Text("Year") },
            singleLine = true,
            modifier = Modifier.weight(1f).testTag("vehicle_year_input")
          )
          OutlinedTextField(
            value = odometerText,
            onValueChange = { if (it.all { ch -> ch.isDigit() }) odometerText = it },
            label = { Text("Odo (Km)") },
            singleLine = true,
            modifier = Modifier.weight(1f).testTag("vehicle_odometer_input")
          )
        }

        OutlinedTextField(
          value = tyreSize,
          onValueChange = { tyreSize = it },
          label = { Text("Tyre Specification (e.g. 195/65 R15)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("vehicle_tyre_input")
        )

        // Fuel Type selector
        Text("Fuel / Power Type", fontWeight = FontWeight.Bold, fontSize = 12.sp)
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          FuelType.values().forEach { f ->
            val label = when (f) {
              FuelType.PETROL -> "⛽ Petrol"
              FuelType.DIESEL -> "🛢️ Diesel"
              FuelType.CNG -> "💨 CNG"
              FuelType.EV -> "⚡ EV"
              FuelType.HYBRID -> "🔋 Hybrid"
            }
            FilterChip(
              selected = selectedFuel == f,
              onClick = { selectedFuel = f },
              label = { Text(label, fontSize = 11.5.sp, maxLines = 1, softWrap = false) }
            )
          }
        }

        // Service & Document Expiry Dates
        Text("Service & Document Dates", fontWeight = FontWeight.Bold, fontSize = 12.sp)
        OutlinedTextField(
          value = lastServiceDate,
          onValueChange = { lastServiceDate = it },
          label = { Text("Last Service Date (e.g. 15 Jun 2026)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("vehicle_last_service_input")
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = insuranceExpiryDate,
            onValueChange = { insuranceExpiryDate = it },
            label = { Text("Insurance Expiry") },
            singleLine = true,
            modifier = Modifier.weight(1f).testTag("vehicle_insurance_input")
          )
          OutlinedTextField(
            value = pollutionExpiryDate,
            onValueChange = { pollutionExpiryDate = it },
            label = { Text("PUC Expiry") },
            singleLine = true,
            modifier = Modifier.weight(1f).testTag("vehicle_puc_input")
          )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
          Checkbox(
            checked = isDefault,
            onCheckedChange = { isDefault = it },
            modifier = Modifier.testTag("vehicle_primary_checkbox")
          )
          Text("Set as Primary / Default Vehicle", fontSize = 13.sp)
        }
      }
    }
  )
}

@Composable
fun RateWorkshopDialog(
  booking: Booking,
  onDismiss: () -> Unit,
  onSubmitReview: (quality: Int, clean: Int, behavior: Int, price: Int, comment: String) -> Unit
) {
  var quality by remember { mutableStateOf(5) }
  var clean by remember { mutableStateOf(5) }
  var behavior by remember { mutableStateOf(5) }
  var priceRating by remember { mutableStateOf(5) }
  var comment by remember { mutableStateOf("") }

  AlertDialog(
    onDismissRequest = onDismiss,
    confirmButton = {
      Button(
        onClick = {
          onSubmitReview(quality, clean, behavior, priceRating, comment)
          onDismiss()
        },
        colors = ButtonDefaults.buttonColors(
          containerColor = NandhiRed,
          contentColor = Color.White
        ),
        modifier = Modifier.testTag("submit_rating_button")
      ) {
        Text("Submit Feedback", color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    title = {
      Column {
        Text("Rate Workshop Service", fontWeight = FontWeight.Bold)
        Text(booking.workshopName, style = MaterialTheme.typography.bodySmall, color = AutomotiveGray)
      }
    },
    text = {
      Column(
        modifier = Modifier
          .verticalScroll(rememberScrollState())
          .imePadding()
          .fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        RatingDimensionPicker("Service Quality & Precision", quality) { quality = it }
        RatingDimensionPicker("Workshop Cleanliness & Facilities", clean) { clean = it }
        RatingDimensionPicker("Staff Professionalism & Behaviour", behavior) { behavior = it }
        RatingDimensionPicker("Pricing Transparency", priceRating) { priceRating = it }

        OutlinedTextField(
          value = comment,
          onValueChange = { comment = it },
          label = { Text("Write your review (optional)") },
          placeholder = { Text("Describe your service experience, tyre work or wash quality...") },
          minLines = 3,
          modifier = Modifier.fillMaxWidth()
        )
      }
    }
  )
}

@Composable
private fun RatingDimensionPicker(
  title: String,
  rating: Int,
  onRatingChanged: (Int) -> Unit
) {
  Column {
    Text(title, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold))
    Row(verticalAlignment = Alignment.CenterVertically) {
      (1..5).forEach { star ->
        IconButton(
          onClick = { onRatingChanged(star) },
          modifier = Modifier.size(36.dp)
        ) {
          Icon(
            imageVector = Icons.Default.Star,
            contentDescription = "$star stars",
            tint = if (star <= rating) RatingGold else AutomotiveBorder.copy(alpha = 0.5f),
            modifier = Modifier.size(24.dp)
          )
        }
      }
      Spacer(modifier = Modifier.width(6.dp))
      Text("$rating / 5", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
    }
  }
}

@Composable
fun InvoiceDialog(
  invoice: Invoice,
  booking: Booking,
  workshop: Workshop? = null,
  jobCard: JobCard? = null,
  onDismiss: () -> Unit
) {
  val context = LocalContext.current

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false)
  ) {
    Surface(
      shape = RoundedCornerShape(16.dp),
      color = MaterialTheme.colorScheme.surface,
      tonalElevation = 6.dp,
      modifier = Modifier
        .fillMaxWidth(0.92f)
        .imePadding()
    ) {
      Column(
        modifier = Modifier
          .padding(20.dp)
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        // Invoice Header
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          NandhiLogoBadge(size = 32.dp, showText = true)
          Surface(
            shape = RoundedCornerShape(8.dp),
            color = if (invoice.isPaid) StatusGreenBg else Color(0xFFFEF3C7)
          ) {
            Text(
              if (invoice.isPaid) "PAID RECEIPT" else "PAYMENT PENDING",
              style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Bold,
                color = if (invoice.isPaid) StatusGreen else Color(0xFFB45309)
              ),
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
          }
        }

        HorizontalDivider()

        // Details
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween
        ) {
          Column {
            Text("Tax Invoice", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text(invoice.invoiceNumber, style = MaterialTheme.typography.bodySmall, color = AutomotiveGray)
            Text("Date: ${invoice.date}", style = MaterialTheme.typography.bodySmall)
          }
          Column(horizontalAlignment = Alignment.End) {
            Text("Platform Operator:", fontSize = 11.sp, color = AutomotiveGray)
            Text("Kenvira / NandhiApp", fontWeight = FontWeight.Bold, fontSize = 12.sp)
            Text("GST: 33AADCK8921P1Z5", fontSize = 10.sp, color = AutomotiveGray)
          }
        }

        // Workshop and Customer Info
        Surface(
          shape = RoundedCornerShape(8.dp),
          color = MaterialTheme.colorScheme.surfaceVariant,
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(modifier = Modifier.padding(10.dp)) {
            Text("Service Provider: ${booking.workshopName}", fontWeight = FontWeight.Bold, fontSize = 13.sp)
            Text("Vehicle: ${booking.vehicle.make} ${booking.vehicle.model} (${booking.vehicle.regNumber})", fontSize = 12.sp)
            Text("Customer: ${booking.customerName} (${booking.customerPhone})", fontSize = 12.sp)
          }
        }

        // Services Table
        Text("Billed Services & Labour", fontWeight = FontWeight.Bold, fontSize = 13.sp)
        booking.services.forEach { svc ->
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            Text(svc.name, fontSize = 12.sp, modifier = Modifier.weight(1f))
            Text("₹${svc.effectivePrice}", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
          }
        }

        HorizontalDivider()

        // Price breakdown
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
          Text("Parts & Consumables:", fontSize = 12.sp, color = AutomotiveGray)
          Text("₹${invoice.partsTotal}", fontSize = 12.sp)
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
          Text("Labour & Machine Charges:", fontSize = 12.sp, color = AutomotiveGray)
          Text("₹${invoice.labourTotal}", fontSize = 12.sp)
        }
        if (invoice.discountTotal > 0) {
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Coupon Discount:", fontSize = 12.sp, color = NandhiRed)
            Text("-₹${invoice.discountTotal}", fontSize = 12.sp, color = NandhiRed, fontWeight = FontWeight.Bold)
          }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
          Text("GST (18% Included):", fontSize = 12.sp, color = AutomotiveGray)
          Text("₹${invoice.gstAmount}", fontSize = 12.sp)
        }

        HorizontalDivider()

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Text("Grand Total Paid:", fontWeight = FontWeight.Bold, fontSize = 15.sp)
          Text("₹${invoice.grandTotal}", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = NandhiRed)
        }

        Text(
          "Payment Method: ${invoice.paymentMode} • 100% Genuine Service Guarantee",
          fontSize = 11.sp,
          color = AutomotiveGray,
          textAlign = TextAlign.Center,
          modifier = Modifier.fillMaxWidth()
        )

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Button(
            onClick = {
              com.example.util.InvoicePdfGenerator.shareBookingInvoicePdfViaWhatsApp(
                context = context,
                booking = booking,
                workshop = workshop,
                jobCard = jobCard,
                invoice = invoice
              )
            },
            colors = ButtonDefaults.buttonColors(
              containerColor = Color(0xFF25D366),
              contentColor = Color.White
            ),
            shape = RoundedCornerShape(8.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            modifier = Modifier.weight(1f).defaultMinSize(minHeight = 44.dp).testTag("invoice_dialog_whatsapp_pdf_btn")
          ) {
            Icon(Icons.Default.PictureAsPdf, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("PDF + WhatsApp", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1, softWrap = false)
          }
          OutlinedButton(
            onClick = onDismiss,
            colors = ButtonDefaults.outlinedButtonColors(contentColor = NandhiRed),
            border = androidx.compose.foundation.BorderStroke(1.dp, NandhiRed.copy(alpha = 0.5f)),
            shape = RoundedCornerShape(8.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            modifier = Modifier.defaultMinSize(minHeight = 44.dp)
          ) {
            Text("Done", color = NandhiRed, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
          }
        }
      }
    }
  }
}

@Composable
fun AddReminderDialog(
  vehicles: List<Vehicle>,
  onDismiss: () -> Unit,
  onAddReminder: (MaintenanceReminder) -> Unit
) {
  var title by remember { mutableStateOf("") }
  var dueInfo by remember { mutableStateOf("") }
  var selectedType by remember { mutableStateOf(ReminderType.WHEEL_ALIGNMENT) }
  var selectedVehicleId by remember { mutableStateOf(vehicles.firstOrNull()?.id ?: "") }

  AlertDialog(
    onDismissRequest = onDismiss,
    confirmButton = {
      Button(
        onClick = {
          if (title.isNotBlank()) {
            val v = vehicles.find { it.id == selectedVehicleId } ?: vehicles.firstOrNull()
            val rem = MaintenanceReminder(
              id = "rem_${System.currentTimeMillis()}",
              vehicleId = v?.id ?: "",
              vehicleName = "${v?.make} ${v?.model}",
              type = selectedType,
              title = title.trim(),
              dueInfo = if (dueInfo.isNotBlank()) dueInfo.trim() else "Due in 30 days",
              isUrgent = false
            )
            onAddReminder(rem)
            onDismiss()
          }
        },
        enabled = title.isNotBlank(),
        colors = ButtonDefaults.buttonColors(
          containerColor = NandhiRed,
          contentColor = Color.White
        ),
        shape = RoundedCornerShape(8.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)
      ) {
        Text("Save Reminder", color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    title = {
      Text("Set Maintenance Reminder", fontWeight = FontWeight.Bold)
    },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .imePadding(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        OutlinedTextField(
          value = title,
          onValueChange = { title = it },
          label = { Text("Reminder Title (e.g. Engine Oil, Tyre Rotation)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
          value = dueInfo,
          onValueChange = { dueInfo = it },
          label = { Text("Due Date or Interval (e.g. In 20 days or 3,000 km)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth()
        )

        Text("Category", fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
          listOf(
            ReminderType.WHEEL_ALIGNMENT to "Alignment",
            ReminderType.ENGINE_OIL to "Oil",
            ReminderType.BATTERY_CHECK to "Battery"
          ).forEach { (t, label) ->
            FilterChip(
              selected = selectedType == t,
              onClick = { selectedType = t },
              label = { Text(label, fontSize = 11.sp) }
            )
          }
        }
      }
    }
  )
}

@Composable
fun ChangePasswordDialog(
  onDismiss: () -> Unit,
  onSubmit: (currentPassword: String, newPassword: String, onDone: (Boolean, String) -> Unit) -> Unit
) {
  var currentPass by remember { mutableStateOf("") }
  var newPass by remember { mutableStateOf("") }
  var confirmPass by remember { mutableStateOf("") }
  var showCurrent by remember { mutableStateOf(false) }
  var showNew by remember { mutableStateOf(false) }
  var isSubmitting by remember { mutableStateOf(false) }
  var feedbackMsg by remember { mutableStateOf<String?>(null) }
  var isSuccess by remember { mutableStateOf(false) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.LockReset, contentDescription = null, tint = NandhiRed)
        Spacer(modifier = Modifier.width(8.dp))
        Text("Change Cloud Password", fontWeight = FontWeight.Bold, fontSize = 17.sp)
      }
    },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Text(
          "Your new password is updated directly on Firebase Auth and works across all devices.",
          fontSize = 12.sp,
          color = AutomotiveGray
        )
        if (feedbackMsg != null) {
          Surface(
            shape = RoundedCornerShape(8.dp),
            color = if (isSuccess) StatusGreenBg else Color(0xFFFEE2E2),
            modifier = Modifier.fillMaxWidth()
          ) {
            Text(
              text = feedbackMsg!!,
              color = if (isSuccess) StatusGreen else NandhiRed,
              fontSize = 12.sp,
              fontWeight = FontWeight.SemiBold,
              modifier = Modifier.padding(10.dp)
            )
          }
        }
        OutlinedTextField(
          value = currentPass,
          onValueChange = { currentPass = it; feedbackMsg = null },
          label = { Text("Current Password (optional for OTP accounts)") },
          visualTransformation = if (showCurrent) androidx.compose.ui.text.input.VisualTransformation.None else androidx.compose.ui.text.input.PasswordVisualTransformation(),
          trailingIcon = {
            IconButton(onClick = { showCurrent = !showCurrent }) {
              Icon(if (showCurrent) Icons.Default.Visibility else Icons.Default.VisibilityOff, contentDescription = null)
            }
          },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("change_pwd_current_input")
        )
        OutlinedTextField(
          value = newPass,
          onValueChange = { newPass = it; feedbackMsg = null },
          label = { Text("New Password (min 6 chars) *") },
          visualTransformation = if (showNew) androidx.compose.ui.text.input.VisualTransformation.None else androidx.compose.ui.text.input.PasswordVisualTransformation(),
          trailingIcon = {
            IconButton(onClick = { showNew = !showNew }) {
              Icon(if (showNew) Icons.Default.Visibility else Icons.Default.VisibilityOff, contentDescription = null)
            }
          },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("change_pwd_new_input")
        )
        OutlinedTextField(
          value = confirmPass,
          onValueChange = { confirmPass = it; feedbackMsg = null },
          label = { Text("Confirm New Password *") },
          visualTransformation = if (showNew) androidx.compose.ui.text.input.VisualTransformation.None else androidx.compose.ui.text.input.PasswordVisualTransformation(),
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("change_pwd_confirm_input")
        )
      }
    },
    confirmButton = {
      if (isSuccess) {
        Button(onClick = onDismiss, colors = ButtonDefaults.buttonColors(containerColor = StatusGreen)) {
          Text("Done", color = Color.White, fontWeight = FontWeight.Bold)
        }
      } else {
        Button(
          onClick = {
            if (newPass.length < 6) {
              feedbackMsg = "New password must be at least 6 characters."
              return@Button
            }
            if (newPass != confirmPass) {
              feedbackMsg = "New password and confirmation do not match."
              return@Button
            }
            isSubmitting = true
            feedbackMsg = null
            onSubmit(currentPass, newPass) { ok, msg ->
              isSubmitting = false
              isSuccess = ok
              feedbackMsg = msg
            }
          },
          enabled = !isSubmitting,
          colors = ButtonDefaults.buttonColors(containerColor = NandhiRed),
          modifier = Modifier.testTag("change_pwd_submit_btn")
        ) {
          if (isSubmitting) {
            CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
          } else {
            Text("Update Password", color = Color.White, fontWeight = FontWeight.Bold)
          }
        }
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
    }
  )
}
