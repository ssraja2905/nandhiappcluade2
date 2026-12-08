import 'package:flutter/material.dart';
import 'package:intl/intl.dart';
import 'package:provider/provider.dart';
import '../../models/models.dart';
import '../../repository/nandhi_repository.dart';
import '../../theme/nandhi_theme.dart';
import '../../utils/booking_invoice_pdf_generator.dart';
import '../../utils/job_card_pdf_generator.dart';
import '../../utils/platform_bridge.dart';
import '../../viewmodels/app_viewmodel.dart';
import '../../widgets/brand_widgets.dart';

class BookingDetailScreen extends StatelessWidget {
  final String bookingId;
  final bool isWorkshopStaff;

  const BookingDetailScreen({
    super.key,
    required this.bookingId,
    this.isWorkshopStaff = false,
  });

  Future<void> _showCancelDialog(BuildContext context, AppViewModel appVm, Booking b) async {
    final remarksCtrl = TextEditingController();
    await showDialog(
      context: context,
      builder: (ctx) => AlertDialog(
        title: Text('Cancel Booking #${b.bookingNumber}?'),
        content: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            const Text('Please enter cancellation remarks. You will have 4 seconds to revert after cancelling.'),
            const SizedBox(height: 12),
            TextField(
              controller: remarksCtrl,
              maxLines: 3,
              decoration: const InputDecoration(
                labelText: 'Cancellation Remarks',
                hintText: 'e.g. Customer requested reschedule',
              ),
            ),
          ],
        ),
        actions: [
          TextButton(onPressed: () => Navigator.pop(ctx), child: const Text('Keep Booking')),
          ElevatedButton(
            style: ElevatedButton.styleFrom(backgroundColor: NandhiColors.errorRed),
            onPressed: () {
              final remark = remarksCtrl.text.trim().isEmpty
                  ? (isWorkshopStaff ? 'Cancelled by workshop' : 'Cancelled by customer')
                  : remarksCtrl.text.trim();
              Navigator.pop(ctx);
              appVm.cancelBookingWithCountdown(b.id, remark);
            },
            child: const Text('Confirm Cancellation'),
          ),
        ],
      ),
    );
    remarksCtrl.dispose();
  }

  Future<void> _showRescheduleDialog(BuildContext context, NandhiRepository repo, Booking b, Workshop? ws) async {
    var selectedDate = DateFormat('dd MMM yyyy').format(DateTime.now().add(const Duration(days: 1)));
    final slots = ws?.enabledTimeSlots ?? const ['10:00 AM - 11:00 AM', '02:00 PM - 03:00 PM'];
    var selectedSlot = slots.first;
    final dateOptions = List.generate(
      5,
      (i) => DateFormat('dd MMM yyyy').format(DateTime.now().add(Duration(days: i))),
    );

    await showDialog(
      context: context,
      builder: (ctx) => StatefulBuilder(
        builder: (ctx, setState) => AlertDialog(
          title: const Text('Reschedule Slot'),
          content: Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              DropdownButtonFormField<String>(
                value: selectedDate,
                decoration: const InputDecoration(labelText: 'New Date'),
                items: dateOptions.map((d) => DropdownMenuItem(value: d, child: Text(d))).toList(),
                onChanged: (v) => setState(() => selectedDate = v!),
              ),
              const SizedBox(height: 12),
              DropdownButtonFormField<String>(
                value: selectedSlot,
                decoration: const InputDecoration(labelText: 'New Time Slot'),
                items: slots.map((s) => DropdownMenuItem(value: s, child: Text(s))).toList(),
                onChanged: (v) => setState(() => selectedSlot = v!),
              ),
            ],
          ),
          actions: [
            TextButton(onPressed: () => Navigator.pop(ctx), child: const Text('Cancel')),
            ElevatedButton(
              onPressed: () {
                repo.rescheduleBooking(b.id, selectedDate, selectedSlot);
                Navigator.pop(ctx);
                ScaffoldMessenger.of(context).showSnackBar(
                  SnackBar(content: Text('Rescheduled to $selectedDate • $selectedSlot')),
                );
              },
              child: const Text('Update Slot'),
            ),
          ],
        ),
      ),
    );
  }

  Future<void> _showPayBookingModal(BuildContext context, NandhiRepository repo, Booking b) async {
    final apps = await PlatformBridge.queryAvailableUpiApps();
    if (!context.mounted) return;
    final chosen = await showModalBottomSheet<String>(
      context: context,
      showDragHandle: true,
      builder: (ctx) => Padding(
        padding: const EdgeInsets.fromLTRB(16, 0, 16, 20),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text('Settle ₹${b.totalAmount}', style: const TextStyle(fontSize: 17, fontWeight: FontWeight.w800)),
            const SizedBox(height: 8),
            ...apps.map(
              (a) => ListTile(
                leading: const Icon(Icons.account_balance_wallet, color: NandhiColors.primaryBlue),
                title: Text(a.appName, style: const TextStyle(fontWeight: FontWeight.w700)),
                subtitle: Text(a.subtitle),
                onTap: () async {
                  await PlatformBridge.launchUpiPayment(
                    app: a,
                    payeeVpa: NandhiRepository.platformUpiId,
                    payeeName: b.workshopName,
                    amount: b.totalAmount.toDouble(),
                    note: 'Booking ${b.bookingNumber}',
                    txnRef: 'NANB${DateTime.now().millisecondsSinceEpoch}',
                  );
                  if (ctx.mounted) Navigator.pop(ctx, 'UPI (${a.appName})');
                },
              ),
            ),
            ListTile(
              leading: const Icon(Icons.credit_card, color: NandhiColors.emeraldGreen),
              title: const Text('Card / Razorpay Online', style: TextStyle(fontWeight: FontWeight.w700)),
              onTap: () => Navigator.pop(ctx, 'Razorpay Online'),
            ),
          ],
        ),
      ),
    );
    if (chosen != null) {
      repo.markBookingPaid(b.id, chosen);
      if (context.mounted) {
        ScaffoldMessenger.of(context).showSnackBar(
          SnackBar(content: Text('Payment confirmed via $chosen!')),
        );
      }
    }
  }

  Future<void> _showStaffRecordPaymentDialog(BuildContext context, NandhiRepository repo, Booking b) async {
    var selectedMethod = 'Cash Received at Workshop Counter';
    final methods = [
      'Cash Received at Workshop Counter',
      'Credit / Debit Card (POS)',
      'Direct UPI / Bank Transfer',
    ];
    await showDialog(
      context: context,
      builder: (ctx) => StatefulBuilder(
        builder: (ctx, setState) => AlertDialog(
          title: const Text('Record Customer Payment'),
          content: Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text('Amount Due: ₹${b.totalAmount}',
                  style: const TextStyle(fontSize: 16, fontWeight: FontWeight.w900, color: NandhiColors.primaryBlue)),
              const SizedBox(height: 8),
              ...methods.map(
                (m) => RadioListTile<String>(
                  dense: true,
                  contentPadding: EdgeInsets.zero,
                  value: m,
                  groupValue: selectedMethod,
                  onChanged: (v) => setState(() => selectedMethod = v ?? selectedMethod),
                  title: Text(m, style: const TextStyle(fontSize: 13, fontWeight: FontWeight.w700)),
                ),
              ),
            ],
          ),
          actions: [
            TextButton(onPressed: () => Navigator.pop(ctx), child: const Text('Cancel')),
            ElevatedButton(
              style: ElevatedButton.styleFrom(backgroundColor: NandhiColors.emeraldGreen, foregroundColor: Colors.white),
              onPressed: () {
                repo.markBookingPaid(b.id, selectedMethod);
                Navigator.pop(ctx);
                ScaffoldMessenger.of(context).showSnackBar(
                  SnackBar(content: Text('Payment recorded via $selectedMethod! Invoice PDF is ready.')),
                );
              },
              child: const Text('Confirm Paid'),
            ),
          ],
        ),
      ),
    );
  }

  Future<void> _showStaffEstimateDialog(BuildContext context, NandhiRepository repo, Booking b) async {
    final items = List<EstimateLineItem>.from(b.estimateItems);
    final labelCtrl = TextEditingController();
    final priceCtrl = TextEditingController();
    final noteCtrl = TextEditingController(text: b.estimateNote);

    await showDialog(
      context: context,
      builder: (ctx) => StatefulBuilder(
        builder: (ctx, setState) => AlertDialog(
          title: const Text('Send Digital Inspection Estimate'),
          content: SizedBox(
            width: 380,
            child: SingleChildScrollView(
              child: Column(
                mainAxisSize: MainAxisSize.min,
                children: [
                  ...items.asMap().entries.map(
                        (e) => ListTile(
                          dense: true,
                          contentPadding: EdgeInsets.zero,
                          title: Text(e.value.title, style: const TextStyle(fontWeight: FontWeight.w700)),
                          trailing: Row(
                            mainAxisSize: MainAxisSize.min,
                            children: [
                              Text('₹${e.value.amount}', style: const TextStyle(fontWeight: FontWeight.w800)),
                              IconButton(
                                icon: const Icon(Icons.delete_outline, size: 18, color: NandhiColors.errorRed),
                                onPressed: () => setState(() => items.removeAt(e.key)),
                              ),
                            ],
                          ),
                        ),
                      ),
                  TextField(
                    controller: labelCtrl,
                    decoration: const InputDecoration(labelText: 'Additional Work / Spare Name'),
                  ),
                  const SizedBox(height: 8),
                  Row(
                    children: [
                      Expanded(
                        child: TextField(
                          controller: priceCtrl,
                          keyboardType: TextInputType.number,
                          decoration: const InputDecoration(labelText: 'Amount (₹)'),
                        ),
                      ),
                      const SizedBox(width: 8),
                      ElevatedButton(
                        onPressed: () {
                          final amt = int.tryParse(priceCtrl.text.trim()) ?? 0;
                          if (labelCtrl.text.trim().isNotEmpty && amt > 0) {
                            setState(() {
                              items.add(
                                EstimateLineItem(
                                  id: 'est_${DateTime.now().millisecondsSinceEpoch}',
                                  title: labelCtrl.text.trim(),
                                  amount: amt,
                                ),
                              );
                              labelCtrl.clear();
                              priceCtrl.clear();
                            });
                          }
                        },
                        child: const Text('Add'),
                      ),
                    ],
                  ),
                  const SizedBox(height: 10),
                  TextField(
                    controller: noteCtrl,
                    maxLines: 2,
                    decoration: const InputDecoration(labelText: 'Advisor Remarks'),
                  ),
                ],
              ),
            ),
          ),
          actions: [
            TextButton(onPressed: () => Navigator.pop(ctx), child: const Text('Cancel')),
            ElevatedButton(
              onPressed: () {
                repo.sendBookingEstimate(b.id, items, noteCtrl.text.trim());
                Navigator.pop(ctx);
                ScaffoldMessenger.of(context).showSnackBar(
                  const SnackBar(content: Text('Digital estimate sent to customer for approval.')),
                );
              },
              child: const Text('Send Estimate'),
            ),
          ],
        ),
      ),
    );
    labelCtrl.dispose();
    priceCtrl.dispose();
    noteCtrl.dispose();
  }

  Future<void> _showAssignTeamDialog(BuildContext context, NandhiRepository repo, Booking b) async {
    final advCtrl = TextEditingController(text: b.serviceAdvisor ?? 'Santhosh Raj');
    final techCtrl = TextEditingController(text: b.technicianName ?? 'Arjun Kumar');
    await showDialog(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('Assign Advisor & Technician'),
        content: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            TextField(controller: advCtrl, decoration: const InputDecoration(labelText: 'Service Advisor')),
            const SizedBox(height: 10),
            TextField(controller: techCtrl, decoration: const InputDecoration(labelText: 'Lead Technician')),
          ],
        ),
        actions: [
          TextButton(onPressed: () => Navigator.pop(ctx), child: const Text('Cancel')),
          ElevatedButton(
            onPressed: () {
              repo.updateBookingAssignment(b.id, advisor: advCtrl.text.trim(), technician: techCtrl.text.trim());
              Navigator.pop(ctx);
            },
            child: const Text('Save'),
          ),
        ],
      ),
    );
    advCtrl.dispose();
    techCtrl.dispose();
  }

  Future<void> _showJobCardModal(
    BuildContext context,
    NandhiRepository repo,
    Booking b,
    Workshop? ws,
    JobCard? existingJc,
  ) async {
    final advCtrl = TextEditingController(
      text: existingJc?.serviceAdvisorName.isNotEmpty == true ? existingJc!.serviceAdvisorName : (b.serviceAdvisor ?? 'Santhosh Raj'),
    );
    final techCtrl = TextEditingController(
      text: existingJc?.assignedTechnician.isNotEmpty == true ? existingJc!.assignedTechnician : (b.technicianName ?? 'Arjun Kumar'),
    );
    final odoCtrl = TextEditingController(text: (existingJc?.odometerKm ?? b.vehicle.odometerKm).toString());
    final vinCtrl = TextEditingController(text: existingJc?.vinNumber ?? '');
    final engCtrl = TextEditingController(text: existingJc?.engineNumber ?? '');
    final complaintsCtrl = TextEditingController(
      text: existingJc?.customerComplaints.isNotEmpty == true ? existingJc!.customerComplaints : b.customerNotes,
    );
    final scratchesCtrl = TextEditingController(
      text: existingJc?.scratchesReport.isNotEmpty == true ? existingJc!.scratchesReport : 'No fresh body dents noted',
    );
    var fuelLevel = existingJc?.fuelLevelGauge.isNotEmpty == true ? existingJc!.fuelLevelGauge : '1/2';
    var spareWheel = existingJc?.spareWheelPresent ?? true;
    var toolkit = existingJc?.toolkitPresent ?? true;
    var mats = existingJc?.floorMatsPresent ?? true;
    var music = existingJc?.musicSystemPresent ?? true;

    await showModalBottomSheet(
      context: context,
      isScrollControlled: true,
      showDragHandle: true,
      builder: (ctx) => StatefulBuilder(
        builder: (ctx, setState) => Padding(
          padding: EdgeInsets.fromLTRB(16, 0, 16, MediaQuery.of(ctx).viewInsets.bottom + 20),
          child: SingleChildScrollView(
            child: Column(
              mainAxisSize: MainAxisSize.min,
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                Text(
                  'Job Card & Inspection Gate • #${b.bookingNumber}',
                  style: const TextStyle(fontSize: 16.5, fontWeight: FontWeight.w800),
                ),
                const SizedBox(height: 10),
                TextField(controller: advCtrl, decoration: const InputDecoration(labelText: 'Service Advisor *')),
                const SizedBox(height: 8),
                TextField(controller: techCtrl, decoration: const InputDecoration(labelText: 'Assigned Technician *')),
                const SizedBox(height: 8),
                Row(
                  children: [
                    Expanded(
                      child: TextField(
                        controller: odoCtrl,
                        keyboardType: TextInputType.number,
                        decoration: const InputDecoration(labelText: 'Odometer (km) *'),
                      ),
                    ),
                    const SizedBox(width: 8),
                    Expanded(
                      child: DropdownButtonFormField<String>(
                        value: const ['E', '1/4', '1/2', '3/4', 'F'].contains(fuelLevel) ? fuelLevel : '1/2',
                        decoration: const InputDecoration(labelText: 'Fuel Level'),
                        items: const ['E', '1/4', '1/2', '3/4', 'F']
                            .map((f) => DropdownMenuItem(value: f, child: Text(f)))
                            .toList(),
                        onChanged: (v) => setState(() => fuelLevel = v!),
                      ),
                    ),
                  ],
                ),
                const SizedBox(height: 8),
                Row(
                  children: [
                    Expanded(child: TextField(controller: vinCtrl, decoration: const InputDecoration(labelText: 'VIN / Chassis'))),
                    const SizedBox(width: 8),
                    Expanded(child: TextField(controller: engCtrl, decoration: const InputDecoration(labelText: 'Engine No.'))),
                  ],
                ),
                const SizedBox(height: 8),
                TextField(controller: complaintsCtrl, decoration: const InputDecoration(labelText: 'Customer Complaints')),
                const SizedBox(height: 8),
                TextField(controller: scratchesCtrl, decoration: const InputDecoration(labelText: 'Body / Scratches Note')),
                const SizedBox(height: 8),
                Wrap(
                  spacing: 6,
                  children: [
                    FilterChip(label: const Text('Spare Wheel'), selected: spareWheel, onSelected: (v) => setState(() => spareWheel = v)),
                    FilterChip(label: const Text('Toolkit'), selected: toolkit, onSelected: (v) => setState(() => toolkit = v)),
                    FilterChip(label: const Text('Floor Mats'), selected: mats, onSelected: (v) => setState(() => mats = v)),
                    FilterChip(label: const Text('Music/Audio'), selected: music, onSelected: (v) => setState(() => music = v)),
                  ],
                ),
                const SizedBox(height: 12),
                Row(
                  children: [
                    Expanded(
                      child: OutlinedButton.icon(
                        onPressed: () async {
                          final jc = _buildUpdatedJobCard(
                            b,
                            existingJc,
                            advCtrl.text,
                            techCtrl.text,
                            odoCtrl.text,
                            vinCtrl.text,
                            engCtrl.text,
                            complaintsCtrl.text,
                            scratchesCtrl.text,
                            fuelLevel,
                            spareWheel,
                            toolkit,
                            mats,
                            music,
                          );
                          repo.saveBookingJobCardVerification(booking: b, updatedJobCard: jc);
                          final payload = JobCardPdfGenerator.buildPayload(b, jc);
                          await JobCardPdfGenerator.shareJobCardPdfViaWhatsApp(
                            booking: b,
                            workshop: ws,
                            jobCard: jc,
                            payload: payload,
                            whatsappMessageText:
                                'NandhiApp Digital Job Card #${jc.jobCardNumber} for ${b.vehicle.make} ${b.vehicle.model} (${b.vehicle.regNumber}) at ${b.workshopName}. Advisor: ${jc.serviceAdvisorName}.',
                          );
                        },
                        icon: const Icon(Icons.picture_as_pdf, size: 17),
                        label: const Text('WhatsApp PDF'),
                      ),
                    ),
                    const SizedBox(width: 8),
                    Expanded(
                      child: ElevatedButton.icon(
                        onPressed: () {
                          final odo = int.tryParse(odoCtrl.text.trim()) ?? 0;
                          if (advCtrl.text.trim().isEmpty || techCtrl.text.trim().isEmpty || odo <= 0) {
                            ScaffoldMessenger.of(context).showSnackBar(
                              const SnackBar(content: Text('Advisor, Technician, and Odometer > 0 are required.')),
                            );
                            return;
                          }
                          final jc = _buildUpdatedJobCard(
                            b,
                            existingJc,
                            advCtrl.text,
                            techCtrl.text,
                            odoCtrl.text,
                            vinCtrl.text,
                            engCtrl.text,
                            complaintsCtrl.text,
                            scratchesCtrl.text,
                            fuelLevel,
                            spareWheel,
                            toolkit,
                            mats,
                            music,
                          );
                          repo.saveBookingJobCardVerification(booking: b, updatedJobCard: jc);
                          Navigator.pop(ctx);
                          ScaffoldMessenger.of(context).showSnackBar(
                            const SnackBar(content: Text('Job Card verified & saved! You can now mark Vehicle Received.')),
                          );
                        },
                        icon: const Icon(Icons.verified, size: 17),
                        label: const Text('Save & Verify'),
                      ),
                    ),
                  ],
                ),
              ],
            ),
          ),
        ),
      ),
    );
    advCtrl.dispose();
    techCtrl.dispose();
    odoCtrl.dispose();
    vinCtrl.dispose();
    engCtrl.dispose();
    complaintsCtrl.dispose();
    scratchesCtrl.dispose();
  }

  JobCard _buildUpdatedJobCard(
    Booking b,
    JobCard? existingJc,
    String adv,
    String tech,
    String odo,
    String vin,
    String eng,
    String complaints,
    String scratches,
    String fuel,
    bool spare,
    bool toolkit,
    bool mats,
    bool music,
  ) {
    final parsedOdo = int.tryParse(odo.trim()) ?? b.vehicle.odometerKm;
    if (existingJc != null) {
      return existingJc.copyWith(
        serviceAdvisorName: adv.trim(),
        assignedTechnician: tech.trim(),
        odometerKm: parsedOdo,
        vinNumber: vin.trim(),
        engineNumber: eng.trim(),
        customerComplaints: complaints.trim(),
        scratchesReport: scratches.trim(),
        fuelLevel: fuel,
        fuelLevelGauge: fuel,
        spareWheelPresent: spare,
        toolkitPresent: toolkit,
        floorMatsPresent: mats,
        musicSystemPresent: music,
      );
    }
    return JobCard(
      id: 'jc_${DateTime.now().millisecondsSinceEpoch}',
      jobCardNumber: 'JC-${b.bookingNumber}',
      workshopId: b.workshopId,
      customerName: b.customerName,
      customerPhone: b.customerPhone,
      vehicleRegNumber: b.vehicle.regNumber,
      vehicleMakeModel: '${b.vehicle.make} ${b.vehicle.model}',
      odometerKm: parsedOdo,
      fuelLevel: fuel,
      fuelLevelGauge: fuel,
      assignedBay: 'Bay 1',
      assignedTechnician: tech.trim(),
      serviceAdvisorName: adv.trim(),
      stage: JobCardStage.checkIn,
      customerComplaints: complaints.trim(),
      scratchesReport: scratches.trim(),
      vinNumber: vin.trim(),
      engineNumber: eng.trim(),
      spareWheelPresent: spare,
      toolkitPresent: toolkit,
      floorMatsPresent: mats,
      musicSystemPresent: music,
      estimatedDeliveryTime: b.scheduledTimeSlot,
      createdAt: DateFormat('dd MMM, hh:mm a').format(DateTime.now()),
      totalEstimatedCost: b.totalAmount,
      bookingId: b.id,
    );
  }

  @override
  Widget build(BuildContext context) {
    final repo = context.watch<NandhiRepository>();
    final appVm = context.watch<AppViewModel>();
    final booking = repo.bookings.where((b) => b.id == bookingId).firstOrNull;
    if (booking == null) {
      return Scaffold(
        appBar: AppBar(title: const Text('Booking Details')),
        body: const Center(child: Text('Booking not found.')),
      );
    }

    final ws = repo.workshops.where((w) => w.id == booking.workshopId).firstOrNull;
    final linkedJc = repo.jobCards
        .where((j) => j.id == booking.jobCardId || j.bookingId == booking.id)
        .firstOrNull;
    final isJcVerified = repo.isJobCardVerifiedForBooking(booking);

    return Scaffold(
      appBar: AppBar(
        title: Text('Booking #${booking.bookingNumber}'),
        actions: [
          IconButton(
            tooltip: 'Call ${isWorkshopStaff ? 'Customer' : 'Workshop'}',
            onPressed: () => PlatformBridge.dialPhone(isWorkshopStaff ? booking.customerPhone : booking.workshopPhone),
            icon: const Icon(Icons.call_outlined),
          ),
        ],
      ),
      body: Column(
        children: [
          const CancelRevertBanner(),
          Expanded(
            child: ListView(
              padding: const EdgeInsets.fromLTRB(16, 12, 16, 28),
              children: [
                // Summary Header Card
                Card(
                  elevation: 0,
                  shape: RoundedRectangleBorder(
                    borderRadius: BorderRadius.circular(16),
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
                              child: Text(
                                isWorkshopStaff ? booking.customerName : booking.workshopName,
                                style: const TextStyle(fontSize: 16.5, fontWeight: FontWeight.w800),
                              ),
                            ),
                            StatusBadge(
                              text: booking.status.display,
                              color: booking.status == BookingStatus.cancelled
                                  ? NandhiColors.errorRed
                                  : (booking.status == BookingStatus.delivered
                                      ? NandhiColors.emeraldGreen
                                      : NandhiColors.primaryBlue),
                            ),
                          ],
                        ),
                        const SizedBox(height: 6),
                        Row(
                          children: [
                            HsrpNumberPlate(regNumber: booking.vehicle.regNumber),
                            const SizedBox(width: 8),
                            Expanded(
                              child: Text(
                                '${booking.vehicle.make} ${booking.vehicle.model}',
                                style: const TextStyle(fontWeight: FontWeight.w700),
                              ),
                            ),
                          ],
                        ),
                        const SizedBox(height: 6),
                        Text(
                          'Slot: ${booking.scheduledDate} • ${booking.scheduledTimeSlot}',
                          style: TextStyle(fontSize: 12.5, color: Theme.of(context).colorScheme.onSurfaceVariant),
                        ),
                        if (booking.serviceAdvisor != null || booking.technicianName != null)
                          Text(
                            'Advisor: ${booking.serviceAdvisor ?? '-'} • Tech: ${booking.technicianName ?? '-'}',
                            style: TextStyle(fontSize: 12, color: Theme.of(context).colorScheme.onSurfaceVariant),
                          ),
                      ],
                    ),
                  ),
                ),

                // Estimate Review Section (when workshop sent estimate)
                if (booking.estimateItems.isNotEmpty) ...[
                  const SizedBox(height: 12),
                  Card(
                    color: booking.estimateStatus == EstimateStatus.pendingApproval
                        ? NandhiColors.warningAmberBg
                        : Theme.of(context).cardColor,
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
                              const Expanded(
                                child: Text('Workshop Digital Estimate', style: TextStyle(fontWeight: FontWeight.w800)),
                              ),
                              StatusBadge(
                                text: booking.estimateStatus.display,
                                color: booking.estimateStatus == EstimateStatus.approved
                                    ? NandhiColors.emeraldGreen
                                    : (booking.estimateStatus == EstimateStatus.rejected
                                        ? NandhiColors.errorRed
                                        : NandhiColors.accentOrange),
                              ),
                            ],
                          ),
                          const SizedBox(height: 8),
                          ...booking.estimateItems.map(
                            (e) => Row(
                              mainAxisAlignment: MainAxisAlignment.spaceBetween,
                              children: [
                                Text('• ${e.title}', style: const TextStyle(fontSize: 13)),
                                Text('₹${e.amount}', style: const TextStyle(fontWeight: FontWeight.w700)),
                              ],
                            ),
                          ),
                          if (booking.estimateNote.isNotEmpty) ...[
                            const SizedBox(height: 6),
                            Text('Note: ${booking.estimateNote}', style: const TextStyle(fontSize: 12)),
                          ],
                          if (!isWorkshopStaff && booking.estimateStatus == EstimateStatus.pendingApproval) ...[
                            const SizedBox(height: 10),
                            Row(
                              children: [
                                Expanded(
                                  child: OutlinedButton(
                                    onPressed: () => repo.respondToBookingEstimate(booking.id, false),
                                    child: const Text('Decline'),
                                  ),
                                ),
                                const SizedBox(width: 8),
                                Expanded(
                                  child: ElevatedButton(
                                    onPressed: () => repo.respondToBookingEstimate(booking.id, true),
                                    child: Text('Approve +₹${booking.estimateTotal}'),
                                  ),
                                ),
                              ],
                            ),
                          ],
                        ],
                      ),
                    ),
                  ),
                ],

                // Live Timeline
                const SizedBox(height: 14),
                const Text('Service Progress Timeline', style: TextStyle(fontWeight: FontWeight.w800, fontSize: 15)),
                const SizedBox(height: 8),
                Card(
                  elevation: 0,
                  shape: RoundedRectangleBorder(
                    borderRadius: BorderRadius.circular(14),
                    side: BorderSide(color: Theme.of(context).dividerColor),
                  ),
                  child: Padding(
                    padding: const EdgeInsets.all(14),
                    child: Column(
                      children: booking.timeline
                          .map(
                            (t) => Padding(
                              padding: const EdgeInsets.only(bottom: 10),
                              child: Row(
                                children: [
                                  Icon(
                                    t.isCompleted ? Icons.check_circle : Icons.radio_button_unchecked,
                                    color: t.isCompleted ? NandhiColors.emeraldGreen : NandhiColors.textTertiary,
                                    size: 20,
                                  ),
                                  const SizedBox(width: 10),
                                  Expanded(
                                    child: Column(
                                      crossAxisAlignment: CrossAxisAlignment.start,
                                      children: [
                                        Text(t.title, style: const TextStyle(fontWeight: FontWeight.w700, fontSize: 13.5)),
                                        Text(t.note,
                                            style: TextStyle(
                                                fontSize: 11.5, color: Theme.of(context).colorScheme.onSurfaceVariant)),
                                      ],
                                    ),
                                  ),
                                  Text(t.time, style: const TextStyle(fontSize: 11.5, fontWeight: FontWeight.w600)),
                                ],
                              ),
                            ),
                          )
                          .toList(),
                    ),
                  ),
                ),

                // Billing Breakdown
                const SizedBox(height: 14),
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
                        const Text('Services & Billing', style: TextStyle(fontWeight: FontWeight.w800, fontSize: 15)),
                        const SizedBox(height: 8),
                        ...booking.services.map(
                          (s) => Row(
                            mainAxisAlignment: MainAxisAlignment.spaceBetween,
                            children: [
                              Expanded(child: Text(s.name)),
                              Text('₹${s.effectivePrice}', style: const TextStyle(fontWeight: FontWeight.w700)),
                            ],
                          ),
                        ),
                        const Divider(height: 16),
                        Row(mainAxisAlignment: MainAxisAlignment.spaceBetween, children: [
                          const Text('Grand Total', style: TextStyle(fontWeight: FontWeight.w800)),
                          Text('₹${booking.totalAmount}',
                              style: const TextStyle(fontSize: 17, fontWeight: FontWeight.w900, color: NandhiColors.primaryBlue)),
                        ]),
                        const SizedBox(height: 8),
                        StatusBadge(
                          text: booking.isPaid ? 'PAID via ${booking.paymentMethod}' : 'UNPAID (${booking.paymentMethod})',
                          color: booking.isPaid ? NandhiColors.emeraldGreen : NandhiColors.amberWarning,
                        ),
                        if (isWorkshopStaff && !booking.isPaid && booking.status != BookingStatus.cancelled) ...[
                          const SizedBox(height: 10),
                          SizedBox(
                            width: double.infinity,
                            child: ElevatedButton.icon(
                              style: ElevatedButton.styleFrom(
                                backgroundColor: NandhiColors.emeraldGreen,
                                foregroundColor: Colors.white,
                              ),
                              onPressed: () => _showStaffRecordPaymentDialog(context, repo, booking),
                              icon: const Icon(Icons.payments_outlined, size: 18),
                              label: Text('Record Customer Payment (₹${booking.totalAmount})'),
                            ),
                          ),
                        ],
                        if (isWorkshopStaff && BookingInvoicePdfGenerator.isInvoiceReady(booking)) ...[
                          const SizedBox(height: 10),
                          Container(
                            width: double.infinity,
                            padding: const EdgeInsets.all(12),
                            decoration: BoxDecoration(
                              color: const Color(0xFFECFDF5),
                              borderRadius: BorderRadius.circular(12),
                              border: Border.all(color: NandhiColors.emeraldGreen.withOpacity(0.55)),
                            ),
                            child: Column(
                              crossAxisAlignment: CrossAxisAlignment.start,
                              children: [
                                const Row(
                                  children: [
                                    Icon(Icons.verified, size: 16, color: NandhiColors.emeraldGreen),
                                    SizedBox(width: 6),
                                    Expanded(
                                      child: Text(
                                        'Service & Payment Completed • Invoice PDF Ready',
                                        style: TextStyle(
                                          fontSize: 12,
                                          fontWeight: FontWeight.w800,
                                          color: NandhiColors.emeraldGreen,
                                        ),
                                      ),
                                    ),
                                  ],
                                ),
                                const SizedBox(height: 8),
                                SizedBox(
                                  width: double.infinity,
                                  child: ElevatedButton.icon(
                                    style: ElevatedButton.styleFrom(
                                      backgroundColor: const Color(0xFF25D366),
                                      foregroundColor: Colors.white,
                                      minimumSize: const Size.fromHeight(46),
                                    ),
                                    onPressed: () async {
                                      await BookingInvoicePdfGenerator.shareBookingInvoicePdfViaWhatsApp(
                                        booking: booking,
                                        workshop: ws,
                                        jobCard: linkedJc,
                                      );
                                    },
                                    icon: const Icon(Icons.picture_as_pdf, size: 18),
                                    label: const Text(
                                      'Send Invoice PDF on WhatsApp',
                                      style: TextStyle(fontWeight: FontWeight.w800),
                                    ),
                                  ),
                                ),
                                const SizedBox(height: 6),
                                SizedBox(
                                  width: double.infinity,
                                  child: OutlinedButton.icon(
                                    onPressed: () => showBookingInvoiceDialog(
                                      context,
                                      booking,
                                      workshop: ws,
                                      jobCard: linkedJc,
                                    ),
                                    icon: const Icon(Icons.receipt_long, size: 16),
                                    label: const Text('Preview Tax Invoice'),
                                  ),
                                ),
                              ],
                            ),
                          ),
                        ],
                      ],
                    ),
                  ),
                ),

                // Customer Actions
                if (!isWorkshopStaff) ...[
                  const SizedBox(height: 14),
                  if (!booking.isPaid && booking.status != BookingStatus.cancelled)
                    ElevatedButton.icon(
                      onPressed: () => _showPayBookingModal(context, repo, booking),
                      icon: const Icon(Icons.payment),
                      label: Text('Pay Now • ₹${booking.totalAmount}'),
                    ),
                  if (booking.invoice != null || BookingInvoicePdfGenerator.isInvoiceReady(booking)) ...[
                    const SizedBox(height: 8),
                    OutlinedButton.icon(
                      onPressed: () => showBookingInvoiceDialog(context, booking, workshop: ws, jobCard: linkedJc),
                      icon: const Icon(Icons.receipt_long),
                      label: const Text('View & Share Tax Invoice PDF'),
                    ),
                  ],
                  if (booking.status.isOngoing) ...[
                    const SizedBox(height: 8),
                    Row(
                      children: [
                        Expanded(
                          child: OutlinedButton.icon(
                            onPressed: () => _showRescheduleDialog(context, repo, booking, ws),
                            icon: const Icon(Icons.schedule, size: 17),
                            label: const Text('Reschedule'),
                          ),
                        ),
                        const SizedBox(width: 8),
                        Expanded(
                          child: OutlinedButton.icon(
                            style: OutlinedButton.styleFrom(foregroundColor: NandhiColors.errorRed),
                            onPressed: () => _showCancelDialog(context, appVm, booking),
                            icon: const Icon(Icons.cancel_outlined, size: 17),
                            label: const Text('Cancel'),
                          ),
                        ),
                      ],
                    ),
                  ],
                  if (booking.status == BookingStatus.delivered && !booking.hasReview) ...[
                    const SizedBox(height: 8),
                    ElevatedButton.icon(
                      onPressed: () => showRateWorkshopDialog(context, booking),
                      icon: const Icon(Icons.star),
                      label: const Text('Rate Workshop Experience'),
                    ),
                  ],
                ],

                // Workshop Staff Controls
                if (isWorkshopStaff) ...[
                  const SizedBox(height: 16),
                  const Text('Workshop Floor Actions', style: TextStyle(fontWeight: FontWeight.w800, fontSize: 15)),
                  const SizedBox(height: 8),
                  Wrap(
                    spacing: 8,
                    runSpacing: 8,
                    children: [
                      OutlinedButton.icon(
                        onPressed: () => _showAssignTeamDialog(context, repo, booking),
                        icon: const Icon(Icons.badge_outlined, size: 17),
                        label: const Text('Assign Advisor/Tech'),
                      ),
                      OutlinedButton.icon(
                        onPressed: () => _showJobCardModal(context, repo, booking, ws, linkedJc),
                        icon: Icon(isJcVerified ? Icons.verified : Icons.assignment, size: 17),
                        label: Text(isJcVerified ? 'Job Card Verified' : 'Complete Job Card'),
                      ),
                      OutlinedButton.icon(
                        onPressed: () => _showStaffEstimateDialog(context, repo, booking),
                        icon: const Icon(Icons.request_quote_outlined, size: 17),
                        label: const Text('Send Estimate'),
                      ),
                      OutlinedButton.icon(
                        onPressed: () async {
                          final payload = JobCardPdfGenerator.buildPayload(booking, linkedJc);
                          await JobCardPdfGenerator.shareJobCardPdfViaWhatsApp(
                            booking: booking,
                            workshop: ws,
                            jobCard: linkedJc,
                            payload: payload,
                            whatsappMessageText:
                                'NandhiApp Job Card #${payload.jobCardNumber} for ${booking.vehicle.regNumber} at ${booking.workshopName}.',
                          );
                        },
                        icon: const Icon(Icons.picture_as_pdf, size: 17),
                        label: const Text('Send PDF WhatsApp'),
                      ),
                      if (booking.previousStatus != null && booking.previousStatus != booking.status)
                        OutlinedButton.icon(
                          onPressed: () => repo.revertBookingToPreviousStatus(booking.id),
                          icon: const Icon(Icons.undo, size: 17),
                          label: const Text('Revert Step'),
                        ),
                    ],
                  ),
                  const SizedBox(height: 12),
                  if (booking.status.isOngoing && booking.status.index < BookingStatus.delivered.index) ...[
                    Row(
                      children: [
                        Expanded(
                          child: OutlinedButton(
                            style: OutlinedButton.styleFrom(foregroundColor: NandhiColors.errorRed),
                            onPressed: () => _showCancelDialog(context, appVm, booking),
                            child: const Text('Cancel w/ Remarks'),
                          ),
                        ),
                        const SizedBox(width: 8),
                        Expanded(
                          flex: 2,
                          child: ElevatedButton(
                            onPressed: () {
                              final next = BookingStatus.values[booking.status.index + 1];
                              final err = repo.advanceBookingStatus(booking.id, next);
                              if (err != null) {
                                ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(err)));
                                if (next == BookingStatus.vehicleReceived) {
                                  _showJobCardModal(context, repo, booking, ws, linkedJc);
                                }
                              }
                            },
                            child: Text('Move to ${BookingStatus.values[booking.status.index + 1].display}'),
                          ),
                        ),
                      ],
                    ),
                  ],
                ],
              ],
            ),
          ),
        ],
      ),
    );
  }
}
