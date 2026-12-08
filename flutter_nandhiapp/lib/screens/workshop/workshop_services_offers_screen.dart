import 'package:flutter/material.dart';
import 'package:provider/provider.dart';
import '../../models/models.dart';
import '../../repository/nandhi_repository.dart';
import '../../theme/nandhi_theme.dart';
import '../../widgets/brand_widgets.dart';

class WorkshopServicesOffersScreen extends StatefulWidget {
  final String workshopId;

  const WorkshopServicesOffersScreen({super.key, required this.workshopId});

  @override
  State<WorkshopServicesOffersScreen> createState() => _WorkshopServicesOffersScreenState();
}

class _WorkshopServicesOffersScreenState extends State<WorkshopServicesOffersScreen> {
  int _subTab = 0; // 0=Services, 1=Offers

  Future<void> _showServiceDialog(NandhiRepository repo, {WorkshopService? existing}) async {
    final nameCtrl = TextEditingController(text: existing?.name ?? '');
    final descCtrl = TextEditingController(text: existing?.description ?? '');
    final stdCtrl = TextEditingController(text: (existing?.standardPrice ?? 1499).toString());
    final offCtrl = TextEditingController(text: existing?.offerPrice?.toString() ?? '');
    final durCtrl = TextEditingController(text: (existing?.durationMinutes ?? 60).toString());
    var catId = existing?.categoryId ?? (repo.categories.isNotEmpty ? repo.categories.first.id : 'cat_service');

    await showDialog(
      context: context,
      builder: (ctx) => StatefulBuilder(
        builder: (ctx, setState) => AlertDialog(
          title: Text(existing == null ? 'Request New Service' : 'Edit Service'),
          content: SingleChildScrollView(
            child: Column(
              mainAxisSize: MainAxisSize.min,
              children: [
                DropdownButtonFormField<String>(
                  value: repo.categories.any((c) => c.id == catId) ? catId : repo.categories.first.id,
                  decoration: const InputDecoration(labelText: 'Category'),
                  items: repo.categories.map((c) => DropdownMenuItem(value: c.id, child: Text(c.name))).toList(),
                  onChanged: (v) => setState(() => catId = v!),
                ),
                const SizedBox(height: 8),
                TextField(controller: nameCtrl, decoration: const InputDecoration(labelText: 'Service Name *')),
                const SizedBox(height: 8),
                TextField(controller: descCtrl, maxLines: 2, decoration: const InputDecoration(labelText: 'Description')),
                const SizedBox(height: 8),
                Row(
                  children: [
                    Expanded(
                      child: TextField(
                        controller: stdCtrl,
                        keyboardType: TextInputType.number,
                        decoration: const InputDecoration(labelText: 'Standard ₹ *'),
                      ),
                    ),
                    const SizedBox(width: 8),
                    Expanded(
                      child: TextField(
                        controller: offCtrl,
                        keyboardType: TextInputType.number,
                        decoration: const InputDecoration(labelText: 'Offer ₹ (Opt)'),
                      ),
                    ),
                  ],
                ),
                const SizedBox(height: 8),
                TextField(
                  controller: durCtrl,
                  keyboardType: TextInputType.number,
                  decoration: const InputDecoration(labelText: 'Duration (minutes)'),
                ),
              ],
            ),
          ),
          actions: [
            TextButton(onPressed: () => Navigator.pop(ctx), child: const Text('Cancel')),
            ElevatedButton(
              onPressed: () {
                if (nameCtrl.text.trim().isEmpty) return;
                final svc = WorkshopService(
                  id: existing?.id ?? 'svc_${DateTime.now().millisecondsSinceEpoch}',
                  categoryId: catId,
                  name: nameCtrl.text.trim(),
                  description: descCtrl.text.trim().isEmpty ? 'Comprehensive workshop service' : descCtrl.text.trim(),
                  durationMinutes: int.tryParse(durCtrl.text.trim()) ?? 60,
                  standardPrice: int.tryParse(stdCtrl.text.trim()) ?? 999,
                  offerPrice: int.tryParse(offCtrl.text.trim()),
                  isAvailable: existing?.isAvailable ?? true,
                );
                if (existing == null) {
                  repo.submitNewServiceRequest(widget.workshopId, svc);
                } else {
                  repo.updateWorkshopService(widget.workshopId, svc);
                }
                Navigator.pop(ctx);
              },
              child: Text(existing == null ? 'Submit to Admin' : 'Save Changes'),
            ),
          ],
        ),
      ),
    );
    nameCtrl.dispose();
    descCtrl.dispose();
    stdCtrl.dispose();
    offCtrl.dispose();
    durCtrl.dispose();
  }

