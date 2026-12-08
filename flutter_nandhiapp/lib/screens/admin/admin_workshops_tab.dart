import 'package:flutter/material.dart';
import 'package:provider/provider.dart';
import '../../models/models.dart';
import '../../repository/nandhi_repository.dart';
import '../../theme/nandhi_theme.dart';
import '../../widgets/brand_widgets.dart';

class AdminWorkshopsTab extends StatefulWidget {
  const AdminWorkshopsTab({super.key});

  @override
  State<AdminWorkshopsTab> createState() => _AdminWorkshopsTabState();
}

class _AdminWorkshopsTabState extends State<AdminWorkshopsTab> {
  final _searchCtrl = TextEditingController();
  String _filter = 'all'; // all | active | inactive

  @override
  void dispose() {
    _searchCtrl.dispose();
    super.dispose();
  }

  Future<void> _showUpsertWorkshopDialog(NandhiRepository repo, {Workshop? existing}) async {
    final nameCtrl = TextEditingController(text: existing?.name ?? '');
    final ownerCtrl = TextEditingController(text: existing?.ownerName ?? '');
    final phoneCtrl = TextEditingController(text: existing?.phone ?? '+91');
    final emailCtrl = TextEditingController(text: existing?.email ?? '');
    final localityCtrl = TextEditingController(text: existing?.locality ?? '');
    final cityCtrl = TextEditingController(text: existing?.city ?? 'Coimbatore');
    final pinCtrl = TextEditingController(text: existing?.pincode ?? '641004');
    final gstCtrl = TextEditingController(text: existing?.gstNumber ?? '');
    final upiCtrl = TextEditingController(text: existing?.upiId ?? 'workshop@okhdfcbank');
    var verified = existing?.isVerified ?? true;
    var doorstep = existing?.isDoorstepAvailable ?? true;
    var proEnabled = existing?.isProEnabled ?? false;
    var shopEnabled = existing?.isShopEnabled ?? false;

    await showDialog(
      context: context,
      builder: (ctx) => StatefulBuilder(
        builder: (ctx, setState) => AlertDialog(
          title: Text(existing == null ? 'Onboard New Workshop' : 'Edit Workshop'),
          content: SingleChildScrollView(
            child: Column(
              mainAxisSize: MainAxisSize.min,
              children: [
                TextField(controller: nameCtrl, decoration: const InputDecoration(labelText: 'Workshop Name *')),
                const SizedBox(height: 8),
                TextField(controller: ownerCtrl, decoration: const InputDecoration(labelText: 'Owner Name *')),
                const SizedBox(height: 8),
                TextField(controller: phoneCtrl, decoration: const InputDecoration(labelText: 'Phone *')),
                const SizedBox(height: 8),
                TextField(controller: emailCtrl, decoration: const InputDecoration(labelText: 'Email')),
                const SizedBox(height: 8),
                Row(
                  children: [
                    Expanded(child: TextField(controller: localityCtrl, decoration: const InputDecoration(labelText: 'Locality'))),
                    const SizedBox(width: 8),
                    Expanded(child: TextField(controller: cityCtrl, decoration: const InputDecoration(labelText: 'City *'))),
                  ],
                ),
                const SizedBox(height: 8),
                Row(
                  children: [
                    Expanded(child: TextField(controller: pinCtrl, decoration: const InputDecoration(labelText: 'Pincode'))),
                    const SizedBox(width: 8),
                    Expanded(child: TextField(controller: gstCtrl, decoration: const InputDecoration(labelText: 'GSTIN'))),
                  ],
                ),
                const SizedBox(height: 8),
                TextField(controller: upiCtrl, decoration: const InputDecoration(labelText: 'Payout UPI ID')),
                CheckboxListTile(
                  contentPadding: EdgeInsets.zero,
                  value: verified,
                  onChanged: (v) => setState(() => verified = v ?? true),
                  title: const Text('Verified Nandhi Partner', style: TextStyle(fontSize: 13)),
                ),
                CheckboxListTile(
                  contentPadding: EdgeInsets.zero,
                  value: doorstep,
                  onChanged: (v) => setState(() => doorstep = v ?? true),
                  title: const Text('Doorstep Pickup & Drop', style: TextStyle(fontSize: 13)),
                ),
                SwitchListTile(
                  contentPadding: EdgeInsets.zero,
                  value: proEnabled,
                  onChanged: (v) => setState(() {
                    proEnabled = v;
                    if (!v) shopEnabled = false;
                  }),
                  title: const Text('PRO Version Access (CRM / ERP / HRMS)', style: TextStyle(fontSize: 13, fontWeight: FontWeight.w700)),
                  subtitle: const Text('Unlocks CRM Pro, ERP Floor, HRMS & My Shop eligibility', style: TextStyle(fontSize: 11)),
                ),
                SwitchListTile(
                  contentPadding: EdgeInsets.zero,
                  value: shopEnabled,
                  onChanged: (v) => setState(() {
                    shopEnabled = v;
                    if (v) proEnabled = true;
                  }),
                  title: const Text('Authorize My Shop Feature', style: TextStyle(fontSize: 13, fontWeight: FontWeight.w700)),
                  subtitle: const Text('Enable PRO + let workshop sell products inside CRM/ERP PRO → My Shop', style: TextStyle(fontSize: 11)),
                ),
              ],
            ),
          ),
          actions: [
            TextButton(onPressed: () => Navigator.pop(ctx), child: const Text('Cancel')),
            ElevatedButton(
              onPressed: () {
                if (nameCtrl.text.trim().isEmpty || ownerCtrl.text.trim().isEmpty) return;
                final ws = (existing ??
                        Workshop(
                          id: 'ws_${DateTime.now().millisecondsSinceEpoch}',
                          name: '',
                          ownerName: '',
                          phone: '',
                          locality: '',
                          city: '',
                          address: '',
                          latitude: 11.0168,
                          longitude: 76.9558,
                          distanceKm: 1.5,
                          rating: 4.8,
                          reviewCount: 0,
                          startingPrice: 499,
                          openingHours: '09:00 AM - 08:00 PM',
                          about: 'Verified automotive workshop partner.',
                          categories: const ['cat_service', 'cat_wash'],
                          services: const [],
                        ))
                    .copyWith(
                  name: nameCtrl.text.trim(),
                  ownerName: ownerCtrl.text.trim(),
                  phone: phoneCtrl.text.trim(),
                  email: emailCtrl.text.trim(),
                  locality: localityCtrl.text.trim(),
                  city: cityCtrl.text.trim(),
                  pincode: pinCtrl.text.trim(),
                  gstNumber: gstCtrl.text.trim(),
                  upiId: upiCtrl.text.trim(),
                  isVerified: verified,
                  isDoorstepAvailable: doorstep,
                  isProEnabled: proEnabled,
                  isShopEnabled: shopEnabled,
                );
                repo.adminUpsertWorkshop(ws);
                Navigator.pop(ctx);
              },
              child: const Text('Save Workshop'),
            ),
          ],
        ),
      ),
    );
    nameCtrl.dispose();
    ownerCtrl.dispose();
    phoneCtrl.dispose();
    emailCtrl.dispose();
    localityCtrl.dispose();
    cityCtrl.dispose();
    pinCtrl.dispose();
    gstCtrl.dispose();
    upiCtrl.dispose();
  }

