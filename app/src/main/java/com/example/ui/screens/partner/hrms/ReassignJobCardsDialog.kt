package com.example.ui.screens.partner.hrms

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.window.Dialog
import com.example.data.model.JobCard
import com.example.data.model.WorkshopEmployee
import com.example.ui.theme.*

// Prompts to reassign open job cards before deactivating a staff member.
@Composable
fun ReassignJobCardsDialog(
  employee: WorkshopEmployee,
  openJobCards: List<JobCard>,
  availableStaff: List<WorkshopEmployee>,
  onDismiss: () -> Unit,
  onConfirmReassignmentAndDeactivate: (reassignToEmployeeId: String) -> Unit
) {
  var selectedTargetEmployeeId by remember {
    mutableStateOf(availableStaff.firstOrNull { it.id != employee.id && it.isActive }?.id ?: "")
  }

  Dialog(onDismissRequest = onDismiss) {
    Card(
      shape = RoundedCornerShape(18.dp),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
      modifier = Modifier
        .fillMaxWidth(0.95f)
        .imePadding()
        .padding(4.dp)
        .testTag("reassign_job_cards_dialog")
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Warning, contentDescription = null, tint = NandhiRed, modifier = Modifier.size(24.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Column {
              Text("Reassign Open Job Cards", fontWeight = FontWeight.Bold, fontSize = 16.sp)
              Text("Required before deactivating staff member", fontSize = 11.5.sp, color = AutomotiveGray)
            }
          }
          IconButton(onClick = onDismiss) {
            Icon(Icons.Default.Close, contentDescription = "Close")
          }
        }

        Surface(
          shape = RoundedCornerShape(10.dp),
          color = Color(0xFFFEF2F2),
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Info, contentDescription = null, tint = NandhiRed, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = "${employee.name} (${employee.employeeId}) currently has ${openJobCards.size} active work order(s) assigned. Please select an active staff member to take over these vehicles.",
              fontSize = 12.sp,
              color = Color(0xFF991B1B),
              lineHeight = 16.sp
            )
          }
        }

        // List of Open Job Cards
        Text("Pending Vehicles & Job Cards (${openJobCards.size}):", fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
        LazyColumn(
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 140.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          items(openJobCards) { jc ->
            Surface(
              shape = RoundedCornerShape(8.dp),
              color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
              modifier = Modifier.fillMaxWidth()
            ) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Column {
                  Text(jc.jobCardNumber, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                  Text("${jc.vehicleRegNumber} • ${jc.vehicleMakeModel}", fontSize = 11.sp, color = AutomotiveGray)
                }
                Surface(shape = RoundedCornerShape(4.dp), color = StatusBlueBg) {
                  Text(
                    text = jc.stage.displayName,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = StatusBlue,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                  )
                }
              }
            }
          }
        }

        // Select New Assignee
        Text("Reassign All Open Jobs To:", fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
        LazyColumn(
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 160.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          val activeColleagues = availableStaff.filter { it.id != employee.id && it.isActive }
          items(activeColleagues) { staff ->
            val isSelected = selectedTargetEmployeeId == staff.id
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(if (isSelected) NandhiRedSoft else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                .clickable { selectedTargetEmployeeId = staff.id }
                .padding(10.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Column {
                Text(staff.name, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text("${staff.employeeId} • ${staff.role.displayName} • Shift: ${staff.shift}", fontSize = 11.sp, color = AutomotiveGray)
              }
              if (isSelected) {
                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = NandhiRed, modifier = Modifier.size(18.dp))
              }
            }
          }
        }

        Spacer(modifier = Modifier.height(4.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.End
        ) {
          TextButton(onClick = onDismiss) { Text("Cancel") }
          Spacer(modifier = Modifier.width(8.dp))
          Button(
            onClick = {
              if (selectedTargetEmployeeId.isNotBlank()) {
                onConfirmReassignmentAndDeactivate(selectedTargetEmployeeId)
              }
            },
            enabled = selectedTargetEmployeeId.isNotBlank(),
            colors = ButtonDefaults.buttonColors(containerColor = NandhiRed),
            modifier = Modifier.testTag("confirm_reassignment_btn")
          ) {
            Text("Reassign & Deactivate Staff")
          }
        }
      }
    }
  }
}
