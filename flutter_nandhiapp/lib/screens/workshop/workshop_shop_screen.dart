import 'package:flutter/material.dart';
import 'package:provider/provider.dart';
import '../../repository/nandhi_repository.dart';
import '../../theme/nandhi_theme.dart';
import '../admin/admin_shop_tabs.dart';

class WorkshopShopScreen extends StatelessWidget {
  final String workshopId;

  const WorkshopShopScreen({super.key, required this.workshopId});

  @override
  Widget build(BuildContext context) {
    final repo = context.watch<NandhiRepository>();
    final ws = repo.workshops.where((w) => w.id == workshopId).firstOrNull ?? repo.fallbackWorkshop;
    final isAuthorized = ws.isProEnabled && ws.isShopEnabled && ws.isActive;
    final workshopProductCount = repo.products.where((p) => p.workshopId == ws.id).length;

    if (!isAuthorized) {
      return ListView(
        padding: const EdgeInsets.fromLTRB(16, 20, 16, 32),
        children: [
          Container(
            padding: const EdgeInsets.all(22),
            decoration: BoxDecoration(
              color: Theme.of(context).brightness == Brightness.dark
                  ? const Color(0xFF281F12)
                  : const Color(0xFFFFFBEB),
              borderRadius: BorderRadius.circular(18),
              border: Border.all(color: const Color(0xFFD97706), width: 1.5),
            ),
            child: Column(
              children: [
                Container(
                  width: 64,
                  height: 64,
                  decoration: BoxDecoration(
                    color: const Color(0xFFD97706).withOpacity(0.15),
                    shape: BoxShape.circle,
                  ),
                  child: const Icon(Icons.lock_outline, size: 34, color: Color(0xFFB45309)),
                ),
                const SizedBox(height: 14),
                Text(
                  !ws.isActive ? 'Workshop Account Deactivated' : 'Online Shop Publishing Locked',
                  textAlign: TextAlign.center,
                  style: const TextStyle(fontSize: 18, fontWeight: FontWeight.w900),
                ),
                const SizedBox(height: 8),
                Text(
                  !ws.isActive
                      ? 'Your workshop account (${ws.name}) is currently inactive. Contact NandhiApp Admin to reactivate your account and store privileges.'
                      : 'The Online Shop (My Shop) feature for ${ws.name} requires PRO Version and Admin authorization before you can add or publish products to Customer Shop.\n\n'
                        'Ask NandhiApp Admin to enable "Authorize My Shop Feature" from Admin Login -> Workshops.',
                  textAlign: TextAlign.center,
                  style: const TextStyle(fontSize: 13, height: 1.45),
                ),
                if (workshopProductCount > 0) ...[
                  const SizedBox(height: 12),
                  Container(
                    padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 8),
                    decoration: BoxDecoration(
                      color: Theme.of(context).cardColor,
                      borderRadius: BorderRadius.circular(10),
                      border: Border.all(color: Theme.of(context).dividerColor),
                    ),
                    child: Text(
                      '$workshopProductCount previously added product(s) are safely preserved and hidden from customers until Admin re-enables your Shop.',
                      textAlign: TextAlign.center,
                      style: const TextStyle(fontSize: 11.5, fontWeight: FontWeight.w700),
                    ),
                  ),
                ],
              ],
            ),
          ),
          const SizedBox(height: 18),
          const Text('Features Unlocked Upon Admin Approval',
              style: TextStyle(fontSize: 15, fontWeight: FontWeight.w800)),
          const SizedBox(height: 8),
          ...[
            (Icons.inventory_2_outlined, 'Add, Edit & Publish Products', 'Full GST, HSN, pricing, variants & vehicle fitment specs'),
            (Icons.upload_file, 'Bulk Excel (.xlsx / .csv) Suite', 'Download templates, import product sheets & export catalog'),
            (Icons.category_outlined, 'Categories, Banners & Coupons', 'Manage shop merchandising, delivery rates & discounts'),
            (Icons.local_shipping_outlined, 'Customer Order Fulfillment', 'Track & update order stages (Placed -> Packed -> Delivered)'),
          ].map(
            (feat) => Card(
              elevation: 0,
              margin: const EdgeInsets.only(bottom: 8),
              shape: RoundedRectangleBorder(
                borderRadius: BorderRadius.circular(12),
                side: BorderSide(color: Theme.of(context).dividerColor),
              ),
              child: ListTile(
                leading: Icon(feat.$1, color: NandhiColors.primaryBlue),
                title: Text(feat.$2, style: const TextStyle(fontWeight: FontWeight.w700, fontSize: 13.5)),
                subtitle: Text(feat.$3, style: const TextStyle(fontSize: 12)),
              ),
            ),
          ),
        ],
      );
    }

    return DefaultTabController(
      length: 2,
      child: Column(
        children: [
          Container(
            width: double.infinity,
            margin: const EdgeInsets.fromLTRB(16, 8, 16, 4),
            padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 8),
            decoration: BoxDecoration(
              color: const Color(0xFFECFDF5),
              borderRadius: BorderRadius.circular(12),
              border: Border.all(color: NandhiColors.emeraldGreen),
            ),
            child: Row(
              children: [
                const Icon(Icons.verified, color: NandhiColors.emeraldGreen, size: 18),
                const SizedBox(width: 8),
                Expanded(
                  child: Text(
                    'Authorized Seller: ${ws.name} • Publishing live to Customer Shop',
                    style: const TextStyle(
                        fontSize: 12, fontWeight: FontWeight.w800, color: NandhiColors.successGreenDark),
                  ),
                ),
              ],
            ),
          ),
          const TabBar(
            tabs: [
              Tab(text: 'Products'),
              Tab(text: 'Orders'),
            ],
          ),
          Expanded(
            child: TabBarView(
              children: [
                AdminShopProductsTab(sellerWorkshopId: ws.id, sellerWorkshopName: ws.name),
                AdminShopOrdersTab(sellerWorkshopId: ws.id),
              ],
            ),
          ),
        ],
      ),
    );
  }
}
