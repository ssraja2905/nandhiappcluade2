package com.example.data.model

import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToInt

enum class ProductStatus(val wireValue: String, val display: String) {
  DRAFT("draft", "Draft"),
  ACTIVE("active", "Active"),
  INACTIVE("inactive", "Inactive"),
  ARCHIVED("archived", "Archived");

  companion object {
    fun fromWire(value: String?): ProductStatus =
      entries.firstOrNull { it.wireValue.equals(value?.trim(), ignoreCase = true) } ?: DRAFT
  }
}

enum class BannerActionType(val display: String) {
  CATEGORY("Open Category"),
  PRODUCT("Open Product"),
  SEARCH("Search Query"),
  NONE("No Action")
}

enum class ShopDeliveryMethod(val wireValue: String, val title: String) {
  STANDARD("STANDARD", "Standard Delivery"),
  EXPRESS("EXPRESS", "Express Delivery")
}

enum class ShopOrderStatus(val wireValue: String, val display: String) {
  PENDING_PAYMENT("PENDING_PAYMENT", "Payment Pending"),
  PLACED("PLACED", "Placed"),
  CONFIRMED("CONFIRMED", "Confirmed"),
  PACKED("PACKED", "Packed"),
  SHIPPED("SHIPPED", "Shipped"),
  DELIVERED("DELIVERED", "Delivered"),
  CANCELLED("CANCELLED", "Cancelled"),
  RETURNED("RETURNED", "Returned");

  fun canCancel(): Boolean =
    this == PENDING_PAYMENT || this == PLACED || this == CONFIRMED || this == PACKED

  companion object {
    fun fromWire(value: String?): ShopOrderStatus =
      entries.firstOrNull { it.wireValue.equals(value?.trim(), ignoreCase = true) } ?: PLACED
  }
}

enum class ShopPaymentStatus(val wireValue: String, val display: String) {
  PENDING("PENDING", "Pending"),
  PAID("PAID", "Paid"),
  FAILED("FAILED", "Failed"),
  REFUNDED("REFUNDED", "Refunded");

  companion object {
    fun fromWire(value: String?): ShopPaymentStatus =
      entries.firstOrNull { it.wireValue.equals(value?.trim(), ignoreCase = true) } ?: PENDING
  }
}

enum class ShopSortOption(val label: String) {
  RELEVANCE("Relevance"),
  PRICE_LOW_TO_HIGH("Price: Low to High"),
  PRICE_HIGH_TO_LOW("Price: High to Low"),
  NEWEST("Newest"),
  BEST_SELLERS("Best Sellers")
}

enum class SellerFilterMode(val label: String) {
  ALL("All Sellers"),
  NANDHI_DIRECT("NandhiApp Direct"),
  WORKSHOP_PARTNERS("Workshop Stores")
}

data class ProductSpecification(
  val key: String = "",
  val value: String = ""
)

data class CompatibleVehicle(
  val make: String = "",
  val model: String = "",
  val fuelType: String = "",
  val yearFrom: Int? = null,
  val yearTo: Int? = null
) {
  fun formatted(): String {
    val yrs = when {
      yearFrom != null && yearTo != null -> " ($yearFrom–$yearTo)"
      yearFrom != null -> " ($yearFrom+)"
      else -> ""
    }
    val fuel = if (fuelType.isNotBlank()) " • $fuelType" else ""
    return "$make $model$yrs$fuel".trim()
  }
}

data class Product(
  val id: String = "",
  val productCode: String = "",
  val name: String = "",
  val slug: String = "",
  val brand: String = "",
  val categoryId: String = "",
  val categoryName: String = "",
  val shortDescription: String = "",
  val description: String = "",
  val price: Double = 0.0,
  val mrp: Double = 0.0,
  val gstRate: Double = 18.0,
  val priceIncludesGst: Boolean = true,
  val hsnCode: String = "8708",
  val stockQty: Int = 0,
  val lowStockThreshold: Int = 5,
  val maxOrderQuantity: Int = 10,
  val status: ProductStatus = ProductStatus.DRAFT,
  val isFeatured: Boolean = false,
  val isDeal: Boolean = false,
  val isBestSeller: Boolean = false,
  val isNewArrival: Boolean = false,
  val imageUrls: List<String> = emptyList(),
  val thumbnailUrl: String = "",
  val specifications: List<ProductSpecification> = emptyList(),
  val compatibleVehicles: List<CompatibleVehicle> = emptyList(),
  val warrantyText: String = "",
  val returnPolicyText: String = "",
  val deliveryEstimateText: String = "",
  val ratingAvg: Double = 0.0,
  val reviewCount: Int = 0,
  val version: Long = 1L,
  val createdAtMs: Long = 0L,
  val updatedAtMs: Long = 0L,
  val createdBy: String = "",
  val updatedBy: String = "",
  val isPendingSync: Boolean = false,
  val sellerType: String = "ADMIN",
  val workshopId: String = "",
  val workshopName: String = ""
) {
  val isWorkshopProduct: Boolean
    get() = sellerType.equals("WORKSHOP", ignoreCase = true) && workshopName.isNotBlank()

  val sellerDisplayName: String
    get() = if (isWorkshopProduct) workshopName else "NandhiApp Direct"

  val discountPercent: Int
    get() = if (mrp > price && mrp > 0.0) (((mrp - price) / mrp) * 100.0).roundToInt() else 0

  val primaryImageUrl: String
    get() = imageUrls.firstOrNull()?.takeIf { it.isNotBlank() } ?: thumbnailUrl

  val gstNote: String
    get() {
      val rateStr = if (gstRate % 1.0 == 0.0) gstRate.toInt().toString() else gstRate.toString()
      return if (priceIncludesGst) "Inclusive of $rateStr% GST" else "+ $rateStr% GST extra at checkout"
    }

  val stockLabel: String
    get() = when {
      stockQty <= 0 -> "Out of stock"
      stockQty <= lowStockThreshold -> "Only $stockQty left"
      else -> "In stock"
    }

  val isInStock: Boolean
    get() = stockQty > 0

  val isLowStock: Boolean
    get() = stockQty in 1..lowStockThreshold
}

