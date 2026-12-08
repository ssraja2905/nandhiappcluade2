package com.example.ui.screens.shop

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.ShopOrder
import com.example.data.model.ShopOrderStatus
import com.example.data.model.formatInr
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.WarningAmber
import com.example.ui.viewmodel.ShopViewModel
import com.example.util.ShopInvoicePdfGenerator
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ShopOrdersScreen(
  shopViewModel: ShopViewModel,
  onNavigateBack: () -> Unit,
  onOpenOrderDetail: (String) -> Unit,
  modifier: Modifier = Modifier
) {
  BackHandler { onNavigateBack() }
  val orders by shopViewModel.shopOrders.collectAsState()

  Scaffold(
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    topBar = {
      ShopScreenTopBar(
        title = "My Shop Orders",
        onBack = onNavigateBack
      )
    }
  ) { innerPadding ->
    if (orders.isEmpty()) {
      Box(
        modifier = modifier
          .fillMaxSize()
          .padding(innerPadding)
          .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center
      ) {
        ShopEmptyProductsState(
          subtitle = "You haven't placed any store orders yet.",
          onResetFilters = onNavigateBack
        )
      }
      return@Scaffold
    }

    LazyColumn(
      modifier = modifier
        .fillMaxSize()
        .padding(innerPadding)
        .background(MaterialTheme.colorScheme.background),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      items(orders, key = { it.id }) { order ->
        val dateText = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(order.createdAtMs))
        Card(
          shape = RoundedCornerShape(14.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
          modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpenOrderDetail(order.id) }
            .testTag("shop_order_card_${order.id}")
        ) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Column {
                Text(order.orderNumber.ifBlank { order.id }, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                Text(dateText, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
              }
              OrderStatusPill(order.status)
            }
            Text(
              text = order.items.joinToString(", ") { "${it.name} ×${it.quantity}" },
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 2
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Text("${order.paymentStatus.display} • ${order.deliveryMethod.title}", style = MaterialTheme.typography.labelSmall)
              Text(
                formatInr(order.totalAmount),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                color = MaterialTheme.colorScheme.primary
              )
            }
          }
        }
      }
    }
  }
}

@Composable
fun ShopOrderDetailScreen(
  orderId: String,
  shopViewModel: ShopViewModel,
  onNavigateBack: () -> Unit,
  modifier: Modifier = Modifier
) {
  BackHandler { onNavigateBack() }
  val context = LocalContext.current
  val orders by shopViewModel.shopOrders.collectAsState()
  val order = remember(orders, orderId) { orders.firstOrNull { it.id == orderId } }

  var showCancelDialog by remember { mutableStateOf(false) }
  var cancelReason by remember { mutableStateOf("") }
  var invoiceBusy by remember { mutableStateOf(false) }
  var actionFeedback by remember { mutableStateOf<String?>(null) }

  Scaffold(
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    topBar = {
      ShopScreenTopBar(
        title = order?.orderNumber ?: "Order Detail",
        onBack = onNavigateBack
      )
    }
  ) { innerPadding ->
    if (order == null) {
      Box(
        modifier = modifier
          .fillMaxSize()
          .padding(innerPadding)
          .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center
      ) {
        Text("Order not found", style = MaterialTheme.typography.titleMedium)
      }
      return@Scaffold
    }

    val canCancel = order.status == ShopOrderStatus.PLACED ||
      order.status == ShopOrderStatus.CONFIRMED ||
      order.status == ShopOrderStatus.PACKED

    LazyColumn(
      modifier = modifier
        .fillMaxSize()
        .padding(innerPadding)
        .background(MaterialTheme.colorScheme.background),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
      if (actionFeedback != null) {
        item {
          Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            shape = RoundedCornerShape(12.dp)
          ) {
            Text(actionFeedback!!, modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.bodySmall)
          }
        }
      }

      // Status Timeline Card
      item {
        Card(
          shape = RoundedCornerShape(16.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Text("Order Status", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
              OrderStatusPill(order.status)
            }
            OrderTimelineStepper(status = order.status)
          }
        }
      }

      // Items Breakdown
      item {
        Card(
          shape = RoundedCornerShape(16.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Items (${order.items.size})", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
            order.items.forEach { item ->
              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(item.name, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                  Text(
                    "SKU: ${item.productCode} • Qty: ${item.quantity} • GST ${item.gstRate.toInt()}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                  )
                }
                Text(formatInr(item.lineTotal), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold))
              }
              HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
            }
          }
        }
      }

      // GST & Total Breakdown
      item {
        ServerPricingBreakdownCard(
          subtotal = order.subtotal,
          discount = order.discountAmount,
          cgstTotal = order.cgstAmount,
          sgstTotal = order.sgstAmount,
          deliveryCharge = order.deliveryCharge,
          total = order.totalAmount,
          isCalculating = false
        )
      }

      // Delivery Address
      order.deliveryAddress?.let { addr ->
        item {
          Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth()
          ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Text("Shipping Address", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
              Text("${addr.recipientName} • ${addr.phone}", style = MaterialTheme.typography.bodySmall)
              Text(addr.formattedFull(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
          }
        }
      }

      // Invoice & Cancel Actions
      item {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Button(
            onClick = {
              invoiceBusy = true
              shopViewModel.fetchOrGenerateInvoice(order.id) { res ->
                invoiceBusy = false
                res.fold(
                  onSuccess = { invoice ->
                    ShopInvoicePdfGenerator.generateAndShareInvoicePdf(context, invoice).onFailure {
                      actionFeedback = it.localizedMessage ?: "Failed to generate PDF"
                    }
                  },
                  onFailure = {
                    actionFeedback = it.localizedMessage ?: "Invoice is only available for paid orders."
                  }
                )
              }
            },
            enabled = !invoiceBusy,
            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("order_detail_invoice_button")
          ) {
            Icon(Icons.Default.Receipt, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text(if (invoiceBusy) "Preparing GST Invoice..." else "Download / Share GST Invoice", fontWeight = FontWeight.Bold)
          }

          if (canCancel) {
            OutlinedButton(
              onClick = { showCancelDialog = true },
              colors = ButtonDefaults.outlinedButtonColors(contentColor = ErrorRed),
              border = BorderStroke(1.dp, ErrorRed),
              modifier = Modifier.fillMaxWidth().height(50.dp).testTag("order_detail_cancel_button")
            ) {
              Text("Cancel Order", fontWeight = FontWeight.Bold)
            }
          }
        }
      }
    }
  }

  if (showCancelDialog) {
    AlertDialog(
      onDismissRequest = { showCancelDialog = false },
      title = { Text("Cancel Order?", fontWeight = FontWeight.Bold) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Your reserved stock will be released and eligible refunds will be initiated.")
          OutlinedTextField(
            value = cancelReason,
            onValueChange = { cancelReason = it },
            label = { Text("Reason (optional)") },
            modifier = Modifier.fillMaxWidth()
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            shopViewModel.cancelOrder(orderId, cancelReason) {
              showCancelDialog = false
              actionFeedback = it.exceptionOrNull()?.localizedMessage ?: "Order cancelled."
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = ErrorRed)
        ) {
          Text("Confirm Cancel")
        }
      },
      dismissButton = {
        TextButton(onClick = { showCancelDialog = false }) { Text("Keep Order") }
      }
    )
  }
}

