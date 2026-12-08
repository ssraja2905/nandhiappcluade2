import 'package:flutter/material.dart';
import 'package:provider/provider.dart';
import '../models/models.dart';
import '../services/push_notification_service.dart';
import '../theme/nandhi_theme.dart';
import '../utils/platform_bridge.dart';

const List<(BookingStatus, String)> _liveTrackSteps = [
  (BookingStatus.requested, 'Booked'),
  (BookingStatus.accepted, 'Accepted'),
  (BookingStatus.vehicleReceived, 'Checked In'),
  (BookingStatus.serviceStarted, 'In Bay'),
  (BookingStatus.serviceCompleted, 'QC Done'),
  (BookingStatus.readyForPickup, 'Ready'),
  (BookingStatus.delivered, 'Delivered'),
];

/// Apple Live Activity & Android Material 3 styled Live Service Tracking Widget.
/// Displays pulsing live badge, 7-stage milestone tracker, technician/ETA, and
/// one-tap pinning to iOS Lock Screen / Notification Center & Android Live Bar/Home Widget.
class LiveServiceTrackingWidget extends StatefulWidget {
  final Booking booking;
  final VoidCallback onOpenTracking;

  const LiveServiceTrackingWidget({
    super.key,
    required this.booking,
    required this.onOpenTracking,
  });

  @override
  State<LiveServiceTrackingWidget> createState() => _LiveServiceTrackingWidgetState();
}

