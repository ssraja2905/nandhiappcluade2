package com.example.ui.screens.partner.hrms

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.model.*
import com.example.ui.theme.*

// Leave applications, balances, and manager approval actions.
@Composable
fun LeavesSubTab(
  leaves: List<LeaveApplication>,
  employees: List<WorkshopEmployee>,
  currentRole: EmployeeRole,
  activeReviewerName: String = "Workshop Manager",
  onApplyLeave: () -> Unit,
  onReviewLeave: (applicationId: String, status: ApprovalStatus, reviewedBy: String, reviewReason: String?) -> Unit
) {
  val canReviewLeaves = WorkshopRolePermissionManager.canApproveLeaves(currentRole)

  var reviewDialogLeave by remember { mutableStateOf<LeaveApplication?>(null) }
  var reviewDecision by remember { mutableStateOf<ApprovalStatus?>(null) }
  var reviewReasonText by remember { mutableStateOf("") }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp)
  ) {
    // Header Row
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
          Text(
            "Staff Leave Requests & Balances",
            fontWeight = FontWeight.Bold,
            fontSize = 15.5.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
          )
          Text(
            "Annual allocations, balance tracking and manager sign-off",
            fontSize = 12.sp,
            color = AutomotiveGray,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
          )
        }
        Button(
          onClick = onApplyLeave,
          colors = ButtonDefaults.buttonColors(containerColor = NandhiRed),
          shape = RoundedCornerShape(8.dp),
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
          modifier = Modifier.heightIn(min = 40.dp).testTag("apply_leave_btn")
        ) {
          Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(4.dp))
          Text("Apply Leave", fontSize = 12.sp, maxLines = 1, softWrap = false)
        }
      }
    }

    // Leave Balances Summary Card
    item {
      Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth().testTag("leave_balances_card")
      ) {
        Column(modifier = Modifier.padding(14.dp)) {
          Text("Active Staff Annual Leave Balances (18 Days Quota)", fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
          Spacer(modifier = Modifier.height(10.dp))
          employees.filter { it.isActive }.take(5).forEach { emp ->
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Text(
                "${emp.name} (${emp.employeeId})",
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(end = 8.dp)
              )
              Surface(shape = RoundedCornerShape(4.dp), color = StatusGreenBg) {
                Text(
                  "${emp.leaveBalance} days remaining",
                  fontSize = 11.sp,
                  fontWeight = FontWeight.Bold,
                  color = StatusGreen,
                  maxLines = 1,
                  softWrap = false,
                  modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                )
              }
            }
          }
        }
      }
    }

    // Leave Applications List
    if (leaves.isEmpty()) {
      item {
        Card(
          shape = RoundedCornerShape(12.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          modifier = Modifier.fillMaxWidth()
        ) {
          Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
            Text("No leave requests on file.", color = AutomotiveGray, fontSize = 13.sp)
          }
        }
      }
    } else {
      items(leaves) { leave ->
        val emp = employees.find { it.id == leave.employeeId }

        Card(
          shape = RoundedCornerShape(14.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("leave_card_${leave.id}")
        ) {
          Column(modifier = Modifier.padding(14.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                  leave.employeeName,
                  fontWeight = FontWeight.Bold,
                  fontSize = 15.sp,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
                )
                Text(
                  "${leave.leaveType} • ${leave.startDate} to ${leave.endDate}",
                  fontSize = 12.sp,
                  color = AutomotiveGray,
                  maxLines = 2,
                  overflow = TextOverflow.Ellipsis
                )
              }
              Surface(
                shape = RoundedCornerShape(6.dp),
                color = when (leave.status) {
                  ApprovalStatus.APPROVED -> StatusGreenBg
                  ApprovalStatus.PENDING -> StatusOrangeBg
                  ApprovalStatus.REJECTED -> Color(0xFFFEE2E2)
                }
              ) {
                Text(
                  text = leave.status.display,
                  fontSize = 11.sp,
                  fontWeight = FontWeight.Bold,
                  maxLines = 1,
                  softWrap = false,
                  color = when (leave.status) {
                    ApprovalStatus.APPROVED -> StatusGreen
                    ApprovalStatus.PENDING -> StatusOrange
                    ApprovalStatus.REJECTED -> NandhiRed
                  },
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
              }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text("Reason: \"${leave.reason}\"", fontSize = 12.5.sp, fontStyle = androidx.compose.ui.text.font.FontStyle.Italic)

            if (emp != null) {
              Spacer(modifier = Modifier.height(4.dp))
              Text("Leave Balance Remaining: ${leave.leaveBalanceRemaining} days", fontSize = 11.sp, color = AutomotiveGray)
            }

            if (leave.reviewedBy != null) {
              Spacer(modifier = Modifier.height(6.dp))
              Text("Reviewed by: ${leave.reviewedBy} • Note: ${leave.reviewReason ?: "None"}", fontSize = 11.5.sp, color = AutomotiveGray)
            }

            if (leave.status == ApprovalStatus.PENDING && canReviewLeaves) {
              Spacer(modifier = Modifier.height(10.dp))
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
              ) {
                OutlinedButton(
                  onClick = {
                    reviewDialogLeave = leave
                    reviewDecision = ApprovalStatus.REJECTED
                    reviewReasonText = "Staffing shortage on service bays"
                  },
                  shape = RoundedCornerShape(8.dp),
                  colors = ButtonDefaults.outlinedButtonColors(contentColor = NandhiRed),
                  contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                  modifier = Modifier.weight(1f).heightIn(min = 42.dp)
                ) {
                  Text("Reject", fontSize = 12.sp, maxLines = 1, softWrap = false)
                }
                Button(
                  onClick = {
                    reviewDialogLeave = leave
                    reviewDecision = ApprovalStatus.APPROVED
                    reviewReasonText = "Approved - bay cover verified"
                  },
                  shape = RoundedCornerShape(8.dp),
                  colors = ButtonDefaults.buttonColors(containerColor = StatusGreen),
                  contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                  modifier = Modifier.weight(1f).heightIn(min = 42.dp)
                ) {
                  Text("Approve Leave", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                }
              }
            }
          }
        }
      }
    }
  }

  // Review confirmation modal
  if (reviewDialogLeave != null && reviewDecision != null) {
    val targetLeave = reviewDialogLeave!!
    val isApprove = reviewDecision == ApprovalStatus.APPROVED

    AlertDialog(
      onDismissRequest = { reviewDialogLeave = null },
      title = { Text(if (isApprove) "Approve Leave Request" else "Reject Leave Request", fontWeight = FontWeight.Bold) },
      text = {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .imePadding(),
          verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Text("Employee: ${targetLeave.employeeName} (${targetLeave.leaveType})", fontSize = 13.sp)
          Text("Dates: ${targetLeave.startDate} to ${targetLeave.endDate}", fontSize = 12.sp, color = AutomotiveGray)
          OutlinedTextField(
            value = reviewReasonText,
            onValueChange = { reviewReasonText = it },
            label = { Text("Manager Note / Reason") },
            modifier = Modifier.fillMaxWidth()
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            onReviewLeave(targetLeave.id, reviewDecision!!, activeReviewerName, reviewReasonText)
            reviewDialogLeave = null
          },
          colors = ButtonDefaults.buttonColors(containerColor = if (isApprove) StatusGreen else NandhiRed)
        ) {
          Text(if (isApprove) "Confirm Approval" else "Confirm Rejection")
        }
      },
      dismissButton = {
        TextButton(onClick = { reviewDialogLeave = null }) { Text("Cancel") }
      }
    )
  }
}
