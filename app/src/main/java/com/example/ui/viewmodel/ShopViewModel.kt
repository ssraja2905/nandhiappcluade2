package com.example.ui.viewmodel

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.*
import com.example.data.repository.NandhiRepository
import com.example.data.repository.ShopRepository
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

class ShopViewModel(application: Application) : AndroidViewModel(application) {

  val products = ShopRepository.products
  val categories = ShopRepository.categories
  val banners = ShopRepository.banners
  val userCart = ShopRepository.userCart
  val wishlist = ShopRepository.wishlist
  val addresses = ShopRepository.addresses
  val shopOrders = ShopRepository.shopOrders
  val shopConfig = ShopRepository.shopConfig
  val stockMovements = ShopRepository.stockMovements
  val isLoadingCatalog = ShopRepository.isLoadingCatalog
  val isOfflineCache = ShopRepository.isOfflineCache
  val shopError = ShopRepository.shopError
  val pendingSyncProductIds = ShopRepository.pendingSyncProductIds

  val cartItemCount: StateFlow<Int> = userCart
    .map { it.totalQuantity }
    .stateIn(viewModelScope, SharingStarted.Eagerly, 0)

  val activeProducts: StateFlow<List<Product>> = combine(
    products,
    NandhiRepository.workshops
  ) { list, workshops ->
    val wsById = workshops.associateBy { it.id }
    list.filter { p ->
      if (p.status != ProductStatus.ACTIVE) return@filter false
      if (p.sellerType.equals("WORKSHOP", ignoreCase = true) && p.workshopId.isNotBlank()) {
        val ws = wsById[p.workshopId]
        ws == null || (ws.isActive && ws.isShopEnabled && ws.isProEnabled)
      } else {
        true
      }
    }
  }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

  val dealsProducts: StateFlow<List<Product>> = activeProducts
    .map { list -> list.filter { it.isDeal || it.discountPercent >= 10 }.take(12) }
    .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

  val newArrivalProducts: StateFlow<List<Product>> = activeProducts
    .map { list -> list.filter { it.isNewArrival }.sortedByDescending { it.createdAtMs }.take(12) }
    .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

  val bestSellerProducts: StateFlow<List<Product>> = activeProducts
    .map { list -> list.filter { it.isBestSeller }.take(12) }
    .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

  // Catalog Search, Filter, Sort, Paging (20 per page)
  private val _searchQuery = MutableStateFlow("")
  val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

  private val _filterState = MutableStateFlow(ShopFilterState())
  val filterState: StateFlow<ShopFilterState> = _filterState.asStateFlow()

  private val _sortOption = MutableStateFlow(ShopSortOption.RELEVANCE)
  val sortOption: StateFlow<ShopSortOption> = _sortOption.asStateFlow()

  private val _catalogPageSize = MutableStateFlow(20)
  val catalogPageSize: StateFlow<Int> = _catalogPageSize.asStateFlow()

  val filteredCatalogProducts: StateFlow<List<Product>> = combine(
    activeProducts,
    searchQuery,
    filterState,
    sortOption
  ) { list, query, filters, sort ->
    val q = query.trim()
    val filtered = list.filter { p ->
      val matchesQuery = q.isBlank() ||
        p.name.contains(q, ignoreCase = true) ||
        p.brand.contains(q, ignoreCase = true) ||
        p.productCode.contains(q, ignoreCase = true) ||
        p.categoryName.contains(q, ignoreCase = true) ||
        p.shortDescription.contains(q, ignoreCase = true)
      val matchesCat = filters.categoryId.isNullOrBlank() || p.categoryId == filters.categoryId
      val matchesBrand = filters.selectedBrands.isEmpty() || p.brand in filters.selectedBrands
      val matchesMinPrice = filters.minPrice == null || p.price >= filters.minPrice
      val matchesMaxPrice = filters.maxPrice == null || p.price <= filters.maxPrice
      val matchesRating = filters.minRating == null || (p.reviewCount > 0 && p.ratingAvg >= filters.minRating)
      val matchesStock = !filters.inStockOnly || p.isInStock
      val matchesDiscount = filters.minDiscountPercent == null || p.discountPercent >= filters.minDiscountPercent
      val matchesSeller = when (filters.sellerFilter) {
        SellerFilterMode.ALL -> true
        SellerFilterMode.NANDHI_DIRECT -> !p.isWorkshopProduct
        SellerFilterMode.WORKSHOP_PARTNERS -> p.isWorkshopProduct
      }
      matchesQuery && matchesCat && matchesBrand && matchesMinPrice && matchesMaxPrice &&
        matchesRating && matchesStock && matchesDiscount && matchesSeller
    }
    when (sort) {
      ShopSortOption.RELEVANCE -> filtered.sortedWith(
        compareByDescending<Product> { it.isFeatured }.thenByDescending { it.isBestSeller }.thenByDescending { it.updatedAtMs }
      )
      ShopSortOption.PRICE_LOW_TO_HIGH -> filtered.sortedBy { it.price }
      ShopSortOption.PRICE_HIGH_TO_LOW -> filtered.sortedByDescending { it.price }
      ShopSortOption.NEWEST -> filtered.sortedByDescending { it.createdAtMs }
      ShopSortOption.BEST_SELLERS -> filtered.sortedWith(
        compareByDescending<Product> { it.isBestSeller }.thenByDescending { it.ratingAvg }
      )
    }
  }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