data class ProductCategory(
  val id: String = "",
  val name: String = "",
  val slug: String = "",
  val iconName: String = "category",
  val sortOrder: Int = 0,
  val isActive: Boolean = true
)

data class ShopBanner(
  val id: String = "",
  val title: String = "",
  val subtitle: String = "",
  val imageUrl: String = "",
  val actionType: BannerActionType = BannerActionType.NONE,
  val actionTarget: String = "",
  val badgeText: String = "",
  val sortOrder: Int = 0,
  val active: Boolean = true
)

@com.google.firebase.firestore.IgnoreExtraProperties
data class CartItem(
  val productId: String = "",
  val variant: String = "",
  val quantity: Int = 1,
  val addedAtMs: Long = 0L,
  // Recorded snapshot when item was added so customer sees price/availability change banner if product updated
  val addedPriceSnapshot: Double? = null,
  val savedForLater: Boolean = false
)

@com.google.firebase.firestore.IgnoreExtraProperties
data class Cart(
  val uid: String = "",
  val items: List<CartItem> = emptyList(),
  val couponCode: String? = null,
  val updatedAtMs: Long = 0L
) {
  val totalQuantity: Int
    get() = items.filter { !it.savedForLater }.sumOf { it.quantity.coerceAtLeast(0) }

  val activeItems: List<CartItem>
    get() = items.filter { !it.savedForLater }

  val savedItems: List<CartItem>
    get() = items.filter { it.savedForLater }

  val isEmpty: Boolean
    get() = items.isEmpty()
}

typealias UserCart = Cart

data class Wishlist(
  val uid: String = "",
  val productIds: List<String> = emptyList()
)

data class DeliveryAddress(
  val id: String = "",
  val uid: String = "",
  val label: String = "Home",
  val recipientName: String = "",
  val phone: String = "",
  val line1: String = "",
  val line2: String = "",
  val landmark: String = "",
  val city: String = "",
  val state: String = "Tamil Nadu",
  val pincode: String = "",
  val isDefault: Boolean = false
) {
  fun formattedFull(): String {
    return listOf(line1, line2, landmark, "$city, $state - $pincode")
      .filter { it.isNotBlank() }
      .joinToString(", ")
  }
}

data class ShopOrderItem(
  val productId: String = "",
  val productCode: String = "",
  val name: String = "",
  val brand: String = "",
  val imageUrl: String = "",
  val variant: String = "",
  val quantity: Int = 1,
  val unitPrice: Double = 0.0,
  val mrp: Double = 0.0,
  val gstRate: Double = 18.0,
  val priceIncludesGst: Boolean = true,
  val hsnCode: String = "8708",
  val lineSubtotal: Double = 0.0,
  val lineTaxableAmount: Double = 0.0,
  val lineGstAmount: Double = 0.0,
  val cgstAmount: Double = 0.0,
  val sgstAmount: Double = 0.0,
  val lineTotal: Double = 0.0,
  val sellerType: String = "ADMIN",
  val workshopId: String = "",
  val workshopName: String = ""
)

data class ShopOrderTimelineEntry(
  val status: String = "",
  val title: String = "",
  val note: String = "",
  val at: String = ""
)

