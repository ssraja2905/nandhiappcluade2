package com.example.ui.screens.customer

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Vehicle
import com.example.data.model.VehicleType
import com.example.ui.components.AddVehicleDialog
import com.example.ui.components.HsrpNumberPlate
import com.example.ui.theme.*
import com.example.ui.viewmodel.NandhiViewModel
import com.example.ui.viewmodel.Screen

@Composable
fun GarageScreen(
  viewModel: NandhiViewModel,
  modifier: Modifier = Modifier
) {
  BackHandler {
    viewModel.navigateTo(Screen.CustomerHome)
  }

  val vehicles by viewModel.vehicles.collectAsState()
  val selectedVehicleId by viewModel.selectedVehicleId.collectAsState()
  val lastCloudError by viewModel.lastCloudError.collectAsState()

  var editingVehicle by remember { mutableStateOf<Vehicle?>(null) }
  var deletingVehicle by remember { mutableStateOf<Vehicle?>(null) }
  var actionBanner by remember { mutableStateOf<String?>(null) }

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
          IconButton(
            onClick = { viewModel.navigateTo(Screen.CustomerHome) },
            modifier = Modifier.testTag("garage_back_button")
          ) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
          }
          Column(modifier = Modifier.weight(1f)) {
            Text(
              "My Vehicle Garage",
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontSize = 18.sp)
            )
            Text(
              "${vehicles.size} ${if (vehicles.size == 1) "vehicle" else "vehicles"} saved",
              fontSize = 11.sp,
              color = AutomotiveGray
            )
          }
          IconButton(
            onClick = { viewModel.openAddVehicleDialog(true) },
            modifier = Modifier.testTag("garage_header_add_vehicle_button")
          ) {
            Icon(Icons.Default.AddCircleOutline, contentDescription = "Add Vehicle", tint = NandhiRed)
          }
        }
      }
    },
    floatingActionButton = {
      ExtendedFloatingActionButton(
        onClick = { viewModel.openAddVehicleDialog(true) },
        icon = { Icon(Icons.Default.Add, contentDescription = "Add Vehicle") },
        text = { Text("Add Vehicle", fontWeight = FontWeight.Bold) },
        containerColor = NandhiRed,
        contentColor = Color.White,
        modifier = Modifier
          .navigationBarsPadding()
          .testTag("add_vehicle_fab")
      )
    }
  ) { innerPadding ->
    LazyColumn(
      modifier = modifier
        .fillMaxSize()
        .padding(innerPadding)
        .background(MaterialTheme.colorScheme.background),
      contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 96.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
      if (lastCloudError != null) {
        item {
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = Color(0xFFFEE2E2),
            modifier = Modifier.fillMaxWidth().testTag("garage_cloud_error_banner")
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
      }

      if (actionBanner != null) {
        item {
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = StatusGreenBg,
            modifier = Modifier.fillMaxWidth().testTag("garage_action_banner")
          ) {
            Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
              Icon(Icons.Default.CheckCircle, contentDescription = null, tint = StatusGreen)
              Spacer(modifier = Modifier.width(10.dp))
              Text(
                actionBanner!!,
                color = StatusGreen,
                fontWeight = FontWeight.Bold,
                fontSize = 12.5.sp,
                modifier = Modifier.weight(1f)
              )
              IconButton(onClick = { actionBanner = null }) {
                Icon(Icons.Default.Close, contentDescription = "Dismiss", tint = StatusGreen, modifier = Modifier.size(16.dp))
              }
            }
          }
        }
      }

      item {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = MaterialTheme.colorScheme.surfaceVariant,
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Info, contentDescription = null, tint = NandhiRed, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(10.dp))
            Text(
              "Add, edit, or remove your vehicles anytime. Keep tyre specs, odometer, and insurance/PUC dates updated for accurate alerts.",
              style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp)
            )
          }
        }
      }

      if (vehicles.isEmpty()) {
        item {
          Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp)
          ) {
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.Center
            ) {
              Box(
                modifier = Modifier
                  .size(64.dp)
                  .clip(CircleShape)
                  .background(NandhiRedSoft),
                contentAlignment = Alignment.Center
              ) {
                Icon(
                  Icons.Default.DirectionsCar,
                  contentDescription = null,
                  tint = NandhiRed,
                  modifier = Modifier.size(32.dp)
                )
              }
              Spacer(modifier = Modifier.height(14.dp))
              Text(
                "No Vehicles in Your Garage",
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp,
                color = MaterialTheme.colorScheme.onSurface
              )
              Spacer(modifier = Modifier.height(6.dp))
              Text(
                "Add your car, SUV, bike, or commercial vehicle to schedule services and track maintenance reminders.",
                fontSize = 13.sp,
                color = AutomotiveGray,
                textAlign = TextAlign.Center
              )
              Spacer(modifier = Modifier.height(18.dp))
              Button(
                onClick = { viewModel.openAddVehicleDialog(true) },
                colors = ButtonDefaults.buttonColors(containerColor = NandhiRed),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.testTag("empty_add_vehicle_button")
              ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Add Vehicle", fontWeight = FontWeight.Bold)
              }
            }
          }
        }
      } else {
        items(vehicles, key = { it.id }) { v ->
          val isDefault = selectedVehicleId == v.id
          Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = if (isDefault) BorderStroke(1.5.dp, NandhiRed) else null,
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier.fillMaxWidth().testTag("vehicle_card_${v.id}")
          ) {
            Column(modifier = Modifier.padding(16.dp)) {
              // Title & Badges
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
                      .size(42.dp)
                      .clip(CircleShape)
                      .background(if (isDefault) NandhiRedSoft else MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                  ) {
                    Icon(
                      imageVector = when (v.type) {
                        VehicleType.BIKE -> Icons.Default.TwoWheeler
                        VehicleType.COMMERCIAL -> Icons.Default.LocalShipping
                        else -> Icons.Default.DirectionsCar
                      },
                      contentDescription = v.type.name,
                      tint = if (isDefault) NandhiRed else MaterialTheme.colorScheme.onSurface
                    )
                  }
                  Spacer(modifier = Modifier.width(10.dp))
                  Column {
                    val titleText = buildString {
                      append("${v.make} ${v.model}")
                      if (v.variant.isNotBlank()) append(" ${v.variant}")
                    }
                    Text(titleText, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text(
                      "${v.year} • ${v.fuelType.name} • ${v.type.name}",
                      fontSize = 12.sp,
                      color = AutomotiveGray
                    )
                  }
                }

                if (isDefault) {
                  Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = NandhiRedSoft
                  ) {
                    Text(
                      "PRIMARY",
                      style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        color = NandhiRed,
                        fontSize = 10.sp
                      ),
                      modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                  }
                }
              }

              Spacer(modifier = Modifier.height(14.dp))

              // HSRP Number Plate & Specs
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                HsrpNumberPlate(regNumber = v.regNumber)

                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                  Column(horizontalAlignment = Alignment.End) {
                    Text("TYRE SPEC", fontSize = 9.5.sp, color = AutomotiveGray, fontWeight = FontWeight.SemiBold)
                    Text(v.tyreSize.ifBlank { "—" }, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                  }
                  Column(horizontalAlignment = Alignment.End) {
                    Text("ODOMETER", fontSize = 9.5.sp, color = AutomotiveGray, fontWeight = FontWeight.SemiBold)
                    Text("${v.odometerKm} km", fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                  }
                }
              }

              Spacer(modifier = Modifier.height(10.dp))

              // Service & Expiry Dates
              Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.fillMaxWidth()
              ) {
                Column(
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                  verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                  ) {
                    Text("Insurance Expiry: ${v.insuranceExpiryDate.ifBlank { "—" }}", fontSize = 11.sp, color = AutomotiveGray)
                    Text("PUC: ${v.pollutionExpiryDate.ifBlank { "—" }}", fontSize = 11.sp, color = AutomotiveGray)
                  }
                  if (v.lastServiceDate.isNotBlank()) {
                    Text(
                      "Last Serviced: ${v.lastServiceDate}",
                      fontSize = 11.sp,
                      color = AutomotiveGray
                    )
                  }
                }
              }

              Spacer(modifier = Modifier.height(12.dp))
              HorizontalDivider()
              Spacer(modifier = Modifier.height(8.dp))

              // Actions: Set Primary, Edit, Delete
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                if (!isDefault) {
                  TextButton(
                    onClick = {
                      viewModel.selectVehicle(v.id)
                      actionBanner = "${v.make} ${v.model} set as primary vehicle."
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier.testTag("set_primary_vehicle_${v.id}")
                  ) {
                    Icon(Icons.Default.StarOutline, contentDescription = null, tint = NandhiRed, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Set Primary", color = NandhiRed, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1, softWrap = false)
                  }
                } else {
                  Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = StatusGreen, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Selected", fontSize = 12.sp, color = StatusGreen, fontWeight = FontWeight.SemiBold)
                  }
                }

                Row(
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  OutlinedButton(
                    onClick = { editingVehicle = v },
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier
                      .defaultMinSize(minHeight = 48.dp)
                      .testTag("edit_vehicle_button_${v.id}")
                  ) {
                    Icon(Icons.Default.Edit, contentDescription = "Edit ${v.make} ${v.model}", modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Edit", fontWeight = FontWeight.SemiBold, fontSize = 12.sp, maxLines = 1, softWrap = false)
                  }

                  OutlinedButton(
                    onClick = { deletingVehicle = v },
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = NandhiRed),
                    border = BorderStroke(1.dp, NandhiRed.copy(alpha = 0.5f)),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier
                      .defaultMinSize(minHeight = 48.dp)
                      .testTag("delete_vehicle_button_${v.id}")
                  ) {
                    Icon(Icons.Default.DeleteOutline, contentDescription = "Delete ${v.make} ${v.model}", tint = NandhiRed, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Delete", color = NandhiRed, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, maxLines = 1, softWrap = false)
                  }
                }
              }
            }
          }
        }
      }
    }
  }

  // Edit Vehicle Details Dialog
  editingVehicle?.let { vehicleToEdit ->
    AddVehicleDialog(
      existingVehicle = vehicleToEdit.copy(isDefault = selectedVehicleId == vehicleToEdit.id),
      onDismiss = { editingVehicle = null },
      onAddVehicle = { updated ->
        viewModel.updateVehicle(updated)
        if (!updated.isDefault && selectedVehicleId == updated.id) {
          val fallback = vehicles.firstOrNull { it.id != updated.id }
          if (fallback != null) viewModel.selectVehicle(fallback.id)
        }
        actionBanner = "${updated.make} ${updated.model} (${updated.regNumber}) updated & synced to cloud."
        editingVehicle = null
      }
    )
  }

  // Delete Vehicle Confirmation Dialog
  deletingVehicle?.let { vehicleToDelete ->
    AlertDialog(
      onDismissRequest = { deletingVehicle = null },
      icon = {
        Icon(Icons.Default.DeleteForever, contentDescription = null, tint = NandhiRed)
      },
      title = {
        Text("Delete Vehicle?", fontWeight = FontWeight.Bold)
      },
      text = {
        Text(
          "Are you sure you want to remove ${vehicleToDelete.make} ${vehicleToDelete.model} (${vehicleToDelete.regNumber}) from your garage? This will also delete it from your cloud account."
        )
      },
      confirmButton = {
        Button(
          onClick = {
            viewModel.removeVehicle(vehicleToDelete.id)
            actionBanner = "${vehicleToDelete.make} ${vehicleToDelete.model} removed from your garage."
            deletingVehicle = null
          },
          colors = ButtonDefaults.buttonColors(
            containerColor = NandhiRed,
            contentColor = Color.White
          ),
          modifier = Modifier.testTag("confirm_delete_vehicle_button")
        ) {
          Text("Delete Vehicle", fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(
          onClick = { deletingVehicle = null },
          modifier = Modifier.testTag("cancel_delete_vehicle_button")
        ) {
          Text("Cancel")
        }
      }
    )
  }
}
