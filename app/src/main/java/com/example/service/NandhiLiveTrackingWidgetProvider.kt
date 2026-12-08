package com.example.service

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R

/**
 * Android Home Screen Live Service Tracking AppWidget for NandhiApp.
 * Displays real-time booking progress, vehicle/workshop info, technician, and ETA.
 */
class NandhiLiveTrackingWidgetProvider : AppWidgetProvider() {

  override fun onUpdate(
    context: Context,
    appWidgetManager: AppWidgetManager,
    appWidgetIds: IntArray
  ) {
    for (appWidgetId in appWidgetIds) {
      updateWidgetView(context, appWidgetManager, appWidgetId)
    }
  }

  companion object {
    private const val PREFS_NAME = "nandhi_live_widget_state"

    fun saveAndRefresh(
      context: Context,
      bookingId: String,
      bookingNumber: String,
      workshopName: String,
      vehicleLabel: String,
      statusLabel: String,
      stepIndex: Int,
      totalSteps: Int = 7,
      technicianName: String? = null,
      etaLabel: String = "Track →",
      isActive: Boolean = true
    ) {
      context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
        .putBoolean("active", isActive)
        .putString("bookingId", bookingId)
        .putString("bookingNumber", bookingNumber)
        .putString("workshopName", workshopName)
        .putString("vehicleLabel", vehicleLabel)
        .putString("statusLabel", statusLabel)
        .putInt("stepIndex", stepIndex.coerceIn(0, totalSteps))
        .putInt("totalSteps", totalSteps)
        .putString("technicianName", technicianName ?: "")
        .putString("etaLabel", etaLabel)
        .apply()

      refreshAll(context)
    }

    fun refreshAll(context: Context) {
      runCatching {
        val manager = AppWidgetManager.getInstance(context)
        val ids = manager.getAppWidgetIds(
          ComponentName(context, NandhiLiveTrackingWidgetProvider::class.java)
        )
        for (id in ids) {
          updateWidgetView(context, manager, id)
        }
      }
    }

    private fun updateWidgetView(
      context: Context,
      appWidgetManager: AppWidgetManager,
      appWidgetId: Int
    ) {
      val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      val active = prefs.getBoolean("active", false)
      val bookingId = prefs.getString("bookingId", "") ?: ""
      val bookingNo = prefs.getString("bookingNumber", "") ?: ""
      val workshop = prefs.getString("workshopName", "") ?: ""
      val vehicle = prefs.getString("vehicleLabel", "") ?: ""
      val status = prefs.getString("statusLabel", "") ?: ""
      val step = prefs.getInt("stepIndex", 0)
      val total = prefs.getInt("totalSteps", 7).coerceAtLeast(1)
      val tech = prefs.getString("technicianName", "") ?: ""
      val eta = prefs.getString("etaLabel", "Track →") ?: "Track →"

      val views = RemoteViews(context.packageName, R.layout.widget_live_tracking)
      if (active && bookingNo.isNotBlank()) {
        views.setTextViewText(R.id.widget_live_badge, "● LIVE SERVICE")
        views.setTextViewText(R.id.widget_booking_no, "#$bookingNo")
        views.setTextViewText(R.id.widget_status_title, status)
        views.setTextViewText(R.id.widget_workshop_vehicle, "$workshop • $vehicle")
        views.setProgressBar(R.id.widget_progress, total, step, false)
        val stepDesc = if (tech.isNotBlank()) "Step $step/$total • Tech: $tech" else "Step $step/$total • Service Active"
        views.setTextViewText(R.id.widget_step_label, stepDesc)
        views.setTextViewText(R.id.widget_eta_label, eta)
      } else {
        views.setTextViewText(R.id.widget_live_badge, "NANDHIAPP")
        views.setTextViewText(R.id.widget_booking_no, "Live Tracker")
        views.setTextViewText(R.id.widget_status_title, "No Active Service Booking")
        views.setTextViewText(R.id.widget_workshop_vehicle, "Tap to book a verified service center")
        views.setProgressBar(R.id.widget_progress, total, 0, false)
        views.setTextViewText(R.id.widget_step_label, "Real-time workshop tracking ready")
        views.setTextViewText(R.id.widget_eta_label, "Open App →")
      }

      val launchIntent = Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        if (bookingId.isNotBlank()) putExtra("open_booking_id", bookingId)
      }
      val pendingIntent = PendingIntent.getActivity(
        context,
        appWidgetId,
        launchIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
      )
      views.setOnClickPendingIntent(R.id.widget_root, pendingIntent)
      appWidgetManager.updateAppWidget(appWidgetId, views)
    }
  }
}
