import 'dart:math';
import 'package:flutter/material.dart';
import 'package:provider/provider.dart';
import '../../models/models.dart';
import '../../repository/nandhi_repository.dart';
import '../../theme/nandhi_theme.dart';
import '../../viewmodels/shop_viewmodel.dart';
import '../../widgets/brand_widgets.dart';
import 'shop_cart_screen.dart';
import 'shop_checkout_screen.dart';
import 'shop_home_screen.dart';

class ShopProductDetailScreen extends StatefulWidget {
  final String productId;

  const ShopProductDetailScreen({super.key, required this.productId});

  @override
  State<ShopProductDetailScreen> createState() => _ShopProductDetailScreenState();
}

class _ShopProductDetailScreenState extends State<ShopProductDetailScreen> {
  int _qty = 1;
  int _imgPage = 0;
  String _selectedVariant = '';

  Future<void> _showWriteReviewDialog(BuildContext context, NandhiRepository repo, Product product) async {
    int stars = 5;
    final commentCtrl = TextEditingController();
    await showDialog(
      context: context,
      builder: (ctx) => StatefulBuilder(
        builder: (ctx, setState) => AlertDialog(
          title: const Text('Review Product'),
          content: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              Row(
                mainAxisAlignment: MainAxisAlignment.center,
                children: List.generate(5, (i) {
                  final s = i + 1;
                  return IconButton(
                    onPressed: () => setState(() => stars = s),
                    icon: Icon(s <= stars ? Icons.star : Icons.star_border, color: NandhiColors.ratingGold, size: 28),
                  );
                }),
              ),
              const SizedBox(height: 8),
              TextField(
                controller: commentCtrl,
                maxLines: 3,
                decoration: const InputDecoration(hintText: 'Share product fitment and quality feedback...'),
              ),
            ],
          ),
          actions: [
            TextButton(onPressed: () => Navigator.pop(ctx), child: const Text('Cancel')),
            ElevatedButton(
              onPressed: () {
                repo.addProductReview(productId: product.id, rating: stars, comment: commentCtrl.text);
                Navigator.pop(ctx);
                ScaffoldMessenger.of(context).showSnackBar(
                  const SnackBar(content: Text('Product review published!')),
                );
              },
              child: const Text('Submit Review'),
            ),
          ],
        ),
      ),
    );
    commentCtrl.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final repo = context.watch<NandhiRepository>();
    final shopVm = context.watch<ShopViewModel>();
    final product = repo.products.where((p) => p.id == widget.productId).firstOrNull;
    if (product == null) {
      return Scaffold(
        appBar: AppBar(title: const Text('Product Details')),
        body: const Center(child: Text('No products yet')),
      );
    }

    final gallery = product.imageUrls.isNotEmpty
        ? product.imageUrls
        : (product.thumbnailUrl.isNotEmpty ? [product.thumbnailUrl] : ['']);
    final maxCap = max(1, min(product.stockQty, product.maxOrderQuantity));
    final effectiveQty = _qty.clamp(1, maxCap);
    final selectedVar = _selectedVariant.isNotEmpty
        ? _selectedVariant
        : (product.variants.isNotEmpty ? product.variants.first : '');
    final wishlisted = shopVm.isWishlisted(product.id);
    final reviews = repo.reviewsForProduct(product.id);
    final related = shopVm.allActiveProducts
        .where((p) => p.id != product.id && (p.categoryId == product.categoryId || p.brand == product.brand))
        .take(6)
        .toList();
    final deliveryPolicy = product.deliveryEstimateText.isNotEmpty
        ? product.deliveryEstimateText
        : repo.shopConfig.standardDeliveryEta;
    final returnPolicy =
        product.returnPolicyText.isNotEmpty ? product.returnPolicyText : repo.shopConfig.defaultReturnPolicyText;

    return Scaffold(
      appBar: AppBar(
        title: Text(product.brand.isNotEmpty ? product.brand : 'Part Details'),
        actions: [
          IconButton(
            tooltip: wishlisted ? 'Remove from Wishlist' : 'Save to Wishlist',
            onPressed: () => shopVm.toggleWishlist(product.id),
            icon: Icon(
              wishlisted ? Icons.favorite : Icons.favorite_border,
              color: wishlisted ? NandhiColors.nandhiRed : null,
            ),
          ),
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
      body: ListView(
        padding: const EdgeInsets.fromLTRB(16, 10, 16, 100),
        children: [
          // Swipeable Image Gallery with Pinch-to-Zoom
          SizedBox(
            height: 240,
            child: ClipRRect(
              borderRadius: BorderRadius.circular(18),
              child: Stack(
                children: [
                  PageView.builder(
                    itemCount: gallery.length,
                    onPageChanged: (i) => setState(() => _imgPage = i),
                    itemBuilder: (_, i) => InteractiveViewer(
                      minScale: 1.0,
                      maxScale: 3.5,
                      child: ShopImageWidget(imageUrl: gallery[i], fit: BoxFit.contain, iconSize: 56),
                    ),
                  ),
                  if (product.discountPercent > 0)
                    Positioned(
                      left: 12,
                      top: 12,
                      child: StatusBadge(
                        text: '${product.discountPercent}% OFF',
                        color: Colors.white,
                        bgColor: NandhiColors.accentOrange,
                      ),
                    ),
                  if (gallery.length > 1)
                    Positioned(
                      bottom: 10,
                      left: 0,
                      right: 0,
                      child: Row(
                        mainAxisAlignment: MainAxisAlignment.center,
                        children: List.generate(
                          gallery.length,
                          (i) => Container(
                            width: _imgPage == i ? 16 : 7,
                            height: 7,
                            margin: const EdgeInsets.symmetric(horizontal: 3),
                            decoration: BoxDecoration(
                              color: _imgPage == i ? NandhiColors.primaryBlue : Colors.white70,
                              borderRadius: BorderRadius.circular(4),
                            ),
                          ),
                        ),
                      ),
                    ),
                ],
              ),
            ),
          ),
          const SizedBox(height: 12),

          Row(
            children: [
              if (product.brand.isNotEmpty)
                Text(product.brand.toUpperCase(),
                    style: const TextStyle(fontSize: 12, fontWeight: FontWeight.w800, color: NandhiColors.primaryBlue)),
              const Spacer(),
              Text('SKU: ${product.productCode}',
                  style: TextStyle(fontSize: 11.5, color: Theme.of(context).colorScheme.onSurfaceVariant)),
            ],
          ),
          const SizedBox(height: 4),
          Text(product.name, style: const TextStyle(fontSize: 19, fontWeight: FontWeight.w800)),
          const SizedBox(height: 6),

          if (product.reviewCount > 0)
            Row(
              children: [
                StatusBadge(
                  text: '★ ${product.ratingAvg} (${product.reviewCount} reviews)',
                  color: NandhiColors.successGreenDark,
                  bgColor: NandhiColors.successGreenBg,
                ),
              ],
            ),
          const SizedBox(height: 10),

          // Price, MRP, GST & Stock Status
          Row(
            crossAxisAlignment: CrossAxisAlignment.baseline,
            textBaseline: TextBaseline.alphabetic,
            children: [
              Text(
                '₹${product.price.toStringAsFixed(0)}',
                style: const TextStyle(fontSize: 24, fontWeight: FontWeight.w900),
              ),
              if (product.mrp > product.price) ...[
                const SizedBox(width: 10),
                Text(
                  'MRP ₹${product.mrp.toStringAsFixed(0)}',
                  style: const TextStyle(
                      fontSize: 14, decoration: TextDecoration.lineThrough, color: NandhiColors.textSecondary),
                ),
                const SizedBox(width: 8),
                Text(
                  'Save ₹${(product.mrp - product.price).toStringAsFixed(0)}',
                  style: const TextStyle(fontSize: 13, fontWeight: FontWeight.w800, color: NandhiColors.accentOrange),
                ),
              ],
            ],
          ),
          const SizedBox(height: 4),
          Row(
            children: [
              Text(
                product.priceIncludesGst
                    ? 'Inclusive of ${product.gstRate.toStringAsFixed(0)}% GST • HSN ${product.hsnCode}'
                    : '+ ${product.gstRate.toStringAsFixed(0)}% GST extra • HSN ${product.hsnCode}',
                style: TextStyle(fontSize: 12, color: Theme.of(context).colorScheme.onSurfaceVariant),
              ),
              const Spacer(),
              StatusBadge(
                text: !product.isInStock
                    ? 'Out of stock'
                    : (product.isLowStock ? 'Only ${product.stockQty} left' : 'In stock'),
                color: !product.isInStock
                    ? NandhiColors.errorRed
                    : (product.isLowStock ? NandhiColors.accentOrange : NandhiColors.emeraldGreen),
              ),
            ],
          ),
          const SizedBox(height: 12),

          // Highlighted Seller Attribution Banner (Workshop Partner vs NandhiApp Direct)
          Container(
            padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 10),
            decoration: BoxDecoration(
              color: product.isWorkshopProduct
                  ? (Theme.of(context).brightness == Brightness.dark
                      ? const Color(0xFF281F12)
                      : const Color(0xFFFFFBEB))
                  : (Theme.of(context).brightness == Brightness.dark
                      ? const Color(0xFF172554)
                      : const Color(0xFFEFF6FF)),
              borderRadius: BorderRadius.circular(14),
              border: Border.all(
                color: product.isWorkshopProduct ? const Color(0xFFD97706) : NandhiColors.primaryBlue,
                width: 1.2,
              ),
            ),
            child: Row(
              children: [
                CircleAvatar(
                  radius: 18,
                  backgroundColor: product.isWorkshopProduct
                      ? const Color(0xFFD97706).withOpacity(0.18)
                      : NandhiColors.primaryBlue.withOpacity(0.15),
                  child: Icon(
                    product.isWorkshopProduct ? Icons.storefront : Icons.verified,
                    size: 19,
                    color: product.isWorkshopProduct ? const Color(0xFFB45309) : NandhiColors.primaryBlue,
                  ),
                ),
                const SizedBox(width: 10),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(
                        product.isWorkshopProduct ? 'SOLD BY WORKSHOP PARTNER' : 'NANDHIAPP DIRECT OFFICIAL STORE',
                        style: TextStyle(
                          fontSize: 10,
                          fontWeight: FontWeight.w900,
                          letterSpacing: 0.4,
                          color: product.isWorkshopProduct ? const Color(0xFFB45309) : NandhiColors.primaryBlue,
                        ),
                      ),
                      const SizedBox(height: 1),
                      Text(
                        product.sellerDisplayName,
                        style: const TextStyle(fontSize: 14, fontWeight: FontWeight.w800),
                      ),
                    ],
                  ),
                ),
                StatusBadge(
                  text: product.isWorkshopProduct ? 'Partner Store' : 'Official',
                  color: product.isWorkshopProduct ? const Color(0xFFB45309) : NandhiColors.primaryBlue,
                  bgColor: product.isWorkshopProduct ? const Color(0xFFFEF3C7) : const Color(0xFFDBEAFE),
                ),
              ],
            ),
          ),

          // Variants
          if (product.variants.isNotEmpty) ...[
            const SizedBox(height: 14),
            const Text('Select Variant', style: TextStyle(fontWeight: FontWeight.w800, fontSize: 13.5)),
            const SizedBox(height: 6),
            Wrap(
              spacing: 8,
              children: product.variants.map((v) {
                return ChoiceChip(
                  label: Text(v),
                  selected: selectedVar == v,
                  onSelected: (_) => setState(() => _selectedVariant = v),
                );
              }).toList(),
            ),
          ],

          // Quantity Stepper
          if (product.isInStock) ...[
            const SizedBox(height: 14),
            Row(
              children: [
                const Text('Quantity', style: TextStyle(fontWeight: FontWeight.w800, fontSize: 14)),
                const SizedBox(width: 12),
                Container(
                  decoration: BoxDecoration(
                    borderRadius: BorderRadius.circular(10),
                    border: Border.all(color: Theme.of(context).dividerColor),
                  ),
                  child: Row(
                    mainAxisSize: MainAxisSize.min,
                    children: [
                      IconButton(
                        onPressed: effectiveQty > 1 ? () => setState(() => _qty = effectiveQty - 1) : null,
                        icon: const Icon(Icons.remove, size: 18),
                      ),
                      Text('$effectiveQty', style: const TextStyle(fontWeight: FontWeight.w800, fontSize: 15)),
                      IconButton(
                        onPressed: effectiveQty < maxCap ? () => setState(() => _qty = effectiveQty + 1) : null,
                        icon: const Icon(Icons.add, size: 18),
                      ),
                    ],
                  ),
                ),
                const SizedBox(width: 10),
                Text('Max $maxCap per order', style: const TextStyle(fontSize: 11.5, color: NandhiColors.textSecondary)),
              ],
            ),
          ],

          // Description
          if (product.description.isNotEmpty || product.shortDescription.isNotEmpty) ...[
            const Divider(height: 26),
            const Text('Product Overview', style: TextStyle(fontWeight: FontWeight.w800, fontSize: 15)),
            const SizedBox(height: 6),
            Text(
              product.description.isNotEmpty ? product.description : product.shortDescription,
              style: const TextStyle(fontSize: 13, height: 1.45),
            ),
          ],

          // Specifications Table
          if (product.specifications.isNotEmpty) ...[
            const Divider(height: 26),
            const Text('Specifications', style: TextStyle(fontWeight: FontWeight.w800, fontSize: 15)),
            const SizedBox(height: 8),
            Card(
              elevation: 0,
              shape: RoundedRectangleBorder(
                borderRadius: BorderRadius.circular(12),
                side: BorderSide(color: Theme.of(context).dividerColor),
              ),
              child: Column(
                children: product.specifications
                    .map(
                      (s) => Container(
                        padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 9),
                        decoration: BoxDecoration(
                          border: Border(bottom: BorderSide(color: Theme.of(context).dividerColor.withOpacity(0.5))),
                        ),
                        child: Row(
                          children: [
                            Expanded(
                                flex: 2,
                                child: Text(s.key,
                                    style: const TextStyle(fontSize: 12.5, color: NandhiColors.textSecondary))),
                            Expanded(
                                flex: 3,
                                child: Text(s.value,
                                    style: const TextStyle(fontSize: 12.5, fontWeight: FontWeight.w700))),
                          ],
                        ),
                      ),
                    )
                    .toList(),
              ),
            ),
          ],

          // Compatible Vehicles
          if (product.compatibleVehicles.isNotEmpty) ...[
            const Divider(height: 26),
            const Text('Compatible Vehicles', style: TextStyle(fontWeight: FontWeight.w800, fontSize: 15)),
            const SizedBox(height: 8),
            Wrap(
              spacing: 8,
              runSpacing: 6,
              children: product.compatibleVehicles
                  .map((v) => Chip(avatar: const Icon(Icons.directions_car, size: 15), label: Text(v.formatted())))
                  .toList(),
            ),
          ],

          // Delivery & Return Policy
          const Divider(height: 26),
          const Text('Delivery & Return Policy', style: TextStyle(fontWeight: FontWeight.w800, fontSize: 15)),
          const SizedBox(height: 6),
          ListTile(
            contentPadding: EdgeInsets.zero,
            leading: const Icon(Icons.local_shipping_outlined, color: NandhiColors.primaryBlue),
            title: Text(deliveryPolicy, style: const TextStyle(fontWeight: FontWeight.w700, fontSize: 13.5)),
            subtitle: Text(returnPolicy, style: const TextStyle(fontSize: 12)),
          ),

          // Customer Reviews
          const Divider(height: 26),
          Row(
            children: [
              Expanded(
                child: Text('Customer Reviews (${reviews.length})',
                    style: const TextStyle(fontWeight: FontWeight.w800, fontSize: 15)),
              ),
              TextButton.icon(
                onPressed: () => _showWriteReviewDialog(context, repo, product),
                icon: const Icon(Icons.rate_review_outlined, size: 16),
                label: const Text('Write Review'),
              ),
            ],
          ),
          if (reviews.isEmpty)
            const Text('No reviews yet for this product. Be the first to review!',
                style: TextStyle(fontSize: 12.5, color: NandhiColors.textSecondary))
          else
            ...reviews.map(
              (r) => Card(
                elevation: 0,
                margin: const EdgeInsets.only(top: 8),
                shape: RoundedRectangleBorder(
                  borderRadius: BorderRadius.circular(12),
                  side: BorderSide(color: Theme.of(context).dividerColor),
                ),
                child: ListTile(
                  title: Row(
                    children: [
                      Expanded(child: Text(r.userName, style: const TextStyle(fontWeight: FontWeight.w700, fontSize: 13))),
                      StatusBadge(
                        text: '★ ${r.rating}',
                        color: NandhiColors.successGreenDark,
                        bgColor: NandhiColors.successGreenBg,
                      ),
                    ],
                  ),
                  subtitle: Text('${r.comment}\n${r.date}', style: const TextStyle(fontSize: 12)),
                  isThreeLine: true,
                ),
              ),
            ),

          // Related Products
          if (related.isNotEmpty) ...[
            const Divider(height: 26),
            const Text('Related Products', style: TextStyle(fontWeight: FontWeight.w800, fontSize: 15)),
            const SizedBox(height: 8),
            SizedBox(
              height: 260,
              child: ListView.separated(
                scrollDirection: Axis.horizontal,
                itemCount: related.length,
                separatorBuilder: (_, __) => const SizedBox(width: 10),
                itemBuilder: (_, i) {
                  final rp = related[i];
                  return SizedBox(
                    width: 160,
                    child: ShopProductCard(
                      product: rp,
                      isWishlisted: shopVm.isWishlisted(rp.id),
                      onWishlistToggle: () => shopVm.toggleWishlist(rp.id),
                      onTap: () => Navigator.of(context).pushReplacement(
                        MaterialPageRoute(builder: (_) => ShopProductDetailScreen(productId: rp.id)),
                      ),
                    ),
                  );
                },
              ),
            ),
          ],
        ],
      ),
      bottomSheet: Container(
        padding: const EdgeInsets.fromLTRB(16, 10, 16, 14),
        decoration: BoxDecoration(
          color: Theme.of(context).cardColor,
          border: Border(top: BorderSide(color: Theme.of(context).dividerColor)),
        ),
        child: SafeArea(
          top: false,
          child: Row(
            children: [
              Expanded(
                child: OutlinedButton.icon(
                  onPressed: !product.isInStock
                      ? null
                      : () {
                          repo.addToCart(product, quantity: effectiveQty, variant: selectedVar);
                          ScaffoldMessenger.of(context).showSnackBar(
                            SnackBar(content: Text('Added $effectiveQty × ${product.name} to cart')),
                          );
                        },
                  icon: const Icon(Icons.add_shopping_cart, size: 18),
                  label: const Text('Add to Cart'),
                ),
              ),
              const SizedBox(width: 10),
              Expanded(
                child: ElevatedButton.icon(
                  onPressed: !product.isInStock
                      ? null
                      : () {
                          final directItem = CartItem(
                            productId: product.id,
                            variant: selectedVar,
                            quantity: effectiveQty,
                            addedAtMs: DateTime.now().millisecondsSinceEpoch,
                            addedPriceSnapshot: product.price,
                          );
                          Navigator.of(context).push(
                            MaterialPageRoute(
                              builder: (_) => ShopCheckoutScreen(directBuyNowItem: directItem),
                            ),
                          );
                        },
                  icon: const Icon(Icons.flash_on, size: 18),
                  label: Text(product.isInStock ? 'Buy Now' : 'Out of Stock'),
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}
