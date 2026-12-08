import 'dart:convert';
import 'dart:io';
import 'dart:math' as math;
import '../models/models.dart';
import 'cloud_firestore_service.dart';

class GoogleRouteStep {
  final String instruction;
  final String distanceText;
  final String durationText;

  const GoogleRouteStep({
    required this.instruction,
    required this.distanceText,
    required this.durationText,
  });
}

class GoogleRouteResult {
  final List<({double lat, double lon})> points;
  final String encodedPolyline;
  final double distanceKm;
  final String distanceText;
  final String durationText;
  final List<GoogleRouteStep> steps;

  const GoogleRouteResult({
    required this.points,
    required this.encodedPolyline,
    required this.distanceKm,
    required this.distanceText,
    required this.durationText,
    this.steps = const [],
  });
}

class GeocodedPlace {
  final String city;
  final String locality;
  final String pincode;
  final String formattedAddress;

  const GeocodedPlace({
    required this.city,
    required this.locality,
    required this.pincode,
    required this.formattedAddress,
  });
}

/// Google Maps Platform service for Flutter Android & iOS:
/// - Google Routes API v2 + Directions REST API (live route polyline, distance, ETA, steps)
/// - Google Geocoding API (reverse geocode workshop pin / GPS coordinates)
/// - Google Maps Static API (live roadmap imagery with pins & driving route path)
class GoogleMapsService {
  static final GoogleMapsService instance = GoogleMapsService._internal();
  GoogleMapsService._internal();

  final HttpClient _http = HttpClient()..connectionTimeout = const Duration(seconds: 10);

  String get _apiKey => CloudFirestoreService.instance.mapsApiKey.trim();
  bool get hasValidApiKey =>
      _apiKey.isNotEmpty && !_apiKey.toLowerCase().contains('placeholder');

  Future<GoogleRouteResult?> fetchDrivingRoute({
    required double originLat,
    required double originLon,
    required double destLat,
    required double destLon,
  }) async {
    if (!hasValidApiKey ||
        originLat == 0.0 ||
        originLon == 0.0 ||
        destLat == 0.0 ||
        destLon == 0.0) {
      return null;
    }

    // 1. Primary: Google Routes API v2
    try {
      final uri = Uri.parse('https://routes.googleapis.com/directions/v2:computeRoutes');
      final req = await _http.postUrl(uri);
      req.headers.contentType = ContentType.json;
      req.headers.set('X-Goog-Api-Key', _apiKey);
      req.headers.set(
        'X-Goog-FieldMask',
        'routes.duration,routes.distanceMeters,routes.polyline.encodedPolyline,routes.legs.steps.navigationInstruction,routes.legs.steps.distanceMeters,routes.legs.steps.staticDuration',
      );
      req.add(utf8.encode(jsonEncode({
        'origin': {
          'location': {
            'latLng': {'latitude': originLat, 'longitude': originLon}
          }
        },
        'destination': {
          'location': {
            'latLng': {'latitude': destLat, 'longitude': destLon}
          }
        },
        'travelMode': 'DRIVE',
        'routingPreference': 'TRAFFIC_AWARE',
        'computeAlternativeRoutes': false,
      })));

      final res = await req.close().timeout(const Duration(seconds: 12));
      final body = await res.transform(utf8.decoder).join();
      if (res.statusCode >= 200 && res.statusCode < 300) {
        final json = jsonDecode(body) as Map<String, dynamic>;
        final routes = json['routes'] as List?;
        if (routes != null && routes.isNotEmpty) {
          final route = Map<String, dynamic>.from(routes.first as Map);
          final meters = (route['distanceMeters'] as num?)?.toInt() ?? 0;
          final durationStr = (route['duration'] ?? '0s').toString();
          final encoded = (route['polyline']?['encodedPolyline'] ?? '').toString();
          final pts = decodePolyline(encoded);
          final steps = <GoogleRouteStep>[];
          final legs = route['legs'] as List?;
          if (legs != null && legs.isNotEmpty) {
            final legSteps = (legs.first as Map)['steps'] as List?;
            if (legSteps != null) {
              for (final rawStep in legSteps) {
                if (rawStep is! Map) continue;
                final instr = (rawStep['navigationInstruction']?['instructions'] ?? '').toString().trim();
                if (instr.isEmpty) continue;
                final sMeters = (rawStep['distanceMeters'] as num?)?.toInt() ?? 0;
                final sDur = (rawStep['staticDuration'] ?? '0s').toString();
                steps.add(GoogleRouteStep(
                  instruction: instr,
                  distanceText: _formatMeters(sMeters),
                  durationText: _formatDurationSeconds(sDur),
                ));
              }
            }
          }
          if (pts.isNotEmpty) {
            return GoogleRouteResult(
              points: pts,
              encodedPolyline: encoded,
              distanceKm: meters / 1000.0,
              distanceText: _formatMeters(meters),
              durationText: _formatDurationSeconds(durationStr),
              steps: steps,
            );
          }
        }
      }
    } catch (_) {}

    // 2. Fallback: Google Directions API
    try {
      final uri = Uri.parse(
        'https://maps.googleapis.com/maps/api/directions/json'
        '?origin=$originLat,$originLon&destination=$destLat,$destLon'
        '&mode=driving&key=${Uri.encodeQueryComponent(_apiKey)}',
      );
      final req = await _http.getUrl(uri);
      final res = await req.close().timeout(const Duration(seconds: 12));
      final body = await res.transform(utf8.decoder).join();
      if (res.statusCode >= 200 && res.statusCode < 300) {
        final json = jsonDecode(body) as Map<String, dynamic>;
        final routes = json['routes'] as List?;
        if (routes != null && routes.isNotEmpty) {
          final route = Map<String, dynamic>.from(routes.first as Map);
          final legs = route['legs'] as List?;
          final leg = (legs != null && legs.isNotEmpty) ? Map<String, dynamic>.from(legs.first as Map) : null;
          final meters = (leg?['distance']?['value'] as num?)?.toInt() ?? 0;
          final distText = (leg?['distance']?['text'] ?? _formatMeters(meters)).toString();
          final durText = (leg?['duration']?['text'] ?? '').toString();
          final encoded = (route['overview_polyline']?['points'] ?? '').toString();
          final pts = decodePolyline(encoded);
          if (pts.isNotEmpty) {
            return GoogleRouteResult(
              points: pts,
              encodedPolyline: encoded,
              distanceKm: meters / 1000.0,
              distanceText: distText,
              durationText: durText,
            );
          }
        }
      }
    } catch (_) {}

    return null;
  }

