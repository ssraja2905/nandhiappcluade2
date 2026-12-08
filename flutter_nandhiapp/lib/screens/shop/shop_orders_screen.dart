import 'package:flutter/material.dart';
import 'package:provider/provider.dart';
import '../../models/models.dart';
import '../../repository/nandhi_repository.dart';
import '../../theme/nandhi_theme.dart';
import '../../utils/platform_bridge.dart';
import '../../utils/shop_invoice_pdf_generator.dart';
import '../../widgets/brand_widgets.dart';
import 'shop_home_screen.dart';

class ShopOrdersScreen extends StatelessWidget {
  const ShopOrdersScreen({super.key});

  @override
  Widget build(BuildContext context) {
    final repo = context.watch<NandhiRepository>();
    final orders = repo.shopOrders;

    return Scaffold(
      appBar: AppBar(title: const Text('My Shop Orders')),
      body: orders.isEmpty
          ? const Center(
              child: Column(
                mainAxisSize: MainAxisSize.min,
                children: [
                  Icon(Icons.shopping_bag_outlined, size: 52, color: NandhiColors.textTertiary),
                  SizedBox(height: 10),
                  Text('No orders yet', style: TextStyle(fontWeight: FontWeight.w800, fontSize: 16)),
                  SizedBox(height: 4),
                  Text('Your placed automotive parts orders will appear here.'),
                ],
              ),
            )
          : ListView.builder(
              padding: const EdgeInsets.fromLTRB(16, 12, 16, 28),
              itemCount: orders.length,
              itemBuilder: (_, i) {
                final o = orders[i];
                return Card(
                  elevation: 0,
                  margin: const EdgeInsets.only(bottom: 10),
                  shape: RoundedRectangleBorder(
                    borderRadius: BorderRadius.circular(14),
                    side: BorderSide(color: Theme.of(context).dividerColor),
                  ),
                  child: ListTile(
                    contentPadding: const EdgeInsets.all(14),
                    onTap: () => Navigator.of(context).push(
                      MaterialPageRoute(builder: (_) => ShopOrderDetailScreen(orderId: o.id)),
                    ),
                    title: Row(
                      children: [
                        Expanded(
                          child: Text(o.orderNumber, style: const TextStyle(fontWeight: FontWeight.w800)),
                        ),
                        StatusBadge(
                          text: o.status.display,
                          color: o.status == ShopOrderStatus.cancelled
                              ? NandhiColors.errorRed
                              : (o.status == ShopOrderStatus.delivered
                                  ? NandhiColors.emeraldGreen
                                  : NandhiColors.primaryBlue),
                        ),
                      ],
                    ),
                    subtitle: Padding(
                      padding: const EdgeInsets.only(top: 6),
                      child: Text(
                        '${o.items.length} item(s) • ₹${o.totalAmount.toStringAsFixed(2)}\n${o.deliveryEstimateText}',
                      ),
                    ),
                    isThreeLine: true,
                    trailing: const Icon(Icons.chevron_right),
                  ),
                );
              },
            ),
    );
  }
}

class ShopOrderDetailScreen extends StatelessWidget {
  final String orderId;

  const ShopOrderDetailScreen({super.key, required this.orderId});

