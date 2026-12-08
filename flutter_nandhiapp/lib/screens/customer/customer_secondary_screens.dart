import 'package:flutter/material.dart';
import 'package:provider/provider.dart';
import '../../models/models.dart';
import '../../repository/nandhi_repository.dart';
import '../../theme/nandhi_theme.dart';
import '../../utils/platform_bridge.dart';
import '../../viewmodels/app_viewmodel.dart';
import '../../viewmodels/auth_viewmodel.dart';
import '../../viewmodels/shop_viewmodel.dart';
import '../../services/push_notification_service.dart';
import '../../widgets/brand_widgets.dart';
import '../../widgets/live_tracking_widget.dart';
import '../shop/shop_catalog_screen.dart';
import '../shop/shop_orders_screen.dart';
import 'customer_bookings_list_screen.dart';

// Vehicle garage screen (add, edit, default, delete, and document vault)

class GarageScreen extends StatelessWidget {
  const GarageScreen({super.key});

  Future<void> _showVehicleFormDialog(BuildContext context, NandhiRepository repo, {Vehicle? existing}) async {
    final regCtrl = TextEditingController(text: existing?.regNumber ?? '');
    final makeCtrl = TextEditingController(text: existing?.make ?? '');
    final modelCtrl = TextEditingController(text: existing?.model ?? '');
    final yearCtrl = TextEditingController(text: (existing?.year ?? 2023).toString());
    final odoCtrl = TextEditingController(text: (existing?.odometerKm ?? 12000).toString());
    final tyreCtrl = TextEditingController(text: existing?.tyreSize ?? '195/55 R16');
    var vType = existing?.type ?? VehicleType.car;
    var fuelType = existing?.fuelType ?? FuelType.petrol;
    var isDefault = existing?.isDefault ?? repo.vehicles.isEmpty;

    await showDialog(
      context: context,
      builder: (ctx) => StatefulBuilder(
        builder: (ctx, setState) => AlertDialog(
          title: Text(existing == null ? 'Add Vehicle' : 'Edit Vehicle'),
          content: SingleChildScrollView(
            child: Column(
              mainAxisSize: MainAxisSize.min,
              children: [
                Row(
                  children: [
                    Expanded(
                      child: TextField(
                        controller: regCtrl,
                        textCapitalization: TextCapitalization.characters,
                        decoration: const InputDecoration(labelText: 'Reg Number (e.g. TN 38 ND 2026)'),
                      ),
                    ),
                    const SizedBox(width: 6),
                    TextButton(
                      onPressed: () {
                        final v = repo.lookupVahanRegistration(regCtrl.text);
                        setState(() {
                          regCtrl.text = v.regNumber;
                          makeCtrl.text = v.make;
                          modelCtrl.text = v.model;
                          yearCtrl.text = v.year.toString();
                          tyreCtrl.text = v.tyreSize;
                          vType = v.vehicleType;
                          fuelType = v.fuelType;
                        });
                      },
                      child: const Text('Vahan Fetch'),
                    ),
                  ],
                ),
                const SizedBox(height: 8),
                TextField(controller: makeCtrl, decoration: const InputDecoration(labelText: 'Make (e.g. Hyundai)')),
                const SizedBox(height: 8),
                TextField(controller: modelCtrl, decoration: const InputDecoration(labelText: 'Model (e.g. Creta SX)')),
                const SizedBox(height: 8),
                Row(
                  children: [
                    Expanded(
                      child: DropdownButtonFormField<VehicleType>(
                        value: vType,
                        decoration: const InputDecoration(labelText: 'Type'),
                        items: VehicleType.values
                            .map((t) => DropdownMenuItem(value: t, child: Text(t.display)))
                            .toList(),
                        onChanged: (v) => setState(() => vType = v!),
                      ),
                    ),
                    const SizedBox(width: 8),
                    Expanded(
                      child: DropdownButtonFormField<FuelType>(
                        value: fuelType,
                        decoration: const InputDecoration(labelText: 'Fuel'),
                        items: FuelType.values
                            .map((f) => DropdownMenuItem(value: f, child: Text(f.display)))
                            .toList(),
                        onChanged: (v) => setState(() => fuelType = v!),
                      ),
                    ),
                  ],
                ),
                const SizedBox(height: 8),
                Row(
                  children: [
                    Expanded(
                      child: TextField(
                        controller: yearCtrl,
                        keyboardType: TextInputType.number,
                        decoration: const InputDecoration(labelText: 'Year'),
                      ),
                    ),
                    const SizedBox(width: 8),
                    Expanded(
                      child: TextField(
                        controller: odoCtrl,
                        keyboardType: TextInputType.number,
                        decoration: const InputDecoration(labelText: 'Odometer (km)'),
                      ),
                    ),
                  ],
                ),
                const SizedBox(height: 8),
                TextField(controller: tyreCtrl, decoration: const InputDecoration(labelText: 'Tyre Size')),
                CheckboxListTile(
                  contentPadding: EdgeInsets.zero,
                  value: isDefault,
                  onChanged: (v) => setState(() => isDefault = v ?? false),
                  title: const Text('Set as Primary Default Vehicle', style: TextStyle(fontSize: 13)),
                ),
              ],
            ),
          ),
          actions: [
            TextButton(onPressed: () => Navigator.pop(ctx), child: const Text('Cancel')),
            ElevatedButton(
              onPressed: () {
                if (makeCtrl.text.trim().isEmpty || regCtrl.text.trim().isEmpty) return;
                final v = Vehicle(
                  id: existing?.id ?? 'veh_${DateTime.now().millisecondsSinceEpoch}',
                  make: makeCtrl.text.trim(),
                  model: modelCtrl.text.trim(),
                  year: int.tryParse(yearCtrl.text.trim()) ?? 2023,
                  type: vType,
                  fuelType: fuelType,
                  regNumber: regCtrl.text.trim().toUpperCase(),
                  odometerKm: int.tryParse(odoCtrl.text.trim()) ?? 0,
                  tyreSize: tyreCtrl.text.trim(),
                  isDefault: isDefault,
                  customerId: existing?.customerId.isNotEmpty == true ? existing!.customerId : (repo.authSession.currentUser?.id ?? ''),
                  insuranceExpiryDate: existing?.insuranceExpiryDate ?? '15 Mar 2027',
                  pollutionExpiryDate: existing?.pollutionExpiryDate ?? '20 Nov 2026',
                );
                if (existing == null) {
                  repo.addVehicle(v);
                } else {
                  repo.updateVehicle(v);
                }
                Navigator.pop(ctx);
              },
              child: Text(existing == null ? 'Add Vehicle' : 'Save Changes'),
            ),
          ],
        ),
      ),
    );
    regCtrl.dispose();
    makeCtrl.dispose();
    modelCtrl.dispose();
    yearCtrl.dispose();
    odoCtrl.dispose();
    tyreCtrl.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final repo = context.watch<NandhiRepository>();
    return Scaffold(
      body: ListView(
        padding: const EdgeInsets.fromLTRB(16, 12, 16, 84),
        children: [
          Row(
            children: [
              const Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text('My Vehicle Garage', style: TextStyle(fontSize: 18, fontWeight: FontWeight.w800)),
                    Text('HSRP plates, Vahan sync, Insurance & PUC vault', style: TextStyle(fontSize: 12)),
                  ],
                ),
              ),
              ElevatedButton.icon(
                onPressed: () => _showVehicleFormDialog(context, repo),
                icon: const Icon(Icons.add, size: 17),
                label: const Text('Add'),
              ),
            ],
          ),
          const SizedBox(height: 12),
          if (repo.vehicles.isEmpty)
            const Padding(
              padding: EdgeInsets.symmetric(vertical: 40),
              child: Center(child: Text('No vehicles in your garage yet.')),
            )
          else
            ...repo.vehicles.map(
              (v) => Card(
                elevation: 0,
                margin: const EdgeInsets.only(bottom: 12),
                shape: RoundedRectangleBorder(
                  borderRadius: BorderRadius.circular(16),
                  side: BorderSide(
                    color: v.isDefault ? NandhiColors.primaryBlue : Theme.of(context).dividerColor,
                    width: v.isDefault ? 1.5 : 1,
                  ),
                ),
                child: Padding(
                  padding: const EdgeInsets.all(14),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Row(
                        children: [
                          Icon(
                            v.type == VehicleType.bike ? Icons.two_wheeler : Icons.directions_car,
                            color: NandhiColors.primaryBlue,
                          ),
                          const SizedBox(width: 8),
                          Expanded(
                            child: Text('${v.make} ${v.model} (${v.year})',
                                style: const TextStyle(fontWeight: FontWeight.w800, fontSize: 15)),
                          ),
                          if (v.isDefault)
                            const StatusBadge(text: 'Primary', color: NandhiColors.emeraldGreen),
                        ],
                      ),
                      const SizedBox(height: 8),
                      Row(
                        children: [
                          HsrpNumberPlate(regNumber: v.regNumber),
                          const SizedBox(width: 10),
                          Text('${v.fuelType.display} • ${v.odometerKm} km', style: const TextStyle(fontSize: 12.5)),
                        ],
                      ),
                      const SizedBox(height: 8),
                      Text(
                        'Tyre: ${v.tyreSize.isNotEmpty ? v.tyreSize : '-'} • Ins Exp: ${v.insuranceExpiryDate.isNotEmpty ? v.insuranceExpiryDate : 'Verified'} • PUC Exp: ${v.pollutionExpiryDate.isNotEmpty ? v.pollutionExpiryDate : 'Valid'}',
                        style: TextStyle(fontSize: 11.5, color: Theme.of(context).colorScheme.onSurfaceVariant),
                      ),
                      const SizedBox(height: 10),
                      Row(
                        children: [
                          if (!v.isDefault)
                            TextButton(
                              onPressed: () => repo.setDefaultVehicle(v.id),
                              child: const Text('Set Primary'),
                            ),
                          TextButton.icon(
                            onPressed: () => _showVehicleFormDialog(context, repo, existing: v),
                            icon: const Icon(Icons.edit_outlined, size: 16),
                            label: const Text('Edit'),
                          ),
                          const Spacer(),
                          IconButton(
                            tooltip: 'Delete Vehicle',
                            onPressed: () async {
                              final confirmed = await showDialog<bool>(
                                context: context,
                                builder: (ctx) => AlertDialog(
                                  title: const Text('Delete Vehicle?'),
                                  content: Text(
                                    'Remove ${v.make} ${v.model} (${v.regNumber}) from your garage? This will sync to Cloud Firestore.',
                                  ),
                                  actions: [
                                    TextButton(
                                      onPressed: () => Navigator.pop(ctx, false),
                                      child: const Text('Cancel'),
                                    ),
                                    ElevatedButton(
                                      style: ElevatedButton.styleFrom(
                                        backgroundColor: NandhiColors.errorRed,
                                        foregroundColor: Colors.white,
                                      ),
                                      onPressed: () => Navigator.pop(ctx, true),
                                      child: const Text('Delete'),
                                    ),
                                  ],
                                ),
                              );
                              if (confirmed == true) {
                                repo.deleteVehicle(v.id);
                              }
                            },
                            icon: const Icon(Icons.delete_outline, color: NandhiColors.errorRed),
                          ),
                        ],
                      ),
                    ],
                  ),
                ),
              ),
            ),
        ],
      ),
    );
  }
}

