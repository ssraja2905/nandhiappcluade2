package com.example.data.repository

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import com.example.data.firestore.OperationType
import com.example.data.firestore.ShopFirestoreService
import com.example.data.firestore.handleFirestoreError
import com.example.data.model.*
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.functions.FirebaseFunctionsException
import com.google.firebase.storage.FirebaseStorage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.UUID

object ShopRepository {

  private const val TAG = "ShopRepository"
  private const val PREFS_NAME = "nandhi_shop_sync_prefs"
  private const val KEY_PENDING_PRODUCTS = "pending_product_payloads"
  private const val KEY_LOCAL_PRODUCTS = "local_shop_products"
  private const val KEY_LOCAL_CATEGORIES = "local_shop_categories"
  private const val KEY_LOCAL_BANNERS = "local_shop_banners"
  private const val KEY_LOCAL_CONFIG = "local_shop_config"

  private var firestoreDb: FirebaseFirestore? = null
  private var shopFirestoreService: ShopFirestoreService? = null
  private var prefs: SharedPreferences? = null
  private val activeListeners = mutableListOf<ListenerRegistration>()

  private val functions: FirebaseFunctions by lazy { FirebaseFunctions.getInstance() }
  private val storage: FirebaseStorage by lazy { FirebaseStorage.getInstance() }

  // Initial state starts empty until Firestore listeners populate live data.
  private val _products = MutableStateFlow<List<Product>>(emptyList())
  val products: StateFlow<List<Product>> = _products.asStateFlow()

  private val _categories = MutableStateFlow<List<ProductCategory>>(emptyList())
  val categories: StateFlow<List<ProductCategory>> = _categories.asStateFlow()

  private val _banners = MutableStateFlow<List<ShopBanner>>(emptyList())
  val banners: StateFlow<List<ShopBanner>> = _banners.asStateFlow()

  private val _userCart = MutableStateFlow(UserCart())
  val userCart: StateFlow<UserCart> = _userCart.asStateFlow()

  private val _wishlist = MutableStateFlow(Wishlist())
  val wishlist: StateFlow<Wishlist> = _wishlist.asStateFlow()

  private val _addresses = MutableStateFlow<List<DeliveryAddress>>(emptyList())
  val addresses: StateFlow<List<DeliveryAddress>> = _addresses.asStateFlow()

  private val _shopOrders = MutableStateFlow<List<ShopOrder>>(emptyList())
  val shopOrders: StateFlow<List<ShopOrder>> = _shopOrders.asStateFlow()

  private val _shopConfig = MutableStateFlow(ShopConfig())
  val shopConfig: StateFlow<ShopConfig> = _shopConfig.asStateFlow()

  private val _stockMovements = MutableStateFlow<List<ShopStockMovement>>(emptyList())
  val stockMovements: StateFlow<List<ShopStockMovement>> = _stockMovements.asStateFlow()

  private val _isLoadingCatalog = MutableStateFlow(false)
  val isLoadingCatalog: StateFlow<Boolean> = _isLoadingCatalog.asStateFlow()

  private val _isOfflineCache = MutableStateFlow(false)
  val isOfflineCache: StateFlow<Boolean> = _isOfflineCache.asStateFlow()

  private val _shopError = MutableStateFlow<String?>(null)
  val shopError: StateFlow<String?> = _shopError.asStateFlow()

  private val _pendingSyncProductIds = MutableStateFlow<Set<String>>(emptySet())
  val pendingSyncProductIds: StateFlow<Set<String>> = _pendingSyncProductIds.asStateFlow()

  fun initialize(context: Context, db: FirebaseFirestore? = null) {
    if (db != null) {
      firestoreDb = db
      shopFirestoreService = ShopFirestoreService(db = db)
    }
    if (prefs == null) {
      prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      loadPendingSyncIds()
      hydrateLocalCaches()
    }
  }

  internal fun updateCartSnapshot(cart: Cart) {
    _userCart.value = cart
  }

  fun hydrateLocalCachesForUser(user: User? = null) {
    val isAdmin = user?.role == UserRole.ADMIN
    val isWorkshopPartner = user?.role == UserRole.WORKSHOP_PARTNER
    val partnerWorkshopId = user?.workshopId.orEmpty()
    val allLocal = mergeProducts(loadLocalProducts(), loadPendingProducts())
    val visibleLocal = if (user == null || isAdmin) {
      allLocal
    } else {
      allLocal.filter {
        it.status == ProductStatus.ACTIVE ||
          (isWorkshopPartner && partnerWorkshopId.isNotBlank() && it.workshopId == partnerWorkshopId)
      }
    }
    if (visibleLocal.isNotEmpty()) {
      _products.value = mergeProducts(_products.value, visibleLocal)
    }
    val localCats = loadLocalCategories()
    if (localCats.isNotEmpty()) {
      _categories.value = mergeCategories(_categories.value, localCats)
    }
    val localBanners = loadLocalBanners()
    if (localBanners.isNotEmpty()) {
      _banners.value = mergeBanners(_banners.value, localBanners)
    }
    loadLocalShopConfig()?.let { cfg ->
      _shopConfig.value = cfg
    }
  }

  private fun hydrateLocalCaches() = hydrateLocalCachesForUser(null)

  private fun loadPendingSyncIds() {
    val pending = loadPendingProducts()
    _pendingSyncProductIds.value = pending.map { it.id }.toSet()
  }

  private fun productToJson(product: Product): JSONObject = JSONObject().apply {
    put("id", product.id)
    put("productCode", product.productCode)
    put("name", product.name)
    put("slug", product.slug)
    put("brand", product.brand)
    put("categoryId", product.categoryId)
    put("categoryName", product.categoryName)
    put("shortDescription", product.shortDescription)
    put("description", product.description)
    put("price", product.price)
    put("mrp", product.mrp)
    put("gstRate", product.gstRate)
    put("priceIncludesGst", product.priceIncludesGst)
    put("hsnCode", product.hsnCode)
    put("stockQty", product.stockQty)
    put("lowStockThreshold", product.lowStockThreshold)
    put("maxOrderQuantity", product.maxOrderQuantity)
    put("status", product.status.wireValue)
    put("isFeatured", product.isFeatured)
    put("isDeal", product.isDeal)
    put("isBestSeller", product.isBestSeller)
    put("isNewArrival", product.isNewArrival)
    put("imageUrls", JSONArray().apply { product.imageUrls.forEach { put(it) } })
    put("thumbnailUrl", product.thumbnailUrl)
    put("specifications", JSONArray().apply {
      product.specifications.forEach { s ->
        put(JSONObject().apply { put("key", s.key); put("value", s.value) })
      }
    })
    put("compatibleVehicles", JSONArray().apply {
      product.compatibleVehicles.forEach { cv ->
        put(JSONObject().apply {
          put("make", cv.make)
          put("model", cv.model)
          put("fuelType", cv.fuelType)
          cv.yearFrom?.let { put("yearFrom", it) }
          cv.yearTo?.let { put("yearTo", it) }
        })
      }
    })
    put("warrantyText", product.warrantyText)
    put("returnPolicyText", product.returnPolicyText)
    put("deliveryEstimateText", product.deliveryEstimateText)
    put("sellerType", product.sellerType)
    put("workshopId", product.workshopId)
    put("workshopName", product.workshopName)
    put("expectedVersion", product.version)
    put("createdAtMs", product.createdAtMs)
    put("updatedAtMs", product.updatedAtMs)
  }

