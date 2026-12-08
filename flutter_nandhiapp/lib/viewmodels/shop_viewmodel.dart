import 'package:flutter/foundation.dart';
import '../models/models.dart';
import '../repository/nandhi_repository.dart';

class ShopViewModel extends ChangeNotifier {
  final NandhiRepository _repo = NandhiRepository.instance;

  String _searchQuery = '';
  String get searchQuery => _searchQuery;

  ShopFilterState _filterState = const ShopFilterState();
  ShopFilterState get filterState => _filterState;

  ShopSortOption _sortOption = ShopSortOption.relevance;
  ShopSortOption get sortOption => _sortOption;

  ShopDeliveryMethod _deliveryMethod = ShopDeliveryMethod.standard;
  ShopDeliveryMethod get deliveryMethod => _deliveryMethod;

  bool _isRefreshing = false;
  bool get isRefreshing => _isRefreshing;

  ShopViewModel() {
    _repo.addListener(notifyListeners);
  }

  List<Product> get allActiveProducts {
    final wsMap = {for (final w in _repo.workshops) w.id: w};
    return _repo.products.where((p) {
      if (p.status != ProductStatus.active) return false;
      if (!p.isWorkshopProduct) return true;
      final ws = wsMap[p.workshopId];
      return ws != null && ws.isActive && ws.isProEnabled && ws.isShopEnabled;
    }).toList();
  }

  List<Product> get dealProducts =>
      allActiveProducts.where((p) => p.isDeal || p.discountPercent >= 10).toList();

  List<Product> get newArrivals =>
      allActiveProducts.where((p) => p.isNewArrival).toList();

  List<Product> get bestSellers =>
      allActiveProducts.where((p) => p.isBestSeller || p.isFeatured).toList();

  List<Product> get wishlistProducts =>
      allActiveProducts.where((p) => _repo.wishlistProductIds.contains(p.id)).toList();

  bool isWishlisted(String productId) => _repo.wishlistProductIds.contains(productId);

  void toggleWishlist(String productId) => _repo.toggleWishlist(productId);

  List<String> get availableBrands =>
      allActiveProducts.map((p) => p.brand.trim()).where((b) => b.isNotEmpty).toSet().toList()..sort();

  List<Product> filteredProducts({bool wishlistOnly = false}) {
    final q = _searchQuery.trim().toLowerCase();
    final source = wishlistOnly ? wishlistProducts : allActiveProducts;
    var list = source.where((p) {
      if (q.isNotEmpty) {
        final match = p.name.toLowerCase().contains(q) ||
            p.brand.toLowerCase().contains(q) ||
            p.productCode.toLowerCase().contains(q) ||
            p.categoryName.toLowerCase().contains(q) ||
            p.tags.any((t) => t.toLowerCase().contains(q));
        if (!match) return false;
      }
      if (_filterState.categoryId != null && _filterState.categoryId!.isNotEmpty) {
        if (p.categoryId != _filterState.categoryId &&
            p.categoryName.toLowerCase() != _filterState.categoryId!.toLowerCase()) {
          return false;
        }
      }
      if (_filterState.selectedBrands.isNotEmpty && !_filterState.selectedBrands.contains(p.brand)) {
        return false;
      }
      if (_filterState.minPrice != null && p.price < _filterState.minPrice!) return false;
      if (_filterState.maxPrice != null && p.price > _filterState.maxPrice!) return false;
      if (_filterState.minRating != null && p.ratingAvg < _filterState.minRating!) return false;
      if (_filterState.inStockOnly && !p.isInStock) return false;
      if (_filterState.minDiscountPercent != null && p.discountPercent < _filterState.minDiscountPercent!) return false;
      switch (_filterState.sellerFilter) {
        case SellerFilterMode.all:
          break;
        case SellerFilterMode.nandhiDirect:
          if (p.isWorkshopProduct) return false;
          break;
        case SellerFilterMode.workshopPartners:
          if (!p.isWorkshopProduct) return false;
          break;
      }
      return true;
    }).toList();

    switch (_sortOption) {
      case ShopSortOption.priceLowToHigh:
        list.sort((a, b) => a.price.compareTo(b.price));
        break;
      case ShopSortOption.priceHighToLow:
        list.sort((a, b) => b.price.compareTo(a.price));
        break;
      case ShopSortOption.newest:
        list.sort((a, b) => b.createdAtMs.compareTo(a.createdAtMs));
        break;
      case ShopSortOption.bestSellers:
        list.sort((a, b) => (b.isBestSeller ? 1 : 0).compareTo(a.isBestSeller ? 1 : 0));
        break;
      case ShopSortOption.relevance:
        list.sort((a, b) => (b.isFeatured ? 1 : 0).compareTo(a.isFeatured ? 1 : 0));
        break;
    }
    return list;
  }

  int get cartCount => _repo.userCart.totalQuantity;
  Cart get cart => _repo.userCart;
  ShopPricingPreview get pricing => _repo.computeShopPricing(_deliveryMethod);

  ShopPricingPreview pricingForSingleItem(CartItem item) =>
      _repo.computeShopPricing(_deliveryMethod, overrideItems: [item]);

  Future<void> refreshCatalog() async {
    _isRefreshing = true;
    notifyListeners();
    try {
      await _repo.syncAllFromCloud(silent: true);
    } finally {
      _isRefreshing = false;
      notifyListeners();
    }
  }

  String? applyCouponWithFeedback(String rawCode) {
    final code = rawCode.trim().toUpperCase();
    if (code.isEmpty) return 'Enter a coupon code first.';
    final sub = pricing.subtotal;
    final matched = _repo.coupons.where((c) => c.isActive && c.code.toUpperCase() == code).firstOrNull;
    if (matched != null) {
      if (sub < matched.minSpend) {
        return 'Minimum order ₹${matched.minSpend} required for ${matched.code}.';
      }
      _repo.applyShopCoupon(code);
      return null;
    }
    if (code == 'WELCOME20' || code == 'NANDHI100') {
      _repo.applyShopCoupon(code);
      return null;
    }
    return 'Coupon "$code" is invalid or expired.';
  }

  void removeCoupon() => _repo.applyShopCoupon(null);

  void setSearchQuery(String q) {
    _searchQuery = q;
    notifyListeners();
  }

  void setFilterState(ShopFilterState f) {
    _filterState = f;
    notifyListeners();
  }

  void selectCategoryFilter(String? categoryId) {
    _filterState = categoryId == null
        ? _filterState.copyWith(clearCategory: true)
        : _filterState.copyWith(categoryId: categoryId);
    notifyListeners();
  }

  void setSellerFilter(SellerFilterMode mode) {
    _filterState = _filterState.copyWith(sellerFilter: mode);
    notifyListeners();
  }

  void clearAllFilters() {
    _filterState = const ShopFilterState();
    _searchQuery = '';
    _sortOption = ShopSortOption.relevance;
    notifyListeners();
  }

  void setSortOption(ShopSortOption opt) {
    _sortOption = opt;
    notifyListeners();
  }

  void setDeliveryMethod(ShopDeliveryMethod method) {
    _deliveryMethod = method;
    notifyListeners();
  }

  @override
  void dispose() {
    _repo.removeListener(notifyListeners);
    super.dispose();
  }
}