// Offers, scratch cards, and wallet top-up screen

class CustomerOffersWalletScreen extends StatelessWidget {
  const CustomerOffersWalletScreen({super.key});

  Future<void> _showTopUpDialog(BuildContext context, NandhiRepository repo) async {
    final amtCtrl = TextEditingController(text: '500');
    await showDialog(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('Top Up Nandhi Wallet'),
        content: TextField(
          controller: amtCtrl,
          keyboardType: TextInputType.number,
          decoration: const InputDecoration(labelText: 'Amount (₹)', prefixText: '₹ '),
        ),
        actions: [
          TextButton(onPressed: () => Navigator.pop(ctx), child: const Text('Cancel')),
          ElevatedButton(
            onPressed: () {
              final amt = double.tryParse(amtCtrl.text.trim()) ?? 0;
              if (amt > 0) {
                repo.addWalletTopUp(amt);
                Navigator.pop(ctx);
                ScaffoldMessenger.of(context).showSnackBar(
                  SnackBar(content: Text('₹${amt.toStringAsFixed(0)} added to Nandhi Wallet!')),
                );
              }
            },
            child: const Text('Add Money'),
          ),
        ],
      ),
    );
    amtCtrl.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final repo = context.watch<NandhiRepository>();
    return Scaffold(
      appBar: AppBar(title: const Text('Wallet, Rewards & Coupons')),
      body: ListView(
        padding: const EdgeInsets.fromLTRB(16, 12, 16, 28),
        children: [
          // Wallet Banner
          Container(
            padding: const EdgeInsets.all(16),
            decoration: BoxDecoration(
              gradient: const LinearGradient(colors: [NandhiColors.secondaryNavy, NandhiColors.primaryBlueDark]),
              borderRadius: BorderRadius.circular(18),
            ),
            child: Row(
              children: [
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      const Text('Nandhi Wallet Balance', style: TextStyle(color: Color(0xFFCBD5E1), fontSize: 12)),
                      const SizedBox(height: 4),
                      Text(
                        '₹${repo.wallet.balance.toStringAsFixed(0)}',
                        style: const TextStyle(color: Colors.white, fontSize: 28, fontWeight: FontWeight.w900),
                      ),
                    ],
                  ),
                ),
                ElevatedButton.icon(
                  onPressed: () => _showTopUpDialog(context, repo),
                  icon: const Icon(Icons.add_card, size: 17),
                  label: const Text('Add Money'),
                ),
              ],
            ),
          ),

