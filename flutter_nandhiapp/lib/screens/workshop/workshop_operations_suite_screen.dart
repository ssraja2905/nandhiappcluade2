import 'package:flutter/material.dart';
import 'package:intl/intl.dart';
import 'package:provider/provider.dart';
import '../../models/models.dart';
import '../../repository/nandhi_repository.dart';
import '../../theme/nandhi_theme.dart';
import '../../utils/platform_bridge.dart';
import '../../widgets/brand_widgets.dart';
import '../customer/booking_detail_screen.dart';
import 'job_card_detail_screen.dart';
import 'workshop_shop_screen.dart';

class WorkshopOperationsSuiteScreen extends StatefulWidget {
  final String workshopId;

  const WorkshopOperationsSuiteScreen({super.key, required this.workshopId});

  @override
  State<WorkshopOperationsSuiteScreen> createState() => _WorkshopOperationsSuiteScreenState();
}

class _WorkshopOperationsSuiteScreenState extends State<WorkshopOperationsSuiteScreen> {
  int _suiteTab = 0; // 0=CRM Pro, 1=ERP Floor Pro, 2=HRMS Pro, 3=My Shop
  int _crmSub = 0; // 0=Customers, 1=Leads, 2=Reminders, 3=Feedback
  int _erpSub = 0; // 0=Bays, 1=Job Cards, 2=Inventory & POs, 3=P/L Expenses
  int _hrmsSub = 0; // 0=Staff & Attendance, 1=Leave Requests

  // CRM dialogs & sheets