  void _showDossierSheet(NandhiRepository repo, Workshop ws) {
    bool revealBank = false;
    showModalBottomSheet(
      context: context,
      isScrollControlled: true,
      showDragHandle: true,
      builder: (ctx) => StatefulBuilder(
        builder: (ctx, setState) {
          final current = repo.workshops.where((w) => w.id == ws.id).firstOrNull ?? ws;
          return Padding(
            padding: const EdgeInsets.fromLTRB(16, 0, 16, 24),
            child: SingleChildScrollView(
              child: Column(
                mainAxisSize: MainAxisSize.min,
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Row(
                    children: [
                      WorkshopLogoBadge(workshop: current, size: 50, radius: 12),
                      const SizedBox(width: 12),
                      Expanded(
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            Text(current.name, style: const TextStyle(fontSize: 17, fontWeight: FontWeight.w800)),
                            Text('${current.ownerName} • ${current.phone}'),
                          ],
                        ),
                      ),
                    ],
                  ),
                  const Divider(height: 18),
                  Text('GSTIN: ${current.gstNumber.isNotEmpty ? current.gstNumber : 'Not provided'}'),
                  Text('UPI VPA: ${current.resolvedUpiId}'),
                  Row(
                    children: [
                      Expanded(
                        child: Text(
                          'Bank Account: ${revealBank ? (current.bankingDetails?.accountNumber ?? '50200018849103') : (current.bankingDetails?.maskedAccountNumber ?? 'XXXX XXXX 9103')}',
                          style: const TextStyle(fontWeight: FontWeight.w700),
                        ),
                      ),
                      TextButton(
                        onPressed: () => setState(() => revealBank = !revealBank),
                        child: Text(revealBank ? 'Hide' : 'Reveal'),
                      ),
                    ],
                  ),
                  const Divider(height: 18),
                  Container(
                    padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 8),
                    decoration: BoxDecoration(
                      color: current.isProEnabled
                          ? const Color(0xFFEEF2FF)
                          : Theme.of(context).colorScheme.surfaceContainerHighest,
                      borderRadius: BorderRadius.circular(12),
                      border: Border.all(
                        color: current.isProEnabled ? NandhiColors.primaryBlue : Theme.of(context).dividerColor,
                      ),
                    ),
                    child: Row(
                      children: [
                        Icon(
                          current.isProEnabled ? Icons.workspace_premium : Icons.lock_outline,
                          color: current.isProEnabled ? NandhiColors.primaryBlue : NandhiColors.accentOrange,
                        ),
                        const SizedBox(width: 10),
                        Expanded(
                          child: Column(
                            crossAxisAlignment: CrossAxisAlignment.start,
                            children: [
                              const Text('PRO Version Access (CRM/ERP/HRMS)', style: TextStyle(fontWeight: FontWeight.w800, fontSize: 13)),
                              Text(
                                current.isProEnabled
                                    ? 'Enabled — Workshop has CRM Pro, ERP, HRMS & My Shop eligibility'
                                    : 'Disabled — Standard tier only (CRM/ERP/My Shop locked)',
                                style: const TextStyle(fontSize: 11),
                              ),
                            ],
                          ),
                        ),
                        Switch(
                          value: current.isProEnabled,
                          onChanged: (v) {
                            repo.adminToggleWorkshopProEnabled(current.id, enabled: v);
                            setState(() {});
                          },
                        ),
                      ],
                    ),
                  ),
                  const SizedBox(height: 8),
                  Container(
                    padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 8),
                    decoration: BoxDecoration(
                      color: current.isShopEnabled
                          ? const Color(0xFFECFDF5)
                          : Theme.of(context).colorScheme.surfaceContainerHighest,
                      borderRadius: BorderRadius.circular(12),
                      border: Border.all(
                        color: current.isShopEnabled ? NandhiColors.emeraldGreen : Theme.of(context).dividerColor,
                      ),
                    ),
                    child: Row(
                      children: [
                        Icon(
                          current.isShopEnabled ? Icons.storefront : Icons.lock_outline,
                          color: current.isShopEnabled ? NandhiColors.emeraldGreen : NandhiColors.accentOrange,
                        ),
                        const SizedBox(width: 10),
                        Expanded(
                          child: Column(
                            crossAxisAlignment: CrossAxisAlignment.start,
                            children: [
                              const Text('Authorize My Shop Feature', style: TextStyle(fontWeight: FontWeight.w800, fontSize: 13)),
                              Text(
                                current.isShopEnabled
                                    ? 'Authorized — Partner products are visible in Customer Shop'
                                    : 'Locked — Enable to let this PRO workshop sell in Customer Shop',
                                style: const TextStyle(fontSize: 11),
                              ),
                            ],
                          ),
                        ),
                        Switch(
                          value: current.isShopEnabled,
                          onChanged: (v) {
                            repo.adminToggleWorkshopShopEnabled(current.id, enabled: v);
                            setState(() {});
                          },
                        ),
                      ],
                    ),
                  ),
                  const Divider(height: 18),
                  Text('Listed Services (${current.services.where((s) => !s.isDeleted).length})',
                      style: const TextStyle(fontWeight: FontWeight.w800)),
                  const SizedBox(height: 6),
                  ...current.services.where((s) => !s.isDeleted).map(
                        (s) => ListTile(
                          dense: true,
                          contentPadding: EdgeInsets.zero,
                          title: Text(s.name, style: const TextStyle(fontWeight: FontWeight.w700)),
                          subtitle: Text('₹${s.effectivePrice} • ${s.approvalStatus.display}'),
                          trailing: Row(
                            mainAxisSize: MainAxisSize.min,
                            children: [
                              Switch(
                                value: s.isAvailable,
                                onChanged: (_) {
                                  repo.toggleWorkshopServiceAvailability(current.id, s.id);
                                  setState(() {});
                                },
                              ),
                              IconButton(
                                icon: const Icon(Icons.delete_outline, color: NandhiColors.errorRed, size: 18),
                                onPressed: () {
                                  repo.deleteWorkshopService(current.id, s.id);
                                  setState(() {});
                                },
                              ),
                            ],
                          ),
                        ),
                      ),
                ],
              ),
            ),
          );
        },
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final repo = context.watch<NandhiRepository>();
    final q = _searchCtrl.text.trim().toLowerCase();
    final filtered = repo.workshops.where((w) {
      if (_filter == 'active' && !w.isActive) return false;
      if (_filter == 'inactive' && w.isActive) return false;
      if (q.isNotEmpty) {
        return w.name.toLowerCase().contains(q) ||
            w.city.toLowerCase().contains(q) ||
            w.ownerName.toLowerCase().contains(q);
      }
      return true;
    }).toList();

    return Column(
      children: [
        Padding(
          padding: const EdgeInsets.fromLTRB(16, 8, 16, 6),
          child: Row(
            children: [
              Expanded(
                child: TextField(
                  controller: _searchCtrl,
                  onChanged: (_) => setState(() {}),
                  decoration: const InputDecoration(hintText: 'Search workshops...', prefixIcon: Icon(Icons.search)),
                ),
              ),
              const SizedBox(width: 8),
              ElevatedButton.icon(
                onPressed: () => _showUpsertWorkshopDialog(repo),
                icon: const Icon(Icons.add, size: 17),
                label: const Text('Add'),
              ),
            ],
          ),
        ),
        Padding(
          padding: const EdgeInsets.symmetric(horizontal: 16),
          child: Row(
            children: [
              ChoiceChip(label: const Text('All'), selected: _filter == 'all', onSelected: (_) => setState(() => _filter = 'all')),
              const SizedBox(width: 6),
              ChoiceChip(label: const Text('Active'), selected: _filter == 'active', onSelected: (_) => setState(() => _filter = 'active')),
              const SizedBox(width: 6),
              ChoiceChip(label: const Text('Inactive'), selected: _filter == 'inactive', onSelected: (_) => setState(() => _filter = 'inactive')),
            ],
          ),
        ),
        Expanded(
          child: ListView.builder(
            padding: const EdgeInsets.fromLTRB(16, 6, 16, 28),
            itemCount: filtered.length,
            itemBuilder: (_, i) {
              final ws = filtered[i];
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
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Row(
                        children: [
                          WorkshopLogoBadge(workshop: ws, size: 44, radius: 10),
                          const SizedBox(width: 10),
                          Expanded(
                            child: Column(
                              crossAxisAlignment: CrossAxisAlignment.start,
                              children: [
                                Text(ws.name, style: const TextStyle(fontWeight: FontWeight.w800)),
                                Text('${ws.locality}, ${ws.city} • Unsettled ₹${ws.unsettledEarnings}',
                                    style: const TextStyle(fontSize: 12)),
                              ],
                            ),
                          ),
                          StatusBadge(
                            text: ws.isActive ? 'Active' : 'Inactive',
                            color: ws.isActive ? NandhiColors.emeraldGreen : NandhiColors.errorRed,
                          ),
                        ],
                      ),
                      const SizedBox(height: 8),
                      Container(
                        padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 4),
                        decoration: BoxDecoration(
                          color: ws.isProEnabled
                              ? const Color(0xFFEEF2FF)
                              : Theme.of(context).colorScheme.surfaceContainerHighest.withOpacity(0.55),
                          borderRadius: BorderRadius.circular(10),
                          border: Border.all(
                            color: ws.isProEnabled ? NandhiColors.primaryBlue.withOpacity(0.55) : Theme.of(context).dividerColor,
                          ),
                        ),
                        child: Row(
                          children: [
                            Icon(
                              ws.isProEnabled ? Icons.workspace_premium : Icons.lock_outline,
                              size: 17,
                              color: ws.isProEnabled ? NandhiColors.primaryBlue : NandhiColors.textSecondary,
                            ),
                            const SizedBox(width: 8),
                            Expanded(
                              child: Text(
                                ws.isProEnabled ? 'PRO Version Plan: Enabled' : 'PRO Version Plan: Locked',
                                style: TextStyle(
                                  fontSize: 12,
                                  fontWeight: FontWeight.w700,
                                  color: ws.isProEnabled ? NandhiColors.primaryBlue : null,
                                ),
                              ),
                            ),
                            Switch.adaptive(
                              value: ws.isProEnabled,
                              onChanged: (v) => repo.adminToggleWorkshopProEnabled(ws.id, enabled: v),
                            ),
                          ],
                        ),
                      ),
                      const SizedBox(height: 6),
                      Container(
                        padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 4),
                        decoration: BoxDecoration(
                          color: ws.isShopEnabled
                              ? const Color(0xFFFFFBEB)
                              : Theme.of(context).colorScheme.surfaceContainerHighest.withOpacity(0.55),
                          borderRadius: BorderRadius.circular(10),
                          border: Border.all(
                            color: ws.isShopEnabled ? const Color(0xFFD97706).withOpacity(0.6) : Theme.of(context).dividerColor,
                          ),
                        ),
                        child: Row(
                          children: [
                            Icon(
                              ws.isShopEnabled ? Icons.storefront : Icons.lock_outline,
                              size: 17,
                              color: ws.isShopEnabled ? const Color(0xFFD97706) : NandhiColors.textSecondary,
                            ),
                            const SizedBox(width: 8),
                            Expanded(
                              child: Text(
                                ws.isShopEnabled ? 'My Shop (PRO): Authorized' : 'My Shop (PRO): Locked',
                                style: TextStyle(
                                  fontSize: 12,
                                  fontWeight: FontWeight.w700,
                                  color: ws.isShopEnabled ? const Color(0xFFB45309) : null,
                                ),
                              ),
                            ),
                            Switch.adaptive(
                              value: ws.isShopEnabled,
                              onChanged: (v) => repo.adminToggleWorkshopShopEnabled(ws.id, enabled: v),
                            ),
                          ],
                        ),
                      ),
                      const SizedBox(height: 8),
                      Wrap(
                        spacing: 6,
                        children: [
                          OutlinedButton(
                            onPressed: () => _showDossierSheet(repo, ws),
                            child: const Text('Dossier & Services'),
                          ),
                          OutlinedButton(
                            onPressed: () => _showUpsertWorkshopDialog(repo, existing: ws),
                            child: const Text('Edit'),
                          ),
                          OutlinedButton(
                            onPressed: () => repo.adminToggleWorkshopActive(ws.id),
                            child: Text(ws.isActive ? 'Deactivate' : 'Activate'),
                          ),
                          IconButton(
                            tooltip: 'Delete Workshop',
                            onPressed: () {
                              final msg = repo.adminDeleteWorkshop(ws.id);
                              ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(msg)));
                            },
                            icon: const Icon(Icons.delete_outline, color: NandhiColors.errorRed),
                          ),
                        ],
                      ),
                    ],
                  ),
                ),
              );
            },
          ),
        ),
      ],
    );
  }
}