          const SizedBox(height: 18),
          const Text('Scratch & Win Rewards', style: TextStyle(fontSize: 16, fontWeight: FontWeight.w800)),
          const SizedBox(height: 8),
          SizedBox(
            height: 122,
            child: ListView.separated(
              scrollDirection: Axis.horizontal,
              itemCount: repo.scratchCards.length,
              separatorBuilder: (_, __) => const SizedBox(width: 10),
              itemBuilder: (_, i) {
                final c = repo.scratchCards[i];
                return SizedBox(
                  width: 185,
                  child: Card(
                    elevation: 0,
                    color: c.isScratched ? NandhiColors.successGreenBg : NandhiColors.accentOrangeSoft,
                    shape: RoundedRectangleBorder(
                      borderRadius: BorderRadius.circular(14),
                      side: BorderSide(
                        color: c.isScratched ? NandhiColors.emeraldGreen : NandhiColors.accentOrange,
                      ),
                    ),
                    child: InkWell(
                      borderRadius: BorderRadius.circular(14),
                      onTap: c.isScratched ? null : () => repo.revealScratchCard(c.id),
                      child: Padding(
                        padding: const EdgeInsets.all(12),
                        child: Column(
                          mainAxisAlignment: MainAxisAlignment.center,
                          children: [
                            Icon(
                              c.isScratched ? Icons.celebration : Icons.card_giftcard,
                              color: c.isScratched ? NandhiColors.emeraldGreen : NandhiColors.accentOrange,
                              size: 28,
                            ),
                            const SizedBox(height: 6),
                            Text(
                              c.isScratched ? 'Won ₹${c.rewardAmount}!' : 'Tap to Scratch',
                              style: TextStyle(
                                fontWeight: FontWeight.w800,
                                color: c.isScratched ? NandhiColors.successGreenDark : NandhiColors.secondaryNavy,
                              ),
                            ),
                            Text(
                              c.title,
                              maxLines: 1,
                              overflow: TextOverflow.ellipsis,
                              style: const TextStyle(fontSize: 11, color: NandhiColors.textSecondary),
                            ),
                          ],
                        ),
                      ),
                    ),
                  ),
                );
              },
            ),
          ),

