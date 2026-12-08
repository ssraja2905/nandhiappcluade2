import '../../utils/location_rationale.dart';
import 'package:flutter/material.dart';
import 'package:provider/provider.dart';
import '../../models/models.dart';
import '../../repository/nandhi_repository.dart';
import '../../services/google_maps_service.dart';
import '../../theme/nandhi_theme.dart';
import '../../utils/platform_bridge.dart';
import '../../viewmodels/auth_viewmodel.dart';
import '../../widgets/brand_widgets.dart';
import '../../widgets/live_tracking_widget.dart';
import 'workshop_availability_screen.dart';

// Settlements and banking details screen

class WorkshopSettlementsScreen extends StatelessWidget {
  final String workshopId;

  const WorkshopSettlementsScreen({super.key, required this.workshopId});

  Future<void> _showWithdrawalDialog(BuildContext context, NandhiRepository repo, Workshop ws) async {
    final amtCtrl = TextEditingController(text: ws.unsettledEarnings.toString());
    await showDialog(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('Request Payout Settlement'),
        content: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text('Available Unsettled Balance: ₹${ws.unsettledEarnings}', style: const TextStyle(fontWeight: FontWeight.w700)),
            const SizedBox(height: 10),
            TextField(
              controller: amtCtrl,
              keyboardType: TextInputType.number,
              decoration: const InputDecoration(labelText: 'Withdrawal Amount (₹)'),
            ),
          ],
        ),
        actions: [
          TextButton(onPressed: () => Navigator.pop(ctx), child: const Text('Cancel')),
          ElevatedButton(
            onPressed: () {
              final amt = int.tryParse(amtCtrl.text.trim()) ?? 0;
              final err = repo.requestSettlementWithdrawal(ws.id, amt);
              Navigator.pop(ctx);
              ScaffoldMessenger.of(context).showSnackBar(
                SnackBar(content: Text(err ?? 'Withdrawal request for ₹$amt sent to Admin!')),
              );
            },
            child: const Text('Submit Request'),
          ),
        ],
      ),
    );
    amtCtrl.dispose();
  }

  Future<void> _showBankingDialog(BuildContext context, NandhiRepository repo, Workshop ws) async {
    final b = ws.bankingDetails;
    final holderCtrl = TextEditingController(text: b?.accountHolderName ?? ws.ownerName);
    final bankCtrl = TextEditingController(text: b?.bankName ?? 'HDFC Bank Ltd');
    final accCtrl = TextEditingController(text: b?.accountNumber ?? '50200018849103');
    final ifscCtrl = TextEditingController(text: b?.ifscCode ?? 'HDFC0001234');
    final upiCtrl = TextEditingController(text: ws.resolvedUpiId);

    await showDialog(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('Update Payout Banking & UPI'),
        content: SingleChildScrollView(
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              TextField(controller: holderCtrl, decoration: const InputDecoration(labelText: 'Account Holder Name')),
              const SizedBox(height: 8),
              TextField(controller: bankCtrl, decoration: const InputDecoration(labelText: 'Bank Name')),
              const SizedBox(height: 8),
              TextField(controller: accCtrl, decoration: const InputDecoration(labelText: 'Account Number')),
              const SizedBox(height: 8),
              TextField(controller: ifscCtrl, decoration: const InputDecoration(labelText: 'IFSC Code')),
              const SizedBox(height: 8),
              TextField(controller: upiCtrl, decoration: const InputDecoration(labelText: 'UPI ID (VPA)')),
            ],
          ),
        ),
        actions: [
          TextButton(onPressed: () => Navigator.pop(ctx), child: const Text('Cancel')),
          ElevatedButton(
            onPressed: () {
              final acc = accCtrl.text.trim();
              repo.updateWorkshopBanking(
                ws.id,
                WorkshopBankingDetails(
                  accountHolderName: holderCtrl.text.trim(),
                  bankName: bankCtrl.text.trim(),
                  accountNumber: acc,
                  ifscCode: ifscCtrl.text.trim().toUpperCase(),
                  branchName: b?.branchName ?? 'Main Branch',
                  upiId: upiCtrl.text.trim(),
                ),
              );
              Navigator.pop(ctx);
              ScaffoldMessenger.of(context).showSnackBar(
                const SnackBar(content: Text('Banking payout details saved!')),
              );
            },
            child: const Text('Save Bank Details'),
          ),
        ],
      ),
    );
    holderCtrl.dispose();
    bankCtrl.dispose();
    accCtrl.dispose();
    ifscCtrl.dispose();
    upiCtrl.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final repo = context.watch<NandhiRepository>();
    final ws = repo.workshops.where((w) => w.id == workshopId).firstOrNull ?? repo.fallbackWorkshop;
    final withdrawals = repo.settlementWithdrawals.where((s) => s.workshopId == ws.id).toList();

    return ListView(
      padding: const EdgeInsets.fromLTRB(16, 12, 16, 28),
      children: [
        Container(
          padding: const EdgeInsets.all(16),
          decoration: BoxDecoration(
            gradient: const LinearGradient(colors: [NandhiColors.secondaryNavy, NandhiColors.primaryBlueDark]),
            borderRadius: BorderRadius.circular(18),
          ),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              const Text('Unsettled Workshop Earnings', style: TextStyle(color: Color(0xFFCBD5E1), fontSize: 12.5)),
              const SizedBox(height: 4),
              Text('₹${ws.unsettledEarnings}',
                  style: const TextStyle(color: Colors.white, fontSize: 30, fontWeight: FontWeight.w900)),
              const SizedBox(height: 12),
              Row(
                children: [
                  Expanded(
                    child: ElevatedButton.icon(
                      onPressed: ws.unsettledEarnings > 0 ? () => _showWithdrawalDialog(context, repo, ws) : null,
                      icon: const Icon(Icons.account_balance, size: 17),
                      label: const Text('Withdraw Payout'),
                    ),
                  ),
                  const SizedBox(width: 8),
                  OutlinedButton.icon(
                    style: OutlinedButton.styleFrom(foregroundColor: Colors.white, side: const BorderSide(color: Colors.white54)),
                    onPressed: () => _showBankingDialog(context, repo, ws),
                    icon: const Icon(Icons.edit, size: 16),
                    label: const Text('Bank'),
                  ),
                ],
              ),
            ],
          ),
        ),
        const SizedBox(height: 12),
        Card(
          elevation: 0,
          shape: RoundedRectangleBorder(
            borderRadius: BorderRadius.circular(14),
            side: BorderSide(color: Theme.of(context).dividerColor),
          ),
          child: ListTile(
            leading: const Icon(Icons.account_balance_outlined, color: NandhiColors.primaryBlue),
            title: Text(ws.bankingDetails?.bankName ?? 'HDFC Bank Ltd', style: const TextStyle(fontWeight: FontWeight.w800)),
            subtitle: Text('${ws.bankingDetails?.maskedAccountNumber ?? 'XXXX 9103'} • IFSC: ${ws.bankingDetails?.ifscCode ?? 'HDFC0001234'}\nUPI: ${ws.resolvedUpiId}'),
            isThreeLine: true,
          ),
        ),
        const SizedBox(height: 16),
        const Text('Settlement History', style: TextStyle(fontSize: 16, fontWeight: FontWeight.w800)),
        const SizedBox(height: 8),
        if (withdrawals.isEmpty)
          const Text('No withdrawal requests yet.')
        else
          ...withdrawals.map(
            (s) => Card(
              elevation: 0,
              margin: const EdgeInsets.only(bottom: 8),
              shape: RoundedRectangleBorder(
                borderRadius: BorderRadius.circular(12),
                side: BorderSide(color: Theme.of(context).dividerColor),
              ),
              child: ListTile(
                title: Text('₹${s.amount} • ${s.bankName}', style: const TextStyle(fontWeight: FontWeight.w800)),
                subtitle: Text('${s.createdAt}${s.transactionRef != null ? '\nRef: ${s.transactionRef}' : ''}'),
                isThreeLine: s.transactionRef != null,
                trailing: StatusBadge(
                  text: s.status.display,
                  color: s.status == SettlementWithdrawalStatus.confirmed
                      ? NandhiColors.emeraldGreen
                      : (s.status == SettlementWithdrawalStatus.rejected
                          ? NandhiColors.errorRed
                          : NandhiColors.accentOrange),
                ),
              ),
            ),
          ),
      ],
    );
  }
}