  private fun parseProductsFromJson(raw: String?, markPending: Boolean): List<Product> {
    if (raw.isNullOrBlank()) return emptyList()
    return try {
      val arr = JSONArray(raw)
      buildList {
        for (i in 0 until arr.length()) {
          val obj = arr.optJSONObject(i) ?: continue
          val id = obj.optString("id")
          if (id.isBlank()) continue
          val specsList = mutableListOf<ProductSpecification>()
          obj.optJSONArray("specifications")?.let { sa ->
            for (j in 0 until sa.length()) {
              val so = sa.optJSONObject(j) ?: continue
              specsList += ProductSpecification(so.optString("key"), so.optString("value"))
            }
          }
          val compatList = mutableListOf<CompatibleVehicle>()
          obj.optJSONArray("compatibleVehicles")?.let { ca ->
            for (j in 0 until ca.length()) {
              val co = ca.optJSONObject(j) ?: continue
              compatList += CompatibleVehicle(
                make = co.optString("make"),
                model = co.optString("model"),
                fuelType = co.optString("fuelType"),
                yearFrom = if (co.has("yearFrom") && !co.isNull("yearFrom")) co.optInt("yearFrom") else null,
                yearTo = if (co.has("yearTo") && !co.isNull("yearTo")) co.optInt("yearTo") else null
              )
            }
          }
          val imgUrls = mutableListOf<String>()
          obj.optJSONArray("imageUrls")?.let { ia ->
            for (j in 0 until ia.length()) {
              val u = ia.optString(j)
              if (u.isNotBlank()) imgUrls += u
            }
          }
          add(
            Product(
              id = id,
              productCode = obj.optString("productCode"),
              name = obj.optString("name"),
              slug = obj.optString("slug"),
              brand = obj.optString("brand"),
              categoryId = obj.optString("categoryId"),
              categoryName = obj.optString("categoryName"),
              shortDescription = obj.optString("shortDescription"),
              description = obj.optString("description"),
              price = obj.optDouble("price", 0.0),
              mrp = obj.optDouble("mrp", 0.0),
              gstRate = obj.optDouble("gstRate", 18.0),
              priceIncludesGst = obj.optBoolean("priceIncludesGst", true),
              hsnCode = obj.optString("hsnCode", "8708"),
              stockQty = obj.optInt("stockQty", 0),
              lowStockThreshold = obj.optInt("lowStockThreshold", 5),
              maxOrderQuantity = obj.optInt("maxOrderQuantity", 10).coerceAtLeast(1),
              status = ProductStatus.fromWire(obj.optString("status", "active")),
              isFeatured = obj.optBoolean("isFeatured", false),
              isDeal = obj.optBoolean("isDeal", false),
              isBestSeller = obj.optBoolean("isBestSeller", false),
              isNewArrival = obj.optBoolean("isNewArrival", false),
              imageUrls = imgUrls,
              thumbnailUrl = obj.optString("thumbnailUrl"),
              specifications = specsList,
              compatibleVehicles = compatList,
              warrantyText = obj.optString("warrantyText"),
              returnPolicyText = obj.optString("returnPolicyText"),
              deliveryEstimateText = obj.optString("deliveryEstimateText"),
              version = obj.optLong("expectedVersion", 1L),
              createdAtMs = obj.optLong("createdAtMs", System.currentTimeMillis()),
              updatedAtMs = obj.optLong("updatedAtMs", System.currentTimeMillis()),
              sellerType = obj.optString("sellerType", "ADMIN").ifBlank { "ADMIN" },
              workshopId = obj.optString("workshopId", ""),
              workshopName = obj.optString("workshopName", ""),
              isPendingSync = markPending
            )
          )
        }
      }
    } catch (_: Exception) {
      emptyList()
    }
  }

  private fun loadLocalProducts(): List<Product> =
    parseProductsFromJson(prefs?.getString(KEY_LOCAL_PRODUCTS, null), markPending = false)

  private fun saveLocalProduct(product: Product) {
    val p = prefs ?: return
    val existing = loadLocalProducts().filterNot { it.id == product.id } + product.copy(isPendingSync = false)
    val arr = JSONArray()
    existing.forEach { arr.put(productToJson(it)) }
    p.edit().putString(KEY_LOCAL_PRODUCTS, arr.toString()).apply()
  }

  private fun removeLocalProduct(productId: String, permanent: Boolean) {
    val p = prefs ?: return
    val updated = if (permanent) {
      loadLocalProducts().filterNot { it.id == productId }
    } else {
      loadLocalProducts().map { if (it.id == productId) it.copy(status = ProductStatus.INACTIVE) else it }
    }
    val arr = JSONArray()
    updated.forEach { arr.put(productToJson(it)) }
    p.edit().putString(KEY_LOCAL_PRODUCTS, arr.toString()).apply()
  }

  private fun loadPendingProducts(): List<Product> =
    parseProductsFromJson(prefs?.getString(KEY_PENDING_PRODUCTS, null), markPending = true)

  private fun mergeProducts(
    remote: List<Product>,
    pending: List<Product> = mergeProductLists(loadLocalProducts(), loadPendingProducts())
  ): List<Product> {
    val map = LinkedHashMap<String, Product>()
    remote.forEach { p -> map[p.id] = p }
    pending.forEach { p ->
      val existing = map[p.id]
      if (existing == null || p.updatedAtMs >= existing.updatedAtMs) {
        map[p.id] = p
      }
    }
    return map.values.sortedByDescending { it.updatedAtMs }
  }

  private fun mergeProductLists(base: List<Product>, overlay: List<Product>): List<Product> {
    val map = LinkedHashMap<String, Product>()
    base.forEach { map[it.id] = it }
    overlay.forEach { p ->
      val existing = map[p.id]
      if (existing == null || p.updatedAtMs >= existing.updatedAtMs) {
        map[p.id] = p
      }
    }
    return map.values.sortedByDescending { it.updatedAtMs }
  }

  private fun mergeCategories(
    remote: List<ProductCategory>,
    local: List<ProductCategory> = loadLocalCategories()
  ): List<ProductCategory> {
    val map = LinkedHashMap<String, ProductCategory>()
    remote.forEach { map[it.id] = it }
    local.forEach { if (!map.containsKey(it.id)) map[it.id] = it else map[it.id] = it }
    return map.values.sortedBy { it.sortOrder }
  }

  private fun mergeBanners(
    remote: List<ShopBanner>,
    local: List<ShopBanner> = loadLocalBanners()
  ): List<ShopBanner> {
    val map = LinkedHashMap<String, ShopBanner>()
    remote.forEach { map[it.id] = it }
    local.forEach { map[it.id] = it }
    return map.values.sortedBy { it.sortOrder }
  }

  private fun loadLocalCategories(): List<ProductCategory> {
    val raw = prefs?.getString(KEY_LOCAL_CATEGORIES, null) ?: return emptyList()
    return try {
      val arr = JSONArray(raw)
      buildList {
        for (i in 0 until arr.length()) {
          val o = arr.optJSONObject(i) ?: continue
          val id = o.optString("id")
          if (id.isBlank()) continue
          add(
            ProductCategory(
              id = id,
              name = o.optString("name"),
              slug = o.optString("slug"),
              iconName = o.optString("iconName", "parts"),
              sortOrder = o.optInt("sortOrder", 0),
              isActive = o.optBoolean("isActive", true)
            )
          )
        }
      }
    } catch (_: Exception) {
      emptyList()
    }
  }

  private fun saveLocalCategory(category: ProductCategory) {
    val p = prefs ?: return
    val updated = (loadLocalCategories().filterNot { it.id == category.id } + category)
      .sortedBy { it.sortOrder }
    val arr = JSONArray()
    updated.forEach { c ->
      arr.put(
        JSONObject().apply {
          put("id", c.id)
          put("name", c.name)
          put("slug", c.slug)
          put("iconName", c.iconName)
          put("sortOrder", c.sortOrder)
          put("isActive", c.isActive)
        }
      )
    }
    p.edit().putString(KEY_LOCAL_CATEGORIES, arr.toString()).apply()
  }

  private fun removeLocalCategory(categoryId: String) {
    val p = prefs ?: return
    val updated = loadLocalCategories().filterNot { it.id == categoryId }
    val arr = JSONArray()
    updated.forEach { c ->
      arr.put(
        JSONObject().apply {
          put("id", c.id)
          put("name", c.name)
          put("slug", c.slug)
          put("iconName", c.iconName)
          put("sortOrder", c.sortOrder)
          put("isActive", c.isActive)
        }
      )
    }
    p.edit().putString(KEY_LOCAL_CATEGORIES, arr.toString()).apply()
  }

