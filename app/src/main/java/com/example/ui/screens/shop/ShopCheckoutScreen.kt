package com.example.ui.screens.shop

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.MainActivity
import com.example.data.model.*
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.SuccessGreen
import com.example.ui.viewmodel.ShopViewModel

@Composable
fun ShopCheckoutScreen(
  shopViewModel: ShopViewModel,
  buyNowItem: CartItem?,
  customerName: String,
  customerPhone: String,
  customerEmail: String,
  onNavigateBack: () -> Unit,
  onOrderConfirmed: (orderId: String, orderNumber: String, amount: Double) -> Unit = { _, _, _ -> },
  onOrderFailedScreen: (orderId: String, message: String) -> Unit,
  modifier: Modifier = Modifier
) {
  BackHandler { onNavigateBack() }
  val context = LocalContext.current

  val userCart by shopViewModel.userCart.collectAsState()
  val addresses by shopViewModel.addresses.collectAsState()
  val selectedAddressId by shopViewModel.selectedAddressId.collectAsState()
  val deliveryMethod by shopViewModel.selectedDeliveryMethod.collectAsState()
  val shopConfig by shopViewModel.shopConfig.collectAsState()
  val pricingPreview by shopViewModel.pricingPreview.collectAsState()
  val isCalculatingPrice by shopViewModel.isCalculatingPrice.collectAsState()
  val products by shopViewModel.products.collectAsState()

  val checkoutItems = remember(buyNowItem, userCart.items) {
    if (buyNowItem != null) listOf(buyNowItem)
    else userCart.items.filter { !it.savedForLater }
  }
  val effectiveCoupon = if (buyNowItem != null) null else userCart.couponCode

  val selectedAddress = remember(addresses, selectedAddressId) {
    addresses.firstOrNull { it.id == selectedAddressId }
      ?: addresses.firstOrNull { it.isDefault }
      ?: addresses.firstOrNull()
  }

  LaunchedEffect(checkoutItems, effectiveCoupon, deliveryMethod) {
    shopViewModel.refreshServerPricing(checkoutItems, effectiveCoupon, deliveryMethod)
  }

  var showAddressDialog by remember { mutableStateOf(false) }
  var editingAddress by remember { mutableStateOf<DeliveryAddress?>(null) }
  var isPlacingOrder by remember { mutableStateOf(false) }
  var checkoutError by remember { mutableStateOf<String?>(null) }

  Scaffold(
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    topBar = {
      ShopScreenTopBar(
        title = "Checkout",
        onBack = onNavigateBack
      )
    },
    bottomBar = {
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
            Text("Payable Total", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(formatInr(pricingPreview.totalAmount), style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black))
          }
          Button(
            onClick = {
              val addr = selectedAddress
              if (addr == null) {
                checkoutError = "Please add and select a delivery address."
                return@Button
              }
              if (checkoutItems.isEmpty()) {
                checkoutError = "No items selected for checkout."
                return@Button
              }
              isPlacingOrder = true
              checkoutError = null
              shopViewModel.createOrderForCheckout(
                items = checkoutItems,
                couponCode = effectiveCoupon,
                deliveryMethod = deliveryMethod,
                address = addr,
                customerName = customerName,
                customerPhone = customerPhone,
                customerEmail = customerEmail
              ) { result ->
                isPlacingOrder = false
                result.fold(
                  onSuccess = { initRes ->
                    val shouldUseRazorpay = initRes.razorpayOrderId.isNotBlank() &&
                      initRes.keyId.isNotBlank() &&
                      initRes.keyId != "rzp_test_placeholder_key"
                    val activity = context as? MainActivity
                    if (shouldUseRazorpay && activity != null) {
                      activity.startShopRazorpayCheckout(
                        shopOrderId = initRes.shopOrderId,
                        orderNumber = initRes.orderNumber,
                        razorpayOrderId = initRes.razorpayOrderId,
                        amount = initRes.amount,
                        keyId = initRes.keyId,
                        customerName = addr.recipientName.ifBlank { customerName },
                        customerPhone = addr.phone.ifBlank { customerPhone },
                        customerEmail = customerEmail
                      )
                    } else {
                      // Firestore-native validated order created in /shopOrders/{orderId}
                      onOrderConfirmed(initRes.shopOrderId, initRes.orderNumber, initRes.amount)
                    }
                  },
                  onFailure = { err ->
                    checkoutError = err.localizedMessage ?: "Unable to create order."
                  }
                )
              }
            },
            enabled = !isPlacingOrder && !isCalculatingPrice && checkoutItems.isNotEmpty() && pricingPreview.totalAmount > 0.0,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.height(50.dp).testTag("checkout_pay_button")
          ) {
            if (isPlacingOrder) {
              CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
              Spacer(modifier = Modifier.width(8.dp))
            }
            Text(if (isPlacingOrder) "Creating Order..." else "Pay & Place Order", fontWeight = FontWeight.Bold)
          }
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
      verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
      if (checkoutError != null) {
        item {
          Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f)),
            border = BorderStroke(1.dp, ErrorRed),
            shape = RoundedCornerShape(12.dp)
          ) {
            Row(modifier = Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
              Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = ErrorRed)
              Text(checkoutError!!, style = MaterialTheme.typography.bodySmall)
            }
          }
        }
      }

      // 1. Delivery Address Section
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
              Text("Delivery Address", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
              TextButton(
                onClick = {
                  editingAddress = null
                  showAddressDialog = true
                },
                modifier = Modifier.heightIn(min = 48.dp).testTag("checkout_add_address_button")
              ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Add New")
              }
            }

            if (addresses.isEmpty()) {
              Text(
                "No delivery address saved yet. Tap Add New to continue.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
            } else {
              addresses.forEach { addr ->
                val isSelected = selectedAddress?.id == addr.id
                Surface(
                  shape = RoundedCornerShape(12.dp),
                  color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                  else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                  border = BorderStroke(
                    width = if (isSelected) 1.5.dp else 1.dp,
                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                  ),
                  modifier = Modifier
                    .fillMaxWidth()
                    .clickable { shopViewModel.selectDeliveryAddress(addr.id) }
                ) {
                  Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.Top
                  ) {
                    RadioButton(
                      selected = isSelected,
                      onClick = { shopViewModel.selectDeliveryAddress(addr.id) }
                    )
                    Column(modifier = Modifier.weight(1f)) {
                      Text(
                        "${addr.recipientName} (${addr.label})",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold)
                      )
                      Text(addr.formattedFull(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                      Text("Phone: ${addr.phone}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(
                      onClick = {
                        editingAddress = addr
                        showAddressDialog = true
                      },
                      modifier = Modifier.size(48.dp)
                    ) {
                      Icon(Icons.Default.Edit, contentDescription = "Edit Address", modifier = Modifier.size(18.dp))
                    }
                  }
                }
              }
            }
          }
        }
      }

      // 2. Delivery Method
      item {
        Card(
          shape = RoundedCornerShape(16.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Delivery Speed", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
            ShopDeliveryMethod.entries.forEach { method ->
              val selected = deliveryMethod == method
              val subtitle = if (method == ShopDeliveryMethod.STANDARD) {
                "ETA ${shopConfig.standardDeliveryEta} • Free above ${formatInr(shopConfig.freeDeliveryThreshold)}, else ${formatInr(shopConfig.standardDeliveryCharge)}"
              } else {
                "ETA ${shopConfig.expressDeliveryEta} • Priority ${formatInr(shopConfig.expressDeliveryCharge)}"
              }
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
                modifier = Modifier
                  .fillMaxWidth()
                  .clickable { shopViewModel.selectDeliveryMethod(method, checkoutItems) }
              ) {
                Row(
                  modifier = Modifier.padding(12.dp),
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  RadioButton(
                    selected = selected,
                    onClick = { shopViewModel.selectDeliveryMethod(method, checkoutItems) }
                  )
                  Spacer(modifier = Modifier.width(6.dp))
                  Column {
                    Text(method.title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold))
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                  }
                }
              }
            }
          }
        }
      }

      // 3. Items Summary
      item {
        Card(
          shape = RoundedCornerShape(16.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Order Items (${checkoutItems.sumOf { it.quantity }})", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
            checkoutItems.forEach { item ->
              val p = products.firstOrNull { it.id == item.productId }
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
              ) {
                Text(
                  "${p?.name ?: "Product"} × ${item.quantity}",
                  style = MaterialTheme.typography.bodySmall,
                  modifier = Modifier.weight(1f)
                )
                Text(
                  formatInr((p?.price ?: (item.addedPriceSnapshot ?: 0.0)) * item.quantity),
                  style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold)
                )
              }
            }
          }
        }
      }

      // 4. Server Pricing Breakdown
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
  }

  if (showAddressDialog) {
    AddressFormDialog(
      initial = editingAddress,
      defaultName = customerName,
      defaultPhone = customerPhone,
      onDismiss = { showAddressDialog = false },
      onSave = { address ->
        shopViewModel.saveDeliveryAddress(address) { res ->
          if (res.isSuccess) showAddressDialog = false
          else checkoutError = res.exceptionOrNull()?.localizedMessage ?: "Unable to save address"
        }
      }
    )
  }
}

