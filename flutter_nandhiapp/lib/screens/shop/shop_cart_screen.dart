import 'dart:math';
import 'package:flutter/material.dart';
import 'package:provider/provider.dart';
import '../../models/models.dart';
import '../../repository/nandhi_repository.dart';
import '../../theme/nandhi_theme.dart';
import '../../viewmodels/shop_viewmodel.dart';
import 'shop_checkout_screen.dart';
import 'shop_home_screen.dart';
import 'shop_product_detail_screen.dart';

class ShopCartScreen extends StatefulWidget {
  const ShopCartScreen({super.key});

  @override
  State<ShopCartScreen> createState() => _ShopCartScreenState();
}

class _ShopCartScreenState extends State<ShopCartScreen> {
  final _couponCtrl = TextEditingController();

  @override
  void dispose() {
    _couponCtrl.dispose();
    super.dispose();
  }

  Future<void> _confirmRemove(NandhiRepository repo, CartItem item, String name) async {
    final ok = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('Remove Item?'),
        content: Text('Remove "$name" from your shopping cart?'),
        actions: [
          TextButton(onPressed: () => Navigator.pop(ctx, false), child: const Text('Keep')),
          ElevatedButton(
            style: ElevatedButton.styleFrom(backgroundColor: NandhiColors.errorRed),
            onPressed: () => Navigator.pop(ctx, true),
            child: const Text('Remove'),
          ),
        ],
      ),
    );
    if (ok == true) {
      repo.removeFromCart(item.productId, item.variant);
    }
  }

  @override
  Widget build(BuildContext context) {
    final repo = context.watch<NandhiRepository>();
    final shopVm = context.watch<ShopViewModel>();
    final activeItems = shopVm.cart.activeItems;
    final savedItems = shopVm.cart.savedItems;
    final pricing = shopVm.pricing;

    return Scaffold(
      appBar: AppBar(title: Text('Shopping Cart (${shopVm.cartCount})')),
      body: (activeItems.isEmpty && savedItems.isEmpty)
          ? Center(
              child: Column(
                mainAxisSize: MainAxisSize.min,
                children: [
                  const Icon(Icons.shopping_cart_outlined, size: 56, color: NandhiColors.textTertiary),
                  const SizedBox(height: 12),
                  const Text('Your cart is empty', style: TextStyle(fontSize: 17, fontWeight: FontWeight.w800)),
                  const SizedBox(height: 6),
                  const Text('Browse genuine spare parts & accessories in the Shop.'),
                  const SizedBox(height: 14),
                  ElevatedButton(
                    onPressed: () => Navigator.pop(context),
                    child: const Text('Continue Shopping'),
                  ),
                ],
              ),
            )
          : ListView(
              padding: const EdgeInsets.fromLTRB(16, 12, 16, 100),
              children: [
                ...activeItems.map((ci) {
                  final p = repo.products.where((prod) => prod.id == ci.productId).firstOrNull;
                  if (p == null) return const SizedBox.shrink();
                  final maxCap = max(1, min(p.stockQty, p.maxOrderQuantity));
                  final priceChanged = ci.addedPriceSnapshot != null && (ci.addedPriceSnapshot! - p.price).abs() > 0.5;
                  final stockTight = ci.quantity > p.stockQty || !p.isInStock;

                  return Card(
                    elevation: 0,
                    margin: const EdgeInsets.only(bottom: 10),
                    shape: RoundedRectangleBorder(
                      borderRadius: BorderRadius.circular(14),
                      side: BorderSide(color: Theme.of(context).dividerColor),
                    ),
                    child: Padding(
                      padding: const EdgeInsets.all(12),
                      child: Column(
                        children: [
                          Row(
                            crossAxisAlignment: CrossAxisAlignment.start,
                            children: [
                              InkWell(
                                onTap: () => Navigator.of(context).push(
                                  MaterialPageRoute(builder: (_) => ShopProductDetailScreen(productId: p.id)),
                                ),
                                child: ClipRRect(
                                  borderRadius: BorderRadius.circular(10),
                                  child: SizedBox(
                                    width: 68,
                                    height: 68,
                                    child: ShopImageWidget(imageUrl: p.primaryImageUrl),
                                  ),
                                ),
                              ),
                              const SizedBox(width: 12),
                              Expanded(
                                child: Column(
                                  crossAxisAlignment: CrossAxisAlignment.start,
                                  children: [
                                    Text(p.name, style: const TextStyle(fontWeight: FontWeight.w800, fontSize: 14)),
                                    if (ci.variant.isNotEmpty)
                                      Text('Variant: ${ci.variant}',
                                          style: TextStyle(
                                              fontSize: 11.5, color: Theme.of(context).colorScheme.onSurfaceVariant)),
                                    const SizedBox(height: 4),
                                    Text(
                                      '₹${p.price.toStringAsFixed(0)} × ${ci.quantity} = ₹${(p.price * ci.quantity).toStringAsFixed(0)}',
                                      style: const TextStyle(fontWeight: FontWeight.w800, color: NandhiColors.primaryBlue),
                                    ),
                                  ],
                                ),
                              ),
                              IconButton(
                                tooltip: 'Remove',
                                onPressed: () => _confirmRemove(repo, ci, p.name),
                                icon: const Icon(Icons.delete_outline, color: NandhiColors.errorRed),
                              ),
                            ],
                          ),
                          if (priceChanged || stockTight) ...[
                            const SizedBox(height: 8),
                            Container(
                              width: double.infinity,
                              padding: const EdgeInsets.all(8),
                              decoration: BoxDecoration(
                                color: NandhiColors.warningAmberBg,
                                borderRadius: BorderRadius.circular(8),
                              ),
                              child: Text(
                                !p.isInStock
                                    ? 'Out of stock! Please remove or save for later.'
                                    : stockTight
                                        ? 'Stock limited to ${p.stockQty} units.'
                                        : 'Price updated from ₹${ci.addedPriceSnapshot!.toStringAsFixed(0)} to ₹${p.price.toStringAsFixed(0)}.',
                                style: const TextStyle(
                                    fontSize: 11.5, fontWeight: FontWeight.w700, color: NandhiColors.secondaryNavy),
                              ),
                            ),
                          ],
                          const SizedBox(height: 8),
                          Row(
                            children: [
                              Container(
                                decoration: BoxDecoration(
                                  borderRadius: BorderRadius.circular(8),
                                  border: Border.all(color: Theme.of(context).dividerColor),
                                ),
                                child: Row(
                                  mainAxisSize: MainAxisSize.min,
                                  children: [
                                    IconButton(
                                      visualDensity: VisualDensity.compact,
                                      onPressed: ci.quantity > 1
                                          ? () => repo.updateCartQuantity(p.id, ci.variant, ci.quantity - 1)
                                          : null,
                                      icon: const Icon(Icons.remove, size: 16),
                                    ),
                                    Text('${ci.quantity}', style: const TextStyle(fontWeight: FontWeight.w800)),
                                    IconButton(
                                      visualDensity: VisualDensity.compact,
                                      onPressed: ci.quantity < maxCap
                                          ? () => repo.updateCartQuantity(p.id, ci.variant, ci.quantity + 1)
                                          : null,
                                      icon: const Icon(Icons.add, size: 16),
                                    ),
                                  ],
                                ),
                              ),
                              const Spacer(),
                              TextButton.icon(
                                onPressed: () => repo.toggleSaveForLater(p.id, ci.variant),
                                icon: const Icon(Icons.bookmark_border, size: 16),
                                label: const Text('Save for later'),
                              ),
                            ],
                          ),
                        ],
                      ),
                    ),
                  );
                }),

                // Coupon Field
                if (activeItems.isNotEmpty) ...[
                  const SizedBox(height: 8),
                  Card(
                    elevation: 0,
                    shape: RoundedRectangleBorder(
                      borderRadius: BorderRadius.circular(14),
                      side: BorderSide(color: Theme.of(context).dividerColor),
                    ),
                    child: Padding(
                      padding: const EdgeInsets.all(12),
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          const Text('Apply Coupon Code', style: TextStyle(fontWeight: FontWeight.w800)),
                          const SizedBox(height: 8),
                          if (shopVm.cart.couponCode != null) ...[
                            Container(
                              padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 8),
                              decoration: BoxDecoration(
                                color: NandhiColors.successGreenBg,
                                borderRadius: BorderRadius.circular(10),
                              ),
                              child: Row(
                                children: [
                                  const Icon(Icons.check_circle, color: NandhiColors.emeraldGreen, size: 18),
                                  const SizedBox(width: 8),
                                  Expanded(
                                    child: Text(
                                      '${shopVm.cart.couponCode} applied (-₹${pricing.discountAmount.toStringAsFixed(0)})',
                                      style: const TextStyle(
                                          fontWeight: FontWeight.w800, color: NandhiColors.successGreenDark),
                                    ),
                                  ),
                                  TextButton(
                                    onPressed: shopVm.removeCoupon,
                                    child: const Text('Remove'),
                                  ),
                                ],
                              ),
                            ),
                          ] else
                            Row(
                              children: [
                                Expanded(
                                  child: TextField(
                                    controller: _couponCtrl,
                                    textCapitalization: TextCapitalization.characters,
                                    decoration: const InputDecoration(hintText: 'Enter code (e.g. WELCOME20)'),
                                  ),
                                ),
                                const SizedBox(width: 8),
                                ElevatedButton(
                                  onPressed: () {
                                    final err = shopVm.applyCouponWithFeedback(_couponCtrl.text);
                                    if (err != null) {
                                      ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(err)));
                                    }
                                  },
                                  child: const Text('Apply'),
                                ),
                              ],
                            ),
                        ],
                      ),
                    ),
                  ),

                  // Price Breakdown Card
                  const SizedBox(height: 10),
                  Card(
                    elevation: 0,
                    shape: RoundedRectangleBorder(
                      borderRadius: BorderRadius.circular(14),
                      side: BorderSide(color: Theme.of(context).dividerColor),
                    ),
                    child: Padding(
                      padding: const EdgeInsets.all(14),
                      child: Column(
                        children: [
                          _pRow('Subtotal', '₹${pricing.subtotal.toStringAsFixed(2)}'),
                          if (pricing.discountAmount > 0)
                            _pRow('Discount', '-₹${pricing.discountAmount.toStringAsFixed(2)}',
                                color: NandhiColors.emeraldGreen),
                          _pRow('Included / Added GST', '₹${pricing.gstAmount.toStringAsFixed(2)}'),
                          _pRow(
                            'Delivery',
                            pricing.deliveryCharge == 0 ? 'FREE' : '₹${pricing.deliveryCharge.toStringAsFixed(0)}',
                            color: pricing.deliveryCharge == 0 ? NandhiColors.emeraldGreen : null,
                          ),
                          const Divider(height: 16),
                          _pRow('Total Payable', '₹${pricing.totalAmount.toStringAsFixed(2)}', bold: true),
                        ],
                      ),
                    ),
                  ),
                ],

                // Saved For Later
                if (savedItems.isNotEmpty) ...[
                  const SizedBox(height: 16),
                  Text('Saved For Later (${savedItems.length})',
                      style: const TextStyle(fontWeight: FontWeight.w800, fontSize: 15)),
                  const SizedBox(height: 8),
                  ...savedItems.map((si) {
                    final p = repo.products.where((prod) => prod.id == si.productId).firstOrNull;
                    if (p == null) return const SizedBox.shrink();
                    return Card(
                      elevation: 0,
                      margin: const EdgeInsets.only(bottom: 8),
                      child: ListTile(
                        leading: SizedBox(width: 44, height: 44, child: ShopImageWidget(imageUrl: p.primaryImageUrl)),
                        title: Text(p.name, maxLines: 1, overflow: TextOverflow.ellipsis),
                        subtitle: Text('₹${p.price.toStringAsFixed(0)}'),
                        trailing: TextButton(
                          onPressed: () => repo.toggleSaveForLater(p.id, si.variant),
                          child: const Text('Move to Cart'),
                        ),
                      ),
                    );
                  }),
                ],
              ],
            ),
      bottomSheet: activeItems.isEmpty
          ? null
          : Container(
              padding: const EdgeInsets.fromLTRB(16, 10, 16, 14),
              decoration: BoxDecoration(
                color: Theme.of(context).cardColor,
                border: Border(top: BorderSide(color: Theme.of(context).dividerColor)),
              ),
              child: SafeArea(
                top: false,
                child: Row(
                  children: [
                    Column(
                      mainAxisSize: MainAxisSize.min,
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        const Text('Total', style: TextStyle(fontSize: 11.5)),
                        Text(
                          '₹${pricing.totalAmount.toStringAsFixed(2)}',
                          style: const TextStyle(
                              fontSize: 18, fontWeight: FontWeight.w900, color: NandhiColors.primaryBlue),
                        ),
                      ],
                    ),
                    const Spacer(),
                    ElevatedButton.icon(
                      onPressed: () => Navigator.of(context).push(
                        MaterialPageRoute(builder: (_) => const ShopCheckoutScreen()),
                      ),
                      icon: const Icon(Icons.lock_outline, size: 17),
                      label: const Text('Proceed to Checkout'),
                    ),
                  ],
                ),
              ),
            ),
    );
  }

  Widget _pRow(String k, String v, {bool bold = false, Color? color}) => Padding(
        padding: const EdgeInsets.symmetric(vertical: 3),
        child: Row(
          mainAxisAlignment: MainAxisAlignment.spaceBetween,
          children: [
            Text(k, style: TextStyle(fontWeight: bold ? FontWeight.w800 : FontWeight.w500)),
            Text(v, style: TextStyle(fontWeight: bold ? FontWeight.w900 : FontWeight.w700, color: color)),
          ],
        ),
      );
}
