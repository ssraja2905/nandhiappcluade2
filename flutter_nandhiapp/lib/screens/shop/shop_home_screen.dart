import 'dart:convert';
import 'dart:typed_data';
import 'package:flutter/material.dart';
import 'package:provider/provider.dart';
import '../../models/models.dart';
import '../../repository/nandhi_repository.dart';
import '../../theme/nandhi_theme.dart';
import '../../viewmodels/shop_viewmodel.dart';
import '../../widgets/brand_widgets.dart';
import 'shop_catalog_screen.dart';
import 'shop_orders_screen.dart';
import 'shop_product_detail_screen.dart';

class ShopImageWidget extends StatelessWidget {
  final String imageUrl;
  final BoxFit fit;
  final double iconSize;

  const ShopImageWidget({
    super.key,
    required this.imageUrl,
    this.fit = BoxFit.cover,
    this.iconSize = 36,
  });

  Uint8List? _tryDecodeBase64(String raw) {
    final trimmed = raw.trim();
    if (trimmed.isEmpty || trimmed.startsWith('http://') || trimmed.startsWith('https://')) return null;
    try {
      final clean = trimmed.contains(',') ? trimmed.split(',').last : trimmed;
      if (clean.length < 24) return null;
      return base64Decode(clean);
    } catch (_) {
      return null;
    }
  }

  @override
  Widget build(BuildContext context) {
    final trimmed = imageUrl.trim();
    if (trimmed.startsWith('http://') || trimmed.startsWith('https://')) {
      return Image.network(
        trimmed,
        fit: fit,
        errorBuilder: (_, __, ___) => _placeholder(context),
      );
    }
    final bytes = _tryDecodeBase64(trimmed);
    if (bytes != null) {
      return Image.memory(
        bytes,
        fit: fit,
        errorBuilder: (_, __, ___) => _placeholder(context),
      );
    }
    return _placeholder(context);
  }

  Widget _placeholder(BuildContext context) => Container(
        color: Theme.of(context).colorScheme.surfaceContainerHighest,
        alignment: Alignment.center,
        child: Icon(Icons.inventory_2_outlined, size: iconSize, color: NandhiColors.primaryBlue),
      );
}

class ShopProductCard extends StatelessWidget {
  final Product product;
  final bool isWishlisted;
  final VoidCallback onWishlistToggle;
  final VoidCallback onTap;
  final VoidCallback? onAddToCart;

  const ShopProductCard({
    super.key,
    required this.product,
    required this.isWishlisted,
    required this.onWishlistToggle,
    required this.onTap,
    this.onAddToCart,
  });