// Workshop profile editor (logo, facilities, and map pin)

class WorkshopProfileScreen extends StatefulWidget {
  final String workshopId;

  const WorkshopProfileScreen({super.key, required this.workshopId});

  @override
  State<WorkshopProfileScreen> createState() => _WorkshopProfileScreenState();
}

class _WorkshopProfileScreenState extends State<WorkshopProfileScreen> {
  static const List<String> _allFacilities = [
    'AC Customer Lounge',
    'High-Speed Wi-Fi',
    'Free Pickup & Drop',
    'Live CCTV Bay View',
    'UPI / Card Accepted',
    '24x7 Towing',
    'Free Wi-Fi & Lounge',
    'OEM Diagnostic Scanner',
    'Cashless Insurance',
    '3D Wheel Alignment',
    '100% Genuine Spares',
    'EV Charging Bay',
    'Express 60-Min Service',
  ];

  late TextEditingController _nameCtrl;
  late TextEditingController _ownerCtrl;
  late TextEditingController _phoneCtrl;
  late TextEditingController _emailCtrl;
  late TextEditingController _addrCtrl;
  late TextEditingController _locCtrl;
  late TextEditingController _cityCtrl;
  late TextEditingController _pinCtrl;
  late TextEditingController _hoursCtrl;
  late TextEditingController _gstCtrl;
  late TextEditingController _aboutCtrl;
  double _lat = 11.0168;
  double _lon = 76.9558;
  bool _doorstep = true;
  late Set<String> _selectedFacilities;
  late List<String> _availableFacilities;
  String? _loadedWsSignature;
  bool _locatingGps = false;

