package com.example.ui.viewmodel

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.data.firestore.OperationType
import com.example.data.firestore.handleFirestoreError
import com.example.data.model.Cart
import com.example.data.model.CartItem
import com.example.data.model.Product
import com.example.data.model.ShopDeliveryMethod
import com.example.data.model.ShopPricingPreview
import com.example.data.repository.NandhiRepository
import com.example.data.repository.ShopRepository
import com.example.data.repository.toUserCartOrNull
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Dedicated ViewModel for the shopping cart handling real-time Firestore updates
 * from `carts/{uid}` based on the authenticated user's UID, alongside server-verified
 * pricing previews and item mutations.
 */
class CartViewModel(application: Application) : AndroidViewModel(application) {

  companion object {
    private const val TAG = "CartViewModel"
  }

  private val firestoreDb: FirebaseFirestore? by lazy {
    try {
      val databaseId = application.getString(R.string.firestore_database_id).trim()
      require(databaseId.isNotEmpty()) { "Missing firestore_database_id resource" }
      FirebaseFirestore.getInstance(databaseId)
    } catch (e: Exception) {
      Log.w(TAG, "Unable to initialize Firestore for CartViewModel: ${e.message}")
      null
    }
  }

  private var cartListenerRegistration: ListenerRegistration? = null
  private var observedUid: String? = null

  private val _cart = MutableStateFlow(Cart())
  val cart: StateFlow<Cart> = _cart.asStateFlow()

  val activeItems: StateFlow<List<CartItem>> = _cart
    .map { it.activeItems }
    .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

  val savedForLaterItems: StateFlow<List<CartItem>> = _cart
    .map { it.savedItems }
    .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

  val totalItemCount: StateFlow<Int> = _cart
    .map { it.totalQuantity }
    .stateIn(viewModelScope, SharingStarted.Eagerly, 0)

  private val _isLoading = MutableStateFlow(false)
  val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

  private val _errorMessage = MutableStateFlow<String?>(null)
  val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

  private val _pricingPreview = MutableStateFlow(ShopPricingPreview())
  val pricingPreview: StateFlow<ShopPricingPreview> = _pricingPreview.asStateFlow()

  private val _isCalculatingPrice = MutableStateFlow(false)
  val isCalculatingPrice: StateFlow<Boolean> = _isCalculatingPrice.asStateFlow()

  private val _couponStatus = MutableStateFlow<String?>(null)
  val couponStatus: StateFlow<String?> = _couponStatus.asStateFlow()

  private val _selectedDeliveryMethod = MutableStateFlow(ShopDeliveryMethod.STANDARD)
  val selectedDeliveryMethod: StateFlow<ShopDeliveryMethod> = _selectedDeliveryMethod.asStateFlow()

  init {
    // Keep CartViewModel synchronized with shared ShopRepository cart state
    viewModelScope.launch {
      ShopRepository.userCart.collect { repoCart ->
        if (repoCart != _cart.value) {
          _cart.value = repoCart
        }
      }
    }

    // Automatically bind/unbind real-time Firestore listener when auth session changes
    viewModelScope.launch {
      NandhiRepository.authSession.collect { session ->
        val uid = session.currentUser?.id.orEmpty()
        if (session.isAuthenticated && uid.isNotBlank()) {
          observeCartForUid(uid)
        } else {
          stopListening()
        }
      }
    }
  }

  /**
   * Attaches a real-time Firestore snapshot listener on `carts/{uid}` when the
   * corresponding FirebaseAuth user is signed in.
   */
  fun observeCartForUid(uid: String) {
    val cleanUid = uid.trim()
    if (cleanUid.isBlank()) {
      stopListening()
      return
    }
    if (observedUid == cleanUid && cartListenerRegistration != null) return

    cartListenerRegistration?.remove()
    cartListenerRegistration = null
    observedUid = cleanUid

    val fbUid = try {
      FirebaseAuth.getInstance().currentUser?.uid
    } catch (_: Throwable) {
      null
    }

    // Security rules strictly require request.auth.uid == uid on carts/{uid}
    if (fbUid != cleanUid) {
      val localCart = ShopRepository.userCart.value
      val seeded = if (localCart.uid == cleanUid) localCart else Cart(uid = cleanUid)
      _cart.value = seeded
      _isLoading.value = false
      return
    }

    val db = firestoreDb ?: return
    _isLoading.value = true
    _errorMessage.value = null

    cartListenerRegistration = db.collection("carts").document(cleanUid)
      .addSnapshotListener { snapshot, error ->
        _isLoading.value = false
        if (error != null) {
          handleFirestoreError(error, OperationType.GET, "carts/$cleanUid")
          _errorMessage.value = error.localizedMessage ?: "Unable to sync cart."
          return@addSnapshotListener
        }
        if (snapshot != null) {
          val updatedCart = if (snapshot.exists()) {
            snapshot.toUserCartOrNull(cleanUid)
          } else {
            Cart(uid = cleanUid)
          }
          _cart.value = updatedCart
          ShopRepository.updateCartSnapshot(updatedCart)
        }
      }
  }

