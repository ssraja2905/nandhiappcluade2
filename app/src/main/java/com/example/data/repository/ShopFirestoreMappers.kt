package com.example.data.repository

import com.example.data.model.*
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue

private fun Any?.sDouble(default: Double = 0.0): Double = when (this) {
  is Number -> this.toDouble()
  is String -> this.toDoubleOrNull() ?: default
  else -> default
}

private fun Any?.sInt(default: Int = 0): Int = when (this) {
  is Number -> this.toInt()
  is String -> this.toIntOrNull() ?: default
  else -> default
}

private fun Any?.sLong(default: Long = 0L): Long = when (this) {
  is Number -> this.toLong()
  is String -> this.toLongOrNull() ?: default
  is Timestamp -> this.toDate().time
  else -> default
}

private fun Any?.sBool(default: Boolean = false): Boolean = when (this) {
  is Boolean -> this
  is String -> this.equals("true", ignoreCase = true)
  else -> default
}

private fun Any?.sStr(default: String = ""): String = this as? String ?: default

private fun Any?.sNullableStr(): String? = (this as? String)?.takeIf { it.isNotBlank() }

private fun Any?.sStrList(): List<String> =
  (this as? List<*>)?.mapNotNull { it?.toString()?.takeIf { str -> str.isNotBlank() } } ?: emptyList()

private fun Any?.sMapList(): List<Map<*, *>> =
  (this as? List<*>)?.mapNotNull { it as? Map<*, *> } ?: emptyList()

fun DocumentSnapshot.toProductOrNull(): Product? {
  val data = getData(DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) ?: return null
  val specs = data["specifications"].sMapList().mapNotNull { m ->
    val k = m["key"].sStr()
    val v = m["value"].sStr()
    if (k.isBlank() && v.isBlank()) null else ProductSpecification(key = k, value = v)
  }
  val compat = data["compatibleVehicles"].sMapList().mapNotNull { m ->
    val make = m["make"].sStr()
    val model = m["model"].sStr()
    if (make.isBlank() && model.isBlank()) null
    else CompatibleVehicle(
      make = make,
      model = model,
      fuelType = m["fuelType"].sStr(),
      yearFrom = (m["yearFrom"] as? Number)?.toInt(),
      yearTo = (m["yearTo"] as? Number)?.toInt()
    )
  }
  return Product(
    id = data["id"].sStr(id),
    productCode = data["productCode"].sStr(),
    name = data["name"].sStr(),
    slug = data["slug"].sStr(),
    brand = data["brand"].sStr(),
    categoryId = data["categoryId"].sStr(),
    categoryName = data["categoryName"].sStr(),
    shortDescription = data["shortDescription"].sStr(),
    description = data["description"].sStr(),
    price = data["price"].sDouble(0.0),
    mrp = data["mrp"].sDouble(data["price"].sDouble(0.0)),
    gstRate = data["gstRate"].sDouble(18.0),
    priceIncludesGst = data["priceIncludesGst"].sBool(true),
    hsnCode = data["hsnCode"].sStr("8708"),
    stockQty = data["stockQty"].sInt(0),
    lowStockThreshold = data["lowStockThreshold"].sInt(5),
    maxOrderQuantity = data["maxOrderQuantity"].sInt(10).coerceAtLeast(1),
    status = ProductStatus.fromWire(data["status"].sStr("draft")),
    isFeatured = data["isFeatured"].sBool(false),
    isDeal = data["isDeal"].sBool(false),
    isBestSeller = data["isBestSeller"].sBool(false),
    isNewArrival = data["isNewArrival"].sBool(false),
    imageUrls = data["imageUrls"].sStrList(),
    thumbnailUrl = data["thumbnailUrl"].sStr(),
    specifications = specs,
    compatibleVehicles = compat,
    warrantyText = data["warrantyText"].sStr(),
    returnPolicyText = data["returnPolicyText"].sStr(),
    deliveryEstimateText = data["deliveryEstimateText"].sStr(),
    ratingAvg = data["ratingAvg"].sDouble(0.0),
    reviewCount = data["reviewCount"].sInt(0),
    version = data["version"].sLong(1L),
    createdAtMs = data["createdAt"].sLong(0L),
    updatedAtMs = data["updatedAt"].sLong(0L),
    createdBy = data["createdBy"].sStr(),
    updatedBy = data["updatedBy"].sStr(),
    sellerType = data["sellerType"].sStr("ADMIN").ifBlank { "ADMIN" },
    workshopId = data["workshopId"].sStr(),
    workshopName = data["workshopName"].sStr()
  )
}

