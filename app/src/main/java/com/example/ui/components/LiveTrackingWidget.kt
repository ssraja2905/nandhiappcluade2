package com.example.ui.components

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Booking
import com.example.data.model.BookingStatus
import com.example.service.NandhiFirebaseMessagingService
import com.example.ui.theme.*

private val LIVE_TRACK_STEPS = listOf(
  BookingStatus.REQUESTED to "Booked",
  BookingStatus.ACCEPTED to "Accepted",
  BookingStatus.VEHICLE_RECEIVED to "Checked In",
  BookingStatus.SERVICE_STARTED to "In Bay",
  BookingStatus.SERVICE_COMPLETED to "QC Done",
  BookingStatus.READY_FOR_PICKUP to "Ready",
  BookingStatus.DELIVERED to "Delivered"
)

fun bookingLiveStepIndex(status: BookingStatus): Int = when (status) {
  BookingStatus.REQUESTED -> 1
  BookingStatus.ACCEPTED -> 2
  BookingStatus.VEHICLE_RECEIVED -> 3
  BookingStatus.SERVICE_STARTED -> 4
  BookingStatus.SERVICE_COMPLETED -> 5
  BookingStatus.READY_FOR_PICKUP -> 6
  BookingStatus.DELIVERED -> 7
  else -> 1
}

fun bookingLiveEtaLabel(booking: Booking): String = when (booking.status) {
  BookingStatus.REQUESTED -> "Confirming slot"
  BookingStatus.ACCEPTED -> "Slot: ${booking.scheduledTimeSlot}"
  BookingStatus.VEHICLE_RECEIVED -> "40-pt inspection"
  BookingStatus.SERVICE_STARTED -> "Bay work live"
  BookingStatus.SERVICE_COMPLETED -> "Final QC passed"
  BookingStatus.READY_FOR_PICKUP -> if (booking.isPaid) "Ready for handover" else "Pay & pick up"
  BookingStatus.DELIVERED -> "Delivered"
  else -> booking.status.display
}

