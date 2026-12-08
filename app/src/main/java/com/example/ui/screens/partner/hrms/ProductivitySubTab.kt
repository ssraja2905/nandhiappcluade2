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
import com.example.data.model.EmployeeRole
import com.example.data.model.WorkshopEmployee
import com.example.ui.theme.*

// Per-technician jobs completed, average turnaround, feedback rating, and rework count.
@Composable
fun ProductivitySubTab(
  employees: List<WorkshopEmployee>,
  currentRole: EmployeeRole
) {
  var showInfoSheet by remember { mutableStateOf(false) }

  // Technicians and mechanical floor staff
  val techStaff = remember(employees) {
    employees.filter {
      it.role == EmployeeRole.TECHNICIAN ||
        it.role == EmployeeRole.MASTER_TECHNICIAN ||
        it.role == EmployeeRole.AC_ELECTRICAL_SPECIALIST ||
        it.role == EmployeeRole.ALIGNMENT_TECHNICIAN ||
        it.role == EmployeeRole.HELPER ||
        it.role == EmployeeRole.DETAILER_WASHER
    }
  }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp)
  ) {
    // Header with Formula Info Sheet trigger
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Column {
          Text("Technician Labor & Bay Productivity", fontWeight = FontWeight.Bold, fontSize = 16.sp)
          Text("Jobs completed, turnaround time, feedback & rework counts", fontSize = 12.sp, color = AutomotiveGray)
        }
        IconButton(
          onClick = { showInfoSheet = true },
          modifier = Modifier.testTag("productivity_info_btn")
        ) {
          Icon(Icons.Default.Info, contentDescription = "View KPI Formulas", tint = StatusBlue)
        }
      }
    }

    // Advisory Policy Card
    item {
      Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFFFEF3C7)),
        modifier = Modifier.fillMaxWidth()
      ) {
        Row(
          modifier = Modifier.padding(12.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = Color(0xFFB45309), modifier = Modifier.size(20.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Column {
            Text("Advisory Metrics (No Automated Penalties)", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF92400E))
            Text("Metrics evaluate bay flow and coaching opportunities. Technician compensation is protected from automated deductions.", fontSize = 11.sp, color = Color(0xFFB45309))
          }
        }
      }
    }

    items(techStaff) { tech ->
      Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
          .fillMaxWidth()
          .testTag("tech_productivity_card_${tech.id}")
      ) {
        Column(modifier = Modifier.padding(14.dp)) {
          // Top Row: Avatar, Name, Employee ID, Bay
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
                  tech.name.take(2).uppercase(),
                  fontWeight = FontWeight.ExtraBold,
                  fontSize = 13.5.sp,
                  color = NandhiRed
                )
              }
              Spacer(modifier = Modifier.width(10.dp))
              Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Text(tech.name, fontWeight = FontWeight.Bold, fontSize = 14.5.sp)
                  Spacer(modifier = Modifier.width(4.dp))
                  Surface(shape = RoundedCornerShape(3.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                    Text(tech.employeeId, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp))
                  }
                }
                Text("Bay: ${tech.currentBay ?: "General Floor Lift"} • ${tech.role.displayName}", fontSize = 11.5.sp, color = AutomotiveGray)
              }
            }

            Surface(shape = RoundedCornerShape(8.dp), color = StatusGreenBg) {
              Text(
                "${tech.jobsCompletedThisMonth} Jobs Done",
                fontWeight = FontWeight.Bold,
                fontSize = 11.5.sp,
                color = StatusGreen,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
              )
            }
          }

          Spacer(modifier = Modifier.height(12.dp))

          // Core KPIs grid
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            ProductivityMetricTile(
              label = "Avg Time / Job",
              value = "${tech.averageTimePerJobHours} hrs",
              icon = Icons.Default.Timelapse,
              color = StatusBlue
            )
            ProductivityMetricTile(
              label = "Customer Rating",
              value = "${tech.customerRating} ★",
              icon = Icons.Default.Star,
              color = Color(0xFFF59E0B)
            )
            ProductivityMetricTile(
              label = "Rework / Returns",
              value = "${tech.reworkCount} rework",
              icon = Icons.Default.Replay,
              color = if (tech.reworkCount == 0) StatusGreen else NandhiRed
            )
            ProductivityMetricTile(
              label = "Efficiency Score",
              value = "${tech.efficiencyScore}%",
              icon = Icons.Default.Speed,
              color = StatusGreen
            )
          }

          Spacer(modifier = Modifier.height(10.dp))

          // Benchmark progress bar
          Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Technical Efficiency Index:", fontSize = 11.sp, color = AutomotiveGray)
            Spacer(modifier = Modifier.width(4.dp))
            Text("${tech.efficiencyScore}%", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = StatusBlue)
          }
          LinearProgressIndicator(
            progress = { tech.efficiencyScore / 100f },
            modifier = Modifier
              .fillMaxWidth()
              .padding(top = 4.dp)
              .clip(RoundedCornerShape(4.dp)),
            color = StatusBlue,
            trackColor = MaterialTheme.colorScheme.surfaceVariant
          )
        }
      }
    }
  }

  if (showInfoSheet) {
    ProductivityInfoSheetDialog(onDismiss = { showInfoSheet = false })
  }
}

@Composable
private fun ProductivityMetricTile(
  label: String,
  value: String,
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  color: Color
) {
  Column(horizontalAlignment = Alignment.CenterHorizontally) {
    Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
    Spacer(modifier = Modifier.height(2.dp))
    Text(value, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
    Text(label, fontSize = 9.5.sp, color = AutomotiveGray)
  }
}
