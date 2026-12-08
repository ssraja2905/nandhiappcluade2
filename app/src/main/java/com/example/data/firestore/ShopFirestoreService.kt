package com.example.data.firestore

import com.example.data.model.CartItem
import com.example.data.model.DeliveryAddress
import com.example.data.model.Product
import com.example.data.model.ProductStatus
import com.example.data.model.ShopConfig
import com.example.data.model.ShopDeliveryMethod
import com.example.data.model.ShopInvoice
import com.example.data.model.ShopOrder
import com.example.data.model.ShopOrderInitResult
import com.example.data.model.ShopOrderItem
import com.example.data.model.ShopOrderStatus
import com.example.data.model.ShopOrderTimelineEntry
import com.example.data.model.ShopPaymentStatus
import com.example.data.model.ShopPricingPreview
import com.example.data.model.UserCart
import com.example.data.repository.toProductOrNull
import com.example.data.repository.toShopOrderOrNull
import com.example.data.repository.toUserCartOrNull
import com.example.data.repository.toFirestoreMap
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.math.round

// Firestore access for shop products, user carts, orders, and service bookings.
class ShopFirestoreService(
  private val db: FirebaseFirestore,
  private val auth: FirebaseAuth = Firebase.auth
) {

  private fun requireSignedInUid(): String =
    auth.currentUser?.uid?.takeIf { it.isNotBlank() }
      ?: throw SecurityException("Authentication required. Please sign in with Google first.")

  // Active products feed

  fun observeActiveProducts(): Flow<List<Product>> = callbackFlow {
    val path = FirestoreCollections.PRODUCTS
    val registration = db.collection(FirestoreCollections.PRODUCTS)
      .whereEqualTo("status", ProductStatus.ACTIVE.wireValue)
      .addSnapshotListener { snapshot, error ->
        if (error != null) {
          handleFirestoreError(error, OperationType.LIST, path, auth)
          close(error)
          return@addSnapshotListener
        }
        val items = snapshot?.documents
          ?.mapNotNull { it.toProductOrNull() }
          ?.filter { it.status == ProductStatus.ACTIVE }
          ?.sortedByDescending { it.updatedAtMs }
          ?: emptyList()
        trySend(items)
      }
    awaitClose { registration.remove() }
  }

  suspend fun getActiveProductById(productId: String): Result<Product?> {
    val path = FirestoreCollections.productPath(productId)
    return try {
      FirestoreSchemaValidator.requireValidId(productId, "productId")
      val snap = db.collection(FirestoreCollections.PRODUCTS).document(productId).get().await()
      if (!snap.exists()) return Result.success(null)
      val product = snap.toProductOrNull()
      if (product?.status == ProductStatus.ACTIVE) Result.success(product) else Result.success(null)
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.GET, path, auth)
      Result.failure(e)
    }
  }

  // User cart (/carts/{uid})

  fun observeUserCart(uid: String): Flow<UserCart> = callbackFlow {
    val path = FirestoreCollections.cartPath(uid)
    val signedInUid = auth.currentUser?.uid
    if (signedInUid.isNullOrBlank() || signedInUid != uid) {
      val err = SecurityException("Cart isolation violation: authenticated user does not match /carts/$uid")
      handleFirestoreError(err, OperationType.GET, path, auth)
      close(err)
      return@callbackFlow
    }
    val registration = db.collection(FirestoreCollections.CARTS)
      .document(uid)
      .addSnapshotListener { snapshot, error ->
        if (error != null) {
          handleFirestoreError(error, OperationType.GET, path, auth)
          close(error)
          return@addSnapshotListener
        }
        val cart = if (snapshot != null && snapshot.exists()) {
          snapshot.toUserCartOrNull(uid)
        } else {
          UserCart(uid = uid)
        }
        trySend(cart)
      }
    awaitClose { registration.remove() }
  }

  suspend fun saveUserCart(cart: UserCart): Result<Unit> {
    val path = FirestoreCollections.cartPath(cart.uid)
    return try {
      val signedInUid = requireSignedInUid()
      if (signedInUid != cart.uid) {
        throw SecurityException("Access denied: cannot modify another user's cart.")
      }
      FirestoreSchemaValidator.requireValidId(cart.uid, "uid")
      require(cart.items.size <= 50) { "Cart cannot contain more than 50 items." }
      db.collection(FirestoreCollections.CARTS)
        .document(signedInUid)
        .set(cart.copy(uid = signedInUid).toFirestoreMap())
        .await()
      Result.success(Unit)
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, path, auth)
      Result.failure(e)
    }
  }

  // Pricing preview and checkout (/shopOrders)

  suspend fun calculateValidatedPricing(
    items: List<CartItem>,
    couponCode: String?,
    deliveryMethod: ShopDeliveryMethod,
    config: ShopConfig,
    cachedProducts: List<Product> = emptyList()
  ): Result<ShopPricingPreview> {
    if (items.isEmpty()) return Result.success(ShopPricingPreview())
    return try {
      val resolved = resolveAndValidateLineItems(items, cachedProducts, enforceStock = false)
      val pricing = computeOrderTotals(resolved, couponCode, deliveryMethod, config)
      Result.success(pricing.preview)
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  suspend fun checkoutAndCreateOrder(
    items: List<CartItem>,
    couponCode: String?,
    deliveryMethod: ShopDeliveryMethod,
    address: DeliveryAddress,
    customerName: String,
    customerPhone: String,
    customerEmail: String,
    config: ShopConfig,
    currentCart: UserCart,
    cachedProducts: List<Product> = emptyList()
  ): Result<ShopOrderInitResult> {
    val orderId = "ord_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}"
    val path = FirestoreCollections.shopOrderPath(orderId)
    return try {
      val uid = requireSignedInUid()
      require(items.isNotEmpty()) { "Your cart has no items selected for checkout." }
      require(items.size <= 50) { "A single order cannot exceed 50 line items." }

      val lineItems = resolveAndValidateLineItems(items, cachedProducts, enforceStock = true)
      val totals = computeOrderTotals(lineItems, couponCode, deliveryMethod, config)

      val orderNumber = "NSH-${(100000..999999).random()}"
      val invoiceNumber = "INV-${SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())}-${orderNumber.takeLast(4)}"
      val isoNow = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).format(Date())

      val order = ShopOrder(
        id = orderId,
        orderNumber = orderNumber,
        customerId = uid,
        customerName = customerName.ifBlank { address.recipientName.ifBlank { "Customer" } },
        customerPhone = customerPhone.ifBlank { address.phone },
        customerEmail = customerEmail,
        items = lineItems,
        subtotal = totals.preview.subtotal,
        taxableAmount = totals.taxableAmount,
        discountAmount = totals.preview.discountAmount,
        couponCode = totals.preview.couponCode,
        gstAmount = totals.preview.gstAmount,
        cgstAmount = totals.preview.cgstAmount,
        sgstAmount = totals.preview.sgstAmount,
        deliveryCharge = totals.preview.deliveryCharge,
        totalAmount = totals.preview.totalAmount,
        deliveryMethod = deliveryMethod,
        deliveryEstimateText = totals.preview.deliveryEstimateText,
        deliveryAddress = address.copy(uid = uid),
        status = ShopOrderStatus.PLACED,
        paymentStatus = ShopPaymentStatus.PAID,
        invoiceNumber = invoiceNumber,
        timeline = listOf(
          ShopOrderTimelineEntry(
            status = ShopOrderStatus.PLACED.wireValue,
            title = "Order Placed",
            note = "Validated via Cloud Firestore checkout",
            at = isoNow
          )
        ),
        createdAtMs = System.currentTimeMillis(),
        updatedAtMs = System.currentTimeMillis()
      )

      // Keep saved-for-later items and clear checked-out items.
      val checkedOutKeys = items.map { "${it.productId}::${it.variant}" }.toSet()
      val remainingCartItems = currentCart.items.filter { item ->
        item.savedForLater || "${item.productId}::${item.variant}" !in checkedOutKeys
      }
      val updatedCart = UserCart(
        uid = uid,
        items = remainingCartItems,
        couponCode = if (remainingCartItems.any { !it.savedForLater }) currentCart.couponCode else null
      )

      // Write the order and update the cart in a single batch.
      val batch = db.batch()
      val orderRef = db.collection(FirestoreCollections.SHOP_ORDERS).document(orderId)
      batch.set(orderRef, order.toFirestoreMap(isCreate = true))

      val cartRef = db.collection(FirestoreCollections.CARTS).document(uid)
      batch.set(cartRef, updatedCart.toFirestoreMap())
      batch.commit().await()

      Result.success(
        ShopOrderInitResult(
          shopOrderId = orderId,
          orderNumber = orderNumber,
          razorpayOrderId = "",
          amount = totals.preview.totalAmount,
          keyId = ""
        )
      )
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, path, auth)
      Result.failure(e)
    }
  }

  fun observeCustomerOrders(uid: String): Flow<List<ShopOrder>> = callbackFlow {
    val path = FirestoreCollections.SHOP_ORDERS
    val registration = db.collection(FirestoreCollections.SHOP_ORDERS)
      .whereEqualTo("customerId", uid)
      .addSnapshotListener { snapshot, error ->
        if (error != null) {
          handleFirestoreError(error, OperationType.LIST, path, auth)
          close(error)
          return@addSnapshotListener
        }
        val orders = snapshot?.documents
          ?.mapNotNull { it.toShopOrderOrNull() }
          ?.sortedByDescending { it.createdAtMs }
          ?: emptyList()
        trySend(orders)
      }
    awaitClose { registration.remove() }
  }

  suspend fun cancelOrder(orderId: String, reason: String): Result<Unit> {
    val path = FirestoreCollections.shopOrderPath(orderId)
    return try {
      val uid = requireSignedInUid()
      FirestoreSchemaValidator.requireValidId(orderId, "orderId")
      val ref = db.collection(FirestoreCollections.SHOP_ORDERS).document(orderId)
      val snap = ref.get().await()
      val existing = snap.toShopOrderOrNull()
        ?: return Result.failure(IllegalArgumentException("Order not found."))
      if (existing.customerId != uid) {
        throw SecurityException("Access denied: cannot cancel another user's order.")
      }
      val isoNow = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).format(Date())
      val updatedTimeline = existing.timeline + ShopOrderTimelineEntry(
        status = ShopOrderStatus.CANCELLED.wireValue,
        title = "Order Cancelled",
        note = reason.ifBlank { "Cancelled by customer" },
        at = isoNow
      )
      ref.set(
        mapOf(
          "status" to ShopOrderStatus.CANCELLED.wireValue,
          "cancellationReason" to reason.trim(),
          "timeline" to updatedTimeline.map {
            mapOf("status" to it.status, "title" to it.title, "note" to it.note, "at" to it.at)
          },
          "updatedAt" to FieldValue.serverTimestamp()
        ),
        SetOptions.merge()
      ).await()
      Result.success(Unit)
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path, auth)
      Result.failure(e)
    }
  }

  fun buildInvoiceFromOrder(order: ShopOrder, config: ShopConfig): ShopInvoice {
    val issuedAt = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US)
      .format(Date(if (order.createdAtMs > 0L) order.createdAtMs else System.currentTimeMillis()))
    return ShopInvoice(
      id = order.id,
      invoiceNumber = order.invoiceNumber.ifBlank { "INV-${order.orderNumber}" },
      shopOrderId = order.id,
      orderNumber = order.orderNumber,
      customerId = order.customerId,
      customerName = order.customerName,
      customerPhone = order.customerPhone,
      billingAddress = order.deliveryAddress,
      sellerLegalName = config.sellerLegalName,
      sellerGstin = config.sellerGstin,
      sellerAddress = config.sellerAddress,
      sellerState = config.sellerState,
      items = order.items,
      subtotal = order.subtotal,
      discountAmount = order.discountAmount,
      taxableAmount = order.taxableAmount,
      cgstAmount = order.cgstAmount,
      sgstAmount = order.sgstAmount,
      gstAmount = order.gstAmount,
      deliveryCharge = order.deliveryCharge,
      totalAmount = order.totalAmount,
      paymentStatus = order.paymentStatus.wireValue,
      razorpayPaymentId = order.razorpayPaymentId,
      issuedAt = issuedAt
    )
  }

  // Service bookings (/bookings)

  suspend fun createServiceBooking(
    bookingId: String,
    payload: Map<String, Any>
  ): Result<String> {
    val path = FirestoreCollections.bookingPath(bookingId)
    return try {
      val uid = requireSignedInUid()
      FirestoreSchemaValidator.requireValidId(bookingId, "bookingId")
      val stamped = payload.toMutableMap().apply {
        put("id", bookingId)
        put("customerId", uid)
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
      }
      db.collection(FirestoreCollections.BOOKINGS)
        .document(bookingId)
        .set(stamped, SetOptions.merge())
        .await()
      Result.success(bookingId)
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, path, auth)
      Result.failure(e)
    }
  }

  // Pricing and cart validation helpers

  private data class ComputedOrderTotals(
    val taxableAmount: Double,
    val preview: ShopPricingPreview
  )

  private suspend fun resolveAndValidateLineItems(
    cartItems: List<CartItem>,
    cachedProducts: List<Product>,
    enforceStock: Boolean
  ): List<ShopOrderItem> {
    val cachedById = cachedProducts.associateBy { it.id }
    return cartItems.map { item ->
      require(item.quantity > 0) { "Invalid quantity for product ${item.productId}." }
      val liveProduct = try {
        val snap = db.collection(FirestoreCollections.PRODUCTS).document(item.productId).get().await()
        if (snap.exists()) snap.toProductOrNull() else null
      } catch (_: Exception) {
        null
      } ?: cachedById[item.productId]
        ?: throw IllegalStateException("Product ${item.productId} is no longer available.")

      if (liveProduct.status != ProductStatus.ACTIVE) {
        throw IllegalStateException("${liveProduct.name} is currently unavailable.")
      }
      if (enforceStock && liveProduct.stockQty < item.quantity) {
        throw IllegalStateException(
          "Only ${liveProduct.stockQty} unit(s) of ${liveProduct.name} available in stock."
        )
      }
      if (item.quantity > liveProduct.maxOrderQuantity.coerceAtLeast(1)) {
        throw IllegalStateException(
          "Maximum ${liveProduct.maxOrderQuantity} unit(s) allowed for ${liveProduct.name}."
        )
      }

      val lineSubtotal = round2(liveProduct.price * item.quantity)
      val gstRate = liveProduct.gstRate.coerceIn(0.0, 28.0)
      val lineTaxable: Double
      val lineGst: Double
      val lineTotal: Double
      if (liveProduct.priceIncludesGst) {
        lineTaxable = round2(lineSubtotal / (1.0 + gstRate / 100.0))
        lineGst = round2(lineSubtotal - lineTaxable)
        lineTotal = lineSubtotal
      } else {
        lineTaxable = lineSubtotal
        lineGst = round2(lineTaxable * (gstRate / 100.0))
        lineTotal = round2(lineTaxable + lineGst)
      }
      val halfGst = round2(lineGst / 2.0)

      ShopOrderItem(
        productId = liveProduct.id,
        productCode = liveProduct.productCode,
        name = liveProduct.name,
        brand = liveProduct.brand,
        imageUrl = liveProduct.primaryImageUrl,
        variant = item.variant,
        quantity = item.quantity,
        unitPrice = liveProduct.price,
        mrp = liveProduct.mrp,
        gstRate = gstRate,
        priceIncludesGst = liveProduct.priceIncludesGst,
        hsnCode = liveProduct.hsnCode,
        lineSubtotal = lineSubtotal,
        lineTaxableAmount = lineTaxable,
        lineGstAmount = lineGst,
        cgstAmount = halfGst,
        sgstAmount = round2(lineGst - halfGst),
        lineTotal = lineTotal,
        sellerType = liveProduct.sellerType,
        workshopId = liveProduct.workshopId,
        workshopName = liveProduct.workshopName
      )
    }
  }

  private fun computeOrderTotals(
    lineItems: List<ShopOrderItem>,
    couponCode: String?,
    deliveryMethod: ShopDeliveryMethod,
    config: ShopConfig
  ): ComputedOrderTotals {
    val subtotal = round2(lineItems.sumOf { it.lineSubtotal })
    val taxableAmount = round2(lineItems.sumOf { it.lineTaxableAmount })
    val gstAmount = round2(lineItems.sumOf { it.lineGstAmount })
    val cgstAmount = round2(lineItems.sumOf { it.cgstAmount })
    val sgstAmount = round2(lineItems.sumOf { it.sgstAmount })
    val itemsTotal = round2(lineItems.sumOf { it.lineTotal })

    val normalizedCoupon = couponCode?.trim()?.uppercase()?.takeIf { it.isNotBlank() }
    val discountAmount = when (normalizedCoupon) {
      "NANDHI10", "SAVE10" -> round2((subtotal * 0.10).coerceAtMost(500.0))
      "NANDHI100" -> if (subtotal >= 500.0) 100.0 else 0.0
      else -> 0.0
    }

    val deliveryCharge = when (deliveryMethod) {
      ShopDeliveryMethod.EXPRESS -> config.expressDeliveryCharge
      ShopDeliveryMethod.STANDARD ->
        if (subtotal >= config.freeDeliveryThreshold) 0.0 else config.standardDeliveryCharge
    }
    val etaText = if (deliveryMethod == ShopDeliveryMethod.EXPRESS) {
      config.expressDeliveryEta
    } else {
      config.standardDeliveryEta
    }
    val grandTotal = round2((itemsTotal - discountAmount + deliveryCharge).coerceAtLeast(0.0))

    return ComputedOrderTotals(
      taxableAmount = taxableAmount,
      preview = ShopPricingPreview(
        subtotal = subtotal,
        discountAmount = discountAmount,
        couponCode = if (discountAmount > 0.0) normalizedCoupon else null,
        gstAmount = gstAmount,
        cgstAmount = cgstAmount,
        sgstAmount = sgstAmount,
        deliveryCharge = deliveryCharge,
        totalAmount = grandTotal,
        deliveryEstimateText = etaText,
        isAuthoritativeFromServer = true
      )
    )
  }

  private fun round2(value: Double): Double = round(value * 100.0) / 100.0
}