          const SizedBox(height: 18),
          const Text('Active Discount Coupons', style: TextStyle(fontSize: 16, fontWeight: FontWeight.w800)),
          const SizedBox(height: 8),
          ...repo.coupons.where((c) => c.isActive).map(
                (c) => Card(
                  elevation: 0,
                  margin: const EdgeInsets.only(bottom: 10),
                  shape: RoundedRectangleBorder(
                    borderRadius: BorderRadius.circular(14),
                    side: BorderSide(color: Theme.of(context).dividerColor),
                  ),
                  child: ListTile(
                    title: Text('${c.code} • ${c.title}', style: const TextStyle(fontWeight: FontWeight.w800)),
                    subtitle: Text('${c.description}\nMin spend ₹${c.minSpend} • Max ₹${c.maxDiscount}'),
                    isThreeLine: true,
                    trailing: OutlinedButton(
                      onPressed: () {
                        PlatformBridge.copyToClipboard(c.code);
                        ScaffoldMessenger.of(context).showSnackBar(
                          SnackBar(content: Text('Copied coupon ${c.code}')),
                        );
                      },
                      child: const Text('Copy'),
                    ),
                  ),
                ),
              ),

          if (repo.wallet.transactions.isNotEmpty) ...[
            const SizedBox(height: 16),
            const Text('Wallet Transactions', style: TextStyle(fontSize: 16, fontWeight: FontWeight.w800)),
            const SizedBox(height: 8),
            ...repo.wallet.transactions.map(
              (tx) => ListTile(
                contentPadding: EdgeInsets.zero,
                leading: CircleAvatar(
                  backgroundColor: tx.type == 'CREDIT' ? NandhiColors.successGreenBg : NandhiColors.errorRedBg,
                  child: Icon(
                    tx.type == 'CREDIT' ? Icons.arrow_downward : Icons.arrow_upward,
                    size: 17,
                    color: tx.type == 'CREDIT' ? NandhiColors.emeraldGreen : NandhiColors.errorRed,
                  ),
                ),
                title: Text(tx.description, style: const TextStyle(fontWeight: FontWeight.w700, fontSize: 13.5)),
                trailing: Text(
                  '${tx.type == 'CREDIT' ? '+' : '-'}₹${tx.amount.toStringAsFixed(0)}',
                  style: TextStyle(
                    fontWeight: FontWeight.w800,
                    color: tx.type == 'CREDIT' ? NandhiColors.emeraldGreen : NandhiColors.errorRed,
                  ),
                ),
              ),
            ),
          ],
        ],
      ),
    );
  }
}

