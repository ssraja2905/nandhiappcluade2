package com.example.ui.screens.partner.hrms

import androidx.compose.foundation.background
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.*
import com.example.ui.theme.*

// Staff and mechanics directory synced with workshopEmployees and staff_access.
@Composable
fun StaffDirectorySubTab(
  employees: List<WorkshopEmployee>,
  jobCards: List<JobCard>,
  attendance: List<DailyAttendanceRecord> = emptyList(),
  currentCallerRole: EmployeeRole,
  onAddNew: () -> Unit,
  onUpdateEmployee: (WorkshopEmployee) -> Unit,
  onDeactivateEmployee: (employeeId: String, reassignToEmployeeId: String?) -> Unit,
  onReactivateEmployee: (employeeId: String) -> Unit,
  onDeleteEmployee: (employeeId: String, forceDelete: Boolean) -> Result<String>
) {
  var selectedRoleFilter by remember { mutableStateOf<String?>("All") }
  var showInactiveOnly by remember { mutableStateOf(false) }
  var searchQuery by remember { mutableStateOf("") }

  // Modal states
  var viewingEmployee by remember { mutableStateOf<WorkshopEmployee?>(null) }
  var editingEmployee by remember { mutableStateOf<WorkshopEmployee?>(null) }
  var employeeToDelete by remember { mutableStateOf<Pair<WorkshopEmployee, List<JobCard>>?>(null) }
  var employeeToDeactivateWithOpenJobs by remember { mutableStateOf<Pair<WorkshopEmployee, List<JobCard>>?>(null) }
  var staffActionBanner by remember { mutableStateOf<String?>(null) }
  var deleteErrorNotice by remember { mutableStateOf<String?>(null) }

  val canViewSalary = WorkshopRolePermissionManager.canViewSalary(currentCallerRole)
  val canManageStaff = WorkshopRolePermissionManager.canDeactivateOrReassignStaff(currentCallerRole)

  val filteredEmployees = remember(employees, selectedRoleFilter, showInactiveOnly, searchQuery) {
    employees.filter { emp ->
      val matchesRole = selectedRoleFilter == "All" ||
        emp.role.name.equals(selectedRoleFilter, ignoreCase = true) ||
        emp.role.displayName.equals(selectedRoleFilter, ignoreCase = true)
      val matchesActive = if (showInactiveOnly) !emp.isActive else true
      val matchesSearch = searchQuery.isBlank() ||
        emp.name.contains(searchQuery, ignoreCase = true) ||
        emp.employeeId.contains(searchQuery, ignoreCase = true) ||
        emp.phone.contains(searchQuery, ignoreCase = true) ||
        emp.email.contains(searchQuery, ignoreCase = true) ||
        emp.skills.any { it.contains(searchQuery, ignoreCase = true) }
      matchesRole && matchesActive && matchesSearch
    }
  }

  Column(modifier = Modifier.fillMaxSize()) {
    // Search & Quick Filter Bar
    Surface(
      color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
      modifier = Modifier.fillMaxWidth()
    ) {
      Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Search name, EMP ID, email, skill...", fontSize = 12.sp) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
              .weight(1f)
              .height(48.dp),
            singleLine = true
          )
          Spacer(modifier = Modifier.width(8.dp))
          if (canManageStaff) {
            Button(
              onClick = onAddNew,
              colors = ButtonDefaults.buttonColors(containerColor = NandhiRed),
              shape = RoundedCornerShape(10.dp),
              modifier = Modifier
                .height(48.dp)
                .testTag("add_staff_button")
            ) {
              Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(4.dp))
              Text("Add Staff", fontSize = 12.sp)
            }
          }
        }

        // Role Filter Chips
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          listOf("All", "Owner", "Manager", "Service Advisor", "Technician", "Inventory Manager", "Accountant", "Helper").forEach { r ->
            FilterChip(
              selected = selectedRoleFilter == r,
              onClick = { selectedRoleFilter = r },
              label = { Text(r, fontSize = 11.sp) }
            )
          }
          FilterChip(
            selected = showInactiveOnly,
            onClick = { showInactiveOnly = !showInactiveOnly },
            label = { Text("Inactive Only", fontSize = 11.sp) },
            leadingIcon = {
              if (showInactiveOnly) Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(14.dp))
            }
          )
        }
      }
    }

    if (staffActionBanner != null) {
      Surface(
        color = StatusGreenBg,
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 6.dp),
        shape = RoundedCornerShape(10.dp)
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Icon(Icons.Default.CloudDone, contentDescription = null, tint = StatusGreen, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text(staffActionBanner!!, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = StatusGreen, modifier = Modifier.weight(1f))
          IconButton(onClick = { staffActionBanner = null }, modifier = Modifier.size(28.dp)) {
            Icon(Icons.Default.Close, contentDescription = "Dismiss", tint = StatusGreen, modifier = Modifier.size(14.dp))
          }
        }
      }
    }

    LazyColumn(
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      if (filteredEmployees.isEmpty()) {
        item {
          Card(
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.fillMaxWidth()
          ) {
            Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
              Text("No workshop staff found matching criteria.", color = AutomotiveGray, fontSize = 13.sp)
            }
          }
        }
      }

      items(filteredEmployees, key = { it.id }) { emp ->
        val openJobs = remember(jobCards, emp.id, emp.name) {
          val activeStages = listOf(
            JobCardStage.DRAFT, JobCardStage.CHECK_IN, JobCardStage.INSPECTION,
            JobCardStage.ESTIMATE_PREPARED, JobCardStage.AWAITING_CUSTOMER_APPROVAL,
            JobCardStage.APPROVED, JobCardStage.APPROVED_ESTIMATE,
            JobCardStage.IN_PROGRESS, JobCardStage.SPARES_FITTED, JobCardStage.QUALITY_CHECK,
            JobCardStage.READY_FOR_DELIVERY
          )
          jobCards.filter {
            activeStages.contains(it.stage) && (
              it.technicianId == emp.id ||
                it.assignedTechnician == emp.name ||
                it.serviceAdvisorId == emp.id ||
                it.serviceAdvisorName == emp.name
              )
          }
        }

        Card(
          shape = RoundedCornerShape(14.dp),
          colors = CardDefaults.cardColors(
            containerColor = if (emp.isActive) MaterialTheme.colorScheme.surface else Color(0xFFF8FAFC)
          ),
          elevation = CardDefaults.cardElevation(defaultElevation = if (emp.isActive) 2.dp else 0.dp),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("staff_card_${emp.id}")
        ) {
          Column(modifier = Modifier.padding(14.dp)) {
            // Header Row: Avatar, Name, Employee ID, Status & Cloud Access Badge
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.Top
            ) {
              Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Box(
                  modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(if (emp.isActive) NandhiRedSoft else Color(0xFFCBD5E1)),
                  contentAlignment = Alignment.Center
                ) {
                  Text(
                    text = emp.name.take(2).uppercase(),
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 14.sp,
                    color = if (emp.isActive) NandhiRed else Color.DarkGray
                  )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                      emp.name,
                      fontWeight = FontWeight.Bold,
                      fontSize = 15.sp,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Surface(
                      shape = RoundedCornerShape(4.dp),
                      color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                      Text(
                        emp.employeeId,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = AutomotiveGray,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                      )
                    }
                  }
                  Text(
                    text = "${emp.role.displayName} • Branch: ${emp.branchId} • Shift: ${emp.shift}",
                    fontSize = 11.5.sp,
                    color = AutomotiveGray
                  )
                  Text(
                    text = listOf(emp.phone, emp.email).filter { it.isNotBlank() }.joinToString(" • "),
                    fontSize = 11.sp,
                    color = StatusBlue,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                  )
                }
              }

              Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Surface(
                  shape = RoundedCornerShape(6.dp),
                  color = if (emp.isActive) StatusGreenBg else Color(0xFFFEE2E2)
                ) {
                  Text(
                    text = if (emp.isActive) "ACTIVE" else "INACTIVE",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (emp.isActive) StatusGreen else NandhiRed,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                  )
                }

                val cloudBadgeLabel = when {
                  !emp.isActive || !emp.loginEnabled -> "LOGIN OFF"
                  !emp.authUid.isNullOrBlank() -> "CLOUD LINKED"
                  else -> "CLOUD READY"
                }
                val cloudBadgeBg = when {
                  !emp.isActive || !emp.loginEnabled -> MaterialTheme.colorScheme.surfaceVariant
                  !emp.authUid.isNullOrBlank() -> StatusGreenBg
                  else -> StatusBlueBg
                }
                val cloudBadgeFg = when {
                  !emp.isActive || !emp.loginEnabled -> AutomotiveGray
                  !emp.authUid.isNullOrBlank() -> StatusGreen
                  else -> StatusBlue
                }
                Surface(shape = RoundedCornerShape(6.dp), color = cloudBadgeBg) {
                  Text(
                    text = cloudBadgeLabel,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = cloudBadgeFg,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                  )
                }
              }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Metrics Row: Salary (Owner only), Rating, Efficiency, Open Jobs
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween
            ) {
              Column {
                Text("Monthly Salary", fontSize = 10.5.sp, color = AutomotiveGray)
                if (canViewSalary) {
                  Text("₹${emp.monthlySalary}", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                } else {
                  Text("₹•••••• (Owner Only)", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = Color.Gray)
                }
              }
              Column {
                Text("Customer Rating", fontSize = 10.5.sp, color = AutomotiveGray)
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Icon(Icons.Default.Star, contentDescription = null, tint = Color(0xFFF59E0B), modifier = Modifier.size(13.dp))
                  Spacer(modifier = Modifier.width(2.dp))
                  Text("${emp.customerRating} / 5.0", fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                }
              }
              Column {
                Text("Efficiency", fontSize = 10.5.sp, color = AutomotiveGray)
                Text("${emp.efficiencyScore}%", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = StatusGreen)
              }
              Column {
                Text("Active Orders", fontSize = 10.5.sp, color = AutomotiveGray)
                Text(
                  text = "${openJobs.size} Vehicles",
                  fontSize = 12.5.sp,
                  fontWeight = FontWeight.Bold,
                  color = if (openJobs.isNotEmpty()) StatusBlue else AutomotiveGray
                )
              }
            }

            // Skills / Capabilities chips
            if (emp.skills.isNotEmpty()) {
              Spacer(modifier = Modifier.height(8.dp))
              Text("Service Capabilities & Skills:", fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = AutomotiveGray)
              Spacer(modifier = Modifier.height(3.dp))
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
              ) {
                emp.skills.forEach { sk ->
                  Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                  ) {
                    Text(
                      sk,
                      fontSize = 10.sp,
                      fontWeight = FontWeight.Medium,
                      modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                  }
                }
              }
            }

            // Action Buttons: View Details | Edit | Deactivate/Reactivate | Delete
            Spacer(modifier = Modifier.height(10.dp))
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              verticalAlignment = Alignment.CenterVertically
            ) {
              OutlinedButton(
                onClick = { viewingEmployee = emp },
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                modifier = Modifier
                  .weight(0.95f)
                  .testTag("view_staff_btn_${emp.id}")
              ) {
                Icon(Icons.Default.Visibility, contentDescription = "View Staff", tint = StatusBlue, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("View", fontSize = 11.5.sp, color = StatusBlue, maxLines = 1, softWrap = false)
              }

              if (canManageStaff) {
                OutlinedButton(
                  onClick = { editingEmployee = emp },
                  shape = RoundedCornerShape(8.dp),
                  contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                  modifier = Modifier
                    .weight(0.95f)
                    .testTag("edit_staff_btn_${emp.id}")
                ) {
                  Icon(Icons.Default.Edit, contentDescription = "Edit Staff", modifier = Modifier.size(14.dp))
                  Spacer(modifier = Modifier.width(4.dp))
                  Text("Edit", fontSize = 11.5.sp, maxLines = 1, softWrap = false)
                }

                if (emp.isActive) {
                  OutlinedButton(
                    onClick = {
                      if (openJobs.isNotEmpty()) {
                        employeeToDeactivateWithOpenJobs = Pair(emp, openJobs)
                      } else {
                        onDeactivateEmployee(emp.id, null)
                        staffActionBanner = "${emp.name} deactivated & cloud login paused."
                      }
                    },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFD97706)),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    modifier = Modifier.weight(1.1f)
                  ) {
                    Icon(Icons.Default.Block, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Deactivate", fontSize = 11.sp, maxLines = 1, softWrap = false)
                  }
                } else {
                  Button(
                    onClick = {
                      onReactivateEmployee(emp.id)
                      staffActionBanner = "${emp.name} reactivated & cloud login restored."
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusGreen),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    modifier = Modifier.weight(1.1f)
                  ) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Activate", fontSize = 11.sp, maxLines = 1, softWrap = false)
                  }
                }

                IconButton(
                  onClick = { employeeToDelete = Pair(emp, openJobs) },
                  modifier = Modifier
                    .size(38.dp)
                    .testTag("delete_staff_btn_${emp.id}")
                ) {
                  Icon(Icons.Default.DeleteOutline, contentDescription = "Delete Staff", tint = NandhiRed, modifier = Modifier.size(20.dp))
                }
              }
            }
          }
        }
      }
    }
  }

  // Dialogs

  // 1. View Staff Details Dialog
  viewingEmployee?.let { emp ->
    val empJobs = jobCards.filter {
      it.technicianId == emp.id || it.assignedTechnician == emp.name ||
        it.serviceAdvisorId == emp.id || it.serviceAdvisorName == emp.name
    }
    val empAttendance = attendance.filter { it.employeeId == emp.id }.take(5)
    ViewStaffDetailDialog(
      employee = emp,
      canViewSalary = canViewSalary,
      canManageStaff = canManageStaff,
      assignedJobs = empJobs,
      recentAttendance = empAttendance,
      onDismiss = { viewingEmployee = null },
      onEdit = {
        viewingEmployee = null
        editingEmployee = emp
      },
      onDelete = {
        val activeStages = listOf(
          JobCardStage.DRAFT, JobCardStage.CHECK_IN, JobCardStage.INSPECTION,
          JobCardStage.ESTIMATE_PREPARED, JobCardStage.AWAITING_CUSTOMER_APPROVAL,
          JobCardStage.APPROVED, JobCardStage.APPROVED_ESTIMATE,
          JobCardStage.IN_PROGRESS, JobCardStage.SPARES_FITTED, JobCardStage.QUALITY_CHECK,
          JobCardStage.READY_FOR_DELIVERY
        )
        val openJobs = empJobs.filter { activeStages.contains(it.stage) }
        viewingEmployee = null
        employeeToDelete = Pair(emp, openJobs)
      }
    )
  }

  // 2. Reassign Job Cards Dialog on Deactivation
  employeeToDeactivateWithOpenJobs?.let { (emp, openJobs) ->
    ReassignJobCardsDialog(
      employee = emp,
      openJobCards = openJobs,
      availableStaff = employees,
      onDismiss = { employeeToDeactivateWithOpenJobs = null },
      onConfirmReassignmentAndDeactivate = { targetId ->
        onDeactivateEmployee(emp.id, targetId)
        staffActionBanner = "${emp.name} deactivated & jobs reassigned on cloud."
        employeeToDeactivateWithOpenJobs = null
      }
    )
  }

  // 3. Edit Employee Dialog
  editingEmployee?.let { emp ->
    EditStaffDialog(
      employee = emp,
      canChangeRole = WorkshopRolePermissionManager.canChangeRoles(currentCallerRole),
      canEditSalary = canViewSalary,
      onDismiss = { editingEmployee = null },
      onSave = { updated ->
        onUpdateEmployee(updated)
        staffActionBanner = "${updated.name} updated & synced to Cloud Firestore!"
        editingEmployee = null
      }
    )
  }

  // 4. Delete Staff Confirmation Dialog
  employeeToDelete?.let { (emp, openJobs) ->
    AlertDialog(
      onDismissRequest = { employeeToDelete = null },
      icon = { Icon(Icons.Default.DeleteForever, contentDescription = null, tint = NandhiRed) },
      title = { Text("Delete Staff Member?", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            "Permanently delete ${emp.name} (${emp.employeeId}, ${emp.role.displayName}) from this workshop and revoke their cloud login access?",
            fontSize = 13.sp
          )
          if (openJobs.isNotEmpty()) {
            Surface(shape = RoundedCornerShape(8.dp), color = Color(0xFFFEF3C7)) {
              Text(
                "Note: ${openJobs.size} active job card(s) currently assigned to ${emp.name} will be marked 'Unassigned' automatically.",
                fontSize = 11.5.sp,
                color = Color(0xFFB45309),
                modifier = Modifier.padding(8.dp)
              )
            }
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            val result = onDeleteEmployee(emp.id, true)
            employeeToDelete = null
            if (result.isSuccess) {
              staffActionBanner = result.getOrNull() ?: "${emp.name} deleted from cloud."
            } else {
              deleteErrorNotice = result.exceptionOrNull()?.message ?: "Failed to delete staff member."
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = NandhiRed),
          modifier = Modifier.testTag("confirm_delete_staff_btn")
        ) {
          Text("Delete Permanently", color = Color.White)
        }
      },
      dismissButton = {
        TextButton(onClick = { employeeToDelete = null }) { Text("Cancel") }
      }
    )
  }

  // 5. Delete Notice Dialog
  deleteErrorNotice?.let { msg ->
    AlertDialog(
      onDismissRequest = { deleteErrorNotice = null },
      icon = { Icon(Icons.Default.Shield, contentDescription = null, tint = NandhiRed) },
      title = { Text("Staff Removal Notice", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
      text = { Text(msg, fontSize = 13.sp) },
      confirmButton = {
        Button(onClick = { deleteErrorNotice = null }) { Text("OK") }
      }
    )
  }
}

@Composable
private fun ViewStaffDetailDialog(
  employee: WorkshopEmployee,
  canViewSalary: Boolean,
  canManageStaff: Boolean,
  assignedJobs: List<JobCard>,
  recentAttendance: List<DailyAttendanceRecord>,
  onDismiss: () -> Unit,
  onEdit: () -> Unit,
  onDelete: () -> Unit
) {
  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false)
  ) {
    Card(
      shape = RoundedCornerShape(18.dp),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
      modifier = Modifier
        .fillMaxWidth(0.92f)
        .testTag("view_staff_detail_dialog")
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(employee.name, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Text("${employee.employeeId} • ${employee.role.displayName}", fontSize = 12.sp, color = AutomotiveGray)
          }
          IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, contentDescription = "Close") }
        }

        // Cloud Access Status Banner
        val cloudAccessStatus = when {
          !employee.isActive -> "Inactive — Cloud login suspended"
          !employee.loginEnabled -> "Disabled by Workshop Owner"
          !employee.authUid.isNullOrBlank() -> "Linked & Active on Cloud (UID: ${employee.authUid.take(8)}…)"
          else -> "Ready for Cloud Login — Staff can sign in under Workshop Login with registered email or phone"
        }
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = if (employee.isActive && employee.loginEnabled) StatusGreenBg else MaterialTheme.colorScheme.surfaceVariant,
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = if (employee.isActive && employee.loginEnabled) Icons.Default.CloudDone else Icons.Default.CloudOff,
              contentDescription = null,
              tint = if (employee.isActive && employee.loginEnabled) StatusGreen else AutomotiveGray,
              modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              cloudAccessStatus,
              fontSize = 11.5.sp,
              fontWeight = FontWeight.SemiBold,
              color = if (employee.isActive && employee.loginEnabled) StatusGreen else AutomotiveGray
            )
          }
        }

        HorizontalDivider()

        StaffDetailRow("Mobile Number", employee.phone.ifBlank { "Not set" })
        StaffDetailRow("Login Email", employee.email.ifBlank { "Not set" })
        StaffDetailRow("Work Status", employee.status.displayName)
        StaffDetailRow("Shift", employee.shift)
        StaffDetailRow("Branch ID", employee.branchId)
        StaffDetailRow("Joined Date", employee.joinedDate)
        if (canViewSalary) {
          StaffDetailRow("Monthly Salary", "₹${employee.monthlySalary}")
          StaffDetailRow("Commission Rate", "${employee.commissionPercent}%")
        }
        StaffDetailRow("Customer Rating", "${employee.customerRating} / 5.0 (${employee.efficiencyScore}% efficiency)")
        StaffDetailRow("Leave Balance", "${employee.leaveBalance} days remaining")
        if (employee.skills.isNotEmpty()) {
          StaffDetailRow("Skills", employee.skills.joinToString(", "))
        }

        if (assignedJobs.isNotEmpty()) {
          HorizontalDivider()
          Text("Assigned Job Cards (${assignedJobs.size})", fontWeight = FontWeight.Bold, fontSize = 13.sp)
          assignedJobs.take(4).forEach { jc ->
            Text("• ${jc.jobCardNumber} — ${jc.vehicleRegNumber} (${jc.stage.displayName})", fontSize = 12.sp, color = AutomotiveGray)
          }
        }

        if (recentAttendance.isNotEmpty()) {
          HorizontalDivider()
          Text("Recent Attendance", fontWeight = FontWeight.Bold, fontSize = 13.sp)
          recentAttendance.forEach { att ->
            Text("• ${att.date}: ${att.status.displayName} (${att.checkInTime})", fontSize = 12.sp, color = AutomotiveGray)
          }
        }

        Spacer(modifier = Modifier.height(4.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          if (canManageStaff) {
            OutlinedButton(
              onClick = onDelete,
              colors = ButtonDefaults.outlinedButtonColors(contentColor = NandhiRed),
              modifier = Modifier.weight(1f)
            ) {
              Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(4.dp))
              Text("Delete", fontSize = 12.sp)
            }
            Button(
              onClick = onEdit,
              colors = ButtonDefaults.buttonColors(containerColor = NandhiRed),
              modifier = Modifier.weight(1.2f)
            ) {
              Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(4.dp))
              Text("Edit Details", fontSize = 12.sp, color = Color.White)
            }
          } else {
            Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
              Text("Close")
            }
          }
        }
      }
    }
  }
}

