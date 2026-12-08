package com.example.ui.screens.partner.erp

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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

// Workshop expenses and petty cash ledger sub-tab.
@Composable
fun ExpensesSubTab(
  workshopId: String = "ws_1",
  expenses: List<WorkshopExpense>,
  onAddExpense: (WorkshopExpense) -> Unit,
  onUpdateExpense: (WorkshopExpense) -> Unit = {},
  onDeleteExpense: (String) -> Unit = {},
  onApproveReject: (expenseId: String, isApproved: Boolean, reason: String?) -> Unit
) {
  var selectedCategory by remember { mutableStateOf<String?>(null) }
  var selectedTimeFilter by remember { mutableStateOf("ALL") } // "TODAY", "MONTH", "ALL"
  var filterPendingOnly by remember { mutableStateOf(false) }

  var showAddDialog by remember { mutableStateOf(false) }
  var approvalLimit by remember { mutableStateOf(5000) }
  var showConfigLimitDialog by remember { mutableStateOf(false) }
  var selectedExpenseForView by remember { mutableStateOf<WorkshopExpense?>(null) }
  var selectedExpenseForEdit by remember { mutableStateOf<WorkshopExpense?>(null) }
  var selectedExpenseForDelete by remember { mutableStateOf<WorkshopExpense?>(null) }

  val categories = listOf("All", "Rent", "Wages", "Utilities", "Consumables", "Maintenance", "Other")

  val totalExpenseAmount = remember(expenses) {
    expenses.filter { it.approvalStatus == ExpenseApprovalStatus.APPROVED }.sumOf { it.amount }
  }

  val pendingApprovalCount = remember(expenses) {
    expenses.count { it.approvalStatus == ExpenseApprovalStatus.PENDING_APPROVAL }
  }

  val filteredExpenses = remember(expenses, selectedCategory, selectedTimeFilter, filterPendingOnly) {
    expenses.filter { exp ->
      val matchesCat = selectedCategory == null || selectedCategory == "All" || exp.category.equals(selectedCategory, ignoreCase = true)
      val matchesPending = !filterPendingOnly || exp.approvalStatus == ExpenseApprovalStatus.PENDING_APPROVAL

      val matchesTime = when (selectedTimeFilter) {
        "TODAY" -> exp.date.contains("Today", ignoreCase = true) || exp.date.contains(SimpleDateFormat("dd MMM", Locale.getDefault()).format(Date()))
        "MONTH" -> exp.date.contains("Oct 2026", ignoreCase = true) || exp.date.contains(SimpleDateFormat("MMM yyyy", Locale.getDefault()).format(Date()))
        else -> true
      }

      matchesCat && matchesPending && matchesTime
    }
  }

  Column(modifier = Modifier.fillMaxSize()) {
    // Top Summary Banner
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
          Text("Approved Shop Expenses", fontSize = 11.5.sp, color = AutomotiveGray)
          Text("₹$totalExpenseAmount", fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, color = NandhiRed)
          Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Approval Limit: ₹$approvalLimit", fontSize = 11.sp, color = AutomotiveGray)
            IconButton(
              onClick = { showConfigLimitDialog = true },
              modifier = Modifier.size(20.dp)
            ) {
              Icon(Icons.Default.Edit, contentDescription = "Edit Limit", modifier = Modifier.size(12.dp))
            }
          }
        }

        Button(
          onClick = { showAddDialog = true },
          colors = ButtonDefaults.buttonColors(containerColor = NandhiRed),
          shape = RoundedCornerShape(8.dp),
          modifier = Modifier.testTag("log_expense_btn")
        ) {
          Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(15.dp))
          Spacer(modifier = Modifier.width(4.dp))
          Text("Log Expense", fontSize = 12.sp)
        }
      }
    }

    // Filter Chips: Categories + Pending Count + Time
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 8.dp)
        .horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      // Pending Approval Filter
      FilterChip(
        selected = filterPendingOnly,
        onClick = { filterPendingOnly = !filterPendingOnly },
        label = {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Pending ($pendingApprovalCount)", fontWeight = FontWeight.Bold)
            if (pendingApprovalCount > 0) {
              Spacer(modifier = Modifier.width(4.dp))
              Icon(Icons.Default.PendingActions, contentDescription = null, tint = Color(0xFFD97706), modifier = Modifier.size(14.dp))
            }
          }
        },
        colors = FilterChipDefaults.filterChipColors(
          selectedContainerColor = Color(0xFFFEF3C7),
          selectedLabelColor = Color(0xFFB45309)
        ),
        modifier = Modifier.testTag("filter_pending_expense_chip")
      )

      // Time Chips
      FilterChip(
        selected = selectedTimeFilter == "TODAY",
        onClick = { selectedTimeFilter = if (selectedTimeFilter == "TODAY") "ALL" else "TODAY" },
        label = { Text("Today") }
      )
      FilterChip(
        selected = selectedTimeFilter == "MONTH",
        onClick = { selectedTimeFilter = if (selectedTimeFilter == "MONTH") "ALL" else "MONTH" },
        label = { Text("This Month") }
      )

      // Category Chips
      categories.forEach { cat ->
        val isSelected = (selectedCategory == null && cat == "All") || selectedCategory == cat
        FilterChip(
          selected = isSelected,
          onClick = { selectedCategory = if (cat == "All") null else cat },
          label = { Text(cat) }
        )
      }
    }

    // Expense Items List
    LazyColumn(
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      if (filteredExpenses.isEmpty()) {
        item {
          Card(
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth()
          ) {
            Column(
              modifier = Modifier.fillMaxWidth().padding(24.dp),
              horizontalAlignment = Alignment.CenterHorizontally
            ) {
              Icon(Icons.Default.AccountBalanceWallet, contentDescription = null, tint = AutomotiveGray, modifier = Modifier.size(36.dp))
              Spacer(modifier = Modifier.height(6.dp))
              Text("No expenses found matching the selected filters.", color = AutomotiveGray, fontSize = 13.sp)
            }
          }
        }
      } else {
        items(filteredExpenses) { exp ->
          Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier.fillMaxWidth().testTag("expense_card_${exp.id}")
          ) {
            Column(modifier = Modifier.padding(14.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(exp.title, fontWeight = FontWeight.Bold, fontSize = 14.5.sp)
                  Text(
                    "${exp.category} • ${exp.paymentMethod.displayName}${if (exp.reference.isNotBlank()) " (Ref: ${exp.reference})" else ""}",
                    fontSize = 11.5.sp,
                    color = AutomotiveGray
                  )
                  Text("${exp.date} • Paid by: ${exp.paidBy}", fontSize = 11.sp, color = AutomotiveGray)
                }

                Column(horizontalAlignment = Alignment.End) {
                  Text("₹${exp.amount}", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = NandhiRed)
                  Spacer(modifier = Modifier.height(4.dp))

                  // Approval Badge
                  Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = when (exp.approvalStatus) {
                      ExpenseApprovalStatus.APPROVED -> StatusGreenBg
                      ExpenseApprovalStatus.PENDING_APPROVAL -> Color(0xFFFEF3C7)
                      ExpenseApprovalStatus.REJECTED -> Color(0xFFFEE2E2)
                    }
                  ) {
                    Text(
                      text = exp.approvalStatus.displayName,
                      fontSize = 10.5.sp,
                      fontWeight = FontWeight.Bold,
                      color = when (exp.approvalStatus) {
                        ExpenseApprovalStatus.APPROVED -> StatusGreen
                        ExpenseApprovalStatus.PENDING_APPROVAL -> Color(0xFFB45309)
                        ExpenseApprovalStatus.REJECTED -> NandhiRed
                      },
                      modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                  }
                }
              }

              // Receipt photo indicator
              if (exp.receiptPhotoUrl != null) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Icon(Icons.Default.ReceiptLong, contentDescription = null, tint = StatusBlue, modifier = Modifier.size(14.dp))
                  Spacer(modifier = Modifier.width(4.dp))
                  Text("Receipt Photo Attached (Verified)", fontSize = 11.sp, color = StatusBlue)
                }
              }

              // View / Edit / Delete action row
              Row(
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
              ) {
                IconButton(
                  onClick = { selectedExpenseForView = exp },
                  modifier = Modifier.size(34.dp).testTag("view_expense_btn_${exp.id}")
                ) {
                  Icon(Icons.Default.Visibility, contentDescription = "View Expense", tint = StatusBlue, modifier = Modifier.size(18.dp))
                }
                IconButton(
                  onClick = { selectedExpenseForEdit = exp },
                  modifier = Modifier.size(34.dp).testTag("edit_expense_btn_${exp.id}")
                ) {
                  Icon(Icons.Default.Edit, contentDescription = "Edit Expense", tint = Color(0xFFD97706), modifier = Modifier.size(18.dp))
                }
                IconButton(
                  onClick = { selectedExpenseForDelete = exp },
                  modifier = Modifier.size(34.dp).testTag("delete_expense_btn_${exp.id}")
                ) {
                  Icon(Icons.Default.DeleteOutline, contentDescription = "Delete Expense", tint = NandhiRed, modifier = Modifier.size(18.dp))
                }
              }

              // Pending Approval Actions (Owner / Manager can approve or reject)
              if (exp.approvalStatus == ExpenseApprovalStatus.PENDING_APPROVAL) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.End,
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  Text(
                    "Amount exceeds ₹$approvalLimit threshold:",
                    fontSize = 11.sp,
                    color = Color(0xFFB45309),
                    modifier = Modifier.weight(1f)
                  )

                  OutlinedButton(
                    onClick = {
                      onApproveReject(exp.id, false, "Disallowed by Manager")
                    },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = NandhiRed),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.testTag("reject_expense_btn_${exp.id}")
                  ) {
                    Text("Reject", fontSize = 11.sp)
                  }

                  Spacer(modifier = Modifier.width(6.dp))

                  Button(
                    onClick = {
                      onApproveReject(exp.id, true, null)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusGreen),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.testTag("approve_expense_btn_${exp.id}")
                  ) {
                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(13.dp))
                    Spacer(modifier = Modifier.width(3.dp))
                    Text("Approve", fontSize = 11.sp)
                  }
                }
              }
            }
          }
        }
      }
    }
  }

  // Dialogs

  // 1. Log / Edit Expense Dialog
  if (showAddDialog) {
    LogExpenseDialog(
      workshopId = workshopId,
      approvalThreshold = approvalLimit,
      onDismiss = { showAddDialog = false },
      onSave = {
        showAddDialog = false
        onAddExpense(it)
      }
    )
  }

  selectedExpenseForEdit?.let { exp ->
    LogExpenseDialog(
      workshopId = workshopId,
      approvalThreshold = approvalLimit,
      existingExpense = exp,
      onDismiss = { selectedExpenseForEdit = null },
      onSave = { updated ->
        selectedExpenseForEdit = null
        onUpdateExpense(updated)
      }
    )
  }

  selectedExpenseForView?.let { exp ->
    AlertDialog(
      onDismissRequest = { selectedExpenseForView = null },
      title = { Text(exp.title, fontWeight = FontWeight.Bold, fontSize = 16.sp) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text("Amount: ₹${exp.amount}", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = NandhiRed)
          Text("Category: ${exp.category}", fontSize = 13.sp)
          Text("Payment Mode: ${exp.paymentMethod.displayName}", fontSize = 12.5.sp)
          if (exp.reference.isNotBlank()) Text("Reference: ${exp.reference}", fontSize = 12.5.sp)
          Text("Paid By: ${exp.paidBy} on ${exp.date}", fontSize = 12.5.sp)
          Text("Approval Status: ${exp.approvalStatus.displayName}", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = StatusBlue)
          if (exp.receiptPhotoUrl != null) {
            Text("Receipt Attachment: Verified Photo (${exp.receiptPhotoUrl.takeLast(20)})", fontSize = 12.sp, color = StatusGreen)
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            selectedExpenseForView = null
            selectedExpenseForEdit = exp
          },
          colors = ButtonDefaults.buttonColors(containerColor = NandhiRed)
        ) { Text("Edit") }
      },
      dismissButton = {
        TextButton(onClick = { selectedExpenseForView = null }) { Text("Close") }
      }
    )
  }

  selectedExpenseForDelete?.let { exp ->
    AlertDialog(
      onDismissRequest = { selectedExpenseForDelete = null },
      title = { Text("Delete Expense?", fontWeight = FontWeight.Bold) },
      text = { Text("Are you sure you want to delete '${exp.title}' (₹${exp.amount})?") },
      confirmButton = {
        Button(
          onClick = {
            onDeleteExpense(exp.id)
            selectedExpenseForDelete = null
          },
          colors = ButtonDefaults.buttonColors(containerColor = NandhiRed)
        ) { Text("Delete") }
      },
      dismissButton = {
        TextButton(onClick = { selectedExpenseForDelete = null }) { Text("Cancel") }
      }
    )
  }

  // 2. Config Approval Limit Dialog
  if (showConfigLimitDialog) {
    var limitInput by remember { mutableStateOf(approvalLimit.toString()) }
    AlertDialog(
      onDismissRequest = { showConfigLimitDialog = false },
      title = { Text("Configure Expense Approval Limit") },
      text = {
        Column(
          modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding(),
          verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Text("Expenses exceeding this amount will automatically require Owner / Manager approval before being posted.")
          OutlinedTextField(
            value = limitInput,
            onValueChange = { limitInput = it.filter { ch -> ch.isDigit() } },
            label = { Text("Approval Threshold (₹)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth()
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            val newLimit = limitInput.toIntOrNull() ?: 5000
            approvalLimit = newLimit
            showConfigLimitDialog = false
          },
          colors = ButtonDefaults.buttonColors(containerColor = NandhiRed)
        ) {
          Text("Save Limit")
        }
      },
      dismissButton = {
        TextButton(onClick = { showConfigLimitDialog = false }) {
          Text("Cancel")
        }
      }
    )
  }
}

@Composable
private fun LogExpenseDialog(
  workshopId: String,
  approvalThreshold: Int,
  existingExpense: WorkshopExpense? = null,
  onDismiss: () -> Unit,
  onSave: (WorkshopExpense) -> Unit
) {
  var title by remember(existingExpense) { mutableStateOf(existingExpense?.title ?: "") }
  var category by remember(existingExpense) { mutableStateOf(existingExpense?.category ?: "Maintenance") }
  var amountStr by remember(existingExpense) { mutableStateOf(existingExpense?.amount?.toString() ?: "1500") }
  var paymentMethod by remember(existingExpense) { mutableStateOf(existingExpense?.paymentMethod ?: PaymentMethod.CASH) }
  var reference by remember(existingExpense) { mutableStateOf(existingExpense?.reference ?: "") }
  var hasReceiptPhoto by remember(existingExpense) { mutableStateOf(existingExpense?.receiptPhotoUrl != null) }
  var paidBy by remember(existingExpense) { mutableStateOf(existingExpense?.paidBy ?: "Workshop Cash Ledger") }

  val categories = listOf("Rent", "Wages", "Utilities", "Consumables", "Maintenance", "Other")
  val parsedAmount = amountStr.toIntOrNull() ?: 0
  val willRequireApproval = parsedAmount > approvalThreshold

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
        Text(
          if (existingExpense != null) "Edit Workshop Expense" else "Log Workshop Expense",
          fontWeight = FontWeight.Bold,
          fontSize = 16.sp
        )

        OutlinedTextField(
          value = title,
          onValueChange = { title = it },
          label = { Text("Expense Title / Purpose *") },
          placeholder = { Text("e.g. Compressor Oil & Filter Servicing") },
          modifier = Modifier.fillMaxWidth().testTag("expense_title_input")
        )

        // Category Chips
        Text("Expense Category:", fontSize = 11.5.sp, color = AutomotiveGray)
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          categories.forEach { cat ->
            FilterChip(
              selected = category == cat,
              onClick = { category = cat },
              label = { Text(cat, fontSize = 11.sp) }
            )
          }
        }

        OutlinedTextField(
          value = amountStr,
          onValueChange = { amountStr = it },
          label = { Text("Amount (₹) *") },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          modifier = Modifier.fillMaxWidth().testTag("expense_amount_input")
        )

        // Approval Warning Banner if > Limit
        if (willRequireApproval) {
          Surface(shape = RoundedCornerShape(8.dp), color = Color(0xFFFEF3C7), modifier = Modifier.fillMaxWidth()) {
            Row(modifier = Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
              Icon(Icons.Default.Info, contentDescription = null, tint = Color(0xFFB45309), modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                "Amount exceeds ₹$approvalThreshold. This expense will require Manager/Owner approval.",
                fontSize = 11.sp,
                color = Color(0xFFB45309)
              )
            }
          }
        }

        Text("Payment Method:", fontSize = 11.5.sp, color = AutomotiveGray)
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          listOf(PaymentMethod.CASH, PaymentMethod.UPI, PaymentMethod.BANK_TRANSFER, PaymentMethod.CARD, PaymentMethod.CHEQUE).forEach { m ->
            FilterChip(
              selected = paymentMethod == m,
              onClick = { paymentMethod = m },
              label = { Text(m.displayName, fontSize = 11.sp) }
            )
          }
        }

        OutlinedTextField(
          value = reference,
          onValueChange = { reference = it },
          label = { Text("Voucher / UTR / Cheque Ref No.") },
          placeholder = { Text("e.g. UTR-9921 or CASH-01") },
          modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
          value = paidBy,
          onValueChange = { paidBy = it },
          label = { Text("Paid From Account / By") },
          modifier = Modifier.fillMaxWidth()
        )

        // Receipt Photo Attachment
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.CameraAlt, contentDescription = null, tint = AutomotiveGray, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Receipt Bill Photo:", fontSize = 12.sp)
          }

          OutlinedButton(
            onClick = { hasReceiptPhoto = !hasReceiptPhoto },
            shape = RoundedCornerShape(8.dp),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
          ) {
            Text(if (hasReceiptPhoto) "✓ Attached (bill.jpg)" else "+ Attach Photo", fontSize = 11.5.sp)
          }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
          TextButton(onClick = onDismiss) { Text("Cancel") }
          Spacer(modifier = Modifier.width(8.dp))
          Button(
            onClick = {
              if (title.isNotBlank() && parsedAmount > 0) {
                val exp = WorkshopExpense(
                  id = existingExpense?.id ?: "exp_${System.currentTimeMillis()}",
                  workshopId = existingExpense?.workshopId?.ifBlank { workshopId } ?: workshopId,
                  title = title.trim(),
                  category = category.trim(),
                  amount = parsedAmount,
                  date = existingExpense?.date ?: SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date()),
                  paidBy = paidBy.trim(),
                  paymentMethod = paymentMethod,
                  reference = reference.trim(),
                  receiptPhotoUrl = if (hasReceiptPhoto) (existingExpense?.receiptPhotoUrl ?: "content://nandhi/receipt_${System.currentTimeMillis()}.jpg") else null,
                  isApproved = !willRequireApproval,
                  approvalStatus = if (willRequireApproval) ExpenseApprovalStatus.PENDING_APPROVAL else ExpenseApprovalStatus.APPROVED,
                  approvedBy = if (!willRequireApproval) "Owner" else null
                )
                onSave(exp)
              }
            },
            enabled = title.isNotBlank() && parsedAmount > 0,
            colors = ButtonDefaults.buttonColors(containerColor = NandhiRed),
            modifier = Modifier.testTag("submit_expense_btn")
          ) {
            Text(if (existingExpense != null) "Update Expense" else "Save Expense")
          }
        }
      }
    }
  }
}
