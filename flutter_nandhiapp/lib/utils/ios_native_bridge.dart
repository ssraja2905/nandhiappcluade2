import 'dart:typed_data';
import 'platform_bridge.dart';

export 'platform_bridge.dart' show UpiAppOption, DeviceLocationResult, PlatformBridge;

/// Compatibility wrapper delegating all calls to the cross-platform [PlatformBridge].
class IosNativeBridge {
  static Future<DeviceLocationResult> getCurrentLocation() => PlatformBridge.getCurrentLocation();

  static Future<bool> shareFile({
    required String filename,
    required Uint8List bytes,
    String? text,
    bool preferWhatsApp = false,
  }) =>
      PlatformBridge.shareFile(
        filename: filename,
        bytes: bytes,
        text: text,
        preferWhatsApp: preferWhatsApp,
      );

  static Future<bool> shareText({required String text, String subject = 'NandhiApp'}) =>
      PlatformBridge.shareText(text: text, subject: subject);

  static Future<bool> copyToClipboard(String text) => PlatformBridge.copyToClipboard(text);

  static Future<bool> openUrl(String url) => PlatformBridge.openUrl(url);

  static Future<bool> canOpenUrl(String url) => PlatformBridge.canOpenUrl(url);

  static Future<List<UpiAppOption>> queryAvailableUpiApps() => PlatformBridge.queryAvailableUpiApps();

  static Future<bool> launchUpiPayment({
    required UpiAppOption app,
    required String payeeVpa,
    required String payeeName,
    required double amount,
    required String note,
    required String txnRef,
  }) =>
      PlatformBridge.launchUpiPayment(
        app: app,
        payeeVpa: payeeVpa,
        payeeName: payeeName,
        amount: amount,
        note: note,
        txnRef: txnRef,
      );

  static Future<bool> openMaps({
    required double latitude,
    required double longitude,
    required String label,
    double? originLatitude,
    double? originLongitude,
  }) =>
      PlatformBridge.openMaps(
        latitude: latitude,
        longitude: longitude,
        label: label,
        originLatitude: originLatitude,
        originLongitude: originLongitude,
      );

  static Future<bool> openWhatsApp({required String phone, required String message}) =>
      PlatformBridge.openWhatsApp(phone: phone, message: message);

  static Future<bool> dialPhone(String phone) => PlatformBridge.dialPhone(phone);

  static Future<Uint8List?> pickDocumentBytes() => PlatformBridge.pickDocumentBytes();

  static Future<String?> pickImageBase64() => PlatformBridge.pickImageBase64();
}
