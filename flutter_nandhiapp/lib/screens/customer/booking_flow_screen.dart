import 'package:flutter/material.dart';
import 'package:intl/intl.dart';
import 'package:provider/provider.dart';
import '../../models/models.dart';
import '../../repository/nandhi_repository.dart';
import '../../theme/nandhi_theme.dart';
import '../../utils/platform_bridge.dart';
import '../../utils/tamil_nadu_locations.dart';
import '../../widgets/brand_widgets.dart';
import 'booking_detail_screen.dart';

class BookingFlowScreen extends StatefulWidget {
  final Workshop workshop;
  final List<WorkshopService> selectedServices;

  const BookingFlowScreen({
    super.key,
    required this.workshop,
    required this.selectedServices,
  });

  @override
  State<BookingFlowScreen> createState() => _BookingFlowScreenState();
}

class _BookingFlowScreenState extends State<BookingFlowScreen> {
  String? _selectedVehicleId;
  int _selectedDayIndex = 0;
  String? _selectedTimeSlot;
  bool _isPickup = false;
  final _addressCtrl = TextEditingController(text: '42, Avinashi Road, Peelamedu, Coimbatore - 641004');
  final _notesCtrl = TextEditingController();
  final _couponCtrl = TextEditingController();
  String? _appliedCoupon;
  int _discount = 0;
  String _paymentMethod = 'Pay at Workshop';
  bool _processingPayment = false;

  late final List<DateTime> _dates = List.generate(7, (i) => DateTime.now().add(Duration(days: i)));

  @override
  void initState() {
    super.initState();
    final repo = NandhiRepository.instance;
    final defV = repo.vehicles.where((v) => v.isDefault).firstOrNull ?? repo.vehicles.firstOrNull;
    _selectedVehicleId = defV?.id;
    final slots = widget.workshop.enabledTimeSlots;
    if (slots.isNotEmpty) _selectedTimeSlot = slots.first;
  }

  @override
  void dispose() {
    _addressCtrl.dispose();
    _notesCtrl.dispose();
    _couponCtrl.dispose();
    super.dispose();
  }

