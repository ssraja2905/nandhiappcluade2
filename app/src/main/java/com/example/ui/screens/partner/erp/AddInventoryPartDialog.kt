package com.example.ui.screens.partner.erp

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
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

// Dialog for adding or editing a spare part in workshop inventory.
@Composable
fun AddInventoryPartDialog(
  onDismiss: () -> Unit,
  onSave: (SparePartInventoryItem) -> Unit,
  initialBarcode: String = "",
  existingPart: SparePartInventoryItem? = null,
  workshopId: String = "ws_1"
) {
  var name by remember(existingPart) { mutableStateOf(existingPart?.name ?: "") }
  var sku by remember(existingPart) { mutableStateOf(existingPart?.sku ?: "") }
  var barcode by remember(existingPart) { mutableStateOf(existingPart?.barcode ?: initialBarcode) }
  var category by remember(existingPart) { mutableStateOf(existingPart?.category ?: "Lubricants & Fluids") }
  var brand by remember(existingPart) { mutableStateOf(existingPart?.brand ?: "Mobil 1") }
  var unit by remember(existingPart) { mutableStateOf(existingPart?.unit ?: "Litres") }
  var compatibleVehiclesText by remember(existingPart) {
    mutableStateOf(
      existingPart?.compatibleVehicles?.joinToString(", ")
        ?: "Hyundai Creta, Kia Seltos, Maruti Brezza"
    )
  }
  var purchasePriceStr by remember(existingPart) {
    mutableStateOf(existingPart?.purchasePrice?.toInt()?.toString() ?: "1200")
  }
  var sellingPriceStr by remember(existingPart) {
    mutableStateOf(existingPart?.sellingPrice?.toString() ?: "1650")
  }
  var gstRateStr by remember(existingPart) {
    mutableStateOf(existingPart?.gstRate?.toInt()?.toString() ?: "18")
  }
  var reorderLevelStr by remember(existingPart) {
    mutableStateOf(existingPart?.reorderLevel?.toString() ?: "5")
  }
  var initialStockStr by remember(existingPart) {
    mutableStateOf(existingPart?.stockQuantity?.toString() ?: "10")
  }
  var location by remember(existingPart) {
    mutableStateOf(existingPart?.shelfLocation?.ifBlank { existingPart.location } ?: "Rack A-01")
  }
  var warrantyMonthsStr by remember(existingPart) {
    mutableStateOf(existingPart?.warrantyMonths?.toString() ?: "12")
  }
  var batchOrSerial by remember(existingPart) { mutableStateOf(existingPart?.batchOrSerial ?: "") }
  var supplierName by remember(existingPart) { mutableStateOf(existingPart?.supplierName ?: "TVS Auto Spares & Lubricants") }
  var validationError by remember { mutableStateOf<String?>(null) }

  val categories = listOf(
    "Lubricants & Fluids",
    "Braking System",
    "Filters & Plugs",
    "Electrical & Battery",
    "Suspension & Steering",
    "Consumables & Care"
  )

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
          Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Icon(
              if (existingPart != null) Icons.Default.Edit else Icons.Default.AddBox,
              contentDescription = null,
              tint = NandhiRed,
              modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column {
              Text(
                if (existingPart != null) "Edit Spare Part Record" else "Add Spare Part to ERP Inventory",
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp
              )
              Text("Master catalog record with tax, barcode & vehicle compatibility", fontSize = 11.5.sp, color = AutomotiveGray)
            }
          }
          IconButton(onClick = onDismiss) {
            Icon(Icons.Default.Close, contentDescription = "Close")
          }
        }

        Spacer(modifier = Modifier.height(10.dp))

        LazyColumn(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          item {
            OutlinedTextField(
              value = name,
              onValueChange = { name = it },
              label = { Text("Part Name *") },
              placeholder = { Text("e.g. Mobil 1 5W-30 Synthetic (3.5L)") },
              modifier = Modifier.fillMaxWidth().testTag("part_name_input")
            )
          }

          item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              OutlinedTextField(
                value = sku,
                onValueChange = { sku = it },
                label = { Text("SKU / Part Number *") },
                placeholder = { Text("MOBIL-5W30") },
                modifier = Modifier.weight(1f).testTag("part_sku_input")
              )
              OutlinedTextField(
                value = barcode,
                onValueChange = { barcode = it },
                label = { Text("Barcode / QR String") },
                placeholder = { Text("890123456789") },
                modifier = Modifier.weight(1f).testTag("part_barcode_input")
              )
            }
          }

          item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              OutlinedTextField(
                value = brand,
                onValueChange = { brand = it },
                label = { Text("Brand / Manufacturer") },
                placeholder = { Text("e.g. Bosch, Mobil, Mann") },
                modifier = Modifier.weight(1f)
              )
              OutlinedTextField(
                value = unit,
                onValueChange = { unit = it },
                label = { Text("Unit of Measure") },
                modifier = Modifier.weight(1f)
              )
            }
          }

          // Category Chips
          item {
            Column {
              Text("Category:", fontSize = 11.5.sp, color = AutomotiveGray, fontWeight = FontWeight.SemiBold)
              Spacer(modifier = Modifier.height(4.dp))
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
              ) {
                categories.take(3).forEach { cat ->
                  FilterChip(
                    selected = category == cat,
                    onClick = { category = cat },
                    label = { Text(cat, fontSize = 11.sp) }
                  )
                }
              }
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
              ) {
                categories.drop(3).forEach { cat ->
                  FilterChip(
                    selected = category == cat,
                    onClick = { category = cat },
                    label = { Text(cat, fontSize = 11.sp) }
                  )
                }
              }
            }
          }

          item {
            OutlinedTextField(
              value = compatibleVehiclesText,
              onValueChange = { compatibleVehiclesText = it },
              label = { Text("Compatible Vehicles (Comma Separated List)") },
              placeholder = { Text("e.g. Hyundai Creta, Kia Seltos, Maruti Brezza") },
              modifier = Modifier.fillMaxWidth()
            )
          }

          item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              OutlinedTextField(
                value = purchasePriceStr,
                onValueChange = { purchasePriceStr = it },
                label = { Text("Purchase Price (₹) *") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f).testTag("part_cost_input")
              )
              OutlinedTextField(
                value = sellingPriceStr,
                onValueChange = { sellingPriceStr = it },
                label = { Text("Selling Price (₹) *") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f).testTag("part_sell_input")
              )
              OutlinedTextField(
                value = gstRateStr,
                onValueChange = { gstRateStr = it },
                label = { Text("GST Rate (%)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(0.8f)
              )
            }
          }

          item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              OutlinedTextField(
                value = initialStockStr,
                onValueChange = { initialStockStr = it },
                label = { Text("Initial Stock Qty") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f).testTag("part_initial_stock_input")
              )
              OutlinedTextField(
                value = reorderLevelStr,
                onValueChange = { reorderLevelStr = it },
                label = { Text("Reorder Level *") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f)
              )
            }
          }

          item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              OutlinedTextField(
                value = location,
                onValueChange = { location = it },
                label = { Text("Shelf / Bin Location") },
                placeholder = { Text("Rack B-03") },
                modifier = Modifier.weight(1f)
              )
              OutlinedTextField(
                value = warrantyMonthsStr,
                onValueChange = { warrantyMonthsStr = it },
                label = { Text("Warranty (Months)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f)
              )
            }
          }

          item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              OutlinedTextField(
                value = batchOrSerial,
                onValueChange = { batchOrSerial = it },
                label = { Text("Batch / Serial No. (Optional)") },
                placeholder = { Text("LOT-2026-X") },
                modifier = Modifier.weight(1f)
              )
              OutlinedTextField(
                value = supplierName,
                onValueChange = { supplierName = it },
                label = { Text("Primary Supplier") },
                modifier = Modifier.weight(1.2f)
              )
            }
          }
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (validationError != null) {
          Surface(
            shape = RoundedCornerShape(8.dp),
            color = NandhiRedSoft,
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
          ) {
            Text(
              text = validationError!!,
              color = NandhiRed,
              fontSize = 12.sp,
              fontWeight = FontWeight.SemiBold,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
            )
          }
        }

        // Action Buttons
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.End
        ) {
          TextButton(onClick = onDismiss) { Text("Cancel") }
          Spacer(modifier = Modifier.width(8.dp))
          Button(
            onClick = {
              if (name.isBlank()) {
                validationError = "Please enter the spare part name."
                return@Button
              }
              val resolvedSku = sku.ifBlank { barcode }.trim()
              if (resolvedSku.isBlank()) {
                validationError = "Please enter a SKU / Part Number or Barcode."
                return@Button
              }
              validationError = null
              val purchasePrice = purchasePriceStr.toDoubleOrNull() ?: 500.0
              val sellingPrice = sellingPriceStr.toIntOrNull() ?: 750
              val reorder = reorderLevelStr.toIntOrNull() ?: 5
              val parsedStock = initialStockStr.toIntOrNull() ?: (existingPart?.stockQuantity ?: 0)
              val gst = gstRateStr.toDoubleOrNull() ?: 18.0
              val warranty = warrantyMonthsStr.toIntOrNull() ?: 6

              val compList = compatibleVehiclesText.split(",")
                .map { it.trim() }
                .filter { it.isNotBlank() }

              val item = SparePartInventoryItem(
                id = existingPart?.id ?: "inv_${System.currentTimeMillis()}",
                workshopId = existingPart?.workshopId?.ifBlank { workshopId } ?: workshopId.ifBlank { "ws_1" },
                partNumber = resolvedSku,
                name = name.trim(),
                category = category.trim(),
                stockQuantity = parsedStock.coerceAtLeast(0),
                minReorderThreshold = reorder,
                costPrice = purchasePrice.toInt(),
                sellingPrice = sellingPrice,
                supplierName = supplierName.trim(),
                shelfLocation = location.trim(),
                lastRestockedDate = existingPart?.lastRestockedDate ?: "Today",
                sku = resolvedSku,
                barcode = barcode.trim(),
                brand = brand.trim(),
                unit = unit.trim(),
                compatibleVehicles = compList,
                purchasePrice = purchasePrice,
                gstRate = gst,
                reorderLevel = reorder,
                location = location.trim(),
                warrantyMonths = warranty,
                batchOrSerial = batchOrSerial.trim()
              )
              onSave(item)
            },
            enabled = name.isNotBlank(),
            colors = ButtonDefaults.buttonColors(containerColor = NandhiRed),
            modifier = Modifier.testTag("save_inventory_part_btn")
          ) {
            Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text(if (existingPart != null) "Update Part" else "Save Spare Part")
          }
        }
      }
    }
  }
}
