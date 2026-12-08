package com.example.ui.screens.partner

import android.widget.Toast
import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*
import com.example.ui.viewmodel.NandhiViewModel
import com.example.ui.viewmodel.Screen

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PartnerAvailabilityScreen(
  viewModel: NandhiViewModel,
  modifier: Modifier = Modifier
) {
  BackHandler {
    viewModel.navigateTo(Screen.PartnerDashboard)
  }

  val context = LocalContext.current
  val workshop by viewModel.partnerWorkshop.collectAsState()

  val allDays = remember {
    listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")
  }

  // Local state initialized from workshop
  var selectedDays by remember(workshop?.id) {
    mutableStateOf<Set<String>>(
      workshop?.workingDays?.toSet() ?: setOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")
    )
  }

  var slotsList by remember(workshop?.id) {
    mutableStateOf<MutableList<String>>(
      workshop?.availableTimeSlots?.toMutableList() ?: mutableListOf(
        "09:30 AM - 10:30 AM",
        "11:30 AM - 12:30 PM",
        "02:00 PM - 03:00 PM",
        "03:30 PM - 04:30 PM",
        "05:00 PM - 06:00 PM"
      )
    )
  }

  var disabledSlots by remember(workshop?.id) {
    mutableStateOf<Set<String>>(workshop?.disabledTimeSlots?.toSet() ?: emptySet())
  }

  LaunchedEffect(workshop?.availableTimeSlots, workshop?.disabledTimeSlots) {
    workshop?.let { ws ->
      slotsList = ws.availableTimeSlots.toMutableList()
      disabledSlots = ws.disabledTimeSlots.toSet()
    }
  }

  var holidayDates by remember(workshop?.id) {
    mutableStateOf<List<String>>(workshop?.holidayDates ?: emptyList())
  }

  var showAddSlotDialog by remember { mutableStateOf(false) }
  var newSlotStart by remember { mutableStateOf("10:00 AM - 11:00 AM") }
  var editingSlotIndex by remember { mutableStateOf<Int?>(null) }
  var editingSlotText by remember { mutableStateOf("") }

  var showAddHolidayDialog by remember { mutableStateOf(false) }
  var newHolidayDate by remember { mutableStateOf("") }
  var isSaving by remember { mutableStateOf(false) }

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
            .padding(horizontal = 8.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          IconButton(onClick = { viewModel.navigateTo(Screen.PartnerDashboard) }) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
          }
          Column(modifier = Modifier.weight(1f)) {
            Text(
              "Availability & Slots",
              fontWeight = FontWeight.Bold,
              fontSize = 18.sp
            )
            Text(
              "${workshop?.name ?: "Workshop"} • Realtime Cloud Sync",
              fontSize = 11.sp,
              color = StatusGreen,
              fontWeight = FontWeight.Medium
            )
          }
        }
      }
    },
    bottomBar = {
      Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 6.dp,
        modifier = Modifier.fillMaxWidth()
      ) {
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(16.dp)
        ) {
          Button(
            onClick = {
              if (selectedDays.isEmpty()) {
                Toast.makeText(context, "Please select at least 1 working day", Toast.LENGTH_SHORT).show()
                return@Button
              }
              if (slotsList.isEmpty()) {
                Toast.makeText(context, "Please configure at least 1 booking time slot", Toast.LENGTH_SHORT).show()
                return@Button
              }
              isSaving = true
              viewModel.updateWorkshopAvailability(
                slots = slotsList.toList(),
                workingDays = selectedDays.toList(),
                holidayDates = holidayDates,
                disabledSlots = disabledSlots.toList()
              )
              Toast.makeText(context, "Real-time availability saved & synced to Cloud!", Toast.LENGTH_SHORT).show()
              isSaving = false
            },
            colors = ButtonDefaults.buttonColors(containerColor = NandhiRed),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
              .fillMaxWidth()
              .height(50.dp)
              .testTag("save_availability_button")
          ) {
            Icon(Icons.Default.CloudSync, contentDescription = null, tint = Color.White)
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              if (isSaving) "Syncing to Cloud..." else "Save & Sync Realtime",
              fontWeight = FontWeight.Bold,
              fontSize = 15.sp,
              color = Color.White
            )
          }
        }
      }
    }
  ) { padding ->
    LazyColumn(
      modifier = modifier
        .fillMaxSize()
        .padding(padding)
        .padding(horizontal = 16.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
      item { Spacer(modifier = Modifier.height(4.dp)) }

      // 1. Working Days Card
      item {
        Card(
          shape = RoundedCornerShape(16.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.CalendarMonth, contentDescription = null, tint = NandhiRed)
                Text("1. Working Days", fontWeight = FontWeight.Bold, fontSize = 15.sp)
              }
              Surface(
                color = StatusGreen.copy(alpha = 0.12f),
                shape = RoundedCornerShape(8.dp)
              ) {
                Text(
                  "${selectedDays.size} Days Open",
                  color = StatusGreen,
                  fontSize = 11.sp,
                  fontWeight = FontWeight.Bold,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
              }
            }

            Text(
              "Tap to toggle days when your workshop accepts vehicle check-ins and appointments:",
              fontSize = 12.sp,
              color = Color.Gray
            )

            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
              modifier = Modifier.fillMaxWidth()
            ) {
              allDays.forEach { day ->
                val isSelected = selectedDays.contains(day)
                FilterChip(
                  selected = isSelected,
                  onClick = {
                    selectedDays = if (isSelected) {
                      selectedDays - day
                    } else {
                      selectedDays + day
                    }
                  },
                  label = {
                    Text(
                      day.take(3),
                      fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                      fontSize = 12.sp
                    )
                  },
                  leadingIcon = if (isSelected) {
                    { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(14.dp)) }
                  } else null,
                  colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = NandhiRed,
                    selectedLabelColor = Color.White,
                    selectedLeadingIconColor = Color.White
                  )
                )
              }
            }
          }
        }
      }

      // 2. Time Slots Card
      item {
        Card(
          shape = RoundedCornerShape(16.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Schedule, contentDescription = null, tint = NandhiRed)
                Text("2. Booking Time Slots", fontWeight = FontWeight.Bold, fontSize = 15.sp)
              }
              IconButton(onClick = { showAddSlotDialog = true }) {
                Icon(Icons.Default.AddCircle, contentDescription = "Add Slot", tint = NandhiRed)
              }
            }

            Text(
              "Customers book appointments in these intervals. Real-time updates reflect instantly in customer app:",
              fontSize = 12.sp,
              color = Color.Gray
            )

            if (slotsList.isEmpty()) {
              Box(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center
              ) {
                Text("No active time slots. Click + to add.", color = Color.Gray, fontSize = 13.sp)
              }
            } else {
              val enabledCount = slotsList.count { !disabledSlots.contains(it) }
              Text(
                "$enabledCount of ${slotsList.size} slots enabled for customers",
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (enabledCount > 0) StatusGreen else NandhiRed
              )
              Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                slotsList.forEachIndexed { index, slot ->
                  val isEnabled = !disabledSlots.contains(slot)
                  Row(
                    modifier = Modifier
                      .fillMaxWidth()
                      .clip(RoundedCornerShape(10.dp))
                      .background(
                        if (isEnabled) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
                      )
                      .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(8.dp),
                      modifier = Modifier.weight(1f).padding(end = 6.dp)
                    ) {
                      Box(
                        modifier = Modifier
                          .size(24.dp)
                          .clip(CircleShape)
                          .background(if (isEnabled) NandhiRed.copy(alpha = 0.12f) else Color.Gray.copy(alpha = 0.15f)),
                        contentAlignment = Alignment.Center
                      ) {
                        Text(
                          "${index + 1}",
                          fontSize = 11.sp,
                          fontWeight = FontWeight.Bold,
                          color = if (isEnabled) NandhiRed else Color.Gray
                        )
                      }
                      Column(modifier = Modifier.weight(1f)) {
                        Text(
                          slot,
                          fontWeight = FontWeight.SemiBold,
                          fontSize = 13.sp,
                          color = if (isEnabled) MaterialTheme.colorScheme.onSurface else Color.Gray,
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis
                        )
                        Text(
                          if (isEnabled) "Enabled in Customer Login" else "Disabled for Customers",
                          fontSize = 10.5.sp,
                          color = if (isEnabled) StatusGreen else NandhiRed,
                          fontWeight = FontWeight.Medium
                        )
                      }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                      Switch(
                        checked = isEnabled,
                        onCheckedChange = { checked ->
                          disabledSlots = if (checked) disabledSlots - slot else disabledSlots + slot
                          viewModel.toggleWorkshopTimeSlot(slot, checked)
                        },
                        modifier = Modifier.testTag("toggle_slot_switch_$index")
                      )
                      IconButton(
                        onClick = {
                          editingSlotIndex = index
                          editingSlotText = slot
                        },
                        modifier = Modifier.size(32.dp).testTag("edit_slot_btn_$index")
                      ) {
                        Icon(
                          Icons.Default.Edit,
                          contentDescription = "Edit Slot",
                          tint = StatusBlue,
                          modifier = Modifier.size(16.dp)
                        )
                      }
                      IconButton(
                        onClick = {
                          slotsList = slotsList.toMutableList().also { it.removeAt(index) }
                          disabledSlots = disabledSlots - slot
                        },
                        modifier = Modifier.size(32.dp).testTag("delete_slot_btn_$index")
                      ) {
                        Icon(
                          Icons.Default.DeleteOutline,
                          contentDescription = "Remove Slot",
                          tint = Color.Red.copy(alpha = 0.8f),
                          modifier = Modifier.size(18.dp)
                        )
                      }
                    }
                  }
                }
              }
            }

            OutlinedButton(
              onClick = { showAddSlotDialog = true },
              shape = RoundedCornerShape(10.dp),
              modifier = Modifier.fillMaxWidth()
            ) {
              Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Add New Time Slot", fontSize = 13.sp)
            }
          }
        }
      }

      // 3. Blocked Dates / Custom Holidays Card
      item {
        Card(
          shape = RoundedCornerShape(16.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.EventBusy, contentDescription = null, tint = Color(0xFFD97706))
                Text("3. Closed / Holiday Dates", fontWeight = FontWeight.Bold, fontSize = 15.sp)
              }
              IconButton(onClick = { showAddHolidayDialog = true }) {
                Icon(Icons.Default.AddCircle, contentDescription = "Add Date", tint = Color(0xFFD97706))
              }
            }

            Text(
              "Block specific calendar dates (Festivals, Renovation, Staff Outing) so customers cannot book on those dates:",
              fontSize = 12.sp,
              color = Color.Gray
            )

            if (holidayDates.isEmpty()) {
              Text(
                "No custom holiday dates added. Workshop is open on all selected working days.",
                fontSize = 12.sp,
                color = Color.Gray,
                modifier = Modifier.padding(vertical = 4.dp)
              )
            } else {
              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
              ) {
                for (date in holidayDates) {
                  Surface(
                    color = Color.Red.copy(alpha = 0.08f),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color.Red.copy(alpha = 0.3f)),
                    shape = RoundedCornerShape(8.dp)
                  ) {
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                      horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                      Text(date, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color.Red)
                      Icon(
                        Icons.Default.Close,
                        contentDescription = "Remove",
                        tint = Color.Red,
                        modifier = Modifier
                          .size(14.dp)
                          .clickable {
                            holidayDates = holidayDates.filter { it != date }
                          }
                      )
                    }
                  }
                }
              }
            }
          }
        }
      }

      item { Spacer(modifier = Modifier.height(24.dp)) }
    }
  }

  // Dialog: Add Slot
  if (showAddSlotDialog) {
    AlertDialog(
      onDismissRequest = { showAddSlotDialog = false },
      title = { Text("Add Booking Time Slot", fontWeight = FontWeight.Bold) },
      text = {
        Column(
          modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding(),
          verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
          Text("Choose quick preset or enter custom slot timing:", fontSize = 13.sp)
          val presets = listOf(
            "08:00 AM - 09:00 AM",
            "10:00 AM - 11:00 AM",
            "12:30 PM - 01:30 PM",
            "04:00 PM - 05:00 PM",
            "06:00 PM - 07:00 PM",
            "07:00 PM - 08:00 PM"
          )
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            presets.forEach { p ->
              Surface(
                color = if (newSlotStart == p) NandhiRed.copy(alpha = 0.15f) else MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.clickable {
                  newSlotStart = p
                }
              ) {
                Text(
                  p,
                  fontSize = 11.sp,
                  fontWeight = FontWeight.Medium,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                )
              }
            }
          }

          OutlinedTextField(
            value = newSlotStart,
            onValueChange = { newSlotStart = it },
            label = { Text("Slot Name / Hours") },
            placeholder = { Text("e.g. 08:30 AM - 09:30 AM") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            if (newSlotStart.isNotBlank() && !slotsList.contains(newSlotStart.trim())) {
              slotsList = (slotsList + newSlotStart.trim()).toMutableList()
            }
            showAddSlotDialog = false
          },
          colors = ButtonDefaults.buttonColors(containerColor = NandhiRed)
        ) {
          Text("Add Slot", color = Color.White)
        }
      },
      dismissButton = {
        TextButton(onClick = { showAddSlotDialog = false }) {
          Text("Cancel")
        }
      }
    )
  }

  // Dialog: Edit Slot
  if (editingSlotIndex != null) {
    val targetIdx = editingSlotIndex!!
    val oldSlot = slotsList.getOrNull(targetIdx) ?: ""
    AlertDialog(
      onDismissRequest = { editingSlotIndex = null },
      title = { Text("Edit Booking Time Slot", fontWeight = FontWeight.Bold) },
      text = {
        Column(
          modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding()
        ) {
          OutlinedTextField(
            value = editingSlotText,
            onValueChange = { editingSlotText = it },
            label = { Text("Slot Timing") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            val trimmed = editingSlotText.trim()
            if (trimmed.isNotBlank() && targetIdx in slotsList.indices) {
              val wasDisabled = disabledSlots.contains(oldSlot)
              slotsList = slotsList.toMutableList().also { it[targetIdx] = trimmed }
              if (wasDisabled) {
                disabledSlots = (disabledSlots - oldSlot) + trimmed
              }
            }
            editingSlotIndex = null
          },
          colors = ButtonDefaults.buttonColors(containerColor = NandhiRed)
        ) { Text("Update Slot", color = Color.White) }
      },
      dismissButton = {
        TextButton(onClick = { editingSlotIndex = null }) { Text("Cancel") }
      }
    )
  }

  // Dialog: Add Holiday Date
  if (showAddHolidayDialog) {
    AlertDialog(
      onDismissRequest = { showAddHolidayDialog = false },
      title = { Text("Block Date (Holiday)", fontWeight = FontWeight.Bold) },
      text = {
        Column(
          modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding(),
          verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          Text("Enter date to block customer bookings:", fontSize = 13.sp)
          OutlinedTextField(
            value = newHolidayDate,
            onValueChange = { newHolidayDate = it },
            label = { Text("Date (e.g. 15 Nov 2026)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            if (newHolidayDate.isNotBlank() && !holidayDates.contains(newHolidayDate.trim())) {
              holidayDates = holidayDates + newHolidayDate.trim()
            }
            newHolidayDate = ""
            showAddHolidayDialog = false
          },
          colors = ButtonDefaults.buttonColors(containerColor = NandhiRed)
        ) {
          Text("Block Date", color = Color.White)
        }
      },
      dismissButton = {
        TextButton(onClick = { showAddHolidayDialog = false }) {
          Text("Cancel")
        }
      }
    )
  }
}
