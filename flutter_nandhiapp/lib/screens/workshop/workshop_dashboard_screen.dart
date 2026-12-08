import 'package:flutter/material.dart';
import 'package:provider/provider.dart';
import '../../models/models.dart';
import '../../repository/nandhi_repository.dart';
import '../../theme/nandhi_theme.dart';
import '../../viewmodels/app_viewmodel.dart';
import '../../widgets/brand_widgets.dart';
import '../customer/booking_detail_screen.dart';
import 'workshop_availability_screen.dart';
import 'workshop_shop_screen.dart';

/// Workshop partner dashboard screen.
class WorkshopDashboardScreen extends StatelessWidget {
  final String workshopId;

  const WorkshopDashboardScreen({super.key, required this.workshopId});

  Future<void> _showRejectBookingDialog(
    BuildContext context,
    NandhiRepository repo,
    Booking booking,
  ) async {
    final ctrl = TextEditingController();
    await showDialog(
      context: context,
      builder: (ctx) => AlertDialog(
        shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(18)),
        title: Text('Reject Booking #${booking.bookingNumber}'),
        content: TextField(
          controller: ctrl,
          maxLines: 2,
          decoration: const InputDecoration(
            labelText: 'Reason for rejection / customer note *',
            hintText: 'e.g. Bays full for selected slot, please reschedule',
          ),
        ),
        actions: [
          TextButton(onPressed: () => Navigator.pop(ctx), child: const Text('Cancel')),
          ElevatedButton(
            style: ElevatedButton.styleFrom(backgroundColor: NandhiColors.errorRed, foregroundColor: Colors.white),
            onPressed: () {
              final reason = ctrl.text.trim().isEmpty ? 'Declined by workshop' : ctrl.text.trim();
              repo.cancelBooking(booking.id, reason);
              Navigator.pop(ctx);
              ScaffoldMessenger.of(context).showSnackBar(
                SnackBar(content: Text('Booking #${booking.bookingNumber} rejected & synced to cloud')),
              );
            },
            child: const Text('Reject Booking'),
          ),
        ],
      ),
    );
    ctrl.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final repo = context.watch<NandhiRepository>();
    final appVm = context.watch<AppViewModel>();
    final isDark = Theme.of(context).brightness == Brightness.dark;
    final cs = Theme.of(context).colorScheme;

    final ws = repo.workshops.where((w) => w.id == workshopId).firstOrNull ?? repo.fallbackWorkshop;
    final wsBookings = repo.bookings.where((b) => b.workshopId == ws.id).toList();
    final pendingRequests = wsBookings.where((b) => b.status == BookingStatus.requested).toList();
    final activeInBay = wsBookings
        .where((b) =>
            b.status == BookingStatus.accepted ||
            b.status == BookingStatus.vehicleReceived ||
            b.status == BookingStatus.serviceStarted)
        .toList();
    final completedBookings = wsBookings.where((b) => b.status == BookingStatus.delivered).toList();
    final grossVolume = wsBookings
        .where((b) => b.status != BookingStatus.cancelled)
        .fold<int>(0, (sum, b) => sum + b.totalAmount);
    final netPayout = (grossVolume * 0.90).round();

    final occupiedBays = repo.workshopBays
        .where((b) => b.workshopId == ws.id && b.isEffectivelyOccupied(repo.jobCards))
        .length;
    final totalBays = repo.workshopBays.where((b) => b.workshopId == ws.id).length;

    final wsApprovals = repo.approvalRequests.where((r) => r.workshopId == ws.id).toList();
    final approvedCount = wsApprovals.where((r) => r.status == ApprovalStatus.approved).length +
        ws.services.where((s) => !s.isDeleted && s.approvalStatus == ApprovalStatus.approved).length;
    final inReviewCount = wsApprovals.where((r) => r.status == ApprovalStatus.pending).length;
    final rejectedCount = wsApprovals.where((r) => r.status == ApprovalStatus.rejected).length;

    final defaultAdvisor = repo.workshopEmployees
            .where((e) => e.workshopId == ws.id && e.isActive)
            .map((e) => e.name)
            .firstOrNull ??
        ws.ownerName;

