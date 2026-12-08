import 'package:flutter/foundation.dart';
import 'package:shared_preferences/shared_preferences.dart';
import '../models/models.dart';
import '../utils/platform_bridge.dart';

/// Unified Push Notification & Live Service Tracking coordinator for Flutter iOS & Android.
/// Dispatches real system notifications via native UNUserNotificationCenter (iOS)
/// and NotificationCompat + Home Screen AppWidget (Android).
class PushNotificationService extends ChangeNotifier {
  PushNotificationService._();
  static final PushNotificationService instance = PushNotificationService._();

  static const _kLatestUpdates = 'push_pref_latest_updates';
  static const _kCustomerBookings = 'push_pref_customer_bookings';
  static const _kWorkshopReceived = 'push_pref_workshop_received';
  static const _kLiveTracking = 'push_pref_live_tracking';

  SharedPreferences? _prefs;
  bool _latestUpdatesEnabled = true;
  bool _customerBookingUpdatesEnabled = true;
  bool _workshopBookingAlertsEnabled = true;
  bool _liveTrackingWidgetEnabled = true;
  bool _permissionGranted = false;

  bool get latestUpdatesEnabled => _latestUpdatesEnabled;
  bool get customerBookingUpdatesEnabled => _customerBookingUpdatesEnabled;
  bool get workshopBookingAlertsEnabled => _workshopBookingAlertsEnabled;
  bool get liveTrackingWidgetEnabled => _liveTrackingWidgetEnabled;
  bool get permissionGranted => _permissionGranted;

  Future<void> initialize() async {
    _prefs = await SharedPreferences.getInstance();
    _latestUpdatesEnabled = _prefs?.getBool(_kLatestUpdates) ?? true;
    _customerBookingUpdatesEnabled = _prefs?.getBool(_kCustomerBookings) ?? true;
    _workshopBookingAlertsEnabled = _prefs?.getBool(_kWorkshopReceived) ?? true;
    _liveTrackingWidgetEnabled = _prefs?.getBool(_kLiveTracking) ?? true;
    notifyListeners();
  }

  Future<bool> requestPermission() async {
    final granted = await PlatformBridge.requestNotificationPermission();
    _permissionGranted = granted;
    notifyListeners();
    return granted;
  }

  Future<void> setLatestUpdatesEnabled(bool value) async {
    _latestUpdatesEnabled = value;
    await _prefs?.setBool(_kLatestUpdates, value);
    notifyListeners();
  }

  Future<void> setCustomerBookingUpdatesEnabled(bool value) async {
    _customerBookingUpdatesEnabled = value;
    await _prefs?.setBool(_kCustomerBookings, value);
    notifyListeners();
  }

  Future<void> setWorkshopBookingAlertsEnabled(bool value) async {
    _workshopBookingAlertsEnabled = value;
    await _prefs?.setBool(_kWorkshopReceived, value);
    notifyListeners();
  }

  Future<void> setLiveTrackingWidgetEnabled(bool value, {Booking? activeBooking}) async {
    _liveTrackingWidgetEnabled = value;
    await _prefs?.setBool(_kLiveTracking, value);
    if (!value) {
      await PlatformBridge.stopLiveTracking(bookingId: activeBooking?.id ?? 'active');
    } else if (activeBooking != null) {
      await syncLiveTracking(activeBooking);
    }
    notifyListeners();
  }

  static int stepIndexForStatus(BookingStatus status) {
    switch (status) {
      case BookingStatus.requested:
        return 1;
      case BookingStatus.accepted:
        return 2;
      case BookingStatus.vehicleReceived:
        return 3;
      case BookingStatus.serviceStarted:
        return 4;
      case BookingStatus.serviceCompleted:
        return 5;
      case BookingStatus.readyForPickup:
        return 6;
      case BookingStatus.delivered:
        return 7;
      case BookingStatus.cancelled:
        return 1;
    }
  }