  void _applyCoupon(NandhiRepository repo, int subtotal, {String? overrideCode}) {
    final code = (overrideCode ?? _couponCtrl.text).trim().toUpperCase();
    if (overrideCode != null) _couponCtrl.text = code;
    if (code.isEmpty) {
      setState(() {
        _appliedCoupon = null;
        _discount = 0;
      });
      return;
    }
    final coupon = repo.coupons.where((c) => c.isActive && c.code.toUpperCase() == code).firstOrNull;
    if (coupon == null) {
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text('Coupon "$code" is invalid or inactive.')),
      );
      return;
    }
    if (subtotal < coupon.minSpend) {
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text('Minimum service value ₹${coupon.minSpend} required for ${coupon.code}.')),
      );
      return;
    }
    final disc = ((subtotal * coupon.discountPercent) / 100).round().clamp(0, coupon.maxDiscount);
    setState(() {
      _appliedCoupon = coupon.code;
      _discount = disc;
    });
    ScaffoldMessenger.of(context).showSnackBar(
      SnackBar(content: Text('Coupon ${coupon.code} applied! Saved ₹$disc')),
    );
  }

  Future<void> _confirmBooking(NandhiRepository repo, Vehicle vehicle, int total) async {
    final chosenDate = _dates[_selectedDayIndex];
    final dateStr = DateFormat('dd MMM yyyy').format(chosenDate);
    final slot = _selectedTimeSlot ?? '10:00 AM - 11:00 AM';

    var paidNow = false;
    var method = _paymentMethod;

    if (_paymentMethod == 'UPI Live App') {
      setState(() => _processingPayment = true);
      final apps = await PlatformBridge.queryAvailableUpiApps();
      if (!mounted) return;
      setState(() => _processingPayment = false);

      final chosenApp = await showModalBottomSheet<UpiAppOption>(
        context: context,
        showDragHandle: true,
        builder: (ctx) => Padding(
          padding: const EdgeInsets.fromLTRB(16, 0, 16, 20),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text('Pay ₹$total via UPI', style: const TextStyle(fontSize: 17, fontWeight: FontWeight.w800)),
              const SizedBox(height: 8),
              ...apps.map(
                (a) => ListTile(
                  leading: const Icon(Icons.account_balance_wallet, color: NandhiColors.primaryBlue),
                  title: Text(a.appName, style: const TextStyle(fontWeight: FontWeight.w700)),
                  subtitle: Text(a.subtitle),
                  onTap: () => Navigator.pop(ctx, a),
                ),
              ),
            ],
          ),
        ),
      );
      if (chosenApp == null) return;

      await PlatformBridge.launchUpiPayment(
        app: chosenApp,
        payeeVpa: (widget.workshop.resolvedUpiId?.isNotEmpty == true)
            ? widget.workshop.resolvedUpiId!
            : 'nandhiapp@upi',
        payeeName: widget.workshop.name,
        amount: total.toDouble(),
        note: 'NandhiApp Service Booking',
        txnRef: 'NAN${DateTime.now().millisecondsSinceEpoch}',
      );
      if (!mounted) return;
      final confirmed = await showDialog<bool>(
        context: context,
        builder: (ctx) => AlertDialog(
          title: const Text('Confirm UPI Payment'),
          content: Text('Completed ₹$total payment via ${chosenApp.appName}?'),
          actions: [
            TextButton(onPressed: () => Navigator.pop(ctx, false), child: const Text('Failed / Back')),
            ElevatedButton(onPressed: () => Navigator.pop(ctx, true), child: const Text('Payment Successful')),
          ],
        ),
      );
      if (confirmed != true) return;
      paidNow = true;
      method = 'UPI (${chosenApp.appName})';
    } else if (_paymentMethod == 'Card / NetBanking') {
      setState(() => _processingPayment = true);
      await Future.delayed(const Duration(milliseconds: 650));
      if (!mounted) return;
      setState(() => _processingPayment = false);
      paidNow = true;
      method = 'Razorpay Online';
    }

    final booking = repo.createBooking(
      workshop: widget.workshop,
      vehicle: vehicle,
      services: widget.selectedServices,
      scheduledDate: _selectedDayIndex == 0 ? 'Today ($dateStr)' : dateStr,
      scheduledTimeSlot: slot,
      isPickupRequired: _isPickup,
      pickupAddress: _isPickup ? _addressCtrl.text.trim() : '',
      customerNotes: _notesCtrl.text.trim(),
      paymentMethod: method,
      discountAmount: _discount,
      isPaidNow: paidNow,
    );

    if (!mounted) return;
    Navigator.of(context).pushReplacement(
      MaterialPageRoute(builder: (_) => BookingDetailScreen(bookingId: booking.id)),
    );
  }

  @override
  Widget build(BuildContext context) {
    final repo = context.watch<NandhiRepository>();
    final vehicles = repo.vehicles;
    final selectedVehicle =
        vehicles.where((v) => v.id == _selectedVehicleId).firstOrNull ?? vehicles.firstOrNull;
    final subtotal = widget.selectedServices.fold<int>(0, (s, e) => s + e.effectivePrice);
    final total = (subtotal - _discount).clamp(0, 999999);

    final slots = widget.workshop.enabledTimeSlots;
    final suggestions = _isPickup ? LocationUtils.searchAddressSuggestions(_addressCtrl.text) : <String>[];

    final chosenDate = _dates[_selectedDayIndex];
    final dayCode = DateFormat('EEE').format(chosenDate);
    final formattedDate = DateFormat('dd MMM yyyy').format(chosenDate);
    final isBlockedHoliday = widget.workshop.holidayDates.contains(formattedDate) ||
        (widget.workshop.workingDays.isNotEmpty &&
            !widget.workshop.workingDays.any((w) => w.toLowerCase().startsWith(dayCode.toLowerCase())));

    return Scaffold(
      appBar: AppBar(title: const Text('Schedule Service Booking')),
      body: ListView(
        padding: const EdgeInsets.fromLTRB(16, 12, 16, 28),
        children: [
          // Selected Workshop Summary
          Card(
            elevation: 0,
            shape: RoundedRectangleBorder(
              borderRadius: BorderRadius.circular(14),
              side: BorderSide(color: Theme.of(context).dividerColor),
            ),
            child: Padding(
              padding: const EdgeInsets.all(12),
              child: Row(
                children: [
                  WorkshopLogoBadge(workshop: widget.workshop, size: 44, radius: 10),
                  const SizedBox(width: 10),
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(widget.workshop.name, style: const TextStyle(fontWeight: FontWeight.w800)),
                        Text(
                          '${widget.selectedServices.length} Service(s) • ${widget.workshop.locality}',
                          style: TextStyle(fontSize: 12, color: Theme.of(context).colorScheme.onSurfaceVariant),
                        ),
                      ],
                    ),
                  ),
                ],
              ),
            ),
          ),
          const SizedBox(height: 14),

          // Vehicle Picker
          const Text('1. Select Vehicle', style: TextStyle(fontWeight: FontWeight.w800, fontSize: 15)),
          const SizedBox(height: 8),
          if (vehicles.isEmpty)
            const Card(
              child: Padding(
                padding: EdgeInsets.all(14),
                child: Text('Please add a vehicle in your Garage tab first.'),
              ),
            )
          else
            SingleChildScrollView(
              scrollDirection: Axis.horizontal,
              child: Row(
                children: vehicles.map((v) {
                  final active = selectedVehicle?.id == v.id;
                  return Padding(
                    padding: const EdgeInsets.only(right: 8),
                    child: ChoiceChip(
                      selected: active,
                      label: Text('${v.make} ${v.model} (${v.regNumber})'),
                      onSelected: (_) => setState(() => _selectedVehicleId = v.id),
                    ),
                  );
                }).toList(),
              ),
            ),
          const SizedBox(height: 16),

          // Date Picker
          const Text('2. Choose Date', style: TextStyle(fontWeight: FontWeight.w800, fontSize: 15)),
          const SizedBox(height: 8),
          SizedBox(
            height: 68,
            child: ListView.separated(
              scrollDirection: Axis.horizontal,
              itemCount: _dates.length,
              separatorBuilder: (_, __) => const SizedBox(width: 8),
              itemBuilder: (_, i) {
                final d = _dates[i];
                final active = _selectedDayIndex == i;
                return InkWell(
                  onTap: () => setState(() => _selectedDayIndex = i),
                  borderRadius: BorderRadius.circular(12),
                  child: Container(
                    width: 68,
                    decoration: BoxDecoration(
                      color: active ? NandhiColors.primaryBlue : Theme.of(context).cardColor,
                      borderRadius: BorderRadius.circular(12),
                      border: Border.all(
                        color: active ? NandhiColors.primaryBlue : Theme.of(context).dividerColor,
                      ),
                    ),
                    child: Column(
                      mainAxisAlignment: MainAxisAlignment.center,
                      children: [
                        Text(
                          i == 0 ? 'TODAY' : DateFormat('EEE').format(d).toUpperCase(),
                          style: TextStyle(
                            fontSize: 10,
                            fontWeight: FontWeight.w800,
                            color: active ? Colors.white : NandhiColors.textSecondary,
                          ),
                        ),
                        Text(
                          DateFormat('dd MMM').format(d),
                          style: TextStyle(
                            fontSize: 13,
                            fontWeight: FontWeight.w800,
                            color: active ? Colors.white : null,
                          ),
                        ),
                      ],
                    ),
                  ),
                );
              },
            ),
          ),
          if (isBlockedHoliday) ...[
            const SizedBox(height: 8),
            Container(
              padding: const EdgeInsets.all(10),
              decoration: BoxDecoration(
                color: NandhiColors.warningAmberBg,
                borderRadius: BorderRadius.circular(10),
              ),
              child: const Text(
                'Note: Workshop is marked closed/holiday on this date. Please pick another working day if possible.',
                style: TextStyle(fontSize: 12, color: NandhiColors.secondaryNavy, fontWeight: FontWeight.w600),
              ),
            ),
          ],
          const SizedBox(height: 16),

          // Time Slot Picker
          const Text('3. Select Time Slot', style: TextStyle(fontWeight: FontWeight.w800, fontSize: 15)),
          const SizedBox(height: 8),
          if (slots.isEmpty)
            const Text('No time slots configured by workshop.')
          else
            Wrap(
              spacing: 8,
              runSpacing: 8,
              children: slots.map((s) {
                return ChoiceChip(
                  label: Text(s),
                  selected: _selectedTimeSlot == s,
                  onSelected: (_) => setState(() => _selectedTimeSlot = s),
                );
              }).toList(),
            ),
          const SizedBox(height: 16),

          // Doorstep Pickup
          if (widget.workshop.isDoorstepAvailable)
            SwitchListTile(
              contentPadding: EdgeInsets.zero,
              title: const Text('Free Doorstep Vehicle Pickup & Drop', style: TextStyle(fontWeight: FontWeight.w700)),
              subtitle: const Text('Workshop executive collects & returns your vehicle'),
              value: _isPickup,
              onChanged: (v) => setState(() => _isPickup = v),
            ),
          if (_isPickup) ...[
            TextField(
              controller: _addressCtrl,
              maxLines: 2,
              onChanged: (_) => setState(() {}),
              decoration: const InputDecoration(
                labelText: 'Pickup Address (Tamil Nadu)',
                prefixIcon: Icon(Icons.home_outlined),
              ),
            ),
            if (suggestions.isNotEmpty) ...[
              const SizedBox(height: 6),
              Wrap(
                spacing: 6,
                runSpacing: 4,
                children: suggestions
                    .take(3)
                    .map(
                      (s) => ActionChip(
                        label: Text(s, style: const TextStyle(fontSize: 11)),
                        onPressed: () => setState(() => _addressCtrl.text = s),
                      ),
                    )
                    .toList(),
              ),
            ],
            const SizedBox(height: 12),
          ],

          TextField(
            controller: _notesCtrl,
            maxLines: 2,
            decoration: const InputDecoration(
              labelText: 'Service Notes / Specific Complaints (Optional)',
              prefixIcon: Icon(Icons.note_alt_outlined),
            ),
          ),
          const SizedBox(height: 16),

          // Coupon Box
          const Text('4. Promo Coupon', style: TextStyle(fontWeight: FontWeight.w800, fontSize: 15)),
          const SizedBox(height: 8),
          Row(
            children: [
              Expanded(
                child: TextField(
                  controller: _couponCtrl,
                  textCapitalization: TextCapitalization.characters,
                  decoration: const InputDecoration(hintText: 'Enter coupon code (e.g. WELCOME20)'),
                ),
              ),
              const SizedBox(width: 8),
              ElevatedButton(
                onPressed: () => _applyCoupon(repo, subtotal),
                child: const Text('Apply'),
              ),
            ],
          ),
          if (repo.coupons.where((c) => c.isActive).isNotEmpty) ...[
            const SizedBox(height: 6),
            Wrap(
              spacing: 6,
              children: repo.coupons
                  .where((c) => c.isActive)
                  .map(
                    (c) => ActionChip(
                      label: Text('${c.code} (${c.discountPercent}% OFF)', style: const TextStyle(fontSize: 11)),
                      onPressed: () => _applyCoupon(repo, subtotal, overrideCode: c.code),
                    ),
                  )
                  .toList(),
            ),
          ],
          const SizedBox(height: 16),

          // Payment Mode
          const Text('5. Payment Option', style: TextStyle(fontWeight: FontWeight.w800, fontSize: 15)),
          const SizedBox(height: 6),
          RadioListTile<String>(
            contentPadding: EdgeInsets.zero,
            value: 'Pay at Workshop',
            groupValue: _paymentMethod,
            onChanged: (v) => setState(() => _paymentMethod = v!),
            title: const Text('Pay at Workshop After Inspection', style: TextStyle(fontWeight: FontWeight.w700)),
          ),
          RadioListTile<String>(
            contentPadding: EdgeInsets.zero,
            value: 'UPI Live App',
            groupValue: _paymentMethod,
            onChanged: (v) => setState(() => _paymentMethod = v!),
            title: const Text('UPI Live App Switch (GPay / PhonePe / Paytm)', style: TextStyle(fontWeight: FontWeight.w700)),
          ),
          RadioListTile<String>(
            contentPadding: EdgeInsets.zero,
            value: 'Card / NetBanking',
            groupValue: _paymentMethod,
            onChanged: (v) => setState(() => _paymentMethod = v!),
            title: const Text('Card / NetBanking (Razorpay Checkout)', style: TextStyle(fontWeight: FontWeight.w700)),
          ),

          // Summary Card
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
                  Row(mainAxisAlignment: MainAxisAlignment.spaceBetween, children: [
                    const Text('Services Subtotal'),
                    Text('₹$subtotal', style: const TextStyle(fontWeight: FontWeight.w700)),
                  ]),
                  if (_discount > 0) ...[
                    const SizedBox(height: 4),
                    Row(mainAxisAlignment: MainAxisAlignment.spaceBetween, children: [
                      Text('Coupon Discount ($_appliedCoupon)', style: const TextStyle(color: NandhiColors.emeraldGreen)),
                      Text('-₹$_discount',
                          style: const TextStyle(fontWeight: FontWeight.w700, color: NandhiColors.emeraldGreen)),
                    ]),
                  ],
                  const Divider(height: 16),
                  Row(mainAxisAlignment: MainAxisAlignment.spaceBetween, children: [
                    const Text('Estimated Total (incl. GST)', style: TextStyle(fontWeight: FontWeight.w800)),
                    Text('₹$total',
                        style: const TextStyle(fontSize: 18, fontWeight: FontWeight.w900, color: NandhiColors.primaryBlue)),
                  ]),
                ],
              ),
            ),
          ),
          const SizedBox(height: 16),
          ElevatedButton(
            onPressed: (_processingPayment || selectedVehicle == null)
                ? null
                : () => _confirmBooking(repo, selectedVehicle, total),
            style: ElevatedButton.styleFrom(minimumSize: const Size.fromHeight(50)),
            child: _processingPayment
                ? const SizedBox(
                    width: 22,
                    height: 22,
                    child: CircularProgressIndicator(color: Colors.white, strokeWidth: 2.5),
                  )
                : Text(
                    'Confirm Booking • ₹$total',
                    style: const TextStyle(fontWeight: FontWeight.w800, fontSize: 15),
                  ),
          ),
        ],
      ),
    );
  }
}
