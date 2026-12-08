package com.example.ui.screens.customer

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.res.painterResource
import com.example.R
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.*
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.ui.viewmodel.NandhiViewModel
import com.example.ui.viewmodel.Screen

@Composable
fun CustomerHomeScreen(
  viewModel: NandhiViewModel,
  modifier: Modifier = Modifier
) {
  val selectedVehicle by viewModel.selectedVehicle.collectAsState()
  val categories by viewModel.categories.collectAsState()
  val workshops by viewModel.customerVisibleWorkshops.collectAsState()
  val activeBooking by viewModel.activeBooking.collectAsState()
  val reminders by viewModel.reminders.collectAsState()
  val bookings by viewModel.bookings.collectAsState()
  val currentLocation by viewModel.currentLocation.collectAsState()
  val broadcastNotifications by viewModel.broadcastNotifications.collectAsState()
  val dismissedBroadcastIds by viewModel.dismissedBroadcastIds.collectAsState()
  val shownBroadcastPopupIds by viewModel.shownBroadcastPopupIds.collectAsState()
  var popupBroadcast by remember { mutableStateOf<BroadcastNotification?>(null) }
  val approvedWorkshopOffers = remember(workshops) {
    workshops.flatMap { ws ->
      ws.offers
        .filter { it.status == ApprovalStatus.APPROVED && it.isActive }
        .map { offer -> ws to offer }
    }
  }

  LaunchedEffect(broadcastNotifications, dismissedBroadcastIds, shownBroadcastPopupIds) {
    if (popupBroadcast == null) {
      val next = broadcastNotifications.firstOrNull { bc ->
        val scopedKey = "${UserRole.CUSTOMER.name}_${bc.id}"
        scopedKey !in dismissedBroadcastIds &&
          scopedKey !in shownBroadcastPopupIds &&
          bc.id !in dismissedBroadcastIds &&
          (bc.targetAudience == BroadcastAudience.CUSTOMERS_ONLY || bc.targetAudience == BroadcastAudience.ALL_USERS)
      }
      if (next != null) {
        viewModel.markBroadcastPopupShown("${UserRole.CUSTOMER.name}_${next.id}")
        popupBroadcast = next
      }
    }
  }

  // Urgent warning automatically disappears once the mentioned service is done, or if closed/dismissed
  val urgentReminder = reminders.firstOrNull { rem ->
    if (!rem.isUrgent || rem.isDismissed) return@firstOrNull false
    val isServiceCompleted = bookings.any { b ->
      val isFinished = b.status == BookingStatus.SERVICE_COMPLETED ||
                       b.status == BookingStatus.READY_FOR_PICKUP ||
                       b.status == BookingStatus.DELIVERED
      val isTargetVehicle = b.vehicle.id == rem.vehicleId ||
                            b.vehicle.model.contains(rem.vehicleName, ignoreCase = true) ||
                            rem.vehicleName.contains(b.vehicle.model, ignoreCase = true)
      if (isFinished && isTargetVehicle) {
        when (rem.type) {
          ReminderType.WHEEL_ALIGNMENT -> b.services.any {
            it.categoryId == "cat_align" ||
            it.name.contains("alignment", ignoreCase = true) ||
            it.name.contains("balancing", ignoreCase = true)
          }
          ReminderType.ENGINE_OIL -> b.services.any {
            it.categoryId == "cat_service" ||
            it.name.contains("oil", ignoreCase = true) ||
            it.name.contains("periodic", ignoreCase = true)
          }
          ReminderType.BATTERY_CHECK -> b.services.any {
            it.categoryId == "cat_battery" ||
            it.name.contains("battery", ignoreCase = true)
          }
          ReminderType.BRAKE_PADS -> b.services.any {
            it.name.contains("brake", ignoreCase = true)
          }
          ReminderType.AC_DISINFECTION -> b.services.any {
            it.categoryId == "cat_ac" ||
            it.name.contains("ac", ignoreCase = true)
          }
          ReminderType.TYRE_ROTATION -> b.services.any {
            it.categoryId == "cat_tyres" ||
            it.name.contains("tyre", ignoreCase = true)
          }
          ReminderType.POLLUTION_CERTIFICATE -> b.services.any {
            it.name.contains("puc", ignoreCase = true) ||
            it.name.contains("pollution", ignoreCase = true)
          }
          ReminderType.INSURANCE_RENEWAL -> b.services.any {
            it.name.contains("insurance", ignoreCase = true)
          }
        }
      } else false
    }
    !isServiceCompleted
  }

  var localSearchText by remember { mutableStateOf("") }

  val trimmedQuery = localSearchText.trim()
  val matchingWorkshops = remember(trimmedQuery, workshops) {
    if (trimmedQuery.isBlank()) emptyList()
    else workshops.filter { ws ->
      ws.name.contains(trimmedQuery, ignoreCase = true) ||
        ws.locality.contains(trimmedQuery, ignoreCase = true) ||
        ws.city.contains(trimmedQuery, ignoreCase = true) ||
        ws.address.contains(trimmedQuery, ignoreCase = true)
    }
  }
  val matchingServices = remember(trimmedQuery, workshops) {
    if (trimmedQuery.isBlank()) emptyList()
    else workshops.flatMap { ws ->
      ws.services
        .filter { svc ->
          svc.name.contains(trimmedQuery, ignoreCase = true) ||
            svc.description.contains(trimmedQuery, ignoreCase = true)
        }
        .map { svc -> ws to svc }
    }.take(10)
  }

  LazyColumn(
    modifier = modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background),
    contentPadding = PaddingValues(bottom = 90.dp)
  ) {
    // 1. Digital Vehicle Passport / Connected Garage Card
    item {
      Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        shadowElevation = 2.dp,
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 6.dp)
          .clickable { viewModel.navigateTo(Screen.Garage) }
          .testTag("vehicle_selector_chip")
      ) {
        Column(modifier = Modifier.padding(14.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.weight(1f)
            ) {
              Box(
                modifier = Modifier
                  .size(38.dp)
                  .clip(CircleShape)
                  .background(Brush.linearGradient(listOf(NandhiRed, Color(0xFF990008)))),
                contentAlignment = Alignment.Center
              ) {
                Icon(
                  imageVector = Icons.Default.DirectionsCar,
                  contentDescription = null,
                  tint = Color.White,
                  modifier = Modifier.size(20.dp)
                )
              }
              Spacer(modifier = Modifier.width(10.dp))
              Column {
                Text(
                  text = selectedVehicle?.let { "${it.make} ${it.model}" } ?: "Select Vehicle",
                  style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, fontSize = 14.sp)
                )
                Text(
                  text = "${selectedVehicle?.year ?: "2024"} • ${selectedVehicle?.fuelType?.name ?: "PETROL"} • ${selectedVehicle?.tyreSize ?: "215/60 R17"}",
                  style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp, color = AutomotiveGray)
                )
              }
            }

            HsrpNumberPlate(
              regNumber = selectedVehicle?.regNumber ?: "TN 38 AB 1234",
              modifier = Modifier.testTag("home_hsrp_plate")
            )
          }

          Spacer(modifier = Modifier.height(10.dp))
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
          Spacer(modifier = Modifier.height(8.dp))

          // Live Telemetry / Health Badges
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Row(
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              verticalAlignment = Alignment.CenterVertically
            ) {
              Surface(
                shape = RoundedCornerShape(6.dp),
                color = StatusGreenBg,
                border = BorderStroke(0.8.dp, StatusGreen.copy(alpha = 0.3f))
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = StatusGreen, modifier = Modifier.size(11.dp))
                  Spacer(modifier = Modifier.width(3.dp))
                  Text("Insurance Active", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = StatusGreen)
                }
              }

              Surface(
                shape = RoundedCornerShape(6.dp),
                color = StatusBlueBg,
                border = BorderStroke(0.8.dp, StatusBlue.copy(alpha = 0.3f))
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  Icon(Icons.Default.CloudQueue, contentDescription = null, tint = StatusBlue, modifier = Modifier.size(11.dp))
                  Spacer(modifier = Modifier.width(3.dp))
                  Text("PUC Valid", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = StatusBlue)
                }
              }
            }

            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier
                .clickable { viewModel.navigateTo(Screen.MaintenanceReminders) }
                .testTag("reminders_button")
            ) {
              Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = NandhiRed, modifier = Modifier.size(14.dp))
              Spacer(modifier = Modifier.width(4.dp))
              Text(
                "Reminders",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, color = NandhiRed, fontSize = 11.5.sp)
              )
              Icon(Icons.Default.ChevronRight, contentDescription = null, tint = NandhiRed, modifier = Modifier.size(14.dp))
            }
          }
        }
      }
    }

    // 2. Urgent Reminder Alert Banner (if any)
    if (urgentReminder != null) {
      item {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = Color(0xFFFFFBEB),
          border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFFDE68A)),
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .testTag("urgent_warning_banner")
        ) {
          Row(
            modifier = Modifier.padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            Icon(
              Icons.Default.Warning,
              contentDescription = "Warning",
              tint = StatusOrange,
              modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(
              modifier = Modifier
                .weight(1f)
                .clickable { viewModel.navigateTo(Screen.MaintenanceReminders) }
            ) {
              Text(
                urgentReminder.title,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, color = Color(0xFF92400E))
              )
              Text(
                urgentReminder.dueInfo,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp, color = Color(0xFFB45309))
              )
            }
            Spacer(modifier = Modifier.width(4.dp))
            TextButton(
              onClick = { viewModel.navigateTo(Screen.MaintenanceReminders) },
              contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
            ) {
              Text("Service", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, color = NandhiRed))
            }
            IconButton(
              onClick = { viewModel.dismissReminder(urgentReminder.id) },
              modifier = Modifier
                .size(36.dp)
                .testTag("close_warning_banner_button")
            ) {
              Icon(
                Icons.Default.Close,
                contentDescription = "Close Warning",
                tint = Color(0xFF92400E),
                modifier = Modifier.size(18.dp)
              )
            }
          }
        }
      }
    }

    // Broadcast notifications are shown once as a first-open popup instead of repeating inline banners.

    // 3. Search Bar (Compact Single-Row matching Image 1)
    item {
      Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
        NandhiSingleRowSearchBar(
          query = localSearchText,
          onQueryChange = {
            localSearchText = it
            viewModel.setSearchQuery(it)
          },
          placeholderText = "Search workshop name, 3D alignment, tyres, wash...",
          onFilterClick = { viewModel.navigateTo(Screen.WorkshopExplore) },
          modifier = Modifier.testTag("home_search_input")
        )
      }
    }

    // 3a. Active Search Results Card (Workshops & Services inline)
    if (trimmedQuery.isNotBlank()) {
      item {
        Card(
          shape = RoundedCornerShape(16.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(1.dp, NandhiRed.copy(alpha = 0.35f)),
          elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .testTag("home_search_results_card")
        ) {
          Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Text(
                "Results for \"$trimmedQuery\"",
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                color = NandhiRed
              )
              TextButton(
                onClick = {
                  localSearchText = ""
                  viewModel.setSearchQuery("")
                },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
              ) {
                Text("Clear", fontSize = 12.sp, fontWeight = FontWeight.Bold)
              }
            }

            if (matchingWorkshops.isEmpty() && matchingServices.isEmpty()) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
              ) {
                Icon(Icons.Default.SearchOff, contentDescription = null, tint = AutomotiveGray, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                  "No matching workshops or services in $currentLocation. Try searching another keyword or browse Find Care.",
                  fontSize = 12.sp,
                  color = AutomotiveGray
                )
              }
            }

            if (matchingWorkshops.isNotEmpty()) {
              Text("Matching Workshops (${matchingWorkshops.size})", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = AutomotiveGray)
              matchingWorkshops.forEach { ws ->
                Surface(
                  shape = RoundedCornerShape(10.dp),
                  color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                  modifier = Modifier
                    .fillMaxWidth()
                    .clickable { viewModel.openWorkshop(ws) }
                    .testTag("search_result_workshop_${ws.id}")
                ) {
                  Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                  ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                      WorkshopLogoBadge(
                        logoBase64 = ws.logoBase64,
                        workshopName = ws.name,
                        size = 34.dp,
                        shape = RoundedCornerShape(8.dp)
                      )
                      Spacer(modifier = Modifier.width(10.dp))
                      Column {
                        Text(ws.name, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${ws.locality}, ${ws.city} • ★ ${ws.rating} • Starts ₹${ws.startingPrice}", fontSize = 11.sp, color = AutomotiveGray)
                      }
                    }
                    Icon(Icons.Default.ChevronRight, contentDescription = "Open workshop", tint = NandhiRed)
                  }
                }
              }
            }

            if (matchingServices.isNotEmpty()) {
              Text("Matching Services (${matchingServices.size})", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = AutomotiveGray)
              matchingServices.forEach { (ws, svc) ->
                Surface(
                  shape = RoundedCornerShape(10.dp),
                  color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                  modifier = Modifier
                    .fillMaxWidth()
                    .clickable { viewModel.openWorkshop(ws) }
                    .testTag("search_result_service_${svc.id}")
                ) {
                  Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                  ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                      Text(svc.name, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                      Text("${ws.name} • ${ws.city} • ~${svc.durationMinutes} mins", fontSize = 11.sp, color = AutomotiveGray, maxLines = 1, overflow = TextOverflow.Ellipsis)
                      Text("₹${svc.effectivePrice}", fontWeight = FontWeight.ExtraBold, fontSize = 12.5.sp, color = NandhiRed)
                    }
                    Button(
                      onClick = { viewModel.startBookingWithService(ws, svc) },
                      colors = ButtonDefaults.buttonColors(containerColor = NandhiRed),
                      shape = RoundedCornerShape(8.dp),
                      contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                      modifier = Modifier.testTag("search_book_service_${svc.id}")
                    ) {
                      Text("Book", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, softWrap = false)
                    }
                  }
                }
              }
            }
          }
        }
      }
    }

    // 4. Overhauled Automotive Hero Banner Card
    item {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 6.dp)
          .clip(RoundedCornerShape(22.dp))
          .background(
            Brush.linearGradient(
              colors = listOf(Color(0xFF0F1116), Color(0xFF26080B), Color(0xFF3D070D))
            )
          )
          .border(
            1.2.dp,
            Brush.horizontalGradient(
              listOf(NandhiRed, Color(0xFF8B121A), Color(0x33E50914))
            ),
            RoundedCornerShape(22.dp)
          )
          .clickable { viewModel.navigateTo(Screen.OffersRewards) }
          .padding(18.dp)
      ) {
        // Decorative 3D Emblem with Ambient Radial Glow
        Box(
          modifier = Modifier
            .align(Alignment.TopEnd)
            .offset(x = 10.dp, y = (-6).dp)
            .size(110.dp)
        ) {
          Box(
            modifier = Modifier
              .size(90.dp)
              .align(Alignment.Center)
              .clip(CircleShape)
              .background(
                Brush.radialGradient(
                  listOf(NandhiRed.copy(alpha = 0.35f), Color.Transparent)
                )
              )
          )
          Image(
            painter = painterResource(id = R.drawable.nandhi_logo_3d),
            contentDescription = null,
            contentScale = androidx.compose.ui.layout.ContentScale.Fit,
            modifier = Modifier
              .size(85.dp)
              .align(Alignment.Center)
          )
        }

        Column(modifier = Modifier.fillMaxWidth(0.85f)) {
          // Festival Special Badge
          Surface(
            shape = RoundedCornerShape(8.dp),
            color = NandhiRed,
            shadowElevation = 3.dp
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
              verticalAlignment = Alignment.CenterVertically
            ) {
              Icon(
                imageVector = Icons.Default.AutoAwesome,
                contentDescription = null,
                tint = RatingGold,
                modifier = Modifier.size(12.dp)
              )
              Spacer(modifier = Modifier.width(4.dp))
              Text(
                "FESTIVAL SPECIAL • NANDHI100",
                style = MaterialTheme.typography.labelSmall.copy(
                  fontWeight = FontWeight.Black,
                  color = Color.White,
                  fontSize = 10.sp,
                  letterSpacing = 0.4.sp
                )
              )
            }
          }

          Spacer(modifier = Modifier.height(10.dp))
          Text(
            text = "3D Wheel Alignment &\nLaser Balancing Combo",
            style = MaterialTheme.typography.titleMedium.copy(
              fontWeight = FontWeight.ExtraBold,
              color = Color.White,
              fontSize = 18.5.sp,
              lineHeight = 23.sp
            )
          )

          Spacer(modifier = Modifier.height(8.dp))

          // Perk Highlights
          Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            Surface(
              shape = RoundedCornerShape(6.dp),
              color = Color(0x33FFFFFF)
            ) {
              Text(
                "⚡ Flat ₹150 OFF",
                style = MaterialTheme.typography.labelSmall.copy(color = Color(0xFFFFD1D4), fontWeight = FontWeight.Bold, fontSize = 10.5.sp),
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
              )
            }
            Surface(
              shape = RoundedCornerShape(6.dp),
              color = Color(0x33FFFFFF)
            ) {
              Text(
                "💨 Free Nitrogen Fill",
                style = MaterialTheme.typography.labelSmall.copy(color = Color(0xFFD1FAE5), fontWeight = FontWeight.Bold, fontSize = 10.5.sp),
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
              )
            }
          }

          Spacer(modifier = Modifier.height(14.dp))
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            Button(
              onClick = {
                viewModel.selectCategory("cat_align")
                viewModel.navigateTo(Screen.WorkshopExplore)
              },
              colors = ButtonDefaults.buttonColors(
                containerColor = NandhiRed,
                contentColor = Color.White
              ),
              shape = RoundedCornerShape(12.dp),
              elevation = ButtonDefaults.buttonElevation(defaultElevation = 3.dp),
              contentPadding = PaddingValues(horizontal = 16.dp, vertical = 7.dp),
              modifier = Modifier.testTag("hero_book_offer_button")
            ) {
              Text("Book Offer", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1, softWrap = false)
              Spacer(modifier = Modifier.width(4.dp))
              Icon(Icons.Default.ArrowForward, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
            }

            OutlinedButton(
              onClick = { viewModel.openEmergencyDialog(true) },
              shape = RoundedCornerShape(12.dp),
              colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
              border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.5f)),
              contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp)
            ) {
              Icon(Icons.Default.Phone, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
              Spacer(modifier = Modifier.width(4.dp))
              Text("24/7 Breakdown", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
            }
          }
        }
      }
    }

    // 5. Gemini AI Vehicle Diagnostic & Technical Advisor Card
    item {
      Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.2.dp, Brush.horizontalGradient(listOf(NandhiRed.copy(alpha = 0.7f), Color(0xFF6366F1)))),
        shadowElevation = 2.dp,
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 6.dp)
          .clickable { viewModel.navigateTo(Screen.AiDiagnostics) }
          .testTag("home_gemini_ai_card")
      ) {
        Row(
          modifier = Modifier.padding(14.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Box(
            modifier = Modifier
              .size(46.dp)
              .clip(CircleShape)
              .background(
                Brush.linearGradient(
                  listOf(NandhiRed, Color(0xFF4F46E5))
                )
              ),
            contentAlignment = Alignment.Center
          ) {
            Icon(
              Icons.Default.AutoAwesome,
              contentDescription = "Gemini AI",
              tint = Color.White,
              modifier = Modifier.size(24.dp)
            )
          }

          Spacer(modifier = Modifier.width(12.dp))

          Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Text(
                "Gemini AI Diagnostics",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, fontSize = 14.5.sp)
              )
              Spacer(modifier = Modifier.width(6.dp))
              Surface(
                shape = RoundedCornerShape(4.dp),
                color = NandhiRed.copy(alpha = 0.12f)
              ) {
                Text(
                  "NEW",
                  style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 9.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = NandhiRed
                  ),
                  modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                )
              }
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
              "Describe vehicle symptoms or scan warning lights for instant causes & repair estimates.",
              style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp, color = AutomotiveGray),
              maxLines = 2
            )
          }

          Spacer(modifier = Modifier.width(8.dp))

          FilledTonalButton(
            onClick = { viewModel.navigateTo(Screen.AiDiagnostics) },
            shape = RoundedCornerShape(10.dp),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
            colors = ButtonDefaults.filledTonalButtonColors(
              containerColor = NandhiRed.copy(alpha = 0.1f),
              contentColor = NandhiRed
            )
          ) {
            Text("Scan", fontWeight = FontWeight.Bold, fontSize = 12.sp)
            Spacer(modifier = Modifier.width(2.dp))
            Icon(Icons.Default.ChevronRight, contentDescription = null, modifier = Modifier.size(16.dp))
          }
        }
      }
    }

    // 5b. Nandhi Online Automotive Shop Card
    item {
      Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
        shadowElevation = 2.dp,
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 6.dp)
          .clickable { viewModel.navigateTo(Screen.ShopHome) }
          .testTag("home_nandhi_shop_card")
      ) {
        Row(
          modifier = Modifier.padding(14.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Box(
            modifier = Modifier
              .size(46.dp)
              .clip(CircleShape)
              .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
          ) {
            Icon(
              Icons.Default.Storefront,
              contentDescription = "Nandhi Shop",
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(24.dp)
            )
          }
          Spacer(modifier = Modifier.width(12.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              "Nandhi Auto Store",
              style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, fontSize = 14.5.sp)
            )
            Text(
              "Genuine spares, engine oils, batteries & accessories with GST billing",
              style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 2
            )
          }
          Spacer(modifier = Modifier.width(8.dp))
          FilledTonalButton(
            onClick = { viewModel.navigateTo(Screen.ShopHome) },
            shape = RoundedCornerShape(10.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            modifier = Modifier.heightIn(min = 48.dp)
          ) {
            Text("Shop", fontWeight = FontWeight.Bold, fontSize = 12.sp)
            Spacer(modifier = Modifier.width(2.dp))
            Icon(Icons.Default.ChevronRight, contentDescription = null, modifier = Modifier.size(16.dp))
          }
        }
      }
    }

    // 6. Active Live Booking Tracker Widget (if any)
    if (activeBooking != null) {
      item {
        LiveServiceTrackingCard(
          booking = activeBooking!!,
          onOpenTracking = { viewModel.openBookingDetails(activeBooking!!) },
          modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
        )
      }
    }

    // 6. Category Shortcuts Grid
    item {
      Column(modifier = Modifier.padding(top = 14.dp)) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Text(
            "Service Categories",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontSize = 17.sp)
          )
          TextButton(onClick = { viewModel.navigateTo(Screen.WorkshopExplore) }) {
            Text("View All", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, color = NandhiRed))
          }
        }

        // 3x3 Grid matching Image 2 visual direction
        Column(
          modifier = Modifier.padding(horizontal = 16.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          categories.chunked(3).forEach { rowList ->
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
              rowList.forEach { cat ->
                ServiceCategoryCard(
                  category = cat,
                  onClick = {
                    viewModel.selectCategory(cat.id)
                    viewModel.navigateTo(Screen.WorkshopExplore)
                  },
                  modifier = Modifier
                    .weight(1f)
                    .testTag("category_item_${cat.id}")
                )
              }
              // Fill remaining spaces if row has fewer items
              if (rowList.size < 3) {
                repeat(3 - rowList.size) {
                  Spacer(modifier = Modifier.weight(1f))
                }
              }
            }
          }
        }
      }
    }

    // 7. Top-Rated & Nearby Workshops Section
    item {
      Column(modifier = Modifier.padding(top = 22.dp)) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              "Top Rated Workshops",
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontSize = 17.sp)
            )
            Text(
              "Verified centres nearby with upfront pricing",
              style = MaterialTheme.typography.bodySmall.copy(color = AutomotiveGray, fontSize = 12.sp)
            )
          }
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
          ) {
            FilledTonalButton(
              onClick = { viewModel.openMapExplore() },
              shape = RoundedCornerShape(10.dp),
              contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
              modifier = Modifier
                .defaultMinSize(minHeight = 48.dp)
                .testTag("home_nearby_map_button")
            ) {
              Icon(
                imageVector = Icons.Default.Map,
                contentDescription = "Open nearby service centers map",
                modifier = Modifier.size(16.dp)
              )
              Spacer(modifier = Modifier.width(4.dp))
              Text(
                text = "Map View",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                maxLines = 1,
                softWrap = false
              )
            }
            TextButton(onClick = { viewModel.navigateTo(Screen.WorkshopExplore) }) {
              Text("See All", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, color = NandhiRed))
            }
          }
        }

        Spacer(modifier = Modifier.height(8.dp))

        LazyRow(
          contentPadding = PaddingValues(horizontal = 16.dp),
          horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
          items(workshops) { ws ->
            WorkshopCardHorizontal(
              workshop = ws,
              onClick = { viewModel.openWorkshop(ws) },
              onBookNow = { viewModel.startBookingFlow(ws) }
            )
          }
        }
      }
    }

    // 7b. Live Workshop Pushed Offers & Deals
    if (approvedWorkshopOffers.isNotEmpty()) {
      item {
        Column(modifier = Modifier.padding(top = 18.dp, bottom = 6.dp)) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Column {
              Text(
                "Workshop Offers & Deals",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontSize = 17.sp)
              )
              Text(
                "Exclusive verified deals pushed by workshops",
                style = MaterialTheme.typography.bodySmall.copy(color = AutomotiveGray, fontSize = 12.sp)
              )
            }
            TextButton(onClick = { viewModel.navigateTo(Screen.OffersRewards) }) {
              Text("All Offers", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, color = NandhiRed))
            }
          }

          Spacer(modifier = Modifier.height(8.dp))

          LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
          ) {
            items(approvedWorkshopOffers) { (ws, offer) ->
              Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, NandhiRed.copy(alpha = 0.4f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier
                  .width(245.dp)
                  .clickable { viewModel.openWorkshop(ws) }
                  .testTag("home_workshop_offer_${offer.id}")
              ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    Surface(shape = RoundedCornerShape(6.dp), color = NandhiRed) {
                      Text(
                        "${offer.discountPercent}% OFF",
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                      )
                    }
                    Text(ws.city, fontSize = 10.5.sp, color = AutomotiveGray, maxLines = 1)
                  }
                  Text(offer.title, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                  Text("${ws.name} • ${offer.applicableServiceName}", fontSize = 11.5.sp, color = AutomotiveGray, maxLines = 1, overflow = TextOverflow.Ellipsis)
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                      Text(
                        "₹${offer.originalPrice}",
                        fontSize = 11.5.sp,
                        color = AutomotiveGray,
                        textDecoration = TextDecoration.LineThrough
                      )
                      Text(
                        "₹${offer.offerPrice}",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = NandhiRed
                      )
                    }
                    FilledTonalButton(
                      onClick = { viewModel.openWorkshop(ws) },
                      shape = RoundedCornerShape(8.dp),
                      contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                      colors = ButtonDefaults.filledTonalButtonColors(containerColor = NandhiRedSoft, contentColor = NandhiRed)
                    ) {
                      Text("Grab Offer", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    }
                  }
                }
              }
            }
          }
        }
      }
    }

    // 8. 24/7 Emergency Breakdown Assistance Hotline Card
    item {
      Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color(0xFF13151A),
        border = BorderStroke(1.2.dp, Brush.horizontalGradient(listOf(NandhiRed, Color(0xFFD97706)))),
        shadowElevation = 3.dp,
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 6.dp)
          .clickable { viewModel.openEmergencyDialog(true) }
          .testTag("home_emergency_banner")
      ) {
        Row(
          modifier = Modifier.padding(14.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Box(
            modifier = Modifier
              .size(46.dp)
              .clip(CircleShape)
              .background(Brush.radialGradient(listOf(NandhiRed, Color(0xFF780A10)))),
            contentAlignment = Alignment.Center
          ) {
            Icon(
              imageVector = Icons.Default.Sos,
              contentDescription = "Emergency Assistance",
              tint = Color.White,
              modifier = Modifier.size(24.dp)
            )
          }

          Spacer(modifier = Modifier.width(12.dp))

          Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Text(
                "24/7 Breakdown & Towing",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Black, color = Color.White, fontSize = 14.sp)
              )
              Spacer(modifier = Modifier.width(6.dp))
              Surface(
                shape = RoundedCornerShape(4.dp),
                color = NandhiRed
              ) {
                Text(
                  "LIVE",
                  fontSize = 8.5.sp,
                  fontWeight = FontWeight.Black,
                  color = Color.White,
                  modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                )
              }
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
              "Instant puncture fix, battery jumpstart & tow rescue across ${currentLocation.substringAfterLast(",").trim().ifBlank { "Tamil Nadu" }} & highways.",
              style = MaterialTheme.typography.bodySmall.copy(color = Color(0xFF94A3B8), fontSize = 11.sp),
              maxLines = 2
            )
          }

          Spacer(modifier = Modifier.width(8.dp))

          IconButton(
            onClick = { viewModel.openEmergencyDialog(true) },
            modifier = Modifier
              .size(38.dp)
              .clip(CircleShape)
              .background(NandhiRed)
          ) {
            Icon(Icons.Default.PhoneInTalk, contentDescription = "Call SOS", tint = Color.White, modifier = Modifier.size(18.dp))
          }
        }
      }
    }

    // 9. Why NandhiApp Trust Card
    item {
      Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 14.dp),
        tonalElevation = 1.dp
      ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = NandhiRed, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("The NandhiApp Guarantee", fontWeight = FontWeight.Bold, fontSize = 15.sp)
          }
          Text(
            "Every workshop is physically audited for equipment calibration, technician skill, and transparent billing.",
            style = MaterialTheme.typography.bodySmall.copy(color = AutomotiveGray)
          )

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            TrustPill("Zero Hidden Costs", Icons.Default.CheckCircle)
            TrustPill("Live Job Tracking", Icons.Default.Visibility)
            TrustPill("Digital Invoices", Icons.Default.Receipt)
          }
        }
      }
    }
  }

  // First-App-Open Broadcast Popup (Dismisses permanently across screen changes & restarts)
  if (popupBroadcast != null) {
    val bc = popupBroadcast!!
    val scopedKey = "${UserRole.CUSTOMER.name}_${bc.id}"
    AlertDialog(
      onDismissRequest = {
        viewModel.dismissBroadcast(scopedKey)
        popupBroadcast = null
      },
      title = {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Default.Campaign, contentDescription = null, tint = StatusBlue, modifier = Modifier.size(22.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text(bc.title, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        }
      },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("NANDHI UPDATE • ${bc.category.display}", fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold, color = StatusBlue)
          Text(bc.message, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface)
          if (!bc.promoCode.isNullOrBlank()) {
            Surface(shape = RoundedCornerShape(6.dp), color = NandhiRedSoft) {
              Text(
                "Promo Code: ${bc.promoCode}",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = NandhiRed,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
              )
            }
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            viewModel.dismissBroadcast(scopedKey)
            popupBroadcast = null
          },
          colors = ButtonDefaults.buttonColors(containerColor = NandhiRed, contentColor = Color.White),
          modifier = Modifier.testTag("customer_broadcast_popup_close")
        ) {
          Text("Got It", color = Color.White, fontWeight = FontWeight.Bold)
        }
      }
    )
  }
}

