import 'package:flutter/material.dart';
import 'package:provider/provider.dart';
import '../../models/models.dart';
import '../../repository/nandhi_repository.dart';
import '../../theme/nandhi_theme.dart';
import '../../utils/job_card_pdf_generator.dart';
import '../../widgets/brand_widgets.dart';

class JobCardDetailScreen extends StatefulWidget {
  final String workshopId;
  final String jobCardId;

  const JobCardDetailScreen({
    super.key,
    required this.workshopId,
    required this.jobCardId,
  });

  @override
  State<JobCardDetailScreen> createState() => _JobCardDetailScreenState();
}

class _JobCardDetailScreenState extends State<JobCardDetailScreen>
    with SingleTickerProviderStateMixin {
  late final TabController _tabController;

  @override
  void initState() {
    super.initState();
    _tabController = TabController(length: 2, vsync: this);
  }

  @override
  void dispose() {
    _tabController.dispose();
    super.dispose();
  }

  void _showSnack(String msg, {bool isError = false}) {
    if (!mounted) return;
    ScaffoldMessenger.of(context).hideCurrentSnackBar();
    ScaffoldMessenger.of(context).showSnackBar(
      SnackBar(
        content: Text(msg),
        backgroundColor: isError ? NandhiColors.errorRed : NandhiColors.secondaryNavy,
        behavior: SnackBarBehavior.floating,
      ),
    );
  }

  Future<void> _showEditJobCardDialog(NandhiRepository repo, JobCard jc) async {
    final bays = repo.workshopBays.where((b) => b.workshopId == widget.workshopId).toList();
    final nameCtrl = TextEditingController(text: jc.customerName);
    final phoneCtrl = TextEditingController(text: jc.customerPhone);
    final regCtrl = TextEditingController(text: jc.vehicleRegNumber);
    final modelCtrl = TextEditingController(text: jc.vehicleMakeModel);
    final odoCtrl = TextEditingController(text: jc.odometerKm.toString());
    final techCtrl = TextEditingController(text: jc.assignedTechnician);
    final advisorCtrl = TextEditingController(text: jc.serviceAdvisorName);
    final compCtrl = TextEditingController(text: jc.customerComplaints);
    final deliveryCtrl = TextEditingController(text: jc.estimatedDeliveryTime);
    final bayOptions = <String>['Unassigned', ...bays.map((b) => b.name)];
    String selectedBay = bayOptions.contains(jc.assignedBay) ? jc.assignedBay : bayOptions.first;
    JobCardStage selectedStage = jc.stage;

    await showDialog(
      context: context,
      builder: (ctx) => StatefulBuilder(
        builder: (ctx, setDlg) => AlertDialog(
          title: Text('Edit ${jc.jobCardNumber}', style: const TextStyle(fontWeight: FontWeight.w800)),
          content: SingleChildScrollView(
            child: Column(
              mainAxisSize: MainAxisSize.min,
              children: [
                TextField(controller: nameCtrl, decoration: const InputDecoration(labelText: 'Customer Name *')),
                const SizedBox(height: 8),
                TextField(controller: phoneCtrl, keyboardType: TextInputType.phone, decoration: const InputDecoration(labelText: 'Phone')),
                const SizedBox(height: 8),
                TextField(controller: regCtrl, textCapitalization: TextCapitalization.characters, decoration: const InputDecoration(labelText: 'Vehicle Reg *')),
                const SizedBox(height: 8),
                TextField(controller: modelCtrl, decoration: const InputDecoration(labelText: 'Vehicle Make & Model')),
                const SizedBox(height: 8),
                TextField(controller: odoCtrl, keyboardType: TextInputType.number, decoration: const InputDecoration(labelText: 'Odometer (km)')),
                const SizedBox(height: 8),
                DropdownButtonFormField<String>(
                  value: selectedBay,
                  isExpanded: true,
                  decoration: const InputDecoration(labelText: 'Assigned Bay'),
                  items: bayOptions.map((b) => DropdownMenuItem(value: b, child: Text(b))).toList(),
                  onChanged: (v) => setDlg(() => selectedBay = v ?? 'Unassigned'),
                ),
                const SizedBox(height: 8),
                DropdownButtonFormField<JobCardStage>(
                  value: selectedStage,
                  isExpanded: true,
                  decoration: const InputDecoration(labelText: 'Workflow Stage'),
                  items: JobCardStage.values
                      .map((s) => DropdownMenuItem(value: s, child: Text(s.displayName)))
                      .toList(),
                  onChanged: (v) => setDlg(() => selectedStage = v ?? jc.stage),
                ),
                const SizedBox(height: 8),
                TextField(controller: techCtrl, decoration: const InputDecoration(labelText: 'Assigned Technician')),
                const SizedBox(height: 8),
                TextField(controller: advisorCtrl, decoration: const InputDecoration(labelText: 'Service Advisor')),
                const SizedBox(height: 8),
                TextField(controller: compCtrl, maxLines: 2, decoration: const InputDecoration(labelText: 'Complaints / Work Scope')),
                const SizedBox(height: 8),
                TextField(controller: deliveryCtrl, decoration: const InputDecoration(labelText: 'Estimated Delivery')),
              ],
            ),
          ),
          actions: [
            TextButton(onPressed: () => Navigator.pop(ctx), child: const Text('Cancel')),
            ElevatedButton(
              onPressed: () {
                if (nameCtrl.text.trim().isEmpty || regCtrl.text.trim().isEmpty) {
                  _showSnack('Customer name and vehicle reg are required', isError: true);
                  return;
                }
                final matchedBay = bays.where((b) => b.name == selectedBay).firstOrNull;
                repo.updateJobCardFull(
                  jc.copyWith(
                    customerName: nameCtrl.text.trim(),
                    customerPhone: phoneCtrl.text.trim(),
                    vehicleRegNumber: regCtrl.text.trim().toUpperCase(),
                    vehicleMakeModel: modelCtrl.text.trim(),
                    odometerKm: int.tryParse(odoCtrl.text.trim()) ?? jc.odometerKm,
                    assignedBay: selectedBay,
                    bayId: matchedBay?.id ?? '',
                    assignedTechnician: techCtrl.text.trim(),
                    serviceAdvisorName: advisorCtrl.text.trim(),
                    customerComplaints: compCtrl.text.trim(),
                    estimatedDeliveryTime: deliveryCtrl.text.trim(),
                    stage: selectedStage,
                  ),
                );
                Navigator.pop(ctx);
                _showSnack('Updated ${jc.jobCardNumber}');
              },
              child: const Text('Save Changes'),
            ),
          ],
        ),
      ),
    );

    nameCtrl.dispose();
    phoneCtrl.dispose();
    regCtrl.dispose();
    modelCtrl.dispose();
    odoCtrl.dispose();
    techCtrl.dispose();
    advisorCtrl.dispose();
    compCtrl.dispose();
    deliveryCtrl.dispose();
  }

  Future<void> _showAddPartDialog(NandhiRepository repo, JobCard jc) async {
    final stockParts = repo.inventoryItems
        .where((p) => p.workshopId == widget.workshopId && p.stockQuantity > 0)
        .toList();
    bool useCustom = stockParts.isEmpty;
    String? selectedPartId = stockParts.isNotEmpty ? stockParts.first.id : null;
    final qtyCtrl = TextEditingController(text: '1');
    final customNameCtrl = TextEditingController();
    final customPriceCtrl = TextEditingController();

    await showDialog(
      context: context,
      builder: (ctx) => StatefulBuilder(
        builder: (ctx, setDlg) => AlertDialog(
          title: const Text('Add Spare Part', style: TextStyle(fontWeight: FontWeight.w800)),
          content: SingleChildScrollView(
            child: Column(
              mainAxisSize: MainAxisSize.min,
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                if (stockParts.isNotEmpty) ...[
                  Row(
                    children: [
                      ChoiceChip(
                        label: const Text('Inventory Stock'),
                        selected: !useCustom,
                        onSelected: (_) => setDlg(() => useCustom = false),
                      ),
                      const SizedBox(width: 8),
                      ChoiceChip(
                        label: const Text('Custom Part'),
                        selected: useCustom,
                        onSelected: (_) => setDlg(() => useCustom = true),
                      ),
                    ],
                  ),
                  const SizedBox(height: 12),
                ],
                if (!useCustom && stockParts.isNotEmpty) ...[
                  DropdownButtonFormField<String>(
                    value: stockParts.any((p) => p.id == selectedPartId)
                        ? selectedPartId
                        : stockParts.first.id,
                    isExpanded: true,
                    decoration: const InputDecoration(labelText: 'Select Stock Part'),
                    items: stockParts
                        .map((p) => DropdownMenuItem(
                              value: p.id,
                              child: Text(
                                '${p.name} (Stock: ${p.stockQuantity}) • ₹${p.sellingPrice}',
                                overflow: TextOverflow.ellipsis,
                              ),
                            ))
                        .toList(),
                    onChanged: (v) => setDlg(() => selectedPartId = v),
                  ),
                  const SizedBox(height: 10),
                  TextField(
                    controller: qtyCtrl,
                    keyboardType: TextInputType.number,
                    decoration: const InputDecoration(labelText: 'Quantity *'),
                  ),
                ] else ...[
                  TextField(
                    controller: customNameCtrl,
                    decoration: const InputDecoration(
                      labelText: 'Part Name *',
                      hintText: 'e.g. Wiper Blade Pair',
                    ),
                  ),
                  const SizedBox(height: 10),
                  Row(
                    children: [
                      Expanded(
                        child: TextField(
                          controller: qtyCtrl,
                          keyboardType: TextInputType.number,
                          decoration: const InputDecoration(labelText: 'Qty *'),
                        ),
                      ),
                      const SizedBox(width: 8),
                      Expanded(
                        child: TextField(
                          controller: customPriceCtrl,
                          keyboardType: TextInputType.number,
                          decoration: const InputDecoration(labelText: 'Unit Price (₹) *'),
                        ),
                      ),
                    ],
                  ),
                ],
              ],
            ),
          ),
          actions: [
            TextButton(onPressed: () => Navigator.pop(ctx), child: const Text('Cancel')),
            ElevatedButton(
              onPressed: () {
                final qty = int.tryParse(qtyCtrl.text.trim()) ?? 1;
                if (qty <= 0) {
                  _showSnack('Quantity must be at least 1', isError: true);
                  return;
                }
                if (!useCustom && stockParts.isNotEmpty) {
                  final part = stockParts.where((p) => p.id == selectedPartId).firstOrNull ?? stockParts.first;
                  if (qty > part.stockQuantity) {
                    _showSnack('Only ${part.stockQuantity} in stock for ${part.name}', isError: true);
                    return;
                  }
                  repo.addPartToJobCard(jc.id, part, qty);
                  Navigator.pop(ctx);
                  _showSnack('Added ${part.name} x$qty');
                } else {
                  final name = customNameCtrl.text.trim();
                  final price = int.tryParse(customPriceCtrl.text.trim()) ?? 0;
                  if (name.isEmpty || price <= 0) {
                    _showSnack('Enter part name and valid price', isError: true);
                    return;
                  }
                  repo.addCustomPartToJobCard(jc.id, name, qty, price);
                  Navigator.pop(ctx);
                  _showSnack('Added $name x$qty (₹${qty * price})');
                }
              },
              child: const Text('Add Spare'),
            ),
          ],
        ),
      ),
    );

    qtyCtrl.dispose();
    customNameCtrl.dispose();
    customPriceCtrl.dispose();
  }

  Future<void> _showEditPartDialog(NandhiRepository repo, JobCard jc, int index, JobCardPartItem part) async {
    final nameCtrl = TextEditingController(text: part.partName);
    final qtyCtrl = TextEditingController(text: part.quantity.toString());
    final priceCtrl = TextEditingController(text: part.unitPrice.toString());

    await showDialog(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('Edit Spare Part', style: TextStyle(fontWeight: FontWeight.w800)),
        content: SingleChildScrollView(
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              TextField(controller: nameCtrl, decoration: const InputDecoration(labelText: 'Part Name *')),
              const SizedBox(height: 10),
              Row(
                children: [
                  Expanded(
                    child: TextField(
                      controller: qtyCtrl,
                      keyboardType: TextInputType.number,
                      decoration: const InputDecoration(labelText: 'Quantity *'),
                    ),
                  ),
                  const SizedBox(width: 8),
                  Expanded(
                    child: TextField(
                      controller: priceCtrl,
                      keyboardType: TextInputType.number,
                      decoration: const InputDecoration(labelText: 'Unit Price (₹) *'),
                    ),
                  ),
                ],
              ),
            ],
          ),
        ),
        actions: [
          TextButton(onPressed: () => Navigator.pop(ctx), child: const Text('Cancel')),
          ElevatedButton(
            onPressed: () {
              final name = nameCtrl.text.trim();
              final qty = int.tryParse(qtyCtrl.text.trim()) ?? 0;
              final price = int.tryParse(priceCtrl.text.trim()) ?? -1;
              if (name.isEmpty || qty <= 0 || price < 0) {
                _showSnack('Enter valid part name, quantity, and price', isError: true);
                return;
              }
              repo.updatePartInJobCard(jc.id, index, partName: name, quantity: qty, unitPrice: price);
              Navigator.pop(ctx);
              _showSnack('Updated $name (x$qty)');
            },
            child: const Text('Save Changes'),
          ),
        ],
      ),
    );

    nameCtrl.dispose();
    qtyCtrl.dispose();
    priceCtrl.dispose();
  }

  Future<void> _showAddOrEditLaborDialog(
    NandhiRepository repo,
    JobCard jc, {
    int? editIndex,
    JobCardLaborItem? existing,
  }) async {
    final descCtrl = TextEditingController(text: existing?.description ?? '');
    final hoursCtrl = TextEditingController(text: (existing?.hours ?? 1.0).toString());
    final chargeCtrl = TextEditingController(text: existing != null ? existing.charge.toString() : '');

    await showDialog(
      context: context,
      builder: (ctx) => AlertDialog(
        title: Text(
          existing == null ? 'Add Labour Charge' : 'Edit Labour Charge',
          style: const TextStyle(fontWeight: FontWeight.w800),
        ),
        content: SingleChildScrollView(
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              TextField(
                controller: descCtrl,
                decoration: const InputDecoration(
                  labelText: 'Labour Description *',
                  hintText: 'e.g. Brake Overhaul / Wheel Alignment',
                ),
              ),
              const SizedBox(height: 10),
              Row(
                children: [
                  Expanded(
                    child: TextField(
                      controller: hoursCtrl,
                      keyboardType: const TextInputType.numberWithOptions(decimal: true),
                      decoration: const InputDecoration(labelText: 'Hours'),
                    ),
                  ),
                  const SizedBox(width: 8),
                  Expanded(
                    child: TextField(
                      controller: chargeCtrl,
                      keyboardType: TextInputType.number,
                      decoration: const InputDecoration(labelText: 'Charge (₹) *'),
                    ),
                  ),
                ],
              ),
            ],
          ),
        ),
        actions: [
          TextButton(onPressed: () => Navigator.pop(ctx), child: const Text('Cancel')),
          ElevatedButton(
            onPressed: () {
              final desc = descCtrl.text.trim();
              final hrs = double.tryParse(hoursCtrl.text.trim()) ?? 1.0;
              final chg = int.tryParse(chargeCtrl.text.trim()) ?? 0;
              if (desc.isEmpty || chg <= 0) {
                _showSnack('Enter description and labour charge amount', isError: true);
                return;
              }
              if (editIndex != null && existing != null) {
                repo.updateLaborInJobCard(jc.id, editIndex, description: desc, hours: hrs, charge: chg);
                Navigator.pop(ctx);
                _showSnack('Updated labour: $desc');
              } else {
                repo.addLaborToJobCard(jc.id, JobCardLaborItem(description: desc, hours: hrs, charge: chg));
                Navigator.pop(ctx);
                _showSnack('Added labour: $desc (₹$chg)');
              }
            },
            child: Text(existing == null ? 'Add Labour' : 'Save Changes'),
          ),
        ],
      ),
    );

    descCtrl.dispose();
    hoursCtrl.dispose();
    chargeCtrl.dispose();
  }

  Future<void> _confirmDelete(String title, String message, VoidCallback onConfirm) async {
    final ok = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: Text(title, style: const TextStyle(fontWeight: FontWeight.w800)),
        content: Text(message),
        actions: [
          TextButton(onPressed: () => Navigator.pop(ctx, false), child: const Text('Cancel')),
          ElevatedButton(
            style: ElevatedButton.styleFrom(backgroundColor: NandhiColors.errorRed),
            onPressed: () => Navigator.pop(ctx, true),
            child: const Text('Delete'),
          ),
        ],
      ),
    );
    if (ok == true) onConfirm();
  }

  Future<void> _sharePdfViaWhatsApp(NandhiRepository repo, JobCard jc) async {
    final ws = repo.workshops.where((w) => w.id == widget.workshopId).firstOrNull;
    final bookingForPdf = repo.bookings
            .where((b) =>
                b.id == jc.bookingId ||
                b.jobCardId == jc.id ||
                (jc.vehicleRegNumber.isNotEmpty &&
                    b.vehicle.regNumber.toLowerCase() == jc.vehicleRegNumber.toLowerCase()))
            .firstOrNull ??
        Booking(
          id: jc.id,
          bookingNumber: jc.jobCardNumber,
          customerName: jc.customerName,
          customerPhone: jc.customerPhone,
          workshopId: widget.workshopId,
          workshopName: ws?.name ?? 'Sri Nandhi Car Care',
          workshopPhone: ws?.phone ?? '+919842211223',
          workshopLocality: ws?.locality ?? '',
          vehicle: Vehicle(
            id: 'v_${jc.id}',
            make: jc.vehicleMakeModel,
            model: '',
            year: 2023,
            type: VehicleType.car,
            fuelType: FuelType.petrol,
            regNumber: jc.vehicleRegNumber,
          ),
          services: const [],
          scheduledDate: jc.createdAt.isEmpty ? 'Today' : jc.createdAt,
          scheduledTimeSlot: jc.estimatedDeliveryTime,
          totalAmount: jc.calculatedTotalCost,
          subtotal: jc.calculatedTotalCost,
          createdAt: jc.createdAt,
          timeline: const [],
        );
    try {
      final payload = JobCardPdfGenerator.buildPayload(bookingForPdf, jc);
      final ok = await JobCardPdfGenerator.shareJobCardPdfViaWhatsApp(
        booking: bookingForPdf,
        workshop: ws,
        jobCard: jc,
        payload: payload,
        whatsappMessageText: jc.generateWhatsAppShareText(
          ws?.name ?? 'Sri Nandhi Car Care',
          ws?.phone ?? '+919842211223',
        ),
      );
      _showSnack(
        ok
            ? 'Job Card PDF ready to share via WhatsApp!'
            : 'Unable to open WhatsApp share sheet on this device.',
        isError: !ok,
      );
    } catch (err) {
      _showSnack('PDF generation failed: $err', isError: true);
    }
  }

  JobCardStage? _nextStageFor(JobCardStage stage) {
    final ordered = [
      JobCardStage.draft,
      JobCardStage.checkIn,
      JobCardStage.inspection,
      JobCardStage.estimatePrepared,
      JobCardStage.awaitingCustomerApproval,
      JobCardStage.approved,
      JobCardStage.inProgress,
      JobCardStage.qualityCheck,
      JobCardStage.readyForDelivery,
      JobCardStage.delivered,
      JobCardStage.closed,
    ];
    final idx = ordered.indexOf(stage);
    if (idx < 0 || idx >= ordered.length - 1) return null;
    return ordered[idx + 1];
  }

  @override
  Widget build(BuildContext context) {
    final repo = context.watch<NandhiRepository>();
    final jc = repo.jobCards.where((j) => j.id == widget.jobCardId).firstOrNull;

    if (jc == null) {
      return Scaffold(
        appBar: AppBar(title: const Text('Job Card')),
        body: const Center(child: Text('Job Card not found or deleted.')),
      );
    }

    final nextStage = _nextStageFor(jc.stage);
    final partsSubtotal = jc.partsUsed.fold<int>(0, (s, p) => s + p.totalPrice);
    final laborSubtotal = jc.laborItems.fold<int>(0, (s, l) => s + l.charge);
    final grandTotal = jc.calculatedTotalCost;

    return Scaffold(
      appBar: AppBar(
        title: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text('${jc.jobCardNumber} • ${jc.vehicleRegNumber}',
                style: const TextStyle(fontSize: 16, fontWeight: FontWeight.w800)),
            Text(jc.customerName,
                style: TextStyle(fontSize: 12, color: Theme.of(context).colorScheme.onSurfaceVariant)),
          ],
        ),
        actions: [
          IconButton(
            tooltip: 'Edit Job Card',
            icon: const Icon(Icons.edit_outlined, color: NandhiColors.primaryBlue),
            onPressed: () => _showEditJobCardDialog(repo, jc),
          ),
          IconButton(
            tooltip: 'Delete Job Card',
            icon: const Icon(Icons.delete_outline, color: NandhiColors.errorRed),
            onPressed: () => _confirmDelete(
              'Delete ${jc.jobCardNumber}?',
              'This permanently removes the job card and releases any occupied bay.',
              () {
                repo.deleteJobCard(jc.id);
                if (mounted) Navigator.of(context).pop();
              },
            ),
          ),
        ],
        bottom: TabBar(
          controller: _tabController,
          indicatorColor: NandhiColors.nandhiRed,
          labelColor: NandhiColors.nandhiRed,
          unselectedLabelColor: Theme.of(context).colorScheme.onSurfaceVariant,
          tabs: [
            const Tab(icon: Icon(Icons.build_circle_outlined, size: 18), text: 'Overview & Stage'),
            Tab(
              icon: const Icon(Icons.receipt_long_outlined, size: 18),
              text: 'Estimate & Spares (${jc.partsUsed.length + jc.laborItems.length})',
            ),
          ],
        ),
      ),
      body: Column(
        children: [
          Container(
            width: double.infinity,
            padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 10),
            color: Theme.of(context).colorScheme.surfaceContainerHighest.withOpacity(0.5),
            child: SingleChildScrollView(
              scrollDirection: Axis.horizontal,
              child: Row(
                children: [
                  StatusBadge(text: 'Stage: ${jc.stage.displayName}', color: NandhiColors.primaryBlue),
                  const SizedBox(width: 8),
                  StatusBadge(
                    text: 'Bay: ${jc.assignedBay.isEmpty ? "Unassigned" : jc.assignedBay}',
                    color: NandhiColors.accentOrange,
                  ),
                  const SizedBox(width: 8),
                  StatusBadge(text: 'Est: ₹$grandTotal', color: NandhiColors.emeraldGreen),
                ],
              ),
            ),
          ),
          Expanded(
            child: TabBarView(
              controller: _tabController,
              children: [
                // TAB 0: Overview & Workflow
                ListView(
                  padding: const EdgeInsets.all(16),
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
                                HsrpNumberPlate(regNumber: jc.vehicleRegNumber),
                                const SizedBox(width: 10),
                                Expanded(
                                  child: Text(
                                    jc.vehicleMakeModel.isEmpty ? 'Workshop Vehicle' : jc.vehicleMakeModel,
                                    style: const TextStyle(fontWeight: FontWeight.w800, fontSize: 15),
                                  ),
                                ),
                              ],
                            ),
                            const SizedBox(height: 10),
                            _infoRow(Icons.person_outline, 'Customer', '${jc.customerName}${jc.customerPhone.isNotEmpty ? " • ${jc.customerPhone}" : ""}'),
                            _infoRow(Icons.garage_outlined, 'Assigned Bay', jc.assignedBay.isEmpty ? 'Unassigned' : jc.assignedBay),
                            _infoRow(Icons.engineering_outlined, 'Technician', jc.assignedTechnician.isEmpty ? 'Unassigned' : jc.assignedTechnician),
                            _infoRow(Icons.support_agent_outlined, 'Service Advisor', jc.serviceAdvisorName),
                            _infoRow(Icons.speed_outlined, 'Odometer', '${jc.odometerKm} km • Fuel ${jc.fuelLevel}'),
                            _infoRow(Icons.schedule_outlined, 'Promised Delivery', jc.estimatedDeliveryTime),
                            if (jc.customerComplaints.isNotEmpty) ...[
                              const Divider(height: 18),
                              const Text('Complaints & Work Scope',
                                  style: TextStyle(fontWeight: FontWeight.w700, fontSize: 12.5)),
                              const SizedBox(height: 4),
                              Text(jc.customerComplaints, style: const TextStyle(fontSize: 13)),
                            ],
                          ],
                        ),
                      ),
                    ),
                    const SizedBox(height: 12),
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
                            const Text('Workflow Stage Control',
                                style: TextStyle(fontWeight: FontWeight.w800, fontSize: 14)),
                            const SizedBox(height: 10),
                            if (nextStage != null)
                              SizedBox(
                                width: double.infinity,
                                child: ElevatedButton.icon(
                                  style: ElevatedButton.styleFrom(
                                    backgroundColor: NandhiColors.nandhiRed,
                                    foregroundColor: Colors.white,
                                    padding: const EdgeInsets.symmetric(vertical: 14),
                                  ),
                                  onPressed: () {
                                    repo.advanceJobCardStage(jc.id, nextStage);
                                    _showSnack('Moved ${jc.jobCardNumber} to ${nextStage.displayName}');
                                  },
                                  icon: const Icon(Icons.arrow_forward_rounded),
                                  label: Text(
                                    'Next: ${nextStage.displayName}',
                                    style: const TextStyle(fontWeight: FontWeight.w800, fontSize: 14),
                                  ),
                                ),
                              )
                            else
                              const StatusBadge(text: 'Job Card Completed / Closed', color: NandhiColors.emeraldGreen),
                            const SizedBox(height: 12),
                            const Text('Or jump directly to stage:',
                                style: TextStyle(fontSize: 12, fontWeight: FontWeight.w600)),
                            const SizedBox(height: 8),
                            Wrap(
                              spacing: 6,
                              runSpacing: 6,
                              children: [
                                JobCardStage.checkIn,
                                JobCardStage.inspection,
                                JobCardStage.estimatePrepared,
                                JobCardStage.approved,
                                JobCardStage.inProgress,
                                JobCardStage.qualityCheck,
                                JobCardStage.readyForDelivery,
                                JobCardStage.delivered,
                                JobCardStage.closed,
                              ].map((st) {
                                final isCurrent = jc.stage == st;
                                return ChoiceChip(
                                  label: Text(st.displayName, style: const TextStyle(fontSize: 11.5)),
                                  selected: isCurrent,
                                  onSelected: (_) {
                                    if (!isCurrent) {
                                      repo.advanceJobCardStage(jc.id, st);
                                      _showSnack('Stage set to ${st.displayName}');
                                    }
                                  },
                                );
                              }).toList(),
                            ),
                          ],
                        ),
                      ),
                    ),
                    const SizedBox(height: 12),
                    Row(
                      children: [
                        Expanded(
                          child: OutlinedButton.icon(
                            onPressed: () => _showEditJobCardDialog(repo, jc),
                            icon: const Icon(Icons.edit_outlined, size: 18),
                            label: const Text('Edit Job Card'),
                          ),
                        ),
                        const SizedBox(width: 10),
                        Expanded(
                          child: ElevatedButton.icon(
                            style: ElevatedButton.styleFrom(
                              backgroundColor: const Color(0xFF25D366),
                              foregroundColor: Colors.white,
                            ),
                            onPressed: () => _sharePdfViaWhatsApp(repo, jc),
                            icon: const Icon(Icons.picture_as_pdf, size: 18),
                            label: const Text('PDF + WhatsApp'),
                          ),
                        ),
                      ],
                    ),
                  ],
                ),

                // TAB 1: Estimate, Spares & Labour (Add / Edit / Delete)
                ListView(
                  padding: const EdgeInsets.all(16),
                  children: [
                    // SPARE PARTS SECTION
                    Row(
                      children: [
                        Expanded(
                          child: Text(
                            'Spare Parts & Consumables (${jc.partsUsed.length})',
                            style: const TextStyle(fontWeight: FontWeight.w800, fontSize: 14.5),
                          ),
                        ),
                        ElevatedButton.icon(
                          style: ElevatedButton.styleFrom(
                            backgroundColor: NandhiColors.nandhiRed,
                            foregroundColor: Colors.white,
                            padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 8),
                          ),
                          onPressed: () => _showAddPartDialog(repo, jc),
                          icon: const Icon(Icons.add, size: 16),
                          label: const Text('Add Spare', style: TextStyle(fontSize: 12, fontWeight: FontWeight.w700)),
                        ),
                      ],
                    ),
                    const SizedBox(height: 8),
                    if (jc.partsUsed.isEmpty)
                      Card(
                        elevation: 0,
                        color: Theme.of(context).colorScheme.surfaceContainerHighest.withOpacity(0.5),
                        child: const Padding(
                          padding: EdgeInsets.all(14),
                          child: Text('No spare parts added yet. Tap "Add Spare" to pick from inventory or add a custom part.'),
                        ),
                      )
                    else
                      ...jc.partsUsed.asMap().entries.map((entry) {
                        final idx = entry.key;
                        final p = entry.value;
                        return Card(
                          elevation: 0,
                          margin: const EdgeInsets.only(bottom: 8),
                          shape: RoundedRectangleBorder(
                            borderRadius: BorderRadius.circular(12),
                            side: BorderSide(color: Theme.of(context).dividerColor),
                          ),
                          child: Padding(
                            padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 8),
                            child: Row(
                              children: [
                                Expanded(
                                  child: Column(
                                    crossAxisAlignment: CrossAxisAlignment.start,
                                    children: [
                                      Text(p.partName, style: const TextStyle(fontWeight: FontWeight.w700, fontSize: 13.5)),
                                      Text(
                                        'Qty: ${p.quantity} × ₹${p.unitPrice}',
                                        style: TextStyle(fontSize: 12, color: Theme.of(context).colorScheme.onSurfaceVariant),
                                      ),
                                    ],
                                  ),
                                ),
                                Text('₹${p.totalPrice}', style: const TextStyle(fontWeight: FontWeight.w800, fontSize: 14)),
                                IconButton(
                                  tooltip: 'Edit Spare Part',
                                  icon: const Icon(Icons.edit_outlined, size: 20, color: NandhiColors.accentOrange),
                                  onPressed: () => _showEditPartDialog(repo, jc, idx, p),
                                ),
                                IconButton(
                                  tooltip: 'Delete Spare Part',
                                  icon: const Icon(Icons.delete_outline, size: 20, color: NandhiColors.errorRed),
                                  onPressed: () => _confirmDelete(
                                    'Delete Spare Part?',
                                    'Remove "${p.partName}" (Qty ${p.quantity}, ₹${p.totalPrice}) from ${jc.jobCardNumber}? Stock will be restored automatically.',
                                    () {
                                      repo.removePartFromJobCard(jc.id, idx);
                                      _showSnack('Removed ${p.partName}');
                                    },
                                  ),
                                ),
                              ],
                            ),
                          ),
                        );
                      }),

                    const SizedBox(height: 16),

                    // LABOUR SECTION
                    Row(
                      children: [
                        Expanded(
                          child: Text(
                            'Labour & Service Charges (${jc.laborItems.length})',
                            style: const TextStyle(fontWeight: FontWeight.w800, fontSize: 14.5),
                          ),
                        ),
                        ElevatedButton.icon(
                          style: ElevatedButton.styleFrom(
                            backgroundColor: NandhiColors.primaryBlue,
                            foregroundColor: Colors.white,
                            padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 8),
                          ),
                          onPressed: () => _showAddOrEditLaborDialog(repo, jc),
                          icon: const Icon(Icons.add, size: 16),
                          label: const Text('Add Labour', style: TextStyle(fontSize: 12, fontWeight: FontWeight.w700)),
                        ),
                      ],
                    ),
                    const SizedBox(height: 8),
                    if (jc.laborItems.isEmpty)
                      Card(
                        elevation: 0,
                        color: Theme.of(context).colorScheme.surfaceContainerHighest.withOpacity(0.5),
                        child: const Padding(
                          padding: EdgeInsets.all(14),
                          child: Text('No labour operations added yet. Tap "Add Labour" to add service charges.'),
                        ),
                      )
                    else
                      ...jc.laborItems.asMap().entries.map((entry) {
                        final idx = entry.key;
                        final l = entry.value;
                        return Card(
                          elevation: 0,
                          margin: const EdgeInsets.only(bottom: 8),
                          shape: RoundedRectangleBorder(
                            borderRadius: BorderRadius.circular(12),
                            side: BorderSide(color: Theme.of(context).dividerColor),
                          ),
                          child: Padding(
                            padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 8),
                            child: Row(
                              children: [
                                Expanded(
                                  child: Column(
                                    crossAxisAlignment: CrossAxisAlignment.start,
                                    children: [
                                      Text(l.description, style: const TextStyle(fontWeight: FontWeight.w700, fontSize: 13.5)),
                                      Text(
                                        '${l.hours} hrs',
                                        style: TextStyle(fontSize: 12, color: Theme.of(context).colorScheme.onSurfaceVariant),
                                      ),
                                    ],
                                  ),
                                ),
                                Text('₹${l.charge}', style: const TextStyle(fontWeight: FontWeight.w800, fontSize: 14)),
                                IconButton(
                                  tooltip: 'Edit Labour',
                                  icon: const Icon(Icons.edit_outlined, size: 20, color: NandhiColors.accentOrange),
                                  onPressed: () => _showAddOrEditLaborDialog(repo, jc, editIndex: idx, existing: l),
                                ),
                                IconButton(
                                  tooltip: 'Delete Labour',
                                  icon: const Icon(Icons.delete_outline, size: 20, color: NandhiColors.errorRed),
                                  onPressed: () => _confirmDelete(
                                    'Delete Labour Charge?',
                                    'Remove "${l.description}" (₹${l.charge}) from ${jc.jobCardNumber}?',
                                    () {
                                      repo.removeLaborFromJobCard(jc.id, idx);
                                      _showSnack('Removed ${l.description}');
                                    },
                                  ),
                                ),
                              ],
                            ),
                          ),
                        );
                      }),

                    const SizedBox(height: 16),

                    // TOTALS SUMMARY CARD
                    Card(
                      elevation: 0,
                      color: Theme.of(context).colorScheme.surfaceContainerHighest.withOpacity(0.55),
                      shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(14)),
                      child: Padding(
                        padding: const EdgeInsets.all(14),
                        child: Column(
                          children: [
                            _totalRow('Spare Parts Subtotal', '₹$partsSubtotal'),
                            const SizedBox(height: 4),
                            _totalRow('Labour Charges Subtotal', '₹$laborSubtotal'),
                            const Divider(height: 18),
                            Row(
                              mainAxisAlignment: MainAxisAlignment.spaceBetween,
                              children: [
                                const Text('Total Estimated Amount',
                                    style: TextStyle(fontWeight: FontWeight.w800, fontSize: 15)),
                                Text('₹$grandTotal',
                                    style: const TextStyle(
                                        fontWeight: FontWeight.w900,
                                        fontSize: 18,
                                        color: NandhiColors.emeraldGreen)),
                              ],
                            ),
                          ],
                        ),
                      ),
                    ),
                    const SizedBox(height: 14),
                    Row(
                      children: [
                        if (nextStage != null)
                          Expanded(
                            child: ElevatedButton.icon(
                              style: ElevatedButton.styleFrom(
                                backgroundColor: NandhiColors.nandhiRed,
                                foregroundColor: Colors.white,
                              ),
                              onPressed: () {
                                repo.advanceJobCardStage(jc.id, nextStage);
                                _showSnack('Moved ${jc.jobCardNumber} to ${nextStage.displayName}');
                              },
                              icon: const Icon(Icons.arrow_forward, size: 17),
                              label: Text('Next: ${nextStage.displayName}',
                                  maxLines: 1, overflow: TextOverflow.ellipsis),
                            ),
                          ),
                        if (nextStage != null) const SizedBox(width: 8),
                        Expanded(
                          child: ElevatedButton.icon(
                            style: ElevatedButton.styleFrom(
                              backgroundColor: const Color(0xFF25D366),
                              foregroundColor: Colors.white,
                            ),
                            onPressed: () => _sharePdfViaWhatsApp(repo, jc),
                            icon: const Icon(Icons.picture_as_pdf, size: 17),
                            label: const Text('PDF + WhatsApp', maxLines: 1, overflow: TextOverflow.ellipsis),
                          ),
                        ),
                      ],
                    ),
                  ],
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }

  Widget _infoRow(IconData icon, String label, String value) {
    return Padding(
      padding: const EdgeInsets.symmetric(vertical: 3),
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Icon(icon, size: 16, color: NandhiColors.primaryBlue),
          const SizedBox(width: 8),
          SizedBox(
            width: 112,
            child: Text('$label:', style: const TextStyle(fontSize: 12.5, fontWeight: FontWeight.w600)),
          ),
          Expanded(child: Text(value, style: const TextStyle(fontSize: 12.5))),
        ],
      ),
    );
  }

  Widget _totalRow(String label, String val) {
    return Row(
      mainAxisAlignment: MainAxisAlignment.spaceBetween,
      children: [
        Text(label, style: const TextStyle(fontSize: 13)),
        Text(val, style: const TextStyle(fontWeight: FontWeight.w700, fontSize: 13.5)),
      ],
    );
  }
}
