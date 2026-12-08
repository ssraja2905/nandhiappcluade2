package com.example.ui.screens.partner.erp

import androidx.compose.foundation.background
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.SparePartInventoryItem
import com.example.ui.theme.*

// Barcode capture and quick lookup dialog for inventory items.
@Composable
fun BarcodeScanDialog(
  inventory: List<SparePartInventoryItem>,
  onDismiss: () -> Unit,
  onBarcodeCaptured: (String) -> Unit
) {
  var manualBarcode by remember { mutableStateOf("") }
  var isScanningCamera by remember { mutableStateOf(false) }

  // Sample existing barcodes from inventory for rapid testing
  val existingBarcodes = remember(inventory) {
    inventory.filter { it.barcode.isNotBlank() }.take(4)
  }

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
        verticalArrangement = Arrangement.spacedBy(14.dp)
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.QrCodeScanner, contentDescription = null, tint = NandhiRed, modifier = Modifier.size(24.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Column {
              Text("Barcode / QR Scanner", fontWeight = FontWeight.Bold, fontSize = 16.sp)
              Text("Scan SKU or enter manual barcode string", fontSize = 11.5.sp, color = AutomotiveGray)
            }
          }
          IconButton(onClick = onDismiss) {
            Icon(Icons.Default.Close, contentDescription = "Close")
          }
        }

        // Camera Viewfinder Box
        Card(
          shape = RoundedCornerShape(12.dp),
          colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
          modifier = Modifier
            .fillMaxWidth()
            .height(140.dp)
        ) {
          Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
          ) {
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.Center
            ) {
              Icon(
                Icons.Default.CenterFocusStrong,
                contentDescription = null,
                tint = if (isScanningCamera) StatusGreen else Color.White,
                modifier = Modifier.size(48.dp)
              )
              Spacer(modifier = Modifier.height(8.dp))
              Text(
                if (isScanningCamera) "Align barcode within target frame..." else "Camera scanner ready (or use hardware scan gun)",
                color = Color.LightGray,
                fontSize = 11.5.sp
              )
            }
          }
        }

        // Manual Input / Hardware Scanner Input
        OutlinedTextField(
          value = manualBarcode,
          onValueChange = { manualBarcode = it },
          label = { Text("Barcode / QR Code String *") },
          placeholder = { Text("e.g. 8901030456123 or MOBIL-5W30") },
          leadingIcon = { Icon(Icons.Default.QrCode, contentDescription = null) },
          trailingIcon = {
            if (manualBarcode.isNotBlank()) {
              IconButton(onClick = { onBarcodeCaptured(manualBarcode.trim()) }) {
                Icon(Icons.Default.ArrowForward, contentDescription = "Search", tint = NandhiRed)
              }
            }
          },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("barcode_manual_input")
        )

        // Quick sample test barcodes
        if (existingBarcodes.isNotEmpty()) {
          Column {
            Text("Test Barcodes from Inventory:", fontSize = 11.sp, color = AutomotiveGray, fontWeight = FontWeight.SemiBold)
            Spacer(modifier = Modifier.height(6.dp))
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
              existingBarcodes.forEach { item ->
                Surface(
                  shape = RoundedCornerShape(6.dp),
                  color = MaterialTheme.colorScheme.surfaceVariant,
                  modifier = Modifier.fillMaxWidth(),
                  onClick = {
                    onBarcodeCaptured(item.barcode)
                  }
                ) {
                  Row(
                    modifier = Modifier
                      .fillMaxWidth()
                      .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    Text(item.name.take(24) + "...", fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    Text(item.barcode, fontSize = 11.sp, color = NandhiRed, fontWeight = FontWeight.Bold)
                  }
                }
              }
            }
          }
        }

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
              if (manualBarcode.isNotBlank()) {
                onBarcodeCaptured(manualBarcode.trim())
              }
            },
            enabled = manualBarcode.isNotBlank(),
            colors = ButtonDefaults.buttonColors(containerColor = NandhiRed)
          ) {
            Text("Find Part")
          }
        }
      }
    }
  }
}