  Future<GeocodedPlace?> reverseGeocode(double latitude, double longitude) async {
    if (!hasValidApiKey || latitude == 0.0 || longitude == 0.0) return null;
    try {
      final uri = Uri.parse(
        'https://maps.googleapis.com/maps/api/geocode/json'
        '?latlng=$latitude,$longitude&key=${Uri.encodeQueryComponent(_apiKey)}',
      );
      final req = await _http.getUrl(uri);
      final res = await req.close().timeout(const Duration(seconds: 10));
      final body = await res.transform(utf8.decoder).join();
      if (res.statusCode < 200 || res.statusCode >= 300) return null;
      final json = jsonDecode(body) as Map<String, dynamic>;
      final results = json['results'] as List?;
      if (results == null || results.isEmpty) return null;
      final first = Map<String, dynamic>.from(results.first as Map);
      final formatted = (first['formatted_address'] ?? '').toString();
      final comps = first['address_components'] as List? ?? const [];
      var city = '';
      var locality = '';
      var pincode = '';
      for (final raw in comps) {
        if (raw is! Map) continue;
        final types = (raw['types'] as List? ?? const []).map((e) => e.toString()).toList();
        final name = (raw['long_name'] ?? '').toString();
        if (city.isEmpty && types.contains('locality')) city = name;
        if (city.isEmpty &&
            (types.contains('administrative_area_level_2') ||
                types.contains('administrative_area_level_3'))) {
          city = name;
        }
        if (locality.isEmpty &&
            (types.contains('sublocality_level_1') ||
                types.contains('sublocality') ||
                types.contains('neighborhood'))) {
          locality = name;
        }
        if (pincode.isEmpty && types.contains('postal_code')) pincode = name;
      }
      return GeocodedPlace(
        city: city,
        locality: locality,
        pincode: pincode,
        formattedAddress: formatted,
      );
    } catch (_) {
      return null;
    }
  }

  String? buildWorkshopPinStaticMapUrl({
    required double latitude,
    required double longitude,
    int zoom = 15,
    int width = 640,
    int height = 340,
  }) {
    if (!hasValidApiKey) return null;
    return 'https://maps.googleapis.com/maps/api/staticmap'
        '?center=$latitude,$longitude'
        '&zoom=$zoom'
        '&size=${width}x$height'
        '&scale=2'
        '&maptype=roadmap'
        '&markers=${Uri.encodeQueryComponent('color:red|$latitude,$longitude')}'
        '&key=${Uri.encodeQueryComponent(_apiKey)}';
  }

