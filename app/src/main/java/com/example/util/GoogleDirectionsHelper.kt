package com.example.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import com.example.BuildConfig
import com.example.data.model.Workshop
import com.google.android.gms.maps.model.LatLng
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

// Route calculation, geocoding, and external navigation via Google Maps APIs.
object GoogleDirectionsHelper {
  private const val TAG = "GoogleDirectionsHelper"

  private val client: OkHttpClient by lazy {
    OkHttpClient.Builder()
      .connectTimeout(10, TimeUnit.SECONDS)
      .readTimeout(12, TimeUnit.SECONDS)
      .build()
  }

  data class DrivingRouteResult(
    val points: List<LatLng>,
    val distanceKm: Double,
    val distanceText: String,
    val durationText: String
  )

  data class GeocodedAddress(
    val city: String,
    val locality: String,
    val pincode: String,
    val formattedAddress: String
  )

  suspend fun fetchDrivingRoute(
    originLat: Double,
    originLon: Double,
    destLat: Double,
    destLon: Double
  ): DrivingRouteResult? = withContext(Dispatchers.IO) {
    val apiKey = BuildConfig.MAPS_API_KEY.trim()
    if (!UpiAppUtils.hasValidMapsApiKey() ||
      originLat == 0.0 || originLon == 0.0 || destLat == 0.0 || destLon == 0.0
    ) {
      return@withContext null
    }

    // Try Routes API v2 first.
    try {
      val payload = JSONObject().apply {
        put("origin", JSONObject().apply {
          put("location", JSONObject().apply {
            put("latLng", JSONObject().apply {
              put("latitude", originLat)
              put("longitude", originLon)
            })
          })
        })
        put("destination", JSONObject().apply {
          put("location", JSONObject().apply {
            put("latLng", JSONObject().apply {
              put("latitude", destLat)
              put("longitude", destLon)
            })
          })
        })
        put("travelMode", "DRIVE")
        put("routingPreference", "TRAFFIC_AWARE")
        put("computeAlternativeRoutes", false)
      }

      val request = Request.Builder()
        .url("https://routes.googleapis.com/directions/v2:computeRoutes")
        .header("X-Goog-Api-Key", apiKey)
        .header("X-Goog-FieldMask", "routes.duration,routes.distanceMeters,routes.polyline.encodedPolyline")
        .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
        .build()

      client.newCall(request).execute().use { resp ->
        val body = resp.body?.string().orEmpty()
        if (resp.isSuccessful && body.isNotBlank()) {
          val routes = JSONObject(body).optJSONArray("routes")
          if (routes != null && routes.length() > 0) {
            val route = routes.getJSONObject(0)
            val meters = route.optInt("distanceMeters", 0)
            val durationStr = route.optString("duration", "0s")
            val encoded = route.optJSONObject("polyline")?.optString("encodedPolyline").orEmpty()
            val pts = decodePolyline(encoded)
            if (pts.isNotEmpty()) {
              return@withContext DrivingRouteResult(
                points = pts,
                distanceKm = meters / 1000.0,
                distanceText = formatMeters(meters),
                durationText = formatDurationSeconds(durationStr)
              )
            }
          }
        }
      }
    } catch (e: Exception) {
      Log.w(TAG, "Routes API v2 warning: ${e.message}")
    }

    // Fall back to legacy Directions API.
    try {
      val url =
        "https://maps.googleapis.com/maps/api/directions/json?origin=$originLat,$originLon&destination=$destLat,$destLon&mode=driving&key=${Uri.encode(apiKey)}"
      val request = Request.Builder().url(url).get().build()
      client.newCall(request).execute().use { resp ->
        val body = resp.body?.string().orEmpty()
        if (resp.isSuccessful && body.isNotBlank()) {
          val json = JSONObject(body)
          val routes = json.optJSONArray("routes")
          if (routes != null && routes.length() > 0) {
            val route = routes.getJSONObject(0)
            val legs = route.optJSONArray("legs")
            val leg = if (legs != null && legs.length() > 0) legs.getJSONObject(0) else null
            val meters = leg?.optJSONObject("distance")?.optInt("value") ?: 0
            val distText = leg?.optJSONObject("distance")?.optString("text").orEmpty().ifBlank { formatMeters(meters) }
            val durText = leg?.optJSONObject("duration")?.optString("text").orEmpty().ifBlank { "Nearby" }
            val encoded = route.optJSONObject("overview_polyline")?.optString("points").orEmpty()
            val pts = decodePolyline(encoded)
            if (pts.isNotEmpty()) {
              return@withContext DrivingRouteResult(
                points = pts,
                distanceKm = meters / 1000.0,
                distanceText = distText,
                durationText = durText
              )
            }
          }
        }
      }
    } catch (e: Exception) {
      Log.w(TAG, "Directions fallback warning: ${e.message}")
    }

    null
  }