fun Product.toCallablePayload(): Map<String, Any?> = mapOf(
  "id" to id,
  "productCode" to productCode,
  "name" to name,
  "slug" to slug,
  "brand" to brand,
  "categoryId" to categoryId,
  "categoryName" to categoryName,
  "shortDescription" to shortDescription,
  "description" to description,
  "price" to price,
  "mrp" to mrp,
  "gstRate" to gstRate,
  "priceIncludesGst" to priceIncludesGst,
  "hsnCode" to hsnCode,
  "stockQty" to stockQty,
  "lowStockThreshold" to lowStockThreshold,
  "maxOrderQuantity" to maxOrderQuantity,
  "status" to status.wireValue,
  "isFeatured" to isFeatured,
  "isDeal" to isDeal,
  "isBestSeller" to isBestSeller,
  "isNewArrival" to isNewArrival,
  "imageUrls" to imageUrls,
  "thumbnailUrl" to thumbnailUrl,
  "specifications" to specifications.map { mapOf("key" to it.key, "value" to it.value) },
  "compatibleVehicles" to compatibleVehicles.map {
    cleanMap(
      "make" to it.make,
      "model" to it.model,
      "fuelType" to it.fuelType,
      "yearFrom" to it.yearFrom,
      "yearTo" to it.yearTo
    )
  },
  "warrantyText" to warrantyText,
  "returnPolicyText" to returnPolicyText,
  "deliveryEstimateText" to deliveryEstimateText,
  "sellerType" to sellerType,
  "workshopId" to workshopId,
  "workshopName" to workshopName,
  "expectedVersion" to version
)

fun Product.toFirestoreMap(): Map<String, Any> = cleanMap(
  "id" to id,
  "productCode" to productCode,
  "name" to name,
  "slug" to slug,
  "brand" to brand,
  "categoryId" to categoryId,
  "categoryName" to categoryName,
  "shortDescription" to shortDescription,
  "description" to description,
  "price" to price,
  "mrp" to mrp,
  "gstRate" to gstRate,
  "priceIncludesGst" to priceIncludesGst,
  "hsnCode" to hsnCode,
  "stockQty" to stockQty,
  "lowStockThreshold" to lowStockThreshold,
  "maxOrderQuantity" to maxOrderQuantity,
  "status" to status.wireValue,
  "isFeatured" to isFeatured,
  "isDeal" to isDeal,
  "isBestSeller" to isBestSeller,
  "isNewArrival" to isNewArrival,
  "imageUrls" to imageUrls,
  "thumbnailUrl" to thumbnailUrl,
  "specifications" to specifications.map { mapOf("key" to it.key, "value" to it.value) },
  "compatibleVehicles" to compatibleVehicles.map {
    cleanMap(
      "make" to it.make,
      "model" to it.model,
      "fuelType" to it.fuelType,
      "yearFrom" to it.yearFrom,
      "yearTo" to it.yearTo
    )
  },
  "warrantyText" to warrantyText,
  "returnPolicyText" to returnPolicyText,
  "deliveryEstimateText" to deliveryEstimateText,
  "ratingAvg" to ratingAvg,
  "reviewCount" to reviewCount,
  "version" to version,
  "createdAt" to (if (createdAtMs > 0L) createdAtMs else System.currentTimeMillis()),
  "updatedAt" to (if (updatedAtMs > 0L) updatedAtMs else System.currentTimeMillis()),
  "sellerType" to sellerType,
  "workshopId" to workshopId,
  "workshopName" to workshopName
)

fun DocumentSnapshot.toProductCategoryOrNull(): ProductCategory? {
  val data = data ?: return null
  return ProductCategory(
    id = data["id"].sStr(id),
    name = data["name"].sStr(),
    slug = data["slug"].sStr(),
    iconName = data["iconName"].sStr("category"),
    sortOrder = data["sortOrder"].sInt(0),
    isActive = data["isActive"].sBool(true)
  )
}

