package com.example.ui.screens.customer

import android.content.Intent
import android.net.Uri
import com.example.BuildConfig
import com.example.MainActivity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.*
import com.example.ui.components.NandhiLogoBadge
import com.example.ui.components.StatusBadge
import com.example.ui.theme.*
import com.example.ui.viewmodel.NandhiViewModel
import com.example.util.GoogleDirectionsHelper

@Composable
fun BookingDetailScreen(
  viewModel: NandhiViewModel,
  modifier: Modifier = Modifier
) {
  val currentRole = viewModel.currentRole.collectAsState().value
  val isCustomer = currentRole == UserRole.CUSTOMER

  BackHandler {
    if (isCustomer) {
      viewModel.navigateTo(com.example.ui.viewmodel.Screen.CustomerHome)
    } else {
      viewModel.navigateBack()
    }
  }

  val selectedBookingSnapshot = viewModel.selectedBooking.collectAsState().value ?: return
  val allBookings by viewModel.bookings.collectAsState()
  val booking = allBookings.find { it.id == selectedBookingSnapshot.id } ?: selectedBookingSnapshot
  val allWorkshops by viewModel.workshops.collectAsState()
  val workshopObj = remember(allWorkshops, booking.workshopId) { allWorkshops.find { it.id == booking.workshopId } }
  val workshopCity = workshopObj?.city?.ifBlank { "Tamil Nadu" } ?: "Tamil Nadu"
  val userLat by viewModel.userLatitude.collectAsState()
  val userLon by viewModel.userLongitude.collectAsState()
  val context = LocalContext.current

  val allJobCards by viewModel.jobCards.collectAsState()
  val allEstimates by viewModel.estimates.collectAsState()
  val workshopEmployees by viewModel.workshopEmployees.collectAsState()
  val verifiedJobCardIds by viewModel.verifiedJobCardBookingIds.collectAsState()
  val pendingOpenJobCardId by viewModel.pendingOpenJobCardForBookingId.collectAsState()
  val availableCoupons by viewModel.coupons.collectAsState()
  val installedUpiApps = remember(context) { com.example.util.UpiAppUtils.queryInstalledUpiApps(context) }

  val serviceAdvisorEmployees = remember(workshopEmployees) {
    workshopEmployees.filter {
      it.role == EmployeeRole.SERVICE_ADVISOR ||
        it.role == EmployeeRole.MANAGER ||
        it.role == EmployeeRole.OWNER ||
        it.role == EmployeeRole.FLOOR_SUPERVISOR
    }.ifEmpty { workshopEmployees }
  }
  val technicianEmployees = remember(workshopEmployees) {
    workshopEmployees.filter {
      it.role == EmployeeRole.MASTER_TECHNICIAN ||
        it.role == EmployeeRole.TECHNICIAN ||
        it.role == EmployeeRole.AC_ELECTRICAL_SPECIALIST ||
        it.role == EmployeeRole.ALIGNMENT_TECHNICIAN
    }.ifEmpty { workshopEmployees }
  }

  val linkedJobCard = remember(allJobCards, booking.id, booking.vehicle.regNumber) {
    allJobCards.find { it.bookingId == booking.id || it.vehicleRegNumber == booking.vehicle.regNumber }
  }
  val linkedEstimate = remember(allEstimates, linkedJobCard?.id) {
    linkedJobCard?.let { jc -> allEstimates.find { it.jobCardId == jc.id } }
  }

  var showAdvisorApprovalDialog by remember { mutableStateOf(false) }
  var advisorNameInput by remember { mutableStateOf(booking.serviceAdvisor ?: "") }
  var advisorInputError by remember { mutableStateOf(false) }

  var showTechnicianDialog by remember { mutableStateOf(false) }
  var technicianNameInput by remember { mutableStateOf(booking.technicianName ?: "") }

  var showJobCardDialog by remember { mutableStateOf(false) }
  var showReceiveGateNotice by remember { mutableStateOf(false) }
  var showCancelConfirmDialog by remember { mutableStateOf(false) }
  var cancelRemarksInput by remember { mutableStateOf("") }
  var showEditCustomerDetailsDialog by remember { mutableStateOf(false) }
  var showPaymentSheet by remember { mutableStateOf(false) }
  var showStaffPaymentDialog by remember { mutableStateOf(false) }
  var selectedPaymentMode by remember { mutableStateOf("Online Razorpay Payment") }

  val isJobCardVerifiedForReceive = remember(booking.id, verifiedJobCardIds, linkedJobCard, allJobCards) {
    viewModel.isJobCardCompletedAndSaved(booking.id)
  }

  LaunchedEffect(pendingOpenJobCardId, booking.id) {
    if (!isCustomer && pendingOpenJobCardId == booking.id) {
      showReceiveGateNotice = true
      showJobCardDialog = true
      viewModel.consumePendingJobCardRequest()
    }
  }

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
          if (isCustomer) {
            IconButton(
              onClick = { viewModel.navigateTo(com.example.ui.viewmodel.Screen.CustomerHome) },
              modifier = Modifier.testTag("booking_detail_home_icon_button")
            ) {
              Icon(
                Icons.Default.Home,
                contentDescription = "Go to Home",
                tint = NandhiRed
              )
            }
          } else {
            IconButton(onClick = { viewModel.navigateBack() }) {
              Icon(Icons.Default.ArrowBack, contentDescription = "Back")
            }
          }
          Column(modifier = Modifier.weight(1f)) {
            Text("Booking #${booking.bookingNumber}", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text(booking.workshopName, style = MaterialTheme.typography.bodySmall, color = AutomotiveGray)
          }
          StatusBadge(status = booking.status)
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
      // Live progress card
      item {
        Card(
          shape = RoundedCornerShape(16.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(modifier = Modifier.padding(16.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text("Live Service Progress", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                if (booking.serviceAdvisor != null) {
                  Text(
                    "Service Advisor: ${booking.serviceAdvisor}",
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold, color = NandhiRed, fontSize = 11.5.sp)
                  )
                }
                if (booking.technicianName != null) {
                  Text(
                    "Technician: ${booking.technicianName}",
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold, color = StatusBlue, fontSize = 11.5.sp)
                  )
                }
              }

              if (!isCustomer) {
                OutlinedButton(
                  onClick = {
                    technicianNameInput = booking.technicianName ?: ""
                    showTechnicianDialog = true
                  },
                  shape = RoundedCornerShape(8.dp),
                  contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                  colors = ButtonDefaults.outlinedButtonColors(contentColor = StatusBlue),
                  border = androidx.compose.foundation.BorderStroke(1.dp, StatusBlue.copy(alpha = 0.5f)),
                  modifier = Modifier.testTag("assign_technician_button")
                ) {
                  Icon(Icons.Default.Engineering, contentDescription = null, modifier = Modifier.size(13.dp))
                  Spacer(modifier = Modifier.width(4.dp))
                  Text(if (booking.technicianName.isNullOrBlank()) "+ Technician" else "Edit Tech", fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                }
              }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // PREVIOUS STATUS | ADVANCE STATUS Panel (Visible/Actionable for Workshop & Admin, Disabled for Customer)
            val canRevert = (booking.status != BookingStatus.REQUESTED && booking.status != BookingStatus.CANCELLED)
            val previousTarget = when (booking.status) {
              BookingStatus.ACCEPTED -> BookingStatus.REQUESTED
              BookingStatus.VEHICLE_RECEIVED -> BookingStatus.ACCEPTED
              BookingStatus.SERVICE_STARTED -> BookingStatus.VEHICLE_RECEIVED
              BookingStatus.SERVICE_COMPLETED -> BookingStatus.SERVICE_STARTED
              BookingStatus.READY_FOR_PICKUP -> BookingStatus.SERVICE_COMPLETED
              BookingStatus.DELIVERED -> BookingStatus.READY_FOR_PICKUP
              else -> null
            }

            if (!isCustomer) {
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)),
                modifier = Modifier.fillMaxWidth()
              ) {
                Column(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                  verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                  // Status Header Overview Row
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    Column(modifier = Modifier.weight(1f)) {
                      Text(
                        "PREVIOUS STATUS",
                        style = MaterialTheme.typography.labelSmall.copy(
                          fontWeight = FontWeight.ExtraBold,
                          fontSize = 9.5.sp,
                          color = AutomotiveGray
                        )
                      )
                      Spacer(modifier = Modifier.height(2.dp))
                      Text(
                        text = booking.previousStatus?.display ?: previousTarget?.display ?: "None (Initial Request)",
                        style = MaterialTheme.typography.bodySmall.copy(
                          fontWeight = FontWeight.Bold,
                          fontSize = 11.5.sp,
                          color = MaterialTheme.colorScheme.onSurface
                        ),
                        maxLines = 1,
                        softWrap = false
                      )
                    }

                    Column(
                      modifier = Modifier.weight(1f),
                      horizontalAlignment = Alignment.End
                    ) {
                      Text(
                        "CURRENT STAGE",
                        style = MaterialTheme.typography.labelSmall.copy(
                          fontWeight = FontWeight.ExtraBold,
                          fontSize = 9.5.sp,
                          color = NandhiRed
                        )
                      )
                      Spacer(modifier = Modifier.height(2.dp))
                      Text(
                        text = booking.status.display,
                        style = MaterialTheme.typography.bodySmall.copy(
                          fontWeight = FontWeight.Bold,
                          fontSize = 11.5.sp,
                          color = StatusGreen
                        ),
                        maxLines = 1,
                        softWrap = false
                      )
                    }
                  }

                  HorizontalDivider(color = AutomotiveBorder.copy(alpha = 0.5f))

                  val nextAvailableLabel = when (booking.status) {
                    BookingStatus.REQUESTED -> "Approve & Assign"
                    BookingStatus.ACCEPTED -> "Receive Vehicle"
                    BookingStatus.VEHICLE_RECEIVED -> "Start Service"
                    BookingStatus.SERVICE_STARTED -> "Complete Service"
                    BookingStatus.SERVICE_COMPLETED -> "Ready for Pickup"
                    BookingStatus.READY_FOR_PICKUP -> if (booking.isPaid) "Deliver Vehicle" else "Awaiting Payment"
                    BookingStatus.DELIVERED -> "Closed & Delivered"
                    BookingStatus.CANCELLED -> "Cancelled"
                  }

                  // Actions Row: Full Width Buttons with generous padding and horizontal text
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    if (canRevert && previousTarget != null) {
                      OutlinedButton(
                        onClick = { viewModel.revertSelectedBookingStatus() },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = NandhiRed),
                        border = androidx.compose.foundation.BorderStroke(1.dp, NandhiRed.copy(alpha = 0.6f)),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        modifier = Modifier
                          .weight(1f)
                          .testTag("revert_previous_status_button")
                      ) {
                        Icon(Icons.Default.ArrowBack, contentDescription = null, tint = NandhiRed, modifier = Modifier.size(13.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Revert to Prev", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = NandhiRed, maxLines = 1, softWrap = false)
                      }
                    }

                    if (booking.status != BookingStatus.DELIVERED && booking.status != BookingStatus.CANCELLED) {
                      Button(
                        onClick = {
                          if (booking.status == BookingStatus.REQUESTED) {
                            if (advisorNameInput.isBlank()) {
                              advisorNameInput = booking.serviceAdvisor
                                ?: serviceAdvisorEmployees.firstOrNull()?.name
                                ?: ""
                            }
                            showAdvisorApprovalDialog = true
                          } else if (booking.status == BookingStatus.ACCEPTED && !isJobCardVerifiedForReceive) {
                            showReceiveGateNotice = true
                            showJobCardDialog = true
                          } else if ((booking.status == BookingStatus.ACCEPTED || booking.status == BookingStatus.VEHICLE_RECEIVED || booking.status == BookingStatus.SERVICE_STARTED) && booking.technicianName.isNullOrBlank()) {
                            technicianNameInput = technicianEmployees.firstOrNull()?.name ?: ""
                            showTechnicianDialog = true
                          } else {
                            viewModel.advanceSelectedBookingStatus()
                          }
                        },
                        enabled = !(booking.status == BookingStatus.READY_FOR_PICKUP && !booking.isPaid),
                        colors = ButtonDefaults.buttonColors(
                          containerColor = NandhiRed,
                          contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier
                          .weight(if (canRevert && previousTarget != null) 1.2f else 1f)
                          .testTag("advance_status_action_button")
                      ) {
                        Text(nextAvailableLabel, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, softWrap = false)
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(Icons.Default.ArrowForward, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
                      }
                    } else {
                      Text(
                        text = nextAvailableLabel,
                        style = MaterialTheme.typography.bodySmall.copy(
                          fontWeight = FontWeight.Bold,
                          fontSize = 12.sp,
                          color = StatusGreen
                        )
                      )
                    }
                  }

                  if (booking.status == BookingStatus.ACCEPTED && !isJobCardVerifiedForReceive) {
                    Surface(
                      shape = RoundedCornerShape(8.dp),
                      color = Color(0xFFFEF3C7),
                      modifier = Modifier.fillMaxWidth().testTag("booking_detail_receive_gate_banner")
                    ) {
                      Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                      ) {
                        Icon(Icons.Default.AssignmentLate, contentDescription = null, tint = Color(0xFFD97706), modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                          "Check & Save Job Card details before marking Vehicle Received.",
                          fontSize = 11.5.sp,
                          fontWeight = FontWeight.Bold,
                          color = Color(0xFF92400E)
                        )
                      }
                    }
                  }

                  if (booking.status == BookingStatus.READY_FOR_PICKUP && !booking.isPaid) {
                    Surface(
                      shape = RoundedCornerShape(8.dp),
                      color = Color(0xFFFEF3C7),
                      modifier = Modifier.fillMaxWidth().testTag("booking_detail_delivery_locked_banner")
                    ) {
                      Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                      ) {
                        Icon(Icons.Default.Lock, contentDescription = null, tint = Color(0xFFD97706), modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                          "Delivery Locked: Customer payment of ₹${booking.totalAmount} must be completed before marking Delivered.",
                          fontSize = 11.5.sp,
                          fontWeight = FontWeight.Bold,
                          color = Color(0xFF92400E)
                        )
                      }
                    }
                  }
                }
              }

              Spacer(modifier = Modifier.height(14.dp))
            }

            // Prominent Customer Post-Completion Payment Prompt
            if (isCustomer && !booking.isPaid && (booking.status == BookingStatus.SERVICE_COMPLETED || booking.status == BookingStatus.READY_FOR_PICKUP)) {
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFFFFF1F2),
                border = androidx.compose.foundation.BorderStroke(1.dp, NandhiRed),
                modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp).testTag("customer_post_completion_pay_card")
              ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                  Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Payments, contentDescription = null, tint = NandhiRed, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                      if (booking.status == BookingStatus.READY_FOR_PICKUP)
                        "Vehicle Ready for Pickup! Complete Payment to Unlock Delivery"
                      else
                        "Service Completed! Choose Payment Method & Complete Bill",
                      fontWeight = FontWeight.Bold,
                      fontSize = 12.5.sp,
                      color = NandhiRed
                    )
                  }
                  Button(
                    onClick = { showPaymentSheet = true },
                    colors = ButtonDefaults.buttonColors(containerColor = NandhiRed),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth().testTag("post_completion_pay_button")
                  ) {
                    Icon(Icons.Default.Payment, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Choose Payment Method & Pay ₹${booking.totalAmount}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                  }
                }
              }
            }

            // Step Progress Timeline
            val steps = listOf(
              BookingStatus.REQUESTED to "Requested",
              BookingStatus.ACCEPTED to "Accepted",
              BookingStatus.VEHICLE_RECEIVED to "Received",
              BookingStatus.SERVICE_STARTED to "In Progress",
              BookingStatus.SERVICE_COMPLETED to "Completed",
              BookingStatus.READY_FOR_PICKUP to "Ready",
              BookingStatus.DELIVERED to "Delivered"
            )

            val currentStepIndex = steps.indexOfFirst { it.first == booking.status }.coerceAtLeast(0)

            steps.forEachIndexed { idx, (status, label) ->
              val isPast = idx <= currentStepIndex
              val isCurrent = idx == currentStepIndex

              Row(verticalAlignment = Alignment.Top) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                  Box(
                    modifier = Modifier
                      .size(24.dp)
                      .clip(CircleShape)
                      .background(
                        if (isCurrent) NandhiRed else if (isPast) StatusGreen else AutomotiveBorder
                      ),
                    contentAlignment = Alignment.Center
                  ) {
                    if (isPast && !isCurrent) {
                      Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                    } else if (isCurrent) {
                      Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(Color.White))
                    }
                  }
                  if (idx < steps.size - 1) {
                    Box(
                      modifier = Modifier
                        .width(2.dp)
                        .height(28.dp)
                        .background(if (idx < currentStepIndex) StatusGreen else AutomotiveBorder)
                    )
                  }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.padding(bottom = 12.dp)) {
                  Text(
                    text = label,
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                    fontSize = 13.sp,
                    color = if (isCurrent) NandhiRed else if (isPast) AutomotiveBlack else AutomotiveGray
                  )
                  val timelineItem = booking.timeline.find { it.status == status }
                  if (timelineItem != null && isPast) {
                    Text(
                      text = "${timelineItem.time} • ${timelineItem.note}",
                      style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp, color = AutomotiveGray)
                    )
                  }
                }
              }
            }
          }
        }
      }

      // Workshop operations sync and estimate approval
      if (linkedEstimate != null || linkedJobCard != null) {
        item {
          Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier.fillMaxWidth().testTag("live_estimate_approval_card")
          ) {
            Column(modifier = Modifier.padding(16.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Column {
                  Text("Live Garage Operations", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                  if (linkedJobCard != null) {
                    Text("Job Card: ${linkedJobCard.jobCardNumber}", fontSize = 12.sp, color = AutomotiveGray)
                  }
                }
                if (linkedJobCard != null) {
                  Surface(shape = RoundedCornerShape(6.dp), color = StatusOrangeBg) {
                    Text(
                      linkedJobCard.stage.displayName,
                      fontSize = 11.sp,
                      fontWeight = FontWeight.Bold,
                      color = StatusOrange,
                      modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                  }
                }
              }

              if (linkedJobCard?.assignedTechnician?.isNotBlank() == true) {
                Spacer(modifier = Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Icon(Icons.Default.Engineering, contentDescription = null, tint = StatusBlue, modifier = Modifier.size(14.dp))
                  Spacer(modifier = Modifier.width(4.dp))
                  Text("Assigned Technician: ${linkedJobCard.assignedTechnician}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = StatusBlue)
                }
              }

              if (linkedEstimate != null) {
                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = AutomotiveBorder.copy(alpha = 0.5f))
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  Column {
                    Text("Digital Estimate v${linkedEstimate.version}", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text("Estimate Total: ₹${linkedEstimate.calculatedTotal}", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = StatusGreen)
                  }
                  Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = when (linkedEstimate.status) {
                      EstimateStatus.APPROVED -> StatusGreenBg
                      EstimateStatus.REJECTED -> Color(0xFFFEE2E2)
                      else -> StatusBlueBg
                    }
                  ) {
                    Text(
                      linkedEstimate.status.displayName,
                      fontSize = 11.sp,
                      fontWeight = FontWeight.Bold,
                      color = when (linkedEstimate.status) {
                        EstimateStatus.APPROVED -> StatusGreen
                        EstimateStatus.REJECTED -> NandhiRed
                        else -> StatusBlue
                      },
                      modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                  }
                }

                // Customer approval action buttons when estimate is pending
                if (linkedEstimate.status == EstimateStatus.DRAFT || linkedEstimate.status == EstimateStatus.SENT) {
                  Spacer(modifier = Modifier.height(10.dp))
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                  ) {
                    OutlinedButton(
                      onClick = {
                        viewModel.saveEstimate(linkedEstimate.copy(status = EstimateStatus.REJECTED), who = booking.customerName)
                      },
                      shape = RoundedCornerShape(8.dp),
                      modifier = Modifier.weight(1f)
                    ) {
                      Text("Decline", fontSize = 12.sp, color = NandhiRed)
                    }

                    Button(
                      onClick = {
                        val now = java.text.SimpleDateFormat("dd MMM yyyy, hh:mm a", java.util.Locale.getDefault()).format(java.util.Date())
                        viewModel.saveEstimate(
                          linkedEstimate.copy(
                            status = EstimateStatus.APPROVED,
                            approvedAt = now,
                            approvedBy = booking.customerName,
                            approvedAmount = linkedEstimate.calculatedTotal
                          ),
                          who = booking.customerName
                        )
                        if (linkedJobCard != null) {
                          viewModel.updateJobCardStage(linkedJobCard.id, JobCardStage.APPROVED_ESTIMATE, reason = "Approved by Customer in App")
                        }
                      },
                      colors = ButtonDefaults.buttonColors(containerColor = StatusGreen),
                      shape = RoundedCornerShape(8.dp),
                      modifier = Modifier.weight(1.3f)
                    ) {
                      Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(14.dp))
                      Spacer(modifier = Modifier.width(4.dp))
                      Text("Approve Estimate", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                  }
                }
              }
            }
          }
        }
      }

      // Quick actions: tax invoice, job card, WhatsApp update, and rating
      item {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
          ) {
            // View Tax Invoice button
            Button(
              onClick = {
                val inv = com.example.util.InvoicePdfGenerator.buildInvoiceForBooking(
                  booking = booking,
                  workshop = workshopObj,
                  jobCard = linkedJobCard
                )
                viewModel.openInvoiceDialog(inv)
              },
              colors = ButtonDefaults.buttonColors(
                containerColor = AutomotiveBlack,
                contentColor = Color.White
              ),
              shape = RoundedCornerShape(12.dp),
              contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
              modifier = Modifier.weight(1f).testTag("view_invoice_button")
            ) {
              Icon(Icons.Default.Receipt, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Tax Invoice", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
            }

            // Official Job Card Portal Button
            Button(
              onClick = { showJobCardDialog = true },
              colors = ButtonDefaults.buttonColors(
                containerColor = NandhiRed,
                contentColor = Color.White
              ),
              shape = RoundedCornerShape(12.dp),
              contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
              modifier = Modifier.weight(1f).testTag("view_job_card_button")
            ) {
              Icon(Icons.Default.Assignment, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Job Card", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
            }
          }

          if (!isCustomer || (booking.status == BookingStatus.DELIVERED || booking.status == BookingStatus.READY_FOR_PICKUP)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
              // WhatsApp Update Button (Workshop & Admin only)
              if (!isCustomer) {
                Button(
                  onClick = {
                    val statusUpdateMsg = """
🚗 *${booking.workshopName.uppercase()}*
📋 *SERVICE STATUS UPDATE*
=================================
*Booking #:* ${booking.bookingNumber}
*Customer:* ${booking.customerName}
*Vehicle:* ${booking.vehicle.make} ${booking.vehicle.model} (${booking.vehicle.regNumber})
*Current Stage:* *${booking.status.display}*
${if (!booking.technicianName.isNullOrBlank()) "🔧 *Assigned Technician:* ${booking.technicianName}\n" else ""}${if (!booking.serviceAdvisor.isNullOrBlank()) "👔 *Service Advisor:* ${booking.serviceAdvisor}\n" else ""}*Total Amount:* ₹${booking.totalAmount} (${if (booking.isPaid) "PAID" else "Pay at Workshop"})
*Slot:* ${booking.scheduledDate} (${booking.scheduledTimeSlot})

*Services Booked:*
${booking.services.joinToString("\n") { "• ${it.name} - ₹${it.effectivePrice}" }}

${if (booking.status == BookingStatus.READY_FOR_PICKUP) "✅ *Your vehicle is ready for pickup!* Please collect from bay." else "Your vehicle is in good hands with genuine OEM spares and expert technicians."}

_For queries, contact us at ${booking.workshopPhone} or track live on NandhiApp._
                    """.trimIndent()

                    com.example.util.JobCardPdfGenerator.shareJobCardPdfViaWhatsApp(
                      context = context,
                      booking = booking,
                      workshop = workshopObj,
                      jobCard = linkedJobCard,
                      payload = com.example.util.JobCardPdfGenerator.buildPayload(booking, linkedJobCard),
                      whatsappMessageText = statusUpdateMsg
                    )
                  },
                  colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF25D366),
                    contentColor = Color.White
                  ),
                  shape = RoundedCornerShape(12.dp),
                  contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                  modifier = Modifier.weight(1f).testTag("whatsapp_update_button")
                ) {
                  Icon(Icons.Default.Chat, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("WhatsApp", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                }
              }

              // Rate Workshop button (Customer login only — removed in workshop/admin views)
              if (isCustomer && (booking.status == BookingStatus.DELIVERED || booking.status == BookingStatus.READY_FOR_PICKUP)) {
                Button(
                  onClick = { viewModel.openRateDialog(booking) },
                  colors = ButtonDefaults.buttonColors(
                    containerColor = StatusBlue,
                    contentColor = Color.White
                  ),
                  shape = RoundedCornerShape(12.dp),
                  contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                  modifier = Modifier.weight(1f).testTag("rate_workshop_button")
                ) {
                  Icon(Icons.Default.Star, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                  Spacer(modifier = Modifier.width(6.dp))
                  Text(if (booking.hasReview) "Review" else "Rate", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                }
              }
            }
          }
        }
      }

      // Workshop contact card
      item {
        Card(
          shape = RoundedCornerShape(14.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(booking.workshopName, fontWeight = FontWeight.Bold, fontSize = 14.sp)
              Text("${booking.workshopLocality} • $workshopCity", fontSize = 12.sp, color = AutomotiveGray)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              IconButton(
                onClick = {
                  val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${booking.workshopPhone}"))
                  context.startActivity(intent)
                },
                modifier = Modifier.clip(CircleShape).background(NandhiRedSoft)
              ) {
                Icon(Icons.Default.Phone, contentDescription = "Call", tint = NandhiRed)
              }
              IconButton(
                onClick = {
                  GoogleDirectionsHelper.openGoogleMapsDirections(
                    context = context,
                    originLat = userLat,
                    originLon = userLon,
                    destLat = workshopObj?.latitude ?: 0.0,
                    destLon = workshopObj?.longitude ?: 0.0,
                    addressQuery = "${booking.workshopName} ${booking.workshopLocality} $workshopCity"
                  )
                },
                modifier = Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant)
              ) {
                Icon(Icons.Default.Directions, contentDescription = "Directions", tint = AutomotiveBlack)
              }
            }
          }
        }
      }

      // Vehicle and appointment details
      item {
        Card(
          shape = RoundedCornerShape(14.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Text("Customer & Appointment Details", fontWeight = FontWeight.Bold, fontSize = 14.sp)
              if (!isCustomer) {
                OutlinedButton(
                  onClick = { showEditCustomerDetailsDialog = true },
                  shape = RoundedCornerShape(8.dp),
                  contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                  colors = ButtonDefaults.outlinedButtonColors(contentColor = NandhiRed),
                  border = androidx.compose.foundation.BorderStroke(1.dp, NandhiRed.copy(alpha = 0.6f)),
                  modifier = Modifier.testTag("edit_customer_booking_details_btn")
                ) {
                  Icon(Icons.Default.Edit, contentDescription = null, tint = NandhiRed, modifier = Modifier.size(13.dp))
                  Spacer(modifier = Modifier.width(4.dp))
                  Text("Edit Details", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = NandhiRed)
                }
              }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
              Text("Customer Name:", color = AutomotiveGray, fontSize = 12.sp)
              Text(booking.customerName, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
              Text("Customer Phone:", color = AutomotiveGray, fontSize = 12.sp)
              Text(booking.customerPhone, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
              Text("Vehicle:", color = AutomotiveGray, fontSize = 12.sp)
              Text("${booking.vehicle.make} ${booking.vehicle.model} (${booking.vehicle.regNumber})", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
              Text("Schedule:", color = AutomotiveGray, fontSize = 12.sp)
              Text("${booking.scheduledDate} • ${booking.scheduledTimeSlot}", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
              Text("Service Mode:", color = AutomotiveGray, fontSize = 12.sp)
              Text(if (booking.isPickupRequired) "Doorstep Pickup & Drop" else "Direct Workshop Visit", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
            }
            if (booking.customerNotes.isNotBlank()) {
              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Notes:", color = AutomotiveGray, fontSize = 12.sp)
                Text(booking.customerNotes, fontSize = 12.sp, maxLines = 2)
              }
            }
          }
        }
      }

      // Booked services and payment summary
      item {
        Card(
          shape = RoundedCornerShape(14.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Services & Billing", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            booking.services.forEach { s ->
              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(s.name, fontSize = 12.sp)
                Text("₹${s.effectivePrice}", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
              }
            }
            HorizontalDivider()
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
              Text("Subtotal", color = AutomotiveGray, fontSize = 12.sp)
              Text("₹${booking.subtotal}", fontSize = 12.sp)
            }
            if (booking.discountAmount > 0) {
              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Coupon Discount", color = NandhiRed, fontSize = 12.sp)
                Text("-₹${booking.discountAmount}", color = NandhiRed, fontWeight = FontWeight.Bold, fontSize = 12.sp)
              }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
              Text("Total Amount", fontWeight = FontWeight.Bold, fontSize = 14.sp)
              Text("₹${booking.totalAmount}", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = NandhiRed)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
              Text("Payment Status:", color = AutomotiveGray, fontSize = 12.sp)
              Text(if (booking.isPaid) "PAID via ${booking.paymentMethod}" else "Pay at Workshop", fontWeight = FontWeight.Bold, color = if (booking.isPaid) StatusGreen else StatusOrange, fontSize = 12.sp)
            }

            if (!booking.isPaid) {
              if (isCustomer) {
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                  onClick = { showPaymentSheet = true },
                  colors = ButtonDefaults.buttonColors(containerColor = NandhiRed),
                  shape = RoundedCornerShape(8.dp),
                  modifier = Modifier.fillMaxWidth().testTag("settle_service_bill_btn")
                ) {
                  Icon(Icons.Default.Payment, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("Settle Service Bill (₹${booking.totalAmount})", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
              } else {
                val staffRole = viewModel.activeStaffRole.collectAsState().value
                val canRecordPayment = currentRole == UserRole.WORKSHOP_PARTNER || currentRole == UserRole.ADMIN ||
                  staffRole == EmployeeRole.OWNER || staffRole == EmployeeRole.MANAGER || staffRole == EmployeeRole.ACCOUNTANT
                if (canRecordPayment) {
                  Spacer(modifier = Modifier.height(10.dp))
                  Button(
                    onClick = { showStaffPaymentDialog = true },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusGreen),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth().testTag("record_customer_payment_btn")
                  ) {
                    Icon(Icons.Default.Payments, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Record Customer Payment (₹${booking.totalAmount})", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 13.sp)
                  }
                }
              }
            } else if (!isCustomer && com.example.util.InvoicePdfGenerator.isInvoiceReady(booking)) {
              Spacer(modifier = Modifier.height(10.dp))
              Surface(
                shape = RoundedCornerShape(10.dp),
                color = StatusGreenBg.copy(alpha = 0.75f),
                modifier = Modifier.fillMaxWidth()
              ) {
                Column(
                  modifier = Modifier.padding(12.dp),
                  verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Default.Verified, contentDescription = null, tint = StatusGreen, modifier = Modifier.size(16.dp))
                    Text(
                      "Service & Payment Completed • Invoice PDF Ready",
                      fontSize = 12.sp,
                      fontWeight = FontWeight.Bold,
                      color = StatusGreen
                    )
                  }
                  Button(
                    onClick = {
                      com.example.util.InvoicePdfGenerator.shareBookingInvoicePdfViaWhatsApp(
                        context = context,
                        booking = booking,
                        workshop = workshopObj,
                        jobCard = linkedJobCard
                      )
                    },
                    colors = ButtonDefaults.buttonColors(
                      containerColor = Color(0xFF25D366),
                      contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("workshop_send_invoice_pdf_wa_btn")
                  ) {
                    Icon(Icons.Default.PictureAsPdf, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Send Invoice PDF on WhatsApp", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 13.sp)
                  }
                }
              }
            }
          }
        }
      }

      // Cancel Booking Appointment Actions
      if (isCustomer) {
        if (booking.status == BookingStatus.REQUESTED || booking.status == BookingStatus.ACCEPTED) {
          item {
            OutlinedButton(
              onClick = { viewModel.cancelBooking(booking.id) },
              colors = ButtonDefaults.outlinedButtonColors(contentColor = NandhiRed),
              border = androidx.compose.foundation.BorderStroke(1.dp, NandhiRed.copy(alpha = 0.5f)),
              modifier = Modifier.fillMaxWidth().testTag("cancel_booking_button")
            ) {
              Text("Cancel Booking Appointment")
            }
          }
        } else if (booking.status != BookingStatus.DELIVERED && booking.status != BookingStatus.CANCELLED) {
          // Once status is changed to received or any other advance status, disable cancel for customer
          item {
            OutlinedButton(
              onClick = {},
              enabled = false,
              colors = ButtonDefaults.outlinedButtonColors(
                disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                disabledContentColor = AutomotiveGray
              ),
              border = androidx.compose.foundation.BorderStroke(1.dp, AutomotiveBorder.copy(alpha = 0.4f)),
              modifier = Modifier.fillMaxWidth().testTag("cancel_booking_button_disabled")
            ) {
              Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(15.dp), tint = AutomotiveGray)
              Spacer(modifier = Modifier.width(6.dp))
              Text("Cancellation Disabled (Vehicle Received / In Service)", fontSize = 12.sp)
            }
          }
        }
      } else {
        // Workshop Partner / Admin can cancel/reject any active booking with confirmation & remarks
        if (booking.status != BookingStatus.DELIVERED && booking.status != BookingStatus.CANCELLED) {
          item {
            OutlinedButton(
              onClick = {
                cancelRemarksInput = ""
                showCancelConfirmDialog = true
              },
              colors = ButtonDefaults.outlinedButtonColors(contentColor = NandhiRed),
              border = androidx.compose.foundation.BorderStroke(1.dp, NandhiRed.copy(alpha = 0.5f)),
              modifier = Modifier.fillMaxWidth().testTag("cancel_booking_button")
            ) {
              Text("Cancel / Reject Booking")
            }
          }
        }
      }
    }
  }

  // Workshop Advisor Assignment Dialog for Initial Approval (Synced with CRM / ERP / HRMS Staff)
  if (showAdvisorApprovalDialog) {
    var advisorDropdownExpanded by remember { mutableStateOf(true) }
    val advisorOptions = remember(serviceAdvisorEmployees, workshopEmployees) {
      val list = (serviceAdvisorEmployees + workshopEmployees).distinctBy { it.name }
      if (list.isNotEmpty()) list.map { "${it.name} (${it.role.displayName})" to it.name }
      else emptyList()
    }

    AlertDialog(
      onDismissRequest = {
        showAdvisorApprovalDialog = false
        advisorInputError = false
      },
      title = {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Default.Engineering, contentDescription = null, tint = NandhiRed, modifier = Modifier.size(24.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text("Approve & Assign Advisor", fontWeight = FontWeight.Bold)
        }
      },
      text = {
        LazyColumn(
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 380.dp)
            .imePadding(),
          verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          item {
            Text(
              "Select a Service Advisor / Manager / Technician synced from CRM/ERP/HRMS before approving booking #${booking.bookingNumber}:",
              fontSize = 12.sp,
              color = AutomotiveGray
            )
          }

          item {
            OutlinedTextField(
              value = advisorNameInput,
              onValueChange = {
                advisorNameInput = it
                if (it.isNotBlank()) advisorInputError = false
              },
              label = { Text("Service Advisor (CRM/HRMS Sync)") },
              placeholder = { Text("Choose or type Service Advisor name") },
              trailingIcon = {
                IconButton(
                  onClick = { advisorDropdownExpanded = !advisorDropdownExpanded },
                  modifier = Modifier.testTag("toggle_advisor_dropdown_button")
                ) {
                  Icon(
                    imageVector = if (advisorDropdownExpanded) Icons.Default.ArrowDropUp else Icons.Default.ArrowDropDown,
                    contentDescription = if (advisorDropdownExpanded) "Collapse staff list" else "Expand staff list"
                  )
                }
              },
              isError = advisorInputError,
              singleLine = true,
              modifier = Modifier
                .fillMaxWidth()
                .testTag("service_advisor_input")
            )
          }

          if (advisorOptions.isNotEmpty()) {
            item {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .clickable { advisorDropdownExpanded = !advisorDropdownExpanded }
                  .padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Text(
                  text = "CRM / ERP / HRMS Staff List (${advisorOptions.size})",
                  fontSize = 11.5.sp,
                  fontWeight = FontWeight.Bold,
                  color = AutomotiveGray
                )
                Text(
                  text = if (advisorDropdownExpanded) "Hide List" else "Browse All",
                  fontSize = 11.5.sp,
                  fontWeight = FontWeight.Bold,
                  color = NandhiRed
                )
              }
            }

            if (advisorDropdownExpanded) {
              items(advisorOptions, key = { it.second }) { (displayLabel, staffName) ->
                val isSelected = advisorNameInput.equals(staffName, ignoreCase = true)
                Surface(
                  shape = RoundedCornerShape(10.dp),
                  color = if (isSelected) NandhiRedSoft else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                  border = BorderStroke(
                    width = if (isSelected) 1.5.dp else 1.dp,
                    color = if (isSelected) NandhiRed else AutomotiveBorder.copy(alpha = 0.4f)
                  ),
                  modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .clickable {
                      advisorNameInput = staffName
                      advisorInputError = false
                      advisorDropdownExpanded = false
                    }
                    .testTag("advisor_dropdown_item_$staffName")
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    Text(
                      text = displayLabel,
                      fontSize = 13.sp,
                      fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                      color = if (isSelected) NandhiRed else MaterialTheme.colorScheme.onSurface,
                      modifier = Modifier.weight(1f)
                    )
                    if (isSelected) {
                      Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = "Selected",
                        tint = NandhiRed,
                        modifier = Modifier.size(18.dp)
                      )
                    }
                  }
                }
              }
            }
          }

          if (advisorInputError) {
            item {
              Text("Please select or enter an advisor name to assign.", color = NandhiRed, fontSize = 11.sp)
            }
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            if (advisorNameInput.trim().isEmpty()) {
              advisorInputError = true
            } else {
              val name = advisorNameInput.trim()
              showAdvisorApprovalDialog = false
              advisorInputError = false
              viewModel.advanceBookingWithAdvisor(booking.id, name)
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = StatusGreen),
          modifier = Modifier.testTag("confirm_advisor_approval_button")
        ) {
          Text("Approve & Accept")
        }
      },
      dismissButton = {
        TextButton(onClick = {
          showAdvisorApprovalDialog = false
          advisorInputError = false
        }) {
          Text("Cancel")
        }
      }
    )
  }

  // Workshop Owner Technician Input Dialog (Synced with HRMS)
  if (showTechnicianDialog) {
    val techChoices = remember(technicianEmployees) {
      if (technicianEmployees.isNotEmpty()) {
        technicianEmployees.map { "${it.name} (${it.role.displayName})" }
      } else {
        listOf(
          "Muthu Kumar (Mechanic)",
          "Karthik Raja (Diagnostic Tech)",
          "Siva Prakasam (Electrician)",
          "Vigneshwaran (Dent & Paint)",
          "Gopinath (Engine Overhaul)"
        )
      }
    }

    AlertDialog(
      onDismissRequest = { showTechnicianDialog = false },
      title = {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Default.Engineering, contentDescription = null, tint = StatusBlue, modifier = Modifier.size(24.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text("Assign Service Technician", fontWeight = FontWeight.Bold)
        }
      },
      text = {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .imePadding(),
          verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          Text(
            "Select or enter a technician from HRMS staff roster for this vehicle:",
            fontSize = 12.sp,
            color = AutomotiveGray
          )
          OutlinedTextField(
            value = technicianNameInput,
            onValueChange = { technicianNameInput = it },
            label = { Text("Technician Name") },
            placeholder = { Text("e.g. Muthu Kumar (Master Tech)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("technician_name_input")
          )

          Text("HRMS Roster Technicians:", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            techChoices.forEach { name ->
              SuggestionChip(
                onClick = { technicianNameInput = name },
                label = { Text(name.substringBefore(" ("), fontSize = 11.sp) }
              )
            }
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            if (technicianNameInput.isNotBlank()) {
              val tech = technicianNameInput.trim()
              showTechnicianDialog = false
              viewModel.advanceSelectedBookingStatus(technicianName = tech)
            }
          },
          enabled = technicianNameInput.isNotBlank(),
          colors = ButtonDefaults.buttonColors(containerColor = StatusGreen),
          modifier = Modifier.testTag("confirm_technician_button")
        ) {
          Text("Confirm Technician")
        }
      },
      dismissButton = {
        TextButton(onClick = { showTechnicianDialog = false }) {
          Text("Cancel")
        }
      }
    )
  }

  // Official Automotive Job Card Portal Dialog (OEM Format: Maruti / Hyundai / Bosch)
  if (showJobCardDialog) {
    var jcOdometer by remember(linkedJobCard?.id, booking.id) {
      mutableStateOf("${linkedJobCard?.odometerKm?.takeIf { it > 0 } ?: booking.vehicle.odometerKm}")
    }
    var jcFuelLevel by remember(linkedJobCard?.id, booking.id) { mutableStateOf(linkedJobCard?.fuelLevel ?: "1/2") }
    var jcSpareWheel by remember(linkedJobCard?.id, booking.id) { mutableStateOf(linkedJobCard?.spareWheelPresent ?: true) }
    var jcToolkit by remember(linkedJobCard?.id, booking.id) { mutableStateOf(linkedJobCard?.toolkitPresent ?: true) }
    var jcFloorMats by remember(linkedJobCard?.id, booking.id) { mutableStateOf(linkedJobCard?.floorMatsPresent ?: true) }
    var jcMusicSystem by remember(linkedJobCard?.id, booking.id) { mutableStateOf(linkedJobCard?.musicSystemPresent ?: true) }
    var jcScratchReport by remember(linkedJobCard?.id, booking.id) {
      mutableStateOf(linkedJobCard?.scratchesReport ?: "Minor scratch on rear bumper, all glass & mirrors intact")
    }
    var jcComplaints by remember(linkedJobCard?.id, booking.id) {
      mutableStateOf(
        linkedJobCard?.customerComplaints?.ifBlank { null }
          ?: if (booking.customerNotes.isNotBlank()) booking.customerNotes
          else "Periodic inspection, Engine oil replacement, Brake overhaul, Filter cleaning"
      )
    }
    var jcAdvisor by remember(linkedJobCard?.id, booking.id) {
      mutableStateOf(linkedJobCard?.serviceAdvisorName?.ifBlank { null } ?: booking.serviceAdvisor ?: "Santhosh Raj")
    }
    var jcTechnician by remember(linkedJobCard?.id, booking.id) {
      mutableStateOf(linkedJobCard?.assignedTechnician?.ifBlank { null } ?: booking.technicianName ?: "Muthu Kumar")
    }
    var jcVin by remember(linkedJobCard?.id, booking.id) { mutableStateOf(linkedJobCard?.vinNumber ?: "MALC381CLNM092817") }
    var jcEngineNo by remember(linkedJobCard?.id, booking.id) { mutableStateOf(linkedJobCard?.engineNumber ?: "G4FLN782190") }
    var jcValidationError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
      onDismissRequest = {
        showJobCardDialog = false
        showReceiveGateNotice = false
      },
      title = {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Assignment, contentDescription = null, tint = NandhiRed, modifier = Modifier.size(24.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Column {
              Text(
                if (isCustomer) "Vehicle Job Card (View Only)" else "Official Vehicle Job Card",
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp
              )
              Text("RO #${linkedJobCard?.jobCardNumber ?: "JC-${booking.bookingNumber}"}", fontSize = 11.sp, color = AutomotiveGray)
            }
          }
          if (isCustomer) {
            Surface(
              shape = RoundedCornerShape(8.dp),
              color = MaterialTheme.colorScheme.surfaceVariant,
              modifier = Modifier.padding(start = 4.dp)
            ) {
              Text(
                "View Only",
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = AutomotiveGray,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
              )
            }
          }
        }
      },
      text = {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 500.dp)
            .imePadding()
            .verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
          if (showReceiveGateNotice && !isCustomer) {
            Surface(
              shape = RoundedCornerShape(8.dp),
              color = Color(0xFFFEF3C7),
              modifier = Modifier.fillMaxWidth().testTag("jobcard_receive_gate_notice")
            ) {
              Text(
                "Complete, check & save Job Card details before marking this vehicle as Received.",
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF92400E),
                modifier = Modifier.padding(10.dp)
              )
            }
          }
          if (jcValidationError != null) {
            Text(jcValidationError!!, color = NandhiRed, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
          }
          // Workshop & RO Header Card
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.fillMaxWidth()
          ) {
            Column(modifier = Modifier.padding(12.dp)) {
              Text(booking.workshopName, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
              Text("${booking.workshopLocality} • Contact: ${booking.workshopPhone}", fontSize = 11.sp, color = AutomotiveGray)
              Spacer(modifier = Modifier.height(4.dp))
              Text("Job Card Date: ${booking.scheduledDate} (${booking.scheduledTimeSlot})", fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
            }
          }

          // Customer & Vehicle Information
          var isEditingJobCardCustomer by remember { mutableStateOf(false) }
          var jcCustomerName by remember { mutableStateOf(booking.customerName) }
          var jcCustomerPhone by remember { mutableStateOf(booking.customerPhone) }
          var jcVehicleMake by remember { mutableStateOf(booking.vehicle.make) }
          var jcVehicleModel by remember { mutableStateOf(booking.vehicle.model) }
          var jcVehicleReg by remember { mutableStateOf(booking.vehicle.regNumber) }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Text("Vehicle & Customer Details", fontWeight = FontWeight.Bold, fontSize = 13.sp)
            if (!isCustomer) {
              TextButton(
                onClick = {
                  if (isEditingJobCardCustomer) {
                    // Save edits
                    viewModel.updateBookingCustomerDetails(
                      bookingId = booking.id,
                      customerName = jcCustomerName,
                      customerPhone = jcCustomerPhone,
                      vehicleMake = jcVehicleMake,
                      vehicleModel = jcVehicleModel,
                      vehicleRegNumber = jcVehicleReg,
                      scheduledDate = booking.scheduledDate,
                      scheduledTimeSlot = booking.scheduledTimeSlot,
                      customerNotes = jcComplaints
                    )
                  }
                  isEditingJobCardCustomer = !isEditingJobCardCustomer
                },
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
              ) {
                Icon(
                  if (isEditingJobCardCustomer) Icons.Default.Check else Icons.Default.Edit,
                  contentDescription = null,
                  tint = NandhiRed,
                  modifier = Modifier.size(13.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                  if (isEditingJobCardCustomer) "Done" else "Edit",
                  fontSize = 11.sp,
                  fontWeight = FontWeight.Bold,
                  color = NandhiRed
                )
              }
            }
          }

          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
              value = jcCustomerName,
              onValueChange = { jcCustomerName = it },
              readOnly = isCustomer || !isEditingJobCardCustomer,
              label = { Text("Customer") },
              modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
              value = jcCustomerPhone,
              onValueChange = { jcCustomerPhone = it },
              readOnly = isCustomer || !isEditingJobCardCustomer,
              label = { Text("Phone") },
              modifier = Modifier.weight(1f)
            )
          }

          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
              value = "$jcVehicleMake $jcVehicleModel",
              onValueChange = { input ->
                val parts = input.split(" ", limit = 2)
                jcVehicleMake = parts.firstOrNull() ?: ""
                jcVehicleModel = if (parts.size > 1) parts[1] else ""
              },
              readOnly = isCustomer || !isEditingJobCardCustomer,
              label = { Text("Vehicle Make & Model") },
              modifier = Modifier.weight(1.2f)
            )
            OutlinedTextField(
              value = jcVehicleReg,
              onValueChange = { jcVehicleReg = it },
              readOnly = isCustomer || !isEditingJobCardCustomer,
              label = { Text("Reg No") },
              modifier = Modifier.weight(0.8f)
            )
          }

          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
              value = jcVin,
              onValueChange = { jcVin = it },
              readOnly = isCustomer,
              label = { Text("VIN / Chassis") },
              modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
              value = jcEngineNo,
              onValueChange = { jcEngineNo = it },
              readOnly = isCustomer,
              label = { Text("Engine No") },
              modifier = Modifier.weight(1f)
            )
          }

          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
              value = jcOdometer,
              onValueChange = { jcOdometer = it },
              readOnly = isCustomer,
              label = { Text("Odometer (km)") },
              modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
              value = jcFuelLevel,
              onValueChange = { jcFuelLevel = it },
              readOnly = isCustomer,
              label = { Text("Fuel (1/4, 1/2, Full)") },
              modifier = Modifier.weight(1f)
            )
          }

          // Staff Assignment (Synced with CRM / ERP / HRMS Employees)
          Text("Workshop Personnel (CRM/HRMS Sync)", fontWeight = FontWeight.Bold, fontSize = 13.sp)
          if (!isCustomer && serviceAdvisorEmployees.isNotEmpty()) {
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
              serviceAdvisorEmployees.forEach { emp ->
                FilterChip(
                  selected = jcAdvisor.equals(emp.name, ignoreCase = true),
                  onClick = { jcAdvisor = emp.name },
                  label = { Text(emp.name, fontSize = 11.sp) }
                )
              }
            }
          }
          OutlinedTextField(
            value = jcAdvisor,
            onValueChange = { jcAdvisor = it },
            readOnly = isCustomer,
            label = { Text("Service Advisor") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
          )
          if (!isCustomer && technicianEmployees.isNotEmpty()) {
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
              technicianEmployees.forEach { emp ->
                FilterChip(
                  selected = jcTechnician.equals(emp.name, ignoreCase = true),
                  onClick = { jcTechnician = emp.name },
                  label = { Text(emp.name, fontSize = 11.sp) }
                )
              }
            }
          }
          OutlinedTextField(
            value = jcTechnician,
            onValueChange = { jcTechnician = it },
            readOnly = isCustomer,
            label = { Text("Technician Name (Servicing Vehicle)") },
            placeholder = { Text(if (isCustomer) "Assigned by bay" else "Enter technician name") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("jobcard_technician_input")
          )

          // 40-Point Pre-Inspection Checklist
          Text("40-Point Inventory & Accessories Checklist", fontWeight = FontWeight.Bold, fontSize = 13.sp)
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Spare Wheel & Jack:", fontSize = 12.sp)
            Switch(checked = jcSpareWheel, onCheckedChange = { jcSpareWheel = it }, enabled = !isCustomer)
          }
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Toolkit & Spanner:", fontSize = 12.sp)
            Switch(checked = jcToolkit, onCheckedChange = { jcToolkit = it }, enabled = !isCustomer)
          }
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Floor Mats & Mud Flaps:", fontSize = 12.sp)
            Switch(checked = jcFloorMats, onCheckedChange = { jcFloorMats = it }, enabled = !isCustomer)
          }
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Music System / Infotainment:", fontSize = 12.sp)
            Switch(checked = jcMusicSystem, onCheckedChange = { jcMusicSystem = it }, enabled = !isCustomer)
          }

          OutlinedTextField(
            value = jcScratchReport,
            onValueChange = { jcScratchReport = it },
            readOnly = isCustomer,
            label = { Text("Scratch & Dent Observation") },
            minLines = 2,
            modifier = Modifier.fillMaxWidth()
          )

          // Customer Demanded Scope
          Text("Customer Scope & Complaints", fontWeight = FontWeight.Bold, fontSize = 13.sp)
          OutlinedTextField(
            value = jcComplaints,
            onValueChange = { jcComplaints = it },
            readOnly = isCustomer,
            label = { Text("Complaints / Service Demands") },
            minLines = 2,
            modifier = Modifier.fillMaxWidth()
          )

          // Services & Billing Summary
          Text("Services & Billing Overview", fontWeight = FontWeight.Bold, fontSize = 13.sp)
          booking.services.forEach { s ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
              Text("• ${s.name}", fontSize = 12.sp)
              Text("₹${s.effectivePrice}", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
            }
          }
          HorizontalDivider()
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Total Estimated Amount:", fontWeight = FontWeight.Bold, fontSize = 13.sp)
            Text("₹${booking.totalAmount}", fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, color = NandhiRed)
          }
        }
      },
      confirmButton = {
        if (!isCustomer) {
          Button(
            onClick = {
              val odoInt = jcOdometer.trim().toIntOrNull() ?: 0
              if (odoInt <= 0 || jcTechnician.isBlank() || jcAdvisor.isBlank() || jcComplaints.isBlank()) {
                jcValidationError = "Please enter valid Odometer (>0), Service Advisor, Technician, and Complaints."
                return@Button
              }
              val savedJc = viewModel.saveAndVerifyJobCardForBooking(
                bookingId = booking.id,
                odometerKm = odoInt,
                fuelLevel = jcFuelLevel,
                vinNumber = jcVin,
                engineNumber = jcEngineNo,
                serviceAdvisorName = jcAdvisor,
                technicianName = jcTechnician,
                spareWheelPresent = jcSpareWheel,
                toolkitPresent = jcToolkit,
                floorMatsPresent = jcFloorMats,
                musicSystemPresent = jcMusicSystem,
                scratchesReport = jcScratchReport,
                customerComplaints = jcComplaints
              )

              val officialJobCardText = """
🚗 *${booking.workshopName.uppercase()}*
📋 *OFFICIAL AUTOMOBILE JOB CARD*
=================================
*Job Card #:* ${savedJc?.jobCardNumber ?: "JC-${booking.bookingNumber}"}
*Date:* ${booking.scheduledDate}
*Customer:* ${booking.customerName} (${booking.customerPhone})
*Vehicle:* ${booking.vehicle.make} ${booking.vehicle.model}
*Reg No:* ${booking.vehicle.regNumber}
*VIN:* $jcVin | *Engine:* $jcEngineNo
*Odometer:* $odoInt KM | *Fuel:* $jcFuelLevel

=================================
👔 *Service Advisor:* $jcAdvisor
🔧 *Assigned Technician:* $jcTechnician
*Status:* ${booking.status.display}

*Customer Demanded Scope / Complaints:*
$jcComplaints

*40-Point Inventory Check:*
• Spare Wheel & Jack: ${if (jcSpareWheel) "✓ Present" else "✗ Missing"}
• Tool Kit: ${if (jcToolkit) "✓ Present" else "✗ Missing"}
• Floor Mats: ${if (jcFloorMats) "✓ Present" else "✗ Missing"}
• Audio System: ${if (jcMusicSystem) "✓ Present" else "✗ Missing"}
• Inspection: $jcScratchReport

*Services & Spares Breakdown:*
${booking.services.joinToString("\n") { "• ${it.name} - ₹${it.effectivePrice}" }}

=================================
*Total Bill Estimate:* ₹${booking.totalAmount}
*Payment Status:* ${if (booking.isPaid) "PAID via ${booking.paymentMethod}" else "Payable at Delivery"}
*Promised Delivery:* ${booking.scheduledDate} ${booking.scheduledTimeSlot}
=================================

_Thank you for trusting ${booking.workshopName}! Official NandhiApp Job Card PDF attached._
              """.trimIndent()

              val targetJc = savedJc ?: linkedJobCard
              com.example.util.JobCardPdfGenerator.shareJobCardPdfViaWhatsApp(
                context = context,
                booking = booking,
                workshop = workshopObj,
                jobCard = targetJc,
                payload = com.example.util.JobCardPdfPayload(
                  jobCardNumber = targetJc?.jobCardNumber ?: "JC-${booking.bookingNumber}",
                  customerName = booking.customerName,
                  customerPhone = booking.customerPhone,
                  vehicleMakeModel = "${booking.vehicle.make} ${booking.vehicle.model}",
                  regNumber = booking.vehicle.regNumber,
                  vin = jcVin,
                  engineNo = jcEngineNo,
                  odometerKm = odoInt.toString(),
                  fuelLevel = jcFuelLevel,
                  advisorName = jcAdvisor,
                  technicianName = jcTechnician,
                  complaints = jcComplaints,
                  spareWheelPresent = jcSpareWheel,
                  toolkitPresent = jcToolkit,
                  floorMatsPresent = jcFloorMats,
                  audioSystemPresent = jcMusicSystem,
                  inspectionNotes = jcScratchReport
                ),
                whatsappMessageText = officialJobCardText
              )

              showReceiveGateNotice = false
              showJobCardDialog = false
            },
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF25D366)),
            modifier = Modifier.testTag("send_job_card_whatsapp_button")
          ) {
            Icon(Icons.Default.PictureAsPdf, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("PDF + WhatsApp", color = Color.White, fontWeight = FontWeight.Bold)
          }
        } else {
          // Customer login: Access only for view option, WhatsApp removed
          Button(
            onClick = { showJobCardDialog = false },
            colors = ButtonDefaults.buttonColors(containerColor = NandhiRed),
            modifier = Modifier.testTag("close_job_card_button")
          ) {
            Text("Close", color = Color.White, fontWeight = FontWeight.Bold)
          }
        }
      },
      dismissButton = {
        if (!isCustomer) {
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TextButton(onClick = {
              showReceiveGateNotice = false
              showJobCardDialog = false
            }) {
              Text("Cancel")
            }
            Button(
              onClick = {
                val odoInt = jcOdometer.trim().toIntOrNull() ?: 0
                if (odoInt <= 0 || jcTechnician.isBlank() || jcAdvisor.isBlank() || jcComplaints.isBlank()) {
                  jcValidationError = "Enter Odometer (>0), Service Advisor, Technician & Complaints."
                  return@Button
                }
                viewModel.saveAndVerifyJobCardForBooking(
                  bookingId = booking.id,
                  odometerKm = odoInt,
                  fuelLevel = jcFuelLevel,
                  vinNumber = jcVin,
                  engineNumber = jcEngineNo,
                  serviceAdvisorName = jcAdvisor,
                  technicianName = jcTechnician,
                  spareWheelPresent = jcSpareWheel,
                  toolkitPresent = jcToolkit,
                  floorMatsPresent = jcFloorMats,
                  musicSystemPresent = jcMusicSystem,
                  scratchesReport = jcScratchReport,
                  customerComplaints = jcComplaints
                )
                showReceiveGateNotice = false
                showJobCardDialog = false
              },
              colors = ButtonDefaults.buttonColors(containerColor = NandhiRed),
              modifier = Modifier.testTag("save_job_card_button")
            ) {
              Text("Save Job Card", color = Color.White, fontWeight = FontWeight.Bold)
            }
          }
        }
      }
    )
  }

  // Workshop Booking Cancellation Confirmation Dialog with Remarks (4s Revert supported)
  if (showCancelConfirmDialog) {
    AlertDialog(
      onDismissRequest = { showCancelConfirmDialog = false },
      title = {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Default.WarningAmber, contentDescription = null, tint = NandhiRed)
          Spacer(modifier = Modifier.width(8.dp))
          Text("Confirm Booking Cancellation", fontWeight = FontWeight.Bold)
        }
      },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.imePadding()) {
          Text(
            "Cancel Booking #${booking.bookingNumber} (${booking.customerName})? You will have 4 seconds to revert if cancelled by mistake.",
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
          OutlinedTextField(
            value = cancelRemarksInput,
            onValueChange = { cancelRemarksInput = it },
            label = { Text("Cancellation Remarks / Reason *") },
            placeholder = { Text("e.g., Customer rescheduled / Bay maintenance") },
            minLines = 2,
            modifier = Modifier.fillMaxWidth().testTag("cancel_booking_remarks_input")
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            viewModel.cancelBookingWithRemarks(booking.id, cancelRemarksInput.trim())
            showCancelConfirmDialog = false
          },
          enabled = cancelRemarksInput.isNotBlank(),
          colors = ButtonDefaults.buttonColors(containerColor = NandhiRed),
          modifier = Modifier.testTag("confirm_cancel_booking_button")
        ) {
          Text("Confirm Cancel", color = Color.White, fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = { showCancelConfirmDialog = false }) { Text("Keep Booking") }
      }
    )
  }

  // Workshop Partner View / Edit Customer Booking Details Dialog
  if (showEditCustomerDetailsDialog) {
    var editName by remember { mutableStateOf(booking.customerName) }
    var editPhone by remember { mutableStateOf(booking.customerPhone) }
    var editMake by remember { mutableStateOf(booking.vehicle.make) }
    var editModel by remember { mutableStateOf(booking.vehicle.model) }
    var editReg by remember { mutableStateOf(booking.vehicle.regNumber) }
    var editDate by remember { mutableStateOf(booking.scheduledDate) }
    var editSlot by remember { mutableStateOf(booking.scheduledTimeSlot) }
    var editNotes by remember { mutableStateOf(booking.customerNotes) }

    AlertDialog(
      onDismissRequest = { showEditCustomerDetailsDialog = false },
      title = {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Default.Edit, contentDescription = null, tint = NandhiRed, modifier = Modifier.size(22.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text("Edit Customer & Job Details", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        }
      },
      text = {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 450.dp)
            .imePadding()
            .verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          Text(
            "Review or update customer information and vehicle booking details received for Job Card #${booking.bookingNumber}:",
            fontSize = 12.sp,
            color = AutomotiveGray
          )

          OutlinedTextField(
            value = editName,
            onValueChange = { editName = it },
            label = { Text("Customer Name *") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("edit_cust_name_input")
          )

          OutlinedTextField(
            value = editPhone,
            onValueChange = { editPhone = it },
            label = { Text("Customer Phone *") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("edit_cust_phone_input")
          )

          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
              value = editMake,
              onValueChange = { editMake = it },
              label = { Text("Make (e.g. Maruti)") },
              modifier = Modifier.weight(1f).testTag("edit_veh_make_input")
            )
            OutlinedTextField(
              value = editModel,
              onValueChange = { editModel = it },
              label = { Text("Model (e.g. Swift)") },
              modifier = Modifier.weight(1f).testTag("edit_veh_model_input")
            )
          }

          OutlinedTextField(
            value = editReg,
            onValueChange = { editReg = it },
            label = { Text("Vehicle Registration No *") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("edit_veh_reg_input")
          )

          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
              value = editDate,
              onValueChange = { editDate = it },
              label = { Text("Service Date") },
              modifier = Modifier.weight(1f).testTag("edit_date_input")
            )
            OutlinedTextField(
              value = editSlot,
              onValueChange = { editSlot = it },
              label = { Text("Time Slot") },
              modifier = Modifier.weight(1f).testTag("edit_slot_input")
            )
          }

          OutlinedTextField(
            value = editNotes,
            onValueChange = { editNotes = it },
            label = { Text("Customer Notes & Complaints") },
            minLines = 2,
            modifier = Modifier.fillMaxWidth().testTag("edit_notes_input")
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            if (editName.isNotBlank() && editPhone.isNotBlank() && editReg.isNotBlank()) {
              viewModel.updateBookingCustomerDetails(
                bookingId = booking.id,
                customerName = editName,
                customerPhone = editPhone,
                vehicleMake = editMake,
                vehicleModel = editModel,
                vehicleRegNumber = editReg,
                scheduledDate = editDate,
                scheduledTimeSlot = editSlot,
                customerNotes = editNotes
              )
              showEditCustomerDetailsDialog = false
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = StatusGreen),
          modifier = Modifier.testTag("save_customer_details_button")
        ) {
          Text("Save Changes")
        }
      },
      dismissButton = {
        TextButton(onClick = { showEditCustomerDetailsDialog = false }) {
          Text("Cancel")
        }
      }
    )
  }

  // Customer bill settlement dialog
  if (showPaymentSheet) {
    var settleMethod by remember { mutableStateOf("UPI Payment") }
    var selectedUpiApp by remember(installedUpiApps) { mutableStateOf(installedUpiApps.firstOrNull()) }
    var couponInput by remember { mutableStateOf("") }
    var couponStatusMsg by remember { mutableStateOf<String?>(null) }
    var couponIsError by remember { mutableStateOf(false) }

    AlertDialog(
      onDismissRequest = { showPaymentSheet = false },
      title = {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Default.Payment, contentDescription = null, tint = NandhiRed)
          Spacer(modifier = Modifier.width(8.dp))
          Text("Settle Service Bill", fontWeight = FontWeight.Bold)
        }
      },
      text = {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .imePadding(),
          verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Text("Amount Due:", fontSize = 13.sp, color = AutomotiveGray)
            Column(horizontalAlignment = Alignment.End) {
              Text("₹${booking.totalAmount}", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = NandhiRed)
              if (booking.discountAmount > 0) {
                Text("Discount Applied: -₹${booking.discountAmount}", fontSize = 11.sp, color = StatusGreen, fontWeight = FontWeight.Bold)
              }
            }
          }

          // Redeem In-App or External Coupon Code
          HorizontalDivider()
          Text("Redeem Coupon / External Promo Code:", fontWeight = FontWeight.Bold, fontSize = 12.sp)
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            OutlinedTextField(
              value = couponInput,
              onValueChange = {
                couponInput = it.uppercase()
                couponIsError = false
              },
              label = { Text("Promo Code") },
              placeholder = { Text("NANDHI100 / SAVE10") },
              singleLine = true,
              modifier = Modifier.weight(1f).testTag("payment_sheet_coupon_input")
            )
            Button(
              onClick = {
                val res = viewModel.applyCouponCodeToBooking(booking.id, couponInput)
                if (res.isSuccess) {
                  val updated = res.getOrNull()!!
                  couponIsError = false
                  couponStatusMsg = "Applied! Saved ₹${updated.discountAmount}. Payable: ₹${updated.totalAmount}"
                } else {
                  couponIsError = true
                  couponStatusMsg = res.exceptionOrNull()?.message ?: "Invalid coupon code"
                }
              },
              enabled = couponInput.isNotBlank(),
              colors = ButtonDefaults.buttonColors(containerColor = NandhiRed),
              shape = RoundedCornerShape(8.dp),
              modifier = Modifier.testTag("payment_sheet_apply_coupon_btn")
            ) {
              Text("Apply", fontSize = 12.sp, color = Color.White, fontWeight = FontWeight.Bold)
            }
          }
          if (couponStatusMsg != null) {
            Text(
              couponStatusMsg!!,
              fontSize = 11.sp,
              fontWeight = FontWeight.SemiBold,
              color = if (couponIsError) NandhiRed else StatusGreen
            )
          }
          if (availableCoupons.isNotEmpty()) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
              availableCoupons.forEach { c ->
                FilterChip(
                  selected = couponInput.equals(c.code, ignoreCase = true),
                  onClick = {
                    couponInput = c.code
                    val res = viewModel.applyCouponCodeToBooking(booking.id, c.code)
                    if (res.isSuccess) {
                      val updated = res.getOrNull()!!
                      couponIsError = false
                      couponStatusMsg = "Applied ${c.code}! Payable: ₹${updated.totalAmount}"
                    }
                  },
                  label = { Text("${c.code} (-${c.discountPercent}%)", fontSize = 11.sp) }
                )
              }
            }
          }

          HorizontalDivider()
          Text("Choose your payment method:", fontSize = 12.sp, color = AutomotiveGray, fontWeight = FontWeight.SemiBold)

          val options = listOf(
            "UPI Payment" to "Choose UPI apps installed on your device (GPay, PhonePe, Paytm)",
            "Online Payment (Razorpay)" to "Cards, NetBanking, Wallets & EMI via Razorpay Checkout"
          )

          options.forEach { (mode, desc) ->
            val isSel = settleMethod == mode
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = if (isSel) NandhiRedSoft else MaterialTheme.colorScheme.surfaceVariant,
              border = if (isSel) androidx.compose.foundation.BorderStroke(1.dp, NandhiRed) else null,
              modifier = Modifier
                .fillMaxWidth()
                .clickable { settleMethod = mode }
                .testTag("settle_method_${mode.take(6)}")
            ) {
              Column(modifier = Modifier.padding(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  RadioButton(selected = isSel, onClick = { settleMethod = mode })
                  Spacer(modifier = Modifier.width(8.dp))
                  Column {
                    Text(mode, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Text(desc, fontSize = 11.5.sp, color = AutomotiveGray)
                  }
                }
                if (isSel && mode.startsWith("UPI")) {
                  Spacer(modifier = Modifier.height(6.dp))
                  if (installedUpiApps.isNotEmpty()) {
                    Text("Installed Device UPI Apps:", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = NandhiRed)
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                      horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                      installedUpiApps.forEach { app ->
                        FilterChip(
                          selected = selectedUpiApp?.packageName == app.packageName,
                          onClick = { selectedUpiApp = app },
                          label = { Text(app.appName, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                        )
                      }
                      FilterChip(
                        selected = selectedUpiApp == null,
                        onClick = { selectedUpiApp = null },
                        label = { Text("UPI Chooser", fontSize = 11.sp) }
                      )
                    }
                  } else {
                    Text("System UPI Chooser will launch on Proceed.", fontSize = 11.sp, color = AutomotiveGray)
                  }
                }
              }
            }
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            showPaymentSheet = false
            val activity = context as? MainActivity
            if (settleMethod.contains("Razorpay", ignoreCase = true) || settleMethod == "Credit / Debit Card Payment") {
              activity?.startRazorpayCheckout(
                bookingId = booking.id,
                bookingNumber = booking.bookingNumber,
                amount = booking.totalAmount,
                customerName = booking.customerName,
                customerPhone = booking.customerPhone,
                customerEmail = viewModel.authSession.value.currentUser?.email ?: "",
                isNewBooking = false,
                paymentModeLabel = settleMethod
              )
            } else {
              activity?.launchUpiPayment(
                payeeVpa = BuildConfig.PLATFORM_UPI_ID,
                payeeName = booking.workshopName,
                amount = booking.totalAmount.toDouble(),
                note = "Bill for Booking #${booking.bookingNumber}",
                txnRef = "TXN_${booking.bookingNumber}_${System.currentTimeMillis()}",
                bookingId = booking.id,
                isNewBooking = false,
                targetPackage = selectedUpiApp?.packageName,
                targetAppLabel = selectedUpiApp?.appName
              )
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = NandhiRed),
          modifier = Modifier.testTag("proceed_settle_bill_btn")
        ) {
          Text("Proceed to Pay ₹${booking.totalAmount}")
        }
      },
      dismissButton = {
        TextButton(onClick = { showPaymentSheet = false }) { Text("Cancel") }
      }
    )
  }

  // Record customer payment dialog
  if (showStaffPaymentDialog) {
    var method by remember { mutableStateOf("Cash Received at Workshop Counter") }
    var referenceInput by remember { mutableStateOf("") }
    var isSubmitting by remember { mutableStateOf(false) }

    AlertDialog(
      onDismissRequest = { if (!isSubmitting) showStaffPaymentDialog = false },
      title = {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Default.Payments, contentDescription = null, tint = StatusGreen)
          Spacer(modifier = Modifier.width(8.dp))
          Text("Record Customer Payment", fontWeight = FontWeight.Bold)
        }
      },
      text = {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .imePadding(),
          verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          Text("Amount Due: ₹${booking.totalAmount}", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = NandhiRed)
          Text("Select payment method received from customer:", fontSize = 12.sp, color = AutomotiveGray)

          val methods = listOf(
            "Cash Received at Workshop Counter" to "Cash received at workshop counter",
            "Credit / Debit Card (POS)" to "Card swiped on workshop POS terminal",
            "Direct UPI / Bank Transfer" to "Payment verified in workshop bank account"
          )

          methods.forEach { (m, desc) ->
            val isSel = method == m
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = if (isSel) Color(0xFFECFDF5) else MaterialTheme.colorScheme.surfaceVariant,
              border = if (isSel) androidx.compose.foundation.BorderStroke(1.dp, StatusGreen) else null,
              modifier = Modifier.fillMaxWidth().clickable { method = m }
            ) {
              Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                RadioButton(selected = isSel, onClick = { method = m })
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                  Text(m, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                  Text(desc, fontSize = 11.5.sp, color = AutomotiveGray)
                }
              }
            }
          }

          OutlinedTextField(
            value = referenceInput,
            onValueChange = { referenceInput = it },
            label = { Text("Reference / Receipt No. (Optional)") },
            placeholder = { Text("e.g. POS-98234 or UPI Ref") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            isSubmitting = true
            val success = viewModel.recordCustomerPaymentByStaff(
              bookingId = booking.id,
              method = method,
              amount = booking.totalAmount,
              reference = referenceInput.trim().ifBlank { null }
            )
            isSubmitting = false
            if (success) {
              showStaffPaymentDialog = false
              android.widget.Toast.makeText(context, "Payment recorded successfully.", android.widget.Toast.LENGTH_LONG).show()
            } else {
              android.widget.Toast.makeText(context, "Only workshop owner, manager and accountant roles may use it.", android.widget.Toast.LENGTH_LONG).show()
            }
          },
          enabled = !isSubmitting,
          colors = ButtonDefaults.buttonColors(containerColor = StatusGreen)
        ) {
          Text("Confirm Payment Received")
        }
      },
      dismissButton = {
        TextButton(onClick = { showStaffPaymentDialog = false }) { Text("Cancel") }
      }
    )
  }
}