  private fun loadLocalBanners(): List<ShopBanner> {
    val raw = prefs?.getString(KEY_LOCAL_BANNERS, null) ?: return emptyList()
    return try {
      val arr = JSONArray(raw)
      buildList {
        for (i in 0 until arr.length()) {
          val o = arr.optJSONObject(i) ?: continue
          val id = o.optString("id")
          if (id.isBlank()) continue
          val action = BannerActionType.entries.firstOrNull { it.name == o.optString("actionType") }
            ?: BannerActionType.NONE
          add(
            ShopBanner(
              id = id,
              title = o.optString("title"),
              subtitle = o.optString("subtitle"),
              imageUrl = o.optString("imageUrl"),
              actionType = action,
              actionTarget = o.optString("actionTarget"),
              badgeText = o.optString("badgeText"),
              sortOrder = o.optInt("sortOrder", 0),
              active = o.optBoolean("active", true)
            )
          )
        }
      }
    } catch (_: Exception) {
      emptyList()
    }
  }

  private fun saveLocalBanner(banner: ShopBanner) {
    val p = prefs ?: return
    val updated = (loadLocalBanners().filterNot { it.id == banner.id } + banner)
      .sortedBy { it.sortOrder }
    val arr = JSONArray()
    updated.forEach { b ->
      arr.put(
        JSONObject().apply {
          put("id", b.id)
          put("title", b.title)
          put("subtitle", b.subtitle)
          put("imageUrl", b.imageUrl)
          put("actionType", b.actionType.name)
          put("actionTarget", b.actionTarget)
          put("badgeText", b.badgeText)
          put("sortOrder", b.sortOrder)
          put("active", b.active)
        }
      )
    }
    p.edit().putString(KEY_LOCAL_BANNERS, arr.toString()).apply()
  }

  private fun removeLocalBanner(bannerId: String) {
    val p = prefs ?: return
    val updated = loadLocalBanners().filterNot { it.id == bannerId }
    val arr = JSONArray()
    updated.forEach { b ->
      arr.put(
        JSONObject().apply {
          put("id", b.id)
          put("title", b.title)
          put("subtitle", b.subtitle)
          put("imageUrl", b.imageUrl)
          put("actionType", b.actionType.name)
          put("actionTarget", b.actionTarget)
          put("badgeText", b.badgeText)
          put("sortOrder", b.sortOrder)
          put("active", b.active)
        }
      )
    }
    p.edit().putString(KEY_LOCAL_BANNERS, arr.toString()).apply()
  }

  private fun loadLocalShopConfig(): ShopConfig? {
    val raw = prefs?.getString(KEY_LOCAL_CONFIG, null) ?: return null
    return try {
      val o = JSONObject(raw)
      ShopConfig(
        freeDeliveryThreshold = o.optDouble("freeDeliveryThreshold", 999.0),
        standardDeliveryCharge = o.optDouble("standardDeliveryCharge", 49.0),
        expressDeliveryCharge = o.optDouble("expressDeliveryCharge", 129.0),
        standardDeliveryEta = o.optString("standardDeliveryEta", "2-4 business days"),
        expressDeliveryEta = o.optString("expressDeliveryEta", "Next business day"),
        defaultReturnPolicyText = o.optString("defaultReturnPolicyText"),
        defaultWarrantyText = o.optString("defaultWarrantyText"),
        sellerLegalName = o.optString("sellerLegalName"),
        sellerGstin = o.optString("sellerGstin"),
        sellerAddress = o.optString("sellerAddress"),
        sellerState = o.optString("sellerState", "Tamil Nadu")
      )
    } catch (_: Exception) {
      null
    }
  }

  private fun saveLocalShopConfig(config: ShopConfig) {
    val p = prefs ?: return
    val o = JSONObject().apply {
      put("freeDeliveryThreshold", config.freeDeliveryThreshold)
      put("standardDeliveryCharge", config.standardDeliveryCharge)
      put("expressDeliveryCharge", config.expressDeliveryCharge)
      put("standardDeliveryEta", config.standardDeliveryEta)
      put("expressDeliveryEta", config.expressDeliveryEta)
      put("defaultReturnPolicyText", config.defaultReturnPolicyText)
      put("defaultWarrantyText", config.defaultWarrantyText)
      put("sellerLegalName", config.sellerLegalName)
      put("sellerGstin", config.sellerGstin)
      put("sellerAddress", config.sellerAddress)
      put("sellerState", config.sellerState)
    }
    p.edit().putString(KEY_LOCAL_CONFIG, o.toString()).apply()
  }

  private fun isBackendUnavailableOrFallbackEligible(e: Exception): Boolean {
    if (_isOfflineCache.value) return true
    if (e is FirebaseFunctionsException) {
      return when (e.code) {
        FirebaseFunctionsException.Code.NOT_FOUND,
        FirebaseFunctionsException.Code.UNIMPLEMENTED,
        FirebaseFunctionsException.Code.UNAVAILABLE,
        FirebaseFunctionsException.Code.DEADLINE_EXCEEDED,
        FirebaseFunctionsException.Code.UNAUTHENTICATED -> true
        FirebaseFunctionsException.Code.PERMISSION_DENIED ->
          FirebaseAuth.getInstance().currentUser == null ||
            NandhiRepository.currentRole.value == UserRole.WORKSHOP_PARTNER
        else -> false
      }
    }
    val msg = e.message.orEmpty()
    return msg.contains("NOT_FOUND", ignoreCase = true) ||
      msg.contains("UNAVAILABLE", ignoreCase = true) ||
      msg.contains("UNIMPLEMENTED", ignoreCase = true) ||
      msg.contains("UNAUTHENTICATED", ignoreCase = true) ||
      msg.contains("Unable to resolve host", ignoreCase = true) ||
      msg.contains("network", ignoreCase = true)
  }

  fun clearError() {
    _shopError.value = null
  }

