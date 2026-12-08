package com.example.ui.screens.partner

import android.Manifest
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.WorkshopBankingDetails
import com.example.data.model.WorkshopProfileUpdate
import com.example.ui.components.ChangePasswordDialog
import com.example.ui.components.WorkshopLogoBadge
import com.example.ui.theme.*
import com.example.ui.viewmodel.NandhiViewModel
import com.example.ui.viewmodel.Screen
import com.example.util.GoogleDirectionsHelper
import com.example.util.LocationUtils
import com.example.util.UpiAppUtils
import com.example.util.ValidationUtils
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.MarkerState
import com.google.maps.android.compose.rememberCameraPositionState
import java.util.Locale

@Composable
fun PartnerProfileScreen(
  viewModel: NandhiViewModel,
  modifier: Modifier = Modifier
) {
  BackHandler {
    viewModel.navigateTo(Screen.PartnerDashboard)
  }

  val authSession by viewModel.authSession.collectAsState()
  val currentUser = authSession.currentUser
  val workshop by viewModel.partnerWorkshop.collectAsState()
  val lastCloudError by viewModel.lastCloudError.collectAsState()
  val ws = workshop ?: return

  val userPhone = currentUser?.phone.orEmpty().trim()
  val resolvedWsPhone = if ((ws.phone.isBlank() || ws.phone.contains("77080")) && userPhone.isNotBlank()) userPhone else ws.phone
  val resolvedWsEmail = ws.email.ifBlank { currentUser?.email.orEmpty() }
  val resolvedWsOwner = ws.ownerName.ifBlank { currentUser?.name.orEmpty() }

  var garageName by remember(ws.id) { mutableStateOf(ws.name) }
  var ownerName by remember(ws.id) { mutableStateOf(resolvedWsOwner) }
  var phone by remember(ws.id) { mutableStateOf(resolvedWsPhone) }
  var email by remember(ws.id) { mutableStateOf(resolvedWsEmail) }
  var address by remember(ws.id) { mutableStateOf(ws.address) }
  var locality by remember(ws.id) { mutableStateOf(ws.locality) }
  var city by remember(ws.id) { mutableStateOf(ws.city) }
  var state by remember(ws.id) { mutableStateOf(ws.state) }
  var pincode by remember(ws.id) { mutableStateOf(ws.pincode) }
  var latitude by remember(ws.id) { mutableStateOf(ws.latitude) }
  var longitude by remember(ws.id) { mutableStateOf(ws.longitude) }
  var cityDropdownExpanded by remember { mutableStateOf(false) }
  var showLocationMapPicker by remember { mutableStateOf(false) }
  var openingHours by remember(ws.id) { mutableStateOf(ws.openingHours) }
  var weeklyHolidays by remember(ws.id) { mutableStateOf(ws.weeklyHolidays) }
  var about by remember(ws.id) { mutableStateOf(ws.about) }
  var gstNumber by remember(ws.id) { mutableStateOf(ws.gstNumber) }
  var isDoorstepAvailable by remember(ws.id) { mutableStateOf(ws.isDoorstepAvailable) }
  var selectedAmenities by remember(ws.id) { mutableStateOf(ws.amenities) }
  var customFacilityInput by remember { mutableStateOf("") }
  var logoBase64 by remember(ws.id) { mutableStateOf(ws.logoBase64) }
  var logoError by remember { mutableStateOf<String?>(null) }
  var locationPinSavedBanner by remember { mutableStateOf<String?>(null) }
  var bankingSavedBanner by remember { mutableStateOf<String?>(null) }
  var facilitySavedBanner by remember { mutableStateOf<String?>(null) }
  var hasUnsavedProfileEdits by remember(ws.id) { mutableStateOf(false) }
  var showChangePasswordDialog by remember { mutableStateOf(false) }

  // Sync instant cloud toggles & map coordinates immediately without clobbering unsaved text inputs
  LaunchedEffect(ws.id, ws.amenities, ws.isDoorstepAvailable, ws.latitude, ws.longitude) {
    selectedAmenities = ws.amenities
    isDoorstepAvailable = ws.isDoorstepAvailable
    latitude = ws.latitude
    longitude = ws.longitude
  }

  LaunchedEffect(ws.id, ws.name, resolvedWsOwner, resolvedWsPhone, resolvedWsEmail, ws.address, ws.locality, ws.city, ws.state, ws.pincode, ws.openingHours, ws.weeklyHolidays, ws.about, ws.gstNumber, ws.logoBase64) {
    if (!hasUnsavedProfileEdits) {
      garageName = ws.name
      ownerName = resolvedWsOwner
      phone = resolvedWsPhone
      email = resolvedWsEmail
      address = ws.address
      locality = ws.locality
      city = ws.city
      state = ws.state
      pincode = ws.pincode
      openingHours = ws.openingHours
      weeklyHolidays = ws.weeklyHolidays
      about = ws.about
      gstNumber = ws.gstNumber
      logoBase64 = ws.logoBase64
    }
  }

  val context = LocalContext.current
  val logoPickerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.GetContent()
  ) { uri: Uri? ->
    if (uri != null) {
      try {
        val contentResolver = context.contentResolver
        val inputStream = contentResolver.openInputStream(uri)
        val rawBytes = inputStream?.readBytes()
        inputStream?.close()
        if (rawBytes != null) {
          val maxBytes = 2 * 1024 * 1024 // 2MB selection limit
          if (rawBytes.size > maxBytes) {
            val sizeMb = rawBytes.size.toDouble() / (1024 * 1024)
            logoError = "Selected file size (${String.format(java.util.Locale.US, "%.2f", sizeMb)} MB) exceeds 2MB limit. Please select an image under 2MB."
          } else {
            val decoded = android.graphics.BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size)
            val compressedBytes = if (decoded != null) {
              val maxDim = 512
              val scale = minOf(maxDim.toFloat() / decoded.width, maxDim.toFloat() / decoded.height, 1f)
              val w = (decoded.width * scale).toInt().coerceAtLeast(1)
              val h = (decoded.height * scale).toInt().coerceAtLeast(1)
              val scaled = if (scale < 1f) android.graphics.Bitmap.createScaledBitmap(decoded, w, h, true) else decoded
              val baos = java.io.ByteArrayOutputStream()
              scaled.compress(android.graphics.Bitmap.CompressFormat.JPEG, 78, baos)
              baos.toByteArray()
            } else {
              rawBytes
            }
            if (compressedBytes.size > 450 * 1024) {
              logoError = "Compressed logo exceeds cloud document limit. Please pick a simpler image."
            } else {
              logoError = null
              logoBase64 = Base64.encodeToString(compressedBytes, Base64.NO_WRAP)
              hasUnsavedProfileEdits = true
            }
          }
        }
      } catch (e: Exception) {
        logoError = "Failed to load image: ${e.localizedMessage}"
      }
    }
  }

  var savedSuccess by remember { mutableStateOf(false) }

  // Banking Details Dialog States
  var showBankingDialog by remember { mutableStateOf(false) }
  var showDeleteBankingConfirm by remember { mutableStateOf(false) }
  var revealAccountNumber by remember { mutableStateOf(false) }

  // Banking form fields
  var bankHolderName by remember { mutableStateOf(ws.bankingDetails?.accountHolderName ?: "") }
  var bankName by remember { mutableStateOf(ws.bankingDetails?.bankName ?: "") }
  var bankAccountNumber by remember { mutableStateOf(ws.bankingDetails?.accountNumber ?: "") }
  var bankIfsc by remember { mutableStateOf(ws.bankingDetails?.ifscCode ?: "") }
  var bankBranch by remember { mutableStateOf(ws.bankingDetails?.branchName ?: "") }
  var bankUpi by remember { mutableStateOf(ws.bankingDetails?.upiId ?: "") }
  var bankingError by remember { mutableStateOf<String?>(null) }
  var isSavingBanking by remember { mutableStateOf(false) }
  var isSavingProfile by remember { mutableStateOf(false) }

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
            "My Garage / Workshop Profile",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontSize = 18.sp),
            modifier = Modifier.weight(1f)
          )
        }
      }
    }
  ) { innerPadding ->
    Column(
      modifier = modifier
        .fillMaxSize()
        .padding(innerPadding)
        .verticalScroll(rememberScrollState())
        .background(MaterialTheme.colorScheme.background)
        .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
      if (lastCloudError != null) {
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = Color(0xFFFEE2E2),
          modifier = Modifier.fillMaxWidth().testTag("profile_cloud_error_banner")
        ) {
          Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = NandhiRed)
            Spacer(modifier = Modifier.width(10.dp))
            Text(
              "Cloud sync notice: $lastCloudError",
              color = NandhiRed,
              fontWeight = FontWeight.SemiBold,
              fontSize = 12.sp,
              modifier = Modifier.weight(1f)
            )
            IconButton(onClick = { viewModel.clearLastCloudError() }) {
              Icon(Icons.Default.Close, contentDescription = "Dismiss", tint = NandhiRed, modifier = Modifier.size(16.dp))
            }
          }
        }
      }
      if (savedSuccess) {
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = StatusGreenBg,
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = StatusGreen)
            Spacer(modifier = Modifier.width(10.dp))
            Text("Workshop profile updated & synced across Cloud!", color = StatusGreen, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.weight(1f))
            IconButton(onClick = { savedSuccess = false }) {
              Icon(Icons.Default.Close, contentDescription = "Dismiss", tint = StatusGreen, modifier = Modifier.size(16.dp))
            }
          }
        }
      }
      if (bankingSavedBanner != null) {
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = StatusGreenBg,
          modifier = Modifier.fillMaxWidth().testTag("banking_saved_banner")
        ) {
          Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.AccountBalance, contentDescription = null, tint = StatusGreen)
            Spacer(modifier = Modifier.width(10.dp))
            Text(bankingSavedBanner!!, color = StatusGreen, fontWeight = FontWeight.Bold, fontSize = 12.5.sp, modifier = Modifier.weight(1f))
            IconButton(onClick = { bankingSavedBanner = null }) {
              Icon(Icons.Default.Close, contentDescription = "Dismiss", tint = StatusGreen, modifier = Modifier.size(16.dp))
            }
          }
        }
      }
      if (facilitySavedBanner != null) {
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = StatusGreenBg,
          modifier = Modifier.fillMaxWidth().testTag("facility_saved_banner")
        ) {
          Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Verified, contentDescription = null, tint = StatusGreen)
            Spacer(modifier = Modifier.width(10.dp))
            Text(facilitySavedBanner!!, color = StatusGreen, fontWeight = FontWeight.Bold, fontSize = 12.5.sp, modifier = Modifier.weight(1f))
            IconButton(onClick = { facilitySavedBanner = null }) {
              Icon(Icons.Default.Close, contentDescription = "Dismiss", tint = StatusGreen, modifier = Modifier.size(16.dp))
            }
          }
        }
      }
      if (locationPinSavedBanner != null) {
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = StatusGreenBg,
          modifier = Modifier.fillMaxWidth().testTag("location_pin_saved_banner")
        ) {
          Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.PinDrop, contentDescription = null, tint = StatusGreen)
            Spacer(modifier = Modifier.width(10.dp))
            Text(locationPinSavedBanner!!, color = StatusGreen, fontWeight = FontWeight.Bold, fontSize = 12.5.sp, modifier = Modifier.weight(1f))
            IconButton(onClick = { locationPinSavedBanner = null }) {
              Icon(Icons.Default.Close, contentDescription = "Dismiss", tint = StatusGreen, modifier = Modifier.size(16.dp))
            }
          }
        }
      }

      if (currentUser != null) {
        Card(
          shape = RoundedCornerShape(14.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            val displayOwnerName = ws.ownerName.ifBlank { currentUser.name.ifBlank { "Workshop Partner" } }
            val displayEmail = ws.email.ifBlank { currentUser.email }
            val displayPhone = ws.phone.ifBlank { currentUser.phone }
            Text("Account Details", fontSize = 11.sp, color = AutomotiveGray, fontWeight = FontWeight.Bold)
            Text(
              "Owner / Managing Partner: $displayOwnerName",
              fontWeight = FontWeight.Bold,
              fontSize = 15.sp,
              modifier = Modifier.testTag("profile_owner_display_name")
            )
            if (displayEmail.isNotBlank()) {
              Text(displayEmail, fontSize = 12.sp, color = AutomotiveGray)
            }
            if (displayPhone.isNotBlank()) {
              Text(displayPhone, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = StatusBlue)
            }
          }
        }
      }

      // 1. Branding & Workshop Logo Card
      Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
          Text("Workshop Branding & Logo", fontWeight = FontWeight.Bold, fontSize = 15.sp)

          Row(verticalAlignment = Alignment.CenterVertically) {
            WorkshopLogoBadge(
              logoBase64 = logoBase64,
              workshopName = ws.name,
              size = 64.dp,
              shape = RoundedCornerShape(12.dp)
            )

            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(ws.name, fontWeight = FontWeight.Bold, fontSize = 16.sp)
              if (ws.ownerName.isNotBlank()) {
                Text("Managed by ${ws.ownerName}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
              }
              Text("Verified Nandhi Partner Hub", fontSize = 12.sp, color = Color(0xFF2563EB), fontWeight = FontWeight.SemiBold)
              if (ws.gstNumber.isNotBlank()) {
                Text("GST: ${ws.gstNumber}", fontSize = 11.sp, color = AutomotiveGray)
              }
            }
          }

          // Logo Upload / Change Controls
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
              OutlinedButton(
                onClick = { logoPickerLauncher.launch("image/*") },
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.outlinedButtonColors(
                  contentColor = NandhiRed
                ),
                border = androidx.compose.foundation.BorderStroke(1.dp, NandhiRed),
                modifier = Modifier.weight(1f).testTag("upload_workshop_logo_button")
              ) {
                Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                  if (logoBase64 != null) "Change Logo" else "Upload Logo",
                  fontWeight = FontWeight.Bold,
                  fontSize = 13.sp
                )
              }

              if (logoBase64 != null) {
                OutlinedButton(
                  onClick = {
                    logoBase64 = null
                    logoError = null
                    hasUnsavedProfileEdits = true
                  },
                  shape = RoundedCornerShape(10.dp),
                  colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = AutomotiveGray
                  ),
                  border = androidx.compose.foundation.BorderStroke(1.dp, AutomotiveGray.copy(alpha = 0.5f)),
                  modifier = Modifier.testTag("remove_workshop_logo_button")
                ) {
                  Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(modifier = Modifier.width(4.dp))
                  Text("Remove", fontSize = 13.sp)
                }
              }
            }

            Text(
              "Format: PNG / JPEG image • Max file size: 2MB or below. This logo is displayed in customer login beside your workshop name.",
              fontSize = 11.sp,
              color = AutomotiveGray,
              lineHeight = 15.sp
            )

            if (logoError != null) {
              Surface(
                shape = RoundedCornerShape(8.dp),
                color = NandhiRedSoft,
                modifier = Modifier.fillMaxWidth()
              ) {
                Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                  Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = NandhiRed, modifier = Modifier.size(16.dp))
                  Spacer(modifier = Modifier.width(8.dp))
                  Text(logoError ?: "", color = NandhiRed, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
              }
            }
          }
        }
      }

      // 2. Doorstep Service Availability Toggle Card
      Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth().testTag("doorstep_service_card")
      ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
              Box(
                modifier = Modifier
                  .size(42.dp)
                  .clip(CircleShape)
                  .background(if (isDoorstepAvailable) StatusGreenBg else Color(0xFFFEF3C7)),
                contentAlignment = Alignment.Center
              ) {
                Icon(
                  imageVector = if (isDoorstepAvailable) Icons.Default.DirectionsCar else Icons.Default.Storefront,
                  contentDescription = null,
                  tint = if (isDoorstepAvailable) StatusGreen else Color(0xFFD97706),
                  modifier = Modifier.size(22.dp)
                )
              }
              Spacer(modifier = Modifier.width(12.dp))
              Column {
                Text("Doorstep Service", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text(
                  if (isDoorstepAvailable) "Available • Pickup & Drop Enabled" else "Not Available • Direct Visit Only",
                  fontSize = 12.sp,
                  color = if (isDoorstepAvailable) StatusGreen else Color(0xFFD97706),
                  fontWeight = FontWeight.Bold
                )
              }
            }

            Switch(
              checked = isDoorstepAvailable,
              onCheckedChange = { enabled ->
                isDoorstepAvailable = enabled
                viewModel.updateWorkshopDoorstepAvailable(enabled) { ok, _ ->
                  facilitySavedBanner = if (ok) {
                    if (enabled) "Doorstep pickup & drop enabled on cloud." else "Doorstep pickup & drop disabled on cloud."
                  } else {
                    null
                  }
                }
              },
              colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = StatusGreen,
                uncheckedThumbColor = Color.White,
                uncheckedTrackColor = Color.LightGray
              ),
              modifier = Modifier.testTag("toggle_doorstep_service")
            )
          }

          Text(
            if (isDoorstepAvailable)
              "✓ Enabled: Customers in ${city.ifBlank { "your area" }} can choose doorstep pick-up & drop when booking services at your workshop."
            else
              "⚠ Disabled: Customers will see that doorstep pick-up is not available. Bookings will require direct workshop visit only.",
            fontSize = 12.sp,
            color = AutomotiveGray,
            lineHeight = 16.sp
          )
        }
      }

      // 2. Business Information Card
      Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
          Text("Business & Owner Details", fontWeight = FontWeight.Bold, fontSize = 15.sp)

          OutlinedTextField(
            value = garageName,
            onValueChange = { garageName = it; hasUnsavedProfileEdits = true },
            label = { Text("Garage / Workshop Name") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("edit_garage_name")
          )

          OutlinedTextField(
            value = ownerName,
            onValueChange = { ownerName = it; hasUnsavedProfileEdits = true },
            label = { Text("Owner / Managing Partner") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("edit_owner_name")
          )

          Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
              value = phone,
              onValueChange = { phone = it; hasUnsavedProfileEdits = true },
              label = { Text("Helpline Phone") },
              singleLine = true,
              modifier = Modifier.weight(1f).testTag("edit_phone")
            )
            OutlinedTextField(
              value = email,
              onValueChange = { email = it; hasUnsavedProfileEdits = true },
              label = { Text("Contact Email") },
              singleLine = true,
              modifier = Modifier.weight(1f).testTag("edit_email")
            )
          }

          OutlinedTextField(
            value = gstNumber,
            onValueChange = { gstNumber = it; hasUnsavedProfileEdits = true },
            label = { Text("GSTIN Registration Number") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
          )
        }
      }

      // 3. Location & Timings Card
      Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
          Text("Location & Working Schedule", fontWeight = FontWeight.Bold, fontSize = 15.sp)

          OutlinedTextField(
            value = address,
            onValueChange = { address = it; hasUnsavedProfileEdits = true },
            label = { Text("Full Street Address") },
            modifier = Modifier.fillMaxWidth().testTag("edit_address")
          )

          OutlinedTextField(
            value = locality,
            onValueChange = { locality = it; hasUnsavedProfileEdits = true },
            label = { Text("Locality / Area (e.g. Peelamedu, Anna Nagar)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("edit_locality")
          )

          // Tamil Nadu Cities Searchable Dropdown
          @OptIn(ExperimentalMaterial3Api::class)
          ExposedDropdownMenuBox(
            expanded = cityDropdownExpanded,
            onExpandedChange = { cityDropdownExpanded = !cityDropdownExpanded },
            modifier = Modifier.fillMaxWidth()
          ) {
            val filteredCities = remember(city) {
              val clean = city.trim().lowercase()
              if (clean.isEmpty()) LocationUtils.tamilNaduCities
              else LocationUtils.tamilNaduCities.filter {
                it.name.lowercase().contains(clean) || it.district.lowercase().contains(clean)
              }.ifEmpty { LocationUtils.tamilNaduCities }
            }
            OutlinedTextField(
              value = city,
              onValueChange = {
                city = it
                hasUnsavedProfileEdits = true
                cityDropdownExpanded = true
              },
              label = { Text("City in Tamil Nadu *") },
              trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = cityDropdownExpanded) },
              singleLine = true,
              modifier = Modifier
                .menuAnchor()
                .fillMaxWidth()
                .testTag("edit_city_dropdown")
            )
            ExposedDropdownMenu(
              expanded = cityDropdownExpanded,
              onDismissRequest = { cityDropdownExpanded = false }
            ) {
              filteredCities.take(15).forEach { tnCity ->
                DropdownMenuItem(
                  text = {
                    Column {
                      Text(tnCity.name, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp)
                      Text("${tnCity.district} Dist • PIN ${tnCity.defaultPincode}", fontSize = 11.sp, color = AutomotiveGray)
                    }
                  },
                  onClick = {
                    city = tnCity.name
                    state = "Tamil Nadu"
                    pincode = tnCity.defaultPincode
                    latitude = tnCity.latitude
                    longitude = tnCity.longitude
                    hasUnsavedProfileEdits = true
                    cityDropdownExpanded = false
                  }
                )
              }
            }
          }

          Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
              value = state,
              onValueChange = { state = it; hasUnsavedProfileEdits = true },
              label = { Text("State") },
              singleLine = true,
              modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
              value = pincode,
              onValueChange = { pincode = it; hasUnsavedProfileEdits = true },
              label = { Text("Pincode") },
              singleLine = true,
              modifier = Modifier.weight(1f)
            )
          }

          // Interactive Map & GPS Pin Selector Card
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier
              .fillMaxWidth()
              .clickable { showLocationMapPicker = true }
              .testTag("open_map_location_picker_button")
          ) {
            Row(
              modifier = Modifier.padding(12.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween
            ) {
              Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Box(
                  modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(NandhiRedSoft),
                  contentAlignment = Alignment.Center
                ) {
                  Icon(Icons.Default.PinDrop, contentDescription = "Pick location on map", tint = NandhiRed, modifier = Modifier.size(20.dp))
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                  Text("Workshop Map Coordinates", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                  Text(
                    "Lat ${String.format(Locale.US, "%.4f", latitude)}, Lon ${String.format(Locale.US, "%.4f", longitude)}",
                    fontSize = 11.sp,
                    color = AutomotiveGray
                  )
                }
              }
              OutlinedButton(
                onClick = { showLocationMapPicker = true },
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
              ) {
                Icon(Icons.Default.Map, contentDescription = null, tint = NandhiRed, modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Pick Map", color = NandhiRed, fontWeight = FontWeight.Bold, fontSize = 11.5.sp, maxLines = 1, softWrap = false)
              }
            }
          }

          Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
              value = openingHours,
              onValueChange = { openingHours = it; hasUnsavedProfileEdits = true },
              label = { Text("Working Hours") },
              singleLine = true,
              modifier = Modifier.weight(1f).testTag("edit_hours")
            )
            OutlinedTextField(
              value = weeklyHolidays,
              onValueChange = { weeklyHolidays = it; hasUnsavedProfileEdits = true },
              label = { Text("Weekly Holidays") },
              singleLine = true,
              modifier = Modifier.weight(1f)
            )
          }

          OutlinedTextField(
            value = about,
            onValueChange = { about = it; hasUnsavedProfileEdits = true },
            label = { Text("About Workshop & Specializations") },
            minLines = 3,
            modifier = Modifier.fillMaxWidth()
          )
        }
      }

      // 3b. Verified Facilities on Site (Customer About & Info Sync)
      val standardFacilities = remember {
        listOf(
          "AC Lounge",
          "Wi-Fi",
          "UPI / Card Accepted",
          "Customer CCTV View",
          "Genuine OEM Spares",
          "Pickup & Drop",
          "Wheel Alignment & Balancing",
          "Automated Foam Wash",
          "Digital Job Card Updates",
          "EV Diagnostics"
        )
      }
      val allFacilityOptions = remember(standardFacilities, selectedAmenities) {
        (standardFacilities + selectedAmenities).distinct()
      }
      Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth().testTag("verified_facilities_card")
      ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Verified, contentDescription = null, tint = StatusGreen, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Column {
              Text("Verified Facilities on Site", fontWeight = FontWeight.Bold, fontSize = 15.sp)
              Text(
                "Toggled items sync live to Customer App → Workshop → About & Info",
                fontSize = 11.sp,
                color = AutomotiveGray
              )
            }
          }

          allFacilityOptions.forEach { facility ->
            val enabled = selectedAmenities.any { it.equals(facility, ignoreCase = true) }
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(
                  imageVector = if (enabled) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                  contentDescription = null,
                  tint = if (enabled) StatusGreen else AutomotiveGray,
                  modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(facility, fontSize = 13.sp, fontWeight = if (enabled) FontWeight.SemiBold else FontWeight.Normal)
              }
              Switch(
                checked = enabled,
                onCheckedChange = { checked ->
                  val updated = if (checked) {
                    (selectedAmenities + facility).distinct()
                  } else {
                    selectedAmenities.filterNot { it.equals(facility, ignoreCase = true) }
                  }
                  selectedAmenities = updated
                  viewModel.updateWorkshopFacilities(updated) { ok, _ ->
                    facilitySavedBanner = if (ok) {
                      if (checked) "Added '$facility' to verified facilities & synced to cloud." else "Removed '$facility' from verified facilities & synced to cloud."
                    } else {
                      null
                    }
                  }
                },
                modifier = Modifier.testTag("facility_switch_${facility.lowercase().replace(" ", "_")}")
              )
            }
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            OutlinedTextField(
              value = customFacilityInput,
              onValueChange = { customFacilityInput = it },
              label = { Text("Add Custom Facility") },
              singleLine = true,
              modifier = Modifier.weight(1f).testTag("custom_facility_input")
            )
            Button(
              onClick = {
                val trimmed = customFacilityInput.trim()
                if (trimmed.isNotBlank()) {
                  val updated = (selectedAmenities + trimmed).distinct()
                  selectedAmenities = updated
                  customFacilityInput = ""
                  viewModel.updateWorkshopFacilities(updated) { ok, _ ->
                    facilitySavedBanner = if (ok) {
                      "Added custom facility '$trimmed' & synced to cloud."
                    } else {
                      null
                    }
                  }
                }
              },
              enabled = customFacilityInput.isNotBlank(),
              colors = ButtonDefaults.buttonColors(containerColor = NandhiRed),
              modifier = Modifier.height(50.dp).testTag("add_custom_facility_btn")
            ) {
              Text("Add", color = Color.White, fontWeight = FontWeight.Bold)
            }
          }
        }
      }

      // Banking & payout details card
      Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(Icons.Default.AccountBalance, contentDescription = null, tint = NandhiRed, modifier = Modifier.size(20.dp))
              Spacer(modifier = Modifier.width(8.dp))
              Text("Banking & Payout Details", fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }

            if (ws.bankingDetails != null) {
              Surface(
                shape = RoundedCornerShape(6.dp),
                color = StatusGreenBg
              ) {
                Text(
                  "VERIFIED",
                  style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, color = StatusGreen),
                  modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
              }
            }
          }

          val banking = ws.bankingDetails
          if (banking != null) {
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = MaterialTheme.colorScheme.surfaceVariant,
              modifier = Modifier.fillMaxWidth()
            ) {
              Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                  Text("Account Holder:", fontSize = 12.sp, color = AutomotiveGray)
                  Text(banking.accountHolderName, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                  Text("Bank Name:", fontSize = 12.sp, color = AutomotiveGray)
                  Text(banking.bankName, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                  Text("Account Number:", fontSize = 12.sp, color = AutomotiveGray)
                  Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                      if (revealAccountNumber) banking.accountNumber else banking.maskedAccountNumber,
                      fontWeight = FontWeight.Bold,
                      fontSize = 13.sp
                    )
                    IconButton(
                      onClick = { revealAccountNumber = !revealAccountNumber },
                      modifier = Modifier.size(28.dp).padding(start = 4.dp)
                    ) {
                      Icon(
                        imageVector = if (revealAccountNumber) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                        contentDescription = "Toggle Account Number Masking",
                        tint = AutomotiveGray,
                        modifier = Modifier.size(16.dp)
                      )
                    }
                  }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                  Text("IFSC Code:", fontSize = 12.sp, color = AutomotiveGray)
                  Text(banking.ifscCode, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                  Text("Branch:", fontSize = 12.sp, color = AutomotiveGray)
                  Text(banking.branchName, fontSize = 12.5.sp)
                }

                if (!banking.upiId.isNullOrBlank()) {
                  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("UPI ID:", fontSize = 12.sp, color = AutomotiveGray)
                    Text(banking.upiId, fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp, color = StatusBlue)
                  }
                }
              }
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.End,
              verticalAlignment = Alignment.CenterVertically
            ) {
              OutlinedButton(
                onClick = { showDeleteBankingConfirm = true },
                colors = ButtonDefaults.outlinedButtonColors(
                  containerColor = MaterialTheme.colorScheme.surface,
                  contentColor = NandhiRed
                ),
                border = androidx.compose.foundation.BorderStroke(1.dp, NandhiRed.copy(alpha = 0.5f)),
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                modifier = Modifier.testTag("delete_banking_button")
              ) {
                Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = NandhiRed, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Delete", color = NandhiRed, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
              }

              Spacer(modifier = Modifier.width(8.dp))

              Button(
                onClick = {
                  bankHolderName = banking.accountHolderName
                  bankName = banking.bankName
                  bankAccountNumber = banking.accountNumber
                  bankIfsc = banking.ifscCode
                  bankBranch = banking.branchName
                  bankUpi = banking.upiId ?: ""
                  bankingError = null
                  showBankingDialog = true
                },
                colors = ButtonDefaults.buttonColors(
                  containerColor = AutomotiveCharcoal,
                  contentColor = Color.White
                ),
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                modifier = Modifier.testTag("edit_banking_button")
              ) {
                Icon(Icons.Default.Edit, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Edit Banking", color = Color.White, maxLines = 1, softWrap = false)
              }
            }
          } else {
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = MaterialTheme.colorScheme.surfaceVariant,
              modifier = Modifier.fillMaxWidth()
            ) {
              Column(
                modifier = Modifier.padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
              ) {
                Text("No banking details added yet for payout settlements.", fontSize = 12.5.sp, color = AutomotiveGray)
                Button(
                  onClick = {
                    bankHolderName = ws.ownerName
                    bankName = ""
                    bankAccountNumber = ""
                    bankIfsc = ""
                    bankBranch = ""
                    bankUpi = ""
                    bankingError = null
                    showBankingDialog = true
                  },
                  colors = ButtonDefaults.buttonColors(
                    containerColor = NandhiRed,
                    contentColor = Color.White
                  ),
                  shape = RoundedCornerShape(8.dp),
                  contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                  modifier = Modifier.testTag("add_banking_button")
                ) {
                  Icon(Icons.Default.AddCard, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("Add Banking Details", color = Color.White, maxLines = 1, softWrap = false)
                }
              }
            }
          }
        }
      }

      // Save Button
      Button(
        onClick = {
          if (isSavingProfile) return@Button
          isSavingProfile = true
          savedSuccess = false
          val update = WorkshopProfileUpdate(
            name = garageName.trim(),
            ownerName = ownerName.trim(),
            phone = phone.trim(),
            email = email.trim(),
            address = address.trim(),
            locality = locality.trim().ifBlank { city.trim() },
            city = city.trim(),
            state = state.trim().ifBlank { "Tamil Nadu" },
            pincode = pincode.trim(),
            latitude = latitude,
            longitude = longitude,
            openingHours = openingHours.trim(),
            weeklyHolidays = weeklyHolidays.trim(),
            about = about.trim(),
            gstNumber = gstNumber.trim(),
            amenities = selectedAmenities,
            isDoorstepAvailable = isDoorstepAvailable,
            logoBase64 = logoBase64
          )
          viewModel.updateWorkshopProfile(update) { ok, _ ->
            isSavingProfile = false
            if (ok) {
              hasUnsavedProfileEdits = false
              savedSuccess = true
            } else {
              savedSuccess = false
            }
          }
        },
        enabled = !isSavingProfile,
        colors = ButtonDefaults.buttonColors(
          containerColor = NandhiRed,
          contentColor = Color.White
        ),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
          .fillMaxWidth()
          .height(50.dp)
          .testTag("save_workshop_profile_button")
      ) {
        Icon(Icons.Default.Save, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          if (isSavingProfile) "Saving to Cloud..." else "Save & Update Workshop Profile",
          color = Color.White,
          fontWeight = FontWeight.Bold,
          fontSize = 14.5.sp,
          maxLines = 1,
          softWrap = false
        )
      }

      // Account Security & Password Card
      Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text("Account Security", fontWeight = FontWeight.Bold, fontSize = 15.sp)
          Text(
            "Update your login password on cloud server or sign out of this workshop device.",
            fontSize = 12.sp,
            color = AutomotiveGray
          )
          OutlinedButton(
            onClick = { showChangePasswordDialog = true },
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth().testTag("partner_change_password_button")
          ) {
            Icon(Icons.Default.LockReset, contentDescription = null, tint = NandhiRed, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Change Login Password", fontWeight = FontWeight.Bold)
          }
          OutlinedButton(
            onClick = { viewModel.logout() },
            colors = ButtonDefaults.outlinedButtonColors(contentColor = NandhiRed),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth().testTag("partner_logout_profile_button")
          ) {
            Icon(Icons.Default.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Log Out of Workshop Account", fontWeight = FontWeight.Bold)
          }
        }
      }
    }
  }

  if (showChangePasswordDialog) {
    ChangePasswordDialog(
      onDismiss = { showChangePasswordDialog = false },
      onSubmit = { curPass, newPass, onDone ->
        viewModel.changePassword(curPass, newPass, onDone)
      }
    )
  }

  // Add / edit banking details dialog
  if (showBankingDialog) {
    AlertDialog(
      onDismissRequest = { showBankingDialog = false },
      confirmButton = {
        Button(
          onClick = {
            if (bankHolderName.isBlank() || bankName.isBlank() || bankAccountNumber.isBlank() || bankIfsc.isBlank() || bankBranch.isBlank()) {
              bankingError = "Please fill in all required banking fields."
              return@Button
            }

            val accVal = ValidationUtils.validateAccountNumber(bankAccountNumber)
            if (!accVal.isValid) {
              bankingError = accVal.errorMessage
              return@Button
            }

            val ifscVal = ValidationUtils.validateIfscCode(bankIfsc)
            if (!ifscVal.isValid) {
              bankingError = ifscVal.errorMessage
              return@Button
            }

            val upiVal = ValidationUtils.validateUpiId(bankUpi)
            if (!upiVal.isValid) {
              bankingError = upiVal.errorMessage
              return@Button
            }

            val details = WorkshopBankingDetails(
              accountHolderName = bankHolderName.trim(),
              bankName = bankName.trim(),
              accountNumber = bankAccountNumber.trim(),
              ifscCode = bankIfsc.trim().uppercase(),
              branchName = bankBranch.trim(),
              upiId = bankUpi.trim().ifBlank { null },
              isVerified = true
            )
            if (isSavingBanking) return@Button
            isSavingBanking = true
            bankingError = null
            viewModel.updateWorkshopBankingDetails(ws.id, details) { ok, err ->
              isSavingBanking = false
              if (ok) {
                bankingSavedBanner = "Bank account (${details.bankName} ${details.maskedAccountNumber}) saved & synced to cloud! Ready for payout withdrawals."
                showBankingDialog = false
              } else {
                bankingError = err ?: "Could not save banking details to cloud. Please check your connection and try again."
              }
            }
          },
          enabled = !isSavingBanking,
          colors = ButtonDefaults.buttonColors(containerColor = NandhiRed),
          modifier = Modifier.testTag("submit_banking_button")
        ) {
          Text(if (isSavingBanking) "Saving..." else "Save Banking Details")
        }
      },
      dismissButton = {
        TextButton(onClick = { showBankingDialog = false }) { Text("Cancel") }
      },
      title = {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Default.AccountBalance, contentDescription = null, tint = NandhiRed)
          Spacer(modifier = Modifier.width(8.dp))
          Text(if (ws.bankingDetails != null) "Edit Banking Details" else "Add Banking Details", fontWeight = FontWeight.Bold)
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
          if (bankingError != null) {
            Surface(shape = RoundedCornerShape(8.dp), color = Color(0xFFFEE2E2)) {
              Text(bankingError!!, color = NandhiRed, fontSize = 12.sp, modifier = Modifier.padding(8.dp))
            }
          }

          OutlinedTextField(
            value = bankHolderName,
            onValueChange = { bankHolderName = it },
            label = { Text("Account Holder Name *") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("bank_holder_input")
          )

          OutlinedTextField(
            value = bankName,
            onValueChange = { bankName = it },
            label = { Text("Bank Name (e.g. HDFC Bank) *") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("bank_name_input")
          )

          OutlinedTextField(
            value = bankAccountNumber,
            onValueChange = { if (it.all { ch -> ch.isDigit() }) bankAccountNumber = it },
            label = { Text("Account Number (9-18 digits) *") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("bank_acc_input")
          )

          OutlinedTextField(
            value = bankIfsc,
            onValueChange = { bankIfsc = it.uppercase() },
            label = { Text("IFSC Code (11 alphanumeric, e.g. HDFC0001234) *") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("bank_ifsc_input")
          )

          OutlinedTextField(
            value = bankBranch,
            onValueChange = { bankBranch = it },
            label = { Text("Branch Location *") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("bank_branch_input")
          )

          OutlinedTextField(
            value = bankUpi,
            onValueChange = { bankUpi = it },
            label = { Text("UPI ID (Optional, e.g. workshop@okhdfcbank)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("bank_upi_input")
          )
        }
      }
    )
  }

  // Delete Banking Confirmation
  if (showDeleteBankingConfirm) {
    AlertDialog(
      onDismissRequest = { showDeleteBankingConfirm = false },
      confirmButton = {
        Button(
          onClick = {
            viewModel.deleteWorkshopBankingDetails(ws.id) { ok, _ ->
              if (ok) {
                bankingSavedBanner = "Banking details removed from cloud."
              }
              showDeleteBankingConfirm = false
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = NandhiRed)
        ) {
          Text("Confirm Delete")
        }
      },
      dismissButton = {
        TextButton(onClick = { showDeleteBankingConfirm = false }) { Text("Cancel") }
      },
      title = { Text("Remove Banking Details?", fontWeight = FontWeight.Bold) },
      text = { Text("Are you sure you want to delete payout banking details for this workshop? Direct withdrawals will be paused.") }
    )
  }

  // Interactive Map & GPS Pin Location Picker Dialog
  if (showLocationMapPicker) {
    WorkshopLocationMapPickerDialog(
      initialLat = latitude,
      initialLon = longitude,
      initialCity = city,
      onConfirm = { pickedLat, pickedLon, pickedCity, pickedPin, pickedAddress ->
        latitude = pickedLat
        longitude = pickedLon
        city = pickedCity
        state = "Tamil Nadu"
        val resolvedPin = pickedPin.ifBlank { pincode }
        pincode = resolvedPin
        val resolvedAddr = pickedAddress?.trim()?.takeIf { it.isNotBlank() }
        if (resolvedAddr != null) {
          address = resolvedAddr
          val firstSegment = resolvedAddr.substringBefore(",").trim()
          if (firstSegment.isNotBlank()) locality = firstSegment
        }
        viewModel.updateWorkshopLocation(
          latitude = pickedLat,
          longitude = pickedLon,
          city = pickedCity,
          pincode = resolvedPin,
          locality = locality.ifBlank { pickedCity },
          address = resolvedAddr
        ) { ok, _ ->
          if (ok) {
            hasUnsavedProfileEdits = false
            locationPinSavedBanner = "Map pin saved & synced to cloud: $pickedCity (${String.format(Locale.US, "%.4f", pickedLat)}, ${String.format(Locale.US, "%.4f", pickedLon)})"
          } else {
            locationPinSavedBanner = null
          }
        }
        showLocationMapPicker = false
      },
      onDismiss = { showLocationMapPicker = false }
    )
  }
}

@Composable
private fun WorkshopLocationMapPickerDialog(
  initialLat: Double,
  initialLon: Double,
  initialCity: String,
  onConfirm: (latitude: Double, longitude: Double, city: String, pincode: String, resolvedAddress: String?) -> Unit,
  onDismiss: () -> Unit
) {
  val context = LocalContext.current
  var pinLat by remember { mutableStateOf(initialLat.coerceIn(8.0, 13.6)) }
  var pinLon by remember { mutableStateOf(initialLon.coerceIn(76.2, 80.4)) }
  var selectedCity by remember {
    mutableStateOf(
      LocationUtils.findTamilNaduCity(initialCity)
        ?: LocationUtils.findNearestTamilNaduCity(initialLat, initialLon)
    )
  }
  var gpsStatusMessage by remember { mutableStateOf<String?>(null) }
  var resolvedCityName by remember { mutableStateOf(selectedCity.name) }
  var resolvedPincode by remember { mutableStateOf(selectedCity.defaultPincode) }
  var resolvedAddress by remember { mutableStateOf<String?>(null) }

  LaunchedEffect(pinLat, pinLon) {
    val fallback = LocationUtils.findNearestTamilNaduCity(pinLat, pinLon)
    selectedCity = fallback
    resolvedCityName = fallback.name
    resolvedPincode = fallback.defaultPincode
    kotlinx.coroutines.delay(350)
    val geo = GoogleDirectionsHelper.reverseGeocodeCoordinates(pinLat, pinLon)
    if (geo != null) {
      if (geo.city.isNotBlank()) resolvedCityName = geo.city
      if (geo.pincode.isNotBlank()) resolvedPincode = geo.pincode
      if (geo.formattedAddress.isNotBlank()) resolvedAddress = geo.formattedAddress
    }
  }

  val locationPermissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission()
  ) { isGranted ->
    if (isGranted) {
      LocationUtils.fetchCurrentDeviceLocation(context) { lat, lon ->
        pinLat = lat.coerceIn(8.0, 13.6)
        pinLon = lon.coerceIn(76.2, 80.4)
        selectedCity = LocationUtils.findNearestTamilNaduCity(lat, lon)
        gpsStatusMessage = "GPS locked near ${selectedCity.name}"
      }
    } else {
      gpsStatusMessage = "Location permission denied. Tap anywhere on the Tamil Nadu map below."
    }
  }

  val minLat = 8.0
  val maxLat = 13.6
  val minLon = 76.2
  val maxLon = 80.4

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false)
  ) {
    Card(
      shape = RoundedCornerShape(20.dp),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
      modifier = Modifier
        .fillMaxWidth(0.92f)
        .imePadding()
    ) {
      Column(
        modifier = Modifier
          .verticalScroll(rememberScrollState())
          .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Map, contentDescription = null, tint = NandhiRed)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Pin Workshop on Tamil Nadu Map", fontWeight = FontWeight.Bold, fontSize = 15.sp)
          }
          IconButton(onClick = onDismiss) {
            Icon(Icons.Default.Close, contentDescription = "Close map picker")
          }
        }

        // GPS Action Button
        OutlinedButton(
          onClick = {
            locationPermissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
          },
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier.fillMaxWidth().testTag("use_current_gps_button")
        ) {
          Icon(Icons.Default.MyLocation, contentDescription = null, tint = NandhiRed, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Use Current Device GPS Location", color = NandhiRed, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
        }

        if (gpsStatusMessage != null) {
          Text(gpsStatusMessage!!, fontSize = 11.5.sp, color = StatusGreen, fontWeight = FontWeight.Medium)
        }

        val isGoogleMapsReady = remember(context) { UpiAppUtils.isGoogleMapsReady(context) }

        if (isGoogleMapsReady) {
          val pinMarkerState = remember { MarkerState(position = LatLng(pinLat, pinLon)) }
          val cameraPositionState = rememberCameraPositionState {
            position = CameraPosition.fromLatLngZoom(LatLng(pinLat, pinLon), 13f)
          }

          LaunchedEffect(pinLat, pinLon) {
            val target = LatLng(pinLat, pinLon)
            if (kotlin.math.abs(pinMarkerState.position.latitude - pinLat) > 0.0001 ||
              kotlin.math.abs(pinMarkerState.position.longitude - pinLon) > 0.0001
            ) {
              pinMarkerState.position = target
            }
            cameraPositionState.animate(CameraUpdateFactory.newLatLngZoom(target, 13f))
          }

          LaunchedEffect(pinMarkerState) {
            snapshotFlow { pinMarkerState.position }
              .collect { pos ->
                val roundedLat = (Math.round(pos.latitude * 10000.0) / 10000.0)
                val roundedLon = (Math.round(pos.longitude * 10000.0) / 10000.0)
                if (kotlin.math.abs(roundedLat - pinLat) > 0.0001 || kotlin.math.abs(roundedLon - pinLon) > 0.0001) {
                  pinLat = roundedLat
                  pinLon = roundedLon
                  selectedCity = LocationUtils.findNearestTamilNaduCity(pinLat, pinLon)
                }
              }
          }

          Box(
            modifier = Modifier
              .fillMaxWidth()
              .height(250.dp)
              .clip(RoundedCornerShape(14.dp))
              .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
              .testTag("workshop_google_map")
          ) {
            GoogleMap(
              modifier = Modifier.fillMaxSize(),
              cameraPositionState = cameraPositionState,
              uiSettings = MapUiSettings(zoomControlsEnabled = true, compassEnabled = true),
              onMapClick = { latLng ->
                pinLat = (Math.round(latLng.latitude * 10000.0) / 10000.0)
                pinLon = (Math.round(latLng.longitude * 10000.0) / 10000.0)
                selectedCity = LocationUtils.findNearestTamilNaduCity(pinLat, pinLon)
              }
            ) {
              Marker(
                state = pinMarkerState,
                draggable = true,
                title = selectedCity.name,
                snippet = "Tap map or drag pin to relocate workshop"
              )
            }
          }
        } else {
          // Interactive Tamil Nadu Coordinate Map Canvas Fallback (when MAPS_API_KEY is placeholder or on Robolectric)
          Surface(
            shape = RoundedCornerShape(8.dp),
            color = StatusBlueBg,
            modifier = Modifier.fillMaxWidth()
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically
            ) {
              Icon(Icons.Default.Info, contentDescription = null, tint = StatusBlue, modifier = Modifier.size(14.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                "Tap map to drop pin. Add MAPS_API_KEY in AI Studio Secrets for live Google Map tiles.",
                fontSize = 10.5.sp,
                color = StatusBlue,
                fontWeight = FontWeight.Medium
              )
            }
          }

          Box(
            modifier = Modifier
              .fillMaxWidth()
              .height(220.dp)
              .clip(RoundedCornerShape(14.dp))
              .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
              .background(Color(0xFFEEF2F6))
              .pointerInput(Unit) {
                detectTapGestures { offset ->
                  val normX = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                  val normY = (offset.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                  val newLon = minLon + normX * (maxLon - minLon)
                  val newLat = maxLat - normY * (maxLat - minLat)
                  pinLat = (Math.round(newLat * 10000.0) / 10000.0)
                  pinLon = (Math.round(newLon * 10000.0) / 10000.0)
                  selectedCity = LocationUtils.findNearestTamilNaduCity(pinLat, pinLon)
                }
              }
              .pointerInput(Unit) {
                detectDragGestures { change, _ ->
                  change.consume()
                  val offset = change.position
                  val normX = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                  val normY = (offset.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                  val newLon = minLon + normX * (maxLon - minLon)
                  val newLat = maxLat - normY * (maxLat - minLat)
                  pinLat = (Math.round(newLat * 10000.0) / 10000.0)
                  pinLon = (Math.round(newLon * 10000.0) / 10000.0)
                  selectedCity = LocationUtils.findNearestTamilNaduCity(pinLat, pinLon)
                }
              }
              .testTag("workshop_map_canvas")
          ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
              val w = size.width
              val h = size.height
              val step = 32.dp.toPx()
              var gx = 0f
              while (gx < w) {
                drawLine(Color(0xFFD5DCE4), Offset(gx, 0f), Offset(gx, h), strokeWidth = 1f)
                gx += step
              }
              var gy = 0f
              while (gy < h) {
                drawLine(Color(0xFFD5DCE4), Offset(0f, gy), Offset(w, gy), strokeWidth = 1f)
                gy += step
              }

              // Major TN cities markers
              LocationUtils.tamilNaduCities.forEach { c ->
                val cx = ((c.longitude - minLon) / (maxLon - minLon)).toFloat().coerceIn(0.05f, 0.95f) * w
                val cy = ((maxLat - c.latitude) / (maxLat - minLat)).toFloat().coerceIn(0.05f, 0.95f) * h
                drawCircle(
                  color = if (c.name == selectedCity.name) StatusBlue else Color(0xFF64748B),
                  radius = if (c.name == selectedCity.name) 6.dp.toPx() else 3.5.dp.toPx(),
                  center = Offset(cx, cy)
                )
              }

              // Current selected pin
              val px = ((pinLon - minLon) / (maxLon - minLon)).toFloat().coerceIn(0.03f, 0.97f) * w
              val py = ((maxLat - pinLat) / (maxLat - minLat)).toFloat().coerceIn(0.03f, 0.97f) * h
              drawCircle(color = NandhiRed.copy(alpha = 0.22f), radius = 18.dp.toPx(), center = Offset(px, py))
              drawCircle(color = NandhiRed, radius = 8.dp.toPx(), center = Offset(px, py))
              drawCircle(color = Color.White, radius = 3.dp.toPx(), center = Offset(px, py))
            }

            Surface(
              shape = RoundedCornerShape(8.dp),
              color = Color.White.copy(alpha = 0.92f),
              modifier = Modifier.align(Alignment.BottomStart).padding(8.dp)
            ) {
              Text(
                "Tap or drag anywhere on map • Nearest: ${selectedCity.name}",
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = AutomotiveBlack,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
              )
            }
          }
        }

        // Quick city jump chips
        Text("Quick Jump to Tamil Nadu Hub:", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          LocationUtils.tamilNaduCities.take(12).forEach { tnCity ->
            FilterChip(
              selected = selectedCity.name == tnCity.name,
              onClick = {
                selectedCity = tnCity
                pinLat = tnCity.latitude
                pinLon = tnCity.longitude
              },
              label = { Text(tnCity.name, fontSize = 11.sp, maxLines = 1, softWrap = false) }
            )
          }
        }

        // Manual Coordinates Pin Drop Entry
        var manualLatText by remember(pinLat) { mutableStateOf(String.format(Locale.US, "%.4f", pinLat)) }
        var manualLonText by remember(pinLon) { mutableStateOf(String.format(Locale.US, "%.4f", pinLon)) }
        Text("Drop Pin Manually by Coordinates:", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          OutlinedTextField(
            value = manualLatText,
            onValueChange = { manualLatText = it },
            label = { Text("Latitude") },
            singleLine = true,
            modifier = Modifier.weight(1f).testTag("manual_pin_lat_input")
          )
          OutlinedTextField(
            value = manualLonText,
            onValueChange = { manualLonText = it },
            label = { Text("Longitude") },
            singleLine = true,
            modifier = Modifier.weight(1f).testTag("manual_pin_lon_input")
          )
          OutlinedButton(
            onClick = {
              val parsedLat = manualLatText.trim().toDoubleOrNull()
              val parsedLon = manualLonText.trim().toDoubleOrNull()
              if (parsedLat != null && parsedLon != null) {
                pinLat = (Math.round(parsedLat * 10000.0) / 10000.0)
                pinLon = (Math.round(parsedLon * 10000.0) / 10000.0)
                selectedCity = LocationUtils.findNearestTamilNaduCity(pinLat, pinLon)
                gpsStatusMessage = "Manual pin placed at $pinLat, $pinLon (${selectedCity.name})"
              } else {
                gpsStatusMessage = "Enter valid numeric Latitude & Longitude coordinates."
              }
            },
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
            modifier = Modifier.testTag("drop_manual_pin_button")
          ) {
            Text("Drop Pin", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
          }
        }

        Surface(
          shape = RoundedCornerShape(10.dp),
          color = MaterialTheme.colorScheme.surfaceVariant,
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("Selected City: $resolvedCityName (${selectedCity.district} Dist)", fontWeight = FontWeight.Bold, fontSize = 13.sp)
            if (!resolvedAddress.isNullOrBlank()) {
              Text(resolvedAddress!!, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
            }
            Text(
              "PIN: $resolvedPincode • Coordinates: ${String.format(Locale.US, "%.4f", pinLat)}, ${String.format(Locale.US, "%.4f", pinLon)}",
              fontSize = 11.5.sp,
              color = AutomotiveGray
            )
          }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          OutlinedButton(
            onClick = onDismiss,
            modifier = Modifier.weight(1f)
          ) {
            Text("Cancel")
          }
          Button(
            onClick = {
              onConfirm(pinLat, pinLon, resolvedCityName, resolvedPincode, resolvedAddress)
            },
            colors = ButtonDefaults.buttonColors(containerColor = NandhiRed),
            modifier = Modifier.weight(1.3f).testTag("confirm_map_location_button")
          ) {
            Text("Set Location", color = Color.White, fontWeight = FontWeight.Bold)
          }
        }
      }
    }
  }
}
