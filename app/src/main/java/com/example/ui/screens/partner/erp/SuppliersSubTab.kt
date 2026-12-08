package com.example.ui.screens.partner.erp

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.*
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.*

// Suppliers directory, purchase orders, goods receipts, and supplier payments.
@Composable
fun SuppliersSubTab(
  workshopId: String = "ws_1",
  suppliers: List<Supplier>,
  purchaseOrders: List<PurchaseOrder>,
  goodsReceipts: List<GoodsReceipt>,
  supplierPayments: List<SupplierPayment>,
  inventory: List<SparePartInventoryItem>,
  onAddSupplier: (Supplier) -> Unit,
  onUpdateSupplier: (Supplier) -> Unit = {},
  onDeleteSupplier: (String) -> Unit = {},
  onCreatePurchaseOrder: (PurchaseOrder) -> Unit,
  onUpdatePurchaseOrder: (PurchaseOrder) -> Unit = {},
  onDeletePurchaseOrder: (String) -> Unit = {},
  onRecordGoodsReceipt: (GoodsReceipt, invoiceNumber: String, invoiceAmount: Int) -> Unit,
  onRecordSupplierPayment: (SupplierPayment) -> Unit,
  onRecordPurchaseReturn: (supplierId: String, partId: String, returnQty: Int, reason: String) -> Unit,
  onRecordSupplierBill: (supplierId: String, invoiceNumber: String, amount: Int, notes: String) -> Unit
) {
  var selectedSection by remember { mutableStateOf(0) } // 0: Suppliers, 1: Purchase Orders, 2: Goods Receipts (GRN), 3: Payments

  // Dialog States
  var showAddSupplierDialog by remember { mutableStateOf(false) }
  var selectedSupplierForView by remember { mutableStateOf<Supplier?>(null) }
  var selectedSupplierForEdit by remember { mutableStateOf<Supplier?>(null) }
  var selectedSupplierForDelete by remember { mutableStateOf<Supplier?>(null) }
  var selectedPoForView by remember { mutableStateOf<PurchaseOrder?>(null) }
  var selectedPoForEdit by remember { mutableStateOf<PurchaseOrder?>(null) }
  var selectedPoForDelete by remember { mutableStateOf<PurchaseOrder?>(null) }
  var showCreatePoDialog by remember { mutableStateOf(false) }
  var selectedPoForGrn by remember { mutableStateOf<PurchaseOrder?>(null) }
  var selectedSupplierForPayment by remember { mutableStateOf<Supplier?>(null) }
  var selectedSupplierForReturn by remember { mutableStateOf<Supplier?>(null) }
  var selectedSupplierForBill by remember { mutableStateOf<Supplier?>(null) }
  var preselectedSupplierIdForPo by remember { mutableStateOf<String?>(null) }

  val totalOutstandingPayable = remember(suppliers) {
    suppliers.sumOf { it.balancePayable }
  }

  Column(modifier = Modifier.fillMaxSize()) {
    // KPI summary banner
    Surface(
      color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
      modifier = Modifier.fillMaxWidth()
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Column {
          Text("Total Supplier Payables", fontSize = 11.5.sp, color = AutomotiveGray)
          Text("₹$totalOutstandingPayable", fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, color = NandhiRed)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Button(
            onClick = {
              preselectedSupplierIdForPo = null
              showCreatePoDialog = true
            },
            colors = ButtonDefaults.buttonColors(containerColor = NandhiRed),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.testTag("create_po_btn")
          ) {
            Icon(Icons.Default.AddShoppingCart, contentDescription = null, modifier = Modifier.size(15.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Create PO", fontSize = 11.5.sp)
          }

          OutlinedButton(
            onClick = { showAddSupplierDialog = true },
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.testTag("add_supplier_btn")
          ) {
            Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(15.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Add Supplier", fontSize = 11.5.sp)
          }
        }
      }
    }

    // Sub-segment Tabs
    TabRow(
      selectedTabIndex = selectedSection,
      containerColor = MaterialTheme.colorScheme.surface,
      contentColor = NandhiRed
    ) {
      Tab(
        selected = selectedSection == 0,
        onClick = { selectedSection = 0 },
        text = { Text("Suppliers (${suppliers.size})", fontWeight = FontWeight.Bold, fontSize = 12.sp) }
      )
      Tab(
        selected = selectedSection == 1,
        onClick = { selectedSection = 1 },
        text = { Text("Orders (${purchaseOrders.size})", fontWeight = FontWeight.Bold, fontSize = 12.sp) }
      )
      Tab(
        selected = selectedSection == 2,
        onClick = { selectedSection = 2 },
        text = { Text("GRN (${goodsReceipts.size})", fontWeight = FontWeight.Bold, fontSize = 12.sp) }
      )
      Tab(
        selected = selectedSection == 3,
        onClick = { selectedSection = 3 },
        text = { Text("Payments (${supplierPayments.size})", fontWeight = FontWeight.Bold, fontSize = 12.sp) }
      )
    }

    // Section Content
    when (selectedSection) {
      0 -> {
        // Suppliers directory
        LazyColumn(
          modifier = Modifier.fillMaxSize(),
          contentPadding = PaddingValues(16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
          items(suppliers) { sup ->
            Card(
              shape = RoundedCornerShape(14.dp),
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
              elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
              modifier = Modifier.fillMaxWidth().testTag("supplier_card_${sup.id}")
            ) {
              Column(modifier = Modifier.padding(14.dp)) {
                // Name & Balance
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.Top
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(sup.name, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text("GSTIN: ${sup.gstin.ifBlank { "Not Registered" }}", fontSize = 11.5.sp, color = AutomotiveGray)
                    Text("${sup.phone} • ${sup.email}", fontSize = 11.5.sp, color = AutomotiveGray)
                  }
                  Column(horizontalAlignment = Alignment.End) {
                    Text("Balance Payable", fontSize = 10.5.sp, color = AutomotiveGray)
                    Text(
                      "₹${sup.balancePayable}",
                      fontSize = 16.sp,
                      fontWeight = FontWeight.ExtraBold,
                      color = if (sup.balancePayable > 0) NandhiRed else StatusGreen
                    )
                    Text("Terms: Net ${sup.paymentTermsDays}d", fontSize = 10.5.sp, color = AutomotiveGray)
                  }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Address & Products
                if (sup.address.isNotBlank()) {
                  Text("Address: ${sup.address}, ${sup.city}", fontSize = 11.5.sp, color = AutomotiveGray)
                }

                if (sup.products.isNotEmpty()) {
                  Spacer(modifier = Modifier.height(4.dp))
                  Text(
                    "Products: ${sup.products.joinToString(", ")}",
                    fontSize = 11.5.sp,
                    color = StatusBlue,
                    fontWeight = FontWeight.Medium
                  )
                }

                Spacer(modifier = Modifier.height(8.dp))

                // View / Edit / Delete icons row
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.End,
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  IconButton(
                    onClick = { selectedSupplierForView = sup },
                    modifier = Modifier.size(34.dp).testTag("view_supplier_btn_${sup.id}")
                  ) {
                    Icon(Icons.Default.Visibility, contentDescription = "View Supplier", tint = StatusBlue, modifier = Modifier.size(18.dp))
                  }
                  IconButton(
                    onClick = { selectedSupplierForEdit = sup },
                    modifier = Modifier.size(34.dp).testTag("edit_supplier_btn_${sup.id}")
                  ) {
                    Icon(Icons.Default.Edit, contentDescription = "Edit Supplier", tint = Color(0xFFD97706), modifier = Modifier.size(18.dp))
                  }
                  IconButton(
                    onClick = { selectedSupplierForDelete = sup },
                    modifier = Modifier.size(34.dp).testTag("delete_supplier_btn_${sup.id}")
                  ) {
                    Icon(Icons.Default.DeleteOutline, contentDescription = "Delete Supplier", tint = NandhiRed, modifier = Modifier.size(18.dp))
                  }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Actions: Create PO | Record Bill | Pay Supplier | Return Parts
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                  OutlinedButton(
                    onClick = {
                      preselectedSupplierIdForPo = sup.id
                      showCreatePoDialog = true
                    },
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                    modifier = Modifier.weight(1f)
                  ) {
                    Icon(Icons.Default.AddShoppingCart, contentDescription = null, modifier = Modifier.size(13.dp))
                    Spacer(modifier = Modifier.width(3.dp))
                    Text("New PO", fontSize = 11.sp, maxLines = 1, softWrap = false)
                  }

                  OutlinedButton(
                    onClick = { selectedSupplierForBill = sup },
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                    modifier = Modifier.weight(1f)
                  ) {
                    Icon(Icons.Default.Receipt, contentDescription = null, modifier = Modifier.size(13.dp))
                    Spacer(modifier = Modifier.width(3.dp))
                    Text("Add Bill", fontSize = 11.sp, maxLines = 1, softWrap = false)
                  }

                  Button(
                    onClick = { selectedSupplierForPayment = sup },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusGreen),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                    modifier = Modifier.weight(1f).testTag("pay_supplier_btn_${sup.id}")
                  ) {
                    Icon(Icons.Default.Payment, contentDescription = null, modifier = Modifier.size(13.dp))
                    Spacer(modifier = Modifier.width(3.dp))
                    Text("Pay Due", fontSize = 11.sp, maxLines = 1, softWrap = false)
                  }

                  OutlinedButton(
                    onClick = { selectedSupplierForReturn = sup },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = NandhiRed),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                    modifier = Modifier.weight(1f)
                  ) {
                    Icon(Icons.Default.AssignmentReturn, contentDescription = null, modifier = Modifier.size(13.dp))
                    Spacer(modifier = Modifier.width(3.dp))
                    Text("Return", fontSize = 11.sp, maxLines = 1, softWrap = false)
                  }
                }
              }
            }
          }
        }
      }

      1 -> {
        // Purchase orders
        LazyColumn(
          modifier = Modifier.fillMaxSize(),
          contentPadding = PaddingValues(16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
          items(purchaseOrders) { po ->
            Card(
              shape = RoundedCornerShape(14.dp),
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
              elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
              modifier = Modifier.fillMaxWidth().testTag("po_card_${po.id}")
            ) {
              Column(modifier = Modifier.padding(14.dp)) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  Column {
                    Text(po.poNumber, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                    Text("Supplier: ${po.supplierName}", fontSize = 12.sp, color = AutomotiveGray)
                    Text("Ordered: ${po.orderedAt}", fontSize = 11.sp, color = AutomotiveGray)
                  }

                  Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = when (po.status) {
                      PurchaseOrderStatus.RECEIVED -> StatusGreenBg
                      PurchaseOrderStatus.PARTIALLY_RECEIVED -> Color(0xFFFEF3C7)
                      PurchaseOrderStatus.ORDERED -> StatusBlueBg
                      PurchaseOrderStatus.DRAFT -> Color(0xFFF3F4F6)
                      PurchaseOrderStatus.CANCELLED -> Color(0xFFFEE2E2)
                    }
                  ) {
                    Text(
                      text = po.status.displayName,
                      fontSize = 11.sp,
                      fontWeight = FontWeight.Bold,
                      color = when (po.status) {
                        PurchaseOrderStatus.RECEIVED -> StatusGreen
                        PurchaseOrderStatus.PARTIALLY_RECEIVED -> Color(0xFFB45309)
                        PurchaseOrderStatus.ORDERED -> StatusBlue
                        PurchaseOrderStatus.DRAFT -> AutomotiveGray
                        PurchaseOrderStatus.CANCELLED -> NandhiRed
                      },
                      modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                  }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Line items preview
                Column(
                  modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                    .padding(8.dp)
                ) {
                  po.items.forEach { item ->
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                      Text(item.partName, fontSize = 11.5.sp, modifier = Modifier.weight(1f))
                      Text(
                        "${item.receivedQuantity}/${item.orderQuantity} rec'd @ ₹${item.unitCost}",
                        fontSize = 11.5.sp,
                        color = AutomotiveGray
                      )
                    }
                  }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  Column {
                    Text("Total: ₹${po.totalAmount}", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                      IconButton(
                        onClick = { selectedPoForView = po },
                        modifier = Modifier.size(34.dp).testTag("view_po_btn_${po.id}")
                      ) {
                        Icon(Icons.Default.Visibility, contentDescription = "View PO", tint = StatusBlue, modifier = Modifier.size(18.dp))
                      }
                      IconButton(
                        onClick = { selectedPoForEdit = po },
                        modifier = Modifier.size(34.dp).testTag("edit_po_btn_${po.id}")
                      ) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit PO", tint = Color(0xFFD97706), modifier = Modifier.size(18.dp))
                      }
                      IconButton(
                        onClick = { selectedPoForDelete = po },
                        modifier = Modifier.size(34.dp).testTag("delete_po_btn_${po.id}")
                      ) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = "Delete PO", tint = NandhiRed, modifier = Modifier.size(18.dp))
                      }
                    }
                  }

                  // GRN action if not fully received
                  if (po.status == PurchaseOrderStatus.ORDERED || po.status == PurchaseOrderStatus.PARTIALLY_RECEIVED) {
                    Button(
                      onClick = { selectedPoForGrn = po },
                      colors = ButtonDefaults.buttonColors(containerColor = NandhiRed),
                      shape = RoundedCornerShape(8.dp),
                      modifier = Modifier.testTag("receive_grn_btn_${po.id}")
                    ) {
                      Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(15.dp))
                      Spacer(modifier = Modifier.width(4.dp))
                      Text("Receive GRN", fontSize = 11.5.sp, maxLines = 1, softWrap = false)
                    }
                  }
                }
              }
            }
          }
        }
      }

      2 -> {
        // Goods receipts (GRN) history
        LazyColumn(
          modifier = Modifier.fillMaxSize(),
          contentPadding = PaddingValues(16.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          items(goodsReceipts) { grn ->
            Card(
              shape = RoundedCornerShape(12.dp),
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
              modifier = Modifier.fillMaxWidth()
            ) {
              Column(modifier = Modifier.padding(12.dp)) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween
                ) {
                  Text(grn.grnNumber, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                  Text(grn.receivedAt, fontSize = 11.sp, color = AutomotiveGray)
                }
                Text("PO: ${grn.purchaseOrderId} • By: ${grn.receivedBy}", fontSize = 11.5.sp, color = AutomotiveGray)
                if (grn.invoiceNumber.isNotBlank()) {
                  Text("Supplier Bill: ${grn.invoiceNumber} (₹${grn.invoiceAmount})", fontSize = 12.sp, color = StatusBlue)
                }

                Spacer(modifier = Modifier.height(6.dp))
                grn.itemsReceived.forEach { item ->
                  Text("• ${item.partName}: +${item.receivedQuantity} received", fontSize = 11.5.sp)
                }
              }
            }
          }
        }
      }

      3 -> {
        // Supplier payments history
        LazyColumn(
          modifier = Modifier.fillMaxSize(),
          contentPadding = PaddingValues(16.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          items(supplierPayments) { sp ->
            val supplierName = suppliers.find { it.id == sp.supplierId }?.name ?: "Supplier"
            Card(
              shape = RoundedCornerShape(12.dp),
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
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
                  Text(supplierName, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                  Text("${sp.method.displayName} • Ref: ${sp.reference.ifBlank { "N/A" }}", fontSize = 11.5.sp, color = AutomotiveGray)
                  Text("${sp.paidAt} (${sp.paidBy})", fontSize = 11.sp, color = AutomotiveGray)
                }
                Text("₹${sp.amount}", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = StatusGreen)
              }
            }
          }
        }
      }
    }
  }

  // Dialogs

  // 1. Add / Edit Supplier Dialog
  if (showAddSupplierDialog) {
    AddSupplierDialog(
      workshopId = workshopId,
      onDismiss = { showAddSupplierDialog = false },
      onSave = {
        showAddSupplierDialog = false
        onAddSupplier(it)
      }
    )
  }

  selectedSupplierForEdit?.let { sup ->
    AddSupplierDialog(
      workshopId = workshopId,
      existingSupplier = sup,
      onDismiss = { selectedSupplierForEdit = null },
      onSave = { updated ->
        selectedSupplierForEdit = null
        onUpdateSupplier(updated)
      }
    )
  }

  selectedSupplierForView?.let { sup ->
    AlertDialog(
      onDismissRequest = { selectedSupplierForView = null },
      title = { Text(sup.name, fontWeight = FontWeight.Bold, fontSize = 16.sp) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text("Phone: ${sup.phone}", fontSize = 13.sp)
          if (sup.email.isNotBlank()) Text("Email: ${sup.email}", fontSize = 12.5.sp)
          Text("GSTIN: ${sup.gstin.ifBlank { "Unregistered" }}", fontSize = 12.5.sp)
          Text("Address: ${sup.address.ifBlank { "N/A" }}, ${sup.city}", fontSize = 12.5.sp)
          Text("Payment Terms: Net ${sup.paymentTermsDays} Days", fontSize = 12.5.sp)
          Text("Balance Payable: ₹${sup.balancePayable}", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (sup.balancePayable > 0) NandhiRed else StatusGreen)
          if (sup.products.isNotEmpty()) Text("Products: ${sup.products.joinToString(", ")}", fontSize = 12.sp, color = StatusBlue)
        }
      },
      confirmButton = {
        Button(
          onClick = {
            selectedSupplierForView = null
            selectedSupplierForEdit = sup
          },
          colors = ButtonDefaults.buttonColors(containerColor = NandhiRed)
        ) { Text("Edit") }
      },
      dismissButton = {
        TextButton(onClick = { selectedSupplierForView = null }) { Text("Close") }
      }
    )
  }

  selectedSupplierForDelete?.let { sup ->
    AlertDialog(
      onDismissRequest = { selectedSupplierForDelete = null },
      title = { Text("Delete Supplier?", fontWeight = FontWeight.Bold) },
      text = { Text("Are you sure you want to remove '${sup.name}' from workshop suppliers?") },
      confirmButton = {
        Button(
          onClick = {
            onDeleteSupplier(sup.id)
            selectedSupplierForDelete = null
          },
          colors = ButtonDefaults.buttonColors(containerColor = NandhiRed)
        ) { Text("Delete") }
      },
      dismissButton = {
        TextButton(onClick = { selectedSupplierForDelete = null }) { Text("Cancel") }
      }
    )
  }

  selectedPoForView?.let { po ->
    AlertDialog(
      onDismissRequest = { selectedPoForView = null },
      title = { Text("PO ${po.poNumber}", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text("Supplier: ${po.supplierName}", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
          Text("Status: ${po.status.displayName}", fontSize = 12.5.sp, color = StatusBlue, fontWeight = FontWeight.Bold)
          Text("Ordered: ${po.orderedAt} • Expected: ${po.expectedDeliveryAt}", fontSize = 12.sp, color = AutomotiveGray)
          HorizontalDivider()
          po.items.forEach { item ->
            Text("• ${item.partName}: ${item.receivedQuantity}/${item.orderQuantity} @ ₹${item.unitCost} = ₹${item.totalPrice}", fontSize = 12.sp)
          }
          HorizontalDivider()
          Text("Subtotal: ₹${po.subtotal} • Tax: ₹${po.taxAmount}", fontSize = 12.sp)
          Text("Total Amount: ₹${po.totalAmount}", fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, color = NandhiRed)
          if (po.notes.isNotBlank()) Text("Notes: ${po.notes}", fontSize = 12.sp, color = AutomotiveGray)
        }
      },
      confirmButton = {
        Button(
          onClick = {
            selectedPoForView = null
            selectedPoForEdit = po
          },
          colors = ButtonDefaults.buttonColors(containerColor = NandhiRed)
        ) { Text("Edit PO") }
      },
      dismissButton = {
        TextButton(onClick = { selectedPoForView = null }) { Text("Close") }
      }
    )
  }

  selectedPoForEdit?.let { po ->
    var status by remember(po) { mutableStateOf(po.status) }
    var expected by remember(po) { mutableStateOf(po.expectedDeliveryAt) }
    var notes by remember(po) { mutableStateOf(po.notes) }
    Dialog(onDismissRequest = { selectedPoForEdit = null }) {
      Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text("Edit Purchase Order ${po.poNumber}", fontWeight = FontWeight.Bold, fontSize = 16.sp)
          Text("Order Status:", fontSize = 12.sp, color = AutomotiveGray)
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(PurchaseOrderStatus.DRAFT, PurchaseOrderStatus.ORDERED, PurchaseOrderStatus.CANCELLED).forEach { st ->
              FilterChip(
                selected = status == st,
                onClick = { status = st },
                label = { Text(st.displayName, fontSize = 11.sp) }
              )
            }
          }
          OutlinedTextField(
            value = expected,
            onValueChange = { expected = it },
            label = { Text("Expected Delivery") },
            modifier = Modifier.fillMaxWidth()
          )
          OutlinedTextField(
            value = notes,
            onValueChange = { notes = it },
            label = { Text("Order Notes") },
            modifier = Modifier.fillMaxWidth()
          )
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = { selectedPoForEdit = null }) { Text("Cancel") }
            Spacer(modifier = Modifier.width(8.dp))
            Button(
              onClick = {
                onUpdatePurchaseOrder(po.copy(status = status, expectedDeliveryAt = expected.trim(), notes = notes.trim()))
                selectedPoForEdit = null
              },
              colors = ButtonDefaults.buttonColors(containerColor = NandhiRed)
            ) { Text("Update PO") }
          }
        }
      }
    }
  }

  selectedPoForDelete?.let { po ->
    AlertDialog(
      onDismissRequest = { selectedPoForDelete = null },
      title = { Text("Delete Purchase Order?", fontWeight = FontWeight.Bold) },
      text = { Text("Delete ${po.poNumber} for ${po.supplierName} (₹${po.totalAmount})?") },
      confirmButton = {
        Button(
          onClick = {
            onDeletePurchaseOrder(po.id)
            selectedPoForDelete = null
          },
          colors = ButtonDefaults.buttonColors(containerColor = NandhiRed)
        ) { Text("Delete") }
      },
      dismissButton = {
        TextButton(onClick = { selectedPoForDelete = null }) { Text("Cancel") }
      }
    )
  }

  // 2. Create Purchase Order Dialog
  if (showCreatePoDialog) {
    CreatePurchaseOrderDialog(
      workshopId = workshopId,
      suppliers = suppliers,
      inventory = inventory,
      initialSupplierId = preselectedSupplierIdForPo,
      onDismiss = { showCreatePoDialog = false },
      onSave = {
        showCreatePoDialog = false
        onCreatePurchaseOrder(it)
      }
    )
  }

  // 3. Receive Goods (GRN) Dialog
  selectedPoForGrn?.let { po ->
    GoodsReceiptDialog(
      purchaseOrder = po,
      onDismiss = { selectedPoForGrn = null },
      onConfirmReceipt = { grn, invNum, invAmt ->
        selectedPoForGrn = null
        onRecordGoodsReceipt(grn, invNum, invAmt)
      }
    )
  }

  // 4. Pay Supplier Dialog
  selectedSupplierForPayment?.let { sup ->
    SupplierPaymentDialog(
      supplier = sup,
      onDismiss = { selectedSupplierForPayment = null },
      onConfirmPayment = { sp ->
        selectedSupplierForPayment = null
        onRecordSupplierPayment(sp)
      }
    )
  }

  // 5. Purchase Return Dialog
  selectedSupplierForReturn?.let { sup ->
    PurchaseReturnDialog(
      supplier = sup,
      inventory = inventory,
      onDismiss = { selectedSupplierForReturn = null },
      onConfirmReturn = { partId, qty, reason ->
        selectedSupplierForReturn = null
        onRecordPurchaseReturn(sup.id, partId, qty, reason)
      }
    )
  }

  // 6. Record Supplier Bill Dialog
  selectedSupplierForBill?.let { sup ->
    RecordSupplierBillDialog(
      supplier = sup,
      onDismiss = { selectedSupplierForBill = null },
      onConfirmBill = { invNum, amt, notes ->
        selectedSupplierForBill = null
        onRecordSupplierBill(sup.id, invNum, amt, notes)
      }
    )
  }
}