  @override
  Widget build(BuildContext context) {
    final isDark = Theme.of(context).brightness == Brightness.dark;
    final stockLabel = !product.isInStock
        ? 'Out of stock'
        : (product.isLowStock ? 'Only ${product.stockQty} left' : 'In stock');
    final stockColor = !product.isInStock
        ? NandhiColors.errorRed
        : (product.isLowStock ? NandhiColors.accentOrange : NandhiColors.emeraldGreen);

    final isWorkshop = product.isWorkshopProduct;
    final cardBg = isWorkshop
        ? (isDark ? const Color(0xFF281F12) : const Color(0xFFFFFBEB))
        : (isDark ? NandhiColors.darkSurface : NandhiColors.canvasWhite);
    final borderColor = isWorkshop
        ? const Color(0xFFD97706)
        : (isDark ? NandhiColors.darkOutline : NandhiColors.canvasCoolGrey200);

    return Card(
      elevation: 0,
      color: cardBg,
      shape: RoundedRectangleBorder(
        borderRadius: BorderRadius.circular(14),
        side: BorderSide(color: borderColor, width: isWorkshop ? 1.5 : 1.0),
      ),
      child: InkWell(
        borderRadius: BorderRadius.circular(14),
        onTap: onTap,
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Stack(
              children: [
                ClipRRect(
                  borderRadius: const BorderRadius.vertical(top: Radius.circular(14)),
                  child: SizedBox(
                    height: 112,
                    width: double.infinity,
                    child: ShopImageWidget(imageUrl: product.primaryImageUrl),
                  ),
                ),
                if (product.discountPercent > 0)
                  Positioned(
                    left: 8,
                    top: 8,
                    child: Container(
                      padding: const EdgeInsets.symmetric(horizontal: 6, vertical: 2),
                      decoration: BoxDecoration(
                        color: NandhiColors.accentOrange,
                        borderRadius: BorderRadius.circular(6),
                      ),
                      child: Text(
                        '${product.discountPercent}% OFF',
                        style: const TextStyle(color: Colors.white, fontSize: 10, fontWeight: FontWeight.w800),
                      ),
                    ),
                  ),
                Positioned(
                  right: 4,
                  top: 4,
                  child: CircleAvatar(
                    radius: 15,
                    backgroundColor: Colors.white.withOpacity(0.9),
                    child: IconButton(
                      padding: EdgeInsets.zero,
                      iconSize: 17,
                      onPressed: onWishlistToggle,
                      icon: Icon(
                        isWishlisted ? Icons.favorite : Icons.favorite_border,
                        color: isWishlisted ? NandhiColors.nandhiRed : NandhiColors.secondaryNavy,
                      ),
                    ),
                  ),
                ),
              ],
            ),
            Expanded(
              child: Padding(
                padding: const EdgeInsets.all(10),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Container(
                      margin: const EdgeInsets.only(bottom: 4),
                      padding: const EdgeInsets.symmetric(horizontal: 6, vertical: 2),
                      decoration: BoxDecoration(
                        color: isWorkshop
                            ? const Color(0xFFD97706).withOpacity(isDark ? 0.25 : 0.16)
                            : NandhiColors.primaryBlue.withOpacity(isDark ? 0.22 : 0.10),
                        borderRadius: BorderRadius.circular(6),
                        border: Border.all(
                          color: isWorkshop ? const Color(0xFFD97706) : NandhiColors.primaryBlue.withOpacity(0.5),
                          width: 0.7,
                        ),
                      ),
                      child: Row(
                        mainAxisSize: MainAxisSize.min,
                        children: [
                          Icon(
                            isWorkshop ? Icons.storefront : Icons.verified,
                            size: 11,
                            color: isWorkshop
                                ? (isDark ? const Color(0xFFFBBF24) : const Color(0xFFB45309))
                                : NandhiColors.primaryBlue,
                          ),
                          const SizedBox(width: 4),
                          Flexible(
                            child: Text(
                              product.sellerDisplayName,
                              maxLines: 1,
                              overflow: TextOverflow.ellipsis,
                              style: TextStyle(
                                fontSize: 9.5,
                                fontWeight: FontWeight.w800,
                                color: isWorkshop
                                    ? (isDark ? const Color(0xFFFDE68A) : const Color(0xFF92400E))
                                    : NandhiColors.primaryBlue,
                              ),
                            ),
                          ),
                        ],
                      ),
                    ),
                    if (product.brand.isNotEmpty)
                      Text(
                        product.brand.toUpperCase(),
                        maxLines: 1,
                        overflow: TextOverflow.ellipsis,
                        style: const TextStyle(
                            fontSize: 9.5, fontWeight: FontWeight.w800, color: NandhiColors.primaryBlue),
                      ),
                    Text(
                      product.name,
                      maxLines: 2,
                      overflow: TextOverflow.ellipsis,
                      style: const TextStyle(fontSize: 12.5, fontWeight: FontWeight.w700, height: 1.2),
                    ),
                    const SizedBox(height: 4),
                    if (product.reviewCount > 0)
                      Row(
                        children: [
                          const Icon(Icons.star, size: 13, color: NandhiColors.ratingGold),
                          const SizedBox(width: 2),
                          Text(
                            '${product.ratingAvg} (${product.reviewCount})',
                            style: const TextStyle(fontSize: 11, fontWeight: FontWeight.w700),
                          ),
                        ],
                      ),
                    const Spacer(),
                    Row(
                      crossAxisAlignment: CrossAxisAlignment.baseline,
                      textBaseline: TextBaseline.alphabetic,
                      children: [
                        Text(
                          '₹${product.price.toStringAsFixed(0)}',
                          style: const TextStyle(fontSize: 15, fontWeight: FontWeight.w900),
                        ),
                        if (product.mrp > product.price) ...[
                          const SizedBox(width: 5),
                          Text(
                            '₹${product.mrp.toStringAsFixed(0)}',
                            style: const TextStyle(
                              fontSize: 11,
                              decoration: TextDecoration.lineThrough,
                              color: NandhiColors.textSecondary,
                            ),
                          ),
                        ],
                      ],
                    ),
                    const SizedBox(height: 3),
                    Row(
                      children: [
                        Expanded(
                          child: Text(
                            stockLabel,
                            maxLines: 1,
                            overflow: TextOverflow.ellipsis,
                            style: TextStyle(fontSize: 10.5, fontWeight: FontWeight.w700, color: stockColor),
                          ),
                        ),
                        if (onAddToCart != null && product.isInStock)
                          InkWell(
                            onTap: onAddToCart,
                            borderRadius: BorderRadius.circular(6),
                            child: Container(
                              padding: const EdgeInsets.symmetric(horizontal: 7, vertical: 3),
                              decoration: BoxDecoration(
                                color: NandhiColors.primaryBlue,
                                borderRadius: BorderRadius.circular(6),
                              ),
                              child: const Text('+ Add',
                                  style: TextStyle(color: Colors.white, fontSize: 10, fontWeight: FontWeight.w800)),
                            ),
                          ),
                      ],
                    ),
                  ],
                ),
              ),
            ),
          ],
        ),
      ),
    );
  }
}

