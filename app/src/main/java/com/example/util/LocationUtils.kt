package com.example.util

import com.example.data.model.Workshop
import kotlin.math.*

object LocationUtils {

  private const val BASE32 = "0123456789bcdefghjkmnpqrstuvwxyz"

  // Haversine distance in kilometers, rounded to one decimal place.
  fun calculateDistanceKm(
    lat1: Double,
    lon1: Double,
    lat2: Double,
    lon2: Double
  ): Double {
    val earthRadiusKm = 6371.0
    val dLat = Math.toRadians(lat2 - lat1)
    val dLon = Math.toRadians(lon2 - lon1)

    val a = sin(dLat / 2).pow(2) +
      cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
      sin(dLon / 2).pow(2)

    val c = 2 * atan2(sqrt(a), sqrt(1 - a))
    val distance = earthRadiusKm * c
    return (round(distance * 10.0) / 10.0).coerceAtLeast(0.1)
  }

  fun encodeGeohash(latitude: Double, longitude: Double, precision: Int = 6): String {
    var latMin = -90.0
    var latMax = 90.0
    var lonMin = -180.0
    var lonMax = 180.0

    val geohash = StringBuilder()
    var isEven = true
    var bit = 0
    var ch = 0

    while (geohash.length < precision) {
      if (isEven) {
        val mid = (lonMin + lonMax) / 2
        if (longitude > mid) {
          ch = ch or (1 shl (4 - bit))
          lonMin = mid
        } else {
          lonMax = mid
        }
      } else {
        val mid = (latMin + latMax) / 2
        if (latitude > mid) {
          ch = ch or (1 shl (4 - bit))
          latMin = mid
        } else {
          latMax = mid
        }
      }

      isEven = !isEven
      if (bit < 4) {
        bit++
      } else {
        geohash.append(BASE32[ch])
        bit = 0
        ch = 0
      }
    }

    return geohash.toString()
  }

  fun updateDistancesForUserLocation(
    userLat: Double,
    userLon: Double,
    workshops: List<Workshop>
  ): List<Workshop> {
    return workshops.map { ws ->
      val dist = calculateDistanceKm(userLat, userLon, ws.latitude, ws.longitude)
      ws.copy(distanceKm = dist)
    }.sortedBy { it.distanceKm }
  }

  data class TamilNaduCity(
    val name: String,
    val district: String,
    val latitude: Double,
    val longitude: Double,
    val defaultPincode: String
  )

