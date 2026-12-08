package com.example.ui.screens.partner

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ApprovalStatus
import com.example.data.model.AttendanceStatus
import com.example.data.model.BookingStatus
import com.example.data.model.BroadcastAudience
import com.example.data.model.EmployeeRole
import com.example.data.model.isEffectivelyOccupied
import com.example.ui.components.StatusBadge
import com.example.ui.components.WorkshopLogoBadge
import com.example.ui.theme.*
import com.example.ui.viewmodel.NandhiViewModel
import com.example.ui.viewmodel.Screen

@Composable
fun PartnerDashboardScreen(
  viewModel: NandhiViewModel,
  modifier: Modifier = Modifier
) {
  val workshop by viewModel.partnerWorkshop.collectAsState()
  val allBookings by viewModel.bookings.collectAsState()
  val allApprovalRequests by viewModel.approvalRequests.collectAsState()
  var rejectingBookingId by remember { mutableStateOf<String?>(null) }
  var rejectingBookingNumber by remember { mutableStateOf("") }
  var rejectRemarks by remember { mutableStateOf("") }

  // Operations Suite Realtime State
  val bays by viewModel.workshopBays.collectAsState()
  val jobCards by viewModel.jobCards.collectAsState()
  val inventory by viewModel.inventoryItems.collectAsState()
  val employees by viewModel.workshopEmployees.collectAsState()
  val attendance by viewModel.dailyAttendance.collectAsState()
  val reminderLeads by viewModel.serviceReminderLeads.collectAsState()
  val broadcastNotifications by viewModel.broadcastNotifications.collectAsState()
  val dismissedBroadcastIds by viewModel.dismissedBroadcastIds.collectAsState()
  val shownBroadcastPopupIds by viewModel.shownBroadcastPopupIds.collectAsState()
  var popupBroadcast by remember { mutableStateOf<com.example.data.model.BroadcastNotification?>(null) }
  val occupiedBaysCount = remember(bays, jobCards) { bays.count { it.isEffectivelyOccupied(jobCards) } }
  val totalBaysCount = bays.size.coerceAtLeast(1)

  LaunchedEffect(broadcastNotifications, dismissedBroadcastIds, shownBroadcastPopupIds) {
    if (popupBroadcast == null) {
      val next = broadcastNotifications.firstOrNull { bc ->
        val scopedKey = "${com.example.data.model.UserRole.WORKSHOP_PARTNER.name}_${bc.id}"
        scopedKey !in dismissedBroadcastIds &&
          scopedKey !in shownBroadcastPopupIds &&
          bc.id !in dismissedBroadcastIds &&
          (bc.targetAudience == BroadcastAudience.WORKSHOPS_ONLY || bc.targetAudience == BroadcastAudience.ALL_USERS)
      }
      if (next != null) {
        viewModel.markBroadcastPopupShown("${com.example.data.model.UserRole.WORKSHOP_PARTNER.name}_${next.id}")
        popupBroadcast = next
      }
    }
  }

  val partnerBookings = remember(workshop?.id, allBookings) {
    allBookings.filter { it.workshopId == (workshop?.id ?: "ws_1") }
  }

  val partnerRequests = remember(workshop?.id, allApprovalRequests) {
    allApprovalRequests.filter { it.workshopId == (workshop?.id ?: "ws_1") }
  }

  val pendingApprovalsCount = partnerRequests.count { it.status == ApprovalStatus.PENDING }
  val approvedCount = partnerRequests.count { it.status == ApprovalStatus.APPROVED }
  val rejectedCount = partnerRequests.count { it.status == ApprovalStatus.REJECTED }

  val pendingBookings = partnerBookings.filter { it.status == BookingStatus.REQUESTED }
  val inProgressJobs = partnerBookings.filter {
    it.status == BookingStatus.ACCEPTED ||
    it.status == BookingStatus.VEHICLE_RECEIVED ||
    it.status == BookingStatus.SERVICE_STARTED
  }
  val completedBookings = partnerBookings.filter {
    it.status == BookingStatus.SERVICE_COMPLETED ||
    it.status == BookingStatus.READY_FOR_PICKUP ||
    it.status == BookingStatus.DELIVERED
  }

  val todayRevenue = partnerBookings.sumOf { it.totalAmount }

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
            .padding(horizontal = 14.dp, vertical = 4.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
              .weight(1f)
              .padding(end = 8.dp)
              .defaultMinSize(minHeight = 48.dp)
              .clip(RoundedCornerShape(10.dp))
              .clickable { viewModel.navigateTo(Screen.PartnerProfile) }
              .padding(vertical = 4.dp, horizontal = 2.dp)
              .testTag("partner_header_profile_button")
          ) {
            WorkshopLogoBadge(
              logoBase64 = workshop?.logoBase64,
              workshopName = workshop?.name ?: "Workshop Partner",
              size = 42.dp,
              shape = CircleShape
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                  text = workshop?.name ?: "Workshop Partner",
                  fontWeight = FontWeight.Bold,
                  fontSize = 15.sp,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.weight(1f, fill = false)
                )
                if (workshop?.isVerified == true) {
                  Spacer(modifier = Modifier.width(4.dp))
                  Icon(Icons.Default.CheckCircle, contentDescription = "Verified", tint = Color(0xFF2563EB), modifier = Modifier.size(14.dp))
                }
              }
              Text(
                text = listOfNotNull(
                  workshop?.locality?.takeIf { it.isNotBlank() },
                  workshop?.city?.takeIf { it.isNotBlank() }
                ).joinToString(", ").ifBlank { "TAP TO VIEW WORKSHOP PROFILE" },
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = AutomotiveGray,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
            }
          }

          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            val isDark = viewModel.isDarkMode.collectAsState().value
            IconButton(
              onClick = { viewModel.toggleTheme() },
              modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(if (isDark) Color(0xFF26282E) else Color(0xFFE2E8F0))
                .testTag("partner_theme_toggle_button")
            ) {
              Icon(
                imageVector = if (isDark) Icons.Default.LightMode else Icons.Default.DarkMode,
                contentDescription = if (isDark) "Switch to Bright Mode" else "Switch to Dark Mode",
                tint = if (isDark) Color(0xFFFFD54F) else Color(0xFF1E293B),
                modifier = Modifier.size(18.dp)
              )
            }

            IconButton(
              onClick = { viewModel.logout() },
              modifier = Modifier.testTag("partner_logout_button")
            ) {
              Icon(Icons.Default.Logout, contentDescription = "Logout", tint = AutomotiveGray)
            }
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
      // 1. Service Bay Online / Offline Toggle
      item {
        Card(
          shape = RoundedCornerShape(16.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            Column {
              Text("Service Bay Availability", fontWeight = FontWeight.Bold, fontSize = 14.sp)
              Text(
                if (workshop?.isOpen == true) "Accepting new bookings & vehicle arrivals" else "Workshop currently closed / bays full",
                fontSize = 12.sp,
                color = if (workshop?.isOpen == true) StatusGreen else NandhiRed
              )
            }
            Switch(
              checked = workshop?.isOpen == true,
              onCheckedChange = { viewModel.togglePartnerWorkshopOpen() },
              modifier = Modifier.testTag("partner_availability_toggle")
            )
          }
        }
      }



      // Broadcast announcements appear once on first app open via popup dialog.

      // 3. Quick Actions Row (Time Slots managed via Quick Action -> Time Slots screen)
      item {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Quick Actions", fontWeight = FontWeight.Bold, fontSize = 14.sp)
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            QuickActionButton(
              title = "+ Service",
              icon = Icons.Default.Handyman,
              color = NandhiRed,
              modifier = Modifier.weight(1f)
            ) { viewModel.navigateTo(Screen.PartnerServices) }

            QuickActionButton(
              title = "+ Offer",
              icon = Icons.Default.LocalOffer,
              color = Color(0xFFD97706),
              modifier = Modifier.weight(1f)
            ) { viewModel.navigateTo(Screen.PartnerOffers) }

            QuickActionButton(
              title = "Time Slots",
              icon = Icons.Default.Schedule,
              color = StatusBlue,
              modifier = Modifier.weight(1f).testTag("quick_action_time_slots")
            ) { viewModel.navigateTo(Screen.PartnerAvailability) }
          }
        }
      }

      // 3. Approval Requests Status Hub
      item {
        Card(
          shape = RoundedCornerShape(16.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Text("Admin Approval Status", fontWeight = FontWeight.Bold, fontSize = 14.sp)
              Text("${partnerRequests.size} requests logged", fontSize = 11.5.sp, color = AutomotiveGray)
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              ApprovalPill(
                label = "✓ Live",
                count = approvedCount,
                bgColor = StatusGreenBg,
                textColor = StatusGreen,
                modifier = Modifier.weight(1f)
              )
              ApprovalPill(
                label = "⏳ In Review",
                count = pendingApprovalsCount,
                bgColor = StatusOrangeBg,
                textColor = StatusOrange,
                modifier = Modifier.weight(1f)
              )
              ApprovalPill(
                label = "✕ Rejected",
                count = rejectedCount,
                bgColor = Color(0xFFFEE2E2),
                textColor = NandhiRed,
                modifier = Modifier.weight(1f)
              )
            }
          }
        }
      }

      // 4. Clean, High-Density KPI Metrics Grid
      item {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text(
            "Key Performance Indicators",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
          )

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
          ) {
            PartnerKpiCard(
              title = "Gross Booking Volume",
              value = "₹$todayRevenue",
              subtitle = "Net: ₹${(todayRevenue * 0.9).toInt()}",
              trendTag = "+14% Trend",
              icon = Icons.Default.CurrencyRupee,
              color = StatusGreen,
              modifier = Modifier.weight(1f)
            )
            PartnerKpiCard(
              title = "Active In-Bay Jobs",
              value = "${inProgressJobs.size}",
              subtitle = "$occupiedBaysCount/$totalBaysCount bays occupied",
              trendTag = "Live",
              icon = Icons.Default.Handyman,
              color = StatusBlue,
              modifier = Modifier.weight(1f)
            )
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
          ) {
            PartnerKpiCard(
              title = "Pending Bookings",
              value = "${pendingBookings.size}",
              subtitle = if (pendingBookings.isEmpty()) "Queue clear" else "Action needed",
              trendTag = if (pendingBookings.isEmpty()) "Clear" else "Awaiting",
              icon = Icons.Default.NotificationImportant,
              color = if (pendingBookings.isEmpty()) AutomotiveGray else StatusOrange,
              modifier = Modifier.weight(1f)
            )
            PartnerKpiCard(
              title = "Completed Fulfilled",
              value = "${completedBookings.size}",
              subtitle = "100% On-Time SLA",
              trendTag = "Delivered",
              icon = Icons.Default.CheckCircle,
              color = Color(0xFF10B981),
              modifier = Modifier.weight(1f)
            )
          }
        }
      }



      // 6. Pending Booking Requests Queue
      item {
        Text("Incoming Booking Requests", fontWeight = FontWeight.Bold, fontSize = 15.sp)
      }

      if (pendingBookings.isEmpty()) {
        item {
          Card(
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.fillMaxWidth()
          ) {
            Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
              Text("No pending appointment requests.", color = AutomotiveGray)
            }
          }
        }
      } else {
        items(pendingBookings) { b ->
          Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier.fillMaxWidth().testTag("partner_pending_booking_${b.id}")
          ) {
            Column(modifier = Modifier.padding(14.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Text(b.bookingNumber, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                StatusBadge(status = b.status)
              }
              Spacer(modifier = Modifier.height(4.dp))
              Text("Customer: ${b.customerName} (${b.customerPhone})", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
              Text("Vehicle: ${b.vehicle.make} ${b.vehicle.model} • ${b.vehicle.regNumber}", fontSize = 12.sp, color = AutomotiveGray)
              Text("Slot: ${b.scheduledDate} (${b.scheduledTimeSlot})", fontSize = 12.sp, color = AutomotiveGray)
              Text("Services: ${b.services.joinToString { it.name }}", fontSize = 12.sp, fontWeight = FontWeight.Medium)

              Spacer(modifier = Modifier.height(10.dp))
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
              ) {
                OutlinedButton(
                  onClick = {
                    rejectingBookingId = b.id
                    rejectingBookingNumber = b.bookingNumber
                    rejectRemarks = ""
                  },
                  colors = ButtonDefaults.outlinedButtonColors(contentColor = NandhiRed),
                  border = androidx.compose.foundation.BorderStroke(1.dp, NandhiRed.copy(alpha = 0.5f)),
                  shape = RoundedCornerShape(8.dp),
                  contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                  modifier = Modifier.weight(1f).testTag("partner_dashboard_reject_${b.id}")
                ) {
                  Text("Reject", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                }
                Button(
                  onClick = {
                    val defaultAdvisor = employees.firstOrNull {
                      it.role == EmployeeRole.SERVICE_ADVISOR ||
                        it.role == EmployeeRole.MANAGER ||
                        it.role == EmployeeRole.OWNER
                    }?.name ?: employees.firstOrNull()?.name ?: (workshop?.ownerName?.ifBlank { null } ?: "Workshop Service Advisor")
                    viewModel.advanceBookingWithAdvisor(b.id, defaultAdvisor)
                  },
                  colors = ButtonDefaults.buttonColors(
                    containerColor = StatusGreen,
                    contentColor = Color.White
                  ),
                  shape = RoundedCornerShape(8.dp),
                  contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                  modifier = Modifier.weight(1f).testTag("accept_booking_${b.id}")
                ) {
                  Text("Accept", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, softWrap = false)
                }
              }
            }
          }
        }
      }

      // Workshop Operations Suite (CRM • ERP • HRMS) Realtime Console Hero Card (at bottom of scrolling page)
      item {
        Card(
          shape = RoundedCornerShape(16.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
          border = androidx.compose.foundation.BorderStroke(1.5.dp, NandhiRed.copy(alpha = 0.35f)),
          modifier = Modifier
            .fillMaxWidth()
            .clickable { viewModel.navigateTo(Screen.PartnerBusinessSuite) }
            .testTag("partner_operations_suite_card")
        ) {
          Column(modifier = Modifier.padding(16.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                  modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(NandhiRed),
                  contentAlignment = Alignment.Center
                ) {
                  Icon(
                    Icons.Default.Tune,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                  )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                  Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Operations Suite", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Spacer(modifier = Modifier.width(6.dp))
                    val proActive = workshop?.isProEnabled == true && workshop?.isActive == true
                    Surface(
                      shape = RoundedCornerShape(6.dp),
                      color = if (proActive) Color(0xFFF3E8FF) else Color(0xFFFEF3C7),
                      modifier = Modifier.testTag("operations_suite_pro_beta_badge")
                    ) {
                      Row(
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                      ) {
                        Icon(
                          imageVector = if (proActive) Icons.Default.AutoAwesome else Icons.Default.Lock,
                          contentDescription = null,
                          tint = if (proActive) Color(0xFF7E22CE) else Color(0xFFD97706),
                          modifier = Modifier.size(11.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                          text = if (proActive) "PRO ACTIVE" else "PRO LOCKED",
                          fontSize = 9.5.sp,
                          fontWeight = FontWeight.ExtraBold,
                          color = if (proActive) Color(0xFF7E22CE) else Color(0xFFD97706),
                          maxLines = 1,
                          softWrap = false
                        )
                      }
                    }
                  }
                  Text("CRM • ERP • HRMS Workshop Control", fontSize = 12.sp, color = AutomotiveGray)
                }
              }

              Icon(
                Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = "Open Suite",
                tint = NandhiRed,
                modifier = Modifier.size(20.dp)
              )
            }

            Spacer(modifier = Modifier.height(12.dp))
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              OperationsPill(
                icon = Icons.Default.People,
                title = "CRM",
                subtitle = "${reminderLeads.size} Due Reminders",
                color = StatusBlue,
                modifier = Modifier.weight(1f)
              )
              OperationsPill(
                icon = Icons.Default.PrecisionManufacturing,
                title = "ERP",
                subtitle = "$occupiedBaysCount/$totalBaysCount Bays Active",
                color = Color(0xFFD97706),
                modifier = Modifier.weight(1f)
              )
              OperationsPill(
                icon = Icons.Default.Badge,
                title = "HRMS",
                subtitle = "${attendance.count { it.status == AttendanceStatus.PRESENT }}/${employees.size} Present",
                color = StatusGreen,
                modifier = Modifier.weight(1f)
              )
            }

            Spacer(modifier = Modifier.height(12.dp))
            Button(
              onClick = { viewModel.navigateTo(Screen.PartnerBusinessSuite) },
              colors = ButtonDefaults.buttonColors(
                containerColor = NandhiRed,
                contentColor = Color.White
              ),
              shape = RoundedCornerShape(10.dp),
              contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
              modifier = Modifier.fillMaxWidth().testTag("launch_operations_suite_btn")
            ) {
              Icon(Icons.Default.DashboardCustomize, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                "Launch CRM, ERP & HRMS Console",
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                color = Color.White,
                maxLines = 1,
                softWrap = false
              )
            }
          }
        }
      }
    }
  }

  // First-App-Open Broadcast Popup for Workshop Owners (Never repeats after closing or switching screens)
  if (popupBroadcast != null) {
    val bc = popupBroadcast!!
    val scopedKey = "${com.example.data.model.UserRole.WORKSHOP_PARTNER.name}_${bc.id}"
    AlertDialog(
      onDismissRequest = {
        viewModel.dismissBroadcast(scopedKey)
        popupBroadcast = null
      },
      title = {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Default.Campaign, contentDescription = null, tint = NandhiRed, modifier = Modifier.size(22.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text(bc.title, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        }
      },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("ADMIN ANNOUNCEMENT • ${bc.category.display}", fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold, color = NandhiRed)
          Text(bc.message, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface)
        }
      },
      confirmButton = {
        Button(
          onClick = {
            viewModel.dismissBroadcast(scopedKey)
            popupBroadcast = null
          },
          colors = ButtonDefaults.buttonColors(containerColor = NandhiRed, contentColor = Color.White),
          modifier = Modifier.testTag("workshop_broadcast_popup_close")
        ) {
          Text("Got It", color = Color.White, fontWeight = FontWeight.Bold)
        }
      }
    )
  }

  if (rejectingBookingId != null) {
    AlertDialog(
      onDismissRequest = { rejectingBookingId = null },
      title = {
        Text("Confirm Cancellation", fontWeight = FontWeight.Bold, color = NandhiRed)
      },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            "Are you sure you want to reject & cancel Booking #$rejectingBookingNumber? You will have 4 seconds after confirming to revert.",
            fontSize = 13.sp
          )
          OutlinedTextField(
            value = rejectRemarks,
            onValueChange = { rejectRemarks = it },
            label = { Text("Cancellation Remarks *") },
            placeholder = { Text("e.g., Slot unavailable, technician on leave...") },
            minLines = 2,
            maxLines = 4,
            modifier = Modifier
              .fillMaxWidth()
              .testTag("dashboard_reject_remarks_input")
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            val id = rejectingBookingId ?: return@Button
            val note = rejectRemarks.trim()
            if (note.isNotBlank()) {
              viewModel.cancelBookingWithRemarks(id, note)
              rejectingBookingId = null
              rejectRemarks = ""
            }
          },
          enabled = rejectRemarks.isNotBlank(),
          colors = ButtonDefaults.buttonColors(containerColor = NandhiRed, contentColor = Color.White),
          modifier = Modifier.testTag("dashboard_confirm_reject_button")
        ) {
          Text("Confirm Cancel", color = Color.White, fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = { rejectingBookingId = null }) {
          Text("Keep Booking")
        }
      }
    )
  }
}