fun ProductCategory.toFirestoreMap(): Map<String, Any> = cleanMap(
  "id" to id,
  "name" to name,
  "slug" to slug,
  "iconName" to iconName,
  "sortOrder" to sortOrder,
  "isActive" to isActive,
  "updatedAt" to FieldValue.serverTimestamp()
)

fun DocumentSnapshot.toShopBannerOrNull(): ShopBanner? {
  val data = data ?: return null
  val actionRaw = data["actionType"].sStr("NONE").uppercase()
  val action = BannerActionType.entries.firstOrNull { it.name == actionRaw } ?: BannerActionType.NONE
  return ShopBanner(
    id = data["id"].sStr(id),
    title = data["title"].sStr(),
    subtitle = data["subtitle"].sStr(),
    imageUrl = data["imageUrl"].sStr(),
    actionType = action,
    actionTarget = data["actionTarget"].sStr(),
    badgeText = data["badgeText"].sStr(),
    sortOrder = data["sortOrder"].sInt(0),
    active = data["active"].sBool(true)
  )
}

fun ShopBanner.toFirestoreMap(): Map<String, Any> = cleanMap(
  "id" to id,
  "title" to title,
  "subtitle" to subtitle,
  "imageUrl" to imageUrl,
  "actionType" to actionType.name,
  "actionTarget" to actionTarget,
  "badgeText" to badgeText,
  "sortOrder" to sortOrder,
  "active" to active,
  "updatedAt" to FieldValue.serverTimestamp()
)

fun DocumentSnapshot.toUserCartOrNull(fallbackUid: String): UserCart {
  val data = getData(DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) ?: return UserCart(uid = fallbackUid)
  val items = data["items"].sMapList().mapNotNull { m ->
    val pid = m["productId"].sStr()
    if (pid.isBlank()) null
    else CartItem(
      productId = pid,
      variant = m["variant"].sStr(),
      quantity = m["quantity"].sInt(1).coerceAtLeast(1),
      addedAtMs = m["addedAtMs"].sLong(0L),
      addedPriceSnapshot = (m["addedPriceSnapshot"] as? Number)?.toDouble(),
      savedForLater = m["savedForLater"].sBool(false)
    )
  }
  return UserCart(
    uid = data["uid"].sStr(fallbackUid),
    items = items,
    couponCode = data["couponCode"].sNullableStr(),
    updatedAtMs = data["updatedAt"].sLong(0L)
  )
}

fun UserCart.toFirestoreMap(): Map<String, Any> = cleanMap(
  "uid" to uid,
  "items" to items.map { item ->
    cleanMap(
      "productId" to item.productId,
      "variant" to item.variant,
      "quantity" to item.quantity,
      "addedAtMs" to item.addedAtMs,
      "addedPriceSnapshot" to item.addedPriceSnapshot,
      "savedForLater" to item.savedForLater
    )
  },
  "couponCode" to couponCode,
  "updatedAt" to FieldValue.serverTimestamp()
)

fun DocumentSnapshot.toWishlistOrNull(fallbackUid: String): Wishlist {
  val data = data ?: return Wishlist(uid = fallbackUid)
  return Wishlist(
    uid = data["uid"].sStr(fallbackUid),
    productIds = data["productIds"].sStrList()
  )
}

fun Wishlist.toFirestoreMap(): Map<String, Any> = cleanMap(
  "uid" to uid,
  "productIds" to productIds.distinct().take(200),
  "updatedAt" to FieldValue.serverTimestamp()
)

fun Map<*, *>.toDeliveryAddress(fallbackId: String = "", fallbackUid: String = ""): DeliveryAddress =
  DeliveryAddress(
    id = this["id"].sStr(fallbackId),
    uid = this["uid"].sStr(fallbackUid),
    label = this["label"].sStr("Home"),
    recipientName = this["recipientName"].sStr(),
    phone = this["phone"].sStr(),
    line1 = this["line1"].sStr(),
    line2 = this["line2"].sStr(),
    landmark = this["landmark"].sStr(),
    city = this["city"].sStr(),
    state = this["state"].sStr("Tamil Nadu"),
    pincode = this["pincode"].sStr(),
    isDefault = this["isDefault"].sBool(false)
  )