  val tamilNaduCities: List<TamilNaduCity> = listOf(
    TamilNaduCity("Chennai", "Chennai", 13.0827, 80.2707, "600001"),
    TamilNaduCity("Coimbatore", "Coimbatore", 11.0168, 76.9558, "641001"),
    TamilNaduCity("Madurai", "Madurai", 9.9252, 78.1198, "625001"),
    TamilNaduCity("Tiruchirappalli", "Tiruchirappalli", 10.7905, 78.7047, "620001"),
    TamilNaduCity("Salem", "Salem", 11.6643, 78.1460, "636001"),
    TamilNaduCity("Tirunelveli", "Tirunelveli", 8.7139, 77.7567, "627001"),
    TamilNaduCity("Tiruppur", "Tiruppur", 11.1085, 77.3411, "641601"),
    TamilNaduCity("Erode", "Erode", 11.3410, 77.7172, "638001"),
    TamilNaduCity("Vellore", "Vellore", 12.9165, 79.1325, "632001"),
    TamilNaduCity("Thoothukudi", "Thoothukudi", 8.7642, 78.1348, "628001"),
    TamilNaduCity("Dindigul", "Dindigul", 10.3624, 77.9695, "624001"),
    TamilNaduCity("Thanjavur", "Thanjavur", 10.7870, 79.1378, "613001"),
    TamilNaduCity("Ranipet", "Ranipet", 12.9275, 79.3330, "632401"),
    TamilNaduCity("Sivakasi", "Virudhunagar", 9.4533, 77.8024, "626123"),
    TamilNaduCity("Virudhunagar", "Virudhunagar", 9.5872, 77.9514, "626001"),
    TamilNaduCity("Karur", "Karur", 10.9601, 78.0766, "639001"),
    TamilNaduCity("Udhagamandalam (Ooty)", "Nilgiris", 11.4102, 76.6950, "643001"),
    TamilNaduCity("Hosur", "Krishnagiri", 12.7409, 77.8253, "635109"),
    TamilNaduCity("Krishnagiri", "Krishnagiri", 12.5186, 78.2137, "635001"),
    TamilNaduCity("Kanchipuram", "Kanchipuram", 12.8342, 79.7036, "631501"),
    TamilNaduCity("Nagercoil", "Kanyakumari", 8.1833, 77.4119, "629001"),
    TamilNaduCity("Cuddalore", "Cuddalore", 11.7480, 79.7714, "607001"),
    TamilNaduCity("Kumbakonam", "Thanjavur", 10.9602, 79.3845, "612001"),
    TamilNaduCity("Pollachi", "Coimbatore", 10.6589, 77.0082, "642001"),
    TamilNaduCity("Mettupalayam", "Coimbatore", 11.2997, 76.9350, "641301"),
    TamilNaduCity("Tiruvannamalai", "Tiruvannamalai", 12.2253, 79.0747, "606601"),
    TamilNaduCity("Pudukkottai", "Pudukkottai", 10.3833, 78.8001, "622001"),
    TamilNaduCity("Nagapattinam", "Nagapattinam", 10.7672, 79.8449, "611001"),
    TamilNaduCity("Namakkal", "Namakkal", 11.2189, 78.1674, "637001"),
    TamilNaduCity("Villupuram", "Villupuram", 11.9401, 79.4861, "605602"),
    TamilNaduCity("Theni", "Theni", 10.0104, 77.4768, "625531"),
    TamilNaduCity("Dharmapuri", "Dharmapuri", 12.1211, 78.1582, "636701"),
    TamilNaduCity("Ariyalur", "Ariyalur", 11.1401, 79.0786, "621704"),
    TamilNaduCity("Chengalpattu", "Chengalpattu", 12.6819, 79.9888, "603001"),
    TamilNaduCity("Kallakurichi", "Kallakurichi", 11.7384, 78.9639, "606202"),
    TamilNaduCity("Mayiladuthurai", "Mayiladuthurai", 11.1018, 79.6522, "609001"),
    TamilNaduCity("Perambalur", "Perambalur", 11.2342, 78.8807, "621212"),
    TamilNaduCity("Ramanathapuram", "Ramanathapuram", 9.3639, 78.8395, "623501"),
    TamilNaduCity("Tenkasi", "Tenkasi", 8.9590, 77.3152, "627811"),
    TamilNaduCity("Tirupathur", "Tirupathur", 12.4950, 78.5678, "635601"),
    TamilNaduCity("Tiruvallur", "Tiruvallur", 13.1439, 79.9089, "602001"),
    TamilNaduCity("Tiruvarur", "Tiruvarur", 10.7727, 79.6368, "610001"),
    TamilNaduCity("Karaikudi", "Sivaganga", 10.0735, 78.7732, "630001"),
    TamilNaduCity("Sivaganga", "Sivaganga", 9.8433, 78.4809, "630561"),
    TamilNaduCity("Tambaram", "Chengalpattu", 12.9249, 80.1000, "600045")
  )

  fun findTamilNaduCity(query: String): TamilNaduCity? {
    val raw = query.trim().lowercase()
    if (raw.isBlank()) return null
    val aliasMap = mapOf(
      "trichy" to "tiruchirappalli",
      "tiruchy" to "tiruchirappalli",
      "ooty" to "udhagamandalam",
      "tuticorin" to "thoothukudi",
      "kovai" to "coimbatore",
      "madras" to "chennai"
    )
    val clean = aliasMap.entries.fold(raw) { acc, (alias, target) ->
      if (acc.contains(alias)) acc.replace(alias, target) else acc
    }
    return tamilNaduCities.find {
      it.name.equals(clean, ignoreCase = true) ||
        it.district.equals(clean, ignoreCase = true) ||
        clean.contains(it.name.lowercase()) ||
        clean.contains(it.district.lowercase())
    }
  }

