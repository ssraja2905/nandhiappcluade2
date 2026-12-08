package com.kenvira.nandhiapp

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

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
        private const val PREFS_NAME = "nandhi_flutter_live_widget"

        fun saveAndRefresh(
            context: Context,
            bookingId: String,
            bookingNumber: String,
            workshopName: String,
            vehicle: String,
            statusLabel: String,
            stepIndex: Int,
            totalSteps: Int,
            technician: String,
            eta: String,
            isActive: Boolean
        ) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
                .putBoolean("active", isActive)
                .putString("bookingId", bookingId)
                .putString("bookingNumber", bookingNumber)
                .putString("workshopName", workshopName)
                .putString("vehicle", vehicle)
                .putString("statusLabel", statusLabel)
                .putInt("stepIndex", stepIndex.coerceIn(0, totalSteps))
                .putInt("totalSteps", totalSteps.coerceAtLeast(1))
                .putString("technician", technician)
                .putString("eta", eta)
                .apply()

            refreshAll(context)
        }

        fun clearAndRefresh(context: Context) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
                .putBoolean("active", false)
                .apply()
            refreshAll(context)
        }

        private fun refreshAll(context: Context) {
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
            val bookingNo = prefs.getString("bookingNumber", "") ?: ""
            val workshop = prefs.getString("workshopName", "") ?: ""
            val vehicle = prefs.getString("vehicle", "") ?: ""
            val status = prefs.getString("statusLabel", "") ?: ""
            val step = prefs.getInt("stepIndex", 0)
            val total = prefs.getInt("totalSteps", 7).coerceAtLeast(1)
            val tech = prefs.getString("technician", "") ?: ""
            val eta = prefs.getString("eta", "Track →") ?: "Track →"

            val views = RemoteViews(context.packageName, R.layout.widget_live_tracking)
            if (active && bookingNo.isNotBlank()) {
                views.setTextViewText(R.id.widget_live_badge, "● LIVE SERVICE")
                views.setTextViewText(R.id.widget_booking_no, "#$bookingNo")
                views.setTextViewText(R.id.widget_status_title, status)
                views.setTextViewText(R.id.widget_workshop_vehicle, "$workshop • $vehicle")
                views.setProgressBar(R.id.widget_progress, total, step, false)
                val techPart = if (tech.isNotBlank()) " • Tech: $tech" else ""
                views.setTextViewText(R.id.widget_step_label, "Step $step/$total$techPart")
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
