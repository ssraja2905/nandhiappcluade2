package com.example.ui.screens.partner.erp

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.SparePartInventoryItem
import com.example.ui.theme.*

// Dialog for owner/manager stock adjustments with a mandatory audit reason.
@Composable
fun StockAdjustmentDialog(
  part: SparePartInventoryItem,
  onDismiss: () -> Unit,
  onSaveAdjustment: (delta: Int, reason: String, who: String) -> Unit
) {
  var adjustmentMode by remember { mutableStateOf("DELTA") } // "DELTA" or "NEW_COUNT"
  var deltaStr by remember { mutableStateOf("1") }
  var isPositive by remember { mutableStateOf(true) }
  var newCountStr by remember { mutableStateOf(part.stockQuantity.toString()) }
  var reason by remember { mutableStateOf("") }
  var who by remember { mutableStateOf("Workshop Manager") }
  var errorText by remember { mutableStateOf<String?>(null) }

  // Quick preset reasons
  val presetReasons = listOf(
    "Damaged in shelf / transit",
    "Found excess during count",
    "Scrap / Expired fluid",
    "Breakage / Bay testing",
    "Customer warranty exchange"
  )

  val calculatedDelta = if (adjustmentMode == "DELTA") {
    val magnitude = deltaStr.toIntOrNull() ?: 0
    if (isPositive) magnitude else -magnitude
  } else {
    val newCount = newCountStr.toIntOrNull() ?: part.stockQuantity
    newCount - part.stockQuantity
  }

  val resultantQty = (part.stockQuantity + calculatedDelta).coerceAtLeast(0)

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
        verticalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        // Header with Security badge
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Security, contentDescription = null, tint = NandhiRed, modifier = Modifier.size(22.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Column {
              Text("Stock Adjustment Action", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
              Text("Owner / Workshop Manager Access Required", fontSize = 11.5.sp, color = AutomotiveGray)
            }
          }
          IconButton(onClick = onDismiss) {
            Icon(Icons.Default.Close, contentDescription = "Close")
          }
        }

        // Current snapshot
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Column {
              Text(part.name, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
              Text("SKU: ${part.sku} • Location: ${part.shelfLocation}", fontSize = 11.5.sp, color = AutomotiveGray)
            }
            Column(horizontalAlignment = Alignment.End) {
              Text("Current Stock", fontSize = 10.5.sp, color = AutomotiveGray)
              Text("${part.stockQuantity} ${part.unit}", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, color = StatusBlue)
            }
          }
        }

        // Mode Selector: Delta vs New Count
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          FilterChip(
            selected = adjustmentMode == "DELTA",
            onClick = { adjustmentMode = "DELTA" },
            label = { Text("Adjustment Delta (+/-)") },
            modifier = Modifier.weight(1f)
          )
          FilterChip(
            selected = adjustmentMode == "NEW_COUNT",
            onClick = { adjustmentMode = "NEW_COUNT" },
            label = { Text("Exact Counted Qty") },
            modifier = Modifier.weight(1f)
          )
        }

        if (adjustmentMode == "DELTA") {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            // Sign Toggle
            Button(
              onClick = { isPositive = !isPositive },
              colors = ButtonDefaults.buttonColors(
                containerColor = if (isPositive) StatusGreen else NandhiRed
              ),
              shape = RoundedCornerShape(8.dp)
            ) {
              Text(if (isPositive) "+ Add" else "- Deduct", fontWeight = FontWeight.Bold)
            }

            OutlinedTextField(
              value = deltaStr,
              onValueChange = { deltaStr = it.filter { ch -> ch.isDigit() } },
              label = { Text("Quantity Delta") },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
              modifier = Modifier.weight(1f).testTag("stock_adjust_delta_input")
            )
          }
        } else {
          OutlinedTextField(
            value = newCountStr,
            onValueChange = { newCountStr = it.filter { ch -> ch.isDigit() } },
            label = { Text("New Counted Stock Quantity") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth().testTag("stock_adjust_new_count_input")
          )
        }

        // Result preview
        Surface(
          shape = RoundedCornerShape(8.dp),
          color = StatusBlueBg,
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Text("Resulting New Stock:", fontSize = 12.sp, color = StatusBlue)
            Text(
              "${part.stockQuantity} → $resultantQty ${part.unit} (${if (calculatedDelta >= 0) "+$calculatedDelta" else "$calculatedDelta"})",
              fontSize = 13.sp,
              fontWeight = FontWeight.Bold,
              color = StatusBlue
            )
          }
        }

        // Reason Input (MANDATORY)
        OutlinedTextField(
          value = reason,
          onValueChange = {
            reason = it
            errorText = null
          },
          label = { Text("Reason for Adjustment * (Required)") },
          placeholder = { Text("e.g. Broken in shelf, audit reconciliation") },
          isError = errorText != null,
          modifier = Modifier.fillMaxWidth().testTag("stock_adjust_reason_input")
        )

        // Preset reasons row
        Text("Quick Reason Presets:", fontSize = 11.sp, color = AutomotiveGray)
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          presetReasons.take(2).forEach { p ->
            Surface(
              shape = RoundedCornerShape(6.dp),
              color = MaterialTheme.colorScheme.surfaceVariant,
              onClick = { reason = p }
            ) {
              Text(p, fontSize = 10.5.sp, modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp))
            }
          }
        }

        // Authorized By
        OutlinedTextField(
          value = who,
          onValueChange = { who = it },
          label = { Text("Authorized By (Owner/Manager)") },
          modifier = Modifier.fillMaxWidth(),
          singleLine = true
        )

        if (errorText != null) {
          Text(errorText!!, color = NandhiRed, fontSize = 12.sp)
        }

        // Submit
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.End
        ) {
          TextButton(onClick = onDismiss) {
            Text("Cancel")
          }
          Spacer(modifier = Modifier.width(8.dp))
          Button(
            onClick = {
              if (reason.isBlank()) {
                errorText = "Please provide a mandatory reason for stock adjustment."
                return@Button
              }
              if (calculatedDelta == 0) {
                errorText = "Adjustment delta cannot be zero."
                return@Button
              }
              onSaveAdjustment(calculatedDelta, reason.trim(), who.trim())
            },
            colors = ButtonDefaults.buttonColors(containerColor = NandhiRed),
            modifier = Modifier.testTag("submit_stock_adjustment_btn")
          ) {
            Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Post Adjustment")
          }
        }
      }
    }
  }
}