// Modal dialogs

@Composable
private fun AddSupplierDialog(
  workshopId: String,
  existingSupplier: Supplier? = null,
  onDismiss: () -> Unit,
  onSave: (Supplier) -> Unit
) {
  var name by remember(existingSupplier) { mutableStateOf(existingSupplier?.name ?: "") }
  var phone by remember(existingSupplier) { mutableStateOf(existingSupplier?.phone ?: "") }
  var email by remember(existingSupplier) { mutableStateOf(existingSupplier?.email ?: "") }
  var gstin by remember(existingSupplier) { mutableStateOf(existingSupplier?.gstin ?: "") }
  var address by remember(existingSupplier) { mutableStateOf(existingSupplier?.address ?: "") }
  var city by remember(existingSupplier) { mutableStateOf(existingSupplier?.city ?: "Coimbatore") }
  var termsDaysStr by remember(existingSupplier) { mutableStateOf(existingSupplier?.paymentTermsDays?.toString() ?: "30") }
  var productsStr by remember(existingSupplier) { mutableStateOf(existingSupplier?.products?.joinToString(", ") ?: "Engine Oils, Filters, Brake Pads") }
  var initialBalanceStr by remember(existingSupplier) { mutableStateOf(existingSupplier?.balancePayable?.toString() ?: "0") }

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
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Text(
          if (existingSupplier != null) "Edit Parts Supplier" else "Add New Parts Supplier",
          fontWeight = FontWeight.Bold,
          fontSize = 16.sp
        )

        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Supplier Company Name *") }, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Phone Number *") }, modifier = Modifier.weight(1f))
          OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Email Address") }, modifier = Modifier.weight(1f))
        }
        OutlinedTextField(value = gstin, onValueChange = { gstin = it }, label = { Text("GSTIN Tax ID") }, placeholder = { Text("33AAAAA0000A1Z5") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("Street Address") }, modifier = Modifier.fillMaxWidth())

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(value = city, onValueChange = { city = it }, label = { Text("City") }, modifier = Modifier.weight(1f))
          OutlinedTextField(value = termsDaysStr, onValueChange = { termsDaysStr = it }, label = { Text("Payment Terms (Days)") }, modifier = Modifier.weight(1f))
        }

        OutlinedTextField(
          value = productsStr,
          onValueChange = { productsStr = it },
          label = { Text("Supplied Products (Comma Separated)") },
          modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
          value = initialBalanceStr,
          onValueChange = { initialBalanceStr = it },
          label = { Text("Outstanding Balance (₹)") },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          modifier = Modifier.fillMaxWidth()
        )

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
          TextButton(onClick = onDismiss) { Text("Cancel") }
          Spacer(modifier = Modifier.width(8.dp))
          Button(
            onClick = {
              if (name.isNotBlank() && phone.isNotBlank()) {
                val prodList = productsStr.split(",").map { it.trim() }.filter { it.isNotBlank() }
                val sup = Supplier(
                  id = existingSupplier?.id ?: "sup_${System.currentTimeMillis()}",
                  workshopId = existingSupplier?.workshopId?.ifBlank { workshopId } ?: workshopId,
                  name = name.trim(),
                  phone = phone.trim(),
                  email = email.trim(),
                  gstin = gstin.trim(),
                  address = address.trim(),
                  city = city.trim(),
                  paymentTermsDays = termsDaysStr.toIntOrNull() ?: 30,
                  balancePayable = initialBalanceStr.toIntOrNull() ?: 0,
                  products = prodList
                )
                onSave(sup)
              }
            },
            enabled = name.isNotBlank() && phone.isNotBlank(),
            colors = ButtonDefaults.buttonColors(containerColor = NandhiRed)
          ) {
            Text(if (existingSupplier != null) "Update Supplier" else "Save Supplier")
          }
        }
      }
    }
  }
}