  val pagedCatalogProducts: StateFlow<List<Product>> = combine(
    filteredCatalogProducts,
    catalogPageSize
  ) { list, pageSize -> list.take(pageSize) }
    .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

  fun updateSearchQuery(query: String) {
    _searchQuery.value = query
    _catalogPageSize.value = 20
  }

  fun applyFilters(filters: ShopFilterState) {
    _filterState.value = filters
    _catalogPageSize.value = 20
  }

  fun clearAllFilters() {
    _filterState.value = ShopFilterState()
    _catalogPageSize.value = 20
  }

  fun setCategoryFilter(categoryId: String?) {
    _filterState.value = _filterState.value.copy(categoryId = categoryId)
    _catalogPageSize.value = 20
  }

  fun setSellerFilter(sellerFilter: SellerFilterMode) {
    _filterState.value = _filterState.value.copy(sellerFilter = sellerFilter)
    _catalogPageSize.value = 20
  }

  fun setSortOption(option: ShopSortOption) {
    _sortOption.value = option
  }

  fun loadMoreCatalogProducts() {
    if (pagedCatalogProducts.value.size < filteredCatalogProducts.value.size) {
      _catalogPageSize.value += 20
    }
  }

  // Cart & Server Pricing Preview
  private val _pricingPreview = MutableStateFlow(ShopPricingPreview())
  val pricingPreview: StateFlow<ShopPricingPreview> = _pricingPreview.asStateFlow()

  private val _isCalculatingPrice = MutableStateFlow(false)
  val isCalculatingPrice: StateFlow<Boolean> = _isCalculatingPrice.asStateFlow()

  private val _couponStatus = MutableStateFlow<String?>(null)
  val couponStatus: StateFlow<String?> = _couponStatus.asStateFlow()

  private val _selectedDeliveryMethod = MutableStateFlow(ShopDeliveryMethod.STANDARD)
  val selectedDeliveryMethod: StateFlow<ShopDeliveryMethod> = _selectedDeliveryMethod.asStateFlow()

  private val _selectedAddressId = MutableStateFlow<String?>(null)
  val selectedAddressId: StateFlow<String?> = _selectedAddressId.asStateFlow()

  private val _uiFeedbackMessage = MutableStateFlow<String?>(null)
  val uiFeedbackMessage: StateFlow<String?> = _uiFeedbackMessage.asStateFlow()

  private val _isRefreshing = MutableStateFlow(false)
  val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

  fun clearFeedbackMessage() {
    _uiFeedbackMessage.value = null
  }

  fun clearCouponStatus() {
    _couponStatus.value = null
  }

  fun refreshCatalog(isAdmin: Boolean = false) {
    viewModelScope.launch {
      _isRefreshing.value = true
      ShopRepository.refreshCatalogOnce(isAdmin)
      _isRefreshing.value = false
    }
  }

  fun retryCatalogLoad(isAdmin: Boolean = false) {
    ShopRepository.clearError()
    refreshCatalog(isAdmin)
  }

  fun addToCart(product: Product, variant: String = "", quantity: Int = 1, onDone: (Boolean, String?) -> Unit = { _, _ -> }) {
    viewModelScope.launch {
      val res = ShopRepository.addToCart(product, variant, quantity)
      res.fold(
        onSuccess = {
          _uiFeedbackMessage.value = "Added ${product.name} to cart"
          onDone(true, null)
        },
        onFailure = { err ->
          val msg = err.localizedMessage ?: "Unable to add item"
          _uiFeedbackMessage.value = msg
          onDone(false, msg)
        }
      )
    }
  }