  String? buildNearbyRoutesStaticMapUrl({
    required double userLat,
    required double userLon,
    required List<Workshop> workshops,
    Workshop? selected,
    String? encodedPolyline,
    int width = 640,
    int height = 480,
  }) {
    if (!hasValidApiKey) return null;
    final buf = StringBuffer('https://maps.googleapis.com/maps/api/staticmap?');
    if (encodedPolyline != null && encodedPolyline.isNotEmpty) {
      buf.write('size=${width}x$height&scale=2&maptype=roadmap');
      buf.write('&path=${Uri.encodeQueryComponent('weight:5|color:0x1D4ED8FF|enc:$encodedPolyline')}');
    } else if (selected != null && workshops.length > 1) {
      buf.write('center=$userLat,$userLon&zoom=12&size=${width}x$height&scale=2&maptype=roadmap');
    } else {
      buf.write('center=$userLat,$userLon&zoom=13&size=${width}x$height&scale=2&maptype=roadmap');
    }

    // Customer live location blue marker
    buf.write('&markers=${Uri.encodeQueryComponent('color:blue|label:U|$userLat,$userLon')}');

    // Selected workshop highlight marker
    if (selected != null && selected.latitude != 0.0 && selected.longitude != 0.0) {
      buf.write('&markers=${Uri.encodeQueryComponent('color:red|label:W|${selected.latitude},${selected.longitude}')}');
    }
    // Other nearby workshops (up to 8 to stay cleanly within URL bounds)
    var count = 0;
    for (final w in workshops) {
      if (w.id == selected?.id || w.latitude == 0.0 || w.longitude == 0.0) continue;
      buf.write('&markers=${Uri.encodeQueryComponent('color:orange|size:small|${w.latitude},${w.longitude}')}');
      count++;
      if (count >= 8) break;
    }

    buf.write('&key=${Uri.encodeQueryComponent(_apiKey)}');
    return buf.toString();
  }

  /// Converts a tap position `(dx, dy)` inside a Google Maps Static image of
  /// `(width, height)` centered at `(centerLat, centerLon)` with `zoom` into `(lat, lon)`.
  static ({double lat, double lon}) pixelToLatLng({
    required double dx,
    required double dy,
    required double width,
    required double height,
    required double centerLat,
    required double centerLon,
    required int zoom,
  }) {
    final scale = (256 * math.pow(2, zoom)).toDouble();
    final siny = math.sin(centerLat * math.pi / 180.0).clamp(-0.9999, 0.9999);
    final worldCenterX = scale * (0.5 + centerLon / 360.0);
    final worldCenterY = scale * (0.5 - math.log((1 + siny) / (1 - siny)) / (4 * math.pi));

    final worldX = worldCenterX + (dx - width / 2.0);
    final worldY = worldCenterY + (dy - height / 2.0);

    final lon = ((worldX / scale) - 0.5) * 360.0;
    final expTerm = math.exp((0.5 - worldY / scale) * 4 * math.pi);
    final lat = (math.asin((expTerm - 1) / (expTerm + 1)) * 180.0 / math.pi).clamp(-85.0, 85.0);
    return (
      lat: double.parse(lat.toStringAsFixed(5)),
      lon: double.parse(lon.toStringAsFixed(5)),
    );
  }

  static List<({double lat, double lon})> decodePolyline(String encoded) {
    if (encoded.isEmpty) return const [];
    final points = <({double lat, double lon})>[];
    var index = 0;
    final len = encoded.length;
    var lat = 0;
    var lng = 0;
    while (index < len) {
      int b;
      var shift = 0;
      var result = 0;
      do {
        b = encoded.codeUnitAt(index++) - 63;
        result |= (b & 0x1f) << shift;
        shift += 5;
      } while (b >= 0x20 && index < len);
      final dlat = (result & 1) != 0 ? ~(result >> 1) : (result >> 1);
      lat += dlat;

      if (index >= len) break;
      shift = 0;
      result = 0;
      do {
        b = encoded.codeUnitAt(index++) - 63;
        result |= (b & 0x1f) << shift;
        shift += 5;
      } while (b >= 0x20 && index < len);
      final dlng = (result & 1) != 0 ? ~(result >> 1) : (result >> 1);
      lng += dlng;

      points.add((lat: lat / 1e5, lon: lng / 1e5));
    }
    return points;
  }

  static String _formatMeters(int meters) {
    if (meters <= 0) return 'Nearby';
    if (meters < 1000) return '$meters m';
    final km = (meters / 100.0).round() / 10.0;
    return '$km km';
  }

  static String _formatDurationSeconds(String raw) {
    final clean = raw.endsWith('s') ? raw.substring(0, raw.length - 1) : raw;
    final secs = double.tryParse(clean)?.round() ?? 0;
    if (secs <= 0) return '';
    final mins = (secs / 60.0).round().clamp(1, 9999);
    if (mins < 60) return '$mins min';
    final h = mins ~/ 60;
    final m = mins % 60;
    return m == 0 ? '${h}h' : '${h}h ${m}m';
  }
}