class ShopHomeScreen extends StatefulWidget {
  const ShopHomeScreen({super.key});

  @override
  State<ShopHomeScreen> createState() => _ShopHomeScreenState();
}

class _ShopHomeScreenState extends State<ShopHomeScreen> {
  final _searchCtrl = TextEditingController();
  final _bannerController = PageController(viewportFraction: 0.94);
  int _bannerPage = 0;

  @override
  void dispose() {
    _searchCtrl.dispose();
    _bannerController.dispose();
    super.dispose();
  }

  void _openCatalog(ShopViewModel shopVm, {String? categoryId, String? title, bool wishlistOnly = false, String? query}) {
    if (query != null) {
      shopVm.setSearchQuery(query);
    } else {
      shopVm.setSearchQuery('');
    }
    shopVm.selectCategoryFilter(categoryId);
    Navigator.of(context).push(
      MaterialPageRoute(
        builder: (_) => ShopCatalogScreen(
          initialCategoryId: categoryId,
          initialTitle: title,
          wishlistOnly: wishlistOnly,
        ),
      ),
    );
  }

  void _handleBannerTap(ShopBanner banner, ShopViewModel shopVm) {
    switch (banner.actionType) {
      case BannerActionType.category:
        _openCatalog(shopVm, categoryId: banner.actionTarget, title: banner.title);
        break;
      case BannerActionType.product:
        final prod = shopVm.allActiveProducts.where((p) => p.id == banner.actionTarget).firstOrNull;
        if (prod != null) {
          Navigator.of(context).push(
            MaterialPageRoute(builder: (_) => ShopProductDetailScreen(productId: prod.id)),
          );
        } else {
          _openCatalog(shopVm, title: banner.title);
        }
        break;
      case BannerActionType.search:
        _openCatalog(shopVm, query: banner.actionTarget, title: banner.title);
        break;
      case BannerActionType.none:
        break;
    }
  }