@Composable
private fun StaffDetailRow(label: String, value: String) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.Top
  ) {
    Text(label, fontSize = 12.sp, color = AutomotiveGray, modifier = Modifier.weight(0.42f))
    Text(value, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(0.58f))
  }
}

@Composable
private fun EditStaffDialog(
  employee: WorkshopEmployee,
  canChangeRole: Boolean,
  canEditSalary: Boolean,
  onDismiss: () -> Unit,
  onSave: (WorkshopEmployee) -> Unit
) {
  var name by remember(employee) { mutableStateOf(employee.name) }
  var phone by remember(employee) { mutableStateOf(employee.phone) }
  var email by remember(employee) { mutableStateOf(employee.email) }
  var selectedRole by remember(employee) { mutableStateOf(employee.role) }
  var selectedStatus by remember(employee) { mutableStateOf(employee.status) }
  var salaryStr by remember(employee) { mutableStateOf(employee.monthlySalary.toString()) }
  var commissionStr by remember(employee) { mutableStateOf(employee.commissionPercent.toString()) }
  var shift by remember(employee) { mutableStateOf(employee.shift) }
  var branchId by remember(employee) { mutableStateOf(employee.branchId) }
  var skillsText by remember(employee) { mutableStateOf(employee.skills.joinToString(", ")) }
  var isActive by remember(employee) { mutableStateOf(employee.isActive) }
  var loginEnabled by remember(employee) { mutableStateOf(employee.loginEnabled) }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false)
  ) {
    Card(
      shape = RoundedCornerShape(18.dp),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
      modifier = Modifier.fillMaxWidth(0.92f).imePadding()
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text("Edit Staff Member", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text("${employee.employeeId} • Syncs real-time to Cloud & cascades across job cards", fontSize = 11.5.sp, color = AutomotiveGray)
          }
          IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, contentDescription = "Close") }
        }

        OutlinedTextField(
          value = name,
          onValueChange = { name = it },
          label = { Text("Full Name *") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("edit_staff_name_input")
        )
        OutlinedTextField(
          value = phone,
          onValueChange = { phone = it },
          label = { Text("Mobile Number") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("edit_staff_phone_input")
        )
        OutlinedTextField(
          value = email,
          onValueChange = { email = it },
          label = { Text("Email Address (Cloud Staff Login)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("edit_staff_email_input")
        )

        // Cloud Login Access Toggle
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = if (loginEnabled && isActive) StatusGreenBg else MaterialTheme.colorScheme.surfaceVariant,
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
              Text("Cloud Login Access", fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
              Text(
                if (loginEnabled && isActive) "Active • Staff can sign in with this email or mobile number"
                else "Paused • Staff cloud login access is disabled",
                fontSize = 11.sp,
                color = AutomotiveGray
              )
            }
            Switch(
              checked = loginEnabled,
              onCheckedChange = { loginEnabled = it },
              modifier = Modifier.testTag("edit_staff_login_toggle")
            )
          }
        }

        // Active Account Toggle
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Text("Active Workshop Staff", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
          Switch(checked = isActive, onCheckedChange = { isActive = it })
        }

        if (canChangeRole) {
          Text("Staff Role:", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            listOf(
              EmployeeRole.OWNER, EmployeeRole.MANAGER, EmployeeRole.SERVICE_ADVISOR,
              EmployeeRole.TECHNICIAN, EmployeeRole.INVENTORY_MANAGER,
              EmployeeRole.ACCOUNTANT, EmployeeRole.HELPER
            ).forEach { r ->
              FilterChip(
                selected = selectedRole == r,
                onClick = { selectedRole = r },
                label = { Text(r.displayName, fontSize = 11.sp) }
              )
            }
          }
        }

        Text("Work Status:", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          EmployeeWorkStatus.entries.forEach { st ->
            FilterChip(
              selected = selectedStatus == st,
              onClick = { selectedStatus = st },
              label = { Text(st.displayName, fontSize = 11.sp) }
            )
          }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(value = shift, onValueChange = { shift = it }, label = { Text("Shift") }, singleLine = true, modifier = Modifier.weight(1.2f))
          OutlinedTextField(value = branchId, onValueChange = { branchId = it }, label = { Text("Branch ID") }, singleLine = true, modifier = Modifier.weight(0.8f))
        }

        if (canEditSalary) {
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = salaryStr, onValueChange = { salaryStr = it }, label = { Text("Monthly Salary (₹)") }, singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(
              value = commissionStr,
              onValueChange = { commissionStr = it },
              label = { Text("Commission %") },
              singleLine = true,
              modifier = Modifier.weight(1f).testTag("edit_staff_commission_input")
            )
          }
        }

        OutlinedTextField(
          value = skillsText,
          onValueChange = { skillsText = it },
          label = { Text("Service Skills (comma separated: alignment, AC, wash...)") },
          modifier = Modifier.fillMaxWidth()
        )

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
          TextButton(onClick = onDismiss) { Text("Cancel") }
          Spacer(modifier = Modifier.width(8.dp))
          Button(
            onClick = {
              if (name.isNotBlank()) {
                val updated = employee.copy(
                  name = name.trim(),
                  phone = phone.trim(),
                  email = email.trim().lowercase(),
                  role = selectedRole,
                  status = selectedStatus,
                  isActive = isActive,
                  loginEnabled = loginEnabled,
                  monthlySalary = if (canEditSalary) (salaryStr.toIntOrNull() ?: employee.monthlySalary) else employee.monthlySalary,
                  commissionPercent = if (canEditSalary) (commissionStr.toDoubleOrNull() ?: employee.commissionPercent) else employee.commissionPercent,
                  shift = shift.trim(),
                  branchId = branchId.trim(),
                  skills = skillsText.split(",").map { it.trim() }.filter { it.isNotBlank() }
                )
                onSave(updated)
              }
            },
            enabled = name.isNotBlank(),
            colors = ButtonDefaults.buttonColors(containerColor = NandhiRed),
            modifier = Modifier.testTag("save_edit_staff_btn")
          ) {
            Text("Save Changes")
          }
        }
      }
    }
  }
}