  fun startListeners(
    db: FirebaseFirestore,
    user: User,
    hasFirebaseAuth: Boolean = FirebaseAuth.getInstance().currentUser != null
  ) {
    stopListeners()
    firestoreDb = db
    _isLoadingCatalog.value = true
    _shopError.value = null

    hydrateLocalCachesForUser(user)

    val isAdmin = user.role == UserRole.ADMIN
    val isWorkshopPartner = user.role == UserRole.WORKSHOP_PARTNER
    val isCatalogManager = isAdmin || isWorkshopPartner
    val partnerWorkshopId = user.workshopId.orEmpty()
    val uid = user.id

    // Products: admins see all; workshop partners see active products plus their own drafts.
    val productsQuery = if ((isAdmin || isWorkshopPartner) && hasFirebaseAuth) {
      db.collection("products")
    } else {
      db.collection("products").whereEqualTo("status", "active")
    }
    activeListeners += productsQuery.addSnapshotListener { snapshot, error ->
      _isLoadingCatalog.value = false
      if (error != null) {
        hydrateLocalCachesForUser(user)
        if (hasFirebaseAuth) {
          _shopError.value = "Catalog sync error: ${error.localizedMessage ?: "Retry"}"
        }
        return@addSnapshotListener
      }
      if (snapshot == null) return@addSnapshotListener
      val fromCache = snapshot.metadata.isFromCache
      _isOfflineCache.value = fromCache
      val pendingIds = _pendingSyncProductIds.value
      val parsed = snapshot.documents.mapNotNull { it.toProductOrNull() }
        .filter {
          isAdmin || it.status == ProductStatus.ACTIVE ||
            (isWorkshopPartner && partnerWorkshopId.isNotBlank() && it.workshopId == partnerWorkshopId)
        }
        .map { p -> if (p.id in pendingIds) p.copy(isPendingSync = true) else p }

      val localCombined = mergeProductLists(loadLocalProducts(), loadPendingProducts())
      val merged = if (isAdmin) {
        mergeProducts(parsed, localCombined)
      } else {
        val visibleLocal = localCombined.filter {
          it.status == ProductStatus.ACTIVE ||
            (isWorkshopPartner && partnerWorkshopId.isNotBlank() && it.workshopId == partnerWorkshopId)
        }
        mergeProducts(parsed, visibleLocal)
      }
      _products.value = merged

      if (!fromCache && (isAdmin || isWorkshopPartner) && hasFirebaseAuth && pendingIds.isNotEmpty()) {
        CoroutineScope(Dispatchers.IO).launch { flushPendingProductSyncs() }
      }
    }

    // Categories
    val catsQuery = if (isAdmin && hasFirebaseAuth) {
      db.collection("productCategories")
    } else {
      db.collection("productCategories").whereEqualTo("isActive", true)
    }
    activeListeners += catsQuery.addSnapshotListener { snapshot, error ->
      if (error != null || snapshot == null) return@addSnapshotListener
      val parsed = snapshot.documents.mapNotNull { it.toProductCategoryOrNull() }
      val local = if (isAdmin) loadLocalCategories() else loadLocalCategories().filter { it.isActive }
      _categories.value = mergeCategories(parsed, local)
    }

    // Banners
    val bannersQuery = if (isAdmin && hasFirebaseAuth) {
      db.collection("banners")
    } else {
      db.collection("banners").whereEqualTo("active", true)
    }
    activeListeners += bannersQuery.addSnapshotListener { snapshot, error ->
      if (error != null || snapshot == null) return@addSnapshotListener
      val parsed = snapshot.documents.mapNotNull { it.toShopBannerOrNull() }
      val local = if (isAdmin) loadLocalBanners() else loadLocalBanners().filter { it.active }
      _banners.value = mergeBanners(parsed, local)
    }

    // Skip protected listeners until Firebase Auth is ready.
    if (!hasFirebaseAuth) {
      _isLoadingCatalog.value = false
      return
    }

    // Shop config
    activeListeners += db.collection("shopConfig").document("default")
      .addSnapshotListener { snapshot, _ ->
        if (snapshot != null && snapshot.exists()) {
          _shopConfig.value = snapshot.toShopConfigOrNull()
        }
      }

    // Customer cart, wishlist, and addresses
    if (uid.isNotBlank()) {
      activeListeners += db.collection("carts").document(uid)
        .addSnapshotListener { snapshot, _ ->
          if (snapshot != null) {
            _userCart.value = if (snapshot.exists()) snapshot.toUserCartOrNull(uid) else UserCart(uid = uid)
          }
        }

      activeListeners += db.collection("wishlists").document(uid)
        .addSnapshotListener { snapshot, _ ->
          if (snapshot != null) {
            _wishlist.value = if (snapshot.exists()) snapshot.toWishlistOrNull(uid) else Wishlist(uid = uid)
          }
        }

      activeListeners += db.collection("addresses").document(uid).collection("items")
        .addSnapshotListener { snapshot, _ ->
          if (snapshot != null) {
            _addresses.value = snapshot.documents
              .mapNotNull { it.toDeliveryAddressOrNull(uid) }
              .sortedByDescending { it.isDefault }
          }
        }
    }

    // Orders: scoped by role (admin, workshop partner, or customer).
    val ordersQuery = when {
      isAdmin -> db.collection("shopOrders")
      isWorkshopPartner && partnerWorkshopId.isNotBlank() ->
        db.collection("shopOrders").whereArrayContains("sellerWorkshopIds", partnerWorkshopId)
      else -> db.collection("shopOrders").whereEqualTo("customerId", uid)
    }
    activeListeners += ordersQuery.addSnapshotListener { snapshot, error ->
      if (error != null || snapshot == null) return@addSnapshotListener
      _shopOrders.value = snapshot.documents
        .mapNotNull { it.toShopOrderOrNull() }
        .sortedByDescending { it.createdAtMs }
    }

    // Stock movements (admin only)
    if (isAdmin) {
      activeListeners += db.collection("shopStockMovements")
        .addSnapshotListener { snapshot, _ ->
          if (snapshot != null) {
            _stockMovements.value = snapshot.documents
              .mapNotNull { it.toShopStockMovementOrNull() }
              .sortedByDescending { it.createdAtMs }
          }
        }
    }
  }

  fun stopListeners() {
    activeListeners.forEach { it.remove() }
    activeListeners.clear()
    _products.value = emptyList()
    _categories.value = emptyList()
    _banners.value = emptyList()
    _userCart.value = UserCart()
    _wishlist.value = Wishlist()
    _addresses.value = emptyList()
    _shopOrders.value = emptyList()
    _stockMovements.value = emptyList()
    _isLoadingCatalog.value = false
    _shopError.value = null
  }

  suspend fun refreshCatalogOnce(isAdmin: Boolean): Result<Unit> = withContext(Dispatchers.IO) {
    val db = firestoreDb ?: return@withContext Result.failure(IllegalStateException("Firestore unavailable"))
    val hasAuth = FirebaseAuth.getInstance().currentUser != null
    val sessionUser = NandhiRepository.authSession.value.currentUser
    val isWorkshopPartner = sessionUser?.role == UserRole.WORKSHOP_PARTNER
    val partnerWorkshopId = sessionUser?.workshopId.orEmpty()
    return@withContext try {
      _isLoadingCatalog.value = true
      val prodSnap = (if (isAdmin && hasAuth) db.collection("products") else db.collection("products").whereEqualTo("status", "active"))
        .get().await()
      _isOfflineCache.value = prodSnap.metadata.isFromCache
      val parsed = prodSnap.documents.mapNotNull { it.toProductOrNull() }
        .filter {
          isAdmin || it.status == ProductStatus.ACTIVE ||
            (isWorkshopPartner && partnerWorkshopId.isNotBlank() && it.workshopId == partnerWorkshopId)
        }
      val localCombined = mergeProductLists(loadLocalProducts(), loadPendingProducts())
      val local = if (isAdmin) {
        localCombined
      } else {
        localCombined.filter {
          it.status == ProductStatus.ACTIVE ||
            (isWorkshopPartner && partnerWorkshopId.isNotBlank() && it.workshopId == partnerWorkshopId)
        }
      }
      _products.value = mergeProducts(parsed, local)
      Result.success(Unit)
    } catch (e: Exception) {
      hydrateLocalCachesForUser(sessionUser)
      _shopError.value = e.localizedMessage ?: "Failed to refresh shop catalog."
      Result.failure(e)
    } finally {
      _isLoadingCatalog.value = false
    }
  }

  // Customer cart, wishlist, and saved addresses

  private fun currentUid(): String? =
    FirebaseAuth.getInstance().currentUser?.uid ?: NandhiRepository.authSession.value.currentUser?.id

  suspend fun addToCart(product: Product, variant: String = "", qtyToAdd: Int = 1): Result<Unit> {
    val uid = currentUid() ?: return Result.failure(IllegalStateException("Please sign in to add items to cart"))
    if (!product.isInStock || product.status != ProductStatus.ACTIVE) {
      return Result.failure(IllegalStateException("This product is currently out of stock"))
    }
    val current = _userCart.value
    val existing = current.items.firstOrNull { it.productId == product.id && it.variant == variant && !it.savedForLater }
    val maxAllowed = minOf(product.stockQty, product.maxOrderQuantity.coerceAtLeast(1))
    val targetQty = ((existing?.quantity ?: 0) + qtyToAdd).coerceAtMost(maxAllowed).coerceAtLeast(1)

    val updatedItems = if (existing != null) {
      current.items.map {
        if (it.productId == product.id && it.variant == variant && !it.savedForLater) {
          it.copy(quantity = targetQty, addedPriceSnapshot = product.price)
        } else it
      }
    } else {
      current.items + CartItem(
        productId = product.id,
        variant = variant,
        quantity = targetQty,
        addedAtMs = System.currentTimeMillis(),
        addedPriceSnapshot = product.price,
        savedForLater = false
      )
    }
    return persistCart(current.copy(uid = uid, items = updatedItems))
  }

  suspend fun updateCartItemQuantity(product: Product?, productId: String, variant: String, newQty: Int): Result<Unit> {
    val uid = currentUid() ?: return Result.failure(IllegalStateException("Sign in required"))
    val current = _userCart.value
    if (newQty <= 0) {
      return removeFromCart(productId, variant)
    }
    val maxAllowed = if (product != null) {
      minOf(product.stockQty.coerceAtLeast(1), product.maxOrderQuantity.coerceAtLeast(1))
    } else newQty
    val clampedQty = newQty.coerceIn(1, maxAllowed)
    val updatedItems = current.items.map {
      if (it.productId == productId && it.variant == variant) it.copy(quantity = clampedQty) else it
    }
    return persistCart(current.copy(uid = uid, items = updatedItems))
  }

