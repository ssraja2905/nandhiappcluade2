package com.example.ui.screens.shop

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.model.CartItem
import com.example.data.model.Product
import com.example.data.model.formatInr
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.WarningAmber
import com.example.ui.viewmodel.ShopViewModel

@Composable
fun ShopCartScreen(
  shopViewModel: ShopViewModel,
  onNavigateBack: () -> Unit,
  onOpenProductDetail: (String) -> Unit,
  onProceedToCheckout: () -> Unit,
  modifier: Modifier = Modifier
) {
  BackHandler { onNavigateBack() }

  val userCart by shopViewModel.userCart.collectAsState()
  val products by shopViewModel.products.collectAsState()
  val pricingPreview by shopViewModel.pricingPreview.collectAsState()
  val isCalculatingPrice by shopViewModel.isCalculatingPrice.collectAsState()
  val couponStatus by shopViewModel.couponStatus.collectAsState()
  val deliveryMethod by shopViewModel.selectedDeliveryMethod.collectAsState()

  val activeCartItems = remember(userCart.items) { userCart.items.filter { !it.savedForLater } }
  val savedForLaterItems = remember(userCart.items) { userCart.items.filter { it.savedForLater } }

  var couponInput by remember(userCart.couponCode) { mutableStateOf(userCart.couponCode.orEmpty()) }
  var pendingRemoveItem by remember { mutableStateOf<CartItem?>(null) }

  LaunchedEffect(activeCartItems, userCart.couponCode, deliveryMethod) {
    shopViewModel.refreshServerPricing(activeCartItems, userCart.couponCode, deliveryMethod)
  }

  // Detect price or availability changes since item was added to cart
  val changeAlerts = remember(activeCartItems, products) {
    activeCartItems.mapNotNull { item ->
      val p = products.firstOrNull { it.id == item.productId }
      val snap = item.addedPriceSnapshot
      when {
        p == null || !p.isInStock -> "${p?.name ?: "An item"} is out of stock or unavailable."
        snap != null && snap > 0.0 && kotlin.math.abs(p.price - snap) > 0.5 ->
          "Price updated for ${p.name}: ${formatInr(snap)} → ${formatInr(p.price)}."
        item.quantity > p.stockQty -> "Only ${p.stockQty} left for ${p.name}."
        else -> null
      }
    }
  }
  val hasBlockingOos = remember(activeCartItems, products) {
    activeCartItems.any { item ->
      val p = products.firstOrNull { it.id == item.productId }
      p == null || !p.isInStock || item.quantity > p.stockQty
    }
  }

  Scaffold(
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    topBar = {
      ShopScreenTopBar(
        title = "Shopping Cart",
        onBack = onNavigateBack
      )
    },
    bottomBar = {
      if (activeCartItems.isNotEmpty()) {
        Surface(
          color = MaterialTheme.colorScheme.surface,
          tonalElevation = 4.dp,
          shadowElevation = 6.dp,
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .navigationBarsPadding()
              .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Column {
              Text("Total (Server Verified)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
              Text(
                text = formatInr(pricingPreview.totalAmount),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black)
              )
            }
            Button(
              onClick = onProceedToCheckout,
              enabled = !isCalculatingPrice && !hasBlockingOos && pricingPreview.totalAmount > 0.0,
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.height(50.dp).testTag("cart_proceed_to_checkout_button")
            ) {
              Text("Proceed to Checkout", fontWeight = FontWeight.Bold)
            }
          }
        }
      }
    }
  ) { innerPadding ->
    if (activeCartItems.isEmpty() && savedForLaterItems.isEmpty()) {
      Box(
        modifier = modifier
          .fillMaxSize()
          .padding(innerPadding)
          .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center
      ) {
        ShopEmptyProductsState(
          subtitle = "Your cart is empty. Browse automotive parts, lubricants and accessories to add items.",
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
      if (changeAlerts.isNotEmpty()) {
        item {
          Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f)),
            border = BorderStroke(1.dp, WarningAmber),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().testTag("cart_price_stock_alert")
          ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Default.Info, contentDescription = null, tint = WarningAmber, modifier = Modifier.size(18.dp))
                Text("Cart Update Notice", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
              }
              changeAlerts.forEach { msg ->
                Text(msg, style = MaterialTheme.typography.bodySmall)
              }
            }
          }
        }
      }

      items(activeCartItems, key = { "active_${it.productId}_${it.variant}" }) { item ->
        val product = products.firstOrNull { it.id == item.productId }
        CartLineItemCard(
          item = item,
          product = product,
          isSavedSection = false,
          onOpenProduct = { onOpenProductDetail(item.productId) },
          onUpdateQty = { newQty -> shopViewModel.updateCartQty(item.productId, item.variant, newQty) },
          onToggleSaveForLater = { shopViewModel.toggleSaveForLater(item.productId, item.variant) },
          onRequestRemove = { pendingRemoveItem = item }
        )
      }

      if (activeCartItems.isNotEmpty()) {
        // Coupon Code Card
        item {
          Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth()
          ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Text("Apply Coupon Code", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
              ) {
                OutlinedTextField(
                  value = couponInput,
                  onValueChange = { couponInput = it.uppercase() },
                  label = { Text("Coupon code") },
                  singleLine = true,
                  modifier = Modifier.weight(1f).testTag("cart_coupon_input")
                )
                if (!userCart.couponCode.isNullOrBlank()) {
                  OutlinedButton(
                    onClick = { shopViewModel.removeCoupon() },
                    modifier = Modifier.height(50.dp).testTag("cart_remove_coupon_button")
                  ) {
                    Text("Remove")
                  }
                } else {
                  Button(
                    onClick = { shopViewModel.applyCoupon(couponInput) },
                    enabled = couponInput.isNotBlank() && !isCalculatingPrice,
                    modifier = Modifier.height(50.dp).testTag("cart_apply_coupon_button")
                  ) {
                    Text("Apply")
                  }
                }
              }
              if (!couponStatus.isNullOrBlank()) {
                Text(
                  text = couponStatus!!,
                  style = MaterialTheme.typography.bodySmall,
                  color = if (couponStatus!!.contains("applied", ignoreCase = true)) SuccessGreen else ErrorRed
                )
              }
            }
          }
        }

        // Server Price Breakdown Card
        item {
          ServerPricingBreakdownCard(
            subtotal = pricingPreview.subtotal,
            discount = pricingPreview.discountAmount,
            cgstTotal = pricingPreview.cgstAmount,
            sgstTotal = pricingPreview.sgstAmount,
            deliveryCharge = pricingPreview.deliveryCharge,
            total = pricingPreview.totalAmount,
            isCalculating = isCalculatingPrice
          )
        }
      }

      if (savedForLaterItems.isNotEmpty()) {
        item {
          Text(
            "Saved for Later (${savedForLaterItems.size})",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            modifier = Modifier.padding(top = 6.dp)
          )
        }
        items(savedForLaterItems, key = { "saved_${it.productId}_${it.variant}" }) { item ->
          val product = products.firstOrNull { it.id == item.productId }
          CartLineItemCard(
            item = item,
            product = product,
            isSavedSection = true,
            onOpenProduct = { onOpenProductDetail(item.productId) },
            onUpdateQty = { newQty -> shopViewModel.updateCartQty(item.productId, item.variant, newQty) },
            onToggleSaveForLater = { shopViewModel.toggleSaveForLater(item.productId, item.variant) },
            onRequestRemove = { pendingRemoveItem = item }
          )
        }
      }
    }
  }

  pendingRemoveItem?.let { target ->
    val pName = products.firstOrNull { it.id == target.productId }?.name ?: "this item"
    AlertDialog(
      onDismissRequest = { pendingRemoveItem = null },
      title = { Text("Remove from Cart?", fontWeight = FontWeight.Bold) },
      text = { Text("Remove $pName from your cart?") },
      confirmButton = {
        Button(
          onClick = {
            shopViewModel.removeFromCart(target.productId, target.variant)
            pendingRemoveItem = null
          },
          colors = ButtonDefaults.buttonColors(containerColor = ErrorRed)
        ) {
          Text("Remove")
        }
      },
      dismissButton = {
        TextButton(onClick = { pendingRemoveItem = null }) { Text("Cancel") }
      }
    )
  }
}