class _LiveServiceTrackingWidgetState extends State<LiveServiceTrackingWidget>
    with SingleTickerProviderStateMixin {
  late final AnimationController _pulseCtrl;
  String? _lastSyncedKey;

  @override
  void initState() {
    super.initState();
    _pulseCtrl = AnimationController(
      vsync: this,
      duration: const Duration(milliseconds: 900),
      lowerBound: 0.35,
      upperBound: 1.0,
    )..repeat(reverse: true);
    _syncNativeWidget();
  }

  @override
  void didUpdateWidget(covariant LiveServiceTrackingWidget oldWidget) {
    super.didUpdateWidget(oldWidget);
    _syncNativeWidget();
  }

  void _syncNativeWidget() {
    final b = widget.booking;
    final key = '${b.id}_${b.status.name}_${b.technicianName}_${b.isPaid}';
    if (_lastSyncedKey == key) return;
    _lastSyncedKey = key;
    WidgetsBinding.instance.addPostFrameCallback((_) {
      PushNotificationService.instance.syncLiveTracking(b);
    });
  }

  @override
  void dispose() {
    _pulseCtrl.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final pushSvc = context.watch<PushNotificationService>();
    final b = widget.booking;
    final stepIdx = PushNotificationService.stepIndexForStatus(b.status);
    final totalSteps = _liveTrackSteps.length;
    final eta = PushNotificationService.etaLabelForBooking(b);
    final isPinned = pushSvc.liveTrackingWidgetEnabled;

    return GestureDetector(
      onTap: widget.onOpenTracking,
      child: Container(
        decoration: BoxDecoration(
          gradient: const LinearGradient(
            colors: [Color(0xFF0F172A), Color(0xFF1E293B)],
            begin: Alignment.topLeft,
            end: Alignment.bottomRight,
          ),
          borderRadius: BorderRadius.circular(20),
          border: Border.all(color: const Color(0xFF334155)),
          boxShadow: [
            BoxShadow(
              color: Colors.black.withOpacity(0.18),
              blurRadius: 12,
              offset: const Offset(0, 6),
            ),
          ],
        ),
        padding: const EdgeInsets.all(16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            // Header Row: Live Pulse Badge + Step Counter
            Row(
              children: [
                Container(
                  padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 4),
                  decoration: BoxDecoration(
                    color: NandhiColors.nandhiRed.withOpacity(0.24),
                    borderRadius: BorderRadius.circular(20),
                  ),
                  child: Row(
                    mainAxisSize: MainAxisSize.min,
                    children: [
                      FadeTransition(
                        opacity: _pulseCtrl,
                        child: Container(
                          width: 8,
                          height: 8,
                          decoration: const BoxDecoration(
                            color: NandhiColors.nandhiRed,
                            shape: BoxShape.circle,
                          ),
                        ),
                      ),
                      const SizedBox(width: 6),
                      Text(
                        'LIVE TRACKING • #${b.bookingNumber}',
                        style: const TextStyle(
                          color: Colors.white,
                          fontSize: 10.5,
                          fontWeight: FontWeight.w800,
                          letterSpacing: 0.4,
                        ),
                      ),
                    ],
                  ),
                ),
                const Spacer(),
                Container(
                  padding: const EdgeInsets.symmetric(horizontal: 9, vertical: 3),
                  decoration: BoxDecoration(
                    color: Colors.white.withOpacity(0.12),
                    borderRadius: BorderRadius.circular(14),
                  ),
                  child: Text(
                    'Step $stepIdx/$totalSteps',
                    style: const TextStyle(
                      color: Color(0xFF38BDF8),
                      fontSize: 11,
                      fontWeight: FontWeight.w800,
                    ),
                  ),
                ),
              ],
            ),
            const SizedBox(height: 10),

            // Status Title + Workshop + Vehicle
            Text(
              b.status.display,
              style: const TextStyle(
                color: Colors.white,
                fontSize: 17,
                fontWeight: FontWeight.w800,
              ),
              maxLines: 1,
              overflow: TextOverflow.ellipsis,
            ),
            const SizedBox(height: 2),
            Text(
              '${b.workshopName} • ${b.vehicle.make} ${b.vehicle.model} (${b.vehicle.regNumber})',
              style: const TextStyle(color: Color(0xFFCBD5E1), fontSize: 12),
              maxLines: 1,
              overflow: TextOverflow.ellipsis,
            ),
            const SizedBox(height: 3),
            Text(
              '${(b.technicianName?.isNotEmpty == true) ? "Tech: ${b.technicianName} • " : ""}$eta • ₹${b.totalAmount}',
              style: const TextStyle(
                color: Color(0xFF7DD3FC),
                fontSize: 11.5,
                fontWeight: FontWeight.w700,
              ),
              maxLines: 1,
              overflow: TextOverflow.ellipsis,
            ),
            const SizedBox(height: 12),

            // 7-Stage Segmented Live Progress Bar
            Row(
              children: List.generate(_liveTrackSteps.length, (idx) {
                final reached = (idx + 1) <= stepIdx;
                final isCurrent = (idx + 1) == stepIdx;
                return Expanded(
                  child: Padding(
                    padding: EdgeInsets.only(right: idx == _liveTrackSteps.length - 1 ? 0 : 4),
                    child: Column(
                      children: [
                        AnimatedContainer(
                          duration: const Duration(milliseconds: 300),
                          height: 5,
                          decoration: BoxDecoration(
                            borderRadius: BorderRadius.circular(4),
                            color: isCurrent
                                ? const Color(0xFF38BDF8)
                                : reached
                                    ? const Color(0xFF22C55E)
                                    : const Color(0xFF334155),
                          ),
                        ),
                        if (isCurrent) ...[
                          const SizedBox(height: 3),
                          Text(
                            _liveTrackSteps[idx].$2,
                            style: const TextStyle(
                              color: Color(0xFF38BDF8),
                              fontSize: 9,
                              fontWeight: FontWeight.w800,
                            ),
                            maxLines: 1,
                            overflow: TextOverflow.ellipsis,
                          ),
                        ],
                      ],
                    ),
                  ),
                );
              }),
            ),
            const SizedBox(height: 12),

            // Action Controls: Pin Live Widget (iOS Lock Screen / Android Bar), Call Workshop, Open Live View
            Row(
              children: [
                OutlinedButton.icon(
                  style: OutlinedButton.styleFrom(
                    foregroundColor: isPinned ? const Color(0xFF4ADE80) : const Color(0xFFCBD5E1),
                    side: BorderSide(
                      color: isPinned ? const Color(0xFF4ADE80) : const Color(0xFF475569),
                    ),
                    padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 6),
                    minimumSize: const Size(0, 38),
                    shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(12)),
                  ),
                  onPressed: () async {
                    if (!isPinned) {
                      await pushSvc.requestPermission();
                    }
                    await pushSvc.setLiveTrackingWidgetEnabled(!isPinned, activeBooking: b);
                    if (context.mounted) {
                      ScaffoldMessenger.of(context).showSnackBar(
                        SnackBar(
                          content: Text(
                            !isPinned
                                ? 'Live Tracking pinned to Lock Screen & Notification Shade!'
                                : 'Live Tracking banner paused.',
                          ),
                        ),
                      );
                    }
                  },
                  icon: Icon(
                    isPinned ? Icons.notifications_active : Icons.notifications_off_outlined,
                    size: 16,
                  ),
                  label: Text(
                    isPinned ? 'Live Pinned' : 'Pin Live',
                    style: const TextStyle(fontSize: 11.5, fontWeight: FontWeight.w700),
                  ),
                ),
                if (b.workshopPhone.isNotEmpty) ...[
                  const SizedBox(width: 8),
                  OutlinedButton.icon(
                    style: OutlinedButton.styleFrom(
                      foregroundColor: Colors.white,
                      side: const BorderSide(color: Color(0xFF475569)),
                      padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 6),
                      minimumSize: const Size(0, 38),
                      shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(12)),
                    ),
                    onPressed: () => PlatformBridge.dialPhone(b.workshopPhone),
                    icon: const Icon(Icons.call, size: 15),
                    label: const Text('Call', style: TextStyle(fontSize: 11.5, fontWeight: FontWeight.w700)),
                  ),
                ],
                const Spacer(),
                ElevatedButton.icon(
                  style: ElevatedButton.styleFrom(
                    backgroundColor: NandhiColors.nandhiRed,
                    foregroundColor: Colors.white,
                    padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 6),
                    minimumSize: const Size(0, 38),
                    shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(12)),
                  ),
                  onPressed: widget.onOpenTracking,
                  icon: const Icon(Icons.track_changes, size: 15),
                  label: const Text('Live View', style: TextStyle(fontSize: 12, fontWeight: FontWeight.w800)),
                ),
              ],
            ),
          ],
        ),
      ),
    );
  }
}

