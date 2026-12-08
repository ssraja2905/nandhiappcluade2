import 'package:flutter/material.dart';
import 'package:provider/provider.dart';
import '../../models/models.dart';
import '../../repository/nandhi_repository.dart';
import '../../theme/nandhi_theme.dart';
import '../../viewmodels/app_viewmodel.dart';
import '../../viewmodels/auth_viewmodel.dart';
import '../../widgets/brand_widgets.dart';
import '../../widgets/live_tracking_widget.dart';
import 'booking_detail_screen.dart';
import 'booking_flow_screen.dart';
import 'customer_bookings_list_screen.dart';
import 'customer_secondary_screens.dart';
import 'workshop_detail_screen.dart';

/// Customer home screen.
class CustomerHomeScreen extends StatefulWidget {
  final VoidCallback? onOpenNearbyMap;

  const CustomerHomeScreen({super.key, this.onOpenNearbyMap});

  @override
  State<CustomerHomeScreen> createState() => _CustomerHomeScreenState();
}

class _CustomerHomeScreenState extends State<CustomerHomeScreen> {
  final _searchCtrl = TextEditingController();
  String _searchQuery = '';

  @override
  void dispose() {
    _searchCtrl.dispose();
    super.dispose();
  }

  void _showNotificationsSheet(NandhiRepository repo) {
    final items = repo.notifications.where((n) => n.recipientRole == UserRole.customer).toList();
    showModalBottomSheet(
      context: context,
      showDragHandle: true,
      builder: (ctx) => Padding(
        padding: const EdgeInsets.fromLTRB(16, 0, 16, 20),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Row(
              children: [
                const Expanded(
                  child: Text('Notifications', style: TextStyle(fontSize: 17, fontWeight: FontWeight.w800)),
                ),
                TextButton(
                  onPressed: () {
                    repo.markNotificationsRead(UserRole.customer);
                    Navigator.pop(ctx);
                  },
                  child: const Text('Mark all read'),
                ),
              ],
            ),
            const SizedBox(height: 8),
            if (items.isEmpty)
              const Padding(
                padding: EdgeInsets.symmetric(vertical: 28),
                child: Center(child: Text('No notifications yet.')),
              )
            else
              Flexible(
                child: ListView.separated(
                  shrinkWrap: true,
                  itemCount: items.length,
                  separatorBuilder: (_, __) => const Divider(height: 1),
                  itemBuilder: (_, i) {
                    final n = items[i];
                    return ListTile(
                      contentPadding: EdgeInsets.zero,
                      leading: CircleAvatar(
                        backgroundColor: n.isRead ? NandhiColors.canvasCoolGrey100 : NandhiColors.primaryBlueSoft,
                        child: Icon(
                          Icons.notifications_active,
                          size: 18,
                          color: n.isRead ? NandhiColors.textSecondary : NandhiColors.primaryBlue,
                        ),
                      ),
                      title: Text(
                        n.title,
                        style: TextStyle(fontWeight: n.isRead ? FontWeight.w600 : FontWeight.w800, fontSize: 13.5),
                      ),
                      subtitle: Text('${n.message} • ${n.timestamp}', style: const TextStyle(fontSize: 12)),
                    );
                  },
                ),
              ),
          ],
        ),
      ),
    );
  }

  void _showVehicleSwitcher(NandhiRepository repo, AppViewModel appVm) {
    showModalBottomSheet(
      context: context,
      showDragHandle: true,
      builder: (ctx) => Padding(
        padding: const EdgeInsets.fromLTRB(16, 0, 16, 24),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            const Text('Switch Active Vehicle', style: TextStyle(fontSize: 17, fontWeight: FontWeight.w800)),
            const SizedBox(height: 10),
            ...repo.vehicles.map(
              (v) => ListTile(
                leading: Icon(
                  v.type == VehicleType.bike ? Icons.two_wheeler : Icons.directions_car_filled,
                  color: v.isDefault ? NandhiColors.nandhiRed : null,
                ),
                title: Text('${v.make} ${v.model}', style: const TextStyle(fontWeight: FontWeight.w700)),
                subtitle: Text('${v.regNumber} • ${v.fuelType.display} • ${v.odometerKm} km'),
                trailing: v.isDefault
                    ? const StatusBadge(text: 'Active', color: NandhiColors.emeraldGreen)
                    : TextButton(
                        onPressed: () {
                          repo.setDefaultVehicle(v.id);
                          Navigator.pop(ctx);
                        },
                        child: const Text('Select'),
                      ),
              ),
            ),
            const SizedBox(height: 8),
            SizedBox(
              width: double.infinity,
              child: OutlinedButton.icon(
                onPressed: () {
                  Navigator.pop(ctx);
                  appVm.setCustomerTab(3);
                },
                icon: const Icon(Icons.garage_outlined),
                label: const Text('Manage Vehicles in Garage'),
              ),
            ),
          ],
        ),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final repo = context.watch<NandhiRepository>();
    final authVm = context.watch<AuthViewModel>();
    final appVm = context.watch<AppViewModel>();
    final isDark = Theme.of(context).brightness == Brightness.dark;
    final cs = Theme.of(context).colorScheme;

    final activeVehicle = repo.vehicles.where((v) => v.isDefault).firstOrNull ?? repo.vehicles.firstOrNull;
    final activeReminder = repo.reminders.where((r) => !r.isDismissed).firstOrNull;
    final activeBooking = repo.bookings.where((b) => b.status.isOngoing).firstOrNull;
    final unreadCount = repo.notifications.where((n) => n.recipientRole == UserRole.customer && !n.isRead).length;

    final activeWorkshops = repo.workshops.where((w) => w.isActive).toList()
      ..sort((a, b) => b.rating.compareTo(a.rating));

    final liveOffers = <(Workshop, WorkshopOffer)>[];
    for (final ws in activeWorkshops) {
      for (final off in ws.offers.where((o) => o.status == ApprovalStatus.approved && o.isActive)) {
        liveOffers.add((ws, off));
      }
    }

    // Inline search matches across workshops and services
    final q = _searchQuery.trim().toLowerCase();
    final matchingWorkshops = q.isEmpty
        ? <Workshop>[]
        : activeWorkshops
            .where((w) =>
                w.name.toLowerCase().contains(q) ||
                w.locality.toLowerCase().contains(q) ||
                w.city.toLowerCase().contains(q))
            .take(4)
            .toList();
    final matchingServices = <(Workshop, WorkshopService)>[];
    if (q.isNotEmpty) {
      for (final ws in activeWorkshops) {
        for (final srv in ws.services.where((s) => !s.isDeleted)) {
          if (srv.name.toLowerCase().contains(q) || srv.description.toLowerCase().contains(q)) {
            matchingServices.add((ws, srv));
            if (matchingServices.length >= 5) break;
          }
        }
        if (matchingServices.length >= 5) break;
      }
    }

    return RefreshIndicator(
      color: NandhiColors.nandhiRed,
      onRefresh: () async {
        await repo.syncAllFromCloud();
      },
      child: ListView(
        padding: const EdgeInsets.fromLTRB(16, 12, 16, 32),
        children: [
          // Header Greeting + Notifications + Bookings Quick Access
          Row(
            children: [
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      'Hello, ${authVm.currentUser?.name.split(' ').first ?? 'Driver'}',
                      style: const TextStyle(fontFamily: 'Sora', fontSize: 19, fontWeight: FontWeight.w800),
                    ),
                    Text(
                      'Your Connected Automotive Hub • ${repo.cloudLastSyncedLabel}',
                      style: TextStyle(fontSize: 11.5, color: cs.onSurfaceVariant, fontWeight: FontWeight.w500),
                    ),
                  ],
                ),
              ),
              IconButton(
                tooltip: 'My Bookings',
                onPressed: () => Navigator.of(context).push(
                  MaterialPageRoute(builder: (_) => const CustomerBookingsListScreen()),
                ),
                icon: const Icon(Icons.event_note_rounded, size: 22),
              ),
              IconButton(
                tooltip: 'Notifications',
                onPressed: () => _showNotificationsSheet(repo),
                icon: Stack(
                  clipBehavior: Clip.none,
                  children: [
                    const Icon(Icons.notifications_outlined, size: 23),
                    if (unreadCount > 0)
                      Positioned(
                        right: -3,
                        top: -3,
                        child: Container(
                          padding: const EdgeInsets.all(4),
                          decoration: const BoxDecoration(color: NandhiColors.nandhiRed, shape: BoxShape.circle),
                          child: Text(
                            '$unreadCount',
                            style: const TextStyle(color: Colors.white, fontSize: 9, fontWeight: FontWeight.w800),
                          ),
                        ),
                      ),
                  ],
                ),
              ),
            ],
          ),
          const SizedBox(height: 10),

          // Connected garage vehicle card
          if (activeVehicle != null)
            Material(
              color: isDark ? NandhiColors.darkSurface : NandhiColors.canvasWhite,
              borderRadius: BorderRadius.circular(20),
              elevation: isDark ? 0 : 2,
              shadowColor: Colors.black12,
              child: InkWell(
                borderRadius: BorderRadius.circular(20),
                onTap: () => _showVehicleSwitcher(repo, appVm),
                child: Container(
                  decoration: BoxDecoration(
                    borderRadius: BorderRadius.circular(20),
                    border: Border.all(
                      color: isDark ? NandhiColors.darkOutline : NandhiColors.canvasCoolGrey200,
                    ),
                  ),
                  padding: const EdgeInsets.all(14),
                  child: Column(
                    children: [
                      Row(
                        children: [
                          Container(
                            width: 48,
                            height: 48,
                            decoration: const BoxDecoration(
                              shape: BoxShape.circle,
                              gradient: LinearGradient(
                                colors: [NandhiColors.nandhiRed, NandhiColors.nandhiRedDark],
                                begin: Alignment.topLeft,
                                end: Alignment.bottomRight,
                              ),
                            ),
                            child: Icon(
                              activeVehicle.type == VehicleType.bike
                                  ? Icons.two_wheeler_rounded
                                  : Icons.directions_car_filled_rounded,
                              color: Colors.white,
                              size: 25,
                            ),
                          ),
                          const SizedBox(width: 12),
                          Expanded(
                            child: Column(
                              crossAxisAlignment: CrossAxisAlignment.start,
                              children: [
                                Text(
                                  '${activeVehicle.make} ${activeVehicle.model}',
                                  style: const TextStyle(fontWeight: FontWeight.w800, fontSize: 15.5),
                                ),
                                const SizedBox(height: 2),
                                Text(
                                  '${activeVehicle.year} • ${activeVehicle.fuelType.display} • ${activeVehicle.tyreSize}',
                                  style: TextStyle(fontSize: 11.5, color: cs.onSurfaceVariant),
                                ),
                              ],
                            ),
                          ),
                          Column(
                            crossAxisAlignment: CrossAxisAlignment.end,
                            children: [
                              HsrpNumberPlate(regNumber: activeVehicle.regNumber),
                              const SizedBox(height: 4),
                              Text(
                                'Switch ▾',
                                style: TextStyle(
                                  fontSize: 10.5,
                                  fontWeight: FontWeight.w700,
                                  color: cs.primary,
                                ),
                              ),
                            ],
                          ),
                        ],
                      ),
                      const Padding(
                        padding: EdgeInsets.symmetric(vertical: 10),
                        child: Divider(height: 1),
                      ),
                      Row(
                        children: [
                          const _PassportStatusPill(
                            icon: Icons.verified_user_rounded,
                            label: 'Insurance Active',
                            color: NandhiColors.emeraldGreen,
                            bgColor: NandhiColors.successGreenBg,
                          ),
                          const SizedBox(width: 8),
                          const _PassportStatusPill(
                            icon: Icons.eco_rounded,
                            label: 'PUC Valid',
                            color: NandhiColors.primaryBlue,
                            bgColor: NandhiColors.primaryBlueSoft,
                          ),
                          const Spacer(),
                          InkWell(
                            onTap: () => appVm.setCustomerTab(3),
                            borderRadius: BorderRadius.circular(8),
                            child: const Padding(
                              padding: EdgeInsets.symmetric(horizontal: 4, vertical: 2),
                              child: Row(
                                mainAxisSize: MainAxisSize.min,
                                children: [
                                  Text(
                                    'Reminders',
                                    style: TextStyle(
                                      fontSize: 11.5,
                                      fontWeight: FontWeight.w800,
                                      color: NandhiColors.nandhiRed,
                                    ),
                                  ),
                                  Icon(Icons.chevron_right_rounded, size: 16, color: NandhiColors.nandhiRed),
                                ],
                              ),
                            ),
                          ),
                        ],
                      ),
                    ],
                  ),
                ),
              ),
            ),

          // Maintenance reminder banner
          if (activeReminder != null) ...[
            const SizedBox(height: 12),
            Container(
              padding: const EdgeInsets.all(12),
              decoration: BoxDecoration(
                color: isDark ? const Color(0xFF2B2010) : NandhiColors.warningAmberBg,
                borderRadius: BorderRadius.circular(16),
                border: Border.all(color: NandhiColors.amberWarning.withOpacity(0.55)),
              ),
              child: Row(
                children: [
                  Container(
                    padding: const EdgeInsets.all(8),
                    decoration: BoxDecoration(
                      color: NandhiColors.amberWarning.withOpacity(0.18),
                      shape: BoxShape.circle,
                    ),
                    child: const Icon(Icons.warning_amber_rounded, color: NandhiColors.accentOrange, size: 22),
                  ),
                  const SizedBox(width: 10),
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                          activeReminder.title,
                          style: TextStyle(
                            fontWeight: FontWeight.w800,
                            fontSize: 13.5,
                            color: isDark ? const Color(0xFFFDE68A) : NandhiColors.secondaryNavy,
                          ),
                        ),
                        Text(
                          '${activeReminder.vehicleName} • ${activeReminder.dueInfo}',
                          style: TextStyle(
                            fontSize: 11.5,
                            color: isDark ? const Color(0xFFFCD34D) : NandhiColors.textSecondary,
                          ),
                        ),
                      ],
                    ),
                  ),
                  FilledButton.tonal(
                    onPressed: () {
                      final catId = switch (activeReminder.type) {
                        ReminderType.wheelAlignment => 'cat_align',
                        ReminderType.tyreRotation => 'cat_tyre',
                        ReminderType.batteryCheck => 'cat_battery',
                        ReminderType.acDisinfection => 'cat_ac',
                        ReminderType.brakePads => 'cat_parts',
                        ReminderType.engineOil ||
                        ReminderType.insuranceRenewal ||
                        ReminderType.pollutionCertificate =>
                          'cat_service',
                      };
                      appVm.setCustomerTab(1, categoryFilter: catId);
                    },
                    style: FilledButton.styleFrom(
                      backgroundColor: NandhiColors.accentOrange,
                      foregroundColor: Colors.white,
                      padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 6),
                      minimumSize: Size.zero,
                    ),
                    child: const Text('Service', style: TextStyle(fontSize: 11.5, fontWeight: FontWeight.w800)),
                  ),
                  IconButton(
                    tooltip: 'Dismiss',
                    onPressed: () => repo.dismissReminder(activeReminder.id),
                    icon: const Icon(Icons.close_rounded, size: 18),
                    visualDensity: VisualDensity.compact,
                  ),
                ],
              ),
            ),
          ],

          // Search bar and inline results
          const SizedBox(height: 12),
          Container(
            decoration: BoxDecoration(
              color: isDark ? NandhiColors.darkSurface : NandhiColors.canvasWhite,
              borderRadius: BorderRadius.circular(16),
              border: Border.all(color: isDark ? NandhiColors.darkOutline : NandhiColors.canvasCoolGrey200),
              boxShadow: [
                BoxShadow(
                  color: Colors.black.withOpacity(isDark ? 0.2 : 0.04),
                  blurRadius: 10,
                  offset: const Offset(0, 3),
                ),
              ],
            ),
            child: Row(
              children: [
                const SizedBox(width: 12),
                const Icon(Icons.search_rounded, color: NandhiColors.nandhiRed, size: 22),
                const SizedBox(width: 8),
                Expanded(
                  child: TextField(
                    controller: _searchCtrl,
                    onChanged: (v) => setState(() => _searchQuery = v),
                    decoration: const InputDecoration(
                      hintText: 'Search workshop name, 3D alignment, tyres, wash...',
                      hintStyle: TextStyle(fontSize: 13),
                      border: InputBorder.none,
                      enabledBorder: InputBorder.none,
                      focusedBorder: InputBorder.none,
                      contentPadding: EdgeInsets.symmetric(vertical: 13),
                    ),
                  ),
                ),
                if (_searchQuery.isNotEmpty)
                  IconButton(
                    onPressed: () {
                      _searchCtrl.clear();
                      setState(() => _searchQuery = '');
                    },
                    icon: const Icon(Icons.clear_rounded, size: 20),
                  )
                else
                  IconButton(
                    tooltip: 'Filter Workshops',
                    onPressed: () => appVm.setCustomerTab(1),
                    icon: Container(
                      padding: const EdgeInsets.all(6),
                      decoration: BoxDecoration(
                        color: NandhiColors.nandhiRed.withOpacity(0.12),
                        borderRadius: BorderRadius.circular(10),
                      ),
                      child: const Icon(Icons.tune_rounded, size: 17, color: NandhiColors.nandhiRed),
                    ),
                  ),
              ],
            ),
          ),

          if (q.isNotEmpty) ...[
            const SizedBox(height: 8),
            Container(
              padding: const EdgeInsets.all(14),
              decoration: BoxDecoration(
                color: isDark ? NandhiColors.darkSurface : NandhiColors.canvasWhite,
                borderRadius: BorderRadius.circular(16),
                border: Border.all(color: NandhiColors.nandhiRed.withOpacity(0.35)),
              ),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Row(
                    children: [
                      const Icon(Icons.flash_on_rounded, color: NandhiColors.nandhiRed, size: 17),
                      const SizedBox(width: 5),
                      Text(
                        'Live Search Results for "$_searchQuery"',
                        style: const TextStyle(fontWeight: FontWeight.w800, fontSize: 13),
                      ),
                    ],
                  ),
                  const SizedBox(height: 8),
                  if (matchingWorkshops.isEmpty && matchingServices.isEmpty)
                    Text(
                      'No workshops or services matched "$_searchQuery". Try "alignment", "wash", or "AC".',
                      style: TextStyle(fontSize: 12, color: cs.onSurfaceVariant),
                    ),
                  if (matchingWorkshops.isNotEmpty) ...[
                    Text('Matching Workshops', style: TextStyle(fontSize: 11, fontWeight: FontWeight.w700, color: cs.onSurfaceVariant)),
                    const SizedBox(height: 4),
                    ...matchingWorkshops.map(
                      (ws) => ListTile(
                        dense: true,
                        contentPadding: EdgeInsets.zero,
                        leading: WorkshopLogoBadge(workshop: ws, size: 36, radius: 9),
                        title: Text(ws.name, style: const TextStyle(fontWeight: FontWeight.w700, fontSize: 13)),
                        subtitle: Text('${ws.locality} • ★ ${ws.rating}', style: const TextStyle(fontSize: 11)),
                        trailing: TextButton(
                          onPressed: () => Navigator.of(context).push(
                            MaterialPageRoute(builder: (_) => WorkshopDetailScreen(workshopId: ws.id)),
                          ),
                          child: const Text('View'),
                        ),
                      ),
                    ),
                  ],
                  if (matchingServices.isNotEmpty) ...[
                    const Divider(),
                    Text('Matching Services', style: TextStyle(fontSize: 11, fontWeight: FontWeight.w700, color: cs.onSurfaceVariant)),
                    const SizedBox(height: 4),
                    ...matchingServices.map(
                      (pair) {
                        final (ws, srv) = pair;
                        return ListTile(
                          dense: true,
                          contentPadding: EdgeInsets.zero,
                          title: Text(srv.name, style: const TextStyle(fontWeight: FontWeight.w700, fontSize: 13)),
                          subtitle: Text('${ws.name} • ₹${srv.effectivePrice}', style: const TextStyle(fontSize: 11.5)),
                          trailing: ElevatedButton(
                            onPressed: () => Navigator.of(context).push(
                              MaterialPageRoute(
                                builder: (_) => BookingFlowScreen(workshop: ws, selectedServices: [srv]),
                              ),
                            ),
                            style: ElevatedButton.styleFrom(
                              backgroundColor: NandhiColors.nandhiRed,
                              foregroundColor: Colors.white,
                              padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 6),
                              minimumSize: Size.zero,
                            ),
                            child: const Text('Book', style: TextStyle(fontSize: 11.5, fontWeight: FontWeight.w800)),
                          ),
                        );
                      },
                    ),
                  ],
                ],
              ),
            ),
          ],

          // Hero banner card
          const SizedBox(height: 14),
          Container(
            decoration: BoxDecoration(
              gradient: const LinearGradient(
                colors: [Color(0xFF0F1116), Color(0xFF26080B), Color(0xFF3D070D)],
                begin: Alignment.topLeft,
                end: Alignment.bottomRight,
              ),
              borderRadius: BorderRadius.circular(22),
              border: Border.all(color: NandhiColors.nandhiRed.withOpacity(0.55), width: 1.2),
              boxShadow: [
                BoxShadow(
                  color: NandhiColors.nandhiRed.withOpacity(0.24),
                  blurRadius: 18,
                  offset: const Offset(0, 8),
                ),
              ],
            ),
            child: Stack(
              children: [
                // Subtle Radial Crimson Glow behind 3D logo
                Positioned(
                  right: -12,
                  top: -8,
                  child: Container(
                    width: 145,
                    height: 145,
                    decoration: BoxDecoration(
                      shape: BoxShape.circle,
                      gradient: RadialGradient(
                        colors: [
                          NandhiColors.nandhiRed.withOpacity(0.38),
                          Colors.transparent,
                        ],
                      ),
                    ),
                  ),
                ),
                Padding(
                  padding: const EdgeInsets.all(16),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Row(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Expanded(
                            child: Column(
                              crossAxisAlignment: CrossAxisAlignment.start,
                              children: [
                                Container(
                                  padding: const EdgeInsets.symmetric(horizontal: 9, vertical: 4),
                                  decoration: BoxDecoration(
                                    color: NandhiColors.nandhiRed,
                                    borderRadius: BorderRadius.circular(20),
                                  ),
                                  child: const Row(
                                    mainAxisSize: MainAxisSize.min,
                                    children: [
                                      Icon(Icons.auto_awesome, color: Color(0xFFFFD54F), size: 12),
                                      SizedBox(width: 4),
                                      Text(
                                        'FESTIVAL SPECIAL • NANDHI100',
                                        style: TextStyle(
                                          color: Colors.white,
                                          fontSize: 9.5,
                                          fontWeight: FontWeight.w900,
                                          letterSpacing: 0.4,
                                        ),
                                      ),
                                    ],
                                  ),
                                ),
                                const SizedBox(height: 10),
                                const Text(
                                  '3D Wheel Alignment &\nLaser Balancing Combo',
                                  style: TextStyle(
                                    fontFamily: 'Sora',
                                    color: Colors.white,
                                    fontSize: 18.5,
                                    fontWeight: FontWeight.w900,
                                    height: 1.2,
                                  ),
                                ),
                              ],
                            ),
                          ),
                          const SizedBox(width: 8),
                          SizedBox(
                            width: 84,
                            height: 84,
                            child: ClipRRect(
                              borderRadius: BorderRadius.circular(18),
                              child: Image.asset(
                                'assets/images/nandhi_logo_3d.png',
                                fit: BoxFit.cover,
                                errorBuilder: (_, __, ___) => Image.asset(
                                  'assets/images/nandhi_logo.png',
                                  fit: BoxFit.cover,
                                ),
                              ),
                            ),
                          ),
                        ],
                      ),
                      const SizedBox(height: 10),
                      const Wrap(
                        spacing: 8,
                        runSpacing: 6,
                        children: [
                          _HeroGlassPill(text: '⚡ Flat ₹150 OFF'),
                          _HeroGlassPill(text: '💨 Free Nitrogen Fill'),
                        ],
                      ),
                      const SizedBox(height: 14),
                      Row(
                        children: [
                          Expanded(
                            child: ElevatedButton.icon(
                              onPressed: () => appVm.setCustomerTab(1, categoryFilter: 'cat_align'),
                              style: ElevatedButton.styleFrom(
                                backgroundColor: NandhiColors.nandhiRed,
                                foregroundColor: Colors.white,
                                padding: const EdgeInsets.symmetric(vertical: 11),
                                shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(12)),
                              ),
                              icon: const Icon(Icons.arrow_forward_rounded, size: 17),
                              label: const Text('Book Offer', style: TextStyle(fontWeight: FontWeight.w800, fontSize: 13)),
                            ),
                          ),
                          const SizedBox(width: 10),
                          OutlinedButton.icon(
                            onPressed: () => showEmergencySosDialog(context),
                            style: OutlinedButton.styleFrom(
                              foregroundColor: Colors.white,
                              side: BorderSide(color: Colors.white.withOpacity(0.4)),
                              padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 11),
                              shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(12)),
                            ),
                            icon: const Icon(Icons.emergency_share, size: 16, color: Color(0xFFFF8A80)),
                            label: const Text('24/7 Breakdown', style: TextStyle(fontWeight: FontWeight.w700, fontSize: 12)),
                          ),
                        ],
                      ),
                    ],
                  ),
                ),
              ],
            ),
          ),

          // Diagnostics card
          const SizedBox(height: 14),
          Container(
            padding: const EdgeInsets.all(1.5),
            decoration: BoxDecoration(
              gradient: const LinearGradient(
                colors: [NandhiColors.nandhiRed, Color(0xFF6366F1)],
                begin: Alignment.topLeft,
                end: Alignment.bottomRight,
              ),
              borderRadius: BorderRadius.circular(18),
            ),
            child: Material(
              color: isDark ? NandhiColors.darkSurface : NandhiColors.canvasWhite,
              borderRadius: BorderRadius.circular(16.5),
              child: InkWell(
                borderRadius: BorderRadius.circular(16.5),
                onTap: () => Navigator.of(context).push(
                  MaterialPageRoute(builder: (_) => const AiDiagnosticsScreen()),
                ),
                child: Padding(
                  padding: const EdgeInsets.all(13),
                  child: Row(
                    children: [
                      Container(
                        width: 44,
                        height: 44,
                        decoration: const BoxDecoration(
                          shape: BoxShape.circle,
                          gradient: LinearGradient(
                            colors: [NandhiColors.nandhiRed, Color(0xFF6366F1)],
                            begin: Alignment.topLeft,
                            end: Alignment.bottomRight,
                          ),
                        ),
                        child: const Icon(Icons.auto_awesome_rounded, color: Colors.white, size: 22),
                      ),
                      const SizedBox(width: 12),
                      Expanded(
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            Row(
                              children: [
                                const Text(
                                  'AI Vehicle Diagnostics',
                                  style: TextStyle(fontWeight: FontWeight.w800, fontSize: 14),
                                ),
                                const SizedBox(width: 6),
                                Container(
                                  padding: const EdgeInsets.symmetric(horizontal: 6, vertical: 2),
                                  decoration: BoxDecoration(
                                    color: const Color(0xFF6366F1).withOpacity(0.16),
                                    borderRadius: BorderRadius.circular(6),
                                  ),
                                  child: const Text(
                                    'NEW',
                                    style: TextStyle(
                                      color: Color(0xFF6366F1),
                                      fontSize: 9,
                                      fontWeight: FontWeight.w900,
                                    ),
                                  ),
                                ),
                              ],
                            ),
                            const SizedBox(height: 2),
                            Text(
                              'Describe noises, warning lights or AC faults for instant cost estimates',
                              style: TextStyle(fontSize: 11.5, color: cs.onSurfaceVariant),
                            ),
                          ],
                        ),
                      ),
                      const SizedBox(width: 6),
                      FilledButton.tonal(
                        onPressed: () => Navigator.of(context).push(
                          MaterialPageRoute(builder: (_) => const AiDiagnosticsScreen()),
                        ),
                        style: FilledButton.styleFrom(
                          padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 6),
                          minimumSize: Size.zero,
                        ),
                        child: const Text('Scan ›', style: TextStyle(fontWeight: FontWeight.w800, fontSize: 12)),
                      ),
                    ],
                  ),
                ),
              ),
            ),
          ),

          // Auto store card
          const SizedBox(height: 12),
          Material(
            color: isDark ? NandhiColors.darkSurface : NandhiColors.canvasWhite,
            borderRadius: BorderRadius.circular(18),
            child: InkWell(
              borderRadius: BorderRadius.circular(18),
              onTap: () => appVm.setCustomerTab(2),
              child: Container(
                padding: const EdgeInsets.all(13),
                decoration: BoxDecoration(
                  borderRadius: BorderRadius.circular(18),
                  border: Border.all(color: NandhiColors.primaryBlue.withOpacity(0.45), width: 1.2),
                ),
                child: Row(
                  children: [
                    Container(
                      width: 44,
                      height: 44,
                      decoration: BoxDecoration(
                        color: NandhiColors.primaryBlue.withOpacity(0.14),
                        shape: BoxShape.circle,
                      ),
                      child: const Icon(Icons.storefront_rounded, color: NandhiColors.primaryBlue, size: 22),
                    ),
                    const SizedBox(width: 12),
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          const Text(
                            'Nandhi Auto Store',
                            style: TextStyle(fontWeight: FontWeight.w800, fontSize: 14),
                          ),
                          const SizedBox(height: 2),
                          Text(
                            'Genuine OEM spares, oils, tyres & accessories • GST billing',
                            style: TextStyle(fontSize: 11.5, color: cs.onSurfaceVariant),
                          ),
                        ],
                      ),
                    ),
                    const SizedBox(width: 6),
                    FilledButton.tonal(
                      onPressed: () => appVm.setCustomerTab(2),
                      style: FilledButton.styleFrom(
                        backgroundColor: NandhiColors.primaryBlueSoft,
                        foregroundColor: NandhiColors.primaryBlueDark,
                        padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 6),
                        minimumSize: Size.zero,
                      ),
                      child: const Text('Shop ›', style: TextStyle(fontWeight: FontWeight.w800, fontSize: 12)),
                    ),
                  ],
                ),
              ),
            ),
          ),

          // Live service tracking card
          if (activeBooking != null) ...[
            const SizedBox(height: 14),
            LiveServiceTrackingWidget(
              booking: activeBooking,
              onOpenTracking: () => Navigator.of(context).push(
                MaterialPageRoute(builder: (_) => BookingDetailScreen(bookingId: activeBooking.id)),
              ),
            ),
          ],

          // Service categories grid
          const SizedBox(height: 18),
          Row(
            children: [
              const Expanded(
                child: Text(
                  'Service Categories',
                  style: TextStyle(fontFamily: 'Sora', fontSize: 16, fontWeight: FontWeight.w800),
                ),
              ),
              TextButton(
                onPressed: () => appVm.setCustomerTab(1),
                child: const Text('View All', style: TextStyle(fontWeight: FontWeight.w800, color: NandhiColors.nandhiRed)),
              ),
            ],
          ),
          const SizedBox(height: 6),
          GridView.builder(
            shrinkWrap: true,
            physics: const NeverScrollableScrollPhysics(),
            itemCount: repo.categories.length,
            gridDelegate: const SliverGridDelegateWithFixedCrossAxisCount(
              crossAxisCount: 3,
              crossAxisSpacing: 8,
              mainAxisSpacing: 8,
              childAspectRatio: 0.90,
            ),
            itemBuilder: (_, i) {
              final cat = repo.categories[i];
              return ServiceCategoryCard(
                category: cat,
                onTap: () => appVm.setCustomerTab(1, categoryFilter: cat.id),
              );
            },
          ),

          // Top-rated workshops carousel
          const SizedBox(height: 20),
          Row(
            children: [
              const Expanded(
                child: Text(
                  'Top Rated Workshops',
                  style: TextStyle(fontFamily: 'Sora', fontSize: 16, fontWeight: FontWeight.w800),
                ),
              ),
              FilledButton.tonalIcon(
                onPressed: widget.onOpenNearbyMap ?? () => appVm.setCustomerTab(1),
                icon: const Icon(Icons.map_rounded, size: 15),
                label: const Text('Map View', style: TextStyle(fontSize: 11.5, fontWeight: FontWeight.w700)),
                style: FilledButton.styleFrom(
                  padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 6),
                  minimumSize: Size.zero,
                ),
              ),
              const SizedBox(width: 4),
              TextButton(
                onPressed: () => appVm.setCustomerTab(1),
                child: const Text('See All', style: TextStyle(fontWeight: FontWeight.w800, color: NandhiColors.nandhiRed)),
              ),
            ],
          ),
          const SizedBox(height: 8),
          SizedBox(
            height: 214,
            child: ListView.separated(
              scrollDirection: Axis.horizontal,
              itemCount: activeWorkshops.length,
              separatorBuilder: (_, __) => const SizedBox(width: 12),
              itemBuilder: (_, i) {
                final ws = activeWorkshops[i];
                final topOffer = ws.offers.where((o) => o.status == ApprovalStatus.approved && o.isActive).firstOrNull;
                return SizedBox(
                  width: 282,
                  child: Material(
                    color: isDark ? NandhiColors.darkSurface : NandhiColors.canvasWhite,
                    borderRadius: BorderRadius.circular(18),
                    elevation: isDark ? 0 : 2,
                    shadowColor: Colors.black12,
                    child: InkWell(
                      borderRadius: BorderRadius.circular(18),
                      onTap: () => Navigator.of(context).push(
                        MaterialPageRoute(builder: (_) => WorkshopDetailScreen(workshopId: ws.id)),
                      ),
                      child: Container(
                        padding: const EdgeInsets.all(14),
                        decoration: BoxDecoration(
                          borderRadius: BorderRadius.circular(18),
                          border: Border.all(
                            color: isDark ? NandhiColors.darkOutline : NandhiColors.canvasCoolGrey200,
                          ),
                        ),
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            Row(
                              crossAxisAlignment: CrossAxisAlignment.start,
                              children: [
                                WorkshopLogoBadge(workshop: ws, size: 46, radius: 12),
                                const SizedBox(width: 10),
                                Expanded(
                                  child: Column(
                                    crossAxisAlignment: CrossAxisAlignment.start,
                                    children: [
                                      Row(
                                        children: [
                                          Expanded(
                                            child: Text(
                                              ws.name,
                                              maxLines: 1,
                                              overflow: TextOverflow.ellipsis,
                                              style: const TextStyle(fontWeight: FontWeight.w800, fontSize: 14),
                                            ),
                                          ),
                                          if (ws.isVerified)
                                            const Icon(Icons.verified_rounded, color: NandhiColors.primaryBlue, size: 16),
                                        ],
                                      ),
                                      const SizedBox(height: 2),
                                      Text(
                                        '${ws.locality}, ${ws.city} • ${ws.distanceKm.toStringAsFixed(1)} km',
                                        maxLines: 1,
                                        overflow: TextOverflow.ellipsis,
                                        style: TextStyle(fontSize: 11.5, color: cs.onSurfaceVariant),
                                      ),
                                    ],
                                  ),
                                ),
                              ],
                            ),
                            const SizedBox(height: 10),
                            Row(
                              children: [
                                Container(
                                  padding: const EdgeInsets.symmetric(horizontal: 7, vertical: 3),
                                  decoration: BoxDecoration(
                                    color: const Color(0xFFFFFBEB),
                                    borderRadius: BorderRadius.circular(7),
                                    border: Border.all(color: NandhiColors.ratingGold.withOpacity(0.5)),
                                  ),
                                  child: Row(
                                    mainAxisSize: MainAxisSize.min,
                                    children: [
                                      const Icon(Icons.star_rounded, color: NandhiColors.ratingGold, size: 14),
                                      const SizedBox(width: 3),
                                      Text(
                                        '${ws.rating} (${ws.reviewCount})',
                                        style: const TextStyle(
                                          fontSize: 11,
                                          fontWeight: FontWeight.w800,
                                          color: Color(0xFF92400E),
                                        ),
                                      ),
                                    ],
                                  ),
                                ),
                                const SizedBox(width: 6),
                                if (ws.isDoorstepAvailable)
                                  const StatusBadge(
                                    text: 'Doorstep Pickup',
                                    color: NandhiColors.primaryBlue,
                                    bgColor: NandhiColors.primaryBlueSoft,
                                  ),
                              ],
                            ),
                            const SizedBox(height: 8),
                            if (topOffer != null)
                              Container(
                                width: double.infinity,
                                padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 5),
                                decoration: BoxDecoration(
                                  color: NandhiColors.nandhiRed.withOpacity(0.1),
                                  borderRadius: BorderRadius.circular(8),
                                ),
                                child: Row(
                                  children: [
                                    const Icon(Icons.card_giftcard_rounded, color: NandhiColors.nandhiRed, size: 13),
                                    const SizedBox(width: 5),
                                    Expanded(
                                      child: Text(
                                        '${topOffer.title} • ${topOffer.discountPercent}% OFF',
                                        maxLines: 1,
                                        overflow: TextOverflow.ellipsis,
                                        style: const TextStyle(
                                          color: NandhiColors.nandhiRed,
                                          fontSize: 11,
                                          fontWeight: FontWeight.w700,
                                        ),
                                      ),
                                    ),
                                  ],
                                ),
                              )
                            else
                              Text(
                                ws.openingHours,
                                maxLines: 1,
                                overflow: TextOverflow.ellipsis,
                                style: TextStyle(fontSize: 11.5, color: cs.onSurfaceVariant),
                              ),
                            const Spacer(),
                            Row(
                              children: [
                                Column(
                                  crossAxisAlignment: CrossAxisAlignment.start,
                                  children: [
                                    Text('Est. Starting', style: TextStyle(fontSize: 10, color: cs.onSurfaceVariant)),
                                    Text(
                                      '₹${ws.startingPrice}',
                                      style: const TextStyle(fontWeight: FontWeight.w900, fontSize: 15),
                                    ),
                                  ],
                                ),
                                const Spacer(),
                                ElevatedButton(
                                  onPressed: () => Navigator.of(context).push(
                                    MaterialPageRoute(builder: (_) => WorkshopDetailScreen(workshopId: ws.id)),
                                  ),
                                  style: ElevatedButton.styleFrom(
                                    backgroundColor: NandhiColors.nandhiRed,
                                    foregroundColor: Colors.white,
                                    padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 8),
                                    minimumSize: Size.zero,
                                    shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(10)),
                                  ),
                                  child: const Text('Book Slot →', style: TextStyle(fontSize: 12, fontWeight: FontWeight.w800)),
                                ),
                              ],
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

          // Workshop offers carousel
          if (liveOffers.isNotEmpty) ...[
            const SizedBox(height: 20),
            Row(
              children: [
                const Icon(Icons.local_fire_department_rounded, color: NandhiColors.nandhiRed, size: 20),
                const SizedBox(width: 6),
                const Expanded(
                  child: Text(
                    'Workshop Offers & Deals',
                    style: TextStyle(fontFamily: 'Sora', fontSize: 16, fontWeight: FontWeight.w800),
                  ),
                ),
                TextButton(
                  onPressed: () => Navigator.of(context).push(
                    MaterialPageRoute(builder: (_) => const CustomerOffersWalletScreen()),
                  ),
                  child: const Text('Wallet & Coupons', style: TextStyle(fontWeight: FontWeight.w700)),
                ),
              ],
            ),
            const SizedBox(height: 6),
            SizedBox(
              height: 144,
              child: ListView.separated(
                scrollDirection: Axis.horizontal,
                itemCount: liveOffers.length,
                separatorBuilder: (_, __) => const SizedBox(width: 10),
                itemBuilder: (_, i) {
                  final (ws, off) = liveOffers[i];
                  return SizedBox(
                    width: 256,
                    child: Material(
                      color: isDark ? NandhiColors.darkSurface : NandhiColors.canvasWhite,
                      borderRadius: BorderRadius.circular(16),
                      child: InkWell(
                        borderRadius: BorderRadius.circular(16),
                        onTap: () => Navigator.of(context).push(
                          MaterialPageRoute(builder: (_) => WorkshopDetailScreen(workshopId: ws.id)),
                        ),
                        child: Container(
                          padding: const EdgeInsets.all(13),
                          decoration: BoxDecoration(
                            borderRadius: BorderRadius.circular(16),
                            border: Border.all(color: NandhiColors.nandhiRed.withOpacity(0.45), width: 1.2),
                          ),
                          child: Column(
                            crossAxisAlignment: CrossAxisAlignment.start,
                            children: [
                              Row(
                                children: [
                                  Container(
                                    padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 3),
                                    decoration: BoxDecoration(
                                      color: NandhiColors.nandhiRed,
                                      borderRadius: BorderRadius.circular(8),
                                    ),
                                    child: Text(
                                      '${off.discountPercent}% OFF',
                                      style: const TextStyle(color: Colors.white, fontSize: 10.5, fontWeight: FontWeight.w900),
                                    ),
                                  ),
                                  const SizedBox(width: 6),
                                  Expanded(
                                    child: Text(
                                      ws.name,
                                      maxLines: 1,
                                      overflow: TextOverflow.ellipsis,
                                      style: TextStyle(fontSize: 11, fontWeight: FontWeight.w700, color: cs.onSurfaceVariant),
                                    ),
                                  ),
                                ],
                              ),
                              const SizedBox(height: 8),
                              Text(
                                off.title,
                                maxLines: 1,
                                overflow: TextOverflow.ellipsis,
                                style: const TextStyle(fontWeight: FontWeight.w800, fontSize: 14),
                              ),
                              const Spacer(),
                              Row(
                                children: [
                                  Text(
                                    '₹${off.offerPrice}',
                                    style: const TextStyle(
                                      fontWeight: FontWeight.w900,
                                      fontSize: 16,
                                      color: NandhiColors.nandhiRed,
                                    ),
                                  ),
                                  const SizedBox(width: 6),
                                  Text(
                                    '₹${off.originalPrice}',
                                    style: TextStyle(
                                      fontSize: 12,
                                      decoration: TextDecoration.lineThrough,
                                      color: cs.onSurfaceVariant,
                                    ),
                                  ),
                                  const Spacer(),
                                  FilledButton.tonal(
                                    onPressed: () => Navigator.of(context).push(
                                      MaterialPageRoute(builder: (_) => WorkshopDetailScreen(workshopId: ws.id)),
                                    ),
                                    style: FilledButton.styleFrom(
                                      backgroundColor: NandhiColors.nandhiRed.withOpacity(0.14),
                                      foregroundColor: NandhiColors.nandhiRed,
                                      padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 5),
                                      minimumSize: Size.zero,
                                    ),
                                    child: const Text('Grab Offer', style: TextStyle(fontSize: 11.5, fontWeight: FontWeight.w800)),
                                  ),
                                ],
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
          ],

          // 24/7 breakdown and towing hotline card
          const SizedBox(height: 18),
          Container(
            padding: const EdgeInsets.all(1.5),
            decoration: BoxDecoration(
              gradient: const LinearGradient(
                colors: [NandhiColors.nandhiRed, NandhiColors.amberWarning],
              ),
              borderRadius: BorderRadius.circular(18),
            ),
            child: Material(
              color: const Color(0xFF13151A),
              borderRadius: BorderRadius.circular(16.5),
              child: InkWell(
                borderRadius: BorderRadius.circular(16.5),
                onTap: () => showEmergencySosDialog(context),
                child: Padding(
                  padding: const EdgeInsets.all(14),
                  child: Row(
                    children: [
                      Container(
                        width: 48,
                        height: 48,
                        decoration: BoxDecoration(
                          shape: BoxShape.circle,
                          color: NandhiColors.nandhiRed.withOpacity(0.22),
                          border: Border.all(color: NandhiColors.nandhiRed, width: 1.5),
                        ),
                        child: const Icon(Icons.sos_rounded, color: Color(0xFFFF6B6B), size: 26),
                      ),
                      const SizedBox(width: 12),
                      Expanded(
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            Row(
                              children: [
                                const Text(
                                  '24/7 Breakdown & Towing',
                                  style: TextStyle(color: Colors.white, fontWeight: FontWeight.w800, fontSize: 14.5),
                                ),
                                const SizedBox(width: 6),
                                Container(
                                  padding: const EdgeInsets.symmetric(horizontal: 6, vertical: 2),
                                  decoration: BoxDecoration(
                                    color: NandhiColors.emeraldGreen,
                                    borderRadius: BorderRadius.circular(6),
                                  ),
                                  child: const Text(
                                    'LIVE',
                                    style: TextStyle(color: Colors.white, fontSize: 8.5, fontWeight: FontWeight.w900),
                                  ),
                                ),
                              ],
                            ),
                            const SizedBox(height: 3),
                            const Text(
                              'Flatbed towing, jumpstart, puncture rescue • Rapid 25-min dispatch',
                              style: TextStyle(color: Color(0xFFCBD5E1), fontSize: 11.5),
                            ),
                          ],
                        ),
                      ),
                      const SizedBox(width: 8),
                      Container(
                        width: 44,
                        height: 44,
                        decoration: const BoxDecoration(
                          color: NandhiColors.nandhiRed,
                          shape: BoxShape.circle,
                        ),
                        child: const Icon(Icons.phone_in_talk_rounded, color: Colors.white, size: 22),
                      ),
                    ],
                  ),
                ),
              ),
            ),
          ),

          // Service guarantee trust card
          const SizedBox(height: 14),
          Container(
            padding: const EdgeInsets.all(14),
            decoration: BoxDecoration(
              color: isDark ? NandhiColors.darkSurface : NandhiColors.canvasWhite,
              borderRadius: BorderRadius.circular(18),
              border: Border.all(color: isDark ? NandhiColors.darkOutline : NandhiColors.canvasCoolGrey200),
            ),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                const Row(
                  children: [
                    Icon(Icons.verified_user_rounded, color: NandhiColors.emeraldGreen, size: 20),
                    SizedBox(width: 8),
                    Text(
                      'The NandhiApp Guarantee',
                      style: TextStyle(fontFamily: 'Sora', fontWeight: FontWeight.w800, fontSize: 14.5),
                    ),
                  ],
                ),
                const SizedBox(height: 10),
                const Wrap(
                  spacing: 8,
                  runSpacing: 8,
                  children: [
                    _TrustBadgePill(icon: Icons.currency_rupee_rounded, label: 'Zero Hidden Costs'),
                    _TrustBadgePill(icon: Icons.track_changes_rounded, label: 'Live Job Tracking'),
                    _TrustBadgePill(icon: Icons.receipt_long_rounded, label: 'Digital GST Invoices'),
                  ],
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }
}

class _PassportStatusPill extends StatelessWidget {
  final IconData icon;
  final String label;
  final Color color;
  final Color bgColor;

  const _PassportStatusPill({
    required this.icon,
    required this.label,
    required this.color,
    required this.bgColor,
  });

  @override
  Widget build(BuildContext context) {
    final isDark = Theme.of(context).brightness == Brightness.dark;
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 4),
      decoration: BoxDecoration(
        color: isDark ? color.withOpacity(0.18) : bgColor,
        borderRadius: BorderRadius.circular(20),
      ),
      child: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          Icon(icon, size: 12, color: color),
          const SizedBox(width: 4),
          Text(
            label,
            style: TextStyle(fontSize: 10.5, fontWeight: FontWeight.w800, color: color),
          ),
        ],
      ),
    );
  }
}

class _HeroGlassPill extends StatelessWidget {
  final String text;
  const _HeroGlassPill({required this.text});

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 5),
      decoration: BoxDecoration(
        color: Colors.white.withOpacity(0.12),
        borderRadius: BorderRadius.circular(20),
        border: Border.all(color: Colors.white.withOpacity(0.22)),
      ),
      child: Text(
        text,
        style: const TextStyle(color: Colors.white, fontSize: 11, fontWeight: FontWeight.w700),
      ),
    );
  }
}

class _TrustBadgePill extends StatelessWidget {
  final IconData icon;
  final String label;
  const _TrustBadgePill({required this.icon, required this.label});

  @override
  Widget build(BuildContext context) {
    final isDark = Theme.of(context).brightness == Brightness.dark;
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 6),
      decoration: BoxDecoration(
        color: isDark ? NandhiColors.darkSurfaceVariant : NandhiColors.canvasCoolGrey100,
        borderRadius: BorderRadius.circular(20),
      ),
      child: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          Icon(icon, size: 14, color: NandhiColors.emeraldGreen),
          const SizedBox(width: 5),
          Text(label, style: const TextStyle(fontSize: 11.5, fontWeight: FontWeight.w700)),
        ],
      ),
    );
  }
}