@Composable
private fun CreatePurchaseOrderDialog(
  workshopId: String,
  suppliers: List<Supplier>,
  inventory: List<SparePartInventoryItem>,
  initialSupplierId: String?,
  onDismiss: () -> Unit,
  onSave: (PurchaseOrder) -> Unit
) {
  var selectedSupplierId by remember { mutableStateOf(initialSupplierId ?: suppliers.firstOrNull()?.id ?: "") }
  var expectedDays by remember { mutableStateOf("3") }
  var notes by remember { mutableStateOf("Standard shop replenishment") }

  // Line items state
  val orderItems = remember { mutableStateListOf<PurchaseOrderItem>() }

  // Add item selector
  var selectedPartId by remember { mutableStateOf(inventory.firstOrNull()?.id ?: "") }
  var orderQtyStr by remember { mutableStateOf("10") }
  var unitCostStr by remember { mutableStateOf(inventory.firstOrNull()?.purchasePrice?.toInt()?.toString() ?: "500") }

  val subtotal = orderItems.sumOf { it.totalPrice }
  val tax = (subtotal * 0.18).toInt()
  val total = subtotal + tax

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false)
  ) {
    Card(
      shape = RoundedCornerShape(18.dp),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
      modifier = Modifier.fillMaxWidth(0.95f).fillMaxHeight(0.9f).imePadding()
    ) {
      Column(modifier = Modifier.fillMaxSize().padding(20.dp)) {
        Text("Create Purchase Order (PO)", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        Spacer(modifier = Modifier.height(10.dp))

        // Supplier Picker
        Text("Select Supplier:", fontSize = 11.5.sp, color = AutomotiveGray)
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          suppliers.take(3).forEach { sup ->
            FilterChip(
              selected = selectedSupplierId == sup.id,
              onClick = { selectedSupplierId = sup.id },
              label = { Text(sup.name.take(18) + "...", fontSize = 11.sp) }
            )
          }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Add Item Row
        Card(
          shape = RoundedCornerShape(10.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Add Part to Order:", fontSize = 12.sp, fontWeight = FontWeight.Bold)

            // Quick part picker chips
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              inventory.take(3).forEach { p ->
                FilterChip(
                  selected = selectedPartId == p.id,
                  onClick = {
                    selectedPartId = p.id
                    unitCostStr = p.purchasePrice.toInt().toString()
                  },
                  label = { Text(p.name.take(14) + "...", fontSize = 10.5.sp) }
                )
              }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
              OutlinedTextField(
                value = orderQtyStr,
                onValueChange = { orderQtyStr = it },
                label = { Text("Qty") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f)
              )
              OutlinedTextField(
                value = unitCostStr,
                onValueChange = { unitCostStr = it },
                label = { Text("Cost (₹)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f)
              )
              Button(
                onClick = {
                  val part = inventory.find { it.id == selectedPartId }
                  val qty = orderQtyStr.toIntOrNull() ?: 1
                  val cost = unitCostStr.toIntOrNull() ?: 500
                  if (part != null && qty > 0) {
                    orderItems.add(
                      PurchaseOrderItem(
                        partId = part.id,
                        partName = part.name,
                        orderQuantity = qty,
                        unitCost = cost
                      )
                    )
                  }
                },
                colors = ButtonDefaults.buttonColors(containerColor = StatusBlue)
              ) {
                Text("+ Add Item", fontSize = 11.5.sp)
              }
            }
          }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Order Items Table
        Text("Order Line Items (${orderItems.size}):", fontSize = 12.sp, fontWeight = FontWeight.Bold)
        LazyColumn(
          modifier = Modifier.weight(1f).fillMaxWidth(),
          verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          items(orderItems) { item ->
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
              horizontalArrangement = Arrangement.SpaceBetween
            ) {
              Text("${item.partName} x${item.orderQuantity}", fontSize = 12.sp, modifier = Modifier.weight(1f))
              Text("₹${item.totalPrice}", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
          }
        }

        // Summary
        Surface(shape = RoundedCornerShape(8.dp), color = StatusBlueBg, modifier = Modifier.fillMaxWidth()) {
          Row(
            modifier = Modifier.padding(10.dp).fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            Text("Total Amount (incl. 18% GST):", fontSize = 12.sp, color = StatusBlue)
            Text("₹$total", fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = StatusBlue)
          }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
          TextButton(onClick = onDismiss) { Text("Cancel") }
          Spacer(modifier = Modifier.width(8.dp))
          Button(
            onClick = {
              val supplier = suppliers.find { it.id == selectedSupplierId } ?: return@Button
              val poNumber = "PO-${SimpleDateFormat("yyyyMMdd", Locale.getDefault()).format(Date())}-${(100..999).random()}"
              val po = PurchaseOrder(
                id = "po_${System.currentTimeMillis()}",
                poNumber = poNumber,
                workshopId = workshopId,
                supplierId = supplier.id,
                supplierName = supplier.name,
                items = orderItems.toList(),
                subtotal = subtotal,
                taxAmount = tax,
                totalAmount = total,
                status = PurchaseOrderStatus.ORDERED, // Order placed with supplier
                orderedAt = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date()),
                expectedDeliveryAt = "In $expectedDays days",
                createdBy = "Store Manager",
                notes = notes
              )
              onSave(po)
            },
            enabled = orderItems.isNotEmpty(),
            colors = ButtonDefaults.buttonColors(containerColor = NandhiRed)
          ) {
            Text("Submit & Place PO")
          }
        }
      }
    }
  }
}

// Goods receipt (GRN) dialog: supports partial receipts and updates stock and supplier balance.
@Composable
private fun GoodsReceiptDialog(
  purchaseOrder: PurchaseOrder,
  onDismiss: () -> Unit,
  onConfirmReceipt: (GoodsReceipt, String, Int) -> Unit
) {
  // Store received qty per item for this GRN
  val receiptQtyMap = remember {
    mutableStateMapOf<String, String>().apply {
      purchaseOrder.items.forEach { item ->
        val remaining = (item.orderQuantity - item.receivedQuantity).coerceAtLeast(0)
        put(item.partId, remaining.toString())
      }
    }
  }

  var invoiceNumber by remember { mutableStateOf("INV-${System.currentTimeMillis().toString().takeLast(6)}") }
  var invoiceAmountStr by remember {
    val estimatedSum = purchaseOrder.items.sumOf {
      val remaining = (it.orderQuantity - it.receivedQuantity).coerceAtLeast(0)
      remaining * it.unitCost
    }
    mutableStateOf(estimatedSum.toString())
  }
  var receivedBy by remember { mutableStateOf("Store Keeper") }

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
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Column {
            Text("Goods Receipt Note (GRN)", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text("PO: ${purchaseOrder.poNumber} • ${purchaseOrder.supplierName}", fontSize = 11.5.sp, color = AutomotiveGray)
          }
          IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, contentDescription = "Close") }
        }

        Surface(
          shape = RoundedCornerShape(8.dp),
          color = StatusGreenBg,
          modifier = Modifier.fillMaxWidth()
        ) {
          Text(
            "📦 Stock quantities increase ONLY when goods are received here.",
            fontSize = 11.5.sp,
            color = StatusGreen,
            modifier = Modifier.padding(8.dp)
          )
        }

        // Line items to receive
        Text("Verify Items Delivered (Partial Allowed):", fontSize = 12.sp, fontWeight = FontWeight.Bold)
        purchaseOrder.items.forEach { item ->
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Column(modifier = Modifier.weight(1.5f)) {
              Text(item.partName, fontSize = 12.sp, fontWeight = FontWeight.Medium)
              Text("Ordered: ${item.orderQuantity} | Prev Received: ${item.receivedQuantity}", fontSize = 10.5.sp, color = AutomotiveGray)
            }
            OutlinedTextField(
              value = receiptQtyMap[item.partId] ?: "0",
              onValueChange = { receiptQtyMap[item.partId] = it.filter { ch -> ch.isDigit() } },
              label = { Text("Rec'd Qty") },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
              modifier = Modifier.width(90.dp)
            )
          }
        }

        Spacer(modifier = Modifier.height(4.dp))

        // Supplier Bill Fields
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = invoiceNumber,
            onValueChange = { invoiceNumber = it },
            label = { Text("Supplier Bill No. *") },
            modifier = Modifier.weight(1.2f)
          )
          OutlinedTextField(
            value = invoiceAmountStr,
            onValueChange = { invoiceAmountStr = it },
            label = { Text("Bill Amount (₹)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(1f)
          )
        }

        OutlinedTextField(
          value = receivedBy,
          onValueChange = { receivedBy = it },
          label = { Text("Inspected & Received By") },
          modifier = Modifier.fillMaxWidth()
        )

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
          TextButton(onClick = onDismiss) { Text("Cancel") }
          Spacer(modifier = Modifier.width(8.dp))
          Button(
            onClick = {
              val receivedItems = purchaseOrder.items.map { item ->
                val qty = receiptQtyMap[item.partId]?.toIntOrNull() ?: 0
                item.copy(receivedQuantity = qty)
              }.filter { it.receivedQuantity > 0 }

              val grnNumber = "GRN-${System.currentTimeMillis().toString().takeLast(6)}"
              val billAmount = invoiceAmountStr.toIntOrNull() ?: 0

              val grn = GoodsReceipt(
                id = "grn_${System.currentTimeMillis()}",
                grnNumber = grnNumber,
                purchaseOrderId = purchaseOrder.id,
                supplierId = purchaseOrder.supplierId,
                workshopId = purchaseOrder.workshopId,
                itemsReceived = receivedItems,
                receivedAt = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date()),
                receivedBy = receivedBy.trim(),
                invoiceNumber = invoiceNumber.trim(),
                invoiceAmount = billAmount
              )
              onConfirmReceipt(grn, invoiceNumber.trim(), billAmount)
            },
            colors = ButtonDefaults.buttonColors(containerColor = NandhiRed)
          ) {
            Text("Confirm Receipt & Add Stock")
          }
        }
      }
    }
  }
}

