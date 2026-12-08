package com.example.util

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import com.example.BuildConfig
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability

data class InstalledUpiApp(
  val appName: String,
  val packageName: String,
  val icon: Drawable? = null
)

object UpiAppUtils {
  fun queryInstalledUpiApps(context: Context): List<InstalledUpiApp> {
    return try {
      val pm = context.packageManager
      val intent = Intent(Intent.ACTION_VIEW, Uri.parse("upi://pay"))
      val resolveInfos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        pm.queryIntentActivities(
          intent,
          PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong())
        )
      } else {
        @Suppress("DEPRECATION")
        pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
      }
      resolveInfos
        .distinctBy { it.activityInfo?.packageName }
        .mapNotNull { info ->
          val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
          val label = try {
            info.loadLabel(pm).toString().ifBlank { pkg }
          } catch (_: Exception) {
            pkg
          }
          val icon = try {
            info.loadIcon(pm)
          } catch (_: Exception) {
            null
          }
          InstalledUpiApp(appName = label, packageName = pkg, icon = icon)
        }
    } catch (_: Exception) {
      emptyList()
    }
  }

  fun hasValidMapsApiKey(): Boolean {
    val key = BuildConfig.MAPS_API_KEY
    return key.isNotBlank() &&
      !key.contains("placeholder", ignoreCase = true) &&
      !key.contains("DEFAULT", ignoreCase = true)
  }

  fun isPlayServicesAvailable(context: Context): Boolean {
    return try {
      GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context) == ConnectionResult.SUCCESS
    } catch (_: Exception) {
      false
    }
  }

  fun isGoogleMapsReady(context: Context): Boolean {
    return hasValidMapsApiKey() && isPlayServicesAvailable(context)
  }
}