@Composable
fun LiveServiceTrackingCard(
  booking: Booking,
  onOpenTracking: () -> Unit,
  modifier: Modifier = Modifier
) {
  val context = LocalContext.current
  val stepIdx = bookingLiveStepIndex(booking.status)
  val totalSteps = LIVE_TRACK_STEPS.size
  val progress = (stepIdx.toFloat() / totalSteps.toFloat()).coerceIn(0.14f, 1f)
  val etaLabel = bookingLiveEtaLabel(booking)
  var isPinnedToNotification by remember {
    mutableStateOf(NandhiFirebaseMessagingService.isLiveTrackingWidgetEnabled(context))
  }

  // Sync live ongoing notification + Android Home Screen AppWidget whenever booking state changes
  LaunchedEffect(booking.id, booking.status, booking.technicianName, booking.isPaid, isPinnedToNotification) {
    if (isPinnedToNotification) {
      NandhiFirebaseMessagingService.updateLiveTrackingNotification(
        context = context,
        bookingId = booking.id,
        bookingNumber = booking.bookingNumber,
        workshopName = booking.workshopName,
        vehicleLabel = "${booking.vehicle.make} ${booking.vehicle.model} (${booking.vehicle.regNumber})",
        statusLabel = booking.status.display,
        stepIndex = stepIdx,
        totalSteps = totalSteps,
        technicianName = booking.technicianName,
        etaLabel = etaLabel,
        isCompleted = booking.status == BookingStatus.DELIVERED || booking.status == BookingStatus.CANCELLED
      )
    }
  }

  val infiniteTransition = rememberInfiniteTransition(label = "live_pulse")
  val pulseAlpha by infiniteTransition.animateFloat(
    initialValue = 0.35f,
    targetValue = 1.0f,
    animationSpec = infiniteRepeatable(
      animation = tween(850, easing = FastOutSlowInEasing),
      repeatMode = RepeatMode.Reverse
    ),
    label = "pulse_alpha"
  )

  Card(
    shape = RoundedCornerShape(20.dp),
    elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
    colors = CardDefaults.cardColors(containerColor = Color.Transparent),
    modifier = modifier
      .fillMaxWidth()
      .clickable { onOpenTracking() }
      .testTag("active_booking_card")
  ) {
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .background(
          Brush.linearGradient(
            listOf(Color(0xFF0F172A), Color(0xFF1E293B))
          )
        )
        .border(1.dp, Color(0xFF334155), RoundedCornerShape(20.dp))
        .padding(16.dp)
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Header Row: Live Pulsing Pill + Pin Widget Toggle + Stage Pill
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
              .clip(RoundedCornerShape(20.dp))
              .background(NandhiRed.copy(alpha = 0.22f))
              .padding(horizontal = 10.dp, vertical = 4.dp)
          ) {
            Box(
              modifier = Modifier
                .size(8.dp)
                .alpha(pulseAlpha)
                .clip(CircleShape)
                .background(NandhiRed)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              "LIVE TRACKING • #${booking.bookingNumber}",
              color = Color.White,
              fontSize = 10.5.sp,
              fontWeight = FontWeight.ExtraBold
            )
          }

          Surface(
            color = Color.White.copy(alpha = 0.12f),
            shape = RoundedCornerShape(14.dp)
          ) {
            Text(
              "Step $stepIdx/$totalSteps",
              color = Color(0xFF38BDF8),
              fontSize = 11.sp,
              fontWeight = FontWeight.Bold,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
            )
          }
        }

        // Main Status & Workshop Info
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = booking.status.display,
            color = Color.White,
            fontSize = 17.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
          Text(
            text = "${booking.workshopName} • ${booking.vehicle.make} ${booking.vehicle.model} (${booking.vehicle.regNumber})",
            color = Color(0xFFCBD5E1),
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
          if (!booking.technicianName.isNullOrBlank()) {
            Text(
              text = "Technician: ${booking.technicianName} • $etaLabel",
              color = Color(0xFF7DD3FC),
              fontSize = 11.5.sp,
              fontWeight = FontWeight.SemiBold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
          }
        }

        // 7-Stage Segmented Live Progress Bar
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
          LIVE_TRACK_STEPS.forEachIndexed { idx, (_, shortLabel) ->
            val reached = (idx + 1) <= stepIdx
            val isCurrent = (idx + 1) == stepIdx
            Column(
              modifier = Modifier.weight(1f),
              horizontalAlignment = Alignment.CenterHorizontally
            ) {
              Box(
                modifier = Modifier
                  .fillMaxWidth()
                  .height(5.dp)
                  .clip(RoundedCornerShape(4.dp))
                  .background(
                    when {
                      isCurrent -> Color(0xFF38BDF8)
                      reached -> Color(0xFF22C55E)
                      else -> Color(0xFF334155)
                    }
                  )
              )
              if (isCurrent) {
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                  text = shortLabel,
                  color = Color(0xFF38BDF8),
                  fontSize = 9.sp,
                  fontWeight = FontWeight.Bold,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
                )
              }
            }
          }
        }

        // Progress summary + Quick Action Bar
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          OutlinedButton(
            onClick = {
              val next = !isPinnedToNotification
              isPinnedToNotification = next
              NandhiFirebaseMessagingService.setLiveTrackingWidgetEnabled(context, next)
              if (next) {
                NandhiFirebaseMessagingService.updateLiveTrackingNotification(
                  context = context,
                  bookingId = booking.id,
                  bookingNumber = booking.bookingNumber,
                  workshopName = booking.workshopName,
                  vehicleLabel = "${booking.vehicle.make} ${booking.vehicle.model} (${booking.vehicle.regNumber})",
                  statusLabel = booking.status.display,
                  stepIndex = stepIdx,
                  totalSteps = totalSteps,
                  technicianName = booking.technicianName,
                  etaLabel = etaLabel,
                  isCompleted = false
                )
              }
            },
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.outlinedButtonColors(
              contentColor = if (isPinnedToNotification) Color(0xFF4ADE80) else Color(0xFFCBD5E1)
            ),
            modifier = Modifier
              .heightIn(min = 40.dp)
              .testTag("live_tracker_pin_btn")
          ) {
            Icon(
              if (isPinnedToNotification) Icons.Default.NotificationsActive else Icons.Default.NotificationsOff,
              contentDescription = "Pin Live Tracker Notification",
              modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
              if (isPinnedToNotification) "Live Bar On" else "Pin Live",
              fontSize = 11.5.sp,
              fontWeight = FontWeight.Bold
            )
          }

          if (booking.workshopPhone.isNotBlank()) {
            OutlinedButton(
              onClick = {
                val cleanPhone = booking.workshopPhone.filter { it.isDigit() || it == '+' }
                if (cleanPhone.isNotBlank()) {
                  runCatching {
                    context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$cleanPhone")))
                  }
                }
              },
              contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
              shape = RoundedCornerShape(12.dp),
              colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
              modifier = Modifier
                .heightIn(min = 40.dp)
                .testTag("live_tracker_call_btn")
            ) {
              Icon(Icons.Default.Call, contentDescription = "Call Workshop", modifier = Modifier.size(15.dp))
              Spacer(modifier = Modifier.width(4.dp))
              Text("Call", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
            }
          }

          Spacer(modifier = Modifier.weight(1f))

          Button(
            onClick = onOpenTracking,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = NandhiRed, contentColor = Color.White),
            modifier = Modifier
              .heightIn(min = 40.dp)
              .testTag("live_tracker_open_btn")
          ) {
            Text("Live View", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.width(4.dp))
            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(14.dp))
          }
        }
      }
    }
  }
}

