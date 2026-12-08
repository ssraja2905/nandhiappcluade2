package com.example.ui.screens.partner.hrms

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
import com.example.data.model.*
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.*

// Daily attendance marking, shift display, and monthly attendance summary.
@Composable
fun AttendanceSubTab(
  employees: List<WorkshopEmployee>,
  attendanceList: List<DailyAttendanceRecord>,
  currentCallerRole: EmployeeRole,
  onMarkAttendance: (empId: String, status: AttendanceStatus, checkIn: String?, shift: String, notes: String?) -> Unit
) {
  val todayStr = remember { SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date()) }

  val presentCount = attendanceList.count { it.status == AttendanceStatus.PRESENT }
  val lateCount = attendanceList.count { it.status == AttendanceStatus.LATE }
  val absentCount = attendanceList.count { it.status == AttendanceStatus.ABSENT }
  val leaveCount = attendanceList.count { it.status == AttendanceStatus.ON_LEAVE }
  val halfDayCount = attendanceList.count { it.status == AttendanceStatus.HALF_DAY }

  val canViewSalary = WorkshopRolePermissionManager.canViewSalary(currentCallerRole)

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp)
  ) {
    // Top Bar
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Column {
          Text("Daily Attendance & Duty Register", fontWeight = FontWeight.Bold, fontSize = 16.sp)
          Text("Realtime shift logs for $todayStr", fontSize = 12.sp, color = AutomotiveGray)
        }
        Surface(shape = RoundedCornerShape(8.dp), color = StatusGreenBg) {
          Row(modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(StatusGreen))
            Spacer(modifier = Modifier.width(4.dp))
            Text("SHIFT ACTIVE", fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold, color = StatusGreen)
          }
        }
      }
    }

    // Monthly Attendance Summary Card
    item {
      Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth().testTag("monthly_attendance_summary")
      ) {
        Column(modifier = Modifier.padding(14.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(Icons.Default.DateRange, contentDescription = null, tint = StatusBlue, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Monthly Shift Attendance Summary", fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
            }
            Text("October 2026", fontSize = 11.5.sp, color = AutomotiveGray, fontWeight = FontWeight.SemiBold)
          }

          Spacer(modifier = Modifier.height(10.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            SummaryItem(label = "Working Days", value = "26", color = Color.DarkGray)
            SummaryItem(label = "Present", value = "$presentCount", color = StatusGreen)
            SummaryItem(label = "Late", value = "$lateCount", color = Color(0xFFD97706))
            SummaryItem(label = "Half Day", value = "$halfDayCount", color = Color(0xFFD97706))
            SummaryItem(label = "On Leave", value = "$leaveCount", color = Color(0xFF7C3AED))
            SummaryItem(label = "Absent", value = "$absentCount", color = NandhiRed)
          }
        }
      }
    }

    // Attendance items per employee
    items(employees.filter { it.isActive }) { emp ->
      val record = attendanceList.find { it.employeeId == emp.id }
      val currentStatus = record?.status ?: AttendanceStatus.PRESENT

      Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
          .fillMaxWidth()
          .testTag("attendance_row_${emp.id}")
      ) {
        Column(modifier = Modifier.padding(14.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Box(
                modifier = Modifier
                  .size(38.dp)
                  .clip(CircleShape)
                  .background(NandhiRedSoft),
                contentAlignment = Alignment.Center
              ) {
                Text(
                  emp.name.take(2).uppercase(),
                  fontWeight = FontWeight.ExtraBold,
                  fontSize = 13.5.sp,
                  color = NandhiRed
                )
              }
              Spacer(modifier = Modifier.width(10.dp))
              Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Text(emp.name, fontWeight = FontWeight.Bold, fontSize = 14.5.sp)
                  Spacer(modifier = Modifier.width(4.dp))
                  Surface(shape = RoundedCornerShape(3.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                    Text(emp.employeeId, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp))
                  }
                }
                Text("${emp.role.displayName} • Shift: ${emp.shift}", fontSize = 11.5.sp, color = AutomotiveGray)
              }
            }

            Column(horizontalAlignment = Alignment.End) {
              Text(
                text = "In: ${record?.checkInTime ?: "08:30 AM"}",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = when (currentStatus) {
                  AttendanceStatus.PRESENT -> StatusGreen
                  AttendanceStatus.LATE -> Color(0xFFD97706)
                  AttendanceStatus.ABSENT -> NandhiRed
                  else -> AutomotiveGray
                }
              )
              if (record?.notes != null) {
                Text(record.notes, fontSize = 10.sp, color = AutomotiveGray)
              }
            }
          }

          Spacer(modifier = Modifier.height(10.dp))
          Text("Duty Punch (Mark Attendance):", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = AutomotiveGray)

          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
          ) {
            listOf(
              AttendanceStatus.PRESENT,
              AttendanceStatus.LATE,
              AttendanceStatus.HALF_DAY,
              AttendanceStatus.ON_LEAVE,
              AttendanceStatus.ABSENT
            ).forEach { st ->
              val isSelected = currentStatus == st
              FilterChip(
                selected = isSelected,
                onClick = {
                  val checkIn = if (st == AttendanceStatus.ABSENT) null else SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date())
                  val note = when (st) {
                    AttendanceStatus.PRESENT -> "On time duty mark"
                    AttendanceStatus.LATE -> "Late punch (+15m)"
                    AttendanceStatus.HALF_DAY -> "Half day recorded"
                    AttendanceStatus.ON_LEAVE -> "Approved casual leave"
                    AttendanceStatus.ABSENT -> "Unannounced absence"
                  }
                  onMarkAttendance(emp.id, st, checkIn, emp.shift, note)
                },
                label = { Text(st.displayName, fontSize = 10.5.sp) },
                colors = FilterChipDefaults.filterChipColors(
                  selectedContainerColor = when (st) {
                    AttendanceStatus.PRESENT -> StatusGreenBg
                    AttendanceStatus.LATE -> Color(0xFFFEF3C7)
                    AttendanceStatus.HALF_DAY -> StatusOrangeBg
                    AttendanceStatus.ABSENT -> Color(0xFFFEE2E2)
                    AttendanceStatus.ON_LEAVE -> Color(0xFFEDE9FE)
                  },
                  selectedLabelColor = when (st) {
                    AttendanceStatus.PRESENT -> StatusGreen
                    AttendanceStatus.LATE -> Color(0xFFB45309)
                    AttendanceStatus.HALF_DAY -> StatusOrange
                    AttendanceStatus.ABSENT -> NandhiRed
                    AttendanceStatus.ON_LEAVE -> Color(0xFF7C3AED)
                  }
                ),
                modifier = Modifier.testTag("punch_${emp.id}_${st.name}")
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun SummaryItem(label: String, value: String, color: Color) {
  Column(horizontalAlignment = Alignment.CenterHorizontally) {
    Text(value, fontWeight = FontWeight.ExtraBold, fontSize = 14.5.sp, color = color)
    Text(label, fontSize = 10.sp, color = AutomotiveGray)
  }
}
