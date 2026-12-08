package com.example.ui.screens.partner

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.*
import com.example.ui.screens.partner.hrms.*
import com.example.ui.theme.*
import com.example.ui.viewmodel.NandhiViewModel

// HRMS tab housing staff directory, attendance, leave approvals, and technician productivity.
@Composable
fun PartnerHrmsSection(
  viewModel: NandhiViewModel,
  modifier: Modifier = Modifier
) {
  val employees by viewModel.workshopEmployees.collectAsState()
  val attendance by viewModel.dailyAttendance.collectAsState()
  val leaveApplications by viewModel.leaveApplications.collectAsState()
  val jobCards by viewModel.jobCards.collectAsState()
  val currentRole by viewModel.activeStaffRole.collectAsState()
  val currentEmployeeId by viewModel.activeEmployeeId.collectAsState()
  val partnerWorkshopId by viewModel.partnerWorkshopId.collectAsState()
  val partnerWorkshop by viewModel.partnerWorkshop.collectAsState()
  val activeWorkshopId = partnerWorkshopId.ifBlank { "ws_1" }
  val activeReviewerName = employees.find { it.id == currentEmployeeId }?.let { "${it.name} (${it.role.displayName})" }
    ?: partnerWorkshop?.ownerName?.ifBlank { null }
    ?: "Workshop Manager"

  var hrmsSubTab by remember { mutableStateOf(1) } // Default to Staff Directory

  // Dialog triggers
  var showAddStaffDialog by remember { mutableStateOf(false) }
  var showApplyLeaveDialog by remember { mutableStateOf(false) }

  val presentCount = attendance.count { it.status == AttendanceStatus.PRESENT }
  val activeInBayCount = employees.count { it.status == EmployeeWorkStatus.IN_BAY }
  val totalPayrollEst = employees.filter { it.isActive }.sumOf { it.monthlySalary }
  val pendingLeavesCount = leaveApplications.count { it.status == ApprovalStatus.PENDING }
  val canViewSalary = WorkshopRolePermissionManager.canViewSalary(currentRole)

  Column(modifier = modifier.fillMaxSize()) {
    // Role Switcher Bar (Technician / Manager Simulation)
    StaffRoleSwitcherBar(
      currentRole = currentRole,
      currentEmployeeId = currentEmployeeId,
      employees = employees,
      onRoleSelected = { role, empId ->
        viewModel.setActiveStaffRole(role, empId)
      }
    )

    // HRMS Top KPI Row
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 14.dp, vertical = 6.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      HrmsKpiCard(
        title = "Staff Strength",
        value = "${employees.count { it.isActive }} Active",
        icon = Icons.Default.Groups,
        color = StatusBlue,
        modifier = Modifier.weight(1f)
      )
      HrmsKpiCard(
        title = "Present Today",
        value = "$presentCount / ${employees.count { it.isActive }}",
        icon = Icons.Default.HowToReg,
        color = StatusGreen,
        modifier = Modifier.weight(1f)
      )
      HrmsKpiCard(
        title = "Bay Techs",
        value = "$activeInBayCount Active",
        icon = Icons.Default.Build,
        color = NandhiRed,
        modifier = Modifier.weight(1f)
      )
      HrmsKpiCard(
        title = "Monthly Wage",
        value = if (canViewSalary) "₹${totalPayrollEst / 1000}k" else "₹••••••",
        icon = Icons.Default.Payments,
        color = Color(0xFFD97706),
        modifier = Modifier.weight(1f)
      )
    }

    // Secondary Tabs (Staff, Attendance, Productivity, Leaves)
    ScrollableTabRow(
      selectedTabIndex = hrmsSubTab,
      edgePadding = 16.dp,
      containerColor = MaterialTheme.colorScheme.surface,
      contentColor = NandhiRed,
      modifier = Modifier.fillMaxWidth()
    ) {
      Tab(
        selected = hrmsSubTab == 1,
        onClick = { hrmsSubTab = 1 },
        text = { Text("Staff & Mechanics (${employees.size})", fontWeight = FontWeight.Bold) }
      )
      Tab(
        selected = hrmsSubTab == 0,
        onClick = { hrmsSubTab = 0 },
        text = { Text("Attendance Register ($presentCount Present)", fontWeight = FontWeight.Bold) }
      )
      Tab(
        selected = hrmsSubTab == 2,
        onClick = { hrmsSubTab = 2 },
        text = { Text("Productivity & Turnaround", fontWeight = FontWeight.Bold) }
      )
      Tab(
        selected = hrmsSubTab == 3,
        onClick = { hrmsSubTab = 3 },
        text = { Text("Leave Requests ($pendingLeavesCount)", fontWeight = FontWeight.Bold) }
      )
    }

    // Sub-Tab Content
    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
      when (hrmsSubTab) {
        0 -> AttendanceSubTab(
          employees = employees,
          attendanceList = attendance,
          currentCallerRole = currentRole,
          onMarkAttendance = { empId, status, checkIn, shift, note ->
            viewModel.markAttendance(empId, status, checkIn, shift, note)
          }
        )
        1 -> StaffDirectorySubTab(
          employees = employees,
          jobCards = jobCards,
          attendance = attendance,
          currentCallerRole = currentRole,
          onAddNew = { showAddStaffDialog = true },
          onUpdateEmployee = { viewModel.updateEmployee(it) },
          onDeactivateEmployee = { empId, reassignId ->
            viewModel.deactivateEmployee(empId, reassignId)
          },
          onReactivateEmployee = { viewModel.reactivateEmployee(it) },
          onDeleteEmployee = { empId, force -> viewModel.deleteEmployee(empId, forceDelete = force) }
        )
        2 -> ProductivitySubTab(
          employees = employees,
          currentRole = currentRole
        )
        3 -> LeavesSubTab(
          leaves = leaveApplications,
          employees = employees,
          currentRole = currentRole,
          activeReviewerName = activeReviewerName,
          onApplyLeave = { showApplyLeaveDialog = true },
          onReviewLeave = { id, status, who, note ->
            viewModel.reviewLeaveApplication(id, status, who, note)
          }
        )
      }
    }
  }

  // Dialogs

  if (showAddStaffDialog) {
    AddStaffDialog(
      workshopId = activeWorkshopId,
      nextEmployeeNumber = employees.size + 1,
      onDismiss = { showAddStaffDialog = false },
      onSave = {
        viewModel.addEmployee(it)
        showAddStaffDialog = false
      }
    )
  }

  if (showApplyLeaveDialog) {
    ApplyLeaveDialog(
      workshopId = activeWorkshopId,
      employees = employees.filter { it.isActive },
      onDismiss = { showApplyLeaveDialog = false },
      onSave = {
        viewModel.submitLeaveApplication(it)
        showApplyLeaveDialog = false
      }
    )
  }
}

