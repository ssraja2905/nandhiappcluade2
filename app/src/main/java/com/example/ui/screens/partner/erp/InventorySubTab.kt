package com.example.ui.screens.partner.erp

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import com.example.data.model.SparePartInventoryItem
import com.example.data.model.StockMovement
import com.example.ui.theme.*

// Spare parts inventory list with stock ledger, adjustments, physical count, and barcode scan.
@Composable
fun InventorySubTab(
  workshopId: String = "ws_1",
  inventory: List<SparePartInventoryItem>,
  stockMovements: List<StockMovement>,
  searchQuery: String,
  isTechnician: Boolean = false,
  onSearchChange: (String) -> Unit,
  onRecordAdjustment: (partId: String, delta: Int, reason: String, who: String) -> Unit,
  onAddNewPart: (SparePartInventoryItem) -> Unit,
  onUpdatePart: (SparePartInventoryItem) -> Unit = {},
  onDeletePart: (String) -> Unit = {},
  onPostPhysicalCount: (Map<String, Int>, String) -> Unit
) {
  var selectedCategory by remember { mutableStateOf<String?>(null) }
  var filterLowStockOnly by remember { mutableStateOf(false) }

  // Dialog states
  var showBarcodeDialog by remember { mutableStateOf(false) }
  var showAddPartDialog by remember { mutableStateOf(false) }
  var showPhysicalCountDialog by remember { mutableStateOf(false) }
  var selectedPartForView by remember { mutableStateOf<SparePartInventoryItem?>(null) }
  var selectedPartForEdit by remember { mutableStateOf<SparePartInventoryItem?>(null) }
  var selectedPartForDelete by remember { mutableStateOf<SparePartInventoryItem?>(null) }
  var selectedPartForLedger by remember { mutableStateOf<SparePartInventoryItem?>(null) }
  var selectedPartForAdjustment by remember { mutableStateOf<SparePartInventoryItem?>(null) }
  var scannedBarcodeForAdd by remember { mutableStateOf("") }

  val categories = remember(inventory) {
    listOf("All") + inventory.map { it.category }.distinct()
  }

  val lowStockItemsCount = remember(inventory) {
    inventory.count { it.isLowStock }
  }

  val filteredList = remember(inventory, searchQuery, selectedCategory, filterLowStockOnly) {
    inventory.filter { item ->
      val matchesSearch = searchQuery.isBlank() ||
        item.name.contains(searchQuery, ignoreCase = true) ||
        item.sku.contains(searchQuery, ignoreCase = true) ||
        item.barcode.contains(searchQuery, ignoreCase = true) ||
        item.brand.contains(searchQuery, ignoreCase = true) ||
        item.category.contains(searchQuery, ignoreCase = true) ||
        item.compatibleVehicles.any { it.contains(searchQuery, ignoreCase = true) }

      val matchesCategory = selectedCategory == null || selectedCategory == "All" || item.category == selectedCategory
      val matchesLowStock = !filterLowStockOnly || item.isLowStock

      matchesSearch && matchesCategory && matchesLowStock
    }
  }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp)
  ) {
    // Top Bar with Prominent Responsive Actions (never clipped off-screen)
    item {
      Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(modifier = Modifier.fillMaxWidth()) {
          Text("Spares & Inventory (${inventory.size})", fontWeight = FontWeight.Bold, fontSize = 16.sp)
          Text("Add, view, edit & delete OEM spares, stock & barcoded parts", fontSize = 12.sp, color = AutomotiveGray)
        }
        if (!isTechnician) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            Button(
              onClick = {
                scannedBarcodeForAdd = ""
                showAddPartDialog = true
              },
              colors = ButtonDefaults.buttonColors(containerColor = NandhiRed, contentColor = Color.White),
              shape = RoundedCornerShape(10.dp),
              modifier = Modifier.weight(1f).testTag("add_erp_part_btn")
            ) {
              Icon(Icons.Default.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Add Spare Part", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, softWrap = false)
            }

            OutlinedButton(
              onClick = { showPhysicalCountDialog = true },
              shape = RoundedCornerShape(10.dp),
              modifier = Modifier.weight(0.9f).testTag("open_physical_stock_count_btn")
            ) {
              Icon(Icons.Default.FactCheck, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(5.dp))
              Text("Stock Count", fontSize = 12.5.sp, maxLines = 1, softWrap = false)
            }
          }
        }
      }
    }

    // Search Box + Barcode Scanner Button
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        OutlinedTextField(
          value = searchQuery,
          onValueChange = onSearchChange,
          placeholder = { Text("Search by name, SKU, barcode, brand...") },
          leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
          trailingIcon = {
            if (searchQuery.isNotBlank()) {
              IconButton(onClick = { onSearchChange("") }) {
                Icon(Icons.Default.Clear, contentDescription = "Clear")
              }
            }
          },
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.weight(1f).testTag("inventory_search_field")
        )

        FilledTonalIconButton(
          onClick = { showBarcodeDialog = true },
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.size(52.dp).testTag("barcode_scanner_btn")
        ) {
          Icon(Icons.Default.QrCodeScanner, contentDescription = "Scan Barcode", tint = NandhiRed)
        }
      }
    }

    // Filter Chips: Category & Low Stock Filter
    item {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        // Low-stock filter chip
        FilterChip(
          selected = filterLowStockOnly,
          onClick = { filterLowStockOnly = !filterLowStockOnly },
          label = {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Text("Low Stock (${lowStockItemsCount})", fontWeight = FontWeight.Bold)
              if (lowStockItemsCount > 0) {
                Spacer(modifier = Modifier.width(4.dp))
                Icon(Icons.Default.Warning, contentDescription = null, tint = NandhiRed, modifier = Modifier.size(14.dp))
              }
            }
          },
          colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = Color(0xFFFEE2E2),
            selectedLabelColor = NandhiRed
          ),
          modifier = Modifier.testTag("filter_low_stock_chip")
        )

        categories.forEach { cat ->
          val isSelected = (selectedCategory == null && cat == "All") || selectedCategory == cat
          FilterChip(
            selected = isSelected,
            onClick = { selectedCategory = if (cat == "All") null else cat },
            label = { Text(cat, fontSize = 11.5.sp) }
          )
        }
      }
    }

    // Inventory Item Cards
    if (filteredList.isEmpty()) {
      item {
        Card(
          shape = RoundedCornerShape(12.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
          ) {
            Icon(Icons.Default.Inventory2, contentDescription = null, tint = AutomotiveGray, modifier = Modifier.size(40.dp))
            Spacer(modifier = Modifier.height(8.dp))
            Text("No spare parts found matching filters.", color = AutomotiveGray, fontSize = 13.5.sp)
            if (!isTechnician) {
              Spacer(modifier = Modifier.height(12.dp))
              Button(
                onClick = {
                  scannedBarcodeForAdd = ""
                  showAddPartDialog = true
                },
                colors = ButtonDefaults.buttonColors(containerColor = NandhiRed, contentColor = Color.White),
                shape = RoundedCornerShape(10.dp)
              ) {
                Icon(Icons.Default.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Add First Spare Part", fontWeight = FontWeight.Bold, color = Color.White)
              }
            }
          }
        }
      }
    } else {
      items(filteredList) { part ->
        Card(
          shape = RoundedCornerShape(14.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("inventory_part_${part.id}")
        ) {
          Column(modifier = Modifier.padding(14.dp)) {
            // Title & Badges
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.Top
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(part.name, fontWeight = FontWeight.Bold, fontSize = 14.5.sp)
                Text(
                  "SKU: ${part.sku}${if (part.brand.isNotBlank()) " • ${part.brand}" else ""} • ${part.category}",
                  fontSize = 11.5.sp,
                  color = AutomotiveGray
                )
                if (part.barcode.isNotBlank()) {
                  Text("Barcode: ${part.barcode}", fontSize = 11.sp, color = StatusBlue)
                }
              }

              // Low-stock indicator badge
              if (part.isLowStock) {
                Surface(
                  shape = RoundedCornerShape(6.dp),
                  color = Color(0xFFFEE2E2),
                  modifier = Modifier.padding(start = 6.dp)
                ) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                  ) {
                    Icon(Icons.Default.Warning, contentDescription = null, tint = NandhiRed, modifier = Modifier.size(12.dp))
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                      "LOW STOCK (${part.stockQuantity} <= ${part.reorderLevel})",
                      fontSize = 10.sp,
                      fontWeight = FontWeight.ExtraBold,
                      color = NandhiRed
                    )
                  }
                }
              }
            }

            // Compatible Vehicles
            if (part.compatibleVehicles.isNotEmpty()) {
              Spacer(modifier = Modifier.height(6.dp))
              Text(
                "Compatible: ${part.compatibleVehicles.joinToString(", ")}",
                fontSize = 11.sp,
                color = AutomotiveGray,
                maxLines = 1
              )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Pricing & Location Row
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween
            ) {
              Column {
                Text("Cost (Buy)", fontSize = 10.5.sp, color = AutomotiveGray)
                Text("₹${part.purchasePrice.toInt()}", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
              }
              Column {
                Text("Selling (MRP)", fontSize = 10.5.sp, color = AutomotiveGray)
                Text("₹${part.sellingPrice}", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = StatusGreen)
              }
              Column {
                Text("GST Rate", fontSize = 10.5.sp, color = AutomotiveGray)
                Text("${part.gstRate.toInt()}%", fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
              }
              Column {
                Text("Profit Margin", fontSize = 10.5.sp, color = AutomotiveGray)
                Text("${part.profitMarginPercent}%", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = StatusBlue)
              }
              Column {
                Text("Location", fontSize = 10.5.sp, color = AutomotiveGray)
                Text(part.shelfLocation.ifBlank { "Bay Storage" }, fontSize = 12.sp, fontWeight = FontWeight.Medium)
              }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Stock Balance & Actions
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Text("Stock: ", fontSize = 12.sp, color = AutomotiveGray)
                  Text(
                    "${part.stockQuantity} ${part.unit}",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 15.sp,
                    color = if (part.isLowStock) NandhiRed else MaterialTheme.colorScheme.onSurface
                  )
                }
                Text("Reorder Threshold: ${part.reorderLevel} ${part.unit}", fontSize = 10.5.sp, color = AutomotiveGray)
              }

              Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                // View Details
                OutlinedButton(
                  onClick = { selectedPartForView = part },
                  contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                  shape = RoundedCornerShape(8.dp),
                  modifier = Modifier.height(32.dp).testTag("view_part_btn_${part.id}")
                ) {
                  Icon(Icons.Default.Visibility, contentDescription = "View Part", tint = StatusBlue, modifier = Modifier.size(14.dp))
                  Spacer(modifier = Modifier.width(3.dp))
                  Text("View", fontSize = 11.sp, color = StatusBlue)
                }
                if (!isTechnician) {
                  // Edit Part
                  OutlinedButton(
                    onClick = { selectedPartForEdit = part },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.height(32.dp).testTag("edit_part_btn_${part.id}")
                  ) {
                    Icon(Icons.Default.Edit, contentDescription = "Edit Part", tint = Color(0xFFD97706), modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(3.dp))
                    Text("Edit", fontSize = 11.sp, color = Color(0xFFD97706))
                  }
                  // Delete Part
                  IconButton(
                    onClick = { selectedPartForDelete = part },
                    modifier = Modifier.size(32.dp).testTag("delete_part_btn_${part.id}")
                  ) {
                    Icon(Icons.Default.DeleteOutline, contentDescription = "Delete Part", tint = NandhiRed, modifier = Modifier.size(18.dp))
                  }
                }
              }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              OutlinedButton(
                onClick = { selectedPartForLedger = part },
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                modifier = Modifier.weight(1f).testTag("stock_ledger_btn_${part.id}")
              ) {
                Icon(Icons.Default.MenuBook, contentDescription = null, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Stock Ledger", fontSize = 11.5.sp, maxLines = 1, softWrap = false)
              }

              if (!isTechnician) {
                Button(
                  onClick = { selectedPartForAdjustment = part },
                  colors = ButtonDefaults.buttonColors(containerColor = NandhiRed),
                  shape = RoundedCornerShape(8.dp),
                  contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                  modifier = Modifier.weight(1f).testTag("stock_adjust_btn_${part.id}")
                ) {
                  Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(14.dp))
                  Spacer(modifier = Modifier.width(4.dp))
                  Text("Adjust Stock", fontSize = 11.5.sp, maxLines = 1, softWrap = false)
                }
              }
            }
          }
        }
      }
    }
  }

  // Dialogs
  if (showBarcodeDialog) {
    BarcodeScanDialog(
      inventory = inventory,
      onDismiss = { showBarcodeDialog = false },
      onBarcodeCaptured = { code ->
        showBarcodeDialog = false
        val found = inventory.find { it.barcode.equals(code, ignoreCase = true) || it.sku.equals(code, ignoreCase = true) }
        if (found != null) {
          onSearchChange(found.name)
          selectedPartForLedger = found
        } else {
          scannedBarcodeForAdd = code
          showAddPartDialog = true
        }
      }
    )
  }

  if (showPhysicalCountDialog) {
    PhysicalStockCountDialog(
      inventory = inventory,
      onDismiss = { showPhysicalCountDialog = false },
      onPostAdjustments = { counts, memo ->
        showPhysicalCountDialog = false
        onPostPhysicalCount(counts, memo)
      }
    )
  }

  if (showAddPartDialog) {
    AddInventoryPartDialog(
      onDismiss = { showAddPartDialog = false },
      onSave = {
        showAddPartDialog = false
        onAddNewPart(it)
      },
      initialBarcode = scannedBarcodeForAdd,
      workshopId = workshopId
    )
  }

  selectedPartForEdit?.let { part ->
    AddInventoryPartDialog(
      onDismiss = { selectedPartForEdit = null },
      onSave = { updated ->
        selectedPartForEdit = null
        onUpdatePart(updated)
      },
      existingPart = part,
      workshopId = workshopId
    )
  }

  selectedPartForView?.let { part ->
    AlertDialog(
      onDismissRequest = { selectedPartForView = null },
      title = { Text(part.name, fontWeight = FontWeight.Bold, fontSize = 16.sp) },
      text = {
        Column(
          modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding(),
          verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          Text("SKU / Part No: ${part.sku}", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
          if (part.barcode.isNotBlank()) Text("Barcode: ${part.barcode}", fontSize = 12.5.sp, color = StatusBlue)
          Text("Brand: ${part.brand.ifBlank { "OEM" }} • Category: ${part.category}", fontSize = 12.5.sp)
          Text("In Stock: ${part.stockQuantity} ${part.unit} (Reorder @ ${part.reorderLevel})", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = if (part.isLowStock) NandhiRed else StatusGreen)
          Text("Buy Price: ₹${part.purchasePrice.toInt()} | Sell MRP: ₹${part.sellingPrice} (Margin ${part.profitMarginPercent}%)", fontSize = 12.5.sp)
          Text("GST Rate: ${part.gstRate.toInt()}% • Warranty: ${part.warrantyMonths} months", fontSize = 12.5.sp)
          Text("Shelf / Location: ${part.shelfLocation.ifBlank { part.location }}", fontSize = 12.5.sp)
          if (part.supplierName.isNotBlank()) Text("Primary Supplier: ${part.supplierName}", fontSize = 12.5.sp)
          if (part.batchOrSerial.isNotBlank()) Text("Batch / Serial: ${part.batchOrSerial}", fontSize = 12.5.sp)
          if (part.compatibleVehicles.isNotEmpty()) {
            Text("Compatible Vehicles: ${part.compatibleVehicles.joinToString(", ")}", fontSize = 12.sp, color = AutomotiveGray)
          }
          Text("Last Restocked: ${part.lastRestockedDate.ifBlank { "N/A" }}", fontSize = 11.5.sp, color = AutomotiveGray)
        }
      },
      confirmButton = {
        Button(
          onClick = {
            selectedPartForView = null
            selectedPartForEdit = part
          },
          colors = ButtonDefaults.buttonColors(containerColor = NandhiRed)
        ) { Text("Edit Part") }
      },
      dismissButton = {
        TextButton(onClick = { selectedPartForView = null }) { Text("Close") }
      }
    )
  }

  selectedPartForDelete?.let { part ->
    AlertDialog(
      onDismissRequest = { selectedPartForDelete = null },
      title = { Text("Delete Spare Part?", fontWeight = FontWeight.Bold) },
      text = {
        Text("Are you sure you want to remove '${part.name}' (SKU: ${part.sku}) from inventory? This cannot be undone.")
      },
      confirmButton = {
        Button(
          onClick = {
            onDeletePart(part.id)
            selectedPartForDelete = null
          },
          colors = ButtonDefaults.buttonColors(containerColor = NandhiRed)
        ) { Text("Delete") }
      },
      dismissButton = {
        TextButton(onClick = { selectedPartForDelete = null }) { Text("Cancel") }
      }
    )
  }

  selectedPartForLedger?.let { part ->
    StockLedgerDialog(
      part = part,
      movements = stockMovements,
      onDismiss = { selectedPartForLedger = null },
      onAdjustStockClick = {
        selectedPartForAdjustment = part
        selectedPartForLedger = null
      }
    )
  }

  selectedPartForAdjustment?.let { part ->
    StockAdjustmentDialog(
      part = part,
      onDismiss = { selectedPartForAdjustment = null },
      onSaveAdjustment = { delta, reason, who ->
        selectedPartForAdjustment = null
        onRecordAdjustment(part.id, delta, reason, who)
      }
    )
  }
}