// Interactive vehicle diagnostics checkup screen

class AiDiagnosticsScreen extends StatefulWidget {
  const AiDiagnosticsScreen({super.key});

  @override
  State<AiDiagnosticsScreen> createState() => _AiDiagnosticsScreenState();
}

class _AiDiagnosticsScreenState extends State<AiDiagnosticsScreen> {
  final _ctrl = TextEditingController();

  @override
  void dispose() {
    _ctrl.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final appVm = context.watch<AppViewModel>();
    final repo = context.watch<NandhiRepository>();
    final activeVehicle = repo.vehicles.where((v) => v.isDefault).firstOrNull;

    return Scaffold(
      appBar: AppBar(
        title: const Text('AI Vehicle Diagnostics'),
        actions: [
          IconButton(
            tooltip: 'Reset Scan',
            onPressed: appVm.resetDiagnostics,
            icon: const Icon(Icons.refresh),
          ),
        ],
      ),
      body: Column(
        children: [
          SingleChildScrollView(
            scrollDirection: Axis.horizontal,
            padding: const EdgeInsets.fromLTRB(16, 8, 16, 4),
            child: Row(
              children: ['AC not cooling', 'Brake squeal', 'Steering pulls left', 'Weak battery start']
                  .map(
                    (s) => Padding(
                      padding: const EdgeInsets.only(right: 8),
                      child: ActionChip(
                        label: Text(s, style: const TextStyle(fontSize: 12)),
                        onPressed: () => appVm.sendDiagnosticQuery(s, activeVehicle),
                      ),
                    ),
                  )
                  .toList(),
            ),
          ),
          Expanded(
            child: ListView.builder(
              padding: const EdgeInsets.all(16),
              itemCount: appVm.diagnosticMessages.length,
              itemBuilder: (_, i) {
                final m = appVm.diagnosticMessages[i];
                return Align(
                  alignment: m.isUser ? Alignment.centerRight : Alignment.centerLeft,
                  child: Container(
                    margin: const EdgeInsets.only(bottom: 10),
                    padding: const EdgeInsets.all(12),
                    constraints: const BoxConstraints(maxWidth: 320),
                    decoration: BoxDecoration(
                      color: m.isUser
                          ? NandhiColors.primaryBlue
                          : Theme.of(context).colorScheme.surfaceContainerHighest,
                      borderRadius: BorderRadius.circular(14),
                    ),
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                          m.text,
                          style: TextStyle(color: m.isUser ? Colors.white : null, fontSize: 13.5),
                        ),
                        if (m.report != null) ...[
                          const Divider(height: 16),
                          Text('Probable Cause: ${m.report!.possibleCause}',
                              style: const TextStyle(fontSize: 12.5, fontWeight: FontWeight.w600)),
                          const SizedBox(height: 4),
                          Text(
                            'Estimated Cost: ₹${m.report!.estimatedCostMin} - ₹${m.report!.estimatedCostMax}',
                            style: const TextStyle(
                                fontWeight: FontWeight.w800, color: NandhiColors.primaryBlue, fontSize: 13),
                          ),
                          const SizedBox(height: 4),
                          Text('Safety Tip: ${m.report!.safetyTip}', style: const TextStyle(fontSize: 12)),
                          const SizedBox(height: 8),
                          SizedBox(
                            width: double.infinity,
                            child: ElevatedButton(
                              onPressed: () {
                                appVm.setCustomerTab(1, categoryFilter: m.report!.recommendedCategoryId);
                                Navigator.pop(context);
                              },
                              child: Text('Book ${m.report!.recommendedCategoryName}'),
                            ),
                          ),
                        ],
                      ],
                    ),
                  ),
                );
              },
            ),
          ),
          if (appVm.isDiagnosticLoading) const LinearProgressIndicator(),
          SafeArea(
            top: false,
            child: Padding(
              padding: const EdgeInsets.fromLTRB(12, 8, 12, 10),
              child: Row(
                children: [
                  Expanded(
                    child: TextField(
                      controller: _ctrl,
                      decoration: const InputDecoration(hintText: 'Describe noise, warning light, or symptom...'),
                    ),
                  ),
                  const SizedBox(width: 8),
                  IconButton.filled(
                    onPressed: () {
                      final txt = _ctrl.text;
                      _ctrl.clear();
                      appVm.sendDiagnosticQuery(txt, activeVehicle);
                    },
                    icon: const Icon(Icons.send),
                  ),
                ],
              ),
            ),
          ),
        ],
      ),
    );
  }
}