@Composable
private fun CategoryGridItem(
  category: ServiceCategory,
  modifier: Modifier = Modifier
) {
  Surface(
    shape = RoundedCornerShape(14.dp),
    color = MaterialTheme.colorScheme.surface,
    tonalElevation = 2.dp,
    shadowElevation = 1.dp,
    modifier = modifier.height(98.dp)
  ) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(8.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center
    ) {
      Box(
        modifier = Modifier
          .size(36.dp)
          .clip(CircleShape)
          .background(NandhiRedSoft),
        contentAlignment = Alignment.Center
      ) {
        CategoryIcon(iconName = category.iconName, modifier = Modifier.size(20.dp))
      }
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = category.name,
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 10.5.sp),
        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis
      )
      Text(
        text = "From ₹${category.startingPrice}",
        style = MaterialTheme.typography.labelSmall.copy(color = AutomotiveGray, fontSize = 9.sp)
      )
    }
  }
}

@Composable
fun WorkshopCardHorizontal(
  workshop: Workshop,
  onClick: () -> Unit,
  onBookNow: () -> Unit
) {
  Card(
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
    elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
    modifier = Modifier
      .width(265.dp)
      .clickable { onClick() }
      .testTag("workshop_card_${workshop.id}")
  ) {
    Column(modifier = Modifier.padding(14.dp)) {
      // Header: Logo, Name & verified
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        WorkshopLogoBadge(
          logoBase64 = workshop.logoBase64,
          workshopName = workshop.name,
          size = 42.dp,
          shape = RoundedCornerShape(10.dp)
        )

        Column(modifier = Modifier.weight(1f)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
              text = workshop.name,
              style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, fontSize = 14.sp),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
            if (workshop.isVerified) {
              Spacer(modifier = Modifier.width(4.dp))
              Icon(
                imageVector = Icons.Default.CheckCircle,
                contentDescription = "Verified Workshop",
                tint = Color(0xFF2563EB),
                modifier = Modifier.size(14.dp)
              )
            }
          }
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Place, contentDescription = null, tint = NandhiRed, modifier = Modifier.size(11.dp))
            Spacer(modifier = Modifier.width(2.dp))
            Text(
              text = "${workshop.locality} • ${workshop.distanceKm} km",
              style = MaterialTheme.typography.bodySmall.copy(color = AutomotiveGray, fontSize = 11.sp),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(8.dp))

      // Doorstep service badge & Rating
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        DoorstepStatusBadge(isAvailable = workshop.isDoorstepAvailable)

        Surface(
          shape = RoundedCornerShape(6.dp),
          color = Color(0xFFFEF3C7)
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            Icon(Icons.Default.Star, contentDescription = null, tint = RatingGold, modifier = Modifier.size(12.dp))
            Spacer(modifier = Modifier.width(2.dp))
            Text(
              text = "${workshop.rating} (${workshop.reviewCount})",
              fontSize = 10.5.sp,
              fontWeight = FontWeight.Bold,
              color = Color(0xFF92400E)
            )
          }
        }
      }

      // Offer Tag
      if (workshop.activeOfferText != null) {
        Spacer(modifier = Modifier.height(6.dp))
        Surface(
          shape = RoundedCornerShape(6.dp),
          color = NandhiRedSoft
        ) {
          Text(
            text = "🎁 " + workshop.activeOfferText,
            style = MaterialTheme.typography.labelSmall.copy(
              color = NandhiRed,
              fontWeight = FontWeight.SemiBold,
              fontSize = 10.sp
            ),
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
      }

      Spacer(modifier = Modifier.height(10.dp))
      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
      Spacer(modifier = Modifier.height(8.dp))

      // Price & Action Button
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Column {
          Text("Est. Starting", fontSize = 9.sp, color = AutomotiveGray)
          Text(
            text = "₹${workshop.startingPrice}",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Black, color = NandhiRed, fontSize = 14.5.sp)
          )
        }

        Button(
          onClick = onBookNow,
          colors = ButtonDefaults.buttonColors(
            containerColor = NandhiRed,
            contentColor = Color.White
          ),
          shape = RoundedCornerShape(10.dp),
          elevation = ButtonDefaults.buttonElevation(defaultElevation = 2.dp),
          contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
          modifier = Modifier
            .height(34.dp)
            .testTag("book_workshop_${workshop.id}")
        ) {
          Text("Book Slot", color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
          Spacer(modifier = Modifier.width(4.dp))
          Icon(Icons.Default.ArrowForward, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
        }
      }
    }
  }
}

@Composable
private fun TrustPill(title: String, icon: androidx.compose.ui.graphics.vector.ImageVector) {
  Row(verticalAlignment = Alignment.CenterVertically) {
    Icon(icon, contentDescription = null, tint = StatusGreen, modifier = Modifier.size(13.dp))
    Spacer(modifier = Modifier.width(4.dp))
    Text(title, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold, fontSize = 10.5.sp))
  }
}