@Composable
private fun AddStaffDialog(
  workshopId: String,
  nextEmployeeNumber: Int = 1,
  onDismiss: () -> Unit,
  onSave: (WorkshopEmployee) -> Unit
) {
  var name by remember { mutableStateOf("") }
  var phone by remember { mutableStateOf("") }
  var email by remember { mutableStateOf("") }
  var role by remember { mutableStateOf(EmployeeRole.TECHNICIAN) }
  var employeeId by remember { mutableStateOf("EMP-${nextEmployeeNumber.toString().padStart(3, '0')}") }
  var salary by remember { mutableStateOf("26000") }
  var commission by remember { mutableStateOf("4.0") }
  var shift by remember { mutableStateOf("General (9 AM - 6 PM)") }
  var branchId by remember { mutableStateOf("BR-01") }
  var loginEnabled by remember { mutableStateOf(true) }

  // Skills chips selection
  val availableSkillOptions = listOf(
    "alignment", "balancing", "AC", "electrical", "wash", "tyres", "battery", "suspension", "diagnostics"
  )
  val selectedSkills = remember { mutableStateListOf("alignment", "balancing", "tyres") }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false)
  ) {
    Card(
      shape = RoundedCornerShape(18.dp),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
      modifier = Modifier
        .fillMaxWidth(0.92f)
        .imePadding()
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
            Text("Add New Workshop Staff", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text("Syncs real-time to Cloud Firestore & enables Staff Cloud Login", fontSize = 11.5.sp, color = AutomotiveGray)
          }
          IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, contentDescription = "Close") }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("Full Name *") },
            singleLine = true,
            modifier = Modifier.weight(1.4f).testTag("add_staff_name_input")
          )
          OutlinedTextField(
            value = employeeId,
            onValueChange = { employeeId = it },
            label = { Text("EMP ID *") },
            singleLine = true,
            modifier = Modifier.weight(0.9f).testTag("add_staff_empid_input")
          )
        }

        OutlinedTextField(
          value = phone,
          onValueChange = { phone = it },
          label = { Text("Mobile Number (for OTP Login) *") },
          placeholder = { Text("e.g. +91 9842100000") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("add_staff_phone_input")
        )

        OutlinedTextField(
          value = email,
          onValueChange = { email = it },
          label = { Text("Email Address (for Cloud Staff Login)") },
          placeholder = { Text("Staff email address") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("add_staff_email_input")
        )

        // Cloud Login Access Toggle Card
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = if (loginEnabled) StatusGreenBg else MaterialTheme.colorScheme.surfaceVariant,
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
              Text(
                "Cloud Login Access",
                fontWeight = FontWeight.Bold,
                fontSize = 12.5.sp,
                color = if (loginEnabled) StatusGreen else AutomotiveGray
              )
              Text(
                if (loginEnabled) "Enabled • Staff can sign in under Workshop Login with their registered email or phone."
                else "Disabled • Staff record stays in directory without cloud login access.",
                fontSize = 11.sp,
                color = AutomotiveGray
              )
            }
            Switch(
              checked = loginEnabled,
              onCheckedChange = { loginEnabled = it },
              modifier = Modifier.testTag("add_staff_login_toggle")
            )
          }
        }

        // Role Selector Chips
        Text("Role Designation:", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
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
              selected = role == r,
              onClick = { role = r },
              label = { Text(r.displayName, fontSize = 11.sp) }
            )
          }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(value = salary, onValueChange = { salary = it }, label = { Text("Salary (₹)") }, singleLine = true, modifier = Modifier.weight(1f))
          OutlinedTextField(value = commission, onValueChange = { commission = it }, label = { Text("Commission %") }, singleLine = true, modifier = Modifier.weight(1f))
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(value = shift, onValueChange = { shift = it }, label = { Text("Shift") }, singleLine = true, modifier = Modifier.weight(1.3f))
          OutlinedTextField(value = branchId, onValueChange = { branchId = it }, label = { Text("Branch ID") }, singleLine = true, modifier = Modifier.weight(0.7f))
        }

        // Skills Multi-Selection Chips
        Text("Skills & Capabilities (Select all that apply):", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
          availableSkillOptions.forEach { sk ->
            val isSelected = selectedSkills.contains(sk)
            FilterChip(
              selected = isSelected,
              onClick = {
                if (isSelected) selectedSkills.remove(sk) else selectedSkills.add(sk)
              },
              label = { Text(sk, fontSize = 10.5.sp) },
              colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = StatusBlueBg,
                selectedLabelColor = StatusBlue
              )
            )
          }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
          TextButton(onClick = onDismiss) { Text("Cancel") }
          Spacer(modifier = Modifier.width(8.dp))
          Button(
            onClick = {
              if (name.isNotBlank()) {
                val cleanEmail = email.trim().lowercase().ifBlank {
                  "${name.trim().lowercase().replace(Regex("[^a-z0-9]"), "")}@nandhiapp.co.in"
                }
                val emp = WorkshopEmployee(
                  id = "emp_${System.currentTimeMillis()}",
                  workshopId = workshopId,
                  employeeId = employeeId.trim().ifBlank { "EMP-${System.currentTimeMillis().toString().takeLast(4)}" },
                  name = name.trim(),
                  role = role,
                  phone = phone.trim(),
                  email = cleanEmail,
                  monthlySalary = salary.toIntOrNull() ?: 26000,
                  commissionPercent = commission.toDoubleOrNull() ?: 4.0,
                  status = EmployeeWorkStatus.ON_DUTY,
                  skills = selectedSkills.toList(),
                  joinedDate = java.text.SimpleDateFormat("dd MMM yyyy", java.util.Locale.getDefault()).format(java.util.Date()),
                  shift = shift.trim(),
                  branchId = branchId.trim().ifBlank { "BR-01" },
                  isActive = true,
                  leaveBalance = 18,
                  loginEnabled = loginEnabled
                )
                onSave(emp)
              }
            },
            enabled = name.isNotBlank(),
            colors = ButtonDefaults.buttonColors(containerColor = NandhiRed),
            modifier = Modifier.testTag("save_new_staff_btn")
          ) {
            Text("Save Staff to Cloud")
          }
        }
      }
    }
  }
}

