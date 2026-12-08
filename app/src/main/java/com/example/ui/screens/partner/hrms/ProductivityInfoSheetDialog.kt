package com.example.ui.screens.partner.hrms

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.ui.theme.*

// Info dialog explaining technician productivity KPI formulas and fair-use guidance.
@Composable
fun ProductivityInfoSheetDialog(
  onDismiss: () -> Unit
) {
  Dialog(onDismissRequest = onDismiss) {
    Card(
      shape = RoundedCornerShape(18.dp),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
      modifier = Modifier
        .fillMaxWidth(0.95f)
        .padding(4.dp)
        .testTag("productivity_info_dialog")
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Calculate, contentDescription = null, tint = StatusBlue, modifier = Modifier.size(24.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Column {
              Text("Technician Productivity KPIs", fontWeight = FontWeight.Bold, fontSize = 16.sp)
              Text("Mathematical formulas, date basis & fair labor policy", fontSize = 11.5.sp, color = AutomotiveGray)
            }
          }
          IconButton(onClick = onDismiss) {
            Icon(Icons.Default.Close, contentDescription = "Close")
          }
        }

        // Strict Policy Banner
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = Color(0xFFFEF3C7),
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = Color(0xFFB45309), modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = "Fair Labor Policy: All technician productivity metrics are advisory diagnostic tools for coaching, training, and recognition. The platform does NOT automatically penalise or deduct technician salaries.",
              fontSize = 11.5.sp,
              fontWeight = FontWeight.SemiBold,
              color = Color(0xFF92400E),
              lineHeight = 16.sp
            )
          }
        }

        LazyColumn(
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 380.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          item {
            FormulaCard(
              kpiNumber = "1",
              title = "Jobs Completed per Technician",
              formula = "Count(JobCard where technicianId == EMP_ID and stage in [DELIVERED, CLOSED])",
              dateBasis = "Delivery date within current calendar month.",
              filter = "Only delivered or verified closed vehicles. Excludes cancelled jobs.",
              meaning = "Reflects direct workshop throughput and mechanical job velocity."
            )
          }

          item {
            FormulaCard(
              kpiNumber = "2",
              title = "Average Time per Job (Turnaround Time)",
              formula = "Mean(JobCard.deliveryTime - JobCard.workStartTime) for completed jobs",
              dateBasis = "Calculated across jobs delivered in the past 30 days.",
              filter = "Delivered job cards with recorded check-in and delivery timestamps.",
              meaning = "Evaluates technician efficiency against standard labor guide book hours."
            )
          }

          item {
            FormulaCard(
              kpiNumber = "3",
              title = "Customer Feedback Rating (Stars)",
              formula = "Σ(ReviewRating.stars for technician's assigned jobs) / TotalJobReviews",
              dateBasis = "Rolling average over all post-service customer ratings.",
              filter = "Verified customer reviews linked via booking or job card ID.",
              meaning = "Measures repair quality, vehicle cleanliness, and owner satisfaction."
            )
          }

          item {
            FormulaCard(
              kpiNumber = "4",
              title = "Rework & Bay Return Count",
              formula = "Count(JobCards flagged as REWORK or Customer Complaint returned within 14 days)",
              dateBasis = "Repeat visits within warranty period (14 days / 500 km).",
              filter = "Re-opened or linked warranty claims attributed to mechanical assembly.",
              meaning = "Quality gate indicator. Low rework confirms zero defect workmanship."
            )
          }

          item {
            FormulaCard(
              kpiNumber = "5",
              title = "Efficiency Benchmark Index",
              formula = "((Standard Book Hours Billed / Actual Clocked Bay Hours) * 100%)",
              dateBasis = "Monthly accumulated labor hours.",
              filter = "Billed labor line items vs bay occupancy sensor/timer.",
              meaning = "Tracks technical proficiency without punitive automated deductions."
            )
          }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
          Button(onClick = onDismiss) { Text("Understood") }
        }
      }
    }
  }
}

@Composable
private fun FormulaCard(
  kpiNumber: String,
  title: String,
  formula: String,
  dateBasis: String,
  filter: String,
  meaning: String
) {
  Card(
    shape = RoundedCornerShape(10.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
    modifier = Modifier.fillMaxWidth()
  ) {
    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Surface(shape = RoundedCornerShape(4.dp), color = StatusBlueBg) {
          Text("KPI $kpiNumber", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = StatusBlue, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
        }
        Spacer(modifier = Modifier.width(6.dp))
        Text(title, fontWeight = FontWeight.Bold, fontSize = 13.sp)
      }
      Spacer(modifier = Modifier.height(2.dp))
      Text("Formula: $formula", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = NandhiRed)
      Text("Date Basis: $dateBasis", fontSize = 11.sp, color = AutomotiveGray)
      Text("Filter: $filter", fontSize = 11.sp, color = AutomotiveGray)
      Text("Purpose: $meaning", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface)
    }
  }
}
