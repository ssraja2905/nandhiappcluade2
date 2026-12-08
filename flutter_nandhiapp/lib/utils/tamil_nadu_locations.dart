import 'dart:math' as math;

class TamilNaduCity {
  final String name;
  final String district;
  final double latitude;
  final double longitude;
  final String defaultPincode;

  const TamilNaduCity({
    required this.name,
    required this.district,
    required this.latitude,
    required this.longitude,
    required this.defaultPincode,
  });
}

class LocationUtils {
  static const String _base32 = '0123456789bcdefghjkmnpqrstuvwxyz';

  static double calculateDistanceKm(
    double lat1,
    double lon1,
    double lat2,
    double lon2,
  ) {
    const earthRadiusKm = 6371.0;
    final dLat = _toRadians(lat2 - lat1);
    final dLon = _toRadians(lon2 - lon1);
    final a = math.pow(math.sin(dLat / 2), 2) +
        math.cos(_toRadians(lat1)) *
            math.cos(_toRadians(lat2)) *
            math.pow(math.sin(dLon / 2), 2);
    final c = 2 * math.atan2(math.sqrt(a), math.sqrt(1 - a));
    final distance = earthRadiusKm * c;
    final rounded = (distance * 10.0).roundToDouble() / 10.0;
    return rounded < 0.1 ? 0.1 : rounded;
  }

  static double _toRadians(double deg) => deg * (math.pi / 180.0);

  static String encodeGeohash(double latitude, double longitude, {int precision = 6}) {
    var latMin = -90.0;
    var latMax = 90.0;
    var lonMin = -180.0;
    var lonMax = 180.0;

    final geohash = StringBuffer();
    var isEven = true;
    var bit = 0;
    var ch = 0;

    while (geohash.length < precision) {
      if (isEven) {
        final mid = (lonMin + lonMax) / 2;
        if (longitude > mid) {
          ch |= (1 << (4 - bit));
          lonMin = mid;
        } else {
          lonMax = mid;
        }
      } else {
        final mid = (latMin + latMax) / 2;
        if (latitude > mid) {
          ch |= (1 << (4 - bit));
          latMin = mid;
        } else {
          latMax = mid;
        }
      }
      isEven = !isEven;
      if (bit < 4) {
        bit++;
      } else {
        geohash.write(_base32[ch]);
        bit = 0;
        ch = 0;
      }
    }
    return geohash.toString();
  }

