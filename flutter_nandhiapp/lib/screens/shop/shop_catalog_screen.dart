import 'package:flutter/material.dart';
import 'package:provider/provider.dart';
import '../../models/models.dart';
import '../../repository/nandhi_repository.dart';
import '../../theme/nandhi_theme.dart';
import '../../viewmodels/shop_viewmodel.dart';
import 'shop_cart_screen.dart';
import 'shop_home_screen.dart';
import 'shop_product_detail_screen.dart';

class ShopCatalogScreen extends StatefulWidget {
  final String? initialCategoryId;
  final String? initialTitle;
  final bool wishlistOnly;

  const ShopCatalogScreen({
    super.key,
    this.initialCategoryId,
    this.initialTitle,
    this.wishlistOnly = false,
  });

  @override
  State<ShopCatalogScreen> createState() => _ShopCatalogScreenState();
}

class _ShopCatalogScreenState extends State<ShopCatalogScreen> {
  final _searchCtrl = TextEditingController();
  int _pageLimit = 20;

  @override
  void initState() {
    super.initState();
    final vm = context.read<ShopViewModel>();
    _searchCtrl.text = vm.searchQuery;
  }

  @override
  void dispose() {
    _searchCtrl.dispose();
    super.dispose();
  }

  void _openFilterSheet(ShopViewModel vm, NandhiRepository repo) {
    var draft = vm.filterState;
    showModalBottomSheet(
      context: context,
      isScrollControlled: true,
      showDragHandle: true,
      builder: (ctx) => StatefulBuilder(
        builder: (ctx, setState) => Padding(
          padding: EdgeInsets.fromLTRB(16, 0, 16, MediaQuery.of(ctx).viewInsets.bottom + 20),
          child: SingleChildScrollView(
            child: Column(
              mainAxisSize: MainAxisSize.min,
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Row(
                  children: [
                    const Expanded(
                      child: Text('Filter Products', style: TextStyle(fontSize: 17, fontWeight: FontWeight.w800)),
                    ),
                    TextButton(
                      onPressed: () => setState(() => draft = const ShopFilterState()),
                      child: const Text('Reset'),
                    ),
                  ],
                ),
                const SizedBox(height: 8),
                const Text('Seller Source', style: TextStyle(fontWeight: FontWeight.w700, fontSize: 13)),
                const SizedBox(height: 6),
                Wrap(
                  spacing: 6,
                  children: SellerFilterMode.values.map((m) {
                    return ChoiceChip(
                      label: Text(m.label),
                      selected: draft.sellerFilter == m,
                      onSelected: (_) => setState(() => draft = draft.copyWith(sellerFilter: m)),
                    );
                  }).toList(),
                ),
                const SizedBox(height: 12),
                if (repo.productCategories.isNotEmpty) ...[
                  const Text('Category', style: TextStyle(fontWeight: FontWeight.w700, fontSize: 13)),
                  const SizedBox(height: 6),
                  Wrap(
                    spacing: 6,
                    children: repo.productCategories.map((c) {
                      final active = draft.categoryId == c.id;
                      return ChoiceChip(
                        label: Text(c.name),
                        selected: active,
                        onSelected: (v) => setState(() => draft = v
                            ? draft.copyWith(categoryId: c.id)
                            : draft.copyWith(clearCategory: true)),
                      );
                    }).toList(),
                  ),
                  const SizedBox(height: 12),
                ],
                if (vm.availableBrands.isNotEmpty) ...[
                  const Text('Brand', style: TextStyle(fontWeight: FontWeight.w700, fontSize: 13)),
                  const SizedBox(height: 6),
                  Wrap(
                    spacing: 6,
                    children: vm.availableBrands.map((b) {
                      final active = draft.selectedBrands.contains(b);
                      return FilterChip(
                        label: Text(b),
                        selected: active,
                        onSelected: (v) => setState(() {
                          final next = Set<String>.from(draft.selectedBrands);
                          if (v) {
                            next.add(b);
                          } else {
                            next.remove(b);
                          }
                          draft = draft.copyWith(selectedBrands: next);
                        }),
                      );
                    }).toList(),
                  ),
                  const SizedBox(height: 12),
                ],
                const Text('Price Ceiling', style: TextStyle(fontWeight: FontWeight.w700, fontSize: 13)),
                const SizedBox(height: 6),
                Wrap(
                  spacing: 6,
                  children: [500.0, 1500.0, 3000.0, 7500.0].map((maxP) {
                    return ChoiceChip(
                      label: Text('Under ₹${maxP.toInt()}'),
                      selected: draft.maxPrice == maxP,
                      onSelected: (v) => setState(
                        () => draft = v ? draft.copyWith(maxPrice: maxP) : draft.copyWith(clearPrice: true),
                      ),
                    );
                  }).toList(),
                ),
                const SizedBox(height: 12),
                const Text('Minimum Rating & Discount', style: TextStyle(fontWeight: FontWeight.w700, fontSize: 13)),
                const SizedBox(height: 6),
                Wrap(
                  spacing: 6,
                  children: [
                    ChoiceChip(
                      label: const Text('4★ & up'),
                      selected: draft.minRating == 4.0,
                      onSelected: (v) => setState(
                        () => draft = v ? draft.copyWith(minRating: 4.0) : draft.copyWith(clearRating: true),
                      ),
                    ),
                    ChoiceChip(
                      label: const Text('10%+ OFF'),
                      selected: draft.minDiscountPercent == 10,
                      onSelected: (v) => setState(
                        () => draft = v
                            ? draft.copyWith(minDiscountPercent: 10)
                            : draft.copyWith(clearDiscount: true),
                      ),
                    ),
                    ChoiceChip(
                      label: const Text('20%+ OFF'),
                      selected: draft.minDiscountPercent == 20,
                      onSelected: (v) => setState(
                        () => draft = v
                            ? draft.copyWith(minDiscountPercent: 20)
                            : draft.copyWith(clearDiscount: true),
                      ),
                    ),
                  ],
                ),
                SwitchListTile(
                  contentPadding: EdgeInsets.zero,
                  title: const Text('In Stock Only', style: TextStyle(fontWeight: FontWeight.w700)),
                  value: draft.inStockOnly,
                  onChanged: (v) => setState(() => draft = draft.copyWith(inStockOnly: v)),
                ),
                const SizedBox(height: 10),
                SizedBox(
                  width: double.infinity,
                  child: ElevatedButton(
                    onPressed: () {
                      vm.setFilterState(draft);
                      Navigator.pop(ctx);
                    },
                    child: const Text('Apply Filters'),
                  ),
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }

  void _openSortSheet(ShopViewModel vm) {
    showModalBottomSheet(
      context: context,
      showDragHandle: true,
      builder: (ctx) => Padding(
        padding: const EdgeInsets.fromLTRB(16, 0, 16, 20),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            const Text('Sort Products', style: TextStyle(fontSize: 17, fontWeight: FontWeight.w800)),
            const SizedBox(height: 6),
            ...ShopSortOption.values.map(
              (opt) => RadioListTile<ShopSortOption>(
                title: Text(opt.label),
                value: opt,
                groupValue: vm.sortOption,
                onChanged: (v) {
                  vm.setSortOption(v!);
                  Navigator.pop(ctx);
                },
              ),
            ),
          ],
        ),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final repo = context.watch<NandhiRepository>();
    final shopVm = context.watch<ShopViewModel>();
    final items = shopVm.filteredProducts(wishlistOnly: widget.wishlistOnly);
    final visibleItems = items.take(_pageLimit).toList();
    final f = shopVm.filterState;

    return Scaffold(
      appBar: AppBar(
        title: Text(widget.initialTitle ?? 'Shop Catalog'),
        actions: [
          IconButton(
            tooltip: 'Cart',
            onPressed: () => Navigator.of(context).push(
              MaterialPageRoute(builder: (_) => const ShopCartScreen()),
            ),
            icon: Badge(
              isLabelVisible: shopVm.cartCount > 0,
              label: Text('${shopVm.cartCount}'),
              child: const Icon(Icons.shopping_cart_outlined),
            ),
          ),
        ],
      ),
      body: Column(
        children: [
          Padding(
            padding: const EdgeInsets.fromLTRB(16, 10, 16, 6),
            child: Column(
              children: [
                TextField(
                  controller: _searchCtrl,
                  onChanged: shopVm.setSearchQuery,
                  decoration: InputDecoration(
                    hintText: 'Filter by product name, brand, SKU...',
                    prefixIcon: const Icon(Icons.search),
                    suffixIcon: _searchCtrl.text.isNotEmpty
                        ? IconButton(
                            onPressed: () {
                              _searchCtrl.clear();
                              shopVm.setSearchQuery('');
                            },
                            icon: const Icon(Icons.clear),
                          )
                        : null,
                  ),
                ),
                const SizedBox(height: 8),
                if (repo.productCategories.any((c) => c.isActive)) ...[
                  SizedBox(
                    height: 36,
                    child: ListView(
                      scrollDirection: Axis.horizontal,
                      children: [
                        Padding(
                          padding: const EdgeInsets.only(right: 6),
                          child: ChoiceChip(
                            avatar: const Icon(Icons.grid_view_rounded, size: 15),
                            label: const Text('All', style: TextStyle(fontSize: 11.5)),
                            selected: f.categoryId == null || f.categoryId!.isEmpty,
                            onSelected: (_) => shopVm.selectCategoryFilter(null),
                          ),
                        ),
                        ...repo.productCategories.where((c) => c.isActive).map((cat) {
                          final selected = f.categoryId == cat.id;
                          return Padding(
                            padding: const EdgeInsets.only(right: 6),
                            child: ChoiceChip(
                              label: Text(cat.name, style: const TextStyle(fontSize: 11.5)),
                              selected: selected,
                              onSelected: (_) => shopVm.selectCategoryFilter(selected ? null : cat.id),
                            ),
                          );
                        }),
                      ],
                    ),
                  ),
                  const SizedBox(height: 6),
                ],
                SizedBox(
                  height: 36,
                  child: ListView(
                    scrollDirection: Axis.horizontal,
                    children: SellerFilterMode.values.map((m) {
                      final selected = f.sellerFilter == m;
                      return Padding(
                        padding: const EdgeInsets.only(right: 6),
                        child: ChoiceChip(
                          avatar: Icon(
                            m == SellerFilterMode.workshopPartners
                                ? Icons.storefront
                                : (m == SellerFilterMode.nandhiDirect ? Icons.verified : Icons.apps),
                            size: 15,
                          ),
                          label: Text(m.label, style: const TextStyle(fontSize: 11.5)),
                          selected: selected,
                          onSelected: (_) => shopVm.setSellerFilter(m),
                        ),
                      );
                    }).toList(),
                  ),
                ),
                const SizedBox(height: 8),
                Row(
                  children: [
                    OutlinedButton.icon(
                      onPressed: () => _openFilterSheet(shopVm, repo),
                      icon: const Icon(Icons.tune, size: 17),
                      label: Text(f.activeCount > 0 ? 'Filters (${f.activeCount})' : 'Filters'),
                    ),
                    const SizedBox(width: 8),
                    OutlinedButton.icon(
                      onPressed: () => _openSortSheet(shopVm),
                      icon: const Icon(Icons.sort, size: 17),
                      label: Text(shopVm.sortOption.label),
                    ),
                    const Spacer(),
                    Text('${items.length} items',
                        style: TextStyle(fontSize: 12, color: Theme.of(context).colorScheme.onSurfaceVariant)),
                  ],
                ),
                if (f.activeCount > 0 || shopVm.searchQuery.isNotEmpty) ...[
                  const SizedBox(height: 6),
                  SizedBox(
                    height: 36,
                    child: ListView(
                      scrollDirection: Axis.horizontal,
                      children: [
                        if (f.sellerFilter != SellerFilterMode.all)
                          Padding(
                            padding: const EdgeInsets.only(right: 6),
                            child: InputChip(
                              label: Text(f.sellerFilter.label),
                              onDeleted: () => shopVm.setSellerFilter(SellerFilterMode.all),
                            ),
                          ),
                        if (f.categoryId != null)
                          Padding(
                            padding: const EdgeInsets.only(right: 6),
                            child: InputChip(
                              label: Text(repo.productCategories
                                      .where((c) => c.id == f.categoryId)
                                      .firstOrNull
                                      ?.name ??
                                  f.categoryId!),
                              onDeleted: () => shopVm.setFilterState(f.copyWith(clearCategory: true)),
                            ),
                          ),
                        ...f.selectedBrands.map(
                          (b) => Padding(
                            padding: const EdgeInsets.only(right: 6),
                            child: InputChip(
                              label: Text(b),
                              onDeleted: () {
                                final next = Set<String>.from(f.selectedBrands)..remove(b);
                                shopVm.setFilterState(f.copyWith(selectedBrands: next));
                              },
                            ),
                          ),
                        ),
                        if (f.maxPrice != null)
                          Padding(
                            padding: const EdgeInsets.only(right: 6),
                            child: InputChip(
                              label: Text('<= ₹${f.maxPrice!.toInt()}'),
                              onDeleted: () => shopVm.setFilterState(f.copyWith(clearPrice: true)),
                            ),
                          ),
                        if (f.inStockOnly)
                          Padding(
                            padding: const EdgeInsets.only(right: 6),
                            child: InputChip(
                              label: const Text('In stock'),
                              onDeleted: () => shopVm.setFilterState(f.copyWith(inStockOnly: false)),
                            ),
                          ),
                        ActionChip(
                          label: const Text('Clear all'),
                          onPressed: () {
                            _searchCtrl.clear();
                            shopVm.clearAllFilters();
                          },
                        ),
                      ],
                    ),
                  ),
                ],
              ],
            ),
          ),
          Expanded(
            child: visibleItems.isEmpty
                ? Center(
                    child: Column(
                      mainAxisSize: MainAxisSize.min,
                      children: [
                        const Icon(Icons.inventory_2_outlined, size: 48, color: NandhiColors.textTertiary),
                        const SizedBox(height: 10),
                        Text(
                          widget.wishlistOnly ? 'No wishlist products yet' : 'No products yet',
                          style: const TextStyle(fontWeight: FontWeight.w800, fontSize: 16),
                        ),
                        if (f.activeCount > 0 || shopVm.searchQuery.isNotEmpty) ...[
                          const SizedBox(height: 8),
                          TextButton(
                            onPressed: () {
                              _searchCtrl.clear();
                              shopVm.clearAllFilters();
                            },
                            child: const Text('Clear all filters'),
                          ),
                        ],
                      ],
                    ),
                  )
                : ListView(
                    padding: const EdgeInsets.fromLTRB(16, 6, 16, 28),
                    children: [
                      GridView.builder(
                        shrinkWrap: true,
                        physics: const NeverScrollableScrollPhysics(),
                        itemCount: visibleItems.length,
                        gridDelegate: const SliverGridDelegateWithFixedCrossAxisCount(
                          crossAxisCount: 2,
                          crossAxisSpacing: 10,
                          mainAxisSpacing: 10,
                          childAspectRatio: 0.60,
                        ),
                        itemBuilder: (_, i) {
                          final p = visibleItems[i];
                          return ShopProductCard(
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
                          );
                        },
                      ),
                      if (visibleItems.length < items.length) ...[
                        const SizedBox(height: 14),
                        OutlinedButton(
                          onPressed: () => setState(() => _pageLimit += 20),
                          child: Text('Load More (${items.length - visibleItems.length} remaining)'),
                        ),
                      ],
                    ],
                  ),
          ),
        ],
      ),
    );
  }
}