@Composable
private fun OrderStatusPill(status: ShopOrderStatus) {
  val bg = when (status) {
    ShopOrderStatus.DELIVERED -> SuccessGreen.copy(alpha = 0.16f)
    ShopOrderStatus.CANCELLED, ShopOrderStatus.RETURNED -> ErrorRed.copy(alpha = 0.16f)
    ShopOrderStatus.SHIPPED -> MaterialTheme.colorScheme.primaryContainer
    else -> WarningAmber.copy(alpha = 0.2f)
  }
  val fg = when (status) {
    ShopOrderStatus.DELIVERED -> SuccessGreen
    ShopOrderStatus.CANCELLED, ShopOrderStatus.RETURNED -> ErrorRed
    ShopOrderStatus.SHIPPED -> MaterialTheme.colorScheme.primary
    else -> WarningAmber
  }
  Surface(color = bg, shape = RoundedCornerShape(8.dp)) {
    Text(
      text = status.display,
      style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
      color = fg,
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
    )
  }
}

@Composable
private fun OrderTimelineStepper(status: ShopOrderStatus) {
  if (status == ShopOrderStatus.CANCELLED || status == ShopOrderStatus.RETURNED) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Icon(Icons.Default.Cancel, contentDescription = null, tint = ErrorRed)
      Text("Order ${status.display}", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = ErrorRed)
    }
    return
  }

  val steps = listOf(
    ShopOrderStatus.PLACED,
    ShopOrderStatus.CONFIRMED,
    ShopOrderStatus.PACKED,
    ShopOrderStatus.SHIPPED,
    ShopOrderStatus.DELIVERED
  )
  val currentIdx = steps.indexOf(status).coerceAtLeast(0)

  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
    steps.forEachIndexed { idx, step ->
      val done = idx <= currentIdx
      Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
        Box(
          modifier = Modifier
            .size(22.dp)
            .clip(CircleShape)
            .background(if (done) SuccessGreen else MaterialTheme.colorScheme.surfaceVariant),
          contentAlignment = Alignment.Center
        ) {
          Icon(
            imageVector = if (done) Icons.Default.Check else Icons.Default.RadioButtonUnchecked,
            contentDescription = step.display,
            tint = if (done) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(14.dp)
          )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text = step.display,
          style = MaterialTheme.typography.labelSmall.copy(fontWeight = if (done) FontWeight.Bold else FontWeight.Normal),
          color = if (done) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
        )
      }
    }
  }
}