  static const List<TamilNaduCity> tamilNaduCities = [
    TamilNaduCity(name: 'Chennai', district: 'Chennai', latitude: 13.0827, longitude: 80.2707, defaultPincode: '600001'),
    TamilNaduCity(name: 'Coimbatore', district: 'Coimbatore', latitude: 11.0168, longitude: 76.9558, defaultPincode: '641001'),
    TamilNaduCity(name: 'Madurai', district: 'Madurai', latitude: 9.9252, longitude: 78.1198, defaultPincode: '625001'),
    TamilNaduCity(name: 'Tiruchirappalli', district: 'Tiruchirappalli', latitude: 10.7905, longitude: 78.7047, defaultPincode: '620001'),
    TamilNaduCity(name: 'Salem', district: 'Salem', latitude: 11.6643, longitude: 78.1460, defaultPincode: '636001'),
    TamilNaduCity(name: 'Tirunelveli', district: 'Tirunelveli', latitude: 8.7139, longitude: 77.7567, defaultPincode: '627001'),
    TamilNaduCity(name: 'Tiruppur', district: 'Tiruppur', latitude: 11.1085, longitude: 77.3411, defaultPincode: '641601'),
    TamilNaduCity(name: 'Erode', district: 'Erode', latitude: 11.3410, longitude: 77.7172, defaultPincode: '638001'),
    TamilNaduCity(name: 'Vellore', district: 'Vellore', latitude: 12.9165, longitude: 79.1325, defaultPincode: '632001'),
    TamilNaduCity(name: 'Thoothukudi', district: 'Thoothukudi', latitude: 8.7642, longitude: 78.1348, defaultPincode: '628001'),
    TamilNaduCity(name: 'Dindigul', district: 'Dindigul', latitude: 10.3624, longitude: 77.9695, defaultPincode: '624001'),
    TamilNaduCity(name: 'Thanjavur', district: 'Thanjavur', latitude: 10.7870, longitude: 79.1378, defaultPincode: '613001'),
    TamilNaduCity(name: 'Ranipet', district: 'Ranipet', latitude: 12.9275, longitude: 79.3330, defaultPincode: '632401'),
    TamilNaduCity(name: 'Sivakasi', district: 'Virudhunagar', latitude: 9.4533, longitude: 77.8024, defaultPincode: '626123'),
    TamilNaduCity(name: 'Virudhunagar', district: 'Virudhunagar', latitude: 9.5872, longitude: 77.9514, defaultPincode: '626001'),
    TamilNaduCity(name: 'Karur', district: 'Karur', latitude: 10.9601, longitude: 78.0766, defaultPincode: '639001'),
    TamilNaduCity(name: 'Udhagamandalam (Ooty)', district: 'Nilgiris', latitude: 11.4102, longitude: 76.6950, defaultPincode: '643001'),
    TamilNaduCity(name: 'Hosur', district: 'Krishnagiri', latitude: 12.7409, longitude: 77.8253, defaultPincode: '635109'),
    TamilNaduCity(name: 'Krishnagiri', district: 'Krishnagiri', latitude: 12.5186, longitude: 78.2137, defaultPincode: '635001'),
    TamilNaduCity(name: 'Kanchipuram', district: 'Kanchipuram', latitude: 12.8342, longitude: 79.7036, defaultPincode: '631501'),
    TamilNaduCity(name: 'Nagercoil', district: 'Kanyakumari', latitude: 8.1833, longitude: 77.4119, defaultPincode: '629001'),
    TamilNaduCity(name: 'Cuddalore', district: 'Cuddalore', latitude: 11.7480, longitude: 79.7714, defaultPincode: '607001'),
    TamilNaduCity(name: 'Kumbakonam', district: 'Thanjavur', latitude: 10.9602, longitude: 79.3845, defaultPincode: '612001'),
    TamilNaduCity(name: 'Pollachi', district: 'Coimbatore', latitude: 10.6589, longitude: 77.0082, defaultPincode: '642001'),
    TamilNaduCity(name: 'Mettupalayam', district: 'Coimbatore', latitude: 11.2997, longitude: 76.9350, defaultPincode: '641301'),
    TamilNaduCity(name: 'Tiruvannamalai', district: 'Tiruvannamalai', latitude: 12.2253, longitude: 79.0747, defaultPincode: '606601'),
    TamilNaduCity(name: 'Pudukkottai', district: 'Pudukkottai', latitude: 10.3833, longitude: 78.8001, defaultPincode: '622001'),
    TamilNaduCity(name: 'Nagapattinam', district: 'Nagapattinam', latitude: 10.7672, longitude: 79.8449, defaultPincode: '611001'),
    TamilNaduCity(name: 'Namakkal', district: 'Namakkal', latitude: 11.2189, longitude: 78.1674, defaultPincode: '637001'),
    TamilNaduCity(name: 'Villupuram', district: 'Villupuram', latitude: 11.9401, longitude: 79.4861, defaultPincode: '605602'),
    TamilNaduCity(name: 'Theni', district: 'Theni', latitude: 10.0104, longitude: 77.4768, defaultPincode: '625531'),
    TamilNaduCity(name: 'Dharmapuri', district: 'Dharmapuri', latitude: 12.1211, longitude: 78.1582, defaultPincode: '636701'),
    TamilNaduCity(name: 'Ariyalur', district: 'Ariyalur', latitude: 11.1401, longitude: 79.0786, defaultPincode: '621704'),
    TamilNaduCity(name: 'Chengalpattu', district: 'Chengalpattu', latitude: 12.6819, longitude: 79.9888, defaultPincode: '603001'),
    TamilNaduCity(name: 'Kallakurichi', district: 'Kallakurichi', latitude: 11.7384, longitude: 78.9639, defaultPincode: '606202'),
    TamilNaduCity(name: 'Mayiladuthurai', district: 'Mayiladuthurai', latitude: 11.1018, longitude: 79.6522, defaultPincode: '609001'),
    TamilNaduCity(name: 'Perambalur', district: 'Perambalur', latitude: 11.2342, longitude: 78.8807, defaultPincode: '621212'),
    TamilNaduCity(name: 'Ramanathapuram', district: 'Ramanathapuram', latitude: 9.3639, longitude: 78.8395, defaultPincode: '623501'),
    TamilNaduCity(name: 'Tenkasi', district: 'Tenkasi', latitude: 8.9590, longitude: 77.3152, defaultPincode: '627811'),
    TamilNaduCity(name: 'Tirupathur', district: 'Tirupathur', latitude: 12.4950, longitude: 78.5678, defaultPincode: '635601'),
    TamilNaduCity(name: 'Tiruvallur', district: 'Tiruvallur', latitude: 13.1439, longitude: 79.9089, defaultPincode: '602001'),
    TamilNaduCity(name: 'Tiruvarur', district: 'Tiruvarur', latitude: 10.7727, longitude: 79.6368, defaultPincode: '610001'),
    TamilNaduCity(name: 'Karaikudi', district: 'Sivaganga', latitude: 10.0735, longitude: 78.7732, defaultPincode: '630001'),
    TamilNaduCity(name: 'Sivaganga', district: 'Sivaganga', latitude: 9.8433, longitude: 78.4809, defaultPincode: '630561'),
    TamilNaduCity(name: 'Tambaram', district: 'Chengalpattu', latitude: 12.9249, longitude: 80.1000, defaultPincode: '600045'),
  ];