// Records a supplier payment and reduces the outstanding balance payable.
@Composable
private fun SupplierPaymentDialog(
  supplier: Supplier,
  onDismiss: () -> Unit,
  onConfirmPayment: (SupplierPayment) -> Unit
) {
  var amountStr by remember { mutableStateOf(supplier.balancePayable.coerceAtLeast(0).toString()) }
  var method by remember { mutableStateOf(PaymentMethod.BANK_TRANSFER) }
  var reference by remember { mutableStateOf("NEFT-${System.currentTimeMillis().toString().takeLast(6)}") }
  var paidBy by remember { mutableStateOf("Workshop Accounts") }
  var notes by remember { mutableStateOf("Settlement against pending invoices") }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false)
  ) {
    Card(
      shape = RoundedCornerShape(18.dp),
      modifier = Modifier.fillMaxWidth(0.92f).imePadding()
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Text("Record Supplier Payment", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        Text("Supplier: ${supplier.name} • Current Due: ₹${supplier.balancePayable}", fontSize = 12.sp, color = AutomotiveGray)

        OutlinedTextField(
          value = amountStr,
          onValueChange = { amountStr = it },
          label = { Text("Payment Amount (₹) *") },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          modifier = Modifier.fillMaxWidth()
        )

        Text("Payment Method:", fontSize = 11.5.sp, color = AutomotiveGray)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          listOf(PaymentMethod.BANK_TRANSFER, PaymentMethod.UPI, PaymentMethod.CASH, PaymentMethod.CHEQUE).forEach { m ->
            FilterChip(
              selected = method == m,
              onClick = { method = m },
              label = { Text(m.displayName, fontSize = 11.sp) }
            )
          }
        }

        OutlinedTextField(
          value = reference,
          onValueChange = { reference = it },
          label = { Text("Transaction / Cheque / UTR Ref") },
          modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
          value = notes,
          onValueChange = { notes = it },
          label = { Text("Payment Memo / Notes") },
          modifier = Modifier.fillMaxWidth()
        )

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
          TextButton(onClick = onDismiss) { Text("Cancel") }
          Spacer(modifier = Modifier.width(8.dp))
          Button(
            onClick = {
              val amt = amountStr.toIntOrNull() ?: 0
              if (amt > 0) {
                val sp = SupplierPayment(
                  id = "sp_pay_${System.currentTimeMillis()}",
                  supplierId = supplier.id,
                  workshopId = supplier.workshopId,
                  amount = amt,
                  method = method,
                  reference = reference.trim(),
                  paidAt = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date()),
                  paidBy = paidBy.trim(),
                  notes = notes.trim()
                )
                onConfirmPayment(sp)
              }
            },
            colors = ButtonDefaults.buttonColors(containerColor = StatusGreen)
          ) {
            Text("Record Payment")
          }
        }
      }
    }
  }
}

