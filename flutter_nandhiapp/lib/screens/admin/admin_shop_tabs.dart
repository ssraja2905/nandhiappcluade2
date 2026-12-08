import 'dart:convert';
import 'package:flutter/material.dart';
import 'package:provider/provider.dart';
import '../../models/models.dart';
import '../../repository/nandhi_repository.dart';
import '../../theme/nandhi_theme.dart';
import '../../utils/platform_bridge.dart';
import '../../utils/product_excel_helper.dart';
import '../../widgets/brand_widgets.dart';
import '../shop/shop_home_screen.dart';
import '../shop/shop_orders_screen.dart';

// Admin shop products tab (form, catalog list, and Excel import/export)

class AdminShopProductsTab extends StatefulWidget {
  final String? sellerWorkshopId;
  final String? sellerWorkshopName;

  const AdminShopProductsTab({
    super.key,
    this.sellerWorkshopId,
    this.sellerWorkshopName,
  });

  @override
  State<AdminShopProductsTab> createState() => _AdminShopProductsTabState();
}

class _AdminShopProductsTabState extends State<AdminShopProductsTab> {
  final _searchCtrl = TextEditingController();
  SellerFilterMode _sellerFilter = SellerFilterMode.all;

  bool get _isWorkshopMode => widget.sellerWorkshopId != null && widget.sellerWorkshopId!.isNotEmpty;

  @override
  void dispose() {
    _searchCtrl.dispose();
    super.dispose();
  }