  fun updateCartQty(productId: String, variant: String, newQty: Int) {
    val product = products.value.firstOrNull { it.id == productId }
    viewModelScope.launch {
      ShopRepository.updateCartItemQuantity(product, productId, variant, newQty)
    }
  }

  fun removeFromCart(productId: String, variant: String) {
    viewModelScope.launch {
      ShopRepository.removeFromCart(productId, variant)
    }
  }

  fun toggleSaveForLater(productId: String, variant: String) {
    viewModelScope.launch {
      ShopRepository.toggleSaveForLater(productId, variant)
    }
  }

  fun applyCoupon(code: String) {
    val cart = userCart.value
    val activeItems = cart.items.filter { !it.savedForLater }
    if (activeItems.isEmpty()) {
      _couponStatus.value = "Add items to cart before applying a coupon."
      return
    }
    val approxSubtotal = activeItems.sumOf { item ->
      val p = products.value.firstOrNull { it.id == item.productId }
      (p?.price ?: 0.0) * item.quantity
    }
    viewModelScope.launch {
      _isCalculatingPrice.value = true
      val res = ShopRepository.applyShopCoupon(code, approxSubtotal)
      res.fold(
        onSuccess = { (applied, discount) ->
          ShopRepository.setCartCouponCode(applied)
          _couponStatus.value = "Coupon $applied applied (-${formatInr(discount)})"
          refreshServerPricing(activeItems, applied, _selectedDeliveryMethod.value)
        },
        onFailure = { err ->
          _couponStatus.value = err.localizedMessage ?: "Invalid or inapplicable coupon."
        }
      )
      _isCalculatingPrice.value = false
    }
  }

  fun removeCoupon() {
    viewModelScope.launch {
      ShopRepository.setCartCouponCode(null)
      _couponStatus.value = null
      val activeItems = userCart.value.items.filter { !it.savedForLater }
      refreshServerPricing(activeItems, null, _selectedDeliveryMethod.value)
    }
  }

  fun selectDeliveryMethod(method: ShopDeliveryMethod, itemsOverride: List<CartItem>? = null) {
    _selectedDeliveryMethod.value = method
    val items = itemsOverride ?: userCart.value.items.filter { !it.savedForLater }
    refreshServerPricing(items, userCart.value.couponCode, method)
  }

  fun refreshServerPricing(
    items: List<CartItem> = userCart.value.items.filter { !it.savedForLater },
    couponCode: String? = userCart.value.couponCode,
    deliveryMethod: ShopDeliveryMethod = _selectedDeliveryMethod.value
  ) {
    if (items.isEmpty()) {
      _pricingPreview.value = ShopPricingPreview()
      return
    }
    viewModelScope.launch {
      _isCalculatingPrice.value = true
      val res = ShopRepository.previewShopOrder(items, couponCode, deliveryMethod)
      res.onSuccess { preview ->
        _pricingPreview.value = preview
      }
      _isCalculatingPrice.value = false
    }
  }

  fun toggleWishlist(productId: String) {
    viewModelScope.launch {
      ShopRepository.toggleWishlist(productId)
    }
  }

  fun selectDeliveryAddress(addressId: String) {
    _selectedAddressId.value = addressId
  }

  fun saveDeliveryAddress(address: DeliveryAddress, onDone: (Result<DeliveryAddress>) -> Unit = {}) {
    viewModelScope.launch {
      val res = ShopRepository.saveDeliveryAddress(address)
      res.onSuccess { saved -> _selectedAddressId.value = saved.id }
      onDone(res)
    }
  }

  fun deleteDeliveryAddress(addressId: String) {
    viewModelScope.launch {
      ShopRepository.deleteDeliveryAddress(addressId)
    }
  }

  fun createOrderForCheckout(
    items: List<CartItem>,
    couponCode: String?,
    deliveryMethod: ShopDeliveryMethod,
    address: DeliveryAddress,
    customerName: String,
    customerPhone: String,
    customerEmail: String,
    onResult: (Result<ShopOrderInitResult>) -> Unit
  ) {
    viewModelScope.launch {
      val res = ShopRepository.createShopOrder(
        items = items,
        couponCode = couponCode,
        deliveryMethod = deliveryMethod,
        address = address,
        customerName = customerName,
        customerPhone = customerPhone,
        customerEmail = customerEmail
      )
      onResult(res)
    }
  }

