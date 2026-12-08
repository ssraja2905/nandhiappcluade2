package com.example.ui.screens.partner.erp

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.SparePartInventoryItem
import com.example.ui.theme.*

// Physical stock count dialog comparing counted quantities against system stock.
@Composable
fun PhysicalStockCountDialog(
  inventory: List<SparePartInventoryItem>,
  onDismiss: () -> Unit,
  onPostAdjustments: (Map<String, Int>, String) -> Unit // partId -> newCount, auditReason
) {
  // Store counted quantities: partId -> countedQty string
  val countedMap = remember {
    mutableStateMapOf<String, String>().apply {
      inventory.forEach { put(it.id, it.stockQuantity.toString()) }
    }
  }
  var auditReason by remember { mutableStateOf("Monthly Physical Stock Count & Reconciliation") }
  var showConfirmDialog by remember { mutableStateOf(false) }

  // Computations
  val differences = inventory.map { item ->
    val counted = countedMap[item.id]?.toIntOrNull() ?: item.stockQuantity
    val diff = counted - item.stockQuantity
    val diffValuation = diff * item.purchasePrice
    Triple(item, diff, diffValuation)
  }

  val totalDiscrepancies = differences.count { it.second != 0 }
  val matchedCount = differences.count { it.second == 0 }
  val netValuationVariance = differences.sumOf { it.third }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false)
  ) {
    Card(
      shape = RoundedCornerShape(20.dp),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
      modifier = Modifier
        .fillMaxWidth(0.95f)
        .fillMaxHeight(0.92f)
        .imePadding()
    ) {
      Column(
        modifier = Modifier
          .fillMaxSize()
          .padding(20.dp)
      ) {
        // Header
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.FactCheck, contentDescription = null, tint = NandhiRed, modifier = Modifier.size(26.dp))
            Spacer(modifier = Modifier.width(10.dp))
            Column {
              Text("Physical Stock Count & Audit", fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
              Text("Verify physical bay items vs system records", fontSize = 12.sp, color = AutomotiveGray)
            }
          }
          IconButton(onClick = onDismiss) {
            Icon(Icons.Default.Close, contentDescription = "Close")
          }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Summary KPI Bar
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = StatusBlueBg,
            modifier = Modifier.weight(1f)
          ) {
            Column(modifier = Modifier.padding(10.dp)) {
              Text("Total Items", fontSize = 10.5.sp, color = AutomotiveGray)
              Text("${inventory.size}", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = StatusBlue)
            }
          }
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = StatusGreenBg,
            modifier = Modifier.weight(1f)
          ) {
            Column(modifier = Modifier.padding(10.dp)) {
              Text("Matched (0 diff)", fontSize = 10.5.sp, color = AutomotiveGray)
              Text("$matchedCount", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = StatusGreen)
            }
          }
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = if (totalDiscrepancies > 0) Color(0xFFFEE2E2) else Color(0xFFF3F4F6),
            modifier = Modifier.weight(1f)
          ) {
            Column(modifier = Modifier.padding(10.dp)) {
              Text("Discrepancies", fontSize = 10.5.sp, color = AutomotiveGray)
              Text("$totalDiscrepancies", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = if (totalDiscrepancies > 0) NandhiRed else AutomotiveGray)
            }
          }
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = Color(0xFFF3F4F6),
            modifier = Modifier.weight(1.2f)
          ) {
            Column(modifier = Modifier.padding(10.dp)) {
              Text("Net Variance", fontSize = 10.5.sp, color = AutomotiveGray)
              val prefix = if (netValuationVariance > 0) "+₹" else if (netValuationVariance < 0) "-₹" else "₹"
              Text(
                "$prefix${kotlin.math.abs(netValuationVariance.toInt())}",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = if (netValuationVariance >= 0) StatusGreen else NandhiRed
              )
            }
          }
        }

        Spacer(modifier = Modifier.height(12.dp))

        OutlinedTextField(
          value = auditReason,
          onValueChange = { auditReason = it },
          label = { Text("Audit Reason / Reconciliation Memo *") },
          modifier = Modifier.fillMaxWidth(),
          singleLine = true
        )

        Spacer(modifier = Modifier.height(12.dp))

        // Stock count table / list
        LazyColumn(
          modifier = Modifier
            .weight(1f)
            .fillMaxWidth(),
          verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          items(differences) { (item, diff, diffVal) ->
            Card(
              shape = RoundedCornerShape(12.dp),
              colors = CardDefaults.cardColors(
                containerColor = if (diff != 0) Color(0xFFFEF2F2) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
              ),
              modifier = Modifier.fillMaxWidth()
            ) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
              ) {
                Column(modifier = Modifier.weight(1.8f)) {
                  Text(item.name, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                  Text("SKU: ${item.sku} • ${item.shelfLocation}", fontSize = 11.sp, color = AutomotiveGray)
                  Text("Cost: ₹${item.purchasePrice.toInt()} • System Qty: ${item.stockQuantity} ${item.unit}", fontSize = 11.5.sp, color = StatusBlue)
                }

                // Counted input
                Column(
                  horizontalAlignment = Alignment.CenterHorizontally,
                  modifier = Modifier.width(90.dp)
                ) {
                  Text("Counted", fontSize = 10.sp, color = AutomotiveGray)
                  OutlinedTextField(
                    value = countedMap[item.id] ?: "",
                    onValueChange = { countedMap[item.id] = it.filter { ch -> ch.isDigit() } },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    textStyle = LocalTextStyle.current.copy(fontWeight = FontWeight.Bold, fontSize = 14.sp),
                    modifier = Modifier.fillMaxWidth().testTag("count_input_${item.id}")
                  )
                }

                Spacer(modifier = Modifier.width(8.dp))

                // Difference indicator badge
                Column(
                  horizontalAlignment = Alignment.End,
                  modifier = Modifier.width(90.dp)
                ) {
                  Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = when {
                      diff == 0 -> StatusGreenBg
                      diff > 0 -> StatusBlueBg
                      else -> Color(0xFFFEE2E2)
                    }
                  ) {
                    Text(
                      text = when {
                        diff == 0 -> "Matched"
                        diff > 0 -> "+$diff Surplus"
                        else -> "$diff Deficit"
                      },
                      fontSize = 11.sp,
                      fontWeight = FontWeight.Bold,
                      color = when {
                        diff == 0 -> StatusGreen
                        diff > 0 -> StatusBlue
                        else -> NandhiRed
                      },
                      modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                    )
                  }
                  if (diff != 0) {
                    Text(
                      text = "${if (diffVal > 0) "+₹" else "-₹"}${kotlin.math.abs(diffVal.toInt())}",
                      fontSize = 10.5.sp,
                      fontWeight = FontWeight.SemiBold,
                      color = if (diffVal >= 0) StatusGreen else NandhiRed
                    )
                  }
                }
              }
            }
          }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Action Buttons
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.End,
          verticalAlignment = Alignment.CenterVertically
        ) {
          TextButton(onClick = onDismiss) {
            Text("Cancel")
          }
          Spacer(modifier = Modifier.width(10.dp))
          Button(
            onClick = {
              if (auditReason.isNotBlank()) {
                showConfirmDialog = true
              }
            },
            colors = ButtonDefaults.buttonColors(containerColor = if (totalDiscrepancies > 0) NandhiRed else StatusGreen),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.testTag("post_stock_audit_btn")
          ) {
            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              if (totalDiscrepancies > 0) "Post $totalDiscrepancies Adjustments" else "Confirm Audited Quantities",
              fontWeight = FontWeight.Bold
            )
          }
        }
      }
    }
  }

  if (showConfirmDialog) {
    AlertDialog(
      onDismissRequest = { showConfirmDialog = false },
      title = { Text("Confirm Stock Adjustments") },
      text = {
        Text("Are you sure you want to post adjustments for $totalDiscrepancies items? This will update system stock levels and record StockMovements under '$auditReason'.")
      },
      confirmButton = {
        Button(
          onClick = {
            showConfirmDialog = false
            val parsedCounts = mutableMapOf<String, Int>()
            inventory.forEach { item ->
              val count = countedMap[item.id]?.toIntOrNull() ?: item.stockQuantity
              parsedCounts[item.id] = count
            }
            onPostAdjustments(parsedCounts, auditReason.trim())
          },
          colors = ButtonDefaults.buttonColors(containerColor = NandhiRed)
        ) {
          Text("Yes, Post Adjustments")
        }
      },
      dismissButton = {
        TextButton(onClick = { showConfirmDialog = false }) {
          Text("Cancel")
        }
      }
    )
  }
}