@Composable
fun FloatingLiveTrackingPill(
  booking: Booking,
  onClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  val stepIdx = bookingLiveStepIndex(booking.status)
  val progress = (stepIdx.toFloat() / LIVE_TRACK_STEPS.size.toFloat()).coerceIn(0.14f, 1f)

  Surface(
    shape = RoundedCornerShape(16.dp),
    color = Color(0xFF0F172A),
    tonalElevation = 6.dp,
    shadowElevation = 6.dp,
    modifier = modifier
      .fillMaxWidth()
      .padding(horizontal = 12.dp, vertical = 6.dp)
      .clickable { onClick() }
      .testTag("floating_live_tracking_pill")
  ) {
    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
          Box(
            modifier = Modifier
              .size(8.dp)
              .clip(CircleShape)
              .background(Color(0xFF22C55E))
          )
          Spacer(modifier = Modifier.width(8.dp))
          Column {
            Text(
              "LIVE • ${booking.status.display}",
              color = Color.White,
              fontSize = 12.5.sp,
              fontWeight = FontWeight.Bold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
            Text(
              "${booking.workshopName} • ${booking.vehicle.regNumber} (Step $stepIdx/7)",
              color = Color(0xFF94A3B8),
              fontSize = 11.sp,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
          }
        }
        Text(
          "Track →",
          color = Color(0xFF38BDF8),
          fontSize = 12.sp,
          fontWeight = FontWeight.ExtraBold
        )
      }
      Spacer(modifier = Modifier.height(6.dp))
      LinearProgressIndicator(
        progress = { progress },
        modifier = Modifier
          .fillMaxWidth()
          .height(4.dp)
          .clip(RoundedCornerShape(4.dp)),
        color = Color(0xFF38BDF8),
        trackColor = Color(0xFF334155)
      )
    }
  }
}

@Composable
fun PushNotificationSettingsDialog(
  onDismiss: () -> Unit
) {
  val context = LocalContext.current
  var latestUpdates by remember { mutableStateOf(NandhiFirebaseMessagingService.isLatestUpdatesEnabled(context)) }
  var customerBookings by remember { mutableStateOf(NandhiFirebaseMessagingService.isCustomerBookingUpdatesEnabled(context)) }
  var workshopAlerts by remember { mutableStateOf(NandhiFirebaseMessagingService.isWorkshopBookingAlertsEnabled(context)) }
  var liveTracking by remember { mutableStateOf(NandhiFirebaseMessagingService.isLiveTrackingWidgetEnabled(context)) }
  val hasOsPerm = NandhiFirebaseMessagingService.hasNotificationPermission(context)

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = NandhiRed)
        Spacer(modifier = Modifier.width(8.dp))
        Text("Push & Live Tracking", fontWeight = FontWeight.Bold, fontSize = 17.sp)
      }
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!hasOsPerm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
          Surface(
            color = Color(0xFFFEF3C7),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth()
          ) {
            Row(
              modifier = Modifier.padding(10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween
            ) {
              Text(
                "System notifications are turned off.",
                fontSize = 12.sp,
                color = Color(0xFF92400E),
                modifier = Modifier.weight(1f)
              )
              TextButton(
                onClick = {
                  val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                  }
                  runCatching { context.startActivity(intent) }
                }
              ) {
                Text("Enable", fontWeight = FontWeight.Bold)
              }
            }
          }
        }

        NotificationPrefRow(
          title = "Latest Updates & Announcements",
          subtitle = "New features, offers & platform alerts",
          checked = latestUpdates,
          onCheckedChange = {
            latestUpdates = it
            NandhiFirebaseMessagingService.setLatestUpdatesEnabled(context, it)
          }
        )
        HorizontalDivider()
        NotificationPrefRow(
          title = "Booking Status Updates (Customer)",
          subtitle = "Accepted, bay work, QC & ready alerts",
          checked = customerBookings,
          onCheckedChange = {
            customerBookings = it
            NandhiFirebaseMessagingService.setCustomerBookingUpdatesEnabled(context, it)
          }
        )
        HorizontalDivider()
        NotificationPrefRow(
          title = "Booking Received Alerts (Workshop)",
          subtitle = "Instant alert when new bookings arrive",
          checked = workshopAlerts,
          onCheckedChange = {
            workshopAlerts = it
            NandhiFirebaseMessagingService.setWorkshopBookingAlertsEnabled(context, it)
          }
        )
        HorizontalDivider()
        NotificationPrefRow(
          title = "Live Service Tracking Widget",
          subtitle = "Ongoing status bar & home screen tracker",
          checked = liveTracking,
          onCheckedChange = {
            liveTracking = it
            NandhiFirebaseMessagingService.setLiveTrackingWidgetEnabled(context, it)
          }
        )
      }
    },
    confirmButton = {
      Button(
        onClick = onDismiss,
        modifier = Modifier.testTag("push_prefs_done_btn")
      ) {
        Text("Done")
      }
    }
  )
}

@Composable
private fun NotificationPrefRow(
  title: String,
  subtitle: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween
  ) {
    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
      Text(title, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp)
      Text(subtitle, fontSize = 11.5.sp, color = AutomotiveGray)
    }
    Switch(checked = checked, onCheckedChange = onCheckedChange)
  }
}