  suspend fun reverseGeocodeCoordinates(
    latitude: Double,
    longitude: Double
  ): GeocodedAddress? = withContext(Dispatchers.IO) {
    val apiKey = BuildConfig.MAPS_API_KEY.trim()
    if (!UpiAppUtils.hasValidMapsApiKey() || latitude == 0.0 || longitude == 0.0) {
      return@withContext null
    }
    try {
      val url =
        "https://maps.googleapis.com/maps/api/geocode/json?latlng=$latitude,$longitude&key=${Uri.encode(apiKey)}"
      val request = Request.Builder().url(url).get().build()
      client.newCall(request).execute().use { resp ->
        val body = resp.body?.string().orEmpty()
        if (!resp.isSuccessful || body.isBlank()) return@withContext null
        val results = JSONObject(body).optJSONArray("results") ?: return@withContext null
        if (results.length() == 0) return@withContext null
        val first = results.getJSONObject(0)
        val formatted = first.optString("formatted_address", "")
        val comps = first.optJSONArray("address_components") ?: JSONArray()
        var city = ""
        var locality = ""
        var pincode = ""
        for (i in 0 until comps.length()) {
          val comp = comps.getJSONObject(i)
          val types = comp.optJSONArray("types") ?: continue
          val name = comp.optString("long_name", "")
          for (t in 0 until types.length()) {
            when (types.optString(t)) {
              "locality" -> if (city.isBlank()) city = name
              "administrative_area_level_2", "administrative_area_level_3" -> if (city.isBlank()) city = name
              "sublocality_level_1", "sublocality", "neighborhood" -> if (locality.isBlank()) locality = name
              "postal_code" -> if (pincode.isBlank()) pincode = name
            }
          }
        }
        return@withContext GeocodedAddress(
          city = city,
          locality = locality,
          pincode = pincode,
          formattedAddress = formatted
        )
      }
    } catch (e: Exception) {
      Log.w(TAG, "Geocoding warning: ${e.message}")
      null
    }
  }

  fun openGoogleMapsDirections(
    context: Context,
    originLat: Double?,
    originLon: Double?,
    workshop: Workshop
  ) {
    openGoogleMapsDirections(
      context = context,
      originLat = originLat,
      originLon = originLon,
      destLat = workshop.latitude,
      destLon = workshop.longitude,
      addressQuery = "${workshop.name} ${workshop.address} ${workshop.locality} ${workshop.city}"
    )
  }

  fun openGoogleMapsDirections(
    context: Context,
    originLat: Double?,
    originLon: Double?,
    destLat: Double,
    destLon: Double,
    addressQuery: String
  ) {
    val hasOrigin = originLat != null && originLon != null && originLat != 0.0 && originLon != 0.0
    val hasDest = destLat != 0.0 && destLon != 0.0
    val dirUrl = if (hasDest) {
      buildString {
        append("https://www.google.com/maps/dir/?api=1")
        if (hasOrigin) append("&origin=$originLat,$originLon")
        append("&destination=$destLat,$destLon&travelmode=driving")
      }
    } else {
      buildString {
        append("https://www.google.com/maps/dir/?api=1")
        if (hasOrigin) append("&origin=$originLat,$originLon")
        append("&destination=${Uri.encode(addressQuery)}&travelmode=driving")
      }
    }

    val mapsAppIntent = Intent(Intent.ACTION_VIEW, Uri.parse(dirUrl)).apply {
      setPackage("com.google.android.apps.maps")
    }
    try {
      context.startActivity(mapsAppIntent)
    } catch (_: Exception) {
      try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(dirUrl)))
      } catch (_: Exception) {
        val fallbackUri = if (hasDest) {
          Uri.parse("geo:$destLat,$destLon?q=$destLat,$destLon(${Uri.encode(addressQuery)})")
        } else {
          Uri.parse("geo:0,0?q=${Uri.encode(addressQuery)}")
        }
        context.startActivity(Intent(Intent.ACTION_VIEW, fallbackUri))
      }
    }
  }

  fun decodePolyline(encoded: String): List<LatLng> {
    if (encoded.isBlank()) return emptyList()
    val poly = ArrayList<LatLng>()
    var index = 0
    val len = encoded.length
    var lat = 0
    var lng = 0
    while (index < len) {
      var b: Int
      var shift = 0
      var result = 0
      do {
        b = encoded[index++].code - 63
        result = result or ((b and 0x1f) shl shift)
        shift += 5
      } while (b >= 0x20 && index < len)
      val dlat = if ((result and 1) != 0) (result shr 1).inv() else (result shr 1)
      lat += dlat

      if (index >= len) break
      shift = 0
      result = 0
      do {
        b = encoded[index++].code - 63
        result = result or ((b and 0x1f) shl shift)
        shift += 5
      } while (b >= 0x20 && index < len)
      val dlng = if ((result and 1) != 0) (result shr 1).inv() else (result shr 1)
      lng += dlng

      poly.add(LatLng(lat / 1E5, lng / 1E5))
    }
    return poly
  }

  private fun formatMeters(meters: Int): String {
    if (meters <= 0) return "Nearby"
    return if (meters < 1000) {
      "$meters m"
    } else {
      val km = (meters / 100.0).roundToInt() / 10.0
      "$km km"
    }
  }

  private fun formatDurationSeconds(raw: String): String {
    val secs = raw.removeSuffix("s").toDoubleOrNull()?.roundToInt() ?: return ""
    if (secs <= 0) return ""
    val mins = (secs / 60.0).roundToInt().coerceAtLeast(1)
    if (mins < 60) return "$mins min"
    val hrs = mins / 60
    val rem = mins % 60
    return if (rem == 0) "${hrs}h" else "${hrs}h ${rem}m"
  }
}