// Records a purchase return, reducing inventory stock and crediting the supplier balance.
@Composable
private fun PurchaseReturnDialog(
  supplier: Supplier,
  inventory: List<SparePartInventoryItem>,
  onDismiss: () -> Unit,
  onConfirmReturn: (partId: String, returnQty: Int, reason: String) -> Unit
) {
  var selectedPartId by remember { mutableStateOf(inventory.firstOrNull()?.id ?: "") }
  var returnQtyStr by remember { mutableStateOf("1") }
  var reason by remember { mutableStateOf("Damaged packaging / Defective batch") }

  val selectedPart = inventory.find { it.id == selectedPartId }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false)
  ) {
    Card(
      shape = RoundedCornerShape(18.dp),
      modifier = Modifier.fillMaxWidth(0.92f).imePadding()
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Default.AssignmentReturn, contentDescription = null, tint = NandhiRed, modifier = Modifier.size(22.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Column {
            Text("Purchase Return to Supplier", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text("Supplier: ${supplier.name}", fontSize = 11.5.sp, color = AutomotiveGray)
          }
        }

        Surface(shape = RoundedCornerShape(8.dp), color = Color(0xFFFEE2E2), modifier = Modifier.fillMaxWidth()) {
          Text(
            "⚠️ This will reduce inventory stock and deduct the cost from supplier's balance.",
            fontSize = 11.sp,
            color = NandhiRed,
            modifier = Modifier.padding(8.dp)
          )
        }

        Text("Select Part to Return:", fontSize = 11.5.sp, color = AutomotiveGray)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          inventory.take(3).forEach { p ->
            FilterChip(
              selected = selectedPartId == p.id,
              onClick = { selectedPartId = p.id },
              label = { Text(p.name.take(15) + "...", fontSize = 10.5.sp) }
            )
          }
        }

        OutlinedTextField(
          value = returnQtyStr,
          onValueChange = { returnQtyStr = it.filter { ch -> ch.isDigit() } },
          label = { Text("Return Quantity") },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
          value = reason,
          onValueChange = { reason = it },
          label = { Text("Return Reason * (Mandatory)") },
          modifier = Modifier.fillMaxWidth()
        )

        if (selectedPart != null) {
          val qty = returnQtyStr.toIntOrNull() ?: 0
          val credit = qty * selectedPart.purchasePrice.toInt()
          Text("Credit to Supplier Balance: ₹$credit", fontWeight = FontWeight.Bold, color = StatusGreen, fontSize = 13.sp)
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
          TextButton(onClick = onDismiss) { Text("Cancel") }
          Spacer(modifier = Modifier.width(8.dp))
          Button(
            onClick = {
              val qty = returnQtyStr.toIntOrNull() ?: 0
              if (selectedPartId.isNotBlank() && qty > 0 && reason.isNotBlank()) {
                onConfirmReturn(selectedPartId, qty, reason.trim())
              }
            },
            colors = ButtonDefaults.buttonColors(containerColor = NandhiRed)
          ) {
            Text("Post Return")
          }
        }
      }
    }
  }
}