  void _showSampleFormatDialog() {
    showDialog(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('Excel Import Sample Format (.xlsx / .csv)'),
        content: SizedBox(
          width: 400,
          height: 360,
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              const Text(
                'Use exact column headers in Row 1:',
                style: TextStyle(fontWeight: FontWeight.w700, fontSize: 12.5),
              ),
              const SizedBox(height: 8),
              Expanded(
                child: ListView.separated(
                  itemCount: ProductExcelHelper.columns.length,
                  separatorBuilder: (_, __) => const Divider(height: 1),
                  itemBuilder: (_, i) {
                    final col = ProductExcelHelper.columns[i];
                    return ListTile(
                      dense: true,
                      contentPadding: EdgeInsets.zero,
                      title: Text(
                        '${col.header}${col.required ? ' *' : ''}',
                        style: const TextStyle(fontWeight: FontWeight.w800, fontSize: 12.5),
                      ),
                      subtitle: Text('${col.formatHint} • e.g. "${col.sampleValue}"', style: const TextStyle(fontSize: 11)),
                    );
                  },
                ),
              ),
            ],
          ),
        ),
        actions: [
          OutlinedButton.icon(
            onPressed: () async {
              final csv = ProductExcelHelper.buildSampleCsv();
              await PlatformBridge.shareFile(
                filename: 'NandhiApp_Products_Sample.csv',
                bytes: utf8.encode(csv),
                text: 'NandhiApp Shop Products Sample CSV Template',
              );
            },
            icon: const Icon(Icons.table_view, size: 17),
            label: const Text('Sample .csv'),
          ),
          ElevatedButton.icon(
            onPressed: () async {
              final bytes = ProductExcelHelper.buildSampleTemplateXlsx();
              await PlatformBridge.shareFile(
                filename: 'NandhiApp_Products_Template.xlsx',
                bytes: bytes,
                text: 'NandhiApp Shop Products Excel Template (.xlsx)',
              );
            },
            icon: const Icon(Icons.download, size: 17),
            label: const Text('Download .xlsx'),
          ),
        ],
      ),
    );
  }

  Future<void> _importExcelFile(NandhiRepository repo) async {
    final bytes = await PlatformBridge.pickDocumentBytes();
    if (!mounted) return;
    if (bytes == null || bytes.isEmpty) {
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(content: Text('No .xlsx or .csv file selected.')),
      );
      return;
    }
    final res = ProductExcelHelper.parseProductsFromBytes(
      bytes,
      repo.productCategories,
      repo.products,
      sellerType: _isWorkshopMode ? 'WORKSHOP' : 'ADMIN',
      workshopId: _isWorkshopMode ? widget.sellerWorkshopId! : '',
      workshopName: _isWorkshopMode ? (widget.sellerWorkshopName ?? 'Workshop Partner') : '',
    );
    if (res.products.isNotEmpty) {
      repo.upsertProductsBatch(res.products);
    }
    showDialog(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('Excel Import Summary'),
        content: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text('Rows Scanned: ${res.totalRowsRead}'),
            Text('Imported / Updated: ${res.products.length}',
                style: const TextStyle(fontWeight: FontWeight.w800, color: NandhiColors.emeraldGreen)),
            if (res.errors.isNotEmpty) ...[
              const SizedBox(height: 8),
              const Text('Row Warnings:', style: TextStyle(fontWeight: FontWeight.w700, color: NandhiColors.errorRed)),
              ...res.errors.take(5).map((e) => Text('• $e', style: const TextStyle(fontSize: 11.5))),
            ],
          ],
        ),
        actions: [
          ElevatedButton(onPressed: () => Navigator.pop(ctx), child: const Text('Done')),
        ],
      ),
    );
  }

  Future<void> _showProductFormDialog(NandhiRepository repo, {Product? existing}) async {
    final nameCtrl = TextEditingController(text: existing?.name ?? '');
    final skuCtrl = TextEditingController(text: existing?.productCode ?? '');
    final brandCtrl = TextEditingController(text: existing?.brand ?? '');
    final priceCtrl = TextEditingController(text: existing != null ? existing.price.toStringAsFixed(0) : '');
    final mrpCtrl = TextEditingController(text: existing != null ? existing.mrp.toStringAsFixed(0) : '');
    final hsnCtrl = TextEditingController(text: existing?.hsnCode ?? '8708');
    final stockCtrl = TextEditingController(text: (existing?.stockQty ?? 15).toString());
    final maxOrdCtrl = TextEditingController(text: (existing?.maxOrderQuantity ?? 10).toString());
    final shortCtrl = TextEditingController(text: existing?.shortDescription ?? '');
    final descCtrl = TextEditingController(text: existing?.description ?? '');
    final imgCtrl = TextEditingController(text: existing?.primaryImageUrl ?? '');
    final vehiclesCtrl = TextEditingController(
      text: existing?.compatibleVehicles.map((v) => v.formatted()).join(', ') ?? '',
    );
    final tagsCtrl = TextEditingController(text: existing?.tags.join(', ') ?? '');
    final specsCtrl = TextEditingController(
      text: existing?.specifications.map((s) => '${s.key}: ${s.value}').join('\n') ?? '',
    );

    final cats = repo.productCategories;
    var catId = existing?.categoryId.isNotEmpty == true
        ? existing!.categoryId
        : (cats.isNotEmpty ? cats.first.id : '');
    var gstRate = existing?.gstRate ?? 18.0;
    var includesGst = existing?.priceIncludesGst ?? true;
    var status = existing?.status ?? ProductStatus.active;
    var isDeal = existing?.isDeal ?? false;
    var isNewArrival = existing?.isNewArrival ?? false;
    var isBestSeller = existing?.isBestSeller ?? false;
    var isFeatured = existing?.isFeatured ?? false;

    await showDialog(
      context: context,
      builder: (ctx) => StatefulBuilder(
        builder: (ctx, setState) => AlertDialog(
          title: Text(existing == null ? 'Add Shop Product' : 'Edit Product'),
          content: SizedBox(
            width: 420,
            child: SingleChildScrollView(
              child: Column(
                mainAxisSize: MainAxisSize.min,
                children: [
                  Container(
                    width: double.infinity,
                    margin: const EdgeInsets.only(bottom: 10),
                    padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 7),
                    decoration: BoxDecoration(
                      color: (_isWorkshopMode || existing?.isWorkshopProduct == true)
                          ? const Color(0xFFFFFBEB)
                          : const Color(0xFFEFF6FF),
                      borderRadius: BorderRadius.circular(10),
                      border: Border.all(
                        color: (_isWorkshopMode || existing?.isWorkshopProduct == true)
                            ? const Color(0xFFD97706)
                            : NandhiColors.primaryBlue,
                      ),
                    ),
                    child: Row(
                      children: [
                        Icon(
                          (_isWorkshopMode || existing?.isWorkshopProduct == true)
                              ? Icons.storefront
                              : Icons.verified,
                          size: 16,
                          color: (_isWorkshopMode || existing?.isWorkshopProduct == true)
                              ? const Color(0xFFB45309)
                              : NandhiColors.primaryBlue,
                        ),
                        const SizedBox(width: 8),
                        Expanded(
                          child: Text(
                            _isWorkshopMode
                                ? 'Publishing as Workshop: ${widget.sellerWorkshopName ?? 'Workshop Partner'}'
                                : (existing?.isWorkshopProduct == true
                                    ? 'Workshop Seller: ${existing!.workshopName}'
                                    : 'Publishing as NandhiApp Direct'),
                            style: const TextStyle(fontSize: 12, fontWeight: FontWeight.w700),
                          ),
                        ),
                      ],
                    ),
                  ),
                  TextField(controller: nameCtrl, decoration: const InputDecoration(labelText: 'Product Name *')),
                  const SizedBox(height: 8),
                  Row(
                    children: [
                      Expanded(child: TextField(controller: skuCtrl, decoration: const InputDecoration(labelText: 'SKU / Code *'))),
                      const SizedBox(width: 8),
                      Expanded(child: TextField(controller: brandCtrl, decoration: const InputDecoration(labelText: 'Brand'))),
                    ],
                  ),
                  const SizedBox(height: 8),
                  if (cats.isNotEmpty)
                    DropdownButtonFormField<String>(
                      value: cats.any((c) => c.id == catId) ? catId : cats.first.id,
                      decoration: const InputDecoration(labelText: 'Product Category'),
                      items: cats.map((c) => DropdownMenuItem(value: c.id, child: Text(c.name))).toList(),
                      onChanged: (v) => setState(() => catId = v!),
                    ),
                  const SizedBox(height: 8),
                  Row(
                    children: [
                      Expanded(child: TextField(controller: priceCtrl, keyboardType: TextInputType.number, decoration: const InputDecoration(labelText: 'Selling ₹ *'))),
                      const SizedBox(width: 8),
                      Expanded(child: TextField(controller: mrpCtrl, keyboardType: TextInputType.number, decoration: const InputDecoration(labelText: 'MRP ₹'))),
                    ],
                  ),
                  const SizedBox(height: 8),
                  Row(
                    children: [
                      Expanded(
                        child: DropdownButtonFormField<double>(
                          value: const [0.0, 5.0, 12.0, 18.0, 28.0].contains(gstRate) ? gstRate : 18.0,
                          decoration: const InputDecoration(labelText: 'GST %'),
                          items: const [0.0, 5.0, 12.0, 18.0, 28.0]
                              .map((g) => DropdownMenuItem(value: g, child: Text('${g.toInt()}%')))
                              .toList(),
                          onChanged: (v) => setState(() => gstRate = v!),
                        ),
                      ),
                      const SizedBox(width: 8),
                      Expanded(child: TextField(controller: hsnCtrl, decoration: const InputDecoration(labelText: 'HSN Code'))),
                    ],
                  ),
                  const SizedBox(height: 8),
                  Row(
                    children: [
                      Expanded(child: TextField(controller: stockCtrl, keyboardType: TextInputType.number, decoration: const InputDecoration(labelText: 'Stock Qty *'))),
                      const SizedBox(width: 8),
                      Expanded(child: TextField(controller: maxOrdCtrl, keyboardType: TextInputType.number, decoration: const InputDecoration(labelText: 'Max/Order'))),
                    ],
                  ),
                  const SizedBox(height: 8),
                  DropdownButtonFormField<ProductStatus>(
                    value: status,
                    decoration: const InputDecoration(labelText: 'Listing Status'),
                    items: ProductStatus.values.map((s) => DropdownMenuItem(value: s, child: Text(s.name.toUpperCase()))).toList(),
                    onChanged: (v) => setState(() => status = v!),
                  ),
                  const SizedBox(height: 8),
                  Row(
                    children: [
                      Expanded(child: TextField(controller: imgCtrl, decoration: const InputDecoration(labelText: 'Image URL or Base64'))),
                      const SizedBox(width: 6),
                      IconButton(
                        tooltip: 'Pick Photo',
                        onPressed: () async {
                          final b64 = await PlatformBridge.pickImageBase64();
                          if (b64 != null) setState(() => imgCtrl.text = b64);
                        },
                        icon: const Icon(Icons.photo_library_outlined),
                      ),
                    ],
                  ),
                  const SizedBox(height: 8),
                  TextField(controller: shortCtrl, decoration: const InputDecoration(labelText: 'Short Summary')),
                  const SizedBox(height: 8),
                  TextField(controller: descCtrl, maxLines: 2, decoration: const InputDecoration(labelText: 'Full Description')),
                  const SizedBox(height: 8),
                  TextField(controller: vehiclesCtrl, decoration: const InputDecoration(labelText: 'Compatible Vehicles (comma sep)')),
                  const SizedBox(height: 8),
                  TextField(controller: specsCtrl, maxLines: 2, decoration: const InputDecoration(labelText: 'Specs (Key: Value per line)')),
                  const SizedBox(height: 8),
                  TextField(controller: tagsCtrl, decoration: const InputDecoration(labelText: 'Tags (comma sep)')),
                  CheckboxListTile(
                    contentPadding: EdgeInsets.zero,
                    value: includesGst,
                    onChanged: (v) => setState(() => includesGst = v ?? true),
                    title: const Text('Selling Price Includes GST', style: TextStyle(fontSize: 12.5)),
                  ),
                  Wrap(
                    spacing: 6,
                    children: [
                      FilterChip(label: const Text('Deal'), selected: isDeal, onSelected: (v) => setState(() => isDeal = v)),
                      FilterChip(label: const Text('New Arrival'), selected: isNewArrival, onSelected: (v) => setState(() => isNewArrival = v)),
                      FilterChip(label: const Text('Best Seller'), selected: isBestSeller, onSelected: (v) => setState(() => isBestSeller = v)),
                      FilterChip(label: const Text('Featured'), selected: isFeatured, onSelected: (v) => setState(() => isFeatured = v)),
                    ],
                  ),
                ],
              ),
            ),
          ),
          actions: [
            TextButton(onPressed: () => Navigator.pop(ctx), child: const Text('Cancel')),
            ElevatedButton(
              onPressed: () {
                final price = double.tryParse(priceCtrl.text.trim()) ?? 0;
                if (nameCtrl.text.trim().isEmpty || price <= 0) return;
                final mrp = double.tryParse(mrpCtrl.text.trim()) ?? price;
                final matchedCat = cats.where((c) => c.id == catId).firstOrNull;
                final specs = specsCtrl.text
                    .split('\n')
                    .map((line) => line.split(':'))
                    .where((parts) => parts.length >= 2 && parts[0].trim().isNotEmpty)
                    .map((parts) => ProductSpecification(key: parts[0].trim(), value: parts.sublist(1).join(':').trim()))
                    .toList();
                final nowMs = DateTime.now().millisecondsSinceEpoch;
                final p = Product(
                  id: existing?.id ?? 'prod_$nowMs',
                  productCode: skuCtrl.text.trim().isEmpty
                      ? 'NAN-$nowMs'
                      : skuCtrl.text.trim().toUpperCase(),
                  name: nameCtrl.text.trim(),
                  slug: nameCtrl.text.trim().toLowerCase().replaceAll(RegExp(r'[^a-z0-9]+'), '-'),
                  brand: brandCtrl.text.trim(),
                  categoryId: catId,
                  categoryName: matchedCat?.name ?? '',
                  shortDescription: shortCtrl.text.trim(),
                  description: descCtrl.text.trim(),
                  price: price,
                  mrp: mrp < price ? price : mrp,
                  gstRate: gstRate,
                  priceIncludesGst: includesGst,
                  hsnCode: hsnCtrl.text.trim().isEmpty ? '8708' : hsnCtrl.text.trim(),
                  stockQty: int.tryParse(stockCtrl.text.trim()) ?? 0,
                  maxOrderQuantity: int.tryParse(maxOrdCtrl.text.trim()) ?? 10,
                  status: status,
                  isFeatured: isFeatured,
                  isDeal: isDeal,
                  isBestSeller: isBestSeller,
                  isNewArrival: isNewArrival,
                  thumbnailUrl: imgCtrl.text.trim(),
                  imageUrls: imgCtrl.text.trim().isNotEmpty ? [imgCtrl.text.trim()] : const [],
                  specifications: specs,
                  compatibleVehicles: vehiclesCtrl.text
                      .split(',')
                      .map((e) => e.trim())
                      .where((e) => e.isNotEmpty)
                      .map((e) {
                        final parts = e.split(RegExp(r'\s+'));
                        return CompatibleVehicle(
                          make: parts.first,
                          model: parts.length > 1 ? parts.sublist(1).join(' ') : 'All Models',
                        );
                      })
                      .toList(),
                  tags: tagsCtrl.text.split(',').map((e) => e.trim()).where((e) => e.isNotEmpty).toList(),
                  ratingAvg: existing?.ratingAvg ?? 0,
                  reviewCount: existing?.reviewCount ?? 0,
                  createdAtMs: existing?.createdAtMs ?? nowMs,
                  updatedAtMs: nowMs,
                  sellerType: _isWorkshopMode ? 'WORKSHOP' : (existing?.sellerType ?? 'ADMIN'),
                  workshopId: _isWorkshopMode ? widget.sellerWorkshopId! : (existing?.workshopId ?? ''),
                  workshopName: _isWorkshopMode
                      ? (widget.sellerWorkshopName ?? 'Workshop Partner')
                      : (existing?.workshopName ?? ''),
                );
                repo.upsertProduct(p);
                Navigator.pop(ctx);
              },
              child: const Text('Save Product'),
            ),
          ],
        ),
      ),
    );
    nameCtrl.dispose();
    skuCtrl.dispose();
    brandCtrl.dispose();
    priceCtrl.dispose();
    mrpCtrl.dispose();
    hsnCtrl.dispose();
    stockCtrl.dispose();
    maxOrdCtrl.dispose();
    shortCtrl.dispose();
    descCtrl.dispose();
    imgCtrl.dispose();
    vehiclesCtrl.dispose();
    tagsCtrl.dispose();
    specsCtrl.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final repo = context.watch<NandhiRepository>();
    final q = _searchCtrl.text.trim().toLowerCase();
    final scopedBase = repo.products.where((p) {
      if (_isWorkshopMode) return p.workshopId == widget.sellerWorkshopId;
      switch (_sellerFilter) {
        case SellerFilterMode.all:
          return true;
        case SellerFilterMode.nandhiDirect:
          return !p.isWorkshopProduct;
        case SellerFilterMode.workshopPartners:
          return p.isWorkshopProduct;
      }
    }).toList();

    final list = scopedBase.where((p) {
      if (q.isEmpty) return true;
      return p.name.toLowerCase().contains(q) ||
          p.productCode.toLowerCase().contains(q) ||
          p.brand.toLowerCase().contains(q) ||
          p.workshopName.toLowerCase().contains(q);
    }).toList();

    return ListView(
      padding: const EdgeInsets.fromLTRB(16, 8, 16, 28),
      children: [
        // Top Header + Add Product + Excel Suite
        Row(
          children: [
            Expanded(
              child: TextField(
                controller: _searchCtrl,
                onChanged: (_) => setState(() {}),
                decoration: const InputDecoration(hintText: 'Search SKU, name, brand...', prefixIcon: Icon(Icons.search)),
              ),
            ),
            const SizedBox(width: 8),
            ElevatedButton.icon(
              onPressed: () => _showProductFormDialog(repo),
              icon: const Icon(Icons.add, size: 17),
              label: const Text('Add'),
            ),
          ],
        ),
        if (!_isWorkshopMode) ...[
          const SizedBox(height: 8),
          Wrap(
            spacing: 6,
            children: SellerFilterMode.values.map((m) {
              return ChoiceChip(
                label: Text(m.label, style: const TextStyle(fontSize: 11.5)),
                selected: _sellerFilter == m,
                onSelected: (_) => setState(() => _sellerFilter = m),
              );
            }).toList(),
          ),
        ],
        const SizedBox(height: 8),
        Wrap(
          spacing: 8,
          runSpacing: 6,
          children: [
            ActionChip(
              avatar: const Icon(Icons.upload_file, size: 16, color: NandhiColors.primaryBlue),
              label: const Text('Import Excel/CSV'),
              onPressed: () => _importExcelFile(repo),
            ),
            ActionChip(
              avatar: const Icon(Icons.download, size: 16, color: NandhiColors.emeraldGreen),
              label: const Text('Export .xlsx'),
              onPressed: () async {
                final exportList = _isWorkshopMode ? scopedBase : repo.products;
                final bytes = ProductExcelHelper.buildProductsXlsx(exportList, repo.productCategories);
                await PlatformBridge.shareFile(
                  filename: _isWorkshopMode
                      ? 'Workshop_${widget.sellerWorkshopId}_Products.xlsx'
                      : 'NandhiApp_Products_Export.xlsx',
                  bytes: bytes,
                  text: 'Products Catalogue Export (${exportList.length} items)',
                );
              },
            ),
            ActionChip(
              avatar: const Icon(Icons.info_outline, size: 16, color: NandhiColors.accentOrange),
              label: const Text('Sample Excel Format'),
              onPressed: _showSampleFormatDialog,
            ),
          ],
        ),
        const SizedBox(height: 12),

        if (list.isEmpty)
          const Card(
            elevation: 0,
            child: Padding(
              padding: EdgeInsets.all(28),
              child: Center(
                child: Text('No products yet — tap Add or Import Excel/CSV above.',
                    style: TextStyle(fontWeight: FontWeight.w700)),
              ),
            ),
          )
        else
          ...list.map(
            (p) => Card(
              elevation: 0,
              margin: const EdgeInsets.only(bottom: 10),
              shape: RoundedRectangleBorder(
                borderRadius: BorderRadius.circular(14),
                side: BorderSide(
                  color: p.isWorkshopProduct ? const Color(0xFFD97706).withOpacity(0.55) : Theme.of(context).dividerColor,
                ),
              ),
              child: Padding(
                padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 8),
                child: Row(
                  children: [
                    ClipRRect(
                      borderRadius: BorderRadius.circular(8),
                      child: SizedBox(width: 52, height: 52, child: ShopImageWidget(imageUrl: p.primaryImageUrl)),
                    ),
                    const SizedBox(width: 10),
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Row(
                            children: [
                              Expanded(child: Text(p.name, style: const TextStyle(fontWeight: FontWeight.w800, fontSize: 13.5))),
                              StatusBadge(
                                text: p.stockQty <= 0 ? 'OOS' : 'Stock ${p.stockQty}',
                                color: p.stockQty <= 0 ? NandhiColors.errorRed : NandhiColors.emeraldGreen,
                              ),
                            ],
                          ),
                          const SizedBox(height: 2),
                          Text('SKU: ${p.productCode} • ₹${p.price.toStringAsFixed(0)} • ${p.status.name.toUpperCase()}',
                              style: const TextStyle(fontSize: 11.5)),
                          const SizedBox(height: 4),
                          Container(
                            padding: const EdgeInsets.symmetric(horizontal: 6, vertical: 2),
                            decoration: BoxDecoration(
                              color: p.isWorkshopProduct ? const Color(0xFFFFFBEB) : const Color(0xFFEFF6FF),
                              borderRadius: BorderRadius.circular(6),
                              border: Border.all(
                                color: p.isWorkshopProduct ? const Color(0xFFD97706) : NandhiColors.primaryBlue,
                                width: 0.7,
                              ),
                            ),
                            child: Text(
                              p.isWorkshopProduct ? 'Workshop: ${p.workshopName}' : 'NandhiApp Direct',
                              style: TextStyle(
                                fontSize: 10,
                                fontWeight: FontWeight.w700,
                                color: p.isWorkshopProduct ? const Color(0xFFB45309) : NandhiColors.primaryBlue,
                              ),
                            ),
                          ),
                        ],
                      ),
                    ),
                    Column(
                      mainAxisSize: MainAxisSize.min,
                      children: [
                        IconButton(
                          visualDensity: VisualDensity.compact,
                          onPressed: () => _showProductFormDialog(repo, existing: p),
                          icon: const Icon(Icons.edit_outlined, size: 19),
                        ),
                        IconButton(
                          visualDensity: VisualDensity.compact,
                          onPressed: () => repo.deleteProduct(p.id),
                          icon: const Icon(Icons.delete_outline, color: NandhiColors.errorRed, size: 19),
                        ),
                      ],
                    ),
                  ],
                ),
              ),
            ),
          ),
      ],
    );
  }
}