  Future<void> _showCustomerForm(NandhiRepository repo, {WorkshopCustomer? existing}) async {
    final nameCtrl = TextEditingController(text: existing?.name ?? '');
    final phoneCtrl = TextEditingController(text: existing?.phone ?? '');
    final emailCtrl = TextEditingController(text: existing?.email ?? '');
    final vehCtrl = TextEditingController(text: existing?.vehicles.join(', ') ?? '');
    final addrCtrl = TextEditingController(text: existing?.address ?? 'Coimbatore');
    final notesCtrl = TextEditingController(text: existing?.notes ?? '');

    await showDialog(
      context: context,
      builder: (ctx) => AlertDialog(
        title: Text(existing == null ? 'Add CRM Customer' : 'Edit Customer'),
        content: SingleChildScrollView(
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              TextField(controller: nameCtrl, decoration: const InputDecoration(labelText: 'Customer Name *')),
              const SizedBox(height: 8),
              TextField(controller: phoneCtrl, keyboardType: TextInputType.phone, decoration: const InputDecoration(labelText: 'Phone *')),
              const SizedBox(height: 8),
              TextField(controller: emailCtrl, decoration: const InputDecoration(labelText: 'Email')),
              const SizedBox(height: 8),
              TextField(controller: vehCtrl, decoration: const InputDecoration(labelText: 'Vehicles (comma separated, e.g. Creta TN38)')),
              const SizedBox(height: 8),
              TextField(controller: addrCtrl, decoration: const InputDecoration(labelText: 'City / Address')),
              const SizedBox(height: 8),
              TextField(controller: notesCtrl, decoration: const InputDecoration(labelText: 'Notes')),
            ],
          ),
        ),
        actions: [
          TextButton(onPressed: () => Navigator.pop(ctx), child: const Text('Cancel')),
          ElevatedButton(
            onPressed: () {
              if (nameCtrl.text.trim().isEmpty || phoneCtrl.text.trim().isEmpty) return;
              final cust = WorkshopCustomer(
                id: existing?.id ?? 'cust_${DateTime.now().millisecondsSinceEpoch}',
                workshopId: widget.workshopId,
                name: nameCtrl.text.trim(),
                phone: phoneCtrl.text.trim(),
                email: emailCtrl.text.trim(),
                address: addrCtrl.text.trim(),
                vehicles: vehCtrl.text
                    .split(',')
                    .map((e) => e.trim())
                    .where((e) => e.isNotEmpty)
                    .toList(),
                totalVisits: existing?.totalVisits ?? 1,
                totalSpend: existing?.totalSpend ?? 0,
                loyaltyTier: existing?.loyaltyTier ?? LoyaltyTier.silver,
                lastVisitDate: existing?.lastVisitDate ?? 'Today',
                nextDueService: existing?.nextDueService ?? 'In 6 months',
                notes: notesCtrl.text.trim(),
              );
              repo.upsertWorkshopCustomer(cust);
              Navigator.pop(ctx);
            },
            child: const Text('Save'),
          ),
        ],
      ),
    );
    nameCtrl.dispose();
    phoneCtrl.dispose();
    emailCtrl.dispose();
    vehCtrl.dispose();
    addrCtrl.dispose();
    notesCtrl.dispose();
  }

  void _showCustomer360(NandhiRepository repo, WorkshopCustomer c) {
    final vehText = c.vehicles.isEmpty ? 'No vehicle listed' : c.vehicles.join(', ');
    showModalBottomSheet(
      context: context,
      showDragHandle: true,
      builder: (ctx) => Padding(
        padding: const EdgeInsets.fromLTRB(16, 0, 16, 24),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Row(
              children: [
                CircleAvatar(child: Text(c.name.isNotEmpty ? c.name[0] : 'C')),
                const SizedBox(width: 12),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(c.name, style: const TextStyle(fontSize: 17, fontWeight: FontWeight.w800)),
                      Text('${c.phone} • ${c.address}', style: const TextStyle(fontSize: 12)),
                    ],
                  ),
                ),
                StatusBadge(text: c.loyaltyTier.displayName, color: NandhiColors.accentOrange),
              ],
            ),
            const Divider(height: 20),
            Text('Vehicles: $vehText', style: const TextStyle(fontWeight: FontWeight.w600)),
            const SizedBox(height: 4),
            Text('Visits: ${c.totalVisits} • Lifetime Spend: ₹${c.totalSpend} • Last: ${c.lastVisitDate}'),
            if (c.notes.isNotEmpty) ...[
              const SizedBox(height: 6),
              Text('Notes: ${c.notes}', style: const TextStyle(fontSize: 12.5)),
            ],
            const SizedBox(height: 12),
            Row(
              children: [
                Expanded(
                  child: OutlinedButton.icon(
                    onPressed: () => PlatformBridge.dialPhone(c.phone),
                    icon: const Icon(Icons.call, size: 17),
                    label: const Text('Call'),
                  ),
                ),
                const SizedBox(width: 8),
                Expanded(
                  child: OutlinedButton.icon(
                    onPressed: () => PlatformBridge.openWhatsApp(
                      phone: c.phone,
                      message: 'Hi ${c.name}, greeting from NandhiApp Workshop! How is your $vehText running?',
                    ),
                    icon: const Icon(Icons.chat, size: 17),
                    label: const Text('WhatsApp'),
                  ),
                ),
                const SizedBox(width: 8),
                IconButton(
                  onPressed: () {
                    Navigator.pop(ctx);
                    _showCustomerForm(repo, existing: c);
                  },
                  icon: const Icon(Icons.edit_outlined),
                ),
              ],
            ),
          ],
        ),
      ),
    );
  }

  Future<void> _showLeadForm(NandhiRepository repo, {CustomerInquiryLead? existing}) async {
    final nameCtrl = TextEditingController(text: existing?.customerName ?? '');
    final phoneCtrl = TextEditingController(text: existing?.customerPhone ?? '');
    final vehCtrl = TextEditingController(text: existing?.vehicleDescription ?? '');
    final svcCtrl = TextEditingController(text: existing?.serviceRequested ?? 'Periodic Service');
    final quoteCtrl = TextEditingController(text: (existing?.estimatedQuote ?? 2500).toString());
    final sourceCtrl = TextEditingController(text: existing?.leadSource ?? 'Walk-in / Phone');

    await showDialog(
      context: context,
      builder: (ctx) => AlertDialog(
        title: Text(existing == null ? 'New CRM Inquiry Lead' : 'Edit CRM Lead'),
        content: SingleChildScrollView(
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              TextField(controller: nameCtrl, decoration: const InputDecoration(labelText: 'Customer Name *')),
              const SizedBox(height: 8),
              TextField(controller: phoneCtrl, keyboardType: TextInputType.phone, decoration: const InputDecoration(labelText: 'Phone *')),
              const SizedBox(height: 8),
              TextField(controller: vehCtrl, decoration: const InputDecoration(labelText: 'Vehicle Model *')),
              const SizedBox(height: 8),
              TextField(controller: svcCtrl, decoration: const InputDecoration(labelText: 'Service Requested *')),
              const SizedBox(height: 8),
              TextField(controller: quoteCtrl, keyboardType: TextInputType.number, decoration: const InputDecoration(labelText: 'Estimated Quote ₹')),
              const SizedBox(height: 8),
              TextField(controller: sourceCtrl, decoration: const InputDecoration(labelText: 'Lead Source')),
            ],
          ),
        ),
        actions: [
          TextButton(onPressed: () => Navigator.pop(ctx), child: const Text('Cancel')),
          ElevatedButton(
            onPressed: () {
              if (nameCtrl.text.trim().isEmpty) return;
              repo.upsertInquiryLead(
                CustomerInquiryLead(
                  id: existing?.id ?? 'lead_${DateTime.now().millisecondsSinceEpoch}',
                  workshopId: widget.workshopId,
                  customerName: nameCtrl.text.trim(),
                  customerPhone: phoneCtrl.text.trim(),
                  vehicleDescription: vehCtrl.text.trim().isEmpty ? 'Car' : vehCtrl.text.trim(),
                  serviceRequested: svcCtrl.text.trim(),
                  estimatedQuote: int.tryParse(quoteCtrl.text.trim()) ?? 1500,
                  leadSource: sourceCtrl.text.trim(),
                  stage: existing?.stage ?? LeadStage.newInquiry,
                  createdAt: existing?.createdAt ?? 'Just now',
                ),
              );
              Navigator.pop(ctx);
            },
            child: Text(existing == null ? 'Save Lead' : 'Update Lead'),
          ),
        ],
      ),
    );
    nameCtrl.dispose();
    phoneCtrl.dispose();
    vehCtrl.dispose();
    svcCtrl.dispose();
    quoteCtrl.dispose();
    sourceCtrl.dispose();
  }

  Future<void> _showReminderForm(NandhiRepository repo, {ServiceReminderLead? existing}) async {
    final nameCtrl = TextEditingController(text: existing?.customerName ?? '');
    final phoneCtrl = TextEditingController(text: existing?.customerPhone ?? '');
    final vehCtrl = TextEditingController(text: existing?.vehicleName ?? '');
    final typeCtrl = TextEditingController(text: existing?.serviceType ?? 'Periodic Oil Change Due');
    final dateCtrl = TextEditingController(
      text: existing?.dueDate ?? DateFormat('dd MMM yyyy').format(DateTime.now().add(const Duration(days: 7))),
    );

    await showDialog(
      context: context,
      builder: (ctx) => AlertDialog(
        title: Text(existing == null ? 'Schedule Service Reminder' : 'Edit Service Reminder'),
        content: SingleChildScrollView(
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              TextField(controller: nameCtrl, decoration: const InputDecoration(labelText: 'Customer Name *')),
              const SizedBox(height: 8),
              TextField(controller: phoneCtrl, keyboardType: TextInputType.phone, decoration: const InputDecoration(labelText: 'Phone *')),
              const SizedBox(height: 8),
              TextField(controller: vehCtrl, decoration: const InputDecoration(labelText: 'Vehicle & Reg # *')),
              const SizedBox(height: 8),
              TextField(controller: typeCtrl, decoration: const InputDecoration(labelText: 'Reminder Type')),
              const SizedBox(height: 8),
              TextField(controller: dateCtrl, decoration: const InputDecoration(labelText: 'Due Date')),
            ],
          ),
        ),
        actions: [
          TextButton(onPressed: () => Navigator.pop(ctx), child: const Text('Cancel')),
          ElevatedButton(
            onPressed: () {
              if (nameCtrl.text.trim().isEmpty) return;
              repo.upsertReminderLead(
                ServiceReminderLead(
                  id: existing?.id ?? 'rem_${DateTime.now().millisecondsSinceEpoch}',
                  workshopId: widget.workshopId,
                  customerName: nameCtrl.text.trim(),
                  customerPhone: phoneCtrl.text.trim(),
                  vehicleName: vehCtrl.text.trim().isEmpty ? 'Vehicle' : vehCtrl.text.trim(),
                  serviceType: typeCtrl.text.trim(),
                  dueDate: dateCtrl.text.trim(),
                  status: existing?.status ?? ReminderLeadStatus.due,
                ),
              );
              Navigator.pop(ctx);
            },
            child: Text(existing == null ? 'Save Reminder' : 'Update Reminder'),
          ),
        ],
      ),
    );
    nameCtrl.dispose();
    phoneCtrl.dispose();
    vehCtrl.dispose();
    typeCtrl.dispose();
    dateCtrl.dispose();
  }

  Future<void> _showBayForm(NandhiRepository repo, int nextBayNumber, {WorkshopBay? existing}) async {
    final numCtrl = TextEditingController(text: (existing?.bayNumber ?? nextBayNumber).toString());
    final nameCtrl = TextEditingController(text: existing?.name ?? 'Bay $nextBayNumber - General Service');
    final noteCtrl = TextEditingController(text: existing?.statusNote ?? 'Ready for allocation');

    await showDialog(
      context: context,
      builder: (ctx) => AlertDialog(
        title: Text(existing == null ? 'Add Workshop Bay' : 'Edit Workshop Bay'),
        content: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            TextField(
              controller: numCtrl,
              keyboardType: TextInputType.number,
              decoration: const InputDecoration(labelText: 'Bay Number *'),
            ),
            const SizedBox(height: 8),
            TextField(controller: nameCtrl, decoration: const InputDecoration(labelText: 'Bay Name / Specialization *')),
            const SizedBox(height: 8),
            TextField(controller: noteCtrl, decoration: const InputDecoration(labelText: 'Status Note')),
          ],
        ),
        actions: [
          TextButton(onPressed: () => Navigator.pop(ctx), child: const Text('Cancel')),
          ElevatedButton(
            onPressed: () {
              if (nameCtrl.text.trim().isEmpty) return;
              final parsedNum = int.tryParse(numCtrl.text.trim()) ?? nextBayNumber;
              final bay = existing == null
                  ? WorkshopBay(
                      id: 'bay_${widget.workshopId}_${DateTime.now().millisecondsSinceEpoch}',
                      workshopId: widget.workshopId,
                      bayNumber: parsedNum,
                      name: nameCtrl.text.trim(),
                      isOccupied: false,
                      statusNote: noteCtrl.text.trim().isEmpty ? 'Ready for allocation' : noteCtrl.text.trim(),
                    )
                  : existing.copyWith(
                      bayNumber: parsedNum,
                      name: nameCtrl.text.trim(),
                      statusNote: noteCtrl.text.trim().isEmpty ? existing.statusNote : noteCtrl.text.trim(),
                    );
              repo.upsertWorkshopBay(bay);
              Navigator.pop(ctx);
            },
            child: Text(existing == null ? 'Add Bay' : 'Save Bay'),
          ),
        ],
      ),
    );
    numCtrl.dispose();
    nameCtrl.dispose();
    noteCtrl.dispose();
  }

  // ERP dialogs & sheets

  Future<void> _showWalkInJobCardDialog(NandhiRepository repo, List<WorkshopBay> freeBays) async {
    final nameCtrl = TextEditingController();
    final phoneCtrl = TextEditingController();
    final regCtrl = TextEditingController();
    final modelCtrl = TextEditingController();
    final odoCtrl = TextEditingController(text: '25000');
    final techCtrl = TextEditingController(text: 'Arjun Kumar');
    final compCtrl = TextEditingController();
    final estCtrl = TextEditingController(text: '2500');
    var selectedBay = freeBays.isNotEmpty ? freeBays.first.name : 'Bay 1 - Alignment';

    await showDialog(
      context: context,
      builder: (ctx) => StatefulBuilder(
        builder: (ctx, setState) => AlertDialog(
          title: const Text('Open Walk-In Job Card'),
          content: SingleChildScrollView(
            child: Column(
              mainAxisSize: MainAxisSize.min,
              children: [
                TextField(controller: nameCtrl, decoration: const InputDecoration(labelText: 'Customer Name *')),
                const SizedBox(height: 8),
                TextField(controller: phoneCtrl, keyboardType: TextInputType.phone, decoration: const InputDecoration(labelText: 'Phone *')),
                const SizedBox(height: 8),
                TextField(controller: regCtrl, textCapitalization: TextCapitalization.characters, decoration: const InputDecoration(labelText: 'Vehicle Reg # *')),
                const SizedBox(height: 8),
                TextField(controller: modelCtrl, decoration: const InputDecoration(labelText: 'Vehicle Model *')),
                const SizedBox(height: 8),
                TextField(controller: odoCtrl, keyboardType: TextInputType.number, decoration: const InputDecoration(labelText: 'Odometer km')),
                const SizedBox(height: 8),
                TextField(controller: techCtrl, decoration: const InputDecoration(labelText: 'Technician')),
                const SizedBox(height: 8),
                if (freeBays.isNotEmpty)
                  DropdownButtonFormField<String>(
                    value: freeBays.any((b) => b.name == selectedBay) ? selectedBay : freeBays.first.name,
                    decoration: const InputDecoration(labelText: 'Assign Bay'),
                    items: freeBays.map((b) => DropdownMenuItem(value: b.name, child: Text(b.name))).toList(),
                    onChanged: (v) => setState(() => selectedBay = v!),
                  ),
                const SizedBox(height: 8),
                TextField(controller: compCtrl, decoration: const InputDecoration(labelText: 'Complaints / Work Scope')),
                const SizedBox(height: 8),
                TextField(controller: estCtrl, keyboardType: TextInputType.number, decoration: const InputDecoration(labelText: 'Estimated Cost ₹')),
              ],
            ),
          ),
          actions: [
            TextButton(onPressed: () => Navigator.pop(ctx), child: const Text('Cancel')),
            ElevatedButton(
              onPressed: () {
                if (nameCtrl.text.trim().isEmpty || regCtrl.text.trim().isEmpty) return;
                repo.createWalkInJobCard(
                  workshopId: widget.workshopId,
                  customerName: nameCtrl.text.trim(),
                  customerPhone: phoneCtrl.text.trim(),
                  vehicleReg: regCtrl.text.trim(),
                  vehicleModel: modelCtrl.text.trim().isEmpty ? 'Car' : modelCtrl.text.trim(),
                  odometerKm: int.tryParse(odoCtrl.text.trim()) ?? 25000,
                  assignedBay: selectedBay,
                  technician: techCtrl.text.trim(),
                  complaints: compCtrl.text.trim().isEmpty ? 'General Inspection' : compCtrl.text.trim(),
                  estimate: int.tryParse(estCtrl.text.trim()) ?? 1500,
                );
                Navigator.pop(ctx);
              },
              child: const Text('Create Job Card'),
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
    compCtrl.dispose();
    estCtrl.dispose();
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
            style: ElevatedButton.styleFrom(backgroundColor: NandhiColors.errorRed, foregroundColor: Colors.white),
            onPressed: () => Navigator.pop(ctx, true),
            child: const Text('Delete'),
          ),
        ],
      ),
    );
    if (ok == true) onConfirm();
  }

  Future<void> _showAllocateBayDialog(NandhiRepository repo, WorkshopBay bay, List<JobCard> jcs) async {
    final activeJcs = jcs.where((j) => j.stage.isActiveFloorStage).toList();
    final selectableJcs = activeJcs.isNotEmpty ? activeJcs : jcs;
    String mode = selectableJcs.isNotEmpty ? 'existing' : 'walkin';
    String? selectedJcId = selectableJcs.isNotEmpty ? selectableJcs.first.id : null;
    final regCtrl = TextEditingController();
    final custCtrl = TextEditingController();
    final techCtrl = TextEditingController(text: 'Karthik M');

    await showDialog(
      context: context,
      builder: (ctx) => StatefulBuilder(
        builder: (ctx, setDialogState) => AlertDialog(
          title: Text('Allocate ${bay.name}', style: const TextStyle(fontWeight: FontWeight.w800)),
          content: SingleChildScrollView(
            child: Column(
              mainAxisSize: MainAxisSize.min,
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                if (selectableJcs.isNotEmpty) ...[
                  Row(
                    children: [
                      ChoiceChip(
                        label: const Text('Job Card'),
                        selected: mode == 'existing',
                        onSelected: (_) => setDialogState(() => mode = 'existing'),
                      ),
                      const SizedBox(width: 8),
                      ChoiceChip(
                        label: const Text('Walk-In'),
                        selected: mode == 'walkin',
                        onSelected: (_) => setDialogState(() => mode = 'walkin'),
                      ),
                    ],
                  ),
                  const SizedBox(height: 12),
                ],
                if (mode == 'existing' && selectableJcs.isNotEmpty) ...[
                  DropdownButtonFormField<String>(
                    value: selectableJcs.any((j) => j.id == selectedJcId) ? selectedJcId : selectableJcs.first.id,
                    isExpanded: true,
                    decoration: const InputDecoration(labelText: 'Select Job Card'),
                    items: selectableJcs
                        .map((j) => DropdownMenuItem(
                              value: j.id,
                              child: Text(
                                '${j.jobCardNumber} • ${j.vehicleRegNumber} (${j.customerName})',
                                overflow: TextOverflow.ellipsis,
                              ),
                            ))
                        .toList(),
                    onChanged: (v) => setDialogState(() => selectedJcId = v),
                  ),
                ] else ...[
                  TextField(
                    controller: regCtrl,
                    textCapitalization: TextCapitalization.characters,
                    decoration: const InputDecoration(labelText: 'Vehicle Reg Number *', hintText: 'TN-38-AB-1234'),
                  ),
                  const SizedBox(height: 8),
                  TextField(
                    controller: custCtrl,
                    decoration: const InputDecoration(labelText: 'Customer Name', hintText: 'Walk-In Customer'),
                  ),
                  const SizedBox(height: 8),
                  TextField(
                    controller: techCtrl,
                    decoration: const InputDecoration(labelText: 'Assigned Technician'),
                  ),
                ],
              ],
            ),
          ),
          actions: [
            TextButton(onPressed: () => Navigator.pop(ctx), child: const Text('Cancel')),
            ElevatedButton(
              onPressed: () {
                if (mode == 'existing' && selectableJcs.isNotEmpty) {
                  final jc = selectableJcs.where((j) => j.id == selectedJcId).firstOrNull ?? selectableJcs.first;
                  repo.allocateBay(bay.id, jc);
                  Navigator.pop(ctx);
                  ScaffoldMessenger.of(context).showSnackBar(
                    SnackBar(content: Text('${bay.name} allocated to ${jc.jobCardNumber} (${jc.vehicleRegNumber})')),
                  );
                } else {
                  if (regCtrl.text.trim().isEmpty) {
                    ScaffoldMessenger.of(context).showSnackBar(
                      const SnackBar(content: Text('Please enter a Vehicle Registration Number')),
                    );
                    return;
                  }
                  repo.allocateBayManual(
                    bayId: bay.id,
                    vehicleReg: regCtrl.text.trim(),
                    customerName: custCtrl.text.trim(),
                    technicianName: techCtrl.text.trim(),
                  );
                  Navigator.pop(ctx);
                  ScaffoldMessenger.of(context).showSnackBar(
                    SnackBar(content: Text('${bay.name} allocated to ${regCtrl.text.trim().toUpperCase()}')),
                  );
                }
              },
              child: const Text('Allocate Bay'),
            ),
          ],
        ),
      ),
    );
    regCtrl.dispose();
    custCtrl.dispose();
    techCtrl.dispose();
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
    final estCtrl = TextEditingController(text: jc.totalEstimatedCost.toString());
    final bayOptions = <String>['Unassigned', ...bays.map((b) => b.name)];
    String selectedBay = bayOptions.contains(jc.assignedBay) ? jc.assignedBay : bayOptions.first;
    JobCardStage selectedStage = jc.stage;

    await showDialog(
      context: context,
      builder: (ctx) => StatefulBuilder(
        builder: (ctx, setDialogState) => AlertDialog(
          title: Text('Edit ${jc.jobCardNumber}', style: const TextStyle(fontWeight: FontWeight.w800)),
          content: SingleChildScrollView(
            child: Column(
              mainAxisSize: MainAxisSize.min,
              children: [
                TextField(controller: nameCtrl, decoration: const InputDecoration(labelText: 'Customer Name *')),
                const SizedBox(height: 8),
                TextField(controller: phoneCtrl, keyboardType: TextInputType.phone, decoration: const InputDecoration(labelText: 'Phone')),
                const SizedBox(height: 8),
                Row(
                  children: [
                    Expanded(child: TextField(controller: regCtrl, textCapitalization: TextCapitalization.characters, decoration: const InputDecoration(labelText: 'Vehicle Reg *'))),
                    const SizedBox(width: 8),
                    Expanded(child: TextField(controller: modelCtrl, decoration: const InputDecoration(labelText: 'Make & Model'))),
                  ],
                ),
                const SizedBox(height: 8),
                Row(
                  children: [
                    Expanded(child: TextField(controller: odoCtrl, keyboardType: TextInputType.number, decoration: const InputDecoration(labelText: 'Odometer KM'))),
                    const SizedBox(width: 8),
                    Expanded(child: TextField(controller: estCtrl, keyboardType: TextInputType.number, decoration: const InputDecoration(labelText: 'Estimate ₹'))),
                  ],
                ),
                const SizedBox(height: 8),
                DropdownButtonFormField<String>(
                  value: selectedBay,
                  isExpanded: true,
                  decoration: const InputDecoration(labelText: 'Assigned Bay'),
                  items: bayOptions.map((b) => DropdownMenuItem(value: b, child: Text(b))).toList(),
                  onChanged: (v) => setDialogState(() => selectedBay = v ?? 'Unassigned'),
                ),
                const SizedBox(height: 8),
                DropdownButtonFormField<JobCardStage>(
                  value: selectedStage,
                  isExpanded: true,
                  decoration: const InputDecoration(labelText: 'Job Card Stage'),
                  items: JobCardStage.values
                      .map((s) => DropdownMenuItem(value: s, child: Text(s.displayName)))
                      .toList(),
                  onChanged: (v) => setDialogState(() => selectedStage = v ?? jc.stage),
                ),
                const SizedBox(height: 8),
                Row(
                  children: [
                    Expanded(child: TextField(controller: techCtrl, decoration: const InputDecoration(labelText: 'Technician'))),
                    const SizedBox(width: 8),
                    Expanded(child: TextField(controller: advisorCtrl, decoration: const InputDecoration(labelText: 'Service Advisor'))),
                  ],
                ),
                const SizedBox(height: 8),
                TextField(controller: deliveryCtrl, decoration: const InputDecoration(labelText: 'Promised Delivery')),
                const SizedBox(height: 8),
                TextField(controller: compCtrl, maxLines: 2, decoration: const InputDecoration(labelText: 'Customer Complaints / Notes')),
              ],
            ),
          ),
          actions: [
            TextButton(onPressed: () => Navigator.pop(ctx), child: const Text('Cancel')),
            ElevatedButton(
              onPressed: () {
                if (nameCtrl.text.trim().isEmpty || regCtrl.text.trim().isEmpty) {
                  ScaffoldMessenger.of(context).showSnackBar(
                    const SnackBar(content: Text('Customer Name and Vehicle Reg are required')),
                  );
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
                    stage: selectedStage,
                    customerComplaints: compCtrl.text.trim(),
                    estimatedDeliveryTime: deliveryCtrl.text.trim(),
                    totalEstimatedCost: int.tryParse(estCtrl.text.trim()) ?? jc.totalEstimatedCost,
                  ),
                );
                Navigator.pop(ctx);
                ScaffoldMessenger.of(context).showSnackBar(
                  SnackBar(content: Text('Updated ${jc.jobCardNumber}')),
                );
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
    estCtrl.dispose();
  }

  Future<void> _showPartDetailDialog(SparePartInventoryItem p) async {
    await showDialog(
      context: context,
      builder: (ctx) => AlertDialog(
        title: Text(p.name, style: const TextStyle(fontWeight: FontWeight.w800)),
        content: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text('Part SKU / Number: ${p.partNumber}'),
            const SizedBox(height: 4),
            Text('Category: ${p.category}'),
            const SizedBox(height: 4),
            Text('Brand: ${p.brand}'),
            const SizedBox(height: 4),
            Text('Cost Price: ₹${p.costPrice} • Selling Price: ₹${p.sellingPrice}'),
            const SizedBox(height: 4),
            Text('Stock Available: ${p.stockQuantity} (Reorder at ≤ ${p.minReorderThreshold})'),
            if (p.supplierName.isNotEmpty) ...[
              const SizedBox(height: 4),
              Text('Supplier: ${p.supplierName}'),
            ],
            if (p.shelfLocation.isNotEmpty) ...[
              const SizedBox(height: 4),
              Text('Shelf Location: ${p.shelfLocation}'),
            ],
          ],
        ),
        actions: [
          TextButton(onPressed: () => Navigator.pop(ctx), child: const Text('Close')),
        ],
      ),
    );
  }

  Future<void> _showAddOrEditPartDialog(NandhiRepository repo, {SparePartInventoryItem? existing}) async {
    final nameCtrl = TextEditingController(text: existing?.name ?? '');
    final skuCtrl = TextEditingController(text: existing?.partNumber ?? '');
    final catCtrl = TextEditingController(text: existing?.category ?? 'Engine Oil & Filters');
    final brandCtrl = TextEditingController(text: existing?.brand ?? 'OEM');
    final buyCtrl = TextEditingController(text: (existing?.costPrice ?? 450).toString());
    final sellCtrl = TextEditingController(text: (existing?.sellingPrice ?? 690).toString());
    final qtyCtrl = TextEditingController(text: (existing?.stockQuantity ?? 12).toString());
    final shelfCtrl = TextEditingController(text: existing?.shelfLocation ?? '');

    await showDialog(
      context: context,
      builder: (ctx) => AlertDialog(
        title: Text(existing == null ? 'Add Spare Part to Stock' : 'Edit Spare Part'),
        content: SingleChildScrollView(
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              TextField(controller: nameCtrl, decoration: const InputDecoration(labelText: 'Part Name *')),
              const SizedBox(height: 8),
              TextField(controller: skuCtrl, decoration: const InputDecoration(labelText: 'Part SKU / Code *')),
              const SizedBox(height: 8),
              Row(
                children: [
                  Expanded(child: TextField(controller: catCtrl, decoration: const InputDecoration(labelText: 'Category'))),
                  const SizedBox(width: 8),
                  Expanded(child: TextField(controller: brandCtrl, decoration: const InputDecoration(labelText: 'Brand'))),
                ],
              ),
              const SizedBox(height: 8),
              Row(
                children: [
                  Expanded(child: TextField(controller: buyCtrl, keyboardType: TextInputType.number, decoration: const InputDecoration(labelText: 'Cost ₹'))),
                  const SizedBox(width: 8),
                  Expanded(child: TextField(controller: sellCtrl, keyboardType: TextInputType.number, decoration: const InputDecoration(labelText: 'Sell ₹'))),
                ],
              ),
              const SizedBox(height: 8),
              Row(
                children: [
                  Expanded(child: TextField(controller: qtyCtrl, keyboardType: TextInputType.number, decoration: const InputDecoration(labelText: 'Stock Qty'))),
                  const SizedBox(width: 8),
                  Expanded(child: TextField(controller: shelfCtrl, decoration: const InputDecoration(labelText: 'Shelf / Rack'))),
                ],
              ),
            ],
          ),
        ),
        actions: [
          TextButton(onPressed: () => Navigator.pop(ctx), child: const Text('Cancel')),
          ElevatedButton(
            onPressed: () {
              if (nameCtrl.text.trim().isEmpty) return;
              final item = SparePartInventoryItem(
                id: existing?.id ?? 'part_${DateTime.now().millisecondsSinceEpoch}',
                workshopId: widget.workshopId,
                partNumber: skuCtrl.text.trim().isEmpty
                    ? 'NAN-${DateTime.now().millisecond}'
                    : skuCtrl.text.trim().toUpperCase(),
                name: nameCtrl.text.trim(),
                category: catCtrl.text.trim().isEmpty ? 'Spares' : catCtrl.text.trim(),
                brand: brandCtrl.text.trim().isEmpty ? 'OEM' : brandCtrl.text.trim(),
                costPrice: int.tryParse(buyCtrl.text.trim()) ?? 400,
                sellingPrice: int.tryParse(sellCtrl.text.trim()) ?? 600,
                stockQuantity: int.tryParse(qtyCtrl.text.trim()) ?? 10,
                minReorderThreshold: existing?.minReorderThreshold ?? 5,
                supplierName: existing?.supplierName ?? '',
                shelfLocation: shelfCtrl.text.trim(),
                gstRate: existing?.gstRate ?? 18.0,
              );
              if (existing == null) {
                repo.addInventoryPart(item);
              } else {
                repo.updateInventoryPart(item);
              }
              Navigator.pop(ctx);
              ScaffoldMessenger.of(context).showSnackBar(
                SnackBar(content: Text(existing == null ? 'Added ${item.name}' : 'Updated ${item.name}')),
              );
            },
            child: Text(existing == null ? 'Add Part' : 'Save Changes'),
          ),
        ],
      ),
    );
    nameCtrl.dispose();
    skuCtrl.dispose();
    catCtrl.dispose();
    brandCtrl.dispose();
    buyCtrl.dispose();
    sellCtrl.dispose();
    qtyCtrl.dispose();
    shelfCtrl.dispose();
  }

  Future<void> _showSupplierOrPoDialog(
    NandhiRepository repo, {
    required bool isPo,
    Supplier? existingSupplier,
    PurchaseOrder? existingPo,
  }) async {
    final nameCtrl = TextEditingController(text: existingSupplier?.name ?? '');
    final phoneCtrl = TextEditingController(text: existingSupplier?.phone ?? '');
    final cityCtrl = TextEditingController(text: existingSupplier?.city ?? 'Coimbatore');
    final gstCtrl = TextEditingController(text: existingSupplier?.gstNumber ?? '');
    final itemsCtrl = TextEditingController(text: existingPo?.itemsSummary ?? 'Castrol Oil + Oil Filters (10 units)');
    final amtCtrl = TextEditingController(text: (existingPo?.totalAmount ?? 8500).toString());
    final suppliers = repo.suppliers.where((s) => s.workshopId == widget.workshopId).toList();
    final supplierNames = <String>{
      ...suppliers.map((s) => s.name),
      if (existingPo != null && existingPo.supplierName.isNotEmpty) existingPo.supplierName,
      if (suppliers.isEmpty) 'General OEM Distributor',
    }.toList();
    String selectedSupplier = existingPo?.supplierName ?? supplierNames.first;
    String poStatus = existingPo?.status ?? 'Ordered';

    await showDialog(
      context: context,
      builder: (ctx) => StatefulBuilder(
        builder: (ctx, setDialogState) => AlertDialog(
          title: Text(
            isPo
                ? (existingPo == null ? 'Create Purchase Order' : 'Edit ${existingPo.poNumber}')
                : (existingSupplier == null ? 'Add OEM Supplier' : 'Edit Supplier'),
          ),
          content: SingleChildScrollView(
            child: Column(
              mainAxisSize: MainAxisSize.min,
              children: [
                if (!isPo) ...[
                  TextField(controller: nameCtrl, decoration: const InputDecoration(labelText: 'Supplier Name *')),
                  const SizedBox(height: 8),
                  TextField(controller: phoneCtrl, keyboardType: TextInputType.phone, decoration: const InputDecoration(labelText: 'Phone *')),
                  const SizedBox(height: 8),
                  TextField(controller: cityCtrl, decoration: const InputDecoration(labelText: 'City')),
                  const SizedBox(height: 8),
                  TextField(controller: gstCtrl, decoration: const InputDecoration(labelText: 'GSTIN (optional)')),
                ] else ...[
                  DropdownButtonFormField<String>(
                    value: supplierNames.contains(selectedSupplier) ? selectedSupplier : supplierNames.first,
                    isExpanded: true,
                    decoration: const InputDecoration(labelText: 'Supplier'),
                    items: supplierNames.map((s) => DropdownMenuItem(value: s, child: Text(s))).toList(),
                    onChanged: (v) => setDialogState(() => selectedSupplier = v ?? supplierNames.first),
                  ),
                  const SizedBox(height: 8),
                  TextField(controller: itemsCtrl, maxLines: 2, decoration: const InputDecoration(labelText: 'Order Items Summary *')),
                  const SizedBox(height: 8),
                  TextField(controller: amtCtrl, keyboardType: TextInputType.number, decoration: const InputDecoration(labelText: 'Total Amount ₹')),
                  if (existingPo != null) ...[
                    const SizedBox(height: 8),
                    DropdownButtonFormField<String>(
                      value: const ['Ordered', 'Received', 'Cancelled'].contains(poStatus) ? poStatus : 'Ordered',
                      decoration: const InputDecoration(labelText: 'PO Status'),
                      items: const ['Ordered', 'Received', 'Cancelled']
                          .map((st) => DropdownMenuItem(value: st, child: Text(st)))
                          .toList(),
                      onChanged: (v) => setDialogState(() => poStatus = v ?? 'Ordered'),
                    ),
                  ],
                ],
              ],
            ),
          ),
          actions: [
            TextButton(onPressed: () => Navigator.pop(ctx), child: const Text('Cancel')),
            ElevatedButton(
              onPressed: () {
                if (!isPo) {
                  if (nameCtrl.text.trim().isEmpty) return;
                  final sup = Supplier(
                    id: existingSupplier?.id ?? 'sup_${DateTime.now().millisecondsSinceEpoch}',
                    workshopId: widget.workshopId,
                    name: nameCtrl.text.trim(),
                    phone: phoneCtrl.text.trim(),
                    city: cityCtrl.text.trim().isEmpty ? 'Coimbatore' : cityCtrl.text.trim(),
                    gstNumber: gstCtrl.text.trim(),
                  );
                  if (existingSupplier == null) {
                    repo.addSupplier(sup);
                  } else {
                    repo.updateSupplier(sup);
                  }
                } else {
                  if (itemsCtrl.text.trim().isEmpty) return;
                  final sup = suppliers.where((s) => s.name == selectedSupplier).firstOrNull;
                  final po = PurchaseOrder(
                    id: existingPo?.id ?? 'po_${DateTime.now().millisecondsSinceEpoch}',
                    workshopId: widget.workshopId,
                    poNumber: existingPo?.poNumber ?? 'PO-${DateTime.now().millisecond + 100}',
                    supplierId: sup?.id ?? existingPo?.supplierId ?? 'sup_gen',
                    supplierName: selectedSupplier,
                    itemsSummary: itemsCtrl.text.trim(),
                    totalAmount: int.tryParse(amtCtrl.text.trim()) ?? 5000,
                    status: poStatus,
                    createdAt: existingPo?.createdAt ?? DateFormat('dd MMM yyyy').format(DateTime.now()),
                  );
                  if (existingPo == null) {
                    repo.createPurchaseOrder(po);
                  } else {
                    repo.updatePurchaseOrder(po);
                  }
                }
                Navigator.pop(ctx);
              },
              child: Text(isPo ? (existingPo == null ? 'Issue PO' : 'Save PO') : 'Save Supplier'),
            ),
          ],
        ),
      ),
    );
    nameCtrl.dispose();
    phoneCtrl.dispose();
    cityCtrl.dispose();
    gstCtrl.dispose();
    itemsCtrl.dispose();
    amtCtrl.dispose();
  }

  Future<void> _showExpenseDetailDialog(WorkshopExpense e) async {
    await showDialog(
      context: context,
      builder: (ctx) => AlertDialog(
        title: Text(e.title, style: const TextStyle(fontWeight: FontWeight.w800)),
        content: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text('Amount: ₹${e.amount}', style: const TextStyle(fontWeight: FontWeight.w800, color: NandhiColors.errorRed)),
            const SizedBox(height: 6),
            Text('Category: ${e.category}'),
            const SizedBox(height: 4),
            Text('Date: ${e.date}'),
            const SizedBox(height: 4),
            Text('Paid By: ${e.paidBy}'),
            const SizedBox(height: 4),
            Text('Payment Method: ${e.paymentMethod}'),
          ],
        ),
        actions: [
          TextButton(onPressed: () => Navigator.pop(ctx), child: const Text('Close')),
        ],
      ),
    );
  }

  Future<void> _showExpenseDialog(NandhiRepository repo, {WorkshopExpense? existing}) async {
    final titleCtrl = TextEditingController(text: existing?.title ?? '');
    final catCtrl = TextEditingController(text: existing?.category ?? 'Utilities & Spares');
    final amtCtrl = TextEditingController(text: existing != null ? existing.amount.toString() : '');
    final paidByCtrl = TextEditingController(text: existing?.paidBy ?? 'Workshop Manager');
    final methodCtrl = TextEditingController(text: existing?.paymentMethod ?? 'UPI / Cash');
    await showDialog(
      context: context,
      builder: (ctx) => AlertDialog(
        title: Text(existing == null ? 'Record Workshop Expense' : 'Edit Workshop Expense'),
        content: SingleChildScrollView(
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              TextField(controller: titleCtrl, decoration: const InputDecoration(labelText: 'Expense Title *')),
              const SizedBox(height: 8),
              TextField(controller: catCtrl, decoration: const InputDecoration(labelText: 'Category')),
              const SizedBox(height: 8),
              TextField(controller: amtCtrl, keyboardType: TextInputType.number, decoration: const InputDecoration(labelText: 'Amount ₹ *')),
              const SizedBox(height: 8),
              TextField(controller: paidByCtrl, decoration: const InputDecoration(labelText: 'Paid By')),
              const SizedBox(height: 8),
              TextField(controller: methodCtrl, decoration: const InputDecoration(labelText: 'Payment Method')),
            ],
          ),
        ),
        actions: [
          TextButton(onPressed: () => Navigator.pop(ctx), child: const Text('Cancel')),
          ElevatedButton(
            onPressed: () {
              final amt = int.tryParse(amtCtrl.text.trim()) ?? 0;
              if (titleCtrl.text.trim().isEmpty || amt <= 0) return;
              final exp = WorkshopExpense(
                id: existing?.id ?? 'exp_${DateTime.now().millisecondsSinceEpoch}',
                workshopId: widget.workshopId,
                category: catCtrl.text.trim().isEmpty ? 'General' : catCtrl.text.trim(),
                title: titleCtrl.text.trim(),
                amount: amt,
                date: existing?.date ?? DateFormat('dd MMM yyyy').format(DateTime.now()),
                paidBy: paidByCtrl.text.trim().isEmpty ? 'Workshop Manager' : paidByCtrl.text.trim(),
                paymentMethod: methodCtrl.text.trim().isEmpty ? 'UPI / Cash' : methodCtrl.text.trim(),
              );
              if (existing == null) {
                repo.addWorkshopExpense(exp);
              } else {
                repo.updateWorkshopExpense(exp);
              }
              Navigator.pop(ctx);
              ScaffoldMessenger.of(context).showSnackBar(
                SnackBar(content: Text(existing == null ? 'Recorded expense ₹${exp.amount}' : 'Updated expense')),
              );
            },
            child: Text(existing == null ? 'Save Expense' : 'Save Changes'),
          ),
        ],
      ),
    );
    titleCtrl.dispose();
    catCtrl.dispose();
    amtCtrl.dispose();
    paidByCtrl.dispose();
    methodCtrl.dispose();
  }

  // HRMS dialogs

  Future<void> _showEmployeeDetailDialog(WorkshopEmployee e) async {
    await showDialog(
      context: context,
      builder: (ctx) => AlertDialog(
        title: Text(e.name, style: const TextStyle(fontWeight: FontWeight.w800)),
        content: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text('Designation: ${e.role.displayName}'),
            const SizedBox(height: 4),
            Text('Employee ID: ${e.employeeId}'),
            const SizedBox(height: 4),
            Text('Status: ${e.status.displayName}'),
            const SizedBox(height: 4),
            Text('Phone: ${e.phone.isEmpty ? '-' : e.phone}'),
            const SizedBox(height: 4),
            Text('Email: ${e.email.isEmpty ? '-' : e.email}'),
            const SizedBox(height: 4),
            Text('Monthly Salary: ₹${e.monthlySalary}'),
            const SizedBox(height: 4),
            Text('Shift: ${e.shift}'),
            const SizedBox(height: 4),
            Text('Joined: ${e.joinedDate} • Leave Balance: ${e.leaveBalance} days'),
          ],
        ),
        actions: [
          TextButton(onPressed: () => Navigator.pop(ctx), child: const Text('Close')),
        ],
      ),
    );
  }

  Future<void> _showAddOrEditEmployeeDialog(NandhiRepository repo, {WorkshopEmployee? existing}) async {
    final nameCtrl = TextEditingController(text: existing?.name ?? '');
    final phoneCtrl = TextEditingController(text: existing?.phone ?? '');
    final emailCtrl = TextEditingController(text: existing?.email ?? '');
    final salCtrl = TextEditingController(text: (existing?.monthlySalary ?? 24000).toString());
    final shiftCtrl = TextEditingController(text: existing?.shift ?? 'General (9 AM - 6 PM)');
    var role = existing?.role ?? EmployeeRole.technician;
    var status = existing?.status ?? EmployeeWorkStatus.onDuty;

    await showDialog(
      context: context,
      builder: (ctx) => StatefulBuilder(
        builder: (ctx, setDialogState) => AlertDialog(
          title: Text(existing == null ? 'Add Workshop Staff' : 'Edit Staff Member'),
          content: SingleChildScrollView(
            child: Column(
              mainAxisSize: MainAxisSize.min,
              children: [
                TextField(controller: nameCtrl, decoration: const InputDecoration(labelText: 'Staff Name *')),
                const SizedBox(height: 8),
                TextField(controller: phoneCtrl, keyboardType: TextInputType.phone, decoration: const InputDecoration(labelText: 'Phone *')),
                const SizedBox(height: 8),
                TextField(controller: emailCtrl, keyboardType: TextInputType.emailAddress, decoration: const InputDecoration(labelText: 'Email')),
                const SizedBox(height: 8),
                DropdownButtonFormField<EmployeeRole>(
                  value: role,
                  decoration: const InputDecoration(labelText: 'Designation'),
                  items: EmployeeRole.values.map((r) => DropdownMenuItem(value: r, child: Text(r.displayName))).toList(),
                  onChanged: (v) => setDialogState(() => role = v!),
                ),
                const SizedBox(height: 8),
                DropdownButtonFormField<EmployeeWorkStatus>(
                  value: status,
                  decoration: const InputDecoration(labelText: 'Work Status'),
                  items: EmployeeWorkStatus.values
                      .map((s) => DropdownMenuItem(value: s, child: Text(s.displayName)))
                      .toList(),
                  onChanged: (v) => setDialogState(() => status = v!),
                ),
                const SizedBox(height: 8),
                TextField(controller: salCtrl, keyboardType: TextInputType.number, decoration: const InputDecoration(labelText: 'Monthly Salary ₹')),
                const SizedBox(height: 8),
                TextField(controller: shiftCtrl, decoration: const InputDecoration(labelText: 'Shift Timings')),
              ],
            ),
          ),
          actions: [
            TextButton(onPressed: () => Navigator.pop(ctx), child: const Text('Cancel')),
            ElevatedButton(
              onPressed: () {
                if (nameCtrl.text.trim().isEmpty) return;
                final emp = WorkshopEmployee(
                  id: existing?.id ?? 'emp_${DateTime.now().millisecondsSinceEpoch}',
                  workshopId: widget.workshopId,
                  name: nameCtrl.text.trim(),
                  phone: phoneCtrl.text.trim(),
                  email: emailCtrl.text.trim().isEmpty
                      ? '${nameCtrl.text.trim().toLowerCase().replaceAll(' ', '')}@workshop.nandhiapp.in'
                      : emailCtrl.text.trim(),
                  role: role,
                  monthlySalary: int.tryParse(salCtrl.text.trim()) ?? 22000,
                  commissionPercent: existing?.commissionPercent ?? 5.0,
                  status: status,
                  currentBay: existing?.currentBay,
                  jobsCompletedThisMonth: existing?.jobsCompletedThisMonth ?? 0,
                  efficiencyScore: existing?.efficiencyScore ?? 95,
                  skills: existing?.skills ?? const [],
                  joinedDate: existing?.joinedDate ?? DateFormat('dd MMM yyyy').format(DateTime.now()),
                  employeeId: existing?.employeeId ?? 'EMP-${DateTime.now().millisecond + 100}',
                  shift: shiftCtrl.text.trim().isEmpty ? 'General (9 AM - 6 PM)' : shiftCtrl.text.trim(),
                  leaveBalance: existing?.leaveBalance ?? 18,
                );
                if (existing == null) {
                  repo.addEmployee(emp);
                } else {
                  repo.updateEmployee(emp);
                }
                Navigator.pop(ctx);
                ScaffoldMessenger.of(context).showSnackBar(
                  SnackBar(content: Text(existing == null ? 'Added ${emp.name}' : 'Updated ${emp.name}')),
                );
              },
              child: Text(existing == null ? 'Add Staff' : 'Save Changes'),
            ),
          ],
        ),
      ),
    );
    nameCtrl.dispose();
    phoneCtrl.dispose();
    emailCtrl.dispose();
    salCtrl.dispose();
    shiftCtrl.dispose();
  }

  Future<void> _showApplyLeaveDialog(NandhiRepository repo, List<WorkshopEmployee> staff) async {
    if (staff.isEmpty) return;
    var emp = staff.first;
    final fromCtrl = TextEditingController(text: DateFormat('dd MMM yyyy').format(DateTime.now().add(const Duration(days: 1))));
    final toCtrl = TextEditingController(text: DateFormat('dd MMM yyyy').format(DateTime.now().add(const Duration(days: 1))));
    final reasonCtrl = TextEditingController();
    var leaveType = 'Casual Leave';

    await showDialog(
      context: context,
      builder: (ctx) => StatefulBuilder(
        builder: (ctx, setState) => AlertDialog(
          title: const Text('Apply Staff Leave'),
          content: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              DropdownButtonFormField<WorkshopEmployee>(
                value: emp,
                decoration: const InputDecoration(labelText: 'Employee'),
                items: staff.map((e) => DropdownMenuItem(value: e, child: Text(e.name))).toList(),
                onChanged: (v) => setState(() => emp = v!),
              ),
              const SizedBox(height: 8),
              DropdownButtonFormField<String>(
                value: leaveType,
                decoration: const InputDecoration(labelText: 'Leave Type'),
                items: const ['Casual Leave', 'Sick Leave', 'Paid Leave']
                    .map((t) => DropdownMenuItem(value: t, child: Text(t)))
                    .toList(),
                onChanged: (v) => setState(() => leaveType = v!),
              ),
              const SizedBox(height: 8),
              Row(
                children: [
                  Expanded(child: TextField(controller: fromCtrl, decoration: const InputDecoration(labelText: 'From'))),
                  const SizedBox(width: 8),
                  Expanded(child: TextField(controller: toCtrl, decoration: const InputDecoration(labelText: 'To'))),
                ],
              ),
              const SizedBox(height: 8),
              TextField(controller: reasonCtrl, decoration: const InputDecoration(labelText: 'Reason')),
            ],
          ),
          actions: [
            TextButton(onPressed: () => Navigator.pop(ctx), child: const Text('Cancel')),
            ElevatedButton(
              onPressed: () {
                repo.submitLeaveApplication(
                  LeaveApplication(
                    id: 'lv_${DateTime.now().millisecondsSinceEpoch}',
                    workshopId: widget.workshopId,
                    employeeId: emp.id,
                    employeeName: emp.name,
                    leaveType: leaveType,
                    startDate: fromCtrl.text.trim(),
                    endDate: toCtrl.text.trim(),
                    reason: reasonCtrl.text.trim().isEmpty ? 'Personal' : reasonCtrl.text.trim(),
                    appliedAt: 'Today',
                  ),
                );
                Navigator.pop(ctx);
              },
              child: const Text('Submit Leave'),
            ),
          ],
        ),
      ),
    );
    fromCtrl.dispose();
    toCtrl.dispose();
    reasonCtrl.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final repo = context.watch<NandhiRepository>();
    final ws = repo.workshops.where((w) => w.id == widget.workshopId).firstOrNull;
    if (ws == null || !ws.isActive || !ws.isProEnabled) {
      return Center(
        child: SingleChildScrollView(
          padding: const EdgeInsets.all(24),
          child: Card(
            elevation: 0,
            shape: RoundedRectangleBorder(
              borderRadius: BorderRadius.circular(18),
              side: BorderSide(color: const Color(0xFFD97706).withOpacity(0.5)),
            ),
            child: Padding(
              padding: const EdgeInsets.all(24),
              child: Column(
                mainAxisSize: MainAxisSize.min,
                children: [
                  Container(
                    width: 64,
                    height: 64,
                    decoration: const BoxDecoration(color: Color(0xFFFEF3C7), shape: BoxShape.circle),
                    child: const Icon(Icons.workspace_premium, color: Color(0xFFD97706), size: 32),
                  ),
                  const SizedBox(height: 14),
                  const Text(
                    'Nandhi PRO Version Required',
                    textAlign: TextAlign.center,
                    style: TextStyle(fontSize: 18, fontWeight: FontWeight.w800),
                  ),
                  const SizedBox(height: 8),
                  Text(
                    ws?.isActive == false
                        ? 'Your workshop account is inactive. Contact Platform Admin to reactivate your account and enable PRO features.'
                        : 'CRM Pro, ERP Floor, HRMS & My Shop are exclusive to PRO Version Workshop Partners. Ask Platform Admin to enable PRO Version Access for "${ws?.name ?? 'your workshop'}" inside Admin -> Workshops.',
                    textAlign: TextAlign.center,
                    style: const TextStyle(fontSize: 13, height: 1.4),
                  ),
                  const SizedBox(height: 16),
                  Container(
                    width: double.infinity,
                    padding: const EdgeInsets.all(12),
                    decoration: BoxDecoration(
                      color: Theme.of(context).colorScheme.surfaceContainerHighest,
                      borderRadius: BorderRadius.circular(12),
                    ),
                    child: const Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text('PRO Suite Includes:', style: TextStyle(fontWeight: FontWeight.w800, fontSize: 12.5)),
                        SizedBox(height: 6),
                        Text('• CRM Pro: Customers, Leads, Reminders & Feedback', style: TextStyle(fontSize: 12)),
                        Text('• ERP Floor: Bays, Job Cards, Inventory & P/L', style: TextStyle(fontSize: 12)),
                        Text('• HRMS: Staff Attendance & Leave Approvals', style: TextStyle(fontSize: 12)),
                        Text('• My Shop: Sell products directly to customers (with Admin Shop authorization)', style: TextStyle(fontSize: 12)),
                      ],
                    ),
                  ),
                ],
              ),
            ),
          ),
        ),
      );
    }

    final customers = repo.workshopCustomers.where((c) => c.workshopId == widget.workshopId).toList();
    final leads = repo.customerLeads.where((l) => l.workshopId == widget.workshopId).toList();
    final reminders = repo.reminderLeads.where((r) => r.workshopId == widget.workshopId).toList();
    final feedbacks = repo.feedbackRecords.where((f) => f.workshopId == widget.workshopId).toList();
    final bays = repo.workshopBays.where((b) => b.workshopId == widget.workshopId).toList();
    final jcs = repo.jobCards.where((j) => j.workshopId == widget.workshopId).toList();
    final unlinkedActiveBookings = repo.bookings
        .where((b) =>
            b.workshopId == widget.workshopId &&
            b.status.isOngoing &&
            !jcs.any((jc) =>
                jc.bookingId == b.id ||
                jc.id == b.jobCardId ||
                (b.vehicle.regNumber.isNotEmpty &&
                    jc.vehicleRegNumber.toLowerCase() == b.vehicle.regNumber.toLowerCase() &&
                    jc.stage.isActiveFloorStage)))
        .toList();
    final inv = repo.inventoryItems.where((p) => p.workshopId == widget.workshopId).toList();
    final expenses = repo.workshopExpenses.where((e) => e.workshopId == widget.workshopId).toList();
    final staff = repo.workshopEmployees.where((e) => e.workshopId == widget.workshopId).toList();
    final leaves = repo.leaveApplications.where((l) => l.workshopId == widget.workshopId).toList();

    final suiteTabs = [
      (0, 'CRM Pro', Icons.workspace_premium_outlined),
      (1, 'ERP Floor', Icons.precision_manufacturing_outlined),
      (2, 'HRMS', Icons.badge_outlined),
      (3, 'My Shop', Icons.storefront),
    ];

    return Column(
      children: [
        SingleChildScrollView(
          scrollDirection: Axis.horizontal,
          padding: const EdgeInsets.fromLTRB(16, 10, 16, 6),
          child: Row(
            children: suiteTabs.map((t) {
              final selected = _suiteTab == t.$1;
              return Padding(
                padding: const EdgeInsets.only(right: 8),
                child: ChoiceChip(
                  avatar: Icon(
                    t.$3,
                    size: 16,
                    color: selected ? Colors.white : NandhiColors.textSecondary,
                  ),
                  label: Text(
                    t.$2,
                    style: TextStyle(
                      fontWeight: FontWeight.w700,
                      fontSize: 12.5,
                      color: selected ? Colors.white : null,
                    ),
                  ),
                  selected: selected,
                  selectedColor: NandhiColors.primaryBlue,
                  onSelected: (_) => setState(() => _suiteTab = t.$1),
                ),
              );
            }).toList(),
          ),
        ),
        if (_suiteTab == 0)
          Expanded(
            child: Column(
              children: [
                SingleChildScrollView(
                  scrollDirection: Axis.horizontal,
                  padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 4),
                  child: Row(
                    children: [
                      ChoiceChip(label: Text('Customers (${customers.length})'), selected: _crmSub == 0, onSelected: (_) => setState(() => _crmSub = 0)),
                      const SizedBox(width: 6),
                      ChoiceChip(label: Text('Leads (${leads.length})'), selected: _crmSub == 1, onSelected: (_) => setState(() => _crmSub = 1)),
                      const SizedBox(width: 6),
                      ChoiceChip(label: Text('Reminders (${reminders.length})'), selected: _crmSub == 2, onSelected: (_) => setState(() => _crmSub = 2)),
                      const SizedBox(width: 6),
                      ChoiceChip(label: Text('Feedback (${feedbacks.length})'), selected: _crmSub == 3, onSelected: (_) => setState(() => _crmSub = 3)),
                    ],
                  ),
                ),
                Expanded(
                  child: ListView(
                    padding: const EdgeInsets.fromLTRB(16, 6, 16, 28),
                    children: [
                      if (_crmSub == 0) ...[
                        Align(
                          alignment: Alignment.centerRight,
                          child: ElevatedButton.icon(
                            onPressed: () => _showCustomerForm(repo),
                            icon: const Icon(Icons.person_add, size: 17),
                            label: const Text('Add Customer'),
                          ),
                        ),
                        const SizedBox(height: 8),
                        ...customers.map(
                          (c) => Card(
                            elevation: 0,
                            margin: const EdgeInsets.only(bottom: 8),
                            child: ListTile(
                              onTap: () => _showCustomer360(repo, c),
                              title: Text(c.name, style: const TextStyle(fontWeight: FontWeight.w800)),
                              subtitle: Text('${c.vehicles.join(', ')} • ₹${c.totalSpend} (${c.totalVisits} visits)'),
                              trailing: IconButton(
                                icon: const Icon(Icons.delete_outline, color: NandhiColors.errorRed),
                                onPressed: () => repo.deleteWorkshopCustomer(c.id),
                              ),
                            ),
                          ),
                        ),
                      ] else if (_crmSub == 1) ...[
                        Align(
                          alignment: Alignment.centerRight,
                          child: ElevatedButton.icon(
                            onPressed: () => _showLeadForm(repo),
                            icon: const Icon(Icons.add, size: 17),
                            label: const Text('New Lead'),
                          ),
                        ),
                        const SizedBox(height: 8),
                        ...leads.map(
                          (l) => Card(
                            elevation: 0,
                            margin: const EdgeInsets.only(bottom: 8),
                            child: Padding(
                              padding: const EdgeInsets.all(12),
                              child: Column(
                                crossAxisAlignment: CrossAxisAlignment.start,
                                children: [
                                  Row(
                                    children: [
                                      Expanded(
                                          child: Text('${l.customerName} • ${l.vehicleDescription}',
                                              style: const TextStyle(fontWeight: FontWeight.w800))),
                                      StatusBadge(text: l.stage.displayName, color: NandhiColors.primaryBlue),
                                    ],
                                  ),
                                  Text('${l.serviceRequested} • Quote ₹${l.estimatedQuote} (${l.leadSource})'),
                                  const SizedBox(height: 8),
                                  Wrap(
                                    spacing: 6,
                                    children: [
                                      if (l.stage != LeadStage.converted)
                                        ElevatedButton(
                                          onPressed: () {
                                            final b = repo.convertLeadToBooking(l.id);
                                            if (b != null) {
                                              Navigator.of(context).push(
                                                MaterialPageRoute(
                                                  builder: (_) => BookingDetailScreen(bookingId: b.id, isWorkshopStaff: true),
                                                ),
                                              );
                                            }
                                          },
                                          child: const Text('Convert to Booking'),
                                        ),
                                      OutlinedButton(
                                        onPressed: () => PlatformBridge.dialPhone(l.customerPhone),
                                        child: const Text('Call'),
                                      ),
                                      IconButton(
                                        tooltip: 'Edit Lead',
                                        onPressed: () => _showLeadForm(repo, existing: l),
                                        icon: const Icon(Icons.edit_outlined, size: 19),
                                      ),
                                      IconButton(
                                        tooltip: 'Delete Lead',
                                        onPressed: () => _confirmDelete(
                                          'Delete CRM Lead?',
                                          'Remove ${l.customerName} lead?',
                                          () => repo.deleteInquiryLead(l.id),
                                        ),
                                        icon: const Icon(Icons.delete_outline, size: 19, color: NandhiColors.errorRed),
                                      ),
                                    ],
                                  ),
                                ],
                              ),
                            ),
                          ),
                        ),
                      ] else if (_crmSub == 2) ...[
                        Align(
                          alignment: Alignment.centerRight,
                          child: ElevatedButton.icon(
                            onPressed: () => _showReminderForm(repo),
                            icon: const Icon(Icons.alarm_add, size: 17),
                            label: const Text('Schedule Reminder'),
                          ),
                        ),
                        const SizedBox(height: 8),
                        ...reminders.map(
                          (r) => Card(
                            elevation: 0,
                            margin: const EdgeInsets.only(bottom: 8),
                            child: ListTile(
                              title: Text('${r.customerName} • ${r.serviceType}',
                                  style: const TextStyle(fontWeight: FontWeight.w800)),
                              subtitle: Text('${r.vehicleName} • Due ${r.dueDate}'),
                              trailing: Wrap(
                                spacing: 0,
                                children: [
                                  IconButton(
                                    tooltip: 'Send WhatsApp',
                                    icon: const Icon(Icons.chat, color: NandhiColors.emeraldGreen),
                                    onPressed: () {
                                      PlatformBridge.openWhatsApp(
                                        phone: r.customerPhone,
                                        message: 'Reminder from NandhiApp: ${r.serviceType} due on ${r.dueDate} for your ${r.vehicleName}.',
                                      );
                                      repo.updateReminderLeadStatus(r.id, ReminderLeadStatus.contacted);
                                    },
                                  ),
                                  IconButton(
                                    tooltip: 'Call',
                                    icon: const Icon(Icons.call, color: NandhiColors.primaryBlue),
                                    onPressed: () => PlatformBridge.dialPhone(r.customerPhone),
                                  ),
                                  IconButton(
                                    tooltip: 'Edit Reminder',
                                    icon: const Icon(Icons.edit_outlined, size: 19),
                                    onPressed: () => _showReminderForm(repo, existing: r),
                                  ),
                                  IconButton(
                                    tooltip: 'Delete Reminder',
                                    icon: const Icon(Icons.delete_outline, size: 19, color: NandhiColors.errorRed),
                                    onPressed: () => _confirmDelete(
                                      'Delete Reminder?',
                                      'Remove reminder for ${r.customerName}?',
                                      () => repo.deleteReminderLead(r.id),
                                    ),
                                  ),
                                ],
                              ),
                            ),
                          ),
                        ),
                      ] else ...[
                        ...feedbacks.map(
                          (f) => Card(
                            elevation: 0,
                            margin: const EdgeInsets.only(bottom: 8),
                            child: Padding(
                              padding: const EdgeInsets.all(12),
                              child: Column(
                                crossAxisAlignment: CrossAxisAlignment.start,
                                children: [
                                  Row(
                                    children: [
                                      Expanded(
                                          child: Text('${f.customerName} (${f.serviceTaken})',
                                              style: const TextStyle(fontWeight: FontWeight.w800))),
                                      StatusBadge(
                                        text: 'Rating ${f.rating}/5',
                                        color: f.rating >= 4 ? NandhiColors.emeraldGreen : NandhiColors.accentOrange,
                                      ),
                                    ],
                                  ),
                                  const SizedBox(height: 4),
                                  Text(f.feedbackText),
                                  if (f.ownerReply.isNotEmpty)
                                    Padding(
                                      padding: const EdgeInsets.only(top: 6),
                                      child: Text('Reply: ${f.ownerReply}',
                                          style: const TextStyle(fontWeight: FontWeight.w700, fontSize: 12)),
                                    )
                                  else
                                    Align(
                                      alignment: Alignment.centerRight,
                                      child: TextButton(
                                        onPressed: () async {
                                          final ctrl = TextEditingController();
                                          await showDialog(
                                            context: context,
                                            builder: (ctx) => AlertDialog(
                                              title: const Text('Reply to Customer Feedback'),
                                              content: TextField(controller: ctrl, maxLines: 2),
                                              actions: [
                                                TextButton(onPressed: () => Navigator.pop(ctx), child: const Text('Cancel')),
                                                ElevatedButton(
                                                  onPressed: () {
                                                    if (ctrl.text.trim().isNotEmpty) {
                                                      repo.replyToFeedback(f.id, ctrl.text.trim());
                                                    }
                                                    Navigator.pop(ctx);
                                                  },
                                                  child: const Text('Post Reply'),
                                                ),
                                              ],
                                            ),
                                          );
                                          ctrl.dispose();
                                        },
                                        child: const Text('Reply'),
                                      ),
                                    ),
                                ],
                              ),
                            ),
                          ),
                        ),
                      ],
                    ],
                  ),
                ),
              ],
            ),
          )
        else if (_suiteTab == 1)
          Expanded(
            child: Column(
              children: [
                SingleChildScrollView(
                  scrollDirection: Axis.horizontal,
                  padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 4),
                  child: Row(
                    children: [
                      ChoiceChip(label: Text('Bays (${bays.length})'), selected: _erpSub == 0, onSelected: (_) => setState(() => _erpSub = 0)),
                      const SizedBox(width: 6),
                      ChoiceChip(
                        label: Text('Job Cards (${jcs.length + unlinkedActiveBookings.length})'),
                        selected: _erpSub == 1,
                        onSelected: (_) => setState(() => _erpSub = 1),
                      ),
                      const SizedBox(width: 6),
                      ChoiceChip(label: Text('Spares & POs (${inv.length})'), selected: _erpSub == 2, onSelected: (_) => setState(() => _erpSub = 2)),
                      const SizedBox(width: 6),
                      ChoiceChip(label: Text('P/L Expenses (${expenses.length})'), selected: _erpSub == 3, onSelected: (_) => setState(() => _erpSub = 3)),
                    ],
                  ),
                ),
                Expanded(
                  child: ListView(
                    padding: const EdgeInsets.fromLTRB(16, 6, 16, 28),
                    children: [
                      if (_erpSub == 0) ...[
                        Align(
                          alignment: Alignment.centerRight,
                          child: ElevatedButton.icon(
                            onPressed: () => _showBayForm(repo, bays.length + 1),
                            icon: const Icon(Icons.add, size: 17),
                            label: const Text('Add Service Bay'),
                          ),
                        ),
                        const SizedBox(height: 8),
                        ...bays.map((b) {
                          final busy = b.isEffectivelyOccupied(jcs);
                          final matchedJc = jcs.where((jc) => jc.stage.isActiveFloorStage && b.matchesJobCard(jc)).firstOrNull;
                          final jobLabel = b.currentJobCardNumber ?? matchedJc?.jobCardNumber ?? 'Active Job';
                          final regLabel = b.currentVehicleReg ?? matchedJc?.vehicleRegNumber ?? '';
                          final techLabel = b.assignedTechnicianName ?? matchedJc?.assignedTechnician ?? '';
                          return Card(
                            elevation: 0,
                            margin: const EdgeInsets.only(bottom: 10),
                            shape: RoundedRectangleBorder(
                              borderRadius: BorderRadius.circular(14),
                              side: BorderSide(
                                color: busy
                                    ? NandhiColors.accentOrange.withOpacity(0.45)
                                    : NandhiColors.emeraldGreen.withOpacity(0.45),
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
                                        Icons.garage_outlined,
                                        size: 20,
                                        color: busy ? NandhiColors.accentOrange : NandhiColors.emeraldGreen,
                                      ),
                                      const SizedBox(width: 8),
                                      Expanded(
                                        child: Text(b.name, style: const TextStyle(fontWeight: FontWeight.w800, fontSize: 15)),
                                      ),
                                      StatusBadge(
                                        text: busy ? 'Occupied' : 'Available',
                                        color: busy ? NandhiColors.accentOrange : NandhiColors.emeraldGreen,
                                      ),
                                      IconButton(
                                        tooltip: 'Edit Bay',
                                        visualDensity: VisualDensity.compact,
                                        onPressed: () => _showBayForm(repo, b.bayNumber, existing: b),
                                        icon: const Icon(Icons.edit_outlined, size: 18),
                                      ),
                                      if (!busy)
                                        IconButton(
                                          tooltip: 'Delete Bay',
                                          visualDensity: VisualDensity.compact,
                                          onPressed: () => _confirmDelete(
                                            'Delete ${b.name}?',
                                            'Remove this service bay from workshop floor?',
                                            () => repo.deleteWorkshopBay(b.id),
                                          ),
                                          icon: const Icon(Icons.delete_outline, size: 18, color: NandhiColors.errorRed),
                                        ),
                                    ],
                                  ),
                                  const SizedBox(height: 6),
                                  Text(
                                    busy
                                        ? '$jobLabel${regLabel.isNotEmpty ? ' • $regLabel' : ''}${techLabel.isNotEmpty ? ' • Tech: $techLabel' : ''}'
                                        : 'Free & Ready for Allocation',
                                    style: TextStyle(
                                      fontSize: 13,
                                      color: Theme.of(context).colorScheme.onSurfaceVariant,
                                      fontWeight: busy ? FontWeight.w600 : FontWeight.w400,
                                    ),
                                  ),
                                  const SizedBox(height: 12),
                                  Row(
                                    children: [
                                      if (busy && matchedJc != null) ...[
                                        Expanded(
                                          child: OutlinedButton.icon(
                                            onPressed: () => Navigator.of(context).push(
                                              MaterialPageRoute(
                                                builder: (_) => JobCardDetailScreen(
                                                  workshopId: widget.workshopId,
                                                  jobCardId: matchedJc.id,
                                                ),
                                              ),
                                            ),
                                            icon: const Icon(Icons.assignment_outlined, size: 16),
                                            label: const Text('Open Job Card'),
                                          ),
                                        ),
                                        const SizedBox(width: 8),
                                      ],
                                      Expanded(
                                        child: busy
                                            ? ElevatedButton.icon(
                                                style: ElevatedButton.styleFrom(
                                                  backgroundColor: NandhiColors.accentOrange,
                                                  foregroundColor: Colors.white,
                                                ),
                                                onPressed: () {
                                                  repo.releaseBay(b.id);
                                                  ScaffoldMessenger.of(context).hideCurrentSnackBar();
                                                  ScaffoldMessenger.of(context).showSnackBar(
                                                    SnackBar(content: Text('${b.name} released and ready for allocation')),
                                                  );
                                                },
                                                icon: const Icon(Icons.lock_open_outlined, size: 16),
                                                label: const Text('Release Bay'),
                                              )
                                            : ElevatedButton.icon(
                                                style: ElevatedButton.styleFrom(
                                                  backgroundColor: NandhiColors.nandhiRed,
                                                  foregroundColor: Colors.white,
                                                ),
                                                onPressed: () => _showAllocateBayDialog(repo, b, jcs),
                                                icon: const Icon(Icons.directions_car_outlined, size: 16),
                                                label: const Text('Allocate Bay'),
                                              ),
                                      ),
                                    ],
                                  ),
                                ],
                              ),
                            ),
                          );
                        }),
                      ] else if (_erpSub == 1) ...[
                        Align(
                          alignment: Alignment.centerRight,
                          child: ElevatedButton.icon(
                            onPressed: () => _showWalkInJobCardDialog(repo, bays),
                            icon: const Icon(Icons.add, size: 17),
                            label: const Text('Open Walk-In Job Card'),
                          ),
                        ),
                        const SizedBox(height: 8),
                        if (unlinkedActiveBookings.isNotEmpty) ...[
                          Padding(
                            padding: const EdgeInsets.only(bottom: 8),
                            child: Row(
                              children: [
                                const Icon(Icons.event_available, size: 16, color: NandhiColors.primaryBlue),
                                const SizedBox(width: 6),
                                Expanded(
                                  child: Text(
                                    'Active Workshop Jobs (${unlinkedActiveBookings.length})',
                                    style: const TextStyle(
                                      fontWeight: FontWeight.w800,
                                      fontSize: 13.5,
                                      color: NandhiColors.primaryBlue,
                                    ),
                                  ),
                                ),
                                Text(
                                  'Synced from Jobs tab',
                                  style: TextStyle(fontSize: 11, color: Theme.of(context).colorScheme.onSurfaceVariant),
                                ),
                              ],
                            ),
                          ),
                          ...unlinkedActiveBookings.map(
                            (b) => Card(
                              elevation: 0,
                              margin: const EdgeInsets.only(bottom: 10),
                              shape: RoundedRectangleBorder(
                                borderRadius: BorderRadius.circular(14),
                                side: BorderSide(color: NandhiColors.primaryBlue.withOpacity(0.35)),
                              ),
                              child: Padding(
                                padding: const EdgeInsets.all(14),
                                child: Column(
                                  crossAxisAlignment: CrossAxisAlignment.start,
                                  children: [
                                    Row(
                                      children: [
                                        Expanded(
                                          child: Text(
                                            '#${b.bookingNumber} • ${b.customerName}',
                                            style: const TextStyle(fontWeight: FontWeight.w800, fontSize: 14),
                                          ),
                                        ),
                                        StatusBadge(text: b.status.display, color: NandhiColors.accentOrange),
                                      ],
                                    ),
                                    const SizedBox(height: 6),
                                    Row(
                                      children: [
                                        HsrpNumberPlate(regNumber: b.vehicle.regNumber),
                                        const SizedBox(width: 8),
                                        Expanded(child: Text('${b.vehicle.make} ${b.vehicle.model}')),
                                        Text('₹${b.totalAmount}',
                                            style: const TextStyle(fontWeight: FontWeight.w900, color: NandhiColors.primaryBlue)),
                                      ],
                                    ),
                                    const SizedBox(height: 4),
                                    Text(
                                      'Services: ${b.services.map((s) => s.name).join(', ')}',
                                      style: TextStyle(fontSize: 12, color: Theme.of(context).colorScheme.onSurfaceVariant),
                                    ),
                                    const SizedBox(height: 10),
                                    SizedBox(
                                      width: double.infinity,
                                      child: ElevatedButton.icon(
                                        style: ElevatedButton.styleFrom(
                                          backgroundColor: NandhiColors.nandhiRed,
                                          foregroundColor: Colors.white,
                                        ),
                                        onPressed: () {
                                          final jc = repo.ensureJobCardForBooking(b);
                                          Navigator.of(context).push(
                                            MaterialPageRoute(
                                              builder: (_) => JobCardDetailScreen(
                                                workshopId: widget.workshopId,
                                                jobCardId: jc.id,
                                              ),
                                            ),
                                          );
                                        },
                                        icon: const Icon(Icons.assignment_turned_in_outlined, size: 16),
                                        label: const Text('Open Live Job Card'),
                                      ),
                                    ),
                                  ],
                                ),
                              ),
                            ),
                          ),
                        ],
                        ...jcs.map(
                          (jc) => Card(
                            elevation: 0,
                            margin: const EdgeInsets.only(bottom: 10),
                            shape: RoundedRectangleBorder(
                              borderRadius: BorderRadius.circular(14),
                              side: BorderSide(color: Theme.of(context).dividerColor),
                            ),
                            child: InkWell(
                              borderRadius: BorderRadius.circular(14),
                              onTap: () => Navigator.of(context).push(
                                MaterialPageRoute(
                                  builder: (_) => JobCardDetailScreen(
                                    workshopId: widget.workshopId,
                                    jobCardId: jc.id,
                                  ),
                                ),
                              ),
                              child: Padding(
                                padding: const EdgeInsets.all(14),
                                child: Column(
                                  crossAxisAlignment: CrossAxisAlignment.start,
                                  children: [
                                    Row(
                                      children: [
                                        Expanded(
                                          child: Text(
                                            '${jc.jobCardNumber} • ${jc.vehicleRegNumber}',
                                            style: const TextStyle(fontWeight: FontWeight.w800, fontSize: 14.5),
                                          ),
                                        ),
                                        StatusBadge(text: jc.stage.displayName, color: NandhiColors.primaryBlue),
                                      ],
                                    ),
                                    const SizedBox(height: 6),
                                    Text(
                                      '${jc.customerName} • ${jc.vehicleMakeModel}',
                                      style: const TextStyle(fontWeight: FontWeight.w600, fontSize: 13),
                                    ),
                                    Text(
                                      'Bay: ${jc.assignedBay.isEmpty ? "Unassigned" : jc.assignedBay} • Tech: ${jc.assignedTechnician.isEmpty ? "Unassigned" : jc.assignedTechnician}',
                                      style: TextStyle(fontSize: 12, color: Theme.of(context).colorScheme.onSurfaceVariant),
                                    ),
                                    const SizedBox(height: 6),
                                    Row(
                                      children: [
                                        Expanded(
                                          child: Text(
                                            'Spares: ${jc.partsUsed.length} • Labour: ${jc.laborItems.length} • Est ₹${jc.calculatedTotalCost}',
                                            style: const TextStyle(fontWeight: FontWeight.w700, fontSize: 12.5, color: NandhiColors.emeraldGreen),
                                          ),
                                        ),
                                        IconButton(
                                          tooltip: 'Edit Job Card',
                                          icon: const Icon(Icons.edit_outlined, size: 20, color: NandhiColors.primaryBlue),
                                          onPressed: () => _showEditJobCardDialog(repo, jc),
                                        ),
                                        const Icon(Icons.chevron_right),
                                      ],
                                    ),
                                  ],
                                ),
                              ),
                            ),
                          ),
                        ),
                      ] else if (_erpSub == 2) ...[
                        Wrap(
                          spacing: 8,
                          runSpacing: 6,
                          children: [
                            ElevatedButton.icon(
                              onPressed: () => _showAddOrEditPartDialog(repo),
                              icon: const Icon(Icons.add, size: 17),
                              label: const Text('Add Part'),
                            ),
                            OutlinedButton.icon(
                              onPressed: () => _showSupplierOrPoDialog(repo, isPo: false),
                              icon: const Icon(Icons.business, size: 17),
                              label: const Text('Add Supplier'),
                            ),
                            OutlinedButton.icon(
                              onPressed: () => _showSupplierOrPoDialog(repo, isPo: true),
                              icon: const Icon(Icons.shopping_cart_checkout, size: 17),
                              label: const Text('New PO'),
                            ),
                          ],
                        ),
                        const SizedBox(height: 10),
                        ...inv.map(
                          (p) => Card(
                            elevation: 0,
                            margin: const EdgeInsets.only(bottom: 8),
                            child: Padding(
                              padding: const EdgeInsets.fromLTRB(12, 10, 8, 6),
                              child: Column(
                                crossAxisAlignment: CrossAxisAlignment.start,
                                children: [
                                  Row(
                                    children: [
                                      Expanded(
                                        child: Column(
                                          crossAxisAlignment: CrossAxisAlignment.start,
                                          children: [
                                            Text(p.name, style: const TextStyle(fontWeight: FontWeight.w800)),
                                            Text(
                                              'SKU: ${p.partNumber} • Cost ₹${p.costPrice} • Sell ₹${p.sellingPrice} • Stock: ${p.stockQuantity}',
                                              style: TextStyle(fontSize: 12, color: Theme.of(context).colorScheme.onSurfaceVariant),
                                            ),
                                          ],
                                        ),
                                      ),
                                      IconButton(
                                        tooltip: 'Decrease Stock',
                                        onPressed: () => repo.adjustPartStock(p.id, -1, reason: 'Floor Issue'),
                                        icon: const Icon(Icons.remove_circle_outline),
                                      ),
                                      IconButton(
                                        tooltip: 'Increase Stock',
                                        onPressed: () => repo.adjustPartStock(p.id, 1, reason: 'Manual Restock'),
                                        icon: const Icon(Icons.add_circle_outline, color: NandhiColors.primaryBlue),
                                      ),
                                    ],
                                  ),
                                  Row(
                                    mainAxisAlignment: MainAxisAlignment.end,
                                    children: [
                                      TextButton.icon(
                                        onPressed: () => _showPartDetailDialog(p),
                                        icon: const Icon(Icons.visibility_outlined, size: 16),
                                        label: const Text('View'),
                                      ),
                                      TextButton.icon(
                                        onPressed: () => _showAddOrEditPartDialog(repo, existing: p),
                                        icon: const Icon(Icons.edit_outlined, size: 16),
                                        label: const Text('Edit'),
                                      ),
                                      TextButton.icon(
                                        onPressed: () => _confirmDelete(
                                          'Delete ${p.name}?',
                                          'Remove this spare part from workshop inventory?',
                                          () => repo.deleteInventoryPart(p.id),
                                        ),
                                        icon: const Icon(Icons.delete_outline, size: 16, color: NandhiColors.errorRed),
                                        label: const Text('Delete', style: TextStyle(color: NandhiColors.errorRed)),
                                      ),
                                    ],
                                  ),
                                ],
                              ),
                            ),
                          ),
                        ),
                        if (repo.suppliers.where((s) => s.workshopId == widget.workshopId).isNotEmpty) ...[
                          const Divider(height: 22),
                          const Text('OEM Suppliers', style: TextStyle(fontWeight: FontWeight.w800)),
                          const SizedBox(height: 6),
                          ...repo.suppliers.where((s) => s.workshopId == widget.workshopId).map(
                                (s) => Card(
                                  elevation: 0,
                                  margin: const EdgeInsets.only(bottom: 8),
                                  child: ListTile(
                                    title: Text(s.name, style: const TextStyle(fontWeight: FontWeight.w700)),
                                    subtitle: Text('${s.phone} • ${s.city}${s.gstNumber.isNotEmpty ? ' • GST: ${s.gstNumber}' : ''}'),
                                    trailing: Row(
                                      mainAxisSize: MainAxisSize.min,
                                      children: [
                                        IconButton(
                                          tooltip: 'Edit Supplier',
                                          icon: const Icon(Icons.edit_outlined, size: 19),
                                          onPressed: () => _showSupplierOrPoDialog(repo, isPo: false, existingSupplier: s),
                                        ),
                                        IconButton(
                                          tooltip: 'Delete Supplier',
                                          icon: const Icon(Icons.delete_outline, size: 19, color: NandhiColors.errorRed),
                                          onPressed: () => _confirmDelete(
                                            'Delete ${s.name}?',
                                            'Remove this supplier from your OEM directory?',
                                            () => repo.deleteSupplier(s.id),
                                          ),
                                        ),
                                      ],
                                    ),
                                  ),
                                ),
                              ),
                        ],
                        if (repo.purchaseOrders.where((po) => po.workshopId == widget.workshopId).isNotEmpty) ...[
                          const Divider(height: 22),
                          const Text('Purchase Orders', style: TextStyle(fontWeight: FontWeight.w800)),
                          const SizedBox(height: 6),
                          ...repo.purchaseOrders.where((po) => po.workshopId == widget.workshopId).map(
                                (po) => Card(
                                  elevation: 0,
                                  margin: const EdgeInsets.only(bottom: 8),
                                  child: Padding(
                                    padding: const EdgeInsets.fromLTRB(12, 10, 8, 6),
                                    child: Column(
                                      crossAxisAlignment: CrossAxisAlignment.start,
                                      children: [
                                        Row(
                                          children: [
                                            Expanded(
                                              child: Text('${po.poNumber} • ${po.supplierName}',
                                                  style: const TextStyle(fontWeight: FontWeight.w700)),
                                            ),
                                            StatusBadge(
                                              text: po.status,
                                              color: po.status == 'Received'
                                                  ? NandhiColors.emeraldGreen
                                                  : (po.status == 'Cancelled'
                                                      ? NandhiColors.errorRed
                                                      : NandhiColors.accentOrange),
                                            ),
                                          ],
                                        ),
                                        const SizedBox(height: 4),
                                        Text('${po.itemsSummary} • ₹${po.totalAmount} • ${po.createdAt}',
                                            style: TextStyle(fontSize: 12, color: Theme.of(context).colorScheme.onSurfaceVariant)),
                                        Row(
                                          mainAxisAlignment: MainAxisAlignment.end,
                                          children: [
                                            if (po.status != 'Received')
                                              TextButton(
                                                onPressed: () => repo.markPurchaseOrderReceived(po.id),
                                                child: const Text('Mark Received'),
                                              ),
                                            TextButton.icon(
                                              onPressed: () => _showSupplierOrPoDialog(repo, isPo: true, existingPo: po),
                                              icon: const Icon(Icons.edit_outlined, size: 16),
                                              label: const Text('Edit'),
                                            ),
                                            TextButton.icon(
                                              onPressed: () => _confirmDelete(
                                                'Delete ${po.poNumber}?',
                                                'Remove this Purchase Order permanently?',
                                                () => repo.deletePurchaseOrder(po.id),
                                              ),
                                              icon: const Icon(Icons.delete_outline, size: 16, color: NandhiColors.errorRed),
                                              label: const Text('Delete', style: TextStyle(color: NandhiColors.errorRed)),
                                            ),
                                          ],
                                        ),
                                      ],
                                    ),
                                  ),
                                ),
                              ),
                        ],
                      ] else ...[
                        Row(
                          mainAxisAlignment: MainAxisAlignment.spaceBetween,
                          children: [
                            Text(
                              'Total Expenses: ₹${expenses.fold<int>(0, (s, e) => s + e.amount)}',
                              style: const TextStyle(fontWeight: FontWeight.w800, color: NandhiColors.errorRed),
                            ),
                            ElevatedButton.icon(
                              onPressed: () => _showExpenseDialog(repo),
                              icon: const Icon(Icons.add, size: 17),
                              label: const Text('Record Expense'),
                            ),
                          ],
                        ),
                        const SizedBox(height: 8),
                        ...expenses.map(
                          (e) => Card(
                            elevation: 0,
                            margin: const EdgeInsets.only(bottom: 8),
                            child: Padding(
                              padding: const EdgeInsets.fromLTRB(12, 10, 8, 4),
                              child: Column(
                                crossAxisAlignment: CrossAxisAlignment.start,
                                children: [
                                  Row(
                                    children: [
                                      Expanded(
                                        child: Column(
                                          crossAxisAlignment: CrossAxisAlignment.start,
                                          children: [
                                            Text(e.title, style: const TextStyle(fontWeight: FontWeight.w800)),
                                            Text('${e.category} • ${e.date} • ${e.paymentMethod}',
                                                style: TextStyle(fontSize: 12, color: Theme.of(context).colorScheme.onSurfaceVariant)),
                                          ],
                                        ),
                                      ),
                                      Text('-₹${e.amount}',
                                          style: const TextStyle(fontWeight: FontWeight.w900, color: NandhiColors.errorRed, fontSize: 15)),
                                    ],
                                  ),
                                  Row(
                                    mainAxisAlignment: MainAxisAlignment.end,
                                    children: [
                                      TextButton.icon(
                                        onPressed: () => _showExpenseDetailDialog(e),
                                        icon: const Icon(Icons.visibility_outlined, size: 16),
                                        label: const Text('View'),
                                      ),
                                      TextButton.icon(
                                        onPressed: () => _showExpenseDialog(repo, existing: e),
                                        icon: const Icon(Icons.edit_outlined, size: 16),
                                        label: const Text('Edit'),
                                      ),
                                      TextButton.icon(
                                        onPressed: () => _confirmDelete(
                                          'Delete Expense?',
                                          'Remove "${e.title}" (₹${e.amount}) from P/L expenses?',
                                          () => repo.deleteWorkshopExpense(e.id),
                                        ),
                                        icon: const Icon(Icons.delete_outline, size: 16, color: NandhiColors.errorRed),
                                        label: const Text('Delete', style: TextStyle(color: NandhiColors.errorRed)),
                                      ),
                                    ],
                                  ),
                                ],
                              ),
                            ),
                          ),
                        ),
                      ],
                    ],
                  ),
                ),
              ],
            ),
          )
        else if (_suiteTab == 2)
          Expanded(
            child: Column(
              children: [
                Padding(
                  padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 4),
                  child: Row(
                    children: [
                      ChoiceChip(label: Text('Staff & Attendance (${staff.length})'), selected: _hrmsSub == 0, onSelected: (_) => setState(() => _hrmsSub = 0)),
                      const SizedBox(width: 8),
                      ChoiceChip(label: Text('Leaves (${leaves.length})'), selected: _hrmsSub == 1, onSelected: (_) => setState(() => _hrmsSub = 1)),
                    ],
                  ),
                ),
                Expanded(
                  child: ListView(
                    padding: const EdgeInsets.fromLTRB(16, 6, 16, 28),
                    children: [
                      if (_hrmsSub == 0) ...[
                        Align(
                          alignment: Alignment.centerRight,
                          child: ElevatedButton.icon(
                            onPressed: () => _showAddOrEditEmployeeDialog(repo),
                            icon: const Icon(Icons.person_add, size: 17),
                            label: const Text('Add Staff'),
                          ),
                        ),
                        const SizedBox(height: 8),
                        ...staff.map(
                          (e) => Card(
                            elevation: 0,
                            margin: const EdgeInsets.only(bottom: 8),
                            child: Padding(
                              padding: const EdgeInsets.fromLTRB(12, 10, 8, 4),
                              child: Column(
                                crossAxisAlignment: CrossAxisAlignment.start,
                                children: [
                                  Row(
                                    children: [
                                      Expanded(
                                        child: Column(
                                          crossAxisAlignment: CrossAxisAlignment.start,
                                          children: [
                                            Text('${e.name} • ${e.role.displayName}',
                                                style: const TextStyle(fontWeight: FontWeight.w800)),
                                            Text('Salary ₹${e.monthlySalary} • ${e.status.displayName} • ${e.phone}',
                                                style: TextStyle(fontSize: 12, color: Theme.of(context).colorScheme.onSurfaceVariant)),
                                          ],
                                        ),
                                      ),
                                      ElevatedButton(
                                        onPressed: () => repo.toggleAttendanceCheckInOut(e),
                                        child: Text(e.status == EmployeeWorkStatus.onDuty ? 'Check Out' : 'Check In'),
                                      ),
                                    ],
                                  ),
                                  Row(
                                    mainAxisAlignment: MainAxisAlignment.end,
                                    children: [
                                      TextButton.icon(
                                        onPressed: () => _showEmployeeDetailDialog(e),
                                        icon: const Icon(Icons.visibility_outlined, size: 16),
                                        label: const Text('View'),
                                      ),
                                      TextButton.icon(
                                        onPressed: () => _showAddOrEditEmployeeDialog(repo, existing: e),
                                        icon: const Icon(Icons.edit_outlined, size: 16),
                                        label: const Text('Edit'),
                                      ),
                                      TextButton.icon(
                                        onPressed: () => _confirmDelete(
                                          'Delete ${e.name}?',
                                          'Remove ${e.name} (${e.role.displayName}) from workshop staff?',
                                          () => repo.deleteEmployee(e.id),
                                        ),
                                        icon: const Icon(Icons.delete_outline, size: 16, color: NandhiColors.errorRed),
                                        label: const Text('Delete', style: TextStyle(color: NandhiColors.errorRed)),
                                      ),
                                    ],
                                  ),
                                ],
                              ),
                            ),
                          ),
                        ),
                      ] else ...[
                        Align(
                          alignment: Alignment.centerRight,
                          child: ElevatedButton.icon(
                            onPressed: () => _showApplyLeaveDialog(repo, staff),
                            icon: const Icon(Icons.event_note, size: 17),
                            label: const Text('Apply Leave'),
                          ),
                        ),
                        const SizedBox(height: 8),
                        ...leaves.map(
                          (l) => Card(
                            elevation: 0,
                            margin: const EdgeInsets.only(bottom: 8),
                            child: Padding(
                              padding: const EdgeInsets.all(12),
                              child: Column(
                                crossAxisAlignment: CrossAxisAlignment.start,
                                children: [
                                  Row(
                                    children: [
                                      Expanded(
                                        child: Text('${l.employeeName} (${l.leaveType})',
                                            style: const TextStyle(fontWeight: FontWeight.w800)),
                                      ),
                                      StatusBadge(
                                        text: l.status.display,
                                        color: l.status == ApprovalStatus.approved
                                            ? NandhiColors.emeraldGreen
                                            : (l.status == ApprovalStatus.rejected
                                                ? NandhiColors.errorRed
                                                : NandhiColors.accentOrange),
                                      ),
                                    ],
                                  ),
                                  Text('${l.startDate} to ${l.endDate} • ${l.reason}'),
                                  if (l.status == ApprovalStatus.pending)
                                    Row(
                                      mainAxisAlignment: MainAxisAlignment.end,
                                      children: [
                                        TextButton(
                                          onPressed: () => repo.reviewLeaveApplication(l.id, false),
                                          child: const Text('Reject', style: TextStyle(color: NandhiColors.errorRed)),
                                        ),
                                        ElevatedButton(
                                          onPressed: () => repo.reviewLeaveApplication(l.id, true),
                                          child: const Text('Approve'),
                                        ),
                                      ],
                                    ),
                                ],
                              ),
                            ),
                          ),
                        ),
                      ],
                    ],
                  ),
                ),
              ],
            ),
          )
        else
          Expanded(
            child: WorkshopShopScreen(workshopId: widget.workshopId),
          ),
      ],
    );
  }
}
