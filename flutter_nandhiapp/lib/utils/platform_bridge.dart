import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';

class UpiAppOption {
  final String id;
  final String appName;
  final String scheme;
  final String subtitle;

  const UpiAppOption({
    required this.id,
    required this.appName,
    required this.scheme,
    required this.subtitle,
  });
}

class DeviceLocationResult {
  final double? latitude;
  final double? longitude;
  final double? accuracy;
  final String? error;

  const DeviceLocationResult({
    this.latitude,
    this.longitude,
    this.accuracy,
    this.error,
  });

  bool get isSuccess => latitude != null && longitude != null;
}

class PlatformBridge {
  static const MethodChannel _channel = MethodChannel('com.nandhiapp/native_bridge');

  static const List<UpiAppOption> _knownUpiApps = [
    UpiAppOption(
      id: 'gpay',
      appName: 'Google Pay (Tez)',
      scheme: 'tez://upi/pay',
      subtitle: 'Fast 1-tap GPay UPI',
    ),
    UpiAppOption(
      id: 'phonepe',
      appName: 'PhonePe',
      scheme: 'phonepe://pay',
      subtitle: 'PhonePe UPI Switch',
    ),
    UpiAppOption(
      id: 'paytm',
      appName: 'Paytm UPI',
      scheme: 'paytmmp://pay',
      subtitle: 'Paytm Bank & Wallet UPI',
    ),
    UpiAppOption(
      id: 'bhim',
      appName: 'BHIM / Any UPI App',
      scheme: 'upi://pay',
      subtitle: 'Standard NPCI UPI Switch',
    ),
  ];

  static Future<DeviceLocationResult> getCurrentLocation() async {
    try {
      final raw = await _channel.invokeMethod<dynamic>('getCurrentLocation');
      if (raw is Map) {
        final lat = (raw['latitude'] as num?)?.toDouble();
        final lon = (raw['longitude'] as num?)?.toDouble();
        final acc = (raw['accuracy'] as num?)?.toDouble();
        final err = raw['error']?.toString();
        return DeviceLocationResult(
          latitude: lat,
          longitude: lon,
          accuracy: acc,
          error: err,
        );
      }
      return const DeviceLocationResult(error: 'LOCATION_UNAVAILABLE');
    } catch (_) {
      return const DeviceLocationResult(error: 'BRIDGE_UNAVAILABLE');
    }
  }

  static Future<String?> verifyPhoneRecaptcha({
    required String siteKey,
    String authDomain = 'kenvira-nandhiapp.firebaseapp.com',
  }) async {
    try {
      final token = await _channel.invokeMethod<String>('verifyPhoneRecaptcha', {
        'siteKey': siteKey,
        'authDomain': authDomain,
      });
      if (token != null && token.trim().isNotEmpty) {
        return token.trim();
      }
      return null;
    } catch (_) {
      return null;
    }
  }

  static Future<bool> shareFile({
    required String filename,
    required Uint8List bytes,
    String? text,
    bool preferWhatsApp = false,
  }) async {
    try {
      final res = await _channel.invokeMethod<bool>('shareFile', {
        'filename': filename,
        'bytes': bytes,
        'text': text ?? '',
        'preferWhatsApp': preferWhatsApp,
      });
      return res ?? false;
    } catch (_) {
      return false;
    }
  }

  static Future<bool> shareText({
    required String text,
    String subject = 'NandhiApp',
  }) async {
    try {
      final res = await _channel.invokeMethod<bool>('shareText', {
        'text': text,
        'subject': subject,
      });
      return res ?? false;
    } catch (_) {
      return false;
    }
  }

  static Future<bool> copyToClipboard(String text) async {
    try {
      await Clipboard.setData(ClipboardData(text: text));
      return true;
    } catch (_) {
      try {
        final res = await _channel.invokeMethod<bool>('copyToClipboard', {'text': text});
        return res ?? false;
      } catch (_) {
        return false;
      }
    }
  }

  static Future<bool> openUrl(String url) async {
    try {
      final res = await _channel.invokeMethod<bool>('openUrl', {'url': url});
      return res ?? false;
    } catch (_) {
      return false;
    }
  }

  static Future<bool> canOpenUrl(String url) async {
    try {
      final res = await _channel.invokeMethod<bool>('canOpenUrl', {'url': url});
      return res ?? false;
    } catch (_) {
      return false;
    }
  }

  static Future<List<UpiAppOption>> queryAvailableUpiApps() async {
    final detected = <UpiAppOption>[];
    for (final app in _knownUpiApps) {
      if (await canOpenUrl(app.scheme)) {
        detected.add(app);
      }
    }
    if (detected.isEmpty) {
      return _knownUpiApps;
    }
    return detected;
  }

  static Future<bool> launchUpiPayment({
    required UpiAppOption app,
    required String payeeVpa,
    required String payeeName,
    required double amount,
    required String note,
    required String txnRef,
  }) async {
    final basePrefix = app.scheme.split('://').first;
    final uri = '$basePrefix://upi/pay'
        '?pa=${Uri.encodeComponent(payeeVpa)}'
        '&pn=${Uri.encodeComponent(payeeName)}'
        '&tn=${Uri.encodeComponent(note)}'
        '&tr=${Uri.encodeComponent(txnRef)}'
        '&am=${amount.toStringAsFixed(2)}'
        '&cu=INR';
    final launched = await openUrl(uri);
    if (!launched && basePrefix != 'upi') {
      final fallbackUri = 'upi://pay'
          '?pa=${Uri.encodeComponent(payeeVpa)}'
          '&pn=${Uri.encodeComponent(payeeName)}'
          '&tn=${Uri.encodeComponent(note)}'
          '&tr=${Uri.encodeComponent(txnRef)}'
          '&am=${amount.toStringAsFixed(2)}'
          '&cu=INR';
      return openUrl(fallbackUri);
    }
    return launched;
  }