@Composable
private fun ApplyLeaveDialog(
  workshopId: String,
  employees: List<WorkshopEmployee>,
  onDismiss: () -> Unit,
  onSave: (LeaveApplication) -> Unit
) {
  var selectedEmp by remember { mutableStateOf(employees.firstOrNull()) }
  var leaveType by remember { mutableStateOf("Casual Leave") }
  var startDate by remember { mutableStateOf("20 Oct 2026") }
  var endDate by remember { mutableStateOf("21 Oct 2026") }
  var reason by remember { mutableStateOf("") }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false)
  ) {
    Card(
      shape = RoundedCornerShape(16.dp),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
      modifier = Modifier
        .fillMaxWidth(0.92f)
        .imePadding()
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Text("Apply Leave Request", fontWeight = FontWeight.Bold, fontSize = 16.sp)

        Text("Select Staff Member:", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          employees.forEach { emp ->
            FilterChip(
              selected = selectedEmp?.id == emp.id,
              onClick = { selectedEmp = emp },
              label = { Text("${emp.name} (${emp.employeeId})", fontSize = 11.sp) }
            )
          }
        }

        OutlinedTextField(value = leaveType, onValueChange = { leaveType = it }, label = { Text("Leave Type (Casual, Sick, Earned)") }, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(value = startDate, onValueChange = { startDate = it }, label = { Text("From Date") }, modifier = Modifier.weight(1f))
          OutlinedTextField(value = endDate, onValueChange = { endDate = it }, label = { Text("To Date") }, modifier = Modifier.weight(1f))
        }
        OutlinedTextField(value = reason, onValueChange = { reason = it }, label = { Text("Reason for Leave *") }, modifier = Modifier.fillMaxWidth())

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
          TextButton(onClick = onDismiss) { Text("Cancel") }
          Spacer(modifier = Modifier.width(8.dp))
          Button(
            onClick = {
              val emp = selectedEmp
              if (emp != null && reason.isNotBlank()) {
                val la = LeaveApplication(
                  id = "la_${System.currentTimeMillis()}",
                  workshopId = emp.workshopId.ifBlank { workshopId },
                  employeeId = emp.id,
                  employeeName = emp.name,
                  leaveType = leaveType.trim(),
                  startDate = startDate.trim(),
                  endDate = endDate.trim(),
                  reason = reason.trim(),
                  status = ApprovalStatus.PENDING,
                  leaveBalanceRemaining = emp.leaveBalance,
                  appliedAt = "Today"
                )
                onSave(la)
              }
            },
            colors = ButtonDefaults.buttonColors(containerColor = NandhiRed)
          ) {
            Text("Submit Application")
          }
        }
      }
    }
  }
}

@Composable
private fun HrmsKpiCard(
  title: String,
  value: String,
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  color: Color,
  modifier: Modifier = Modifier
) {
  Card(
    shape = RoundedCornerShape(12.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    modifier = modifier
  ) {
    Column(modifier = Modifier.padding(10.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text(title, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = AutomotiveGray)
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(15.dp))
      }
      Spacer(modifier = Modifier.height(4.dp))
      Text(value, fontWeight = FontWeight.ExtraBold, fontSize = 14.5.sp)
    }
  }
}