  Widget _buildProductRow(
    String title,
    List<Product> items,
    ShopViewModel shopVm,
    NandhiRepository repo, {
    VoidCallback? onSeeAll,
  }) {
    if (items.isEmpty) return const SizedBox.shrink();
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        const SizedBox(height: 16),
        Row(
          children: [
            Expanded(child: Text(title, style: const TextStyle(fontSize: 16, fontWeight: FontWeight.w800))),
            if (onSeeAll != null)
              TextButton(onPressed: onSeeAll, child: const Text('See All')),
          ],
        ),
        const SizedBox(height: 6),
        SizedBox(
          height: 264,
          child: ListView.separated(
            scrollDirection: Axis.horizontal,
            itemCount: items.length,
            separatorBuilder: (_, __) => const SizedBox(width: 10),
            itemBuilder: (_, i) {
              final p = items[i];
              return SizedBox(
                width: 164,
                child: ShopProductCard(
                  product: p,
                  isWishlisted: shopVm.isWishlisted(p.id),
                  onWishlistToggle: () => shopVm.toggleWishlist(p.id),
                  onTap: () => Navigator.of(context).push(
                    MaterialPageRoute(builder: (_) => ShopProductDetailScreen(productId: p.id)),
                  ),
                  onAddToCart: () {
                    repo.addToCart(p);
                    ScaffoldMessenger.of(context).showSnackBar(
                      SnackBar(content: Text('${p.name} added to cart')),
                    );
                  },
                ),
              );
            },
          ),
        ),
      ],
    );
  }

  @override
  Widget build(BuildContext context) {
    final repo = context.watch<NandhiRepository>();
    final shopVm = context.watch<ShopViewModel>();
    final activeCats = repo.productCategories.where((c) => c.isActive).toList();
    final activeBanners = repo.shopBanners.where((b) => b.active).toList();
    final products = shopVm.allActiveProducts;

    return RefreshIndicator(
      onRefresh: shopVm.refreshCatalog,
      child: ListView(
        padding: const EdgeInsets.fromLTRB(16, 12, 16, 28),
        children: [
          // Search Bar + Orders & Wishlist Buttons
          Row(
            children: [
              Expanded(
                child: TextField(
                  controller: _searchCtrl,
                  textInputAction: TextInputAction.search,
                  onSubmitted: (q) => _openCatalog(shopVm, query: q, title: 'Search: ${q.trim()}'),
                  decoration: InputDecoration(
                    hintText: 'Search spares, oil, SKU, brand...',
                    prefixIcon: const Icon(Icons.search),
                    suffixIcon: IconButton(
                      tooltip: 'Search Catalog',
                      onPressed: () => _openCatalog(shopVm, query: _searchCtrl.text, title: 'All Products'),
                      icon: const Icon(Icons.arrow_forward),
                    ),
                  ),
                ),
              ),
              const SizedBox(width: 6),
              IconButton(
                tooltip: 'Wishlist',
                onPressed: () => _openCatalog(shopVm, wishlistOnly: true, title: 'Saved Wishlist'),
                icon: Badge(
                  isLabelVisible: shopVm.wishlistProducts.isNotEmpty,
                  label: Text('${shopVm.wishlistProducts.length}'),
                  child: const Icon(Icons.favorite_outline),
                ),
              ),
              IconButton(
                tooltip: 'My Shop Orders',
                onPressed: () => Navigator.of(context).push(
                  MaterialPageRoute(builder: (_) => const ShopOrdersScreen()),
                ),
                icon: const Icon(Icons.receipt_long_outlined),
              ),
            ],
          ),

          if (shopVm.isRefreshing) ...[
            const SizedBox(height: 16),
            const SkeletonBox(height: 135),
            const SizedBox(height: 12),
            const Row(
              children: [
                Expanded(child: SkeletonBox(height: 180)),
                SizedBox(width: 10),
                Expanded(child: SkeletonBox(height: 180)),
              ],
            ),
          ] else ...[
            // Promotional Banner Carousel
            if (activeBanners.isNotEmpty) ...[
              const SizedBox(height: 14),
              SizedBox(
                height: 148,
                child: PageView.builder(
                  controller: _bannerController,
                  itemCount: activeBanners.length,
                  onPageChanged: (i) => setState(() => _bannerPage = i),
                  itemBuilder: (_, i) {
                    final b = activeBanners[i];
                    return Padding(
                      padding: const EdgeInsets.only(right: 8),
                      child: InkWell(
                        onTap: () => _handleBannerTap(b, shopVm),
                        borderRadius: BorderRadius.circular(18),
                        child: Container(
                          clipBehavior: Clip.antiAlias,
                          decoration: BoxDecoration(
                            gradient: const LinearGradient(
                              colors: [NandhiColors.secondaryNavy, NandhiColors.primaryBlueDark],
                            ),
                            borderRadius: BorderRadius.circular(18),
                          ),
                          child: Stack(
                            fit: StackFit.expand,
                            children: [
                              if (b.imageUrl.isNotEmpty)
                                Opacity(
                                  opacity: 0.32,
                                  child: ShopImageWidget(imageUrl: b.imageUrl),
                                ),
                              Padding(
                                padding: const EdgeInsets.all(16),
                                child: Column(
                                  crossAxisAlignment: CrossAxisAlignment.start,
                                  mainAxisAlignment: MainAxisAlignment.center,
                                  children: [
                                    if (b.subtitle.isNotEmpty)
                                      Container(
                                        padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 3),
                                        decoration: BoxDecoration(
                                          color: NandhiColors.accentOrange,
                                          borderRadius: BorderRadius.circular(6),
                                        ),
                                        child: Text(
                                          b.subtitle,
                                          style: const TextStyle(
                                              color: Colors.white, fontSize: 10, fontWeight: FontWeight.w800),
                                        ),
                                      ),
                                    const SizedBox(height: 8),
                                    Text(
                                      b.title,
                                      maxLines: 2,
                                      overflow: TextOverflow.ellipsis,
                                      style: const TextStyle(
                                          color: Colors.white, fontSize: 18, fontWeight: FontWeight.w800),
                                    ),
                                    const SizedBox(height: 6),
                                    const Text(
                                      'Shop Now →',
                                      style: TextStyle(
                                          color: Color(0xFF93C5FD), fontSize: 12, fontWeight: FontWeight.w700),
                                    ),
                                  ],
                                ),
                              ),
                            ],
                          ),
                        ),
                      ),
                    );
                  },
                ),
              ),
              if (activeBanners.length > 1) ...[
                const SizedBox(height: 8),
                Row(
                  mainAxisAlignment: MainAxisAlignment.center,
                  children: List.generate(
                    activeBanners.length,
                    (i) => Container(
                      width: _bannerPage == i ? 16 : 6,
                      height: 6,
                      margin: const EdgeInsets.symmetric(horizontal: 3),
                      decoration: BoxDecoration(
                        color: _bannerPage == i ? NandhiColors.primaryBlue : NandhiColors.canvasCoolGrey300,
                        borderRadius: BorderRadius.circular(4),
                      ),
                    ),
                  ),
                ),
              ],
            ],

            // Categories Grid
            if (activeCats.isNotEmpty) ...[
              const SizedBox(height: 16),
              Row(
                children: [
                  const Expanded(
                    child: Text('Shop Categories', style: TextStyle(fontSize: 16, fontWeight: FontWeight.w800)),
                  ),
                  TextButton(
                    onPressed: () => _openCatalog(shopVm, title: 'All Products'),
                    child: const Text('Browse All'),
                  ),
                ],
              ),
              const SizedBox(height: 6),
              GridView.builder(
                shrinkWrap: true,
                physics: const NeverScrollableScrollPhysics(),
                itemCount: activeCats.length,
                gridDelegate: const SliverGridDelegateWithFixedCrossAxisCount(
                  crossAxisCount: 4,
                  crossAxisSpacing: 8,
                  mainAxisSpacing: 8,
                  childAspectRatio: 0.85,
                ),
                itemBuilder: (_, i) {
                  final cat = activeCats[i];
                  return InkWell(
                    onTap: () => _openCatalog(shopVm, categoryId: cat.id, title: cat.name),
                    borderRadius: BorderRadius.circular(12),
                    child: Container(
                      padding: const EdgeInsets.all(8),
                      decoration: BoxDecoration(
                        color: Theme.of(context).cardColor,
                        borderRadius: BorderRadius.circular(12),
                        border: Border.all(color: Theme.of(context).dividerColor),
                      ),
                      child: Column(
                        mainAxisAlignment: MainAxisAlignment.center,
                        children: [
                          Icon(
                            switch (cat.iconName.toLowerCase()) {
                              'oil' || 'lubricants' => Icons.oil_barrel_outlined,
                              'tire' || 'tyre' || 'tyres' => Icons.tire_repair,
                              'battery' || 'electrics' => Icons.battery_charging_full,
                              'brake' || 'brakes' => Icons.album_outlined,
                              'wash' || 'care' || 'cleaning' => Icons.local_car_wash_outlined,
                              'light' || 'lighting' || 'bulb' => Icons.lightbulb_outline,
                              'filter' || 'filters' || 'engine' => Icons.settings_outlined,
                              'tool' || 'tools' || 'accessories' => Icons.build_outlined,
                              _ => Icons.category_outlined,
                            },
                            color: NandhiColors.primaryBlue,
                            size: 28,
                          ),
                          const SizedBox(height: 6),
                          Text(
                            cat.name,
                            maxLines: 2,
                            textAlign: TextAlign.center,
                            overflow: TextOverflow.ellipsis,
                            style: const TextStyle(fontSize: 10.5, fontWeight: FontWeight.w700, height: 1.1),
                          ),
                        ],
                      ),
                    ),
                  );
                },
              ),
            ],

            // Empty State OR Product Sections (Strictly NO mock products!)
            if (products.isEmpty) ...[
              const SizedBox(height: 36),
              Card(
                elevation: 0,
                shape: RoundedRectangleBorder(
                  borderRadius: BorderRadius.circular(18),
                  side: BorderSide(color: Theme.of(context).dividerColor),
                ),
                child: Padding(
                  padding: const EdgeInsets.all(24),
                  child: Column(
                    children: [
                      const Icon(Icons.store_mall_directory_outlined, size: 52, color: NandhiColors.textTertiary),
                      const SizedBox(height: 12),
                      const Text('No products yet', style: TextStyle(fontSize: 17, fontWeight: FontWeight.w800)),
                      const SizedBox(height: 6),
                      Text(
                        'Genuine automotive parts, oils, and accessories added by Admin or authorized Workshops will appear here immediately.',
                        textAlign: TextAlign.center,
                        style: TextStyle(fontSize: 12.5, color: Theme.of(context).colorScheme.onSurfaceVariant),
                      ),
                    ],
                  ),
                ),
              ),
            ] else ...[
              _buildProductRow(
                'Deals & Offers',
                shopVm.dealProducts,
                shopVm,
                repo,
                onSeeAll: () => _openCatalog(shopVm, title: 'Deals & Offers'),
              ),
              _buildProductRow(
                'New Arrivals',
                shopVm.newArrivals,
                shopVm,
                repo,
                onSeeAll: () {
                  shopVm.setSortOption(ShopSortOption.newest);
                  _openCatalog(shopVm, title: 'New Arrivals');
                },
              ),
              _buildProductRow(
                'Best Sellers',
                shopVm.bestSellers,
                shopVm,
                repo,
                onSeeAll: () {
                  shopVm.setSortOption(ShopSortOption.bestSellers);
                  _openCatalog(shopVm, title: 'Best Sellers');
                },
              ),
              const SizedBox(height: 18),
              OutlinedButton.icon(
                onPressed: () => _openCatalog(shopVm, title: 'All Automotive Parts'),
                icon: const Icon(Icons.grid_view),
                label: Text('Explore Full Catalog (${products.length} items)'),
              ),
            ],
          ],
        ],
      ),
    );
  }
}