  @override
  void initState() {
    super.initState();
    _nameCtrl = TextEditingController();
    _ownerCtrl = TextEditingController();
    _phoneCtrl = TextEditingController();
    _emailCtrl = TextEditingController();
    _addrCtrl = TextEditingController();
    _locCtrl = TextEditingController();
    _cityCtrl = TextEditingController();
    _pinCtrl = TextEditingController();
    _hoursCtrl = TextEditingController();
    _gstCtrl = TextEditingController();
    _aboutCtrl = TextEditingController();
    _selectedFacilities = {};
    _availableFacilities = List<String>.from(_allFacilities);
  }

  void _syncFromWorkshop(Workshop ws, User? currentUser) {
    final userPhone = (currentUser?.phone ?? '').trim();
    final effectivePhone = (ws.phone.trim().isEmpty || ws.phone.contains('77080')) && userPhone.isNotEmpty
        ? userPhone
        : ws.phone;
    final sig = [
      ws.id,
      ws.name,
      ws.ownerName,
      effectivePhone,
      ws.email,
      ws.address,
      ws.locality,
      ws.city,
      ws.pincode,
      ws.openingHours,
      ws.gstNumber,
      ws.about,
      ws.latitude.toStringAsFixed(5),
      ws.longitude.toStringAsFixed(5),
      ws.isDoorstepAvailable,
      ws.amenities.join(','),
      ws.logoBase64?.length ?? 0,
    ].join('|');
    if (_loadedWsSignature == sig) return;
    _loadedWsSignature = sig;
    _nameCtrl.text = ws.name;
    _ownerCtrl.text = ws.ownerName;
    _phoneCtrl.text = effectivePhone;
    _emailCtrl.text = ws.email.trim().isNotEmpty ? ws.email : (currentUser?.email ?? '');
    _addrCtrl.text = ws.address;
    _locCtrl.text = ws.locality;
    _cityCtrl.text = ws.city;
    _pinCtrl.text = ws.pincode;
    _hoursCtrl.text = ws.openingHours;
    _gstCtrl.text = ws.gstNumber;
    _aboutCtrl.text = ws.about;
    _lat = ws.latitude;
    _lon = ws.longitude;
    _doorstep = ws.isDoorstepAvailable;
    _selectedFacilities = Set<String>.from(ws.amenities);
    final merged = <String>[
      ...ws.amenities,
      ..._allFacilities.where((f) => !ws.amenities.contains(f)),
    ];
    _availableFacilities = merged;
  }