  Future<void> _showCancelOrderDialog(BuildContext context, NandhiRepository repo, ShopOrder order) async {
    final reasonCtrl = TextEditingController();
    await showDialog(
      context: context,
      builder: (ctx) => AlertDialog(
        title: Text('Cancel ${order.orderNumber}?'),
        content: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            const Text('Stock will be released and payment refunded automatically.'),
            const SizedBox(height: 10),
            TextField(
              controller: reasonCtrl,
              decoration: const InputDecoration(labelText: 'Cancellation Reason (Optional)'),
            ),
          ],
        ),
        actions: [
          TextButton(onPressed: () => Navigator.pop(ctx), child: const Text('Keep Order')),
          ElevatedButton(
            style: ElevatedButton.styleFrom(backgroundColor: NandhiColors.errorRed),
            onPressed: () async {
              final reason = reasonCtrl.text.trim().isEmpty
                  ? 'Cancelled by customer'
                  : reasonCtrl.text.trim();
              final err = await repo.cancelShopOrderAsync(order.id, reason: reason);
              if (ctx.mounted) Navigator.pop(ctx);
              if (err != null && context.mounted) {
                ScaffoldMessenger.of(context).showSnackBar(
                  SnackBar(content: Text(err)),
                );
              }
            },
            child: const Text('Cancel Order'),
          ),
        ],
      ),
    );
    reasonCtrl.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final repo = context.watch<NandhiRepository>();
    final order = repo.shopOrders.where((o) => o.id == orderId).firstOrNull;
    if (order == null) {
      return Scaffold(
        appBar: AppBar(title: const Text('Order Detail')),
        body: const Center(child: Text('Order not found.')),
      );
    }

    const steps = [
      ShopOrderStatus.placed,
      ShopOrderStatus.confirmed,
      ShopOrderStatus.packed,
      ShopOrderStatus.shipped,
      ShopOrderStatus.delivered,
    ];

    return Scaffold(
      appBar: AppBar(title: Text(order.orderNumber)),
      body: ListView(
        padding: const EdgeInsets.fromLTRB(16, 12, 16, 28),
        children: [
          Card(
            elevation: 0,
            shape: RoundedRectangleBorder(
              borderRadius: BorderRadius.circular(14),
              side: BorderSide(color: Theme.of(context).dividerColor),
            ),
            child: Padding(
              padding: const EdgeInsets.all(14),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Row(
                    children: [
                      Expanded(
                        child: Text('Status Timeline', style: const TextStyle(fontWeight: FontWeight.w800, fontSize: 15)),
                      ),
                      StatusBadge(
                        text: order.status.display,
                        color: order.status == ShopOrderStatus.cancelled
                            ? NandhiColors.errorRed
                            : NandhiColors.primaryBlue,
                      ),
                    ],
                  ),
                  const SizedBox(height: 10),
                  if (order.status == ShopOrderStatus.cancelled)
                    Container(
                      padding: const EdgeInsets.all(10),
                      decoration: BoxDecoration(color: NandhiColors.errorRedBg, borderRadius: BorderRadius.circular(10)),
                      child: Text(
                        'Order Cancelled: ${order.cancellationReason.isNotEmpty ? order.cancellationReason : 'Cancelled before dispatch'}',
                        style: const TextStyle(color: NandhiColors.errorRed, fontWeight: FontWeight.w700),
                      ),
                    )
                  else
                    ...steps.map((s) {
                      final done = steps.indexOf(order.status) >= steps.indexOf(s);
                      return Padding(
                        padding: const EdgeInsets.symmetric(vertical: 4),
                        child: Row(
                          children: [
                            Icon(
                              done ? Icons.check_circle : Icons.radio_button_unchecked,
                              size: 18,
                              color: done ? NandhiColors.emeraldGreen : NandhiColors.textTertiary,
                            ),
                            const SizedBox(width: 8),
                            Text(s.display, style: TextStyle(fontWeight: done ? FontWeight.w700 : FontWeight.w400)),
                          ],
                        ),
                      );
                    }),
                ],
              ),
            ),
          ),
          const SizedBox(height: 12),

          const Text('Items Ordered', style: TextStyle(fontWeight: FontWeight.w800, fontSize: 15)),
          const SizedBox(height: 6),
          ...order.items.map(
            (item) => Card(
              elevation: 0,
              margin: const EdgeInsets.only(bottom: 8),
              child: ListTile(
                leading: ClipRRect(
                  borderRadius: BorderRadius.circular(8),
                  child: SizedBox(width: 48, height: 48, child: ShopImageWidget(imageUrl: item.imageUrl)),
                ),
                title: Text(item.name, style: const TextStyle(fontWeight: FontWeight.w700, fontSize: 13.5)),
                subtitle: Text('SKU: ${item.productCode} • Qty: ${item.quantity} • GST ${item.gstRate.toInt()}%'),
                trailing: Text('₹${item.lineTotal.toStringAsFixed(0)}', style: const TextStyle(fontWeight: FontWeight.w800)),
              ),
            ),
          ),

          if (order.deliveryAddress != null) ...[
            const SizedBox(height: 8),
            Card(
              elevation: 0,
              child: ListTile(
                leading: const Icon(Icons.location_on_outlined, color: NandhiColors.primaryBlue),
                title: Text(order.deliveryAddress!.recipientName, style: const TextStyle(fontWeight: FontWeight.w700)),
                subtitle: Text('${order.deliveryAddress!.formattedFull()}\n${order.deliveryAddress!.phone}'),
                isThreeLine: true,
              ),
            ),
          ],

          const SizedBox(height: 8),
          Card(
            elevation: 0,
            child: Padding(
              padding: const EdgeInsets.all(14),
              child: Column(
                children: [
                  Row(mainAxisAlignment: MainAxisAlignment.spaceBetween, children: [
                    const Text('Subtotal'),
                    Text('₹${order.subtotal.toStringAsFixed(2)}'),
                  ]),
                  if (order.discountAmount > 0)
                    Row(mainAxisAlignment: MainAxisAlignment.spaceBetween, children: [
                      const Text('Discount', style: TextStyle(color: NandhiColors.emeraldGreen)),
                      Text('-₹${order.discountAmount.toStringAsFixed(2)}',
                          style: const TextStyle(color: NandhiColors.emeraldGreen)),
                    ]),
                  Row(mainAxisAlignment: MainAxisAlignment.spaceBetween, children: [
                    const Text('GST'),
                    Text('₹${order.gstAmount.toStringAsFixed(2)}'),
                  ]),
                  Row(mainAxisAlignment: MainAxisAlignment.spaceBetween, children: [
                    const Text('Delivery'),
                    Text(order.deliveryCharge == 0 ? 'FREE' : '₹${order.deliveryCharge.toStringAsFixed(0)}'),
                  ]),
                  const Divider(height: 16),
                  Row(mainAxisAlignment: MainAxisAlignment.spaceBetween, children: [
                    const Text('Total Paid', style: TextStyle(fontWeight: FontWeight.w800)),
                    Text('₹${order.totalAmount.toStringAsFixed(2)}',
                        style: const TextStyle(fontWeight: FontWeight.w900, fontSize: 17, color: NandhiColors.primaryBlue)),
                  ]),
                ],
              ),
            ),
          ),

          const SizedBox(height: 14),
          ElevatedButton.icon(
            onPressed: () async {
              final bytes = ShopInvoicePdfGenerator.generateOrderInvoicePdf(order, repo.shopConfig);
              final ok = await PlatformBridge.shareFile(
                filename: '${order.invoiceNumber.isNotEmpty ? order.invoiceNumber : order.orderNumber}.pdf',
                bytes: bytes,
                text: 'NandhiApp Tax Invoice for Order ${order.orderNumber} (₹${order.totalAmount.toStringAsFixed(2)})',
              );
              if (!ok && context.mounted) {
                ScaffoldMessenger.of(context).showSnackBar(
                  SnackBar(content: Text('Tax Invoice PDF ready (${bytes.length} bytes).')),
                );
              }
            },
            icon: const Icon(Icons.picture_as_pdf),
            label: const Text('Download / Share GST Tax Invoice PDF'),
          ),
          if (order.status.canCancel) ...[
            const SizedBox(height: 8),
            OutlinedButton.icon(
              style: OutlinedButton.styleFrom(foregroundColor: NandhiColors.errorRed),
              onPressed: () => _showCancelOrderDialog(context, repo, order),
              icon: const Icon(Icons.cancel_outlined),
              label: const Text('Cancel Order (Before Dispatch)'),
            ),
          ],
        ],
      ),
    );
  }
}