fun DocumentSnapshot.toDeliveryAddressOrNull(fallbackUid: String): DeliveryAddress? {
  val data = data ?: return null
  return data.toDeliveryAddress(fallbackId = id, fallbackUid = fallbackUid)
}

fun DeliveryAddress.toFirestoreMap(): Map<String, Any> = cleanMap(
  "id" to id,
  "uid" to uid,
  "label" to label,
  "recipientName" to recipientName,
  "phone" to phone,
  "line1" to line1,
  "line2" to line2,
  "landmark" to landmark,
  "city" to city,
  "state" to state,
  "pincode" to pincode,
  "isDefault" to isDefault,
  "updatedAt" to FieldValue.serverTimestamp()
)

fun DocumentSnapshot.toShopOrderOrNull(): ShopOrder? {
  val data = getData(DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) ?: return null
  val items = data["items"].sMapList().map { m ->
    ShopOrderItem(
      productId = m["productId"].sStr(),
      productCode = m["productCode"].sStr(),
      name = m["name"].sStr(),
      brand = m["brand"].sStr(),
      imageUrl = m["imageUrl"].sStr(),
      variant = m["variant"].sStr(),
      quantity = m["quantity"].sInt(1),
      unitPrice = m["unitPrice"].sDouble(0.0),
      mrp = m["mrp"].sDouble(0.0),
      gstRate = m["gstRate"].sDouble(18.0),
      priceIncludesGst = m["priceIncludesGst"].sBool(true),
      hsnCode = m["hsnCode"].sStr("8708"),
      lineSubtotal = m["lineSubtotal"].sDouble(0.0),
      lineTaxableAmount = m["lineTaxableAmount"].sDouble(0.0),
      lineGstAmount = m["lineGstAmount"].sDouble(0.0),
      cgstAmount = m["cgstAmount"].sDouble(0.0),
      sgstAmount = m["sgstAmount"].sDouble(0.0),
      lineTotal = m["lineTotal"].sDouble(0.0),
      sellerType = m["sellerType"].sStr("ADMIN").ifBlank { "ADMIN" },
      workshopId = m["workshopId"].sStr(),
      workshopName = m["workshopName"].sStr()
    )
  }
  val timeline = data["timeline"].sMapList().map { m ->
    ShopOrderTimelineEntry(
      status = m["status"].sStr(),
      title = m["title"].sStr(),
      note = m["note"].sStr(),
      at = m["at"].sStr()
    )
  }
  val addrMap = data["deliveryAddress"] as? Map<*, *>
  val methodRaw = data["deliveryMethod"].sStr("STANDARD")
  val method = ShopDeliveryMethod.entries.firstOrNull { it.wireValue.equals(methodRaw, true) }
    ?: ShopDeliveryMethod.STANDARD

  return ShopOrder(
    id = data["id"].sStr(id),
    orderNumber = data["orderNumber"].sStr(id),
    customerId = data["customerId"].sStr(),
    customerName = data["customerName"].sStr(),
    customerPhone = data["customerPhone"].sStr(),
    customerEmail = data["customerEmail"].sStr(),
    items = items,
    subtotal = data["subtotal"].sDouble(0.0),
    taxableAmount = data["taxableAmount"].sDouble(0.0),
    discountAmount = data["discountAmount"].sDouble(0.0),
    couponCode = data["couponCode"].sNullableStr(),
    gstAmount = data["gstAmount"].sDouble(0.0),
    cgstAmount = data["cgstAmount"].sDouble(0.0),
    sgstAmount = data["sgstAmount"].sDouble(0.0),
    deliveryCharge = data["deliveryCharge"].sDouble(0.0),
    totalAmount = data["totalAmount"].sDouble(0.0),
    deliveryMethod = method,
    deliveryEstimateText = data["deliveryEstimateText"].sStr(),
    deliveryAddress = addrMap?.toDeliveryAddress(),
    status = ShopOrderStatus.fromWire(data["status"].sStr()),
    paymentStatus = ShopPaymentStatus.fromWire(data["paymentStatus"].sStr()),
    razorpayOrderId = data["razorpayOrderId"].sStr(),
    razorpayPaymentId = data["razorpayPaymentId"].sStr(),
    invoiceNumber = data["invoiceNumber"].sStr(),
    invoiceUrl = data["invoiceUrl"].sStr(),
    cancellationReason = data["cancellationReason"].sStr(),
    timeline = timeline,
    createdAtMs = data["createdAt"].sLong(0L),
    updatedAtMs = data["updatedAt"].sLong(0L)
  )
}