/// Compact Floating Live Tracking Pill displayed across non-Home Customer tabs.
class FloatingLiveTrackingPill extends StatelessWidget {
  final Booking booking;
  final VoidCallback onTap;

  const FloatingLiveTrackingPill({
    super.key,
    required this.booking,
    required this.onTap,
  });

  @override
  Widget build(BuildContext context) {
    final stepIdx = PushNotificationService.stepIndexForStatus(booking.status);
    final progress = (stepIdx / _liveTrackSteps.length).clamp(0.14, 1.0);

    return Material(
      color: Colors.transparent,
      child: InkWell(
        onTap: onTap,
        borderRadius: BorderRadius.circular(16),
        child: Container(
          margin: const EdgeInsets.fromLTRB(12, 4, 12, 8),
          padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 10),
          decoration: BoxDecoration(
            color: const Color(0xFF0F172A),
            borderRadius: BorderRadius.circular(16),
            border: Border.all(color: const Color(0xFF334155)),
            boxShadow: [
              BoxShadow(
                color: Colors.black.withOpacity(0.22),
                blurRadius: 10,
                offset: const Offset(0, 4),
              ),
            ],
          ),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              Row(
                children: [
                  Container(
                    width: 8,
                    height: 8,
                    decoration: const BoxDecoration(
                      color: Color(0xFF22C55E),
                      shape: BoxShape.circle,
                    ),
                  ),
                  const SizedBox(width: 8),
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                          'LIVE • ${booking.status.display}',
                          style: const TextStyle(
                            color: Colors.white,
                            fontWeight: FontWeight.w800,
                            fontSize: 12.5,
                          ),
                          maxLines: 1,
                          overflow: TextOverflow.ellipsis,
                        ),
                        Text(
                          '${booking.workshopName} • ${booking.vehicle.regNumber} (Step $stepIdx/7)',
                          style: const TextStyle(color: Color(0xFF94A3B8), fontSize: 11),
                          maxLines: 1,
                          overflow: TextOverflow.ellipsis,
                        ),
                      ],
                    ),
                  ),
                  const Text(
                    'Track →',
                    style: TextStyle(
                      color: Color(0xFF38BDF8),
                      fontWeight: FontWeight.w800,
                      fontSize: 12,
                    ),
                  ),
                ],
              ),
              const SizedBox(height: 6),
              ClipRRect(
                borderRadius: BorderRadius.circular(4),
                child: LinearProgressIndicator(
                  value: progress,
                  minHeight: 4,
                  backgroundColor: const Color(0xFF334155),
                  valueColor: const AlwaysStoppedAnimation<Color>(Color(0xFF38BDF8)),
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

/// Interactive Push Notifications & Live Tracking Preferences Dialog for Customer & Workshop users.
Future<void> showPushNotificationSettingsDialog(
  BuildContext context, {
  Booking? activeBooking,
}) async {
  await showDialog(
    context: context,
    builder: (ctx) => Consumer<PushNotificationService>(
      builder: (context, pushSvc, _) => AlertDialog(
        title: const Row(
          children: [
            Icon(Icons.notifications_active, color: NandhiColors.nandhiRed),
            SizedBox(width: 8),
            Expanded(
              child: Text(
                'Push Alerts & Live Tracking',
                style: TextStyle(fontSize: 17, fontWeight: FontWeight.w800),
              ),
            ),
          ],
        ),
        content: SingleChildScrollView(
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              SwitchListTile(
                contentPadding: EdgeInsets.zero,
                title: const Text('Latest Updates & Announcements', style: TextStyle(fontWeight: FontWeight.w700, fontSize: 13.5)),
                subtitle: const Text('App updates, verified deals & platform alerts', style: TextStyle(fontSize: 11.5)),
                value: pushSvc.latestUpdatesEnabled,
                onChanged: (v) => pushSvc.setLatestUpdatesEnabled(v),
              ),
              const Divider(height: 1),
              SwitchListTile(
                contentPadding: EdgeInsets.zero,
                title: const Text('Booking Status Updates (Customer)', style: TextStyle(fontWeight: FontWeight.w700, fontSize: 13.5)),
                subtitle: const Text('Accepted, check-in, bay work, QC & pickup ready', style: TextStyle(fontSize: 11.5)),
                value: pushSvc.customerBookingUpdatesEnabled,
                onChanged: (v) => pushSvc.setCustomerBookingUpdatesEnabled(v),
              ),
              const Divider(height: 1),
              SwitchListTile(
                contentPadding: EdgeInsets.zero,
                title: const Text('Booking Received Alerts (Workshop)', style: TextStyle(fontWeight: FontWeight.w700, fontSize: 13.5)),
                subtitle: const Text('Instant push alert when customers book a slot', style: TextStyle(fontSize: 11.5)),
                value: pushSvc.workshopBookingAlertsEnabled,
                onChanged: (v) => pushSvc.setWorkshopBookingAlertsEnabled(v),
              ),
              const Divider(height: 1),
              SwitchListTile(
                contentPadding: EdgeInsets.zero,
                title: const Text('Live Service Tracking Widget', style: TextStyle(fontWeight: FontWeight.w700, fontSize: 13.5)),
                subtitle: const Text('iOS Lock Screen / Notification Center & Android Live Bar', style: TextStyle(fontSize: 11.5)),
                value: pushSvc.liveTrackingWidgetEnabled,
                onChanged: (v) => pushSvc.setLiveTrackingWidgetEnabled(v, activeBooking: activeBooking),
              ),
              const SizedBox(height: 8),
              SizedBox(
                width: double.infinity,
                child: OutlinedButton.icon(
                  onPressed: () async {
                    final ok = await pushSvc.requestPermission();
                    if (context.mounted) {
                      ScaffoldMessenger.of(context).showSnackBar(
                        SnackBar(
                          content: Text(
                            ok
                                ? 'Push notifications enabled on this device!'
                                : 'Please allow Notifications in your device Settings.',
                          ),
                        ),
                      );
                    }
                  },
                  icon: const Icon(Icons.verified_user_outlined, size: 17),
                  label: const Text('Verify / Enable OS Push Permission'),
                ),
              ),
            ],
          ),
        ),
        actions: [
          ElevatedButton(
            onPressed: () => Navigator.pop(ctx),
            child: const Text('Done'),
          ),
        ],
      ),
    ),
  );
}