@Composable
private fun CartLineItemCard(
  item: CartItem,
  product: Product?,
  isSavedSection: Boolean,
  onOpenProduct: () -> Unit,
  onUpdateQty: (Int) -> Unit,
  onToggleSaveForLater: () -> Unit,
  onRequestRemove: () -> Unit
) {
  Card(
    shape = RoundedCornerShape(14.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    onClick = onOpenProduct,
    modifier = Modifier.fillMaxWidth()
  ) {
    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(
          modifier = Modifier
            .size(74.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
          contentAlignment = Alignment.Center
        ) {
          val img = product?.thumbnailUrl?.ifBlank { product.primaryImageUrl }.orEmpty()
          if (img.isNotBlank()) {
            AsyncImage(
              model = img,
              contentDescription = product?.name ?: "Product",
              contentScale = ContentScale.Crop,
              modifier = Modifier.fillMaxSize()
            )
          } else {
            Icon(Icons.Default.BuildCircle, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
          }
        }

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(
            text = product?.name ?: "Unavailable Product",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
          )
          if (item.variant.isNotBlank()) {
            Text(
              text = "Variant: ${item.variant}",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
          val unitPrice = product?.price ?: (item.addedPriceSnapshot ?: 0.0)
          Text(
            text = "${formatInr(unitPrice)} × ${item.quantity} = ${formatInr(unitPrice * item.quantity)}",
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.primary
          )
          if (product != null && !product.isInStock) {
            Text("Out of stock", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = ErrorRed)
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        if (!isSavedSection && product != null) {
          val maxCap = minOf(product.stockQty.coerceAtLeast(1), product.maxOrderQuantity.coerceAtLeast(1))
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedIconButton(
              onClick = { if (item.quantity > 1) onUpdateQty(item.quantity - 1) else onRequestRemove() },
              modifier = Modifier.size(48.dp)
            ) {
              Icon(Icons.Default.Remove, contentDescription = "Decrease quantity")
            }
            Text(item.quantity.toString(), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
            OutlinedIconButton(
              onClick = { if (item.quantity < maxCap) onUpdateQty(item.quantity + 1) },
              enabled = item.quantity < maxCap,
              modifier = Modifier.size(48.dp)
            ) {
              Icon(Icons.Default.Add, contentDescription = "Increase quantity")
            }
          }
        } else {
          Spacer(modifier = Modifier.width(1.dp))
        }

        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
          TextButton(onClick = onToggleSaveForLater, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(if (isSavedSection) "Move to Cart" else "Save for later")
          }
          TextButton(onClick = onRequestRemove, modifier = Modifier.heightIn(min = 48.dp)) {
            Text("Remove", color = ErrorRed)
          }
        }
      }
    }
  }
}

@Composable
fun ServerPricingBreakdownCard(
  subtotal: Double,
  discount: Double,
  cgstTotal: Double,
  sgstTotal: Double,
  deliveryCharge: Double,
  total: Double,
  isCalculating: Boolean,
  modifier: Modifier = Modifier
) {
  Card(
    shape = RoundedCornerShape(14.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    modifier = modifier.fillMaxWidth()
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text("Price Details (Server Verified)", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
        if (isCalculating) {
          CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
        }
      }
      PriceBreakdownRow("Taxable Subtotal", formatInr(subtotal))
      if (discount > 0.0) {
        PriceBreakdownRow("Coupon Discount", "-${formatInr(discount)}", highlightColor = SuccessGreen)
      }
      PriceBreakdownRow("CGST", formatInr(cgstTotal))
      PriceBreakdownRow("SGST", formatInr(sgstTotal))
      PriceBreakdownRow(
        "Delivery Charge",
        if (deliveryCharge == 0.0) "FREE" else formatInr(deliveryCharge),
        highlightColor = if (deliveryCharge == 0.0) SuccessGreen else null
      )
      HorizontalDivider(color = MaterialTheme.colorScheme.outline)
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        Text("Total Payable", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold))
        Text(
          formatInr(total),
          style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
          color = MaterialTheme.colorScheme.primary
        )
      }
    }
  }
}

@Composable
private fun PriceBreakdownRow(
  label: String,
  value: String,
  highlightColor: androidx.compose.ui.graphics.Color? = null
) {
  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
    Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(
      value,
      style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
      color = highlightColor ?: MaterialTheme.colorScheme.onSurface
    )
  }
}
