import 'package:flutter/material.dart';
import 'package:shared_preferences/shared_preferences.dart';

/// Explains why NandhiApp needs location before the operating-system permission prompt appears
/// (Google Play and Apple App Store both expect a clear purpose and a graceful "no" path).
class LocationRationale {
  static const String _acceptedKey = 'location_rationale_accepted_v1';

  /// True when the person has already seen and accepted the explanation on this device.
  static Future<bool> hasAccepted() async {
    try {
      final prefs = await SharedPreferences.getInstance();
      return prefs.getBool(_acceptedKey) ?? false;
    } catch (_) {
      return false;
    }
  }

  /// Shows the explanation once. Returns true when location may be requested.
  static Future<bool> ensureAccepted(BuildContext context) async {
    if (await hasAccepted()) return true;
    if (!context.mounted) return false;
    final ok = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('Use your location?'),
        content: const Text(
          'NandhiApp uses your location only while the app is open, to show nearby workshops and '
          'distance to them. You can also choose your city manually and keep using the app without '
          'sharing your location.',
        ),
        actions: [
          TextButton(onPressed: () => Navigator.pop(ctx, false), child: const Text('Not now')),
          FilledButton(onPressed: () => Navigator.pop(ctx, true), child: const Text('Continue')),
        ],
      ),
    );
    if (ok == true) {
      try {
        final prefs = await SharedPreferences.getInstance();
        await prefs.setBool(_acceptedKey, true);
      } catch (_) {}
    }
    return ok == true;
  }
}
