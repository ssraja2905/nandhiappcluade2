package com.example.ui.screens.customer

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.MainActivity
import com.example.data.model.OfferCoupon
import com.example.data.model.Vehicle
import com.example.ui.components.WorkshopLogoBadge
import com.example.ui.theme.*
import com.example.ui.viewmodel.NandhiViewModel
import com.example.ui.viewmodel.Screen

@Composable
fun BookingFlowScreen(
  viewModel: NandhiViewModel,
  modifier: Modifier = Modifier
) {
  val context = LocalContext.current
  BackHandler {
    viewModel.navigateBack()
  }

  val selectedWs = viewModel.selectedWorkshop.collectAsState().value ?: return
  val allWorkshops by viewModel.workshops.collectAsState()
  val workshop = allWorkshops.find { it.id == selectedWs.id } ?: selectedWs
  val enabledTimeSlots = workshop.enabledTimeSlots
  val vehicles by viewModel.vehicles.collectAsState()
  val selectedVehicle by viewModel.selectedVehicle.collectAsState()
  val draftServices by viewModel.draftServices.collectAsState()
  val draftDate by viewModel.draftDate.collectAsState()
  val draftTimeSlot by viewModel.draftTimeSlot.collectAsState()
  val draftIsPickup by viewModel.draftIsPickup.collectAsState()
  val draftPickupAddress by viewModel.draftPickupAddress.collectAsState()
  val draftNotes by viewModel.draftNotes.collectAsState()
  val draftCoupon by viewModel.draftAppliedCoupon.collectAsState()
  val draftPaymentMethod by viewModel.draftPaymentMethod.collectAsState()
  val availableCoupons by viewModel.coupons.collectAsState()
  val wallet by viewModel.wallet.collectAsState()

  LaunchedEffect(enabledTimeSlots) {
    if (enabledTimeSlots.isNotEmpty() && !enabledTimeSlots.contains(draftTimeSlot)) {
      viewModel.setDraftTimeSlot(enabledTimeSlots.first())
    }
  }

  val subtotal = draftServices.sumOf { it.effectivePrice }
  val discount = draftCoupon?.let { c ->
    val calc = (subtotal * c.discountPercent) / 100
    calc.coerceAtMost(c.maxDiscount)
  } ?: 0
  val grandTotal = (subtotal - discount).coerceAtLeast(0)

  val installedUpiApps = remember(context) { com.example.util.UpiAppUtils.queryInstalledUpiApps(context) }
  var selectedUpiApp by remember(installedUpiApps) { mutableStateOf(installedUpiApps.firstOrNull()) }
  var showUpiPickerDialog by remember { mutableStateOf(false) }
  var couponCodeInput by remember { mutableStateOf("") }
  var couponError by remember { mutableStateOf<String?>(null) }
  var showVehicleRequiredDialog by remember { mutableStateOf(false) }
  var showNoServiceDialog by remember { mutableStateOf(false) }

  Scaffold(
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
            .padding(horizontal = 8.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          IconButton(onClick = { viewModel.navigateBack() }) {
            Icon(Icons.Default.ArrowBack, contentDescription = "Back")
          }
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
          ) {
            WorkshopLogoBadge(
              logoBase64 = workshop.logoBase64,
              workshopName = workshop.name,
              size = 32.dp,
              shape = RoundedCornerShape(6.dp)
            )
            Column {
              Text("Confirm Service Booking", fontWeight = FontWeight.Bold, fontSize = 16.sp)
              Text(workshop.name, style = MaterialTheme.typography.bodySmall, color = AutomotiveGray)
            }
          }
        }
      }
    },
    bottomBar = {
      Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 8.dp,
        shadowElevation = 8.dp,
        modifier = Modifier.fillMaxWidth()
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(16.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween
        ) {
          Column {
            Text("Grand Total", style = MaterialTheme.typography.labelSmall.copy(color = AutomotiveGray))
            Text(
              "₹$grandTotal",
              style = MaterialTheme.typography.titleLarge.copy(
                fontWeight = FontWeight.ExtraBold,
                color = NandhiRed
              )
            )
          }

          Button(
            onClick = {
              if (vehicles.isEmpty() || selectedVehicle == null) {
                showVehicleRequiredDialog = true
                return@Button
              }
              if (draftServices.isEmpty()) {
                showNoServiceDialog = true
                return@Button
              }

              when {
                draftPaymentMethod.contains("Razorpay", ignoreCase = true) ||
                  draftPaymentMethod.equals("Online Payment (Razorpay)", ignoreCase = true) ||
                  draftPaymentMethod == "Credit / Debit Card Payment" -> {
                  val activity = context as? MainActivity
                  val user = viewModel.authSession.value.currentUser
                  activity?.startRazorpayCheckout(
                    bookingId = "bk_draft_${System.currentTimeMillis()}",
                    bookingNumber = "${(1000..9999).random()}",
                    amount = grandTotal,
                    customerName = user?.name ?: "Customer",
                    customerPhone = user?.phone ?: "",
                    customerEmail = user?.email ?: "",
                    isNewBooking = true,
                    paymentModeLabel = "Online Payment (Razorpay)"
                  )
                }
                draftPaymentMethod.startsWith("UPI", ignoreCase = true) ||
                  draftPaymentMethod.startsWith("Instant UPI", ignoreCase = true) -> {
                  val activity = context as? MainActivity
                  val payeeVpa = workshop.resolvedUpiId ?: BuildConfig.PLATFORM_UPI_ID
                  activity?.launchUpiPayment(
                    payeeVpa = payeeVpa,
                    payeeName = workshop.name,
                    amount = grandTotal.toDouble(),
                    note = "Booking at ${workshop.name}",
                    txnRef = "TXN_${System.currentTimeMillis()}",
                    bookingId = "bk_draft_${System.currentTimeMillis()}",
                    isNewBooking = true,
                    targetPackage = selectedUpiApp?.packageName,
                    targetAppLabel = selectedUpiApp?.appName
                  )
                }
                draftPaymentMethod == "Nandhi Wallet" -> {
                  if (wallet.balance < grandTotal) {
                    Toast.makeText(
                      context,
                      "Insufficient Nandhi Wallet balance (₹${wallet.balance.toInt()}). Please choose UPI or Online Payment (Razorpay).",
                      Toast.LENGTH_LONG
                    ).show()
                  } else {
                    viewModel.setDraftPaymentMethod("Nandhi Wallet")
                    viewModel.confirmBooking()
                  }
                }
                else -> {
                  Toast.makeText(
                    context,
                    "Selected: Pay at Workshop. Please pay when picking up your vehicle.",
                    Toast.LENGTH_LONG
                  ).show()
                  viewModel.setDraftPaymentMethod("Pay at Workshop")
                  viewModel.confirmBooking()
                }
              }
            },
            enabled = enabledTimeSlots.isNotEmpty(),
            colors = ButtonDefaults.buttonColors(
              containerColor = NandhiRed,
              contentColor = Color.White
            ),
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            modifier = Modifier.testTag("confirm_booking_button")
          ) {
            val isOnlinePay = draftPaymentMethod.contains("Razorpay", ignoreCase = true) ||
              draftPaymentMethod == "Credit / Debit Card Payment" ||
              draftPaymentMethod.startsWith("UPI", ignoreCase = true) ||
              draftPaymentMethod.startsWith("Instant UPI", ignoreCase = true)
            Text(
              if (isOnlinePay) "Pay & Book" else "Confirm Booking",
              fontWeight = FontWeight.Bold,
              color = Color.White,
              maxLines = 1,
              softWrap = false
            )
          }
        }
      }
    }
  ) { innerPadding ->
    LazyColumn(
      modifier = modifier
        .fillMaxSize()
        .padding(innerPadding)
        .background(MaterialTheme.colorScheme.background),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
      // 1. Vehicle Selection
      item {
        Card(
          shape = RoundedCornerShape(14.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(modifier = Modifier.padding(14.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Text("1. Vehicle from Garage", fontWeight = FontWeight.Bold, fontSize = 14.sp)
              TextButton(onClick = { viewModel.openAddVehicleDialog(true) }) {
                Text("+ Add New", color = NandhiRed, fontSize = 12.sp, fontWeight = FontWeight.Bold)
              }
            }

            vehicles.forEach { v ->
              val isSelected = selectedVehicle?.id == v.id
              Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (isSelected) NandhiRedSoft else MaterialTheme.colorScheme.surfaceVariant,
                border = if (isSelected) androidx.compose.foundation.BorderStroke(1.dp, NandhiRed) else null,
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(vertical = 4.dp)
                  .clickable { viewModel.selectVehicle(v.id) }
              ) {
                Row(
                  modifier = Modifier.padding(10.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween
                ) {
                  Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(
                      selected = isSelected,
                      onClick = { viewModel.selectVehicle(v.id) }
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Column {
                      Text("${v.make} ${v.model} (${v.year})", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                      Text("${v.regNumber} • ${v.fuelType.name} • Tyre: ${v.tyreSize}", fontSize = 11.sp, color = AutomotiveGray)
                    }
                  }
                }
              }
            }
          }
        }
      }

      // 2. Selected Services Summary
      item {
        Card(
          shape = RoundedCornerShape(14.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("2. Selected Services (${draftServices.size})", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            draftServices.forEach { svc ->
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(svc.name, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                  Text("~${svc.durationMinutes} mins duration", fontSize = 11.sp, color = AutomotiveGray)
                }
                Text("₹${svc.effectivePrice}", fontWeight = FontWeight.Bold, fontSize = 13.sp)
              }
            }
            HorizontalDivider()
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
              Text("Subtotal", color = AutomotiveGray, fontSize = 13.sp)
              Text("₹$subtotal", fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
          }
        }
      }

      // 3. Date & Time Selection
      item {
        Card(
          shape = RoundedCornerShape(14.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("3. Schedule Date & Slot", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            val dateOptions = listOf("Today", "Tomorrow", "In 2 Days")
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              dateOptions.forEach { d ->
                FilterChip(
                  selected = draftDate.startsWith(d),
                  onClick = { viewModel.setDraftDate(d) },
                  label = { Text(d, maxLines = 1, softWrap = false) }
                )
              }
            }

            Text("Time Slot", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
            if (enabledTimeSlots.isEmpty()) {
              Surface(
                shape = RoundedCornerShape(8.dp),
                color = Color(0xFFFEE2E2),
                modifier = Modifier.fillMaxWidth().testTag("no_enabled_slots_warning")
              ) {
                Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                  Icon(Icons.Default.EventBusy, contentDescription = null, tint = NandhiRed, modifier = Modifier.size(16.dp))
                  Spacer(modifier = Modifier.width(8.dp))
                  Text(
                    "All time slots are currently disabled by this workshop. Please check back later.",
                    fontSize = 11.5.sp,
                    color = NandhiRed,
                    fontWeight = FontWeight.Medium
                  )
                }
              }
            } else {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
              ) {
                enabledTimeSlots.forEach { s ->
                  FilterChip(
                    selected = draftTimeSlot == s,
                    onClick = { viewModel.setDraftTimeSlot(s) },
                    label = { Text(s.substringBefore(" -"), fontSize = 11.sp, maxLines = 1, softWrap = false) }
                  )
                }
              }
            }
          }
        }
      }

      // 4. Doorstep Pickup & Drop
      item {
        Card(
          shape = RoundedCornerShape(14.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(modifier = Modifier.padding(14.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text("4. Doorstep Pickup & Drop", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text(
                  if (workshop.isDoorstepAvailable)
                    "Technician collects vehicle from your address in ${workshop.city.ifBlank { "your area" }}"
                  else
                    "Doorstep pickup is currently unavailable for this workshop",
                  fontSize = 11.5.sp,
                  color = if (workshop.isDoorstepAvailable) AutomotiveGray else Color(0xFFD97706),
                  fontWeight = if (workshop.isDoorstepAvailable) FontWeight.Normal else FontWeight.SemiBold
                )
              }
              Switch(
                checked = draftIsPickup && workshop.isDoorstepAvailable,
                enabled = workshop.isDoorstepAvailable,
                onCheckedChange = {
                  if (workshop.isDoorstepAvailable) {
                    viewModel.setDraftIsPickup(it)
                  }
                }
              )
            }

            if (!workshop.isDoorstepAvailable) {
              Spacer(modifier = Modifier.height(10.dp))
              Surface(
                shape = RoundedCornerShape(8.dp),
                color = Color(0xFFFEF3C7),
                modifier = Modifier.fillMaxWidth()
              ) {
                Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                  Icon(Icons.Default.Storefront, contentDescription = null, tint = Color(0xFFD97706), modifier = Modifier.size(16.dp))
                  Spacer(modifier = Modifier.width(8.dp))
                  Text(
                    "Direct Workshop Visit Only: Please drop off your vehicle directly at ${workshop.address}, ${workshop.locality}${if (workshop.city.isNotBlank()) ", ${workshop.city}" else ""}.",
                    fontSize = 11.5.sp,
                    color = Color(0xFFB45309),
                    fontWeight = FontWeight.Medium
                  )
                }
              }
            } else if (draftIsPickup) {
              Spacer(modifier = Modifier.height(10.dp))
              OutlinedTextField(
                value = draftPickupAddress,
                onValueChange = { viewModel.setDraftPickupAddress(it) },
                label = { Text("Pickup & Drop Address in ${workshop.city.ifBlank { "your city" }}") },
                modifier = Modifier.fillMaxWidth()
              )
            }
          }
        }
      }

      // 5. Notes / Specific Instructions
      item {
        Card(
          shape = RoundedCornerShape(14.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(modifier = Modifier.padding(14.dp)) {
            Text("5. Notes or Vehicle Issues", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedTextField(
              value = draftNotes,
              onValueChange = { viewModel.setDraftNotes(it) },
              placeholder = { Text("e.g. Steering pulling left at 80 km/h, check brake squeak...") },
              minLines = 2,
              modifier = Modifier.fillMaxWidth()
            )
          }
        }
      }

      // 6. Promo Coupon Code (In-App + External Codes)
      item {
        Card(
          shape = RoundedCornerShape(14.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Text("6. Offers & Promo Code", fontWeight = FontWeight.Bold, fontSize = 14.sp)
              if (draftCoupon != null) {
                TextButton(onClick = {
                  viewModel.applyCoupon(null)
                  couponCodeInput = ""
                  couponError = null
                }) {
                  Text("Remove", color = NandhiRed, fontSize = 12.sp)
                }
              }
            }

            if (draftCoupon != null) {
              Surface(
                shape = RoundedCornerShape(8.dp),
                color = StatusGreenBg,
                modifier = Modifier.fillMaxWidth().testTag("applied_coupon_banner")
              ) {
                Row(
                  modifier = Modifier.padding(10.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween
                ) {
                  Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = StatusGreen, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                      "Code '${draftCoupon!!.code}' applied (-₹$discount) • ${draftCoupon!!.title}",
                      fontWeight = FontWeight.Bold,
                      fontSize = 12.sp,
                      color = StatusGreen
                    )
                  }
                }
              }
            } else {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
              ) {
                OutlinedTextField(
                  value = couponCodeInput,
                  onValueChange = {
                    couponCodeInput = it.uppercase()
                    couponError = null
                  },
                  label = { Text("Enter Coupon / External Promo Code") },
                  placeholder = { Text("e.g. NANDHI100, SAVE10, EXT15") },
                  singleLine = true,
                  modifier = Modifier.weight(1f).testTag("coupon_code_input")
                )
                Button(
                  onClick = {
                    val res = viewModel.applyCouponCodeToDraft(couponCodeInput)
                    if (res.isSuccess) {
                      couponError = null
                    } else {
                      couponError = res.exceptionOrNull()?.message ?: "Invalid coupon code"
                    }
                  },
                  enabled = couponCodeInput.isNotBlank(),
                  colors = ButtonDefaults.buttonColors(containerColor = NandhiRed),
                  shape = RoundedCornerShape(10.dp),
                  modifier = Modifier.heightIn(min = 48.dp).testTag("apply_coupon_code_button")
                ) {
                  Text("Apply", fontWeight = FontWeight.Bold, color = Color.White)
                }
              }

              if (couponError != null) {
                Text(couponError!!, color = NandhiRed, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
              }

              Text("Quick Redeem Available Coupons:", fontSize = 11.5.sp, color = AutomotiveGray, fontWeight = FontWeight.Medium)
              // Quick coupon chips
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
              ) {
                availableCoupons.forEach { c ->
                  OutlinedButton(
                    onClick = {
                      couponCodeInput = c.code
                      couponError = null
                      viewModel.applyCoupon(c)
                    },
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                      containerColor = MaterialTheme.colorScheme.surface,
                      contentColor = NandhiRed
                    ),
                    border = androidx.compose.foundation.BorderStroke(1.dp, NandhiRed.copy(alpha = 0.5f)),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier.testTag("quick_coupon_${c.code}")
                  ) {
                    Icon(Icons.Default.LocalOffer, contentDescription = null, tint = NandhiRed, modifier = Modifier.size(12.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("${c.code} (${c.discountPercent}% off)", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = NandhiRed, maxLines = 1, softWrap = false)
                  }
                }
              }
            }
          }
        }
      }

      // 7. Payment Options (Pay at Workshop, UPI Payment with device UPI apps, Online Payment via Razorpay)
      item {
        Card(
          shape = RoundedCornerShape(14.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("7. Payment Options", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            val paymentModes = buildList {
              add("Pay at Workshop" to "Pay by cash, UPI or card directly at workshop after service")
              add("UPI Payment" to "Tap to choose UPI apps installed on your device (GPay, PhonePe, Paytm, BHIM)")
              add("Online Payment (Razorpay)" to "Cards, NetBanking, Wallets & EMI via Razorpay Checkout")
              if (wallet.balance > 0) {
                add("Nandhi Wallet" to "Available balance: ₹${wallet.balance.toInt()}")
              }
            }

            paymentModes.forEach { (mode, desc) ->
              val isSelected = when {
                mode == "Pay at Workshop" -> draftPaymentMethod.startsWith("Pay at Workshop", ignoreCase = true)
                mode == "UPI Payment" -> draftPaymentMethod.startsWith("UPI", ignoreCase = true) || draftPaymentMethod.startsWith("Instant UPI", ignoreCase = true)
                mode == "Online Payment (Razorpay)" -> draftPaymentMethod.contains("Razorpay", ignoreCase = true) || draftPaymentMethod == "Credit / Debit Card Payment"
                else -> draftPaymentMethod == mode
              }
              val isDarkTheme = MaterialTheme.colorScheme.background == AutomotiveBlack || MaterialTheme.colorScheme.surface == AutomotiveDarkCard

              val itemBg = if (isSelected) {
                if (isDarkTheme) Color(0xFF2E1317) else Color(0xFFFFF1F2)
              } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
              }
              val itemBorder = if (isSelected) NandhiRed else AutomotiveBorder.copy(alpha = 0.4f)
              val titleColor = if (isSelected) {
                if (isDarkTheme) Color(0xFFFF8595) else Color(0xFFBE123C)
              } else {
                MaterialTheme.colorScheme.onSurface
              }
              val descColor = if (isSelected) {
                if (isDarkTheme) Color(0xFFF1F5F9) else Color(0xFF1E293B)
              } else {
                AutomotiveGray
              }

              val onSelectMode = {
                viewModel.setDraftPaymentMethod(mode)
                if (mode == "UPI Payment") {
                  showUpiPickerDialog = true
                }
              }

              Surface(
                shape = RoundedCornerShape(12.dp),
                color = itemBg,
                border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, itemBorder),
                modifier = Modifier
                  .fillMaxWidth()
                  .clickable { onSelectMode() }
                  .testTag("payment_method_${mode.take(4)}")
              ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                  Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(
                      selected = isSelected,
                      onClick = onSelectMode,
                      colors = RadioButtonDefaults.colors(
                        selectedColor = NandhiRed,
                        unselectedColor = AutomotiveGray
                      )
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                      Text(
                        text = mode,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = titleColor,
                        maxLines = 1
                      )
                      Spacer(modifier = Modifier.height(3.dp))
                      Text(
                        text = desc,
                        fontSize = 12.sp,
                        fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
                        color = descColor
                      )
                    }
                    if (isSelected) {
                      Spacer(modifier = Modifier.width(6.dp))
                      Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = "Selected",
                        tint = NandhiRed,
                        modifier = Modifier.size(18.dp)
                      )
                    }
                  }

                  // Show detected UPI apps & quick chooser button when UPI Payment is active
                  if (isSelected && mode == "UPI Payment") {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      horizontalArrangement = Arrangement.SpaceBetween,
                      verticalAlignment = Alignment.CenterVertically
                    ) {
                      Text(
                        text = if (installedUpiApps.isNotEmpty())
                          "Available UPI Apps (${installedUpiApps.size}):"
                        else
                          "System UPI Chooser ready at payment",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = titleColor
                      )
                      TextButton(
                        onClick = { showUpiPickerDialog = true },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        modifier = Modifier.testTag("open_upi_apps_picker_btn")
                      ) {
                        Text(
                          if (installedUpiApps.isNotEmpty()) "Change App" else "Check Apps",
                          fontSize = 11.sp,
                          fontWeight = FontWeight.Bold,
                          color = NandhiRed
                        )
                      }
                    }
                    if (installedUpiApps.isNotEmpty()) {
                      Spacer(modifier = Modifier.height(4.dp))
                      Row(
                        modifier = Modifier
                          .fillMaxWidth()
                          .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                      ) {
                        installedUpiApps.forEach { app ->
                          FilterChip(
                            selected = selectedUpiApp?.packageName == app.packageName,
                            onClick = { selectedUpiApp = app },
                            label = { Text(app.appName, fontSize = 11.5.sp, fontWeight = FontWeight.Bold) },
                            leadingIcon = {
                              Icon(Icons.Default.QrCode2, contentDescription = null, modifier = Modifier.size(14.dp))
                            },
                            modifier = Modifier.testTag("upi_app_chip_${app.packageName}")
                          )
                        }
                        FilterChip(
                          selected = selectedUpiApp == null,
                          onClick = { selectedUpiApp = null },
                          label = { Text("All UPI Apps", fontSize = 11.5.sp) }
                        )
                      }
                    }
                  }
                }
              }
            }
          }
        }
      }
    }
  }

  // Device Installed UPI Apps Selection Dialog (Opens immediately when UPI Payment is tapped)
  if (showUpiPickerDialog) {
    AlertDialog(
      onDismissRequest = { showUpiPickerDialog = false },
      title = {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Default.QrCode2, contentDescription = null, tint = NandhiRed)
          Spacer(modifier = Modifier.width(8.dp))
          Text("Choose UPI App on Device", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        }
      },
      text = {
        Column(
          modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Text(
            if (installedUpiApps.isNotEmpty())
              "Detected ${installedUpiApps.size} UPI app(s) installed on this device. Select an app to pay ₹$grandTotal:"
            else
              "No specific UPI app package responded on this device. You can still launch the Android UPI App Chooser or choose another payment option:",
            fontSize = 12.sp,
            color = AutomotiveGray
          )

          LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
            verticalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            items(installedUpiApps, key = { it.packageName }) { app ->
              val isAppSelected = selectedUpiApp?.packageName == app.packageName
              val iconBitmap = remember(app.packageName) { drawableToImageBitmap(app.icon) }
              Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (isAppSelected) NandhiRedSoft else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                border = BorderStroke(if (isAppSelected) 1.5.dp else 1.dp, if (isAppSelected) NandhiRed else AutomotiveBorder.copy(alpha = 0.4f)),
                modifier = Modifier
                  .fillMaxWidth()
                  .clickable { selectedUpiApp = app }
                  .testTag("upi_dialog_app_${app.packageName}")
              ) {
                Row(
                  modifier = Modifier.padding(12.dp),
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  if (iconBitmap != null) {
                    Image(
                      bitmap = iconBitmap,
                      contentDescription = app.appName,
                      modifier = Modifier.size(32.dp).clip(RoundedCornerShape(8.dp))
                    )
                  } else {
                    Box(
                      modifier = Modifier.size(32.dp).clip(CircleShape).background(NandhiRedSoft),
                      contentAlignment = Alignment.Center
                    ) {
                      Icon(Icons.Default.QrCode2, contentDescription = null, tint = NandhiRed, modifier = Modifier.size(18.dp))
                    }
                  }
                  Spacer(modifier = Modifier.width(12.dp))
                  Column(modifier = Modifier.weight(1f)) {
                    Text(app.appName, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text(app.packageName, fontSize = 10.5.sp, color = AutomotiveGray)
                  }
                  RadioButton(selected = isAppSelected, onClick = { selectedUpiApp = app })
                }
              }
            }

            item {
              val isChooserSelected = selectedUpiApp == null
              Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (isChooserSelected) NandhiRedSoft else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                border = BorderStroke(if (isChooserSelected) 1.5.dp else 1.dp, if (isChooserSelected) NandhiRed else AutomotiveBorder.copy(alpha = 0.4f)),
                modifier = Modifier
                  .fillMaxWidth()
                  .clickable { selectedUpiApp = null }
                  .testTag("upi_dialog_system_chooser")
              ) {
                Row(
                  modifier = Modifier.padding(12.dp),
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  Box(
                    modifier = Modifier.size(32.dp).clip(CircleShape).background(StatusBlueBg),
                    contentAlignment = Alignment.Center
                  ) {
                    Icon(Icons.Default.Apps, contentDescription = null, tint = StatusBlue, modifier = Modifier.size(18.dp))
                  }
                  Spacer(modifier = Modifier.width(12.dp))
                  Column(modifier = Modifier.weight(1f)) {
                    Text("System UPI App Chooser", fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                    Text("Let Android display all compatible UPI apps", fontSize = 11.sp, color = AutomotiveGray)
                  }
                  RadioButton(selected = isChooserSelected, onClick = { selectedUpiApp = null })
                }
              }
            }
          }
        }
      },
      confirmButton = {
        Button(
          onClick = { showUpiPickerDialog = false },
          colors = ButtonDefaults.buttonColors(containerColor = NandhiRed, contentColor = Color.White),
          modifier = Modifier.testTag("upi_dialog_confirm_app_btn")
        ) {
          Text(
            selectedUpiApp?.let { "Use ${it.appName}" } ?: "Confirm UPI Option",
            color = Color.White,
            fontWeight = FontWeight.Bold
          )
        }
      },
      dismissButton = {
        TextButton(onClick = { showUpiPickerDialog = false }) { Text("Close") }
      }
    )
  }

  if (showVehicleRequiredDialog) {
    AlertDialog(
      onDismissRequest = { showVehicleRequiredDialog = false },
      title = {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Default.WarningAmber, contentDescription = null, tint = NandhiRed)
          Spacer(modifier = Modifier.width(8.dp))
          Text("Vehicle Required", fontWeight = FontWeight.Bold)
        }
      },
      text = {
        Text("Add your car or two-wheeler to schedule services and track reminders.")
      },
      confirmButton = {
        Button(
          onClick = {
            showVehicleRequiredDialog = false
            viewModel.openAddVehicleDialog(true)
          },
          colors = ButtonDefaults.buttonColors(containerColor = NandhiRed)
        ) {
          Text("+ Add Vehicle")
        }
      },
      dismissButton = {
        TextButton(onClick = { showVehicleRequiredDialog = false }) {
          Text("Cancel")
        }
      }
    )
  }

  if (showNoServiceDialog) {
    AlertDialog(
      onDismissRequest = { showNoServiceDialog = false },
      title = { Text("Service Required", fontWeight = FontWeight.Bold) },
      text = { Text("Please select at least one service.") },
      confirmButton = {
        Button(
          onClick = { showNoServiceDialog = false },
          colors = ButtonDefaults.buttonColors(containerColor = NandhiRed)
        ) {
          Text("OK")
        }
      }
    )
  }
}

private fun drawableToImageBitmap(drawable: Drawable?): ImageBitmap? {
  if (drawable == null) return null
  return try {
    val width = drawable.intrinsicWidth.takeIf { it > 0 } ?: 96
    val height = drawable.intrinsicHeight.takeIf { it > 0 } ?: 96
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    drawable.setBounds(0, 0, canvas.width, canvas.height)
    drawable.draw(canvas)
    bitmap.asImageBitmap()
  } catch (_: Exception) {
    null
  }
}