@Composable
private fun QuickActionButton(
  title: String,
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  color: Color,
  modifier: Modifier = Modifier,
  onClick: () -> Unit
) {
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = MaterialTheme.colorScheme.surface,
    tonalElevation = 2.dp,
    shadowElevation = 1.dp,
    modifier = modifier.clickable { onClick() }
  ) {
    Column(
      modifier = Modifier.padding(10.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center
    ) {
      Box(
        modifier = Modifier.size(32.dp).clip(CircleShape).background(color.copy(alpha = 0.12f)),
        contentAlignment = Alignment.Center
      ) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
      }
      Spacer(modifier = Modifier.height(6.dp))
      Text(title, fontWeight = FontWeight.Bold, fontSize = 11.5.sp, maxLines = 1)
    }
  }
}

@Composable
private fun ApprovalPill(
  label: String,
  count: Int,
  bgColor: Color,
  textColor: Color,
  modifier: Modifier = Modifier
) {
  Surface(
    shape = RoundedCornerShape(8.dp),
    color = bgColor,
    modifier = modifier
  ) {
    Column(modifier = Modifier.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
      Text(count.toString(), fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = textColor)
      Text(label, fontWeight = FontWeight.Bold, fontSize = 10.sp, color = textColor)
    }
  }
}

@Composable
private fun PartnerKpiCard(
  title: String,
  value: String,
  subtitle: String? = null,
  trendTag: String? = null,
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  color: Color,
  modifier: Modifier = Modifier
) {
  Card(
    shape = RoundedCornerShape(14.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = androidx.compose.foundation.BorderStroke(
      1.dp,
      MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    ),
    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    modifier = modifier
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(14.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Box(
          modifier = Modifier
            .size(34.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(color.copy(alpha = 0.12f)),
          contentAlignment = Alignment.Center
        ) {
          Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
        }

        if (trendTag != null) {
          Surface(
            shape = RoundedCornerShape(6.dp),
            color = color.copy(alpha = 0.12f)
          ) {
            Text(
              text = trendTag,
              style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Bold,
                color = color,
                fontSize = 9.5.sp
              ),
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(10.dp))

      Text(
        text = value,
        style = MaterialTheme.typography.displaySmall.copy(
          fontWeight = FontWeight.Black,
          fontSize = 22.sp,
          letterSpacing = (-0.3).sp
        )
      )

      Spacer(modifier = Modifier.height(2.dp))

      Text(
        text = title,
        style = MaterialTheme.typography.labelMedium.copy(
          color = AutomotiveGray,
          fontWeight = FontWeight.SemiBold,
          fontSize = 11.5.sp
        )
      )

      if (subtitle != null) {
        Spacer(modifier = Modifier.height(2.dp))
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall.copy(
            color = color,
            fontWeight = FontWeight.Medium,
            fontSize = 10.sp
          )
        )
      }
    }
  }
}

@Composable
private fun WorkshopNavigationItem(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  label: String,
  tag: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
    modifier = modifier
      .clip(RoundedCornerShape(8.dp))
      .clickable { onClick() }
      .padding(vertical = 6.dp, horizontal = 2.dp)
      .testTag(tag)
  ) {
    Box(
      modifier = Modifier
        .size(36.dp)
        .clip(CircleShape)
        .background(MaterialTheme.colorScheme.surfaceVariant),
      contentAlignment = Alignment.Center
    ) {
      Icon(
        imageVector = icon,
        contentDescription = label,
        tint = NandhiRed,
        modifier = Modifier.size(19.dp)
      )
    }
    Spacer(modifier = Modifier.height(6.dp))
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall.copy(
        fontSize = 11.5.sp,
        fontWeight = FontWeight.SemiBold,
        textAlign = TextAlign.Center
      ),
      color = MaterialTheme.colorScheme.onSurface,
      maxLines = 1,
      softWrap = false,
      overflow = TextOverflow.Ellipsis
    )
  }
}

@Composable
private fun OperationsPill(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  title: String,
  subtitle: String,
  color: Color,
  modifier: Modifier = Modifier
) {
  Surface(
    shape = RoundedCornerShape(10.dp),
    color = color.copy(alpha = 0.1f),
    modifier = modifier
  ) {
    Column(
      modifier = Modifier.padding(8.dp),
      horizontalAlignment = Alignment.CenterHorizontally
    ) {
      Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
      Spacer(modifier = Modifier.height(4.dp))
      Text(title, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp, color = color)
      Text(subtitle, fontSize = 9.5.sp, color = AutomotiveGray, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
  }
}
