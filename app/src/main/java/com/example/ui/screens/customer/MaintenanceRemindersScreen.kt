package com.example.ui.screens.customer

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.BookingStatus
import com.example.data.model.ReminderLeadStatus
import com.example.data.model.ReminderType
import com.example.ui.theme.*
import com.example.ui.viewmodel.NandhiViewModel
import com.example.ui.viewmodel.Screen

@Composable
fun MaintenanceRemindersScreen(
  viewModel: NandhiViewModel,
  modifier: Modifier = Modifier
) {
  BackHandler {
    viewModel.navigateTo(Screen.CustomerHome)
  }

  val reminders by viewModel.reminders.collectAsState()
  val crmReminders by viewModel.serviceReminderLeads.collectAsState()
  val bookings by viewModel.bookings.collectAsState()

  // Disappears automatically once the mentioned service is done, or if dismissed
  val activeReminders = reminders.filter { rem ->
    if (rem.isDismissed) return@filter false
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
          IconButton(onClick = { viewModel.navigateTo(Screen.CustomerHome) }) {
            Icon(Icons.Default.ArrowBack, contentDescription = "Back")
          }
          Text(
            "Vehicle Health & Reminders",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontSize = 18.sp),
            modifier = Modifier.weight(1f)
          )
          IconButton(
            onClick = { viewModel.openAddReminderDialog(true) },
            modifier = Modifier.testTag("add_reminder_button")
          ) {
            Icon(Icons.Default.AddAlarm, contentDescription = "Add", tint = NandhiRed)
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
      verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
      item {
        Card(
          shape = RoundedCornerShape(14.dp),
          colors = CardDefaults.cardColors(containerColor = AutomotiveBlack)
        ) {
          Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(Icons.Default.CheckCircle, contentDescription = null, tint = StatusGreen, modifier = Modifier.size(20.dp))
              Spacer(modifier = Modifier.width(8.dp))
              Text("Digital Vehicle Health Passport", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
              "NandhiApp tracks manufacturer service intervals, wheel alignment wear cycles, and government compliance deadlines.",
              style = MaterialTheme.typography.bodySmall.copy(color = Color(0xFFD1D5DB), fontSize = 12.sp)
            )
          }
        }
      }

      val activeCrmReminders = crmReminders.filter {
        it.status == ReminderLeadStatus.DUE || it.status == ReminderLeadStatus.DUE_SOON || it.status == ReminderLeadStatus.OVERDUE
      }
      if (activeCrmReminders.isNotEmpty()) {
        item {
          Spacer(modifier = Modifier.height(4.dp))
          Text("Garage Workshop Service Advisories", fontWeight = FontWeight.Bold, fontSize = 15.sp)
        }
        items(activeCrmReminders) { crmLead ->
          Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = androidx.compose.foundation.BorderStroke(1.dp, StatusOrange.copy(alpha = 0.5f)),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier.fillMaxWidth().testTag("crm_reminder_${crmLead.id}")
          ) {
            Column(modifier = Modifier.padding(16.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                  Box(
                    modifier = Modifier.size(36.dp).clip(CircleShape).background(StatusOrangeBg),
                    contentAlignment = Alignment.Center
                  ) {
                    Icon(Icons.Default.Build, contentDescription = null, tint = StatusOrange, modifier = Modifier.size(18.dp))
                  }
                  Spacer(modifier = Modifier.width(10.dp))
                  Column {
                    Text(crmLead.serviceType, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text("Vehicle: ${crmLead.vehicleName}", fontSize = 12.sp, color = AutomotiveGray)
                  }
                }
                Surface(shape = RoundedCornerShape(6.dp), color = StatusOrangeBg) {
                  Text(
                    text = "DUE: ${crmLead.dueDate}",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = StatusOrange,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                  )
                }
              }

              Spacer(modifier = Modifier.height(10.dp))
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
              ) {
                Button(
                  onClick = {
                    viewModel.navigateTo(Screen.WorkshopExplore)
                  },
                  colors = ButtonDefaults.buttonColors(containerColor = NandhiRed),
                  shape = RoundedCornerShape(8.dp),
                  contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                ) {
                  Text("Book Workshop Slot", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
              }
            }
          }
        }
      }

      if (activeReminders.isEmpty()) {
        item {
          Box(modifier = Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
            Text("All maintenance items are up to date!", color = AutomotiveGray)
          }
        }
      } else {
        items(activeReminders) { rem ->
          Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = if (rem.isUrgent) androidx.compose.foundation.BorderStroke(1.5.dp, StatusOrange) else null,
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier.fillMaxWidth()
          ) {
            Column(modifier = Modifier.padding(16.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
              ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Box(
                    modifier = Modifier
                      .size(38.dp)
                      .clip(CircleShape)
                      .background(if (rem.isUrgent) StatusOrangeBg else NandhiRedSoft),
                    contentAlignment = Alignment.Center
                  ) {
                    Icon(
                      imageVector = when (rem.type) {
                        ReminderType.WHEEL_ALIGNMENT -> Icons.Default.SyncAlt
                        ReminderType.ENGINE_OIL -> Icons.Default.Build
                        ReminderType.BATTERY_CHECK -> Icons.Default.BatteryChargingFull
                        ReminderType.INSURANCE_RENEWAL -> Icons.Default.Security
                        else -> Icons.Default.Alarm
                      },
                      contentDescription = null,
                      tint = if (rem.isUrgent) StatusOrange else NandhiRed
                    )
                  }
                  Spacer(modifier = Modifier.width(10.dp))
                  Column {
                    Text(rem.title, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text(rem.vehicleName, fontSize = 12.sp, color = AutomotiveGray)
                  }
                }

                if (rem.isUrgent) {
                  Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = StatusOrangeBg
                  ) {
                    Text(
                      "ACTION REQUIRED",
                      style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, color = StatusOrange, fontSize = 9.5.sp),
                      modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                  }
                }
              }

              Spacer(modifier = Modifier.height(10.dp))
              Text(
                rem.dueInfo,
                style = MaterialTheme.typography.bodyMedium.copy(
                  fontWeight = FontWeight.SemiBold,
                  fontSize = 13.sp,
                  color = if (rem.isUrgent) Color(0xFFB45309) else AutomotiveBlack
                )
              )

              Spacer(modifier = Modifier.height(12.dp))
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  TextButton(onClick = { viewModel.dismissReminder(rem.id) }) {
                    Text("Dismiss", color = AutomotiveGray, fontSize = 12.sp)
                  }
                  Spacer(modifier = Modifier.width(4.dp))
                  OutlinedButton(
                    onClick = { viewModel.dismissReminder(rem.id) },
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                  ) {
                    Icon(Icons.Default.Check, contentDescription = null, tint = StatusGreen, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Service Done", fontSize = 11.sp, color = StatusGreen, fontWeight = FontWeight.Bold)
                  }
                }

                Button(
                  onClick = {
                    val categoryTarget = when (rem.type) {
                      ReminderType.WHEEL_ALIGNMENT -> "cat_align"
                      ReminderType.ENGINE_OIL -> "cat_service"
                      ReminderType.BATTERY_CHECK -> "cat_battery"
                      else -> null
                    }
                    viewModel.selectCategory(categoryTarget)
                    viewModel.navigateTo(Screen.WorkshopExplore)
                  },
                  colors = ButtonDefaults.buttonColors(
                    containerColor = NandhiRed,
                    contentColor = Color.White
                  ),
                  shape = RoundedCornerShape(8.dp),
                  contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                ) {
                  Text("Book Service", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, softWrap = false)
                }
              }
            }
          }
        }
      }
    }
  }
}