  suspend fun removeFromCart(productId: String, variant: String): Result<Unit> {
    val uid = currentUid() ?: return Result.failure(IllegalStateException("Sign in required"))
    val current = _userCart.value
    val updatedItems = current.items.filterNot { it.productId == productId && it.variant == variant }
    return persistCart(current.copy(uid = uid, items = updatedItems))
  }

  suspend fun toggleSaveForLater(productId: String, variant: String): Result<Unit> {
    val uid = currentUid() ?: return Result.failure(IllegalStateException("Sign in required"))
    val current = _userCart.value
    val updatedItems = current.items.map {
      if (it.productId == productId && it.variant == variant) it.copy(savedForLater = !it.savedForLater) else it
    }
    return persistCart(current.copy(uid = uid, items = updatedItems))
  }

  suspend fun setCartCouponCode(couponCode: String?): Result<Unit> {
    val uid = currentUid() ?: return Result.failure(IllegalStateException("Sign in required"))
    val current = _userCart.value
    return persistCart(current.copy(uid = uid, couponCode = couponCode?.trim()?.uppercase()?.takeIf { it.isNotBlank() }))
  }

  private suspend fun persistCart(cart: UserCart): Result<Unit> = withContext(Dispatchers.IO) {
    _userCart.value = cart
    val db = firestoreDb ?: return@withContext Result.success(Unit)
    val fbUid = try { FirebaseAuth.getInstance().currentUser?.uid } catch (_: Throwable) { null }
    if (fbUid != cart.uid) {
      return@withContext Result.success(Unit)
    }
    return@withContext try {
      db.collection("carts").document(cart.uid).set(cart.toFirestoreMap()).await()
      Result.success(Unit)
    } catch (e: Exception) {
      if (isBackendUnavailableOrFallbackEligible(e)) {
        Result.success(Unit)
      } else {
        _shopError.value = e.localizedMessage
        Result.failure(e)
      }
    }
  }

  suspend fun toggleWishlist(productId: String): Result<Unit> = withContext(Dispatchers.IO) {
    val uid = currentUid() ?: return@withContext Result.failure(IllegalStateException("Please sign in to save wishlist items"))
    val currentIds = _wishlist.value.productIds.toMutableList()
    if (productId in currentIds) currentIds.remove(productId) else currentIds.add(0, productId)
    val updated = Wishlist(uid = uid, productIds = currentIds)
    _wishlist.value = updated
    val db = firestoreDb ?: return@withContext Result.success(Unit)
    val fbUid = try { FirebaseAuth.getInstance().currentUser?.uid } catch (_: Throwable) { null }
    if (fbUid != uid) {
      return@withContext Result.success(Unit)
    }
    return@withContext try {
      db.collection("wishlists").document(uid).set(updated.toFirestoreMap()).await()
      Result.success(Unit)
    } catch (e: Exception) {
      if (isBackendUnavailableOrFallbackEligible(e)) Result.success(Unit) else Result.failure(e)
    }
  }