    return RefreshIndicator(
      color: NandhiColors.nandhiRed,
      onRefresh: () async {
        await repo.syncAllFromCloud();
      },
      child: ListView(
        padding: const EdgeInsets.fromLTRB(16, 12, 16, 30),
        children: [
          // Service bay availability toggle card
          Container(
            padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 12),
            decoration: BoxDecoration(
              gradient: LinearGradient(
                colors: ws.isOpen
                    ? (isDark
                        ? [const Color(0xFF0A2E23), const Color(0xFF0F1D2C)]
                        : [const Color(0xFFECFDF5), const Color(0xFFFFFFFF)])
                    : (isDark
                        ? [const Color(0xFF2F1517), const Color(0xFF1A1416)]
                        : [const Color(0xFFFEF2F2), const Color(0xFFFFFFFF)]),
                begin: Alignment.topLeft,
                end: Alignment.bottomRight,
              ),
              borderRadius: BorderRadius.circular(18),
              border: Border.all(
                color: ws.isOpen
                    ? NandhiColors.emeraldGreen.withOpacity(0.45)
                    : NandhiColors.errorRed.withOpacity(0.45),
                width: 1.2,
              ),
            ),
            child: Row(
              children: [
                Container(
                  width: 44,
                  height: 44,
                  decoration: BoxDecoration(
                    color: (ws.isOpen ? NandhiColors.emeraldGreen : NandhiColors.errorRed).withOpacity(0.16),
                    shape: BoxShape.circle,
                  ),
                  child: Icon(
                    ws.isOpen ? Icons.garage_rounded : Icons.do_not_disturb_on_rounded,
                    color: ws.isOpen ? NandhiColors.emeraldGreen : NandhiColors.errorRed,
                    size: 24,
                  ),
                ),
                const SizedBox(width: 12),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Row(
                        children: [
                          const Text(
                            'Service Bay Availability',
                            style: TextStyle(fontWeight: FontWeight.w800, fontSize: 14.5),
                          ),
                          const SizedBox(width: 6),
                          StatusBadge(
                            text: ws.isOpen ? 'OPEN' : 'PAUSED',
                            color: ws.isOpen ? NandhiColors.emeraldGreen : NandhiColors.errorRed,
                          ),
                        ],
                      ),
                      const SizedBox(height: 2),
                      Text(
                        ws.isOpen
                            ? 'Accepting live bookings • Unsettled: ₹${ws.unsettledEarnings}'
                            : 'Workshop temporarily paused for new walk-ins & slots',
                        style: TextStyle(fontSize: 11.5, color: cs.onSurfaceVariant),
                      ),
                    ],
                  ),
                ),
                Switch(
                  value: ws.isOpen,
                  activeColor: NandhiColors.emeraldGreen,
                  onChanged: (_) => repo.toggleWorkshopOpen(ws.id),
                ),
              ],
            ),
          ),
          const SizedBox(height: 14),

          // Quick action cards (+ service, + offer, time slots)
          Row(
            children: [
              Expanded(
                child: _VibrantQuickActionCard(
                  icon: Icons.add_circle_outline_rounded,
                  label: '+ Service',
                  subtitle: 'Catalog',
                  color: NandhiColors.primaryBlue,
                  onTap: () => appVm.setWorkshopTab(2),
                ),
              ),
              const SizedBox(width: 10),
              Expanded(
                child: _VibrantQuickActionCard(
                  icon: Icons.local_offer_outlined,
                  label: '+ Offer',
                  subtitle: 'Promotions',
                  color: NandhiColors.accentOrange,
                  onTap: () => appVm.setWorkshopTab(2),
                ),
              ),
              const SizedBox(width: 10),
              Expanded(
                child: _VibrantQuickActionCard(
                  icon: Icons.schedule_rounded,
                  label: 'Time Slots',
                  subtitle: 'Holidays',
                  color: NandhiColors.emeraldGreen,
                  onTap: () => Navigator.of(context).push(
                    MaterialPageRoute(builder: (_) => WorkshopAvailabilityScreen(workshopId: ws.id)),
                  ),
                ),
              ),
            ],
          ),
          const SizedBox(height: 10),

          // Secondary PRO Shortcuts Row: My Online Shop + CRM/ERP/HRMS Suite
          Row(
            children: [
              Expanded(
                child: _CompactSuiteBanner(
                  icon: Icons.storefront_rounded,
                  title: 'My Shop Store',
                  subtitle: '${repo.products.where((p) => p.workshopId == ws.id).length} Products',
                  color: NandhiColors.primaryBlue,
                  badge: ws.isProEnabled && ws.isShopEnabled && ws.isActive ? 'LIVE' : 'LOCKED',
                  onTap: () => Navigator.of(context).push(
                    MaterialPageRoute(
                      builder: (_) => Scaffold(
                        appBar: AppBar(title: const Text('My Online Shop')),
                        body: WorkshopShopScreen(workshopId: ws.id),
                      ),
                    ),
                  ),
                ),
              ),
              const SizedBox(width: 10),
              Expanded(
                child: _CompactSuiteBanner(
                  icon: Icons.hub_rounded,
                  title: 'CRM / ERP / HRMS',
                  subtitle: 'Bays • Jobs • Staff',
                  color: NandhiColors.nandhiRed,
                  badge: ws.isProEnabled && ws.isActive ? 'PRO ACTIVE' : 'LOCKED',
                  onTap: () => appVm.setWorkshopTab(3),
                ),
              ),
            ],
          ),
          const SizedBox(height: 14),

          // Admin approval status summary card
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
                Row(
                  children: [
                    const Icon(Icons.verified_outlined, color: NandhiColors.primaryBlue, size: 19),
                    const SizedBox(width: 7),
                    const Expanded(
                      child: Text(
                        'Admin Approval Status Hub',
                        style: TextStyle(fontWeight: FontWeight.w800, fontSize: 14),
                      ),
                    ),
                    TextButton(
                      onPressed: () => appVm.setWorkshopTab(2),
                      style: TextButton.styleFrom(visualDensity: VisualDensity.compact),
                      child: const Text('Manage ›', style: TextStyle(fontWeight: FontWeight.w700, fontSize: 12)),
                    ),
                  ],
                ),
                const SizedBox(height: 8),
                Row(
                  children: [
                    Expanded(
                      child: _ApprovalCountPill(
                        label: '✓ Live',
                        count: approvedCount,
                        color: NandhiColors.emeraldGreen,
                      ),
                    ),
                    const SizedBox(width: 8),
                    Expanded(
                      child: _ApprovalCountPill(
                        label: '⏳ In Review',
                        count: inReviewCount,
                        color: NandhiColors.amberWarning,
                      ),
                    ),
                    const SizedBox(width: 8),
                    Expanded(
                      child: _ApprovalCountPill(
                        label: '✕ Rejected',
                        count: rejectedCount,
                        color: NandhiColors.errorRed,
                      ),
                    ),
                  ],
                ),
              ],
            ),
          ),
          const SizedBox(height: 14),

          // 2x2 KPI metrics grid
          GridView.count(
            crossAxisCount: 2,
            shrinkWrap: true,
            physics: const NeverScrollableScrollPhysics(),
            crossAxisSpacing: 10,
            mainAxisSpacing: 10,
            childAspectRatio: 1.48,
            children: [
              _PartnerKpiMetricCard(
                title: 'Gross Booking Volume',
                value: '₹$grossVolume',
                subtitle: 'Net 90%: ₹$netPayout',
                badgeText: '+14% Trend',
                badgeColor: NandhiColors.emeraldGreen,
                icon: Icons.currency_rupee_rounded,
                accent: NandhiColors.primaryBlue,
              ),
              _PartnerKpiMetricCard(
                title: 'Active In-Bay Jobs',
                value: '${activeInBay.length}',
                subtitle: '$occupiedBays/$totalBays bays occupied',
                badgeText: 'LIVE FLOOR',
                badgeColor: NandhiColors.accentOrange,
                icon: Icons.build_circle_outlined,
                accent: NandhiColors.accentOrange,
              ),
              _PartnerKpiMetricCard(
                title: 'Pending Bookings',
                value: '${pendingRequests.length}',
                subtitle: pendingRequests.isEmpty ? 'All caught up' : 'Action required',
                badgeText: pendingRequests.isEmpty ? 'CLEAR' : 'URGENT',
                badgeColor: pendingRequests.isEmpty ? NandhiColors.emeraldGreen : NandhiColors.nandhiRed,
                icon: Icons.pending_actions_rounded,
                accent: NandhiColors.nandhiRed,
              ),
              _PartnerKpiMetricCard(
                title: 'Completed Fulfilled',
                value: '${completedBookings.length}',
                subtitle: '★ ${ws.rating} (${ws.reviewCount} reviews)',
                badgeText: '100% On-Time SLA',
                badgeColor: NandhiColors.emeraldGreen,
                icon: Icons.task_alt_rounded,
                accent: NandhiColors.emeraldGreen,
              ),
            ],
          ),
          const SizedBox(height: 18),

          // Incoming booking requests queue
          Row(
            children: [
              const Icon(Icons.notifications_active_outlined, color: NandhiColors.nandhiRed, size: 19),
              const SizedBox(width: 6),
              Expanded(
                child: Text(
                  'Incoming Booking Requests (${pendingRequests.length})',
                  style: const TextStyle(fontFamily: 'Sora', fontSize: 15.5, fontWeight: FontWeight.w800),
                ),
              ),
              TextButton(
                onPressed: () => appVm.setWorkshopTab(1),
                child: const Text('All Queue', style: TextStyle(fontWeight: FontWeight.w800, color: NandhiColors.nandhiRed)),
              ),
            ],
          ),
          const SizedBox(height: 6),
          if (pendingRequests.isEmpty)
            Container(
              padding: const EdgeInsets.all(18),
              decoration: BoxDecoration(
                color: isDark ? NandhiColors.darkSurface : NandhiColors.canvasWhite,
                borderRadius: BorderRadius.circular(16),
                border: Border.all(color: isDark ? NandhiColors.darkOutline : NandhiColors.canvasCoolGrey200),
              ),
              child: Row(
                children: [
                  const Icon(Icons.check_circle_outline_rounded, color: NandhiColors.emeraldGreen, size: 28),
                  const SizedBox(width: 12),
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        const Text('No pending booking requests', style: TextStyle(fontWeight: FontWeight.w800)),
                        Text(
                          'Pull down to sync latest customer bookings from Cloud Firestore.',
                          style: TextStyle(fontSize: 12, color: cs.onSurfaceVariant),
                        ),
                      ],
                    ),
                  ),
                ],
              ),
            )
          else
            ...pendingRequests.map(
              (b) => Container(
                margin: const EdgeInsets.only(bottom: 12),
                padding: const EdgeInsets.all(14),
                decoration: BoxDecoration(
                  color: isDark ? NandhiColors.darkSurface : NandhiColors.canvasWhite,
                  borderRadius: BorderRadius.circular(18),
                  border: Border.all(color: NandhiColors.nandhiRed.withOpacity(0.4), width: 1.2),
                ),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Row(
                      children: [
                        Expanded(
                          child: Text(
                            '#${b.bookingNumber} • ${b.customerName}',
                            style: const TextStyle(fontWeight: FontWeight.w800, fontSize: 14.5),
                          ),
                        ),
                        StatusBadge(
                          text: '₹${b.totalAmount}',
                          color: NandhiColors.nandhiRed,
                          bgColor: NandhiColors.nandhiRed.withOpacity(0.12),
                        ),
                      ],
                    ),
                    const SizedBox(height: 4),
                    Text(
                      '${b.vehicle.make} ${b.vehicle.model} (${b.vehicle.regNumber}) • ${b.scheduledDate}, ${b.scheduledTimeSlot}',
                      style: TextStyle(fontSize: 12, color: cs.onSurfaceVariant),
                    ),
                    const SizedBox(height: 4),
                    Text(
                      b.services.map((s) => s.name).join(' • '),
                      maxLines: 2,
                      overflow: TextOverflow.ellipsis,
                      style: const TextStyle(fontSize: 12, fontWeight: FontWeight.w600),
                    ),
                    const SizedBox(height: 12),
                    Row(
                      children: [
                        OutlinedButton.icon(
                          style: OutlinedButton.styleFrom(
                            foregroundColor: NandhiColors.errorRed,
                            side: const BorderSide(color: NandhiColors.errorRed),
                            shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(10)),
                          ),
                          onPressed: () => _showRejectBookingDialog(context, repo, b),
                          icon: const Icon(Icons.close_rounded, size: 16),
                          label: const Text('Reject', style: TextStyle(fontWeight: FontWeight.w800)),
                        ),
                        const SizedBox(width: 8),
                        Expanded(
                          child: ElevatedButton.icon(
                            style: ElevatedButton.styleFrom(
                              backgroundColor: NandhiColors.emeraldGreen,
                              foregroundColor: Colors.white,
                              shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(10)),
                            ),
                            onPressed: () {
                              final err = repo.advanceBookingStatus(
                                b.id,
                                BookingStatus.accepted,
                                serviceAdvisor: defaultAdvisor,
                              );
                              ScaffoldMessenger.of(context).showSnackBar(
                                SnackBar(
                                  content: Text(
                                    err ?? 'Accepted #${b.bookingNumber} • Assigned Advisor: $defaultAdvisor',
                                  ),
                                ),
                              );
                            },
                            icon: const Icon(Icons.check_rounded, size: 17),
                            label: const Text('Accept & Assign', style: TextStyle(fontWeight: FontWeight.w800)),
                          ),
                        ),
                      ],
                    ),
                  ],
                ),
              ),
            ),

          // Recent Active Service Orders
          const SizedBox(height: 8),
          Row(
            children: [
              const Expanded(
                child: Text(
                  'Active & Recent Bookings',
                  style: TextStyle(fontFamily: 'Sora', fontSize: 15.5, fontWeight: FontWeight.w800),
                ),
              ),
              TextButton(onPressed: () => appVm.setWorkshopTab(1), child: const Text('See All')),
            ],
          ),
          ...wsBookings.take(5).map(
                (b) => Card(
                  elevation: 0,
                  margin: const EdgeInsets.only(bottom: 10),
                  color: isDark ? NandhiColors.darkSurface : NandhiColors.canvasWhite,
                  shape: RoundedRectangleBorder(
                    borderRadius: BorderRadius.circular(15),
                    side: BorderSide(color: isDark ? NandhiColors.darkOutline : NandhiColors.canvasCoolGrey200),
                  ),
                  child: ListTile(
                    onTap: () => Navigator.of(context).push(
                      MaterialPageRoute(
                        builder: (_) => BookingDetailScreen(bookingId: b.id, isWorkshopStaff: true),
                      ),
                    ),
                    title: Row(
                      children: [
                        Expanded(
                          child: Text(
                            '#${b.bookingNumber} • ${b.customerName}',
                            style: const TextStyle(fontWeight: FontWeight.w800, fontSize: 13.5),
                          ),
                        ),
                        StatusBadge(
                          text: b.status.display,
                          color: b.status == BookingStatus.delivered
                              ? NandhiColors.emeraldGreen
                              : (b.status == BookingStatus.cancelled ? NandhiColors.errorRed : NandhiColors.primaryBlue),
                        ),
                      ],
                    ),
                    subtitle: Text(
                      '${b.vehicle.make} ${b.vehicle.model} (${b.vehicle.regNumber}) • ₹${b.totalAmount}',
                      style: const TextStyle(fontSize: 12),
                    ),
                    trailing: const Icon(Icons.chevron_right_rounded),
                  ),
                ),
              ),
        ],
      ),
    );
  }
}