// Admin categories, banners, store config, and coupons tab

class AdminShopCatalogBannersTab extends StatelessWidget {
  final String? sellerWorkshopId;
  final String? sellerWorkshopName;

  const AdminShopCatalogBannersTab({
    super.key,
    this.sellerWorkshopId,
    this.sellerWorkshopName,
  });

  Future<void> _showCategoryDialog(BuildContext context, NandhiRepository repo, {ProductCategory? existing}) async {
    final nameCtrl = TextEditingController(text: existing?.name ?? '');
    final orderCtrl = TextEditingController(text: (existing?.sortOrder ?? repo.productCategories.length + 1).toString());
    final iconCtrl = TextEditingController(text: existing?.iconName ?? 'category');
    var active = existing?.isActive ?? true;

    await showDialog(
      context: context,
      builder: (ctx) => StatefulBuilder(
        builder: (ctx, setState) => AlertDialog(
          title: Text(existing == null ? 'Add Product Category' : 'Edit Category'),
          content: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              TextField(controller: nameCtrl, decoration: const InputDecoration(labelText: 'Category Name *')),
              const SizedBox(height: 8),
              TextField(controller: orderCtrl, keyboardType: TextInputType.number, decoration: const InputDecoration(labelText: 'Sort Order')),
              const SizedBox(height: 8),
              TextField(controller: iconCtrl, decoration: const InputDecoration(labelText: 'Icon Key (e.g. tire, oil, battery, brake)')),
              CheckboxListTile(
                contentPadding: EdgeInsets.zero,
                value: active,
                onChanged: (v) => setState(() => active = v ?? true),
                title: const Text('Active in Shop', style: TextStyle(fontSize: 13)),
              ),
            ],
          ),
          actions: [
            TextButton(onPressed: () => Navigator.pop(ctx), child: const Text('Cancel')),
            ElevatedButton(
              onPressed: () {
                if (nameCtrl.text.trim().isEmpty) return;
                repo.upsertProductCategory(
                  ProductCategory(
                    id: existing?.id ?? 'cat_${DateTime.now().millisecondsSinceEpoch}',
                    name: nameCtrl.text.trim(),
                    slug: nameCtrl.text.trim().toLowerCase().replaceAll(RegExp(r'[^a-z0-9]+'), '-'),
                    iconName: iconCtrl.text.trim().isEmpty ? 'category' : iconCtrl.text.trim(),
                    sortOrder: int.tryParse(orderCtrl.text.trim()) ?? 1,
                    isActive: active,
                  ),
                );
                Navigator.pop(ctx);
              },
              child: const Text('Save'),
            ),
          ],
        ),
      ),
    );
    nameCtrl.dispose();
    orderCtrl.dispose();
    iconCtrl.dispose();
  }

  Future<void> _showBannerDialog(BuildContext context, NandhiRepository repo, {ShopBanner? existing}) async {
    final titleCtrl = TextEditingController(text: existing?.title ?? '');
    final subCtrl = TextEditingController(text: existing?.subtitle ?? 'LIMITED OFFER');
    final targetCtrl = TextEditingController(text: existing?.actionTarget ?? '');
    final imgCtrl = TextEditingController(text: existing?.imageUrl ?? '');
    var actionType = existing?.actionType ?? BannerActionType.category;
    var active = existing?.active ?? true;

    await showDialog(
      context: context,
      builder: (ctx) => StatefulBuilder(
        builder: (ctx, setState) => AlertDialog(
          title: Text(existing == null ? 'Add Promo Banner' : 'Edit Promo Banner'),
          content: SingleChildScrollView(
            child: Column(
              mainAxisSize: MainAxisSize.min,
              children: [
                TextField(controller: titleCtrl, decoration: const InputDecoration(labelText: 'Banner Headline *')),
                const SizedBox(height: 8),
                TextField(controller: subCtrl, decoration: const InputDecoration(labelText: 'Badge Subtitle')),
                const SizedBox(height: 8),
                DropdownButtonFormField<BannerActionType>(
                  value: actionType,
                  decoration: const InputDecoration(labelText: 'Tap Target Type'),
                  items: BannerActionType.values
                      .map((t) => DropdownMenuItem(value: t, child: Text(t.name.toUpperCase())))
                      .toList(),
                  onChanged: (v) => setState(() => actionType = v!),
                ),
                const SizedBox(height: 8),
                TextField(controller: targetCtrl, decoration: const InputDecoration(labelText: 'Target ID / Search Keyword')),
                const SizedBox(height: 8),
                TextField(controller: imgCtrl, decoration: const InputDecoration(labelText: 'Image URL / Base64 (Opt)')),
                CheckboxListTile(
                  contentPadding: EdgeInsets.zero,
                  value: active,
                  onChanged: (v) => setState(() => active = v ?? true),
                  title: const Text('Active Carousel Banner', style: TextStyle(fontSize: 13)),
                ),
              ],
            ),
          ),
          actions: [
            TextButton(onPressed: () => Navigator.pop(ctx), child: const Text('Cancel')),
            ElevatedButton(
              onPressed: () {
                if (titleCtrl.text.trim().isEmpty) return;
                repo.upsertShopBanner(
                  ShopBanner(
                    id: existing?.id ?? 'ban_${DateTime.now().millisecondsSinceEpoch}',
                    title: titleCtrl.text.trim(),
                    subtitle: subCtrl.text.trim(),
                    imageUrl: imgCtrl.text.trim(),
                    actionType: actionType,
                    actionTarget: targetCtrl.text.trim(),
                    active: active,
                  ),
                );
                Navigator.pop(ctx);
              },
              child: const Text('Save Banner'),
            ),
          ],
        ),
      ),
    );
    titleCtrl.dispose();
    subCtrl.dispose();
    targetCtrl.dispose();
    imgCtrl.dispose();
  }

  Future<void> _showConfigDialog(BuildContext context, NandhiRepository repo) async {
    final c = repo.shopConfig;
    final stdFeeCtrl = TextEditingController(text: c.standardDeliveryCharge.toStringAsFixed(0));
    final freeCtrl = TextEditingController(text: c.freeDeliveryThreshold.toStringAsFixed(0));
    final expFeeCtrl = TextEditingController(text: c.expressDeliveryCharge.toStringAsFixed(0));
    final stdEtaCtrl = TextEditingController(text: c.standardDeliveryEta);
    final expEtaCtrl = TextEditingController(text: c.expressDeliveryEta);
    final returnCtrl = TextEditingController(text: c.defaultReturnPolicyText);
    final sellerCtrl = TextEditingController(text: c.sellerLegalName);
    final gstCtrl = TextEditingController(text: c.sellerGstin);

    await showDialog(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('Shop Delivery, GST & Return Policy'),
        content: SingleChildScrollView(
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              Row(
                children: [
                  Expanded(child: TextField(controller: stdFeeCtrl, keyboardType: TextInputType.number, decoration: const InputDecoration(labelText: 'Std Fee ₹'))),
                  const SizedBox(width: 8),
                  Expanded(child: TextField(controller: freeCtrl, keyboardType: TextInputType.number, decoration: const InputDecoration(labelText: 'Free Above ₹'))),
                ],
              ),
              const SizedBox(height: 8),
              TextField(controller: expFeeCtrl, keyboardType: TextInputType.number, decoration: const InputDecoration(labelText: 'Express Fee ₹')),
              const SizedBox(height: 8),
              TextField(controller: stdEtaCtrl, decoration: const InputDecoration(labelText: 'Standard ETA Text')),
              const SizedBox(height: 8),
              TextField(controller: expEtaCtrl, decoration: const InputDecoration(labelText: 'Express ETA Text')),
              const SizedBox(height: 8),
              TextField(controller: returnCtrl, maxLines: 2, decoration: const InputDecoration(labelText: 'Return Policy Text')),
              const SizedBox(height: 8),
              TextField(controller: sellerCtrl, decoration: const InputDecoration(labelText: 'Invoice Seller Legal Name')),
              const SizedBox(height: 8),
              TextField(controller: gstCtrl, decoration: const InputDecoration(labelText: 'Seller GSTIN')),
            ],
          ),
        ),
        actions: [
          TextButton(onPressed: () => Navigator.pop(ctx), child: const Text('Cancel')),
          ElevatedButton(
            onPressed: () {
              repo.updateShopConfig(
                c.copyWith(
                  standardDeliveryCharge: double.tryParse(stdFeeCtrl.text.trim()) ?? c.standardDeliveryCharge,
                  freeDeliveryThreshold: double.tryParse(freeCtrl.text.trim()) ?? c.freeDeliveryThreshold,
                  expressDeliveryCharge: double.tryParse(expFeeCtrl.text.trim()) ?? c.expressDeliveryCharge,
                  standardDeliveryEta: stdEtaCtrl.text.trim(),
                  expressDeliveryEta: expEtaCtrl.text.trim(),
                  defaultReturnPolicyText: returnCtrl.text.trim(),
                  sellerLegalName: sellerCtrl.text.trim(),
                  sellerGstin: gstCtrl.text.trim(),
                ),
              );
              Navigator.pop(ctx);
            },
            child: const Text('Save Config'),
          ),
        ],
      ),
    );
    stdFeeCtrl.dispose();
    freeCtrl.dispose();
    expFeeCtrl.dispose();
    stdEtaCtrl.dispose();
    expEtaCtrl.dispose();
    returnCtrl.dispose();
    sellerCtrl.dispose();
    gstCtrl.dispose();
  }

  Future<void> _showCouponDialog(BuildContext context, NandhiRepository repo, {OfferCoupon? existing}) async {
    final codeCtrl = TextEditingController(text: existing?.code ?? '');
    final titleCtrl = TextEditingController(text: existing?.title ?? '');
    final pctCtrl = TextEditingController(text: (existing?.discountPercent ?? 15).toString());
    final maxCtrl = TextEditingController(text: (existing?.maxDiscount ?? 300).toString());
    final minCtrl = TextEditingController(text: (existing?.minSpend ?? 999).toString());

    await showDialog(
      context: context,
      builder: (ctx) => AlertDialog(
        title: Text(existing == null ? 'Create Store Coupon' : 'Edit Coupon'),
        content: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            TextField(controller: codeCtrl, textCapitalization: TextCapitalization.characters, decoration: const InputDecoration(labelText: 'Coupon Code *')),
            const SizedBox(height: 8),
            TextField(controller: titleCtrl, decoration: const InputDecoration(labelText: 'Title *')),
            const SizedBox(height: 8),
            Row(
              children: [
                Expanded(child: TextField(controller: pctCtrl, keyboardType: TextInputType.number, decoration: const InputDecoration(labelText: 'Discount %'))),
                const SizedBox(width: 8),
                Expanded(child: TextField(controller: maxCtrl, keyboardType: TextInputType.number, decoration: const InputDecoration(labelText: 'Max Off ₹'))),
              ],
            ),
            const SizedBox(height: 8),
            TextField(controller: minCtrl, keyboardType: TextInputType.number, decoration: const InputDecoration(labelText: 'Min Spend ₹')),
          ],
        ),
        actions: [
          TextButton(onPressed: () => Navigator.pop(ctx), child: const Text('Cancel')),
          ElevatedButton(
            onPressed: () {
              if (codeCtrl.text.trim().isEmpty) return;
              repo.upsertCoupon(
                OfferCoupon(
                  id: existing?.id ?? 'coup_${DateTime.now().millisecondsSinceEpoch}',
                  code: codeCtrl.text.trim().toUpperCase(),
                  title: titleCtrl.text.trim().isEmpty ? 'Special Discount' : titleCtrl.text.trim(),
                  description: '${pctCtrl.text.trim()}% OFF up to ₹${maxCtrl.text.trim()}',
                  discountPercent: int.tryParse(pctCtrl.text.trim()) ?? 10,
                  maxDiscount: int.tryParse(maxCtrl.text.trim()) ?? 250,
                  minSpend: int.tryParse(minCtrl.text.trim()) ?? 500,
                  expiryDate: '31 Dec 2026',
                ),
              );
              Navigator.pop(ctx);
            },
            child: const Text('Save Coupon'),
          ),
        ],
      ),
    );
    codeCtrl.dispose();
    titleCtrl.dispose();
    pctCtrl.dispose();
    maxCtrl.dispose();
    minCtrl.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final repo = context.watch<NandhiRepository>();
    return ListView(
      padding: const EdgeInsets.fromLTRB(16, 8, 16, 28),
      children: [
        // Categories Section
        Row(
          children: [
            Expanded(child: Text('Shop Categories (${repo.productCategories.length})', style: const TextStyle(fontSize: 16, fontWeight: FontWeight.w800))),
            ElevatedButton.icon(
              onPressed: () => _showCategoryDialog(context, repo),
              icon: const Icon(Icons.add, size: 17),
              label: const Text('Category'),
            ),
          ],
        ),
        const SizedBox(height: 6),
        if (repo.productCategories.isEmpty)
          const Text('No categories added yet.')
        else
          ...repo.productCategories.map(
            (c) => Card(
              elevation: 0,
              margin: const EdgeInsets.only(bottom: 6),
              child: ListTile(
                title: Text(c.name, style: const TextStyle(fontWeight: FontWeight.w700)),
                subtitle: Text('Sort: ${c.sortOrder} • ${c.isActive ? 'Active' : 'Hidden'}'),
                trailing: Row(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    IconButton(onPressed: () => _showCategoryDialog(context, repo, existing: c), icon: const Icon(Icons.edit_outlined)),
                    IconButton(onPressed: () => repo.deleteProductCategory(c.id), icon: const Icon(Icons.delete_outline, color: NandhiColors.errorRed)),
                  ],
                ),
              ),
            ),
          ),

        const Divider(height: 26),
        // Banners Section
        Row(
          children: [
            Expanded(child: Text('Promo Banners (${repo.shopBanners.length})', style: const TextStyle(fontSize: 16, fontWeight: FontWeight.w800))),
            ElevatedButton.icon(
              onPressed: () => _showBannerDialog(context, repo),
              icon: const Icon(Icons.add, size: 17),
              label: const Text('Banner'),
            ),
          ],
        ),
        const SizedBox(height: 6),
        if (repo.shopBanners.isEmpty)
          const Text('No promo banners added yet.')
        else
          ...repo.shopBanners.map(
            (b) => Card(
              elevation: 0,
              margin: const EdgeInsets.only(bottom: 6),
              child: ListTile(
                title: Text(b.title, style: const TextStyle(fontWeight: FontWeight.w700)),
                subtitle: Text('${b.subtitle} • ${b.actionType.name} -> ${b.actionTarget}'),
                trailing: Row(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    IconButton(onPressed: () => _showBannerDialog(context, repo, existing: b), icon: const Icon(Icons.edit_outlined)),
                    IconButton(onPressed: () => repo.deleteShopBanner(b.id), icon: const Icon(Icons.delete_outline, color: NandhiColors.errorRed)),
                  ],
                ),
              ),
            ),
          ),

        const Divider(height: 26),
        // Store Delivery / Policy Config
        Row(
          children: [
            const Expanded(child: Text('Delivery & Tax Policy Config', style: TextStyle(fontSize: 16, fontWeight: FontWeight.w800))),
            OutlinedButton.icon(
              onPressed: () => _showConfigDialog(context, repo),
              icon: const Icon(Icons.settings, size: 17),
              label: const Text('Edit Config'),
            ),
          ],
        ),
        const SizedBox(height: 6),
        Card(
          elevation: 0,
          child: Padding(
            padding: const EdgeInsets.all(12),
            child: Text(
              'Standard Delivery: ₹${repo.shopConfig.standardDeliveryCharge.toInt()} (Free >= ₹${repo.shopConfig.freeDeliveryThreshold.toInt()}) • Express: ₹${repo.shopConfig.expressDeliveryCharge.toInt()}\n'
              'Seller: ${repo.shopConfig.sellerLegalName} (${repo.shopConfig.sellerGstin})\n'
              'Returns: ${repo.shopConfig.defaultReturnPolicyText}',
              style: const TextStyle(fontSize: 12),
            ),
          ),
        ),

        const Divider(height: 26),
        // Coupons
        Row(
          children: [
            Expanded(child: Text('Store Coupons (${repo.coupons.length})', style: const TextStyle(fontSize: 16, fontWeight: FontWeight.w800))),
            ElevatedButton.icon(
              onPressed: () => _showCouponDialog(context, repo),
              icon: const Icon(Icons.add, size: 17),
              label: const Text('Coupon'),
            ),
          ],
        ),
        const SizedBox(height: 6),
        ...repo.coupons.map(
          (c) => Card(
            elevation: 0,
            margin: const EdgeInsets.only(bottom: 6),
            child: ListTile(
              title: Text('${c.code} (${c.discountPercent}% OFF)', style: const TextStyle(fontWeight: FontWeight.w800)),
              subtitle: Text('Min ₹${c.minSpend} • Max ₹${c.maxDiscount}'),
              trailing: IconButton(
                onPressed: () => repo.deleteCoupon(c.id),
                icon: const Icon(Icons.delete_outline, color: NandhiColors.errorRed),
              ),
            ),
          ),
        ),
      ],
    );
  }
}

