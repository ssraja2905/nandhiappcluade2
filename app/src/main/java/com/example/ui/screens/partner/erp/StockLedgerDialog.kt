package com.example.ui.screens.partner.erp

import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.SparePartInventoryItem
import com.example.data.model.StockMovement
import com.example.data.model.StockMovementType
import com.example.ui.theme.*

// Displays the movement ledger for a single inventory item.
@Composable
fun StockLedgerDialog(
  part: SparePartInventoryItem,
  movements: List<StockMovement>,
  onDismiss: () -> Unit,
  onAdjustStockClick: () -> Unit
) {
  val partMovements = remember(movements, part.id) {
    movements.filter { it.partId == part.id }.sortedByDescending { it.at }
  }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false)
  ) {
    Card(
      shape = RoundedCornerShape(20.dp),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
      modifier = Modifier
        .fillMaxWidth(0.95f)
        .fillMaxHeight(0.9f)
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
            Icon(Icons.Default.MenuBook, contentDescription = null, tint = NandhiRed, modifier = Modifier.size(24.dp))
            Spacer(modifier = Modifier.width(10.dp))
            Column {
              Text("Stock Movement Ledger", fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
              Text("${part.name} (SKU: ${part.sku})", fontSize = 12.sp, color = AutomotiveGray)
            }
          }
          IconButton(onClick = onDismiss) {
            Icon(Icons.Default.Close, contentDescription = "Close")
          }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Snapshot Card
        Card(
          shape = RoundedCornerShape(12.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)),
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Column {
              Text("Current Stock Balance", fontSize = 11.sp, color = AutomotiveGray)
              Text(
                "${part.stockQuantity} ${part.unit}",
                fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold,
                color = if (part.isLowStock) NandhiRed else StatusGreen
              )
              if (part.isLowStock) {
                Text("⚠️ Below reorder level (${part.reorderLevel})", fontSize = 11.sp, color = NandhiRed)
              }
            }

            Column {
              Text("Purchase Cost: ₹${part.purchasePrice.toInt()}", fontSize = 11.5.sp, color = AutomotiveGray)
              Text("Selling Price: ₹${part.sellingPrice}", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
              Text("Shelf: ${part.shelfLocation}", fontSize = 11.5.sp, color = AutomotiveGray)
            }

            Button(
              onClick = onAdjustStockClick,
              colors = ButtonDefaults.buttonColors(containerColor = NandhiRed),
              shape = RoundedCornerShape(8.dp)
            ) {
              Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(15.dp))
              Spacer(modifier = Modifier.width(4.dp))
              Text("Stock Adjustment", fontSize = 11.5.sp)
            }
          }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Text(
          "Movement History (${partMovements.size} entries):",
          fontWeight = FontWeight.Bold,
          fontSize = 13.5.sp
        )

        Spacer(modifier = Modifier.height(8.dp))

        if (partMovements.isEmpty()) {
          Box(
            modifier = Modifier
              .weight(1f)
              .fillMaxWidth(),
            contentAlignment = Alignment.Center
          ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
              Icon(Icons.Default.History, contentDescription = null, tint = AutomotiveGray, modifier = Modifier.size(40.dp))
              Spacer(modifier = Modifier.height(6.dp))
              Text("No movement entries recorded yet.", color = AutomotiveGray, fontSize = 13.sp)
            }
          }
        } else {
          LazyColumn(
            modifier = Modifier
              .weight(1f)
              .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            items(partMovements) { mv ->
              val isPositive = mv.qty * mv.type.multiplier > 0
              val isZero = mv.qty == 0
              val deltaStr = when {
                mv.type == StockMovementType.OPENING -> "+${mv.qty}"
                isPositive -> "+${mv.qty}"
                else -> "-${kotlin.math.abs(mv.qty)}"
              }

              Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
              ) {
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                      Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = when (mv.type) {
                          StockMovementType.OPENING -> StatusBlueBg
                          StockMovementType.PURCHASE -> StatusGreenBg
                          StockMovementType.ISSUE_TO_JOB -> Color(0xFFFEE2E2)
                          StockMovementType.RETURN -> Color(0xFFEDE9FE)
                          StockMovementType.ADJUSTMENT -> Color(0xFFFEF3C7)
                          StockMovementType.TRANSFER -> Color(0xFFE0E7FF)
                          StockMovementType.PURCHASE_RETURN -> Color(0xFFFFEDD5)
                        }
                      ) {
                        Text(
                          text = mv.type.displayName,
                          fontSize = 10.5.sp,
                          fontWeight = FontWeight.Bold,
                          color = when (mv.type) {
                            StockMovementType.OPENING -> StatusBlue
                            StockMovementType.PURCHASE -> StatusGreen
                            StockMovementType.ISSUE_TO_JOB -> NandhiRed
                            StockMovementType.RETURN -> Color(0xFF6B21A8)
                            StockMovementType.ADJUSTMENT -> Color(0xFFB45309)
                            StockMovementType.TRANSFER -> Color(0xFF4338CA)
                            StockMovementType.PURCHASE_RETURN -> Color(0xFFC2410C)
                          },
                          modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                      }
                      Spacer(modifier = Modifier.width(8.dp))
                      Text(mv.at, fontSize = 11.sp, color = AutomotiveGray)
                    }

                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                      text = mv.reason.ifBlank { "Standard ${mv.type.displayName}" },
                      fontSize = 12.5.sp,
                      fontWeight = FontWeight.Medium
                    )
                    Text(
                      text = "Logged by: ${mv.doneBy}${if (mv.jobCardId != null) " • Job: ${mv.jobCardId}" else ""}${if (mv.purchaseId != null) " • PO: ${mv.purchaseId}" else ""}",
                      fontSize = 11.sp,
                      color = AutomotiveGray
                    )
                  }

                  Column(horizontalAlignment = Alignment.End) {
                    Text(
                      text = "$deltaStr ${part.unit}",
                      fontSize = 15.sp,
                      fontWeight = FontWeight.ExtraBold,
                      color = if (isPositive || mv.type == StockMovementType.OPENING) StatusGreen else NandhiRed
                    )
                    if (mv.newQty > 0 || mv.previousQty > 0) {
                      Text(
                        text = "Bal: ${mv.newQty} ${part.unit}",
                        fontSize = 11.sp,
                        color = AutomotiveGray
                      )
                    }
                  }
                }
              }
            }
          }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
          Button(onClick = onDismiss) {
            Text("Close")
          }
        }
      }
    }
  }
}