  static TamilNaduCity? findTamilNaduCity(String query) {
    final raw = query.trim().toLowerCase();
    if (raw.isEmpty) return null;
    const aliases = {
      'trichy': 'tiruchirappalli',
      'tiruchy': 'tiruchirappalli',
      'ooty': 'udhagamandalam',
      'tuticorin': 'thoothukudi',
      'kovai': 'coimbatore',
      'madras': 'chennai',
    };
    var clean = raw;
    aliases.forEach((k, v) {
      if (clean.contains(k)) clean = clean.replaceAll(k, v);
    });
    for (final c in tamilNaduCities) {
      if (c.name.toLowerCase() == clean ||
          c.district.toLowerCase() == clean ||
          clean.contains(c.name.toLowerCase()) ||
          clean.contains(c.district.toLowerCase())) {
        return c;
      }
    }
    return null;
  }

  static TamilNaduCity findNearestTamilNaduCity(double lat, double lon) {
    var best = tamilNaduCities[1];
    var bestDist = double.infinity;
    for (final city in tamilNaduCities) {
      final d = calculateDistanceKm(lat, lon, city.latitude, city.longitude);
      if (d < bestDist) {
        bestDist = d;
        best = city;
      }
    }
    return best;
  }

  static List<String> searchAddressSuggestions(String query) {
    final clean = query.trim().toLowerCase();
    if (clean.length < 2) return [];
    final hubs = <String>[
      'Peelamedu, Avinashi Road, Coimbatore - 641004',
      'RS Puram, DB Road, Coimbatore - 641002',
      'Gandhipuram, Cross Cut Road, Coimbatore - 641012',
      'Saravanampatti, Sathy Road, Coimbatore - 641035',
      'Singanallur, Trichy Road, Coimbatore - 641005',
      'Anna Nagar 2nd Avenue, Chennai - 600040',
      'T. Nagar, Usman Road, Chennai - 600017',
      'Velachery Bypass Road, Chennai - 600042',
      'Anna Nagar, Madurai - 625020',
      'Thillai Nagar, Tiruchirappalli - 620018',
      'Fairlands, Salem - 636016',
      'Perundurai Road, Erode - 638011',
      'Avinashi Road, Tiruppur - 641602',
      'Katpadi, Vellore - 632007',
      ...tamilNaduCities.map((c) => '${c.name}, ${c.district}, Tamil Nadu - ${c.defaultPincode}'),
    ];
    return hubs.toSet().where((e) => e.toLowerCase().contains(clean)).take(8).toList();
  }
}