  fun stopListening() {
    cartListenerRegistration?.remove()
    cartListenerRegistration = null
    observedUid = null
    _cart.value = Cart()
    _pricingPreview.value = ShopPricingPreview()
    _couponStatus.value = null
    _isLoading.value = false
    _errorMessage.value = null
  }

  fun clearError() {
    _errorMessage.value = null
  }

  fun clearCouponStatus() {
    _couponStatus.value = null
  }

  fun addItem(
    product: Product,
    variant: String = "",
    quantity: Int = 1,
    onDone: (Boolean, String?) -> Unit = { _, _ -> }
  ) {
    viewModelScope.launch {
      val res = ShopRepository.addToCart(product, variant, quantity)
      res.fold(
        onSuccess = {
          _cart.value = ShopRepository.userCart.value
          onDone(true, null)
        },
        onFailure = { err ->
          val msg = err.localizedMessage ?: "Unable to add item to cart"
          _errorMessage.value = msg
          onDone(false, msg)
        }
      )
    }
  }

  fun updateQuantity(productId: String, variant: String, newQty: Int) {
    val product = ShopRepository.products.value.firstOrNull { it.id == productId }
    viewModelScope.launch {
      ShopRepository.updateCartItemQuantity(product, productId, variant, newQty)
      _cart.value = ShopRepository.userCart.value
    }
  }

  fun removeItem(productId: String, variant: String) {
    viewModelScope.launch {
      ShopRepository.removeFromCart(productId, variant)
      _cart.value = ShopRepository.userCart.value
    }
  }

  fun toggleSaveForLater(productId: String, variant: String) {
    viewModelScope.launch {
      ShopRepository.toggleSaveForLater(productId, variant)
      _cart.value = ShopRepository.userCart.value
    }
  }

  fun selectDeliveryMethod(method: ShopDeliveryMethod) {
    _selectedDeliveryMethod.value = method
    refreshPricingPreview()
  }

  fun applyCoupon(code: String) {
    val active = _cart.value.activeItems
    if (active.isEmpty()) {
      _couponStatus.value = "Add items to cart before applying a coupon."
      return
    }
    val products = ShopRepository.products.value
    val approxSubtotal = active.sumOf { item ->
      val p = products.firstOrNull { it.id == item.productId }
      (p?.price ?: item.addedPriceSnapshot ?: 0.0) * item.quantity
    }
    viewModelScope.launch {
      _isCalculatingPrice.value = true
      val res = ShopRepository.applyShopCoupon(code, approxSubtotal)
      res.fold(
        onSuccess = { (applied, _) ->
          ShopRepository.setCartCouponCode(applied)
          _cart.value = ShopRepository.userCart.value
          _couponStatus.value = "Coupon $applied applied"
          refreshPricingPreview()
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
      _cart.value = ShopRepository.userCart.value
      _couponStatus.value = null
      refreshPricingPreview()
    }
  }

  fun refreshPricingPreview() {
    val currentCart = _cart.value
    val active = currentCart.activeItems
    if (active.isEmpty()) {
      _pricingPreview.value = ShopPricingPreview()
      return
    }
    viewModelScope.launch {
      _isCalculatingPrice.value = true
      val res = ShopRepository.previewShopOrder(
        items = active,
        couponCode = currentCart.couponCode,
        deliveryMethod = _selectedDeliveryMethod.value
      )
      res.onSuccess { _pricingPreview.value = it }
      _isCalculatingPrice.value = false
    }
  }

  override fun onCleared() {
    super.onCleared()
    cartListenerRegistration?.remove()
    cartListenerRegistration = null
  }
}