// Admin shop orders fulfillment tab

class AdminShopOrdersTab extends StatelessWidget {
  final String? sellerWorkshopId;

  const AdminShopOrdersTab({super.key, this.sellerWorkshopId});

  @override
  Widget build(BuildContext context) {
    final repo = context.watch<NandhiRepository>();
    final isWorkshopMode = sellerWorkshopId != null && sellerWorkshopId!.isNotEmpty;
    final productMap = {for (final p in repo.products) p.id: p};
    final orders = isWorkshopMode
        ? repo.shopOrders.where((o) {
            return o.items.any((item) =>
                item.workshopId == sellerWorkshopId || productMap[item.productId]?.workshopId == sellerWorkshopId);
          }).toList()
        : repo.shopOrders;

    if (orders.isEmpty) {
      return Center(
        child: Text(
          isWorkshopMode ? 'No customer orders for your workshop products yet.' : 'No customer shop orders yet.',
          style: const TextStyle(fontWeight: FontWeight.w700),
        ),
      );
    }

    return ListView.builder(
      padding: const EdgeInsets.fromLTRB(16, 8, 16, 28),
      itemCount: orders.length,
      itemBuilder: (_, i) {
        final o = orders[i];
        const flow = [
          ShopOrderStatus.placed,
          ShopOrderStatus.confirmed,
          ShopOrderStatus.packed,
          ShopOrderStatus.shipped,
          ShopOrderStatus.delivered,
        ];
        final idx = flow.indexOf(o.status);
        final next = (idx >= 0 && idx < flow.length - 1) ? flow[idx + 1] : null;

        return Card(
          elevation: 0,
          margin: const EdgeInsets.only(bottom: 10),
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
                      child: Text('${o.orderNumber} • ${o.customerName}',
                          style: const TextStyle(fontWeight: FontWeight.w800)),
                    ),
                    StatusBadge(
                      text: o.status.display,
                      color: o.status == ShopOrderStatus.cancelled
                          ? NandhiColors.errorRed
                          : NandhiColors.primaryBlue,
                    ),
                  ],
                ),
                Text('${o.items.length} item(s) • ₹${o.totalAmount.toStringAsFixed(2)} • ${o.customerPhone}'),
                const SizedBox(height: 8),
                Row(
                  children: [
                    OutlinedButton(
                      onPressed: () => Navigator.of(context).push(
                        MaterialPageRoute(builder: (_) => ShopOrderDetailScreen(orderId: o.id)),
                      ),
                      child: const Text('Inspect & Invoice'),
                    ),
                    const Spacer(),
                    if (next != null)
                      ElevatedButton(
                        onPressed: () => repo.updateShopOrderStatus(o.id, next),
                        child: Text('Mark ${next.display}'),
                      ),
                  ],
                ),
              ],
            ),
          ),
        );
      },
    );
  }
}