// Records a direct supplier bill and updates the balance payable.
@Composable
private fun RecordSupplierBillDialog(
  supplier: Supplier,
  onDismiss: () -> Unit,
  onConfirmBill: (invoiceNumber: String, amount: Int, notes: String) -> Unit
) {
  var invoiceNumber by remember { mutableStateOf("BILL-${System.currentTimeMillis().toString().takeLast(6)}") }
  var amountStr by remember { mutableStateOf("5000") }
  var notes by remember { mutableStateOf("Monthly consumables & lubes supply") }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false)
  ) {
    Card(
      shape = RoundedCornerShape(18.dp),
      modifier = Modifier.fillMaxWidth(0.92f).imePadding()
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Text("Record Supplier Invoice / Bill", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        Text("Supplier: ${supplier.name}", fontSize = 12.sp, color = AutomotiveGray)

        OutlinedTextField(
          value = invoiceNumber,
          onValueChange = { invoiceNumber = it },
          label = { Text("Supplier Bill / Invoice No. *") },
          modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
          value = amountStr,
          onValueChange = { amountStr = it },
          label = { Text("Bill Amount (₹) *") },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
          value = notes,
          onValueChange = { notes = it },
          label = { Text("Notes / Descriptions") },
          modifier = Modifier.fillMaxWidth()
        )

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
          TextButton(onClick = onDismiss) { Text("Cancel") }
          Spacer(modifier = Modifier.width(8.dp))
          Button(
            onClick = {
              val amt = amountStr.toIntOrNull() ?: 0
              if (invoiceNumber.isNotBlank() && amt > 0) {
                onConfirmBill(invoiceNumber.trim(), amt, notes.trim())
              }
            },
            colors = ButtonDefaults.buttonColors(containerColor = NandhiRed)
          ) {
            Text("Add to Balance")
          }
        }
      }
    }
  }
}