  fun findNearestTamilNaduCity(latitude: Double, longitude: Double): TamilNaduCity {
    return tamilNaduCities.minByOrNull { city ->
      calculateDistanceKm(latitude, longitude, city.latitude, city.longitude)
    } ?: tamilNaduCities[1]
  }

  fun searchAddressSuggestions(query: String): List<String> {
    val clean = query.trim().lowercase()
    if (clean.length < 2) return emptyList()

    val popularHubs = listOf(
      "Peelamedu, Avinashi Road, Coimbatore - 641004",
      "RS Puram, DB Road, Coimbatore - 641002",
      "Gandhipuram, Cross Cut Road, Coimbatore - 641012",
      "Saravanampatti, Sathy Road, Coimbatore - 641035",
      "Singanallur, Trichy Road, Coimbatore - 641005",
      "Saibaba Colony, Mettupalayam Road, Coimbatore - 641011",
      "Anna Nagar 2nd Avenue, Chennai - 600040",
      "T. Nagar, Usman Road, Chennai - 600017",
      "Velachery Bypass Road, Chennai - 600042",
      "Anna Nagar, Madurai - 625020",
      "Thillai Nagar, Tiruchirappalli - 620018",
      "Fairlands, Salem - 636016",
      "Perundurai Road, Erode - 638011",
      "Avinashi Road, Tiruppur - 641602",
      "Katpadi, Vellore - 632007"
    ) + tamilNaduCities.map { "${it.name}, ${it.district}, Tamil Nadu - ${it.defaultPincode}" }

    return popularHubs.distinct().filter { it.lowercase().contains(clean) }.take(8)
  }

  fun formatDistance(distanceKm: Double): String {
    return if (distanceKm < 1.0) {
      val meters = (distanceKm * 1000.0).roundToInt().coerceAtLeast(50)
      "$meters m away"
    } else {
      val rounded = (round(distanceKm * 10.0) / 10.0)
      "$rounded km away"
    }
  }

  fun formatShortDistance(distanceKm: Double): String {
    return if (distanceKm < 1.0) {
      val meters = (distanceKm * 1000.0).roundToInt().coerceAtLeast(50)
      "$meters m"
    } else {
      val rounded = (round(distanceKm * 10.0) / 10.0)
      "$rounded km"
    }
  }

  fun hasLocationPermission(context: android.content.Context): Boolean {
    return androidx.core.content.ContextCompat.checkSelfPermission(
      context,
      android.Manifest.permission.ACCESS_FINE_LOCATION
    ) == android.content.pm.PackageManager.PERMISSION_GRANTED ||
      androidx.core.content.ContextCompat.checkSelfPermission(
        context,
        android.Manifest.permission.ACCESS_COARSE_LOCATION
      ) == android.content.pm.PackageManager.PERMISSION_GRANTED
  }

  // Uses lastLocation when available and falls back to a fresh single fix.
  @android.annotation.SuppressLint("MissingPermission")
  fun fetchCurrentDeviceLocation(
    context: android.content.Context,
    onUnavailable: () -> Unit = {},
    onResult: (latitude: Double, longitude: Double) -> Unit
  ) {
    if (!hasLocationPermission(context)) {
      onUnavailable()
      return
    }
    try {
      val fusedClient = com.google.android.gms.location.LocationServices.getFusedLocationProviderClient(context)
      fusedClient.lastLocation
        .addOnSuccessListener { loc ->
          if (loc != null) {
            onResult(loc.latitude, loc.longitude)
          } else {
            val cts = com.google.android.gms.tasks.CancellationTokenSource()
            fusedClient.getCurrentLocation(
              com.google.android.gms.location.Priority.PRIORITY_BALANCED_POWER_ACCURACY,
              cts.token
            ).addOnSuccessListener { freshLoc ->
              if (freshLoc != null) {
                onResult(freshLoc.latitude, freshLoc.longitude)
              } else {
                onUnavailable()
              }
            }.addOnFailureListener {
              onUnavailable()
            }
          }
        }
        .addOnFailureListener {
          onUnavailable()
        }
    } catch (e: Exception) {
      android.util.Log.w("LocationUtils", "Failed to fetch GPS coordinates: ${e.message}")
      onUnavailable()
    }
  }
}