  suspend fun saveDeliveryAddress(address: DeliveryAddress): Result<DeliveryAddress> = withContext(Dispatchers.IO) {
    val uid = currentUid() ?: return@withContext Result.failure(IllegalStateException("Sign in required"))
    val id = address.id.ifBlank { "addr_${System.currentTimeMillis()}" }
    val normalized = address.copy(
      id = id,
      uid = uid,
      phone = address.phone.filter { it.isDigit() }.takeLast(10),
      pincode = address.pincode.filter { it.isDigit() }.take(6)
    )
    val db = firestoreDb ?: return@withContext Result.failure(IllegalStateException("Firestore unavailable"))
    return@withContext try {
      val col = db.collection("addresses").document(uid).collection("items")
      if (normalized.isDefault) {
        _addresses.value.filter { it.isDefault && it.id != id }.forEach { other ->
          col.document(other.id).update("isDefault", false)
        }
      }
      col.document(id).set(normalized.toFirestoreMap(), SetOptions.merge()).await()
      Result.success(normalized)
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  suspend fun deleteDeliveryAddress(addressId: String): Result<Unit> = withContext(Dispatchers.IO) {
    val uid = currentUid() ?: return@withContext Result.failure(IllegalStateException("Sign in required"))
    val db = firestoreDb ?: return@withContext Result.failure(IllegalStateException("Firestore unavailable"))
    return@withContext try {
      db.collection("addresses").document(uid).collection("items").document(addressId).delete().await()
      Result.success(Unit)
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  // Pricing, coupons, checkout, and order management

  suspend fun applyShopCoupon(code: String, subtotal: Double): Result<Pair<String, Double>> =
    withContext(Dispatchers.IO) {
      val cleanCode = code.trim().uppercase()
      return@withContext try {
        val result = functions.getHttpsCallable("applyCoupon")
          .call(mapOf("couponCode" to cleanCode, "subtotal" to subtotal))
          .await()
        val map = result.data as? Map<*, *>
        val appliedCode = map?.get("couponCode") as? String ?: cleanCode
        val discount = (map?.get("discountAmount") as? Number)?.toDouble() ?: 0.0
        Result.success(appliedCode to discount)
      } catch (e: Exception) {
        if (isBackendUnavailableOrFallbackEligible(e)) {
          val discount = when (cleanCode) {
            "NANDHI10", "SAVE10" -> (subtotal * 0.10).coerceAtMost(500.0)
            "NANDHI100" -> if (subtotal >= 500.0) 100.0 else 0.0
            else -> return@withContext Result.failure(IllegalArgumentException("Coupon code '$cleanCode' is invalid or expired."))
          }
          if (discount <= 0.0) {
            Result.failure(IllegalArgumentException("Minimum order value not met for coupon '$cleanCode'."))
          } else {
            Result.success(cleanCode to discount)
          }
        } else {
          Result.failure(e)
        }
      }
    }

  suspend fun previewShopOrder(
    items: List<CartItem>,
    couponCode: String?,
    deliveryMethod: ShopDeliveryMethod
  ): Result<ShopPricingPreview> = withContext(Dispatchers.IO) {
    if (items.isEmpty()) {
      return@withContext Result.success(ShopPricingPreview())
    }
    return@withContext try {
      val payload = hashMapOf<String, Any?>(
        "items" to items.map {
          mapOf("productId" to it.productId, "variant" to it.variant, "quantity" to it.quantity)
        },
        "couponCode" to couponCode,
        "deliveryMethod" to deliveryMethod.wireValue
      )
      val res = functions.getHttpsCallable("previewShopOrder").call(payload).await()
      val d = res.data as? Map<*, *> ?: return@withContext Result.failure(IllegalStateException("Invalid pricing response"))
      Result.success(
        ShopPricingPreview(
          subtotal = (d["subtotal"] as? Number)?.toDouble() ?: 0.0,
          discountAmount = (d["discountAmount"] as? Number)?.toDouble() ?: 0.0,
          couponCode = d["couponCode"] as? String,
          gstAmount = (d["gstAmount"] as? Number)?.toDouble() ?: 0.0,
          cgstAmount = (d["cgstAmount"] as? Number)?.toDouble() ?: 0.0,
          sgstAmount = (d["sgstAmount"] as? Number)?.toDouble() ?: 0.0,
          deliveryCharge = (d["deliveryCharge"] as? Number)?.toDouble() ?: 0.0,
          totalAmount = (d["totalAmount"] as? Number)?.toDouble() ?: 0.0,
          deliveryEstimateText = d["deliveryEstimateText"] as? String ?: "",
          isAuthoritativeFromServer = true
        )
      )
    } catch (e: Exception) {
      val svc = shopFirestoreService
      if (svc != null) {
        svc.calculateValidatedPricing(
          items = items,
          couponCode = couponCode,
          deliveryMethod = deliveryMethod,
          config = _shopConfig.value,
          cachedProducts = _products.value
        )
      } else {
        Result.failure(e)
      }
    }
  }

  suspend fun createShopOrder(
    items: List<CartItem>,
    couponCode: String?,
    deliveryMethod: ShopDeliveryMethod,
    address: DeliveryAddress,
    customerName: String,
    customerPhone: String,
    customerEmail: String
  ): Result<ShopOrderInitResult> = withContext(Dispatchers.IO) {
    return@withContext try {
      val payload = hashMapOf<String, Any?>(
        "items" to items.map {
          mapOf("productId" to it.productId, "variant" to it.variant, "quantity" to it.quantity)
        },
        "couponCode" to couponCode,
        "deliveryMethod" to deliveryMethod.wireValue,
        "deliveryAddress" to mapOf(
          "id" to address.id,
          "uid" to address.uid,
          "label" to address.label,
          "recipientName" to address.recipientName,
          "phone" to address.phone,
          "line1" to address.line1,
          "line2" to address.line2,
          "landmark" to address.landmark,
          "city" to address.city,
          "state" to address.state,
          "pincode" to address.pincode
        ),
        "customerName" to customerName,
        "customerPhone" to customerPhone,
        "customerEmail" to customerEmail
      )
      val res = functions.getHttpsCallable("createShopOrder").call(payload).await()
      val d = res.data as? Map<*, *> ?: return@withContext Result.failure(IllegalStateException("Invalid order response"))
      Result.success(
        ShopOrderInitResult(
          shopOrderId = d["shopOrderId"] as? String ?: "",
          orderNumber = d["orderNumber"] as? String ?: "",
          razorpayOrderId = d["razorpayOrderId"] as? String ?: "",
          amount = (d["amount"] as? Number)?.toDouble() ?: 0.0,
          keyId = d["keyId"] as? String ?: com.example.BuildConfig.RAZORPAY_KEY_ID
        )
      )
    } catch (e: Exception) {
      val svc = shopFirestoreService
      if (svc != null && isBackendUnavailableOrFallbackEligible(e)) {
        val nativeResult = svc.checkoutAndCreateOrder(
          items = items,
          couponCode = couponCode,
          deliveryMethod = deliveryMethod,
          address = address,
          customerName = customerName,
          customerPhone = customerPhone,
          customerEmail = customerEmail,
          config = _shopConfig.value,
          currentCart = _userCart.value,
          cachedProducts = _products.value
        )
        if (nativeResult.isSuccess) {
          val checkedOutKeys = items.map { "${it.productId}::${it.variant}" }.toSet()
          val remaining = _userCart.value.items.filter { item ->
            item.savedForLater || "${item.productId}::${item.variant}" !in checkedOutKeys
          }
          _userCart.value = _userCart.value.copy(
            items = remaining,
            couponCode = if (remaining.any { !it.savedForLater }) _userCart.value.couponCode else null
          )
        }
        nativeResult
      } else {
        Result.failure(e)
      }
    }
  }

  suspend fun verifyShopPayment(
    shopOrderId: String,
    razorpayOrderId: String,
    razorpayPaymentId: String,
    razorpaySignature: String
  ): Result<String> = withContext(Dispatchers.IO) {
    return@withContext try {
      val res = functions.getHttpsCallable("verifyShopPayment")
        .call(
          mapOf(
            "shopOrderId" to shopOrderId,
            "orderId" to razorpayOrderId,
            "paymentId" to razorpayPaymentId,
            "signature" to razorpaySignature
          )
        )
        .await()
      val d = res.data as? Map<*, *>
      val invoiceNumber = d?.get("invoiceNumber") as? String ?: ""
      Result.success(invoiceNumber)
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  suspend fun cancelShopOrder(shopOrderId: String, reason: String): Result<Unit> = withContext(Dispatchers.IO) {
    return@withContext try {
      functions.getHttpsCallable("cancelShopOrder")
        .call(mapOf("shopOrderId" to shopOrderId, "reason" to reason))
        .await()
      Result.success(Unit)
    } catch (e: Exception) {
      val svc = shopFirestoreService
      if (svc != null && isBackendUnavailableOrFallbackEligible(e)) {
        svc.cancelOrder(shopOrderId, reason)
      } else {
        Result.failure(e)
      }
    }
  }

  suspend fun fetchOrGenerateShopInvoice(shopOrderId: String): Result<ShopInvoice> = withContext(Dispatchers.IO) {
    val db = firestoreDb ?: return@withContext Result.failure(IllegalStateException("Firestore unavailable"))
    return@withContext try {
      val existingSnap = db.collection("shopInvoices").document(shopOrderId).get().await()
      if (existingSnap.exists()) {
        existingSnap.toShopInvoiceOrNull()?.let { return@withContext Result.success(it) }
      }
      try {
        functions.getHttpsCallable("generateShopInvoice").call(mapOf("shopOrderId" to shopOrderId)).await()
        val freshSnap = db.collection("shopInvoices").document(shopOrderId).get().await()
        freshSnap.toShopInvoiceOrNull()?.let { return@withContext Result.success(it) }
      } catch (_: Exception) {
        // Fall back to generating the invoice from the order document.
      }
      val orderSnap = db.collection("shopOrders").document(shopOrderId).get().await()
      val order = orderSnap.toShopOrderOrNull()
        ?: _shopOrders.value.firstOrNull { it.id == shopOrderId }
        ?: return@withContext Result.failure(IllegalStateException("Order not found for invoice"))
      val svc = shopFirestoreService ?: ShopFirestoreService(db = db)
      Result.success(svc.buildInvoiceFromOrder(order, _shopConfig.value))
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.GET, "shopInvoices/$shopOrderId")
      Result.failure(e)
    }
  }

  // Admin catalog, stock, config, and order actions

  suspend fun uploadProductImage(
    context: Context,
    productId: String,
    imageUri: Uri,
    isMainImage: Boolean,
    onProgress: (Float) -> Unit
  ): Result<Pair<String, String?>> = withContext(Dispatchers.IO) {
    return@withContext try {
      onProgress(0.1f)
      val compressedMain = compressBitmapForStorage(context, imageUri, maxDimension = 1600, maxBytes = 2_800_000)
        ?: return@withContext Result.failure(IllegalArgumentException("Unable to decode selected image"))

      val imgId = UUID.randomUUID().toString().take(12)
      val mainRef = storage.reference.child("products/$productId/$imgId.jpg")
      val uploadTask = mainRef.putBytes(compressedMain)
      uploadTask.addOnProgressListener { snap ->
        if (snap.totalByteCount > 0) {
          onProgress(0.1f + 0.7f * (snap.bytesTransferred.toFloat() / snap.totalByteCount.toFloat()))
        }
      }
      uploadTask.await()
      val mainUrl = mainRef.downloadUrl.await().toString()

      var thumbUrl: String? = null
      if (isMainImage) {
        val thumbBytes = compressBitmapForStorage(context, imageUri, maxDimension = 420, maxBytes = 400_000)
        if (thumbBytes != null) {
          val thumbRef = storage.reference.child("products/$productId/thumb_$imgId.jpg")
          thumbRef.putBytes(thumbBytes).await()
          thumbUrl = thumbRef.downloadUrl.await().toString()
        }
      }
      onProgress(1f)
      Result.success(mainUrl to thumbUrl)
    } catch (e: Exception) {
      Log.e(TAG, "Product image upload failed: ${e.message}", e)
      Result.failure(e)
    }
  }

  suspend fun uploadBannerImage(
    context: Context,
    bannerId: String,
    imageUri: Uri,
    onProgress: (Float) -> Unit
  ): Result<String> = withContext(Dispatchers.IO) {
    return@withContext try {
      onProgress(0.15f)
      val compressed = compressBitmapForStorage(context, imageUri, maxDimension = 1600, maxBytes = 2_800_000)
        ?: return@withContext Result.failure(IllegalArgumentException("Unable to decode banner image"))
      val imgId = UUID.randomUUID().toString().take(12)
      val ref = storage.reference.child("banners/$bannerId/$imgId.jpg")
      val task = ref.putBytes(compressed)
      task.addOnProgressListener { snap ->
        if (snap.totalByteCount > 0) {
          onProgress(0.15f + 0.8f * (snap.bytesTransferred.toFloat() / snap.totalByteCount.toFloat()))
        }
      }
      task.await()
      val url = ref.downloadUrl.await().toString()
      onProgress(1f)
      Result.success(url)
    } catch (e: Exception) {
      Log.e(TAG, "Banner image upload failed: ${e.message}", e)
      Result.failure(e)
    }
  }

  private fun compressBitmapForStorage(
    context: Context,
    uri: Uri,
    maxDimension: Int,
    maxBytes: Int
  ): ByteArray? {
    val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
    val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, boundsOpts)
    var sampleSize = 1
    while (boundsOpts.outWidth / sampleSize > maxDimension * 2 || boundsOpts.outHeight / sampleSize > maxDimension * 2) {
      sampleSize *= 2
    }
    val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
    val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts) ?: return null
    val scale = minOf(1f, maxDimension.toFloat() / maxOf(decoded.width, decoded.height).coerceAtLeast(1))
    val scaled = if (scale < 1f) {
      Bitmap.createScaledBitmap(
        decoded,
        (decoded.width * scale).toInt().coerceAtLeast(1),
        (decoded.height * scale).toInt().coerceAtLeast(1),
        true
      )
    } else decoded

    var quality = 88
    var outBytes: ByteArray
    do {
      val baos = ByteArrayOutputStream()
      scaled.compress(Bitmap.CompressFormat.JPEG, quality, baos)
      outBytes = baos.toByteArray()
      quality -= 10
    } while (outBytes.size > maxBytes && quality >= 35)

    if (scaled !== decoded) scaled.recycle()
    decoded.recycle()
    return outBytes
  }

  suspend fun upsertProduct(product: Product): Result<Pair<String, Long>> = withContext(Dispatchers.IO) {
    val now = System.currentTimeMillis()
    val assignedId = product.id.ifBlank { "prod_${now}_${UUID.randomUUID().toString().take(6)}" }
    val finalSlug = product.slug.ifBlank {
      product.name.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').ifBlank { assignedId.lowercase() }
    }
    val withTimestamps = product.copy(
      id = assignedId,
      slug = finalSlug,
      createdAtMs = if (product.createdAtMs > 0L) product.createdAtMs else now,
      updatedAtMs = now
    )
    return@withContext try {
      val res = functions.getHttpsCallable("upsertProduct").call(withTimestamps.toCallablePayload()).await()
      val d = res.data as? Map<*, *>
      val returnedId = d?.get("productId") as? String ?: assignedId
      val newVer = (d?.get("version") as? Number)?.toLong() ?: (withTimestamps.version + 1)
      removePendingProductPayload(assignedId)
      val savedProduct = withTimestamps.copy(
        id = returnedId,
        version = newVer,
        updatedAtMs = System.currentTimeMillis(),
        isPendingSync = false
      )
      saveLocalProduct(savedProduct)
      _products.value = (_products.value.filterNot { it.id == assignedId || it.id == returnedId } + savedProduct)
        .sortedByDescending { it.updatedAtMs }
      Result.success(returnedId to newVer)
    } catch (e: Exception) {
      if (isBackendUnavailableOrFallbackEligible(e)) {
        // Write directly to Firestore if the callable function is unavailable.
        var syncedToFirestore = false
        val db = firestoreDb
        if (db != null) {
          try {
            db.collection("products").document(assignedId)
              .set(withTimestamps.toFirestoreMap(), SetOptions.merge())
              .await()
            syncedToFirestore = true
          } catch (fsErr: Exception) {
            Log.w(TAG, "Direct Firestore product write fallback skipped: ${fsErr.message}")
          }
        }
        val persistedProduct = withTimestamps.copy(isPendingSync = !syncedToFirestore)
        saveLocalProduct(persistedProduct)
        if (syncedToFirestore) {
          removePendingProductPayload(assignedId)
        } else {
          queuePendingProductPayload(persistedProduct)
        }
        _products.value = (_products.value.filterNot { it.id == assignedId } + persistedProduct)
          .sortedByDescending { it.updatedAtMs }
        Result.success(assignedId to persistedProduct.version)
      } else {
        Result.failure(e)
      }
    }
  }

  private fun queuePendingProductPayload(product: Product) {
    val p = prefs ?: return
    val raw = p.getString(KEY_PENDING_PRODUCTS, "[]") ?: "[]"
    val arr = try { JSONArray(raw) } catch (_: Exception) { JSONArray() }
    val newArr = JSONArray()
    for (i in 0 until arr.length()) {
      val o = arr.optJSONObject(i) ?: continue
      if (o.optString("id") != product.id) newArr.put(o)
    }
    newArr.put(productToJson(product))
    p.edit().putString(KEY_PENDING_PRODUCTS, newArr.toString()).apply()
    _pendingSyncProductIds.value = _pendingSyncProductIds.value + product.id
  }

  private fun removePendingProductPayload(productId: String) {
    val p = prefs ?: return
    val raw = p.getString(KEY_PENDING_PRODUCTS, null) ?: return
    val arr = try { JSONArray(raw) } catch (_: Exception) { return }
    val newArr = JSONArray()
    for (i in 0 until arr.length()) {
      val o = arr.optJSONObject(i) ?: continue
      if (o.optString("id") != productId) newArr.put(o)
    }
    p.edit().putString(KEY_PENDING_PRODUCTS, newArr.toString()).apply()
    _pendingSyncProductIds.value = _pendingSyncProductIds.value - productId
  }

  suspend fun flushPendingProductSyncs() = withContext(Dispatchers.IO) {
    val pendingList = loadPendingProducts()
    for (prod in pendingList) {
      try {
        functions.getHttpsCallable("upsertProduct").call(prod.toCallablePayload()).await()
        removePendingProductPayload(prod.id)
        saveLocalProduct(prod.copy(isPendingSync = false))
        _products.value = _products.value.map { if (it.id == prod.id) it.copy(isPendingSync = false) else it }
      } catch (e: Exception) {
        val db = firestoreDb
        if (db != null) {
          try {
            db.collection("products").document(prod.id)
              .set(prod.toFirestoreMap(), SetOptions.merge())
              .await()
            removePendingProductPayload(prod.id)
            saveLocalProduct(prod.copy(isPendingSync = false))
            _products.value = _products.value.map { if (it.id == prod.id) it.copy(isPendingSync = false) else it }
          } catch (fsErr: Exception) {
            Log.w(TAG, "Pending sync flush deferred for ${prod.id}: ${fsErr.message}")
          }
        } else {
          Log.w(TAG, "Pending sync flush deferred for ${prod.id}: ${e.message}")
        }
      }
    }
  }

  suspend fun deleteProduct(productId: String, permanent: Boolean, confirmCode: String = ""): Result<Unit> =
    withContext(Dispatchers.IO) {
      return@withContext try {
        functions.getHttpsCallable("deleteProduct")
          .call(mapOf("productId" to productId, "permanent" to permanent, "confirmCode" to confirmCode))
          .await()
        removePendingProductPayload(productId)
        removeLocalProduct(productId, permanent)
        _products.value = if (permanent) {
          _products.value.filterNot { it.id == productId }
        } else {
          _products.value.map { if (it.id == productId) it.copy(status = ProductStatus.INACTIVE) else it }
        }
        Result.success(Unit)
      } catch (e: Exception) {
        if (isBackendUnavailableOrFallbackEligible(e)) {
          val db = firestoreDb
          if (db != null) {
            try {
              if (permanent) {
                db.collection("products").document(productId).delete().await()
              } else {
                db.collection("products").document(productId).update("status", ProductStatus.INACTIVE.wireValue).await()
              }
            } catch (_: Exception) {}
          }
          removePendingProductPayload(productId)
          removeLocalProduct(productId, permanent)
          _products.value = if (permanent) {
            _products.value.filterNot { it.id == productId }
          } else {
            _products.value.map { if (it.id == productId) it.copy(status = ProductStatus.INACTIVE) else it }
          }
          Result.success(Unit)
        } else {
          Result.failure(e)
        }
      }
    }

  suspend fun updateProductStock(productId: String, newStockQty: Int, reason: String): Result<Unit> =
    withContext(Dispatchers.IO) {
      return@withContext try {
        functions.getHttpsCallable("updateProductStock")
          .call(mapOf("productId" to productId, "newStockQty" to newStockQty, "reason" to reason))
          .await()
        _products.value = _products.value.map {
          if (it.id == productId) it.copy(stockQty = newStockQty, updatedAtMs = System.currentTimeMillis()) else it
        }
        Result.success(Unit)
      } catch (e: Exception) {
        if (isBackendUnavailableOrFallbackEligible(e)) {
          val updated = _products.value.firstOrNull { it.id == productId }
            ?.copy(stockQty = newStockQty, updatedAtMs = System.currentTimeMillis(), isPendingSync = true)
          if (updated != null) {
            queuePendingProductPayload(updated)
            _products.value = (_products.value.filterNot { it.id == productId } + updated)
              .sortedByDescending { it.updatedAtMs }
          }
          Result.success(Unit)
        } else {
          Result.failure(e)
        }
      }
    }

  suspend fun upsertCategory(category: ProductCategory): Result<Unit> = withContext(Dispatchers.IO) {
    val id = category.id.ifBlank { "pcat_${System.currentTimeMillis()}" }
    val slug = category.slug.ifBlank {
      category.name.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').ifBlank { id.lowercase() }
    }
    val normalized = category.copy(id = id, slug = slug)
    return@withContext try {
      functions.getHttpsCallable("upsertProductCategory")
        .call(
          mapOf(
            "id" to id,
            "name" to normalized.name,
            "slug" to slug,
            "iconName" to normalized.iconName,
            "sortOrder" to normalized.sortOrder,
            "isActive" to normalized.isActive
          )
        )
        .await()
      saveLocalCategory(normalized)
      _categories.value = (_categories.value.filterNot { it.id == id } + normalized).sortedBy { it.sortOrder }
      Result.success(Unit)
    } catch (e: Exception) {
      val db = firestoreDb
      val hasFbAuth = FirebaseAuth.getInstance().currentUser != null
      if (db != null && hasFbAuth) {
        try {
          db.collection("productCategories").document(id)
            .set(normalized.toFirestoreMap(), SetOptions.merge()).await()
          saveLocalCategory(normalized)
          _categories.value = (_categories.value.filterNot { it.id == id } + normalized).sortedBy { it.sortOrder }
          return@withContext Result.success(Unit)
        } catch (inner: Exception) {
          if (!isBackendUnavailableOrFallbackEligible(e) && !isBackendUnavailableOrFallbackEligible(inner)) {
            return@withContext Result.failure(inner)
          }
        }
      }
      if (isBackendUnavailableOrFallbackEligible(e)) {
        saveLocalCategory(normalized)
        _categories.value = (_categories.value.filterNot { it.id == id } + normalized).sortedBy { it.sortOrder }
        Result.success(Unit)
      } else {
        Result.failure(e)
      }
    }
  }

  suspend fun deleteCategory(categoryId: String): Result<Unit> = withContext(Dispatchers.IO) {
    removeLocalCategory(categoryId)
    _categories.value = _categories.value.filterNot { it.id == categoryId }
    val db = firestoreDb
    val hasFbAuth = FirebaseAuth.getInstance().currentUser != null
    if (db == null || !hasFbAuth) return@withContext Result.success(Unit)
    return@withContext try {
      db.collection("productCategories").document(categoryId).delete().await()
      Result.success(Unit)
    } catch (e: Exception) {
      if (isBackendUnavailableOrFallbackEligible(e)) Result.success(Unit) else Result.failure(e)
    }
  }

  suspend fun upsertBanner(banner: ShopBanner): Result<Unit> = withContext(Dispatchers.IO) {
    val id = banner.id.ifBlank { "banner_${System.currentTimeMillis()}" }
    val normalized = banner.copy(id = id)
    return@withContext try {
      functions.getHttpsCallable("upsertShopBanner")
        .call(
          mapOf(
            "id" to id,
            "title" to normalized.title,
            "subtitle" to normalized.subtitle,
            "imageUrl" to normalized.imageUrl,
            "actionType" to normalized.actionType.name,
            "actionTarget" to normalized.actionTarget,
            "badgeText" to normalized.badgeText,
            "sortOrder" to normalized.sortOrder,
            "active" to normalized.active
          )
        )
        .await()
      saveLocalBanner(normalized)
      _banners.value = (_banners.value.filterNot { it.id == id } + normalized).sortedBy { it.sortOrder }
      Result.success(Unit)
    } catch (e: Exception) {
      val db = firestoreDb
      val hasFbAuth = FirebaseAuth.getInstance().currentUser != null
      if (db != null && hasFbAuth) {
        try {
          db.collection("banners").document(id).set(normalized.toFirestoreMap(), SetOptions.merge()).await()
          saveLocalBanner(normalized)
          _banners.value = (_banners.value.filterNot { it.id == id } + normalized).sortedBy { it.sortOrder }
          return@withContext Result.success(Unit)
        } catch (inner: Exception) {
          if (!isBackendUnavailableOrFallbackEligible(e) && !isBackendUnavailableOrFallbackEligible(inner)) {
            return@withContext Result.failure(inner)
          }
        }
      }
      if (isBackendUnavailableOrFallbackEligible(e)) {
        saveLocalBanner(normalized)
        _banners.value = (_banners.value.filterNot { it.id == id } + normalized).sortedBy { it.sortOrder }
        Result.success(Unit)
      } else {
        Result.failure(e)
      }
    }
  }

  suspend fun deleteBanner(bannerId: String): Result<Unit> = withContext(Dispatchers.IO) {
    removeLocalBanner(bannerId)
    _banners.value = _banners.value.filterNot { it.id == bannerId }
    val db = firestoreDb
    val hasFbAuth = FirebaseAuth.getInstance().currentUser != null
    if (db == null || !hasFbAuth) return@withContext Result.success(Unit)
    return@withContext try {
      db.collection("banners").document(bannerId).delete().await()
      Result.success(Unit)
    } catch (e: Exception) {
      if (isBackendUnavailableOrFallbackEligible(e)) Result.success(Unit) else Result.failure(e)
    }
  }

  suspend fun updateShopConfig(config: ShopConfig): Result<Unit> = withContext(Dispatchers.IO) {
    return@withContext try {
      functions.getHttpsCallable("updateShopConfig")
        .call(
          mapOf(
            "freeDeliveryThreshold" to config.freeDeliveryThreshold,
            "standardDeliveryCharge" to config.standardDeliveryCharge,
            "expressDeliveryCharge" to config.expressDeliveryCharge,
            "standardDeliveryEta" to config.standardDeliveryEta,
            "expressDeliveryEta" to config.expressDeliveryEta,
            "defaultReturnPolicyText" to config.defaultReturnPolicyText,
            "defaultWarrantyText" to config.defaultWarrantyText,
            "sellerLegalName" to config.sellerLegalName,
            "sellerGstin" to config.sellerGstin,
            "sellerAddress" to config.sellerAddress,
            "sellerState" to config.sellerState
          )
        )
        .await()
      saveLocalShopConfig(config)
      _shopConfig.value = config
      Result.success(Unit)
    } catch (e: Exception) {
      if (isBackendUnavailableOrFallbackEligible(e)) {
        saveLocalShopConfig(config)
        _shopConfig.value = config
        Result.success(Unit)
      } else {
        Result.failure(e)
      }
    }
  }

  suspend fun updateShopOrderStatus(shopOrderId: String, status: ShopOrderStatus, note: String = ""): Result<Unit> =
    withContext(Dispatchers.IO) {
      return@withContext try {
        functions.getHttpsCallable("updateShopOrderStatus")
          .call(mapOf("shopOrderId" to shopOrderId, "status" to status.wireValue, "note" to note))
          .await()
        Result.success(Unit)
      } catch (e: Exception) {
        val db = firestoreDb
        if (db != null) {
          try {
            db.collection("shopOrders").document(shopOrderId).set(
              mapOf(
                "status" to status.wireValue,
                "updatedAt" to FieldValue.serverTimestamp()
              ),
              SetOptions.merge()
            ).await()
            return@withContext Result.success(Unit)
          } catch (fsErr: Exception) {
            return@withContext Result.failure(fsErr)
          }
        }
        Result.failure(e)
      }
    }
}