fun DocumentSnapshot.toShopConfigOrNull(): ShopConfig {
  val data = data ?: return ShopConfig()
  return ShopConfig(
    id = data["id"].sStr(id),
    freeDeliveryThreshold = data["freeDeliveryThreshold"].sDouble(999.0),
    standardDeliveryCharge = data["standardDeliveryCharge"].sDouble(49.0),
    expressDeliveryCharge = data["expressDeliveryCharge"].sDouble(129.0),
    standardDeliveryEta = data["standardDeliveryEta"].sStr("2-4 business days"),
    expressDeliveryEta = data["expressDeliveryEta"].sStr("Next business day"),
    defaultReturnPolicyText = data["defaultReturnPolicyText"].sStr(
      "7-day replacement for unused parts in original packaging."
    ),
    defaultWarrantyText = data["defaultWarrantyText"].sStr(
      "Manufacturer warranty applies as per brand policy."
    ),
    sellerLegalName = data["sellerLegalName"].sStr("NandhiApp Automotive Commerce Pvt. Ltd."),
    sellerGstin = data["sellerGstin"].sStr("33AABCN1234F1Z5"),
    sellerAddress = data["sellerAddress"].sStr("Avinashi Road, Peelamedu, Coimbatore, Tamil Nadu 641004"),
    sellerState = data["sellerState"].sStr("Tamil Nadu")
  )
}

fun DocumentSnapshot.toShopStockMovementOrNull(): ShopStockMovement? {
  val data = data ?: return null
  return ShopStockMovement(
    id = data["id"].sStr(id),
    productId = data["productId"].sStr(),
    productCode = data["productCode"].sStr(),
    shopOrderId = data["shopOrderId"].sStr(),
    type = data["type"].sStr(),
    delta = data["delta"].sInt(0),
    previousStock = data["previousStock"].sInt(0),
    newStock = data["newStock"].sInt(0),
    reason = data["reason"].sStr(),
    doneBy = data["doneBy"].sStr(),
    createdAtMs = data["createdAt"].sLong(0L)
  )
}

fun DocumentSnapshot.toShopInvoiceOrNull(): ShopInvoice? {
  val data = data ?: return null
  val items = data["items"].sMapList().map { m ->
    ShopOrderItem(
      productId = m["productId"].sStr(),
      productCode = m["productCode"].sStr(),
      name = m["name"].sStr(),
      brand = m["brand"].sStr(),
      imageUrl = m["imageUrl"].sStr(),
      variant = m["variant"].sStr(),
      quantity = m["quantity"].sInt(1),
      unitPrice = m["unitPrice"].sDouble(0.0),
      mrp = m["mrp"].sDouble(0.0),
      gstRate = m["gstRate"].sDouble(18.0),
      priceIncludesGst = m["priceIncludesGst"].sBool(true),
      hsnCode = m["hsnCode"].sStr("8708"),
      lineSubtotal = m["lineSubtotal"].sDouble(0.0),
      lineTaxableAmount = m["lineTaxableAmount"].sDouble(0.0),
      lineGstAmount = m["lineGstAmount"].sDouble(0.0),
      cgstAmount = m["cgstAmount"].sDouble(0.0),
      sgstAmount = m["sgstAmount"].sDouble(0.0),
      lineTotal = m["lineTotal"].sDouble(0.0),
      sellerType = m["sellerType"].sStr("ADMIN").ifBlank { "ADMIN" },
      workshopId = m["workshopId"].sStr(),
      workshopName = m["workshopName"].sStr()
    )
  }
  val addr = (data["billingAddress"] as? Map<*, *>)?.toDeliveryAddress()
  return ShopInvoice(
    id = data["id"].sStr(id),
    invoiceNumber = data["invoiceNumber"].sStr(),
    shopOrderId = data["shopOrderId"].sStr(),
    orderNumber = data["orderNumber"].sStr(),
    customerId = data["customerId"].sStr(),
    customerName = data["customerName"].sStr(),
    customerPhone = data["customerPhone"].sStr(),
    billingAddress = addr,
    sellerLegalName = data["sellerLegalName"].sStr(),
    sellerGstin = data["sellerGstin"].sStr(),
    sellerAddress = data["sellerAddress"].sStr(),
    sellerState = data["sellerState"].sStr(),
    items = items,
    subtotal = data["subtotal"].sDouble(0.0),
    discountAmount = data["discountAmount"].sDouble(0.0),
    taxableAmount = data["taxableAmount"].sDouble(0.0),
    cgstAmount = data["cgstAmount"].sDouble(0.0),
    sgstAmount = data["sgstAmount"].sDouble(0.0),
    gstAmount = data["gstAmount"].sDouble(0.0),
    deliveryCharge = data["deliveryCharge"].sDouble(0.0),
    totalAmount = data["totalAmount"].sDouble(0.0),
    paymentStatus = data["paymentStatus"].sStr(),
    razorpayPaymentId = data["razorpayPaymentId"].sStr(),
    issuedAt = data["issuedAt"].sStr()
  )
}