  fun cancelOrder(orderId: String, reason: String, onDone: (Result<Unit>) -> Unit = {}) {
    viewModelScope.launch {
      val res = ShopRepository.cancelShopOrder(orderId, reason)
      res.onSuccess { _uiFeedbackMessage.value = "Order cancelled and stock restored." }
      res.onFailure { _uiFeedbackMessage.value = it.localizedMessage ?: "Unable to cancel order." }
      onDone(res)
    }
  }

  fun fetchOrGenerateInvoice(orderId: String, onResult: (Result<ShopInvoice>) -> Unit) {
    viewModelScope.launch {
      onResult(ShopRepository.fetchOrGenerateShopInvoice(orderId))
    }
  }

  // Admin Operations
  fun saveAdminProduct(product: Product, onResult: (Result<Pair<String, Long>>) -> Unit) {
    viewModelScope.launch {
      onResult(ShopRepository.upsertProduct(product))
    }
  }

  fun importProductsBatch(
    productsList: List<Product>,
    onResult: (Result<Pair<Int, Int>>) -> Unit
  ) {
    viewModelScope.launch {
      var successCount = 0
      var failCount = 0
      var firstError: Throwable? = null
      productsList.forEach { prod ->
        val res = ShopRepository.upsertProduct(prod)
        if (res.isSuccess) {
          successCount++
        } else {
          failCount++
          if (firstError == null) firstError = res.exceptionOrNull()
        }
      }
      if (successCount == 0 && firstError != null) {
        onResult(Result.failure(firstError!!))
      } else {
        onResult(Result.success(successCount to failCount))
      }
    }
  }

  fun deleteAdminProduct(
    productId: String,
    permanent: Boolean,
    confirmCode: String = "",
    onResult: (Result<Unit>) -> Unit
  ) {
    viewModelScope.launch {
      onResult(ShopRepository.deleteProduct(productId, permanent, confirmCode))
    }
  }

  fun updateAdminProductStock(
    productId: String,
    newStockQty: Int,
    reason: String,
    onResult: (Result<Unit>) -> Unit
  ) {
    viewModelScope.launch {
      onResult(ShopRepository.updateProductStock(productId, newStockQty, reason))
    }
  }

  fun uploadProductImage(
    context: Context,
    productId: String,
    uri: Uri,
    isMain: Boolean,
    onProgress: (Float) -> Unit,
    onResult: (Result<Pair<String, String?>>) -> Unit
  ) {
    viewModelScope.launch {
      onResult(ShopRepository.uploadProductImage(context, productId, uri, isMain, onProgress))
    }
  }

  fun uploadBannerImage(
    context: Context,
    bannerId: String,
    uri: Uri,
    onProgress: (Float) -> Unit,
    onResult: (Result<String>) -> Unit
  ) {
    viewModelScope.launch {
      onResult(ShopRepository.uploadBannerImage(context, bannerId, uri, onProgress))
    }
  }

  fun saveCategory(category: ProductCategory, onResult: (Result<Unit>) -> Unit = {}) {
    viewModelScope.launch { onResult(ShopRepository.upsertCategory(category)) }
  }

  fun deleteCategory(categoryId: String, onResult: (Result<Unit>) -> Unit = {}) {
    viewModelScope.launch { onResult(ShopRepository.deleteCategory(categoryId)) }
  }

  fun saveBanner(banner: ShopBanner, onResult: (Result<Unit>) -> Unit = {}) {
    viewModelScope.launch { onResult(ShopRepository.upsertBanner(banner)) }
  }

  fun deleteBanner(bannerId: String, onResult: (Result<Unit>) -> Unit = {}) {
    viewModelScope.launch { onResult(ShopRepository.deleteBanner(bannerId)) }
  }

  fun saveShopConfig(config: ShopConfig, onResult: (Result<Unit>) -> Unit = {}) {
    viewModelScope.launch { onResult(ShopRepository.updateShopConfig(config)) }
  }

  fun updateOrderStatus(orderId: String, status: ShopOrderStatus, note: String = "", onResult: (Result<Unit>) -> Unit = {}) {
    viewModelScope.launch { onResult(ShopRepository.updateShopOrderStatus(orderId, status, note)) }
  }

  fun flushPendingSyncs() {
    viewModelScope.launch { ShopRepository.flushPendingProductSyncs() }
  }
}