  static Future<bool> openMaps({
    required double latitude,
    required double longitude,
    required String label,
    double? originLatitude,
    double? originLongitude,
  }) async {
    final encodedLabel = Uri.encodeComponent(label);
    final hasOrigin = originLatitude != null &&
        originLongitude != null &&
        originLatitude != 0.0 &&
        originLongitude != 0.0;
    if (!kIsWeb && defaultTargetPlatform == TargetPlatform.iOS) {
      final googleMapsIos = hasOrigin
          ? 'comgooglemaps://?saddr=$originLatitude,$originLongitude&daddr=$latitude,$longitude&directionsmode=driving'
          : 'comgooglemaps://?daddr=$latitude,$longitude&directionsmode=driving';
      if (await canOpenUrl(googleMapsIos)) {
        return openUrl(googleMapsIos);
      }
      final appleMapsUrl = hasOrigin
          ? 'https://maps.apple.com/?saddr=$originLatitude,$originLongitude&daddr=$latitude,$longitude&dirflg=d'
          : 'https://maps.apple.com/?q=$encodedLabel&ll=$latitude,$longitude';
      return openUrl(appleMapsUrl);
    }

    // Android & Web: Google Maps driving directions from live location first
    final dirUrl = hasOrigin
        ? 'https://www.google.com/maps/dir/?api=1&origin=$originLatitude,$originLongitude&destination=$latitude,$longitude&travelmode=driving'
        : 'https://www.google.com/maps/dir/?api=1&destination=$latitude,$longitude&travelmode=driving';
    if (await openUrl(dirUrl)) return true;
    final geoUri = 'geo:$latitude,$longitude?q=$latitude,$longitude($encodedLabel)';
    return openUrl(geoUri);
  }

  static Future<bool> openWhatsApp({
    required String phone,
    required String message,
  }) async {
    var digits = phone.replaceAll(RegExp(r'[^0-9]'), '');
    if (digits.length == 10) {
      digits = '91$digits';
    }
    final encoded = Uri.encodeComponent(message);
    final waScheme = digits.isNotEmpty
        ? 'whatsapp://send?phone=$digits&text=$encoded'
        : 'whatsapp://send?text=$encoded';
    if (await canOpenUrl(waScheme)) {
      if (await openUrl(waScheme)) return true;
    }
    final waWeb = digits.isNotEmpty
        ? 'https://wa.me/$digits?text=$encoded'
        : 'https://wa.me/?text=$encoded';
    return openUrl(waWeb);
  }

  static Future<bool> dialPhone(String phone) async {
    final cleaned = phone.replaceAll(RegExp(r'[^0-9+]'), '');
    if (cleaned.isEmpty) return false;
    return openUrl('tel:$cleaned');
  }

  static Future<Uint8List?> pickDocumentBytes() async {
    try {
      final res = await _channel.invokeMethod<Uint8List>('pickDocument');
      return res;
    } catch (_) {
      return null;
    }
  }

  static Future<String?> pickImageBase64() async {
    try {
      final res = await _channel.invokeMethod<String>('pickImageBase64');
      return res;
    } catch (_) {
      return null;
    }
  }

  static Future<bool> requestNotificationPermission() async {
    try {
      final res = await _channel.invokeMethod<bool>('requestNotificationPermission');
      return res ?? false;
    } catch (_) {
      return false;
    }
  }

  static Future<bool> showPushNotification({
    required String title,
    required String body,
    String channel = 'booking_status',
    String? id,
  }) async {
    try {
      final res = await _channel.invokeMethod<bool>('showPushNotification', {
        'id': id ?? 'nandhi_${DateTime.now().millisecondsSinceEpoch}',
        'title': title,
        'body': body,
        'channel': channel,
      });
      return res ?? false;
    } catch (_) {
      return false;
    }
  }

  static Future<bool> startOrUpdateLiveTracking({
    required String bookingId,
    required String bookingNumber,
    required String workshopName,
    required String vehicle,
    required String statusLabel,
    required int stepIndex,
    int totalSteps = 7,
    String technician = '',
    String eta = 'In Progress',
    bool isCompleted = false,
  }) async {
    try {
      final res = await _channel.invokeMethod<bool>('startOrUpdateLiveTracking', {
        'bookingId': bookingId,
        'bookingNumber': bookingNumber,
        'workshopName': workshopName,
        'vehicle': vehicle,
        'statusLabel': statusLabel,
        'stepIndex': stepIndex,
        'totalSteps': totalSteps,
        'technician': technician,
        'eta': eta,
        'isCompleted': isCompleted,
      });
      return res ?? false;
    } catch (_) {
      return false;
    }
  }

  static Future<bool> stopLiveTracking({String bookingId = 'active'}) async {
    try {
      final res = await _channel.invokeMethod<bool>('stopLiveTracking', {
        'bookingId': bookingId,
      });
      return res ?? false;
    } catch (_) {
      return false;
    }
  }

  static Future<Map<String, String>> getFirebaseConfig() async {
    try {
      final raw = await _channel.invokeMethod<dynamic>('getFirebaseConfig');
      if (raw is Map) {
        final out = <String, String>{};
        raw.forEach((k, v) {
          if (k != null && v != null && v.toString().trim().isNotEmpty) {
            out[k.toString()] = v.toString().trim();
          }
        });
        return out;
      }
      return const {};
    } catch (_) {
      return const {};
    }
  }
}