fun ShopOrderItem.toFirestoreMap(): Map<String, Any> = cleanMap(
  "productId" to productId,
  "productCode" to productCode,
  "name" to name,
  "brand" to brand,
  "imageUrl" to imageUrl,
  "variant" to variant,
  "quantity" to quantity,
  "unitPrice" to unitPrice,
  "mrp" to mrp,
  "gstRate" to gstRate,
  "priceIncludesGst" to priceIncludesGst,
  "hsnCode" to hsnCode,
  "lineSubtotal" to lineSubtotal,
  "lineTaxableAmount" to lineTaxableAmount,
  "lineGstAmount" to lineGstAmount,
  "cgstAmount" to cgstAmount,
  "sgstAmount" to sgstAmount,
  "lineTotal" to lineTotal,
  "sellerType" to sellerType,
  "workshopId" to workshopId,
  "workshopName" to workshopName
)

fun ShopOrder.toFirestoreMap(isCreate: Boolean = true): Map<String, Any> = cleanMap(
  "id" to id,
  "orderNumber" to orderNumber,
  "customerId" to customerId,
  "customerName" to customerName,
  "customerPhone" to customerPhone,
  "customerEmail" to customerEmail,
  "items" to items.map { it.toFirestoreMap() },
  "subtotal" to subtotal,
  "taxableAmount" to taxableAmount,
  "discountAmount" to discountAmount,
  "couponCode" to couponCode,
  "gstAmount" to gstAmount,
  "cgstAmount" to cgstAmount,
  "sgstAmount" to sgstAmount,
  "deliveryCharge" to deliveryCharge,
  "totalAmount" to totalAmount,
  "deliveryMethod" to deliveryMethod.wireValue,
  "deliveryEstimateText" to deliveryEstimateText,
  "deliveryAddress" to deliveryAddress?.let { addr ->
    cleanMap(
      "id" to addr.id,
      "uid" to addr.uid,
      "label" to addr.label,
      "recipientName" to addr.recipientName,
      "phone" to addr.phone,
      "line1" to addr.line1,
      "line2" to addr.line2,
      "landmark" to addr.landmark,
      "city" to addr.city,
      "state" to addr.state,
      "pincode" to addr.pincode,
      "isDefault" to addr.isDefault
    )
  },
  "status" to status.wireValue,
  "paymentStatus" to paymentStatus.wireValue,
  "razorpayOrderId" to razorpayOrderId,
  "razorpayPaymentId" to razorpayPaymentId,
  "invoiceNumber" to invoiceNumber,
  "invoiceUrl" to invoiceUrl,
  "cancellationReason" to cancellationReason,
  "timeline" to timeline.map {
    cleanMap(
      "status" to it.status,
      "title" to it.title,
      "note" to it.note,
      "at" to it.at
    )
  },
  "createdAt" to (if (isCreate) FieldValue.serverTimestamp() else null),
  "updatedAt" to FieldValue.serverTimestamp()
)