  Future<void> _showAddCustomFacilityDialog(NandhiRepository repo, Workshop ws) async {
    final ctrl = TextEditingController();
    await showDialog(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('Add Custom Facility'),
        content: TextField(
          controller: ctrl,
          autofocus: true,
          decoration: const InputDecoration(
            labelText: 'Facility Name',
            hintText: 'e.g. Nitrogen Tyre Fill, Free Tea & Coffee',
          ),
        ),
        actions: [
          TextButton(onPressed: () => Navigator.pop(ctx), child: const Text('Cancel')),
          ElevatedButton(
            onPressed: () {
              final label = ctrl.text.trim();
              if (label.isEmpty) return;
              setState(() {
                if (!_availableFacilities.contains(label)) {
                  _availableFacilities = [label, ..._availableFacilities];
                }
                _selectedFacilities.add(label);
              });
              repo.updateWorkshopFacilities(ws.id, _selectedFacilities.toList());
              Navigator.pop(ctx);
              ScaffoldMessenger.of(context).showSnackBar(
                SnackBar(content: Text('"$label" enabled in Customer About & Info')),
              );
            },
            child: const Text('Add & Enable'),
          ),
        ],
      ),
    );
    ctrl.dispose();
  }

  @override
  void dispose() {
    _nameCtrl.dispose();
    _ownerCtrl.dispose();
    _phoneCtrl.dispose();
    _emailCtrl.dispose();
    _addrCtrl.dispose();
    _locCtrl.dispose();
    _cityCtrl.dispose();
    _pinCtrl.dispose();
    _hoursCtrl.dispose();
    _gstCtrl.dispose();
    _aboutCtrl.dispose();
    super.dispose();
  }

  Future<void> _detectCurrentGps(NandhiRepository repo, Workshop ws) async {
    if (!await LocationRationale.ensureAccepted(context)) return;
    setState(() => _locatingGps = true);
    final res = await PlatformBridge.getCurrentLocation();
    if (!mounted) return;
    if (res.isSuccess && res.latitude != null && res.longitude != null) {
      final newLat = res.latitude!;
      final newLon = res.longitude!;
      final geo = await GoogleMapsService.instance.reverseGeocode(newLat, newLon);
      if (!mounted) return;
      setState(() {
        _locatingGps = false;
        _lat = newLat;
        _lon = newLon;
        if (geo != null) {
          if (geo.city.isNotEmpty) _cityCtrl.text = geo.city;
          if (geo.locality.isNotEmpty) _locCtrl.text = geo.locality;
          if (geo.pincode.isNotEmpty) _pinCtrl.text = geo.pincode;
        }
      });
      repo.updateWorkshopLocation(
        workshopId: ws.id,
        latitude: _lat,
        longitude: _lon,
        city: _cityCtrl.text,
        pincode: _pinCtrl.text,
        locality: _locCtrl.text,
      );
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text('Workshop GPS updated to ${_lat.toStringAsFixed(4)}, ${_lon.toStringAsFixed(4)}')),
      );
    } else {
      setState(() => _locatingGps = false);
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(content: Text('GPS unavailable — tap directly on the map below to drop your workshop pin.')),
      );
    }
  }

  @override
  Widget build(BuildContext context) {
    final repo = context.watch<NandhiRepository>();
    final authVm = context.watch<AuthViewModel>();
    final currentUser = authVm.currentUser;
    final ws = repo.workshops.where((w) => w.id == widget.workshopId).firstOrNull ?? repo.fallbackWorkshop;
    _syncFromWorkshop(ws, currentUser);

    return ListView(
      padding: const EdgeInsets.fromLTRB(16, 12, 16, 36),
      children: [
        if (currentUser != null)
          Card(
            elevation: 0,
            margin: const EdgeInsets.only(bottom: 12),
            shape: RoundedRectangleBorder(
              borderRadius: BorderRadius.circular(14),
              side: BorderSide(color: Theme.of(context).dividerColor),
            ),
            child: ListTile(
              leading: CircleAvatar(
                backgroundColor: NandhiColors.primaryBlue,
                child: Text(
                  (currentUser.name.isNotEmpty ? currentUser.name[0] : 'W').toUpperCase(),
                  style: const TextStyle(color: Colors.white, fontWeight: FontWeight.w800),
                ),
              ),
              title: Text(currentUser.name, style: const TextStyle(fontWeight: FontWeight.w800, fontSize: 14.5)),
              subtitle: Text(
                '${currentUser.email}${currentUser.phone.trim().isNotEmpty ? '\n${currentUser.phone}' : ''}',
                style: TextStyle(fontSize: 12, color: Theme.of(context).colorScheme.onSurfaceVariant),
              ),
              isThreeLine: currentUser.phone.trim().isNotEmpty,
            ),
          ),
        Row(
          children: [
            WorkshopLogoBadge(workshop: ws, size: 62, radius: 14),
            const SizedBox(width: 12),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(ws.name, style: const TextStyle(fontSize: 16, fontWeight: FontWeight.w800)),
                  Text('Update logo, GPS coordinates & verified site facilities',
                      style: TextStyle(fontSize: 12, color: Theme.of(context).colorScheme.onSurfaceVariant)),
                ],
              ),
            ),
            Column(
              crossAxisAlignment: CrossAxisAlignment.end,
              children: [
                OutlinedButton.icon(
                  onPressed: () async {
                    final b64 = await PlatformBridge.pickImageBase64();
                    if (b64 != null && b64.isNotEmpty) {
                      if (b64.length > 750000) {
                        if (context.mounted) {
                          ScaffoldMessenger.of(context).showSnackBar(
                            const SnackBar(content: Text('Selected logo exceeds Firestore 750 KB limit. Please choose a smaller image.')),
                          );
                        }
                        return;
                      }
                      repo.updateWorkshopLogo(ws.id, b64);
                      if (context.mounted) {
                        ScaffoldMessenger.of(context).showSnackBar(
                          const SnackBar(content: Text('Workshop logo updated on cloud!')),
                        );
                      }
                    }
                  },
                  icon: const Icon(Icons.photo_camera_outlined, size: 17),
                  label: const Text('Logo'),
                ),
                if ((ws.logoBase64 ?? '').isNotEmpty)
                  TextButton(
                    onPressed: () {
                      repo.updateWorkshopLogo(ws.id, '');
                      ScaffoldMessenger.of(context).showSnackBar(
                        const SnackBar(content: Text('Workshop logo cleared on cloud.')),
                      );
                    },
                    style: TextButton.styleFrom(
                      foregroundColor: NandhiColors.errorRed,
                      visualDensity: VisualDensity.compact,
                    ),
                    child: const Text('Remove Logo', style: TextStyle(fontSize: 11.5)),
                  ),
              ],
            ),
          ],
        ),
        const SizedBox(height: 12),

        OutlinedButton.icon(
          onPressed: () => Navigator.of(context).push(
            MaterialPageRoute(builder: (_) => WorkshopAvailabilityScreen(workshopId: ws.id)),
          ),
          icon: const Icon(Icons.schedule),
          label: const Text('Manage Working Days, Slots & Holidays'),
        ),
        const SizedBox(height: 14),

        // Interactive Map Pin Drop + GPS Button
        Row(
          children: [
            const Expanded(
              child: Text('Workshop Map Location Pin', style: TextStyle(fontWeight: FontWeight.w800, fontSize: 15)),
            ),
            TextButton.icon(
              onPressed: _locatingGps ? null : () => _detectCurrentGps(repo, ws),
              icon: _locatingGps
                  ? const SizedBox(width: 14, height: 14, child: CircularProgressIndicator(strokeWidth: 2))
                  : const Icon(Icons.my_location, size: 16),
              label: const Text('Use GPS'),
            ),
          ],
        ),
        InteractiveWorkshopMapWidget(
          latitude: _lat,
          longitude: _lon,
          label: ws.name,
          height: 200,
          onPinDropped: (newLat, newLon) async {
            setState(() {
              _lat = newLat;
              _lon = newLon;
            });
            final geo = await GoogleMapsService.instance.reverseGeocode(newLat, newLon);
            if (mounted && geo != null) {
              setState(() {
                if (geo.city.isNotEmpty) _cityCtrl.text = geo.city;
                if (geo.locality.isNotEmpty) _locCtrl.text = geo.locality;
                if (geo.pincode.isNotEmpty) _pinCtrl.text = geo.pincode;
              });
            }
            repo.updateWorkshopLocation(
              workshopId: ws.id,
              latitude: newLat,
              longitude: newLon,
              city: _cityCtrl.text,
              pincode: _pinCtrl.text,
              locality: _locCtrl.text,
            );
          },
        ),
        const SizedBox(height: 6),
        Text(
          'Pinned Coordinates: ${_lat.toStringAsFixed(5)}, ${_lon.toStringAsFixed(5)} (Auto-persisted)',
          style: const TextStyle(fontSize: 11.5, fontWeight: FontWeight.w700, color: NandhiColors.primaryBlue),
        ),
        const SizedBox(height: 14),

        TextField(controller: _nameCtrl, decoration: const InputDecoration(labelText: 'Workshop Name')),
        const SizedBox(height: 8),
        Row(
          children: [
            Expanded(child: TextField(controller: _ownerCtrl, decoration: const InputDecoration(labelText: 'Owner Name'))),
            const SizedBox(width: 8),
            Expanded(child: TextField(controller: _phoneCtrl, decoration: const InputDecoration(labelText: 'Phone'))),
          ],
        ),
        const SizedBox(height: 8),
        TextField(
          controller: _emailCtrl,
          keyboardType: TextInputType.emailAddress,
          decoration: const InputDecoration(labelText: 'Workshop Contact Email'),
        ),
        const SizedBox(height: 8),
        TextField(controller: _addrCtrl, decoration: const InputDecoration(labelText: 'Street Address')),
        const SizedBox(height: 8),
        Row(
          children: [
            Expanded(child: TextField(controller: _locCtrl, decoration: const InputDecoration(labelText: 'Locality'))),
            const SizedBox(width: 8),
            Expanded(child: TextField(controller: _cityCtrl, decoration: const InputDecoration(labelText: 'City'))),
            const SizedBox(width: 8),
            SizedBox(
              width: 96,
              child: TextField(controller: _pinCtrl, decoration: const InputDecoration(labelText: 'Pincode')),
            ),
          ],
        ),
        const SizedBox(height: 8),
        Row(
          children: [
            Expanded(child: TextField(controller: _hoursCtrl, decoration: const InputDecoration(labelText: 'Opening Hours'))),
            const SizedBox(width: 8),
            Expanded(child: TextField(controller: _gstCtrl, decoration: const InputDecoration(labelText: 'GSTIN'))),
          ],
        ),
        const SizedBox(height: 8),
        TextField(controller: _aboutCtrl, maxLines: 2, decoration: const InputDecoration(labelText: 'About Workshop')),
        SwitchListTile(
          contentPadding: EdgeInsets.zero,
          title: const Text('Doorstep Pickup & Drop Available', style: TextStyle(fontWeight: FontWeight.w700)),
          value: _doorstep,
          onChanged: (v) => setState(() => _doorstep = v),
        ),

        const SizedBox(height: 12),
        Card(
          elevation: 0,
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
                    const Icon(Icons.verified_outlined, color: NandhiColors.primaryBlue, size: 20),
                    const SizedBox(width: 8),
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          const Text(
                            'Facilities Visible in Customer About & Info',
                            style: TextStyle(fontWeight: FontWeight.w800, fontSize: 14),
                          ),
                          Text(
                            '${_selectedFacilities.length} of ${_availableFacilities.length} enabled • Toggle ON/OFF to show or hide in Customer app',
                            style: TextStyle(fontSize: 11.5, color: Theme.of(context).colorScheme.onSurfaceVariant),
                          ),
                        ],
                      ),
                    ),
                  ],
                ),
                const SizedBox(height: 8),
                Wrap(
                  spacing: 8,
                  runSpacing: 6,
                  children: [
                    OutlinedButton.icon(
                      onPressed: () {
                        setState(() => _selectedFacilities = Set<String>.from(_availableFacilities));
                        repo.updateWorkshopFacilities(ws.id, _selectedFacilities.toList());
                      },
                      icon: const Icon(Icons.check_circle_outline, size: 16),
                      label: const Text('Enable All'),
                    ),
                    OutlinedButton.icon(
                      onPressed: () {
                        setState(() => _selectedFacilities.clear());
                        repo.updateWorkshopFacilities(ws.id, const []);
                      },
                      icon: const Icon(Icons.unpublished_outlined, size: 16),
                      label: const Text('Disable All'),
                    ),
                    FilledButton.tonalIcon(
                      onPressed: () => _showAddCustomFacilityDialog(repo, ws),
                      icon: const Icon(Icons.add, size: 16),
                      label: const Text('Add Facility'),
                    ),
                  ],
                ),
                const Divider(height: 16),
                ..._availableFacilities.map((f) {
                  final enabled = _selectedFacilities.contains(f);
                  return SwitchListTile(
                    dense: true,
                    contentPadding: EdgeInsets.zero,
                    title: Text(
                      f,
                      style: TextStyle(
                        fontSize: 13.5,
                        fontWeight: enabled ? FontWeight.w700 : FontWeight.w500,
                      ),
                    ),
                    subtitle: Text(
                      enabled ? 'Visible to customers in About & Info' : 'Hidden from customers',
                      style: TextStyle(
                        fontSize: 11,
                        color: enabled ? NandhiColors.emeraldGreen : Theme.of(context).colorScheme.onSurfaceVariant,
                      ),
                    ),
                    value: enabled,
                    onChanged: (v) {
                      setState(() {
                        if (v) {
                          _selectedFacilities.add(f);
                        } else {
                          _selectedFacilities.remove(f);
                        }
                      });
                      repo.updateWorkshopFacilities(ws.id, _selectedFacilities.toList());
                    },
                  );
                }),
              ],
            ),
          ),
        ),
        const SizedBox(height: 16),
        ElevatedButton.icon(
          onPressed: () {
            repo.updateWorkshopProfileImmediate(
              ws.id,
              WorkshopProfileUpdate(
                name: _nameCtrl.text.trim(),
                ownerName: _ownerCtrl.text.trim(),
                phone: _phoneCtrl.text.trim(),
                email: _emailCtrl.text.trim(),
                address: _addrCtrl.text.trim(),
                locality: _locCtrl.text.trim(),
                city: _cityCtrl.text.trim(),
                state: 'Tamil Nadu',
                pincode: _pinCtrl.text.trim(),
                openingHours: _hoursCtrl.text.trim(),
                weeklyHolidays: ws.weeklyHolidays,
                about: _aboutCtrl.text.trim(),
                gstNumber: _gstCtrl.text.trim(),
                amenities: _selectedFacilities.toList(),
                isDoorstepAvailable: _doorstep,
                latitude: _lat,
                longitude: _lon,
                logoBase64: ws.logoBase64,
              ),
              createRequest: false,
            );
            ScaffoldMessenger.of(context).showSnackBar(
              const SnackBar(content: Text('Workshop profile, GPS pin & verified facilities saved!')),
            );
          },
          style: ElevatedButton.styleFrom(minimumSize: const Size.fromHeight(48)),
          icon: const Icon(Icons.save),
          label: const Text('Save Profile, Pin & Facilities'),
        ),
        const SizedBox(height: 12),
        Row(
          children: [
            Expanded(
              child: OutlinedButton.icon(
                onPressed: () {
                  final authVm = context.read<AuthViewModel>();
                  showChangePasswordDialog(
                    context,
                    onSubmit: (cur, next) => authVm.changePasswordAsync(
                      currentPassword: cur,
                      newPassword: next,
                    ),
                  );
                },
                icon: const Icon(Icons.lock_reset_rounded, color: NandhiColors.nandhiRed),
                label: const Text('Change Password'),
              ),
            ),
            const SizedBox(width: 10),
            Expanded(
              child: OutlinedButton.icon(
                style: OutlinedButton.styleFrom(foregroundColor: NandhiColors.errorRed),
                onPressed: () => context.read<AuthViewModel>().signOut(),
                icon: const Icon(Icons.logout_rounded),
                label: const Text('Sign Out'),
              ),
            ),
          ],
        ),
        const SizedBox(height: 16),
        Card(
          elevation: 0,
          shape: RoundedRectangleBorder(
            borderRadius: BorderRadius.circular(14),
            side: BorderSide(color: Theme.of(context).dividerColor),
          ),
          child: Column(
            children: [
              ListTile(
                leading: const Icon(Icons.notifications_active_outlined, color: NandhiColors.nandhiRed),
                title: const Text('Push Alerts (New Bookings & Updates)', style: TextStyle(fontWeight: FontWeight.w700, fontSize: 13.5)),
                subtitle: const Text('Manage workshop booking received notifications'),
                trailing: const Icon(Icons.chevron_right),
                onTap: () => showPushNotificationSettingsDialog(context),
              ),
              const Divider(height: 1),
              ListTile(
                leading: const Icon(Icons.verified_user_outlined, color: NandhiColors.emeraldGreen),
                title: const Text('Privacy Policy & Data Safety', style: TextStyle(fontWeight: FontWeight.w700, fontSize: 13.5)),
                trailing: const Icon(Icons.open_in_new, size: 18),
                onTap: () => PlatformBridge.openUrl('https://www.nandhiapp.co.in/privacy'),
              ),
              const Divider(height: 1),
              ListTile(
                leading: const Icon(Icons.delete_forever_outlined, color: NandhiColors.errorRed),
                title: const Text('Delete Partner Account', style: TextStyle(fontWeight: FontWeight.w700, fontSize: 13.5, color: NandhiColors.errorRed)),
                onTap: () async {
                  final ok = await showDialog<bool>(
                    context: context,
                    builder: (ctx) => AlertDialog(
                      title: const Text('Delete Partner Account?', style: TextStyle(fontWeight: FontWeight.w800)),
                      content: const Text(
                        'This permanently deletes your partner login and personal data and closes your workshop listing. Past bookings and invoices are kept without personal details for tax records. This cannot be undone.',
                      ),
                      actions: [
                        TextButton(onPressed: () => Navigator.pop(ctx, false), child: const Text('Cancel')),
                        ElevatedButton(
                          style: ElevatedButton.styleFrom(backgroundColor: NandhiColors.errorRed, foregroundColor: Colors.white),
                          onPressed: () => Navigator.pop(ctx, true),
                          child: const Text('Delete My Account'),
                        ),
                      ],
                    ),
                  );
                  if (ok == true && context.mounted) {
                    final deleteError = await context.read<AuthViewModel>().deleteAccountAsync();
                    if (deleteError != null && context.mounted) {
                      ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(deleteError)));
                    }
                  }
                },
              ),
            ],
          ),
        ),
      ],
    );
  }
}