  static String etaLabelForBooking(Booking booking) {
    switch (booking.status) {
      case BookingStatus.requested:
        return 'Confirming slot';
      case BookingStatus.accepted:
        return 'Slot ${booking.scheduledTimeSlot}';
      case BookingStatus.vehicleReceived:
        return '40-pt inspection';
      case BookingStatus.serviceStarted:
        return 'Bay work live';
      case BookingStatus.serviceCompleted:
        return 'Final QC passed';
      case BookingStatus.readyForPickup:
        return booking.isPaid ? 'Ready for handover' : 'Pay & pick up';
      case BookingStatus.delivered:
        return 'Delivered';
      case BookingStatus.cancelled:
        return 'Cancelled';
    }
  }

  Future<void> notifyWorkshopBookingReceived(Booking booking) async {
    if (!_workshopBookingAlertsEnabled) return;
    final services = booking.services.map((s) => s.name).join(', ');
    await PlatformBridge.showPushNotification(
      title: 'New Booking Received • #${booking.bookingNumber}',
      body: '${booking.customerName} booked ${services.isEmpty ? "vehicle service" : services} '
          'for ${booking.vehicle.make} ${booking.vehicle.model} (${booking.scheduledDate} ${booking.scheduledTimeSlot}).',
      channel: 'workshop_received',
      id: 'ws_recv_${booking.id}',
    );
  }

  Future<void> notifyCustomerBookingStatus(Booking booking) async {
    if (!_customerBookingUpdatesEnabled) return;
    final vehicle = '${booking.vehicle.make} ${booking.vehicle.model} (${booking.vehicle.regNumber})';
    final body = booking.status == BookingStatus.readyForPickup
        ? '$vehicle is ready for pickup at ${booking.workshopName}! Total: ₹${booking.totalAmount}.'
        : '$vehicle at ${booking.workshopName} is now ${booking.status.display}.'
            '${(booking.technicianName?.isNotEmpty == true) ? " Tech: ${booking.technicianName}." : ""}';
    await PlatformBridge.showPushNotification(
      title: 'Booking #${booking.bookingNumber} • ${booking.status.display}',
      body: body,
      channel: 'booking_status',
      id: 'cust_status_${booking.id}_${booking.status.name}',
    );
  }

  Future<void> notifyCustomerEstimateOrPayment({
    required String title,
    required String body,
    String channel = 'booking_status',
  }) async {
    if (channel == 'workshop_received' && !_workshopBookingAlertsEnabled) return;
    if (channel == 'booking_status' && !_customerBookingUpdatesEnabled) return;
    await PlatformBridge.showPushNotification(
      title: title,
      body: body,
      channel: channel,
    );
  }

  Future<void> notifyLatestUpdate({
    required String title,
    required String message,
  }) async {
    if (!_latestUpdatesEnabled) return;
    await PlatformBridge.showPushNotification(
      title: title,
      body: message,
      channel: 'latest_updates',
    );
  }

  Future<void> syncLiveTracking(Booking booking) async {
    final isDone = booking.status == BookingStatus.delivered || booking.status == BookingStatus.cancelled;
    if (!_liveTrackingWidgetEnabled) {
      if (isDone) {
        await PlatformBridge.stopLiveTracking(bookingId: booking.id);
      }
      return;
    }
    await PlatformBridge.startOrUpdateLiveTracking(
      bookingId: booking.id,
      bookingNumber: booking.bookingNumber,
      workshopName: booking.workshopName,
      vehicle: '${booking.vehicle.make} ${booking.vehicle.model} (${booking.vehicle.regNumber})',
      statusLabel: booking.status.display,
      stepIndex: stepIndexForStatus(booking.status),
      totalSteps: 7,
      technician: booking.technicianName ?? '',
      eta: etaLabelForBooking(booking),
      isCompleted: isDone,
    );
  }

  Future<void> clearLiveTracking({String bookingId = 'active'}) async {
    await PlatformBridge.stopLiveTracking(bookingId: bookingId);
  }
}