// Customer profile screen

class CustomerProfileScreen extends StatelessWidget {
  const CustomerProfileScreen({super.key});

  Future<void> _showEditProfileDialog(BuildContext context, NandhiRepository repo, User? u) async {
    final nameCtrl = TextEditingController(text: u?.name ?? '');
    final emailCtrl = TextEditingController(text: u?.email ?? '');
    final phoneCtrl = TextEditingController(text: u?.phone ?? '');
    await showDialog(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('Edit Customer Profile'),
        content: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            TextField(controller: nameCtrl, decoration: const InputDecoration(labelText: 'Full Name')),
            const SizedBox(height: 8),
            TextField(controller: emailCtrl, decoration: const InputDecoration(labelText: 'Email')),
            const SizedBox(height: 8),
            TextField(controller: phoneCtrl, decoration: const InputDecoration(labelText: 'Phone')),
          ],
        ),
        actions: [
          TextButton(onPressed: () => Navigator.pop(ctx), child: const Text('Cancel')),
          ElevatedButton(
            onPressed: () {
              repo.updateCustomerProfile(
                name: nameCtrl.text.trim(),
                email: emailCtrl.text.trim(),
                phone: phoneCtrl.text.trim(),
              );
              Navigator.pop(ctx);
            },
            child: const Text('Save'),
          ),
        ],
      ),
    );
    nameCtrl.dispose();
    emailCtrl.dispose();
    phoneCtrl.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final repo = context.watch<NandhiRepository>();
    final authVm = context.watch<AuthViewModel>();
    final appVm = context.watch<AppViewModel>();
    final shopVm = context.watch<ShopViewModel>();
    final u = authVm.currentUser;
    final isDark = Theme.of(context).brightness == Brightness.dark;

    return ListView(
      padding: const EdgeInsets.fromLTRB(16, 12, 16, 28),
      children: [
        Card(
          elevation: 0,
          shape: RoundedRectangleBorder(
            borderRadius: BorderRadius.circular(18),
            side: BorderSide(color: Theme.of(context).dividerColor),
          ),
          child: Padding(
            padding: const EdgeInsets.all(16),
            child: Row(
              children: [
                CircleAvatar(
                  radius: 28,
                  backgroundColor: NandhiColors.primaryBlue,
                  child: Text(
                    (u?.name.isNotEmpty == true ? u!.name[0] : 'N').toUpperCase(),
                    style: const TextStyle(color: Colors.white, fontSize: 22, fontWeight: FontWeight.w800),
                  ),
                ),
                const SizedBox(width: 14),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(u?.name ?? 'Driver', style: const TextStyle(fontSize: 17, fontWeight: FontWeight.w800)),
                      if ((u?.email ?? '').isNotEmpty)
                        Text(u!.email, style: const TextStyle(fontSize: 12.5)),
                      Text(
                        (u?.phone ?? '').trim().isNotEmpty ? u!.phone : 'No phone number added',
                        style: TextStyle(fontSize: 12, color: Theme.of(context).colorScheme.onSurfaceVariant),
                      ),
                    ],
                  ),
                ),
                IconButton(
                  tooltip: 'Edit Profile',
                  onPressed: () => _showEditProfileDialog(context, repo, u),
                  icon: const Icon(Icons.edit_outlined),
                ),
              ],
            ),
          ),
        ),
        const SizedBox(height: 12),

        Card(
          elevation: 0,
          shape: RoundedRectangleBorder(
            borderRadius: BorderRadius.circular(16),
            side: BorderSide(color: Theme.of(context).dividerColor),
          ),
          child: Column(
            children: [
              ListTile(
                leading: const Icon(Icons.event_note_outlined, color: NandhiColors.primaryBlue),
                title: const Text('My Service Bookings', style: TextStyle(fontWeight: FontWeight.w700)),
                subtitle: Text('${repo.bookings.length} total service bookings'),
                trailing: const Icon(Icons.chevron_right),
                onTap: () => Navigator.of(context).push(
                  MaterialPageRoute(builder: (_) => const CustomerBookingsListScreen()),
                ),
              ),
              const Divider(height: 1),
              ListTile(
                leading: const Icon(Icons.shopping_bag_outlined, color: NandhiColors.accentOrange),
                title: const Text('My Shop Orders', style: TextStyle(fontWeight: FontWeight.w700)),
                subtitle: Text('${repo.shopOrders.length} orders placed'),
                trailing: const Icon(Icons.chevron_right),
                onTap: () => Navigator.of(context).push(
                  MaterialPageRoute(builder: (_) => const ShopOrdersScreen()),
                ),
              ),
              const Divider(height: 1),
              ListTile(
                leading: const Icon(Icons.favorite_outline, color: NandhiColors.nandhiRed),
                title: const Text('Saved Shop Wishlist', style: TextStyle(fontWeight: FontWeight.w700)),
                subtitle: Text('${shopVm.wishlistProducts.length} saved automotive parts'),
                trailing: const Icon(Icons.chevron_right),
                onTap: () => Navigator.of(context).push(
                  MaterialPageRoute(
                    builder: (_) => const ShopCatalogScreen(
                      initialTitle: 'Saved Wishlist',
                      wishlistOnly: true,
                    ),
                  ),
                ),
              ),
              const Divider(height: 1),
              ListTile(
                leading: const Icon(Icons.account_balance_wallet_outlined, color: NandhiColors.emeraldGreen),
                title: const Text('Nandhi Wallet & Scratch Cards', style: TextStyle(fontWeight: FontWeight.w700)),
                subtitle: Text('Balance ₹${repo.wallet.balance.toStringAsFixed(0)}'),
                trailing: const Icon(Icons.chevron_right),
                onTap: () => Navigator.of(context).push(
                  MaterialPageRoute(builder: (_) => const CustomerOffersWalletScreen()),
                ),
              ),
            ],
          ),
        ),

        const SizedBox(height: 12),
        Card(
          elevation: 0,
          shape: RoundedRectangleBorder(
            borderRadius: BorderRadius.circular(16),
            side: BorderSide(color: Theme.of(context).dividerColor),
          ),
          child: Column(
            children: [
              SwitchListTile(
                secondary: Icon(isDark ? Icons.dark_mode : Icons.light_mode),
                title: const Text('Dark Appearance', style: TextStyle(fontWeight: FontWeight.w700)),
                value: appVm.isDarkMode,
                onChanged: (_) => appVm.toggleDarkMode(),
              ),
              const Divider(height: 1),
              ListTile(
                leading: const Icon(Icons.notifications_active_outlined, color: NandhiColors.nandhiRed),
                title: const Text('Push Alerts & Live Tracking', style: TextStyle(fontWeight: FontWeight.w700)),
                subtitle: const Text('Latest updates, booking alerts & live tracker widget'),
                trailing: const Icon(Icons.chevron_right),
                onTap: () {
                  final active = repo.bookings.where((b) => b.status.isOngoing).firstOrNull;
                  showPushNotificationSettingsDialog(context, activeBooking: active);
                },
              ),
              const Divider(height: 1),
              ListTile(
                leading: const Icon(Icons.support_agent),
                title: const Text('24x7 Helpline (77080 44044)', style: TextStyle(fontWeight: FontWeight.w700)),
                onTap: () => PlatformBridge.dialPhone('7708044044'),
              ),
              const Divider(height: 1),
              ListTile(
                leading: const Icon(Icons.language),
                title: const Text('Visit nandhiapp.co.in', style: TextStyle(fontWeight: FontWeight.w700)),
                onTap: () => PlatformBridge.openUrl('https://www.nandhiapp.co.in'),
              ),
              const Divider(height: 1),
              ListTile(
                leading: const Icon(Icons.verified_user_outlined, color: NandhiColors.emeraldGreen),
                title: const Text('Privacy Policy & Data Safety', style: TextStyle(fontWeight: FontWeight.w700)),
                subtitle: const Text('Google Play & Apple App Store privacy terms'),
                trailing: const Icon(Icons.open_in_new, size: 18),
                onTap: () => PlatformBridge.openUrl('https://www.nandhiapp.co.in/privacy'),
              ),
              const Divider(height: 1),
              ListTile(
                leading: const Icon(Icons.delete_outline),
                title: const Text('Account & Data Deletion Info', style: TextStyle(fontWeight: FontWeight.w700)),
                subtitle: const Text('How to delete your account and data'),
                trailing: const Icon(Icons.open_in_new, size: 18),
                onTap: () => PlatformBridge.openUrl('https://www.nandhiapp.co.in/delete-account'),
              ),
            ],
          ),
        ),

        const SizedBox(height: 14),
        OutlinedButton.icon(
          onPressed: () => showChangePasswordDialog(
            context,
            onSubmit: (currentPw, newPw) => authVm.changePasswordAsync(
              currentPassword: currentPw,
              newPassword: newPw,
            ),
          ),
          icon: const Icon(Icons.lock_reset_rounded),
          label: const Text('Change Login Password'),
        ),
        const SizedBox(height: 8),
        OutlinedButton.icon(
          onPressed: () => authVm.signOut(),
          style: OutlinedButton.styleFrom(foregroundColor: NandhiColors.errorRed),
          icon: const Icon(Icons.logout),
          label: const Text('Sign Out'),
        ),
        const SizedBox(height: 8),
        TextButton.icon(
          onPressed: () async {
            final confirmed = await showDialog<bool>(
              context: context,
              builder: (ctx) => AlertDialog(
                title: const Text('Delete NandhiApp Account?', style: TextStyle(fontWeight: FontWeight.w800)),
                content: const Text(
                  'This permanently deletes your NandhiApp account and personal data (profile, garage, reminders, wallet and saved addresses). Past service and order records are kept without your personal details for tax and warranty purposes. This cannot be undone.',
                ),
                actions: [
                  TextButton(onPressed: () => Navigator.pop(ctx, false), child: const Text('Cancel')),
                  ElevatedButton(
                    style: ElevatedButton.styleFrom(
                      backgroundColor: NandhiColors.errorRed,
                      foregroundColor: Colors.white,
                    ),
                    onPressed: () => Navigator.pop(ctx, true),
                    child: const Text('Delete My Account'),
                  ),
                ],
              ),
            );
            if (confirmed == true) {
              await PushNotificationService.instance.clearLiveTracking();
              final deleteError = await authVm.deleteAccountAsync();
              if (deleteError != null && context.mounted) {
                ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(deleteError)));
              }
            }
          },
          style: TextButton.styleFrom(foregroundColor: NandhiColors.errorRed),
          icon: const Icon(Icons.delete_forever_outlined, size: 18),
          label: const Text('Delete My Account'),
        ),
        const SizedBox(height: 18),
        Center(
          child: NandhiLogoBadge(
            isDarkBackground: isDark,
            compact: false,
            showTagline: true,
          ),
        ),
      ],
    );
  }
}