@Composable
private fun AddressFormDialog(
  initial: DeliveryAddress?,
  defaultName: String,
  defaultPhone: String,
  onDismiss: () -> Unit,
  onSave: (DeliveryAddress) -> Unit
) {
  var label by remember(initial) { mutableStateOf(initial?.label ?: "Home") }
  var fullName by remember(initial) { mutableStateOf(initial?.recipientName ?: defaultName) }
  var phone by remember(initial) { mutableStateOf(initial?.phone ?: defaultPhone.filter { it.isDigit() }.takeLast(10)) }
  var line1 by remember(initial) { mutableStateOf(initial?.line1.orEmpty()) }
  var line2 by remember(initial) { mutableStateOf(initial?.line2.orEmpty()) }
  var landmark by remember(initial) { mutableStateOf(initial?.landmark.orEmpty()) }
  var city by remember(initial) { mutableStateOf(initial?.city.orEmpty()) }
  var state by remember(initial) { mutableStateOf(initial?.state ?: "Tamil Nadu") }
  var pincode by remember(initial) { mutableStateOf(initial?.pincode.orEmpty()) }
  var isDefault by remember(initial) { mutableStateOf(initial?.isDefault ?: true) }
  var formError by remember { mutableStateOf<String?>(null) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(if (initial == null) "Add Delivery Address" else "Edit Delivery Address", fontWeight = FontWeight.Bold) },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .imePadding(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          listOf("Home", "Workshop", "Office").forEach { tag ->
            FilterChip(selected = label == tag, onClick = { label = tag }, label = { Text(tag) })
          }
        }
        OutlinedTextField(value = fullName, onValueChange = { fullName = it }, label = { Text("Recipient Name*") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(
          value = phone,
          onValueChange = { phone = it.filter { ch -> ch.isDigit() }.take(10) },
          label = { Text("10-digit Mobile Number*") },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
          singleLine = true,
          modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(value = line1, onValueChange = { line1 = it }, label = { Text("Flat / House / Street*") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = line2, onValueChange = { line2 = it }, label = { Text("Area / Locality") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = landmark, onValueChange = { landmark = it }, label = { Text("Landmark (Optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(value = city, onValueChange = { city = it }, label = { Text("City*") }, singleLine = true, modifier = Modifier.weight(1f))
          OutlinedTextField(
            value = pincode,
            onValueChange = { pincode = it.filter { ch -> ch.isDigit() }.take(6) },
            label = { Text("Pincode*") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.weight(1f)
          )
        }
        OutlinedTextField(value = state, onValueChange = { state = it }, label = { Text("State*") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Text("Set as default address", style = MaterialTheme.typography.bodySmall)
          Switch(checked = isDefault, onCheckedChange = { isDefault = it })
        }
        if (formError != null) {
          Text(formError!!, style = MaterialTheme.typography.bodySmall, color = ErrorRed)
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val cleanPhone = phone.filter { it.isDigit() }
          when {
            fullName.isBlank() -> formError = "Enter recipient name"
            cleanPhone.length != 10 -> formError = "Enter valid 10-digit mobile number"
            line1.isBlank() -> formError = "Enter street / building address"
            city.isBlank() -> formError = "Enter city"
            !pincode.matches(Regex("^\\d{6}$")) -> formError = "Enter valid 6-digit Indian pincode"
            else -> {
              onSave(
                DeliveryAddress(
                  id = initial?.id.orEmpty(),
                  label = label,
                  recipientName = fullName.trim(),
                  phone = cleanPhone,
                  line1 = line1.trim(),
                  line2 = line2.trim(),
                  landmark = landmark.trim(),
                  city = city.trim(),
                  state = state.trim().ifBlank { "Tamil Nadu" },
                  pincode = pincode.trim(),
                  isDefault = isDefault
                )
              )
            }
          }
        }
      ) {
        Text("Save Address")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
    }
  )
}

@Composable
fun ShopPaymentSuccessScreen(
  orderId: String,
  orderNumber: String,
  amount: Double,
  onViewOrder: (String) -> Unit,
  onContinueShopping: () -> Unit
) {
  BackHandler { onContinueShopping() }
  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background)
      .padding(24.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center
  ) {
    Box(
      modifier = Modifier
        .size(84.dp)
        .clip(CircleShape)
        .background(SuccessGreen.copy(alpha = 0.16f)),
      contentAlignment = Alignment.Center
    ) {
      Icon(Icons.Default.CheckCircle, contentDescription = "Payment Successful", tint = SuccessGreen, modifier = Modifier.size(52.dp))
    }
    Spacer(modifier = Modifier.height(18.dp))
    Text("Order Confirmed!", style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Black))
    Spacer(modifier = Modifier.height(6.dp))
    Text(
      "Order #${orderNumber.ifBlank { orderId }} • ${formatInr(amount)} paid",
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Spacer(modifier = Modifier.height(24.dp))
    Button(
      onClick = { onViewOrder(orderId) },
      modifier = Modifier.fillMaxWidth().height(50.dp).testTag("payment_success_view_order")
    ) {
      Text("View Order & Invoice", fontWeight = FontWeight.Bold)
    }
    Spacer(modifier = Modifier.height(10.dp))
    OutlinedButton(
      onClick = onContinueShopping,
      modifier = Modifier.fillMaxWidth().height(50.dp)
    ) {
      Text("Continue Shopping", fontWeight = FontWeight.Bold)
    }
  }
}

@Composable
fun ShopPaymentFailureScreen(
  errorMessage: String,
  onRetryPayment: () -> Unit,
  onBackToShop: () -> Unit
) {
  BackHandler { onBackToShop() }
  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background)
      .padding(24.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center
  ) {
    Box(
      modifier = Modifier
        .size(84.dp)
        .clip(CircleShape)
        .background(ErrorRed.copy(alpha = 0.16f)),
      contentAlignment = Alignment.Center
    ) {
      Icon(Icons.Default.ErrorOutline, contentDescription = "Payment Failed", tint = ErrorRed, modifier = Modifier.size(52.dp))
    }
    Spacer(modifier = Modifier.height(18.dp))
    Text("Payment Failed", style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Black))
    Spacer(modifier = Modifier.height(6.dp))
    Text(errorMessage, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(modifier = Modifier.height(24.dp))
    Button(
      onClick = onRetryPayment,
      modifier = Modifier.fillMaxWidth().height(50.dp).testTag("payment_failure_retry_button")
    ) {
      Text("Retry Payment", fontWeight = FontWeight.Bold)
    }
    Spacer(modifier = Modifier.height(10.dp))
    OutlinedButton(
      onClick = onBackToShop,
      modifier = Modifier.fillMaxWidth().height(50.dp)
    ) {
      Text("Back to Shop", fontWeight = FontWeight.Bold)
    }
  }
}