  Future<void> _showOfferDialog(NandhiRepository repo, Workshop ws, {WorkshopOffer? existing}) async {
    final titleCtrl = TextEditingController(text: existing?.title ?? '');
    final descCtrl = TextEditingController(text: existing?.description ?? '');
    final svcNameCtrl = TextEditingController(
      text: existing?.applicableServiceName ?? (ws.services.isNotEmpty ? ws.services.first.name : 'Periodic Service'),
    );
    final origCtrl = TextEditingController(text: (existing?.originalPrice ?? 2499).toString());
    final offCtrl = TextEditingController(text: (existing?.offerPrice ?? 1799).toString());
    final validCtrl = TextEditingController(text: existing?.endDate ?? '31 Dec 2026');

    await showDialog(
      context: context,
      builder: (ctx) => AlertDialog(
        title: Text(existing == null ? 'Launch Promotional Offer' : 'Edit Offer (Requires Admin Approval)'),
        content: SingleChildScrollView(
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              TextField(controller: titleCtrl, decoration: const InputDecoration(labelText: 'Offer Title *')),
              const SizedBox(height: 8),
              TextField(controller: svcNameCtrl, decoration: const InputDecoration(labelText: 'Target Service Name *')),
              const SizedBox(height: 8),
              TextField(controller: descCtrl, maxLines: 2, decoration: const InputDecoration(labelText: 'Offer Highlights')),
              const SizedBox(height: 8),
              Row(
                children: [
                  Expanded(
                    child: TextField(
                      controller: origCtrl,
                      keyboardType: TextInputType.number,
                      decoration: const InputDecoration(labelText: 'Original ₹'),
                    ),
                  ),
                  const SizedBox(width: 8),
                  Expanded(
                    child: TextField(
                      controller: offCtrl,
                      keyboardType: TextInputType.number,
                      decoration: const InputDecoration(labelText: 'Offer ₹'),
                    ),
                  ),
                ],
              ),
              const SizedBox(height: 8),
              TextField(controller: validCtrl, decoration: const InputDecoration(labelText: 'Valid Until')),
            ],
          ),
        ),
        actions: [
          TextButton(onPressed: () => Navigator.pop(ctx), child: const Text('Cancel')),
          ElevatedButton(
            onPressed: () {
              final orig = int.tryParse(origCtrl.text.trim()) ?? 2000;
              final offerP = int.tryParse(offCtrl.text.trim()) ?? 1499;
              final discPct = orig > offerP ? (((orig - offerP) * 100) / orig).round() : 10;
              if (titleCtrl.text.trim().isEmpty) return;
              final offer = WorkshopOffer(
                id: existing?.id ?? 'off_${DateTime.now().millisecondsSinceEpoch}',
                workshopId: widget.workshopId,
                title: titleCtrl.text.trim(),
                description: descCtrl.text.trim(),
                applicableServiceName: svcNameCtrl.text.trim(),
                discountPercent: discPct.clamp(1, 90),
                originalPrice: orig,
                offerPrice: offerP,
                startDate: existing?.startDate ?? 'Today',
                endDate: validCtrl.text.trim(),
                terms: existing?.terms ?? 'Valid on online NandhiApp bookings only.',
              );
              if (existing == null) {
                repo.submitNewOfferRequest(widget.workshopId, offer);
              } else {
                repo.submitOfferEdit(widget.workshopId, offer);
              }
              Navigator.pop(ctx);
              ScaffoldMessenger.of(context).showSnackBar(
                const SnackBar(content: Text('Offer submitted to Admin for live approval!')),
              );
            },
            child: const Text('Submit for Approval'),
          ),
        ],
      ),
    );
    titleCtrl.dispose();
    descCtrl.dispose();
    svcNameCtrl.dispose();
    origCtrl.dispose();
    offCtrl.dispose();
    validCtrl.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final repo = context.watch<NandhiRepository>();
    final ws = repo.workshops.where((w) => w.id == widget.workshopId).firstOrNull ?? repo.fallbackWorkshop;
    final services = ws.services.where((s) => !s.isDeleted).toList();

    return Column(
      children: [
        Padding(
          padding: const EdgeInsets.fromLTRB(16, 10, 16, 8),
          child: Row(
            children: [
              Expanded(
                child: SegmentedButton<int>(
                  segments: [
                    ButtonSegment(value: 0, label: Text('Services (${services.length})')),
                    ButtonSegment(value: 1, label: Text('Offers (${ws.offers.length})')),
                  ],
                  selected: {_subTab},
                  onSelectionChanged: (s) => setState(() => _subTab = s.first),
                ),
              ),
              const SizedBox(width: 8),
              IconButton.filled(
                tooltip: _subTab == 0 ? 'Add Service' : 'Create Offer',
                onPressed: () => _subTab == 0 ? _showServiceDialog(repo) : _showOfferDialog(repo, ws),
                icon: const Icon(Icons.add),
              ),
            ],
          ),
        ),
        Expanded(
          child: _subTab == 0
              ? ListView.builder(
                  padding: const EdgeInsets.fromLTRB(16, 4, 16, 28),
                  itemCount: services.length,
                  itemBuilder: (_, i) {
                    final s = services[i];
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
                                Expanded(
                                  child: Text(s.name, style: const TextStyle(fontWeight: FontWeight.w800)),
                                ),
                                StatusBadge(
                                  text: s.approvalStatus.display,
                                  color: s.approvalStatus == ApprovalStatus.approved
                                      ? NandhiColors.emeraldGreen
                                      : (s.approvalStatus == ApprovalStatus.rejected
                                          ? NandhiColors.errorRed
                                          : NandhiColors.accentOrange),
                                ),
                              ],
                            ),
                            const SizedBox(height: 4),
                            Text(s.description, style: const TextStyle(fontSize: 12)),
                            const SizedBox(height: 8),
                            Row(
                              children: [
                                Text(
                                  '₹${s.effectivePrice} (Std ₹${s.standardPrice}) • ${s.durationMinutes} min',
                                  style: const TextStyle(fontWeight: FontWeight.w800, color: NandhiColors.primaryBlue),
                                ),
                                const Spacer(),
                                Switch(
                                  value: s.isAvailable,
                                  onChanged: (_) => repo.toggleWorkshopServiceAvailability(ws.id, s.id),
                                ),
                                IconButton(
                                  tooltip: 'Edit',
                                  onPressed: () => _showServiceDialog(repo, existing: s),
                                  icon: const Icon(Icons.edit_outlined, size: 19),
                                ),
                                IconButton(
                                  tooltip: 'Delete',
                                  onPressed: () => repo.deleteWorkshopService(ws.id, s.id),
                                  icon: const Icon(Icons.delete_outline, color: NandhiColors.errorRed, size: 19),
                                ),
                              ],
                            ),
                          ],
                        ),
                      ),
                    );
                  },
                )
              : ListView.builder(
                  padding: const EdgeInsets.fromLTRB(16, 4, 16, 28),
                  itemCount: ws.offers.length,
                  itemBuilder: (_, i) {
                    final o = ws.offers[i];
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
                                Expanded(child: Text(o.title, style: const TextStyle(fontWeight: FontWeight.w800))),
                                StatusBadge(
                                  text: o.status.display,
                                  color: o.status == ApprovalStatus.approved
                                      ? NandhiColors.emeraldGreen
                                      : (o.status == ApprovalStatus.rejected
                                          ? NandhiColors.errorRed
                                          : NandhiColors.accentOrange),
                                ),
                              ],
                            ),
                            Text('${o.applicableServiceName} • ${o.discountPercent}% OFF (₹${o.offerPrice} from ₹${o.originalPrice})'),
                            if (o.status == ApprovalStatus.approved)
                              const Text(
                                'Live & pinned to top of Customer services list',
                                style: TextStyle(fontSize: 11.5, color: NandhiColors.emeraldGreen, fontWeight: FontWeight.w700),
                              ),
                            if (o.rejectionReason != null)
                              Text('Admin note: ${o.rejectionReason}',
                                  style: const TextStyle(fontSize: 11.5, color: NandhiColors.errorRed)),
                            Row(
                              children: [
                                Switch(
                                  value: o.isActive,
                                  onChanged: (_) => repo.toggleOfferActive(ws.id, o.id),
                                ),
                                Text(o.isActive ? 'Active' : 'Paused', style: const TextStyle(fontSize: 12)),
                                const Spacer(),
                                TextButton.icon(
                                  onPressed: () => _showOfferDialog(repo, ws, existing: o),
                                  icon: const Icon(Icons.edit_outlined, size: 16),
                                  label: const Text('Edit (Re-approve)'),
                                ),
                                IconButton(
                                  tooltip: 'Delete Offer',
                                  onPressed: () => repo.deleteWorkshopOffer(ws.id, o.id),
                                  icon: const Icon(Icons.delete_outline, color: NandhiColors.errorRed, size: 19),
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
