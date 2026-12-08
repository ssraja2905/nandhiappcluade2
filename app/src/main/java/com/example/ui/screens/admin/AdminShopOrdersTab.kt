package com.example.ui.screens.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AdminShopOrdersTab(
  shopViewModel: ShopViewModel,
  modifier: Modifier = Modifier,
  sellerWorkshopId: String? = null
) {
  val allOrders by shopViewModel.shopOrders.collectAsState()
  val allProducts by shopViewModel.products.collectAsState()
  val productsById = remember(allProducts) { allProducts.associateBy { it.id } }
  val orders = remember(allOrders, productsById, sellerWorkshopId) {
    if (sellerWorkshopId.isNullOrBlank()) allOrders
    else allOrders.filter { order ->
      order.items.any { item ->
        item.workshopId == sellerWorkshopId || productsById[item.productId]?.workshopId == sellerWorkshopId
      }
    }
  }
  var statusFilter by remember { mutableStateOf<ShopOrderStatus?>(null) }
  var actionFeedback by remember { mutableStateOf<String?>(null) }

  val filtered = remember(orders, statusFilter) {
    if (statusFilter == null) orders else orders.filter { it.status == statusFilter }
  }

  LazyColumn(
    modifier = modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp)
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

    item {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Customer Shop Orders (${orders.size})", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          FilterChip(selected = statusFilter == null, onClick = { statusFilter = null }, label = { Text("All (${orders.size})") })
          listOf(
            ShopOrderStatus.PLACED,
            ShopOrderStatus.CONFIRMED,
            ShopOrderStatus.PACKED,
            ShopOrderStatus.SHIPPED,
            ShopOrderStatus.DELIVERED,
            ShopOrderStatus.CANCELLED
          ).forEach { st ->
            FilterChip(
              selected = statusFilter == st,
              onClick = { statusFilter = if (statusFilter == st) null else st },
              label = { Text(st.display) }
            )
          }
        }
      }
    }

    if (filtered.isEmpty()) {
      item {
        Card(
          shape = RoundedCornerShape(14.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
          modifier = Modifier.fillMaxWidth()
        ) {
          Box(modifier = Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
            Text("No shop orders in this status.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
        }
      }
    } else {
      items(filtered, key = { it.id }) { order ->
        AdminShopOrderCard(
          order = order,
          onAdvanceStatus = { nextStatus ->
            val note = if (sellerWorkshopId.isNullOrBlank()) "Updated by Admin" else "Updated by Workshop Partner"
            shopViewModel.updateOrderStatus(order.id, nextStatus, note) { res ->
              actionFeedback = res.fold(
                onSuccess = { "Order ${order.orderNumber} moved to ${nextStatus.display}" },
                onFailure = { it.localizedMessage ?: "Failed to update order status" }
              )
            }
          }
        )
      }
    }
  }
}

@Composable
private fun AdminShopOrderCard(
  order: ShopOrder,
  onAdvanceStatus: (ShopOrderStatus) -> Unit
) {
  val dateStr = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date(order.createdAtMs))
  val nextStatus = when (order.status) {
    ShopOrderStatus.PLACED -> ShopOrderStatus.CONFIRMED
    ShopOrderStatus.CONFIRMED -> ShopOrderStatus.PACKED
    ShopOrderStatus.PACKED -> ShopOrderStatus.SHIPPED
    ShopOrderStatus.SHIPPED -> ShopOrderStatus.DELIVERED
    else -> null
  }

  Card(
    shape = RoundedCornerShape(14.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    modifier = Modifier.fillMaxWidth().testTag("admin_shop_order_card_${order.id}")
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Column {
          Text(order.orderNumber.ifBlank { order.id }, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
          Text("${order.customerName} • $dateStr", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(formatInr(order.totalAmount), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold), color = MaterialTheme.colorScheme.primary)
      }

      Text(
        order.items.joinToString("\n") { "• ${it.name} (${it.productCode}) ×${it.quantity} = ${formatInr(it.lineTotal)}" },
        style = MaterialTheme.typography.bodySmall
      )

      order.deliveryAddress?.let { addr ->
        Text(
          "Ship to: ${addr.recipientName} (${addr.phone}) — ${addr.formattedFull()}",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text(
          "Status: ${order.status.display} • Payment: ${order.paymentStatus.display}",
          style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
          color = when (order.status) {
            ShopOrderStatus.DELIVERED -> SuccessGreen
            ShopOrderStatus.CANCELLED, ShopOrderStatus.RETURNED -> ErrorRed
            else -> WarningAmber
          }
        )
        if (nextStatus != null) {
          Button(
            onClick = { onAdvanceStatus(nextStatus) },
            modifier = Modifier.heightIn(min = 48.dp)
          ) {
            Icon(Icons.Default.LocalShipping, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Mark ${nextStatus.display}", fontWeight = FontWeight.Bold)
          }
        }
      }
    }
  }
}