data class ShopOrder(
  val id: String = "",
  val orderNumber: String = "",
  val customerId: String = "",
  val customerName: String = "",
  val customerPhone: String = "",
  val customerEmail: String = "",
  val items: List<ShopOrderItem> = emptyList(),
  val subtotal: Double = 0.0,
  val taxableAmount: Double = 0.0,
  val discountAmount: Double = 0.0,
  val couponCode: String? = null,
  val gstAmount: Double = 0.0,
  val cgstAmount: Double = 0.0,
  val sgstAmount: Double = 0.0,
  val deliveryCharge: Double = 0.0,
  val totalAmount: Double = 0.0,
  val deliveryMethod: ShopDeliveryMethod = ShopDeliveryMethod.STANDARD,
  val deliveryEstimateText: String = "",
  val deliveryAddress: DeliveryAddress? = null,
  val status: ShopOrderStatus = ShopOrderStatus.PLACED,
  val paymentStatus: ShopPaymentStatus = ShopPaymentStatus.PENDING,
  val razorpayOrderId: String = "",
  val razorpayPaymentId: String = "",
  val invoiceNumber: String = "",
  val invoiceUrl: String = "",
  val cancellationReason: String = "",
  val timeline: List<ShopOrderTimelineEntry> = emptyList(),
  val createdAtMs: Long = 0L,
  val updatedAtMs: Long = 0L
)

data class ShopConfig(
  val id: String = "default",
  val freeDeliveryThreshold: Double = 999.0,
  val standardDeliveryCharge: Double = 49.0,
  val expressDeliveryCharge: Double = 129.0,
  val standardDeliveryEta: String = "2-4 business days",
  val expressDeliveryEta: String = "Next business day",
  val defaultReturnPolicyText: String = "7-day replacement for unused parts in original packaging.",
  val defaultWarrantyText: String = "Manufacturer warranty applies as per brand policy.",
  val sellerLegalName: String = "NandhiApp Automotive Commerce Pvt. Ltd.",
  val sellerGstin: String = "33AABCN1234F1Z5",
  val sellerAddress: String = "Avinashi Road, Peelamedu, Coimbatore, Tamil Nadu 641004",
  val sellerState: String = "Tamil Nadu"
)

data class ShopStockMovement(
  val id: String = "",
  val productId: String = "",
  val productCode: String = "",
  val shopOrderId: String = "",
  val type: String = "",
  val delta: Int = 0,
  val previousStock: Int = 0,
  val newStock: Int = 0,
  val reason: String = "",
  val doneBy: String = "",
  val createdAtMs: Long = 0L
)

data class ShopInvoice(
  val id: String = "",
  val invoiceNumber: String = "",
  val shopOrderId: String = "",
  val orderNumber: String = "",
  val customerId: String = "",
  val customerName: String = "",
  val customerPhone: String = "",
  val billingAddress: DeliveryAddress? = null,
  val sellerLegalName: String = "",
  val sellerGstin: String = "",
  val sellerAddress: String = "",
  val sellerState: String = "",
  val items: List<ShopOrderItem> = emptyList(),
  val subtotal: Double = 0.0,
  val discountAmount: Double = 0.0,
  val taxableAmount: Double = 0.0,
  val cgstAmount: Double = 0.0,
  val sgstAmount: Double = 0.0,
  val gstAmount: Double = 0.0,
  val deliveryCharge: Double = 0.0,
  val totalAmount: Double = 0.0,
  val paymentStatus: String = "",
  val razorpayPaymentId: String = "",
  val issuedAt: String = ""
)

data class ShopPricingPreview(
  val subtotal: Double = 0.0,
  val discountAmount: Double = 0.0,
  val couponCode: String? = null,
  val gstAmount: Double = 0.0,
  val cgstAmount: Double = 0.0,
  val sgstAmount: Double = 0.0,
  val deliveryCharge: Double = 0.0,
  val totalAmount: Double = 0.0,
  val deliveryEstimateText: String = "",
  val isAuthoritativeFromServer: Boolean = false
)

data class ShopFilterState(
  val categoryId: String? = null,
  val selectedBrands: Set<String> = emptySet(),
  val minPrice: Double? = null,
  val maxPrice: Double? = null,
  val minRating: Double? = null,
  val inStockOnly: Boolean = false,
  val minDiscountPercent: Int? = null,
  val sellerFilter: SellerFilterMode = SellerFilterMode.ALL
) {
  val activeCount: Int
    get() = listOfNotNull(
      categoryId?.takeIf { it.isNotBlank() },
      selectedBrands.takeIf { it.isNotEmpty() },
      if (minPrice != null || maxPrice != null) "price" else null,
      minRating,
      if (inStockOnly) "stock" else null,
      minDiscountPercent,
      if (sellerFilter != SellerFilterMode.ALL) sellerFilter.name else null
    ).size
}

data class ShopOrderInitResult(
  val shopOrderId: String,
  val orderNumber: String,
  val razorpayOrderId: String,
  val amount: Double,
  val keyId: String
)

fun formatInr(amount: Double): String {
  val format = NumberFormat.getCurrencyInstance(Locale("en", "IN"))
  if (amount % 1.0 == 0.0) {
    format.maximumFractionDigits = 0
  } else {
    format.maximumFractionDigits = 2
    format.minimumFractionDigits = 2
  }
  return format.format(amount)
}
