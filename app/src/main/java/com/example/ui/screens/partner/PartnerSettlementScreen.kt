package com.example.ui.screens.partner

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import com.example.data.model.SettlementWithdrawalStatus
import com.example.ui.theme.*
import com.example.ui.viewmodel.NandhiViewModel
import com.example.ui.viewmodel.Screen

@Composable
fun PartnerSettlementScreen(
  viewModel: NandhiViewModel,
  modifier: Modifier = Modifier
) {
  BackHandler {
    viewModel.navigateTo(Screen.PartnerDashboard)
  }

  val workshop by viewModel.partnerWorkshop.collectAsState()
  val allBookings by viewModel.bookings.collectAsState()
  val allSettlements by viewModel.settlementWithdrawals.collectAsState()
  val partnerBookings = remember(workshop?.id, allBookings) {
    allBookings.filter { it.workshopId == (workshop?.id ?: "ws_1") }
  }
  val partnerSettlements = remember(workshop?.id, allSettlements) {
    allSettlements.filter { it.workshopId == (workshop?.id ?: "ws_1") }
  }

  // Calculate gross booking volume and 10% platform fee
  val gross = partnerBookings.sumOf { it.totalAmount }
  val commission = (gross * 0.10).toInt()
  val calculatedNet = gross - commission

  // Available payout balance tracked live on workshop wallet
  val availableBalance = workshop?.unsettledEarnings ?: calculatedNet

  val banking = workshop?.bankingDetails
  var payoutRequested by remember { mutableStateOf(false) }
  var showWithdrawDialog by remember { mutableStateOf(false) }
  var withdrawalStatusMessage by remember { mutableStateOf<String?>(null) }
  var isProcessing by remember { mutableStateOf(false) }

  Scaffold(
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    topBar = {
      Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 8.dp, vertical = 2.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          IconButton(onClick = { viewModel.navigateTo(Screen.PartnerDashboard) }) {
            Icon(Icons.Default.ArrowBack, contentDescription = "Back")
          }
          Text(
            "Settlements & Payout Wallet",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontSize = 18.sp),
            modifier = Modifier.weight(1f)
          )
        }
      }
    }
  ) { innerPadding ->
    LazyColumn(
      modifier = modifier
        .fillMaxSize()
        .padding(innerPadding)
        .background(MaterialTheme.colorScheme.background),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
      // Wallet Balance Card
      item {
        Card(
          shape = RoundedCornerShape(16.dp),
          colors = CardDefaults.cardColors(containerColor = AutomotiveBlack),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(modifier = Modifier.padding(18.dp)) {
            Text("AVAILABLE FOR PAYOUT", fontSize = 11.sp, color = Color(0xFFD1D5DB), fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(4.dp))
            Text("₹$availableBalance.00", fontWeight = FontWeight.ExtraBold, fontSize = 30.sp, color = StatusGreen)
            Spacer(modifier = Modifier.height(10.dp))

            val bankDesc = if (banking != null && banking.accountNumber.isNotBlank()) {
              "Settled directly to ${banking.bankName} A/C ending in ${banking.accountNumber.takeLast(4)}"
            } else {
              "Add verified bank account details in Workshop Profile to receive instant payouts"
            }
            Text(bankDesc, fontSize = 11.5.sp, color = Color(0xFF9CA3AF))

            Spacer(modifier = Modifier.height(14.dp))
            Button(
              onClick = {
                if (banking == null || banking.accountNumber.isBlank()) {
                  withdrawalStatusMessage = "Please add and verify bank account details in Workshop Profile before requesting payout."
                } else {
                  showWithdrawDialog = true
                }
              },
              enabled = availableBalance > 0 && !isProcessing,
              colors = ButtonDefaults.buttonColors(
                containerColor = StatusGreen,
                contentColor = Color.White
              ),
              shape = RoundedCornerShape(10.dp),
              contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
              modifier = Modifier.fillMaxWidth().testTag("partner_request_payout_button")
            ) {
              Icon(Icons.Default.AccountBalance, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                if (availableBalance <= 0) "No Balance to Withdraw" else "Withdraw to Bank Account",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 13.5.sp,
                maxLines = 1,
                softWrap = false
              )
            }

            if (withdrawalStatusMessage != null) {
              Spacer(modifier = Modifier.height(8.dp))
              Text(
                withdrawalStatusMessage!!,
                color = if (payoutRequested) StatusGreen else NandhiRed,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
              )
            }
          }
        }
      }

      // Financial Breakdown
      item {
        Card(
          shape = RoundedCornerShape(14.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Financial Ledger Summary", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
              Text("Gross Booking Volume:", color = AutomotiveGray, fontSize = 13.sp)
              Text("₹$gross", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
              Text("Kenvira Platform Commission (10%):", color = AutomotiveGray, fontSize = 13.sp)
              Text("-₹$commission", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = NandhiRed)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
              Text("TDS / Tax Deductions:", color = AutomotiveGray, fontSize = 13.sp)
              Text("₹0.00", fontSize = 13.sp)
            }
            HorizontalDivider()
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
              Text("Net Partner Earnings:", fontWeight = FontWeight.Bold, fontSize = 14.sp)
              Text("₹$calculatedNet", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = StatusGreen)
            }
          }
        }
      }

      // Withdrawal & Settlement History
      item {
        Text("Settlement Withdrawal Requests", fontWeight = FontWeight.Bold, fontSize = 14.sp)
      }
      if (partnerSettlements.isEmpty()) {
        item {
          Card(
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.fillMaxWidth()
          ) {
            Text(
              "No withdrawal requests raised yet. Use 'Withdraw to Bank Account' above to raise a settlement.",
              fontSize = 12.sp,
              color = AutomotiveGray,
              modifier = Modifier.padding(14.dp)
            )
          }
        }
      } else {
        items(partnerSettlements.size) { index ->
          val wdr = partnerSettlements[index]
          val (statusBg, statusFg) = when (wdr.status) {
            SettlementWithdrawalStatus.PENDING_CONFIRMATION -> StatusOrangeBg to StatusOrange
            SettlementWithdrawalStatus.CONFIRMED -> StatusGreenBg to StatusGreen
            SettlementWithdrawalStatus.REJECTED -> NandhiRedSoft to NandhiRed
          }
          Card(
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
            modifier = Modifier.fillMaxWidth().testTag("partner_settlement_card_${wdr.id}")
          ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Text("₹${wdr.amount}", fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, color = MaterialTheme.colorScheme.onSurface)
                Surface(shape = RoundedCornerShape(6.dp), color = statusBg) {
                  Text(
                    text = wdr.status.display,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = statusFg,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                  )
                }
              }
              Text("${wdr.bankName} • ${wdr.accountNumberMasked}", fontSize = 12.sp, color = AutomotiveGray)
              Text("Raised: ${wdr.createdAt}", fontSize = 11.sp, color = AutomotiveGray)
              if (!wdr.transactionRef.isNullOrBlank()) {
                Text("Confirmed Ref / UTR: ${wdr.transactionRef}", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = StatusGreen)
              }
              if (!wdr.adminNote.isNullOrBlank()) {
                Text("Admin Note: ${wdr.adminNote}", fontSize = 11.5.sp, color = if (wdr.status == SettlementWithdrawalStatus.REJECTED) NandhiRed else AutomotiveGray)
              }
            }
          }
        }
      }

      // Settlement Policy Notice
      item {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = MaterialTheme.colorScheme.surfaceVariant,
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("NandhiApp Payout Schedule & Policy", fontWeight = FontWeight.Bold, fontSize = 13.sp)
            Text(
              "• Platform Fee: Fixed 10% platform commission on completed customer bookings\n• Payout Cycle: Daily automated NEFT/IMPS bank transfers at 06:00 PM (T+1 Settlement)\n• Pay at Workshop cash collections are balanced automatically against gateway commissions\n• Partner Support Desk: 77080 44044",
              fontSize = 11.5.sp,
              color = AutomotiveGray
            )
          }
        }
      }
    }
  }

  // Withdrawal Confirmation Dialog (Supports Manual Amount Entry)
  if (showWithdrawDialog) {
    val wsId = workshop?.id ?: "ws_1"
    var amountInput by remember(showWithdrawDialog, availableBalance) {
      mutableStateOf(availableBalance.toString())
    }
    var amountError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
      onDismissRequest = { showWithdrawDialog = false },
      title = { Text("Withdraw to Bank Account", fontWeight = FontWeight.Bold) },
      text = {
        Column(
          modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding(),
          verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          Text(
            "Available Payout Balance: ₹$availableBalance",
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            color = StatusGreen
          )

          OutlinedTextField(
            value = amountInput,
            onValueChange = { raw ->
              amountInput = raw.filter { it.isDigit() }
              amountError = null
            },
            label = { Text("Enter Withdrawal Amount (₹)") },
            prefix = { Text("₹ ", fontWeight = FontWeight.Bold) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            isError = amountError != null,
            modifier = Modifier.fillMaxWidth().testTag("manual_withdrawal_amount_input")
          )

          if (amountError != null) {
            Text(amountError!!, color = NandhiRed, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            val presets = listOf(
              1000.coerceAtMost(availableBalance) to "₹1,000",
              (availableBalance / 2).coerceAtLeast(1) to "50%",
              availableBalance to "Max"
            ).distinctBy { it.second }
            presets.forEach { (presetAmt, label) ->
              FilterChip(
                selected = amountInput == presetAmt.toString(),
                onClick = {
                  amountInput = presetAmt.toString()
                  amountError = null
                },
                label = { Text(label, fontSize = 11.5.sp, fontWeight = FontWeight.Bold) }
              )
            }
          }

          HorizontalDivider()
          Text("Bank: ${banking?.bankName ?: "Linked Bank"}", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
          Text("A/C: ${banking?.maskedAccountNumber ?: "•••• " + (banking?.accountNumber?.takeLast(4) ?: "")}", fontSize = 13.sp)
          Text("IFSC: ${banking?.ifscCode ?: "N/A"}", fontSize = 13.sp)
          Text("Funds will be credited via IMPS/NEFT within 24 business hours.", fontSize = 11.5.sp, color = AutomotiveGray)
        }
      },
      confirmButton = {
        Button(
          onClick = {
            val enteredAmount = amountInput.toIntOrNull()
            when {
              enteredAmount == null || enteredAmount <= 0 -> {
                amountError = "Enter a valid amount greater than ₹0"
              }
              enteredAmount > availableBalance -> {
                amountError = "Amount cannot exceed available balance of ₹$availableBalance"
              }
              else -> {
                showWithdrawDialog = false
                isProcessing = true
                val result = viewModel.requestWithdrawal(wsId, enteredAmount)
                isProcessing = false
                if (result.isSuccess) {
                  payoutRequested = true
                  withdrawalStatusMessage = "Withdrawal request of ₹$enteredAmount submitted! Remaining balance synced. T+1 settlement."
                } else {
                  withdrawalStatusMessage = result.exceptionOrNull()?.message ?: "Withdrawal request failed."
                }
              }
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = StatusGreen),
          modifier = Modifier.testTag("confirm_manual_withdrawal_button")
        ) {
          Text("Confirm Withdrawal")
        }
      },
      dismissButton = {
        TextButton(onClick = { showWithdrawDialog = false }) {
          Text("Cancel")
        }
      }
    )
  }
}