class _VibrantQuickActionCard extends StatelessWidget {
  final IconData icon;
  final String label;
  final String subtitle;
  final Color color;
  final VoidCallback onTap;

  const _VibrantQuickActionCard({
    required this.icon,
    required this.label,
    required this.subtitle,
    required this.color,
    required this.onTap,
  });

  @override
  Widget build(BuildContext context) {
    final isDark = Theme.of(context).brightness == Brightness.dark;
    return Material(
      color: color.withOpacity(isDark ? 0.18 : 0.10),
      borderRadius: BorderRadius.circular(16),
      child: InkWell(
        onTap: onTap,
        borderRadius: BorderRadius.circular(16),
        child: Container(
          padding: const EdgeInsets.symmetric(vertical: 13, horizontal: 8),
          decoration: BoxDecoration(
            borderRadius: BorderRadius.circular(16),
            border: Border.all(color: color.withOpacity(0.32)),
          ),
          child: Column(
            children: [
              Container(
                padding: const EdgeInsets.all(8),
                decoration: BoxDecoration(color: color.withOpacity(0.18), shape: BoxShape.circle),
                child: Icon(icon, color: color, size: 22),
              ),
              const SizedBox(height: 7),
              Text(
                label,
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
                style: TextStyle(fontWeight: FontWeight.w800, fontSize: 12.5, color: color),
              ),
              Text(
                subtitle,
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
                style: TextStyle(fontSize: 10.5, color: Theme.of(context).colorScheme.onSurfaceVariant),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class _CompactSuiteBanner extends StatelessWidget {
  final IconData icon;
  final String title;
  final String subtitle;
  final Color color;
  final String badge;
  final VoidCallback onTap;

  const _CompactSuiteBanner({
    required this.icon,
    required this.title,
    required this.subtitle,
    required this.color,
    required this.badge,
    required this.onTap,
  });

  @override
  Widget build(BuildContext context) {
    final isDark = Theme.of(context).brightness == Brightness.dark;
    return Material(
      color: isDark ? NandhiColors.darkSurface : NandhiColors.canvasWhite,
      borderRadius: BorderRadius.circular(15),
      child: InkWell(
        onTap: onTap,
        borderRadius: BorderRadius.circular(15),
        child: Container(
          padding: const EdgeInsets.all(11),
          decoration: BoxDecoration(
            borderRadius: BorderRadius.circular(15),
            border: Border.all(color: color.withOpacity(0.38)),
          ),
          child: Row(
            children: [
              Container(
                padding: const EdgeInsets.all(7),
                decoration: BoxDecoration(color: color.withOpacity(0.14), borderRadius: BorderRadius.circular(10)),
                child: Icon(icon, color: color, size: 19),
              ),
              const SizedBox(width: 8),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Row(
                      children: [
                        Flexible(
                          child: Text(
                            title,
                            maxLines: 1,
                            overflow: TextOverflow.ellipsis,
                            style: const TextStyle(fontWeight: FontWeight.w800, fontSize: 12),
                          ),
                        ),
                        const SizedBox(width: 4),
                        Container(
                          padding: const EdgeInsets.symmetric(horizontal: 5, vertical: 1),
                          decoration: BoxDecoration(color: color, borderRadius: BorderRadius.circular(5)),
                          child: Text(
                            badge,
                            style: const TextStyle(color: Colors.white, fontSize: 8, fontWeight: FontWeight.w900),
                          ),
                        ),
                      ],
                    ),
                    Text(
                      subtitle,
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: TextStyle(fontSize: 10.5, color: Theme.of(context).colorScheme.onSurfaceVariant),
                    ),
                  ],
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class _ApprovalCountPill extends StatelessWidget {
  final String label;
  final int count;
  final Color color;

  const _ApprovalCountPill({required this.label, required this.count, required this.color});

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.symmetric(vertical: 8, horizontal: 8),
      decoration: BoxDecoration(
        color: color.withOpacity(0.12),
        borderRadius: BorderRadius.circular(12),
        border: Border.all(color: color.withOpacity(0.3)),
      ),
      child: Column(
        children: [
          Text('$count', style: TextStyle(fontSize: 16, fontWeight: FontWeight.w900, color: color)),
          const SizedBox(height: 1),
          Text(
            label,
            maxLines: 1,
            overflow: TextOverflow.ellipsis,
            style: TextStyle(fontSize: 10.5, fontWeight: FontWeight.w700, color: color),
          ),
        ],
      ),
    );
  }
}

class _PartnerKpiMetricCard extends StatelessWidget {
  final String title;
  final String value;
  final String subtitle;
  final String badgeText;
  final Color badgeColor;
  final IconData icon;
  final Color accent;

  const _PartnerKpiMetricCard({
    required this.title,
    required this.value,
    required this.subtitle,
    required this.badgeText,
    required this.badgeColor,
    required this.icon,
    required this.accent,
  });

  @override
  Widget build(BuildContext context) {
    final isDark = Theme.of(context).brightness == Brightness.dark;
    return Container(
      padding: const EdgeInsets.all(12),
      decoration: BoxDecoration(
        color: isDark ? NandhiColors.darkSurface : NandhiColors.canvasWhite,
        borderRadius: BorderRadius.circular(16),
        border: Border.all(color: isDark ? NandhiColors.darkOutline : NandhiColors.canvasCoolGrey200),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            children: [
              Icon(icon, color: accent, size: 18),
              const Spacer(),
              Container(
                padding: const EdgeInsets.symmetric(horizontal: 6, vertical: 2),
                decoration: BoxDecoration(
                  color: badgeColor.withOpacity(0.14),
                  borderRadius: BorderRadius.circular(8),
                ),
                child: Text(
                  badgeText,
                  style: TextStyle(fontSize: 9, fontWeight: FontWeight.w800, color: badgeColor),
                ),
              ),
            ],
          ),
          const Spacer(),
          Text(value, style: const TextStyle(fontFamily: 'Sora', fontSize: 19, fontWeight: FontWeight.w900)),
          const SizedBox(height: 2),
          Text(
            title,
            maxLines: 1,
            overflow: TextOverflow.ellipsis,
            style: const TextStyle(fontSize: 11.5, fontWeight: FontWeight.w700),
          ),
          Text(
            subtitle,
            maxLines: 1,
            overflow: TextOverflow.ellipsis,
            style: TextStyle(fontSize: 10.5, color: Theme.of(context).colorScheme.onSurfaceVariant),
          ),
        ],
      ),
    );
  }
}
