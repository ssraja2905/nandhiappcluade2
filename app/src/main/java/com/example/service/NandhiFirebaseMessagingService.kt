package com.example.service

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.repository.NandhiRepository
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class NandhiFirebaseMessagingService : FirebaseMessagingService() {

  override fun onNewToken(token: String) {
    super.onNewToken(token)
    Log.d(TAG, "New FCM token refreshed (${token.take(6)}***)")
    val currentUser = FirebaseAuth.getInstance().currentUser
    if (currentUser != null) {
      saveDeviceTokenToFirestore(currentUser.uid, token)
    }
  }

  override fun onMessageReceived(remoteMessage: RemoteMessage) {
    super.onMessageReceived(remoteMessage)
    Log.d(TAG, "FCM push message received")

    val title = remoteMessage.notification?.title
      ?: remoteMessage.data["title"]
      ?: "NandhiApp Update"
    val body = remoteMessage.notification?.body
      ?: remoteMessage.data["body"]
      ?: "You have a new update regarding your automotive service."
    val type = remoteMessage.data["type"]?.uppercase() ?: ""
    val channelId = remoteMessage.notification?.channelId
      ?: remoteMessage.data["channelId"]
      ?: when (type) {
        "WORKSHOP_BOOKING", "BOOKING_RECEIVED" -> CHANNEL_WORKSHOP_ORDERS
        "PAYMENT", "INVOICE" -> CHANNEL_PAYMENTS
        "LATEST_UPDATE", "BROADCAST", "OFFER" -> CHANNEL_UPDATES
        "LIVE_TRACKING" -> CHANNEL_LIVE_TRACKING
        else -> CHANNEL_BOOKINGS
      }

    if (shouldDeliverForChannel(applicationContext, channelId)) {
      showSystemNotification(applicationContext, title, body, channelId)
    }
  }

  companion object {
    private const val TAG = "NandhiFCM"
    private const val PREFS_NAME = "nandhi_push_prefs"
    private const val KEY_LATEST_UPDATES = "push_latest_updates"
    private const val KEY_CUSTOMER_BOOKINGS = "push_customer_bookings"
    private const val KEY_WORKSHOP_RECEIVED = "push_workshop_received"
    private const val KEY_LIVE_TRACKING = "push_live_tracking"

    const val CHANNEL_BOOKINGS = "bookings_channel"
    const val CHANNEL_WORKSHOP_ORDERS = "workshop_bookings_channel"
    const val CHANNEL_LIVE_TRACKING = "live_tracking_channel"
    const val CHANNEL_PAYMENTS = "payments_channel"
    const val CHANNEL_UPDATES = "offers_channel"
    const val CHANNEL_OFFERS = CHANNEL_UPDATES

    private const val LIVE_TRACKING_NOTIFICATION_ID = 990101

    fun isLatestUpdatesEnabled(context: Context): Boolean =
      context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getBoolean(KEY_LATEST_UPDATES, true)

    fun setLatestUpdatesEnabled(context: Context, enabled: Boolean) {
      context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putBoolean(KEY_LATEST_UPDATES, enabled).apply()
      runCatching {
        if (enabled) FirebaseMessaging.getInstance().subscribeToTopic("nandhi_latest_updates")
        else FirebaseMessaging.getInstance().unsubscribeFromTopic("nandhi_latest_updates")
      }
    }

    fun isCustomerBookingUpdatesEnabled(context: Context): Boolean =
      context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getBoolean(KEY_CUSTOMER_BOOKINGS, true)

    fun setCustomerBookingUpdatesEnabled(context: Context, enabled: Boolean) {
      context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putBoolean(KEY_CUSTOMER_BOOKINGS, enabled).apply()
    }

    fun isWorkshopBookingAlertsEnabled(context: Context): Boolean =
      context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getBoolean(KEY_WORKSHOP_RECEIVED, true)

    fun setWorkshopBookingAlertsEnabled(context: Context, enabled: Boolean) {
      context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putBoolean(KEY_WORKSHOP_RECEIVED, enabled).apply()
    }

    fun isLiveTrackingWidgetEnabled(context: Context): Boolean =
      context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getBoolean(KEY_LIVE_TRACKING, true)

    fun setLiveTrackingWidgetEnabled(context: Context, enabled: Boolean) {
      context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putBoolean(KEY_LIVE_TRACKING, enabled).apply()
      if (!enabled) {
        clearLiveTrackingNotification(context)
      }
    }

    fun hasNotificationPermission(context: Context): Boolean {
      if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
      return ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.POST_NOTIFICATIONS
      ) == PackageManager.PERMISSION_GRANTED
    }

    private fun shouldDeliverForChannel(context: Context, channelId: String): Boolean = when (channelId) {
      CHANNEL_UPDATES -> isLatestUpdatesEnabled(context)
      CHANNEL_WORKSHOP_ORDERS -> isWorkshopBookingAlertsEnabled(context)
      CHANNEL_LIVE_TRACKING -> isLiveTrackingWidgetEnabled(context)
      else -> isCustomerBookingUpdatesEnabled(context)
    }

    // Subscribes the device to role-specific and broadcast FCM topics.
    fun subscribeRoleTopics(context: Context, role: String, workshopId: String? = null) {
      runCatching {
        val fm = FirebaseMessaging.getInstance()
        if (isLatestUpdatesEnabled(context)) {
          fm.subscribeToTopic("nandhi_latest_updates")
        }
        when (role.uppercase()) {
          "CUSTOMER" -> {
            fm.subscribeToTopic("nandhi_role_customer")
            fm.unsubscribeFromTopic("nandhi_role_workshop")
          }
          "WORKSHOP_PARTNER" -> {
            fm.subscribeToTopic("nandhi_role_workshop")
            if (!workshopId.isNullOrBlank()) {
              val safeTopic = workshopId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
              fm.subscribeToTopic("nandhi_ws_$safeTopic")
            }
          }
        }
      }.onFailure { e ->
        Log.w(TAG, "Topic subscription note: ${e.message}")
      }
    }

    // Registers notification channels on Android O+.
    fun createNotificationChannels(context: Context) {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val bookingsChannel = NotificationChannel(
          CHANNEL_BOOKINGS,
          "Booking Status Updates (Customer)",
          NotificationManager.IMPORTANCE_HIGH
        ).apply {
          description = "Live updates when your workshop accepts, starts, completes, or readies your vehicle."
          enableVibration(true)
        }

        val workshopChannel = NotificationChannel(
          CHANNEL_WORKSHOP_ORDERS,
          "New Booking Received (Workshop)",
          NotificationManager.IMPORTANCE_HIGH
        ).apply {
          description = "Instant high-priority alerts when customers submit new service bookings or approve estimates."
          enableVibration(true)
        }

        val liveTrackingChannel = NotificationChannel(
          CHANNEL_LIVE_TRACKING,
          "Live Service Tracking Widget",
          NotificationManager.IMPORTANCE_LOW
        ).apply {
          description = "Ongoing live progress bar for active vehicle servicing."
          setShowBadge(false)
        }

        val paymentsChannel = NotificationChannel(
          CHANNEL_PAYMENTS,
          "Payments & GST Invoices",
          NotificationManager.IMPORTANCE_HIGH
        ).apply {
          description = "Receipts, GST invoices, and payment confirmations."
          enableVibration(true)
        }

        val updatesChannel = NotificationChannel(
          CHANNEL_UPDATES,
          "Latest Updates & Announcements",
          NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
          description = "Latest NandhiApp updates, special offers, and announcements."
        }

        notificationManager.createNotificationChannels(
          listOf(bookingsChannel, workshopChannel, liveTrackingChannel, paymentsChannel, updatesChannel)
        )
      }
    }

    fun notifyCustomerBookingStatus(
      context: Context,
      bookingNumber: String,
      statusLabel: String,
      workshopName: String,
      vehicleLabel: String,
      technicianName: String? = null,
      isReadyForPickup: Boolean = false,
      totalAmount: Int = 0
    ) {
      if (!isCustomerBookingUpdatesEnabled(context)) return
      val title = "Booking #$bookingNumber • $statusLabel"
      val body = if (isReadyForPickup) {
        "$vehicleLabel is ready for pickup at $workshopName! Total bill: ₹$totalAmount."
      } else {
        "$vehicleLabel at $workshopName is now $statusLabel." +
          (technicianName?.takeIf { it.isNotBlank() }?.let { " Technician: $it." } ?: "")
      }
      showSystemNotification(context, title, body, CHANNEL_BOOKINGS)
    }

    fun notifyWorkshopBookingReceived(
      context: Context,
      bookingNumber: String,
      customerName: String,
      vehicleLabel: String,
      serviceSummary: String,
      scheduledDate: String
    ) {
      if (!isWorkshopBookingAlertsEnabled(context)) return
      val title = "New Booking Received • #$bookingNumber"
      val body = "$customerName booked $serviceSummary for $vehicleLabel ($scheduledDate)."
      showSystemNotification(context, title, body, CHANNEL_WORKSHOP_ORDERS)
    }

    fun notifyLatestUpdate(
      context: Context,
      title: String,
      message: String
    ) {
      if (!isLatestUpdatesEnabled(context)) return
      showSystemNotification(context, title, message, CHANNEL_UPDATES)
    }

    fun updateLiveTrackingNotification(
      context: Context,
      bookingId: String,
      bookingNumber: String,
      workshopName: String,
      vehicleLabel: String,
      statusLabel: String,
      stepIndex: Int,
      totalSteps: Int = 7,
      technicianName: String? = null,
      etaLabel: String = "In Progress",
      isCompleted: Boolean = false
    ) {
      // Always refresh Home Screen AppWidget state too
      NandhiLiveTrackingWidgetProvider.saveAndRefresh(
        context = context,
        bookingId = bookingId,
        bookingNumber = bookingNumber,
        workshopName = workshopName,
        vehicleLabel = vehicleLabel,
        statusLabel = statusLabel,
        stepIndex = stepIndex,
        totalSteps = totalSteps,
        technicianName = technicianName,
        etaLabel = etaLabel,
        isActive = !isCompleted
      )

      if (!isLiveTrackingWidgetEnabled(context) || !hasNotificationPermission(context)) return
      createNotificationChannels(context)

      val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
      if (isCompleted) {
        nm.cancel(LIVE_TRACKING_NOTIFICATION_ID)
        return
      }

      val intent = Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        putExtra("open_booking_id", bookingId)
      }
      val pendingIntent = PendingIntent.getActivity(
        context,
        LIVE_TRACKING_NOTIFICATION_ID,
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
      )

      val safeStep = stepIndex.coerceIn(1, totalSteps)
      val techPart = technicianName?.takeIf { it.isNotBlank() }?.let { " • Tech: $it" } ?: ""
      val notification = NotificationCompat.Builder(context, CHANNEL_LIVE_TRACKING)
        .setSmallIcon(R.drawable.ic_stat_notification)
        .setContentTitle("Live Service #$bookingNumber • $statusLabel")
        .setContentText("$workshopName • $vehicleLabel$techPart")
        .setSubText("Step $safeStep/$totalSteps • $etaLabel")
        .setProgress(totalSteps, safeStep, false)
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setSilent(true)
        .setCategory(NotificationCompat.CATEGORY_PROGRESS)
        .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        .setContentIntent(pendingIntent)
        .build()

      try {
        nm.notify(LIVE_TRACKING_NOTIFICATION_ID, notification)
      } catch (se: SecurityException) {
        Log.w(TAG, "Notification permission not granted for live tracking: ${se.message}")
      }
    }

    fun clearLiveTrackingNotification(context: Context) {
      val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
      nm.cancel(LIVE_TRACKING_NOTIFICATION_ID)
    }

    // Saves the device FCM token under users/{uid}/devices/{token}.
    fun saveDeviceTokenToFirestore(uid: String, token: String) {
      CoroutineScope(Dispatchers.IO).launch {
        try {
          val databaseId = NandhiRepository.firestoreDatabaseId?.takeIf { it.isNotBlank() } ?: return@launch
          val db = FirebaseFirestore.getInstance(databaseId)

          val deviceData = mapOf(
            "token" to token,
            "platform" to "ANDROID",
            "model" to "${Build.MANUFACTURER} ${Build.MODEL}",
            "osVersion" to Build.VERSION.RELEASE,
            "updatedAt" to FieldValue.serverTimestamp()
          )

          db.collection("users")
            .document(uid)
            .collection("devices")
            .document(token)
            .set(deviceData)

          Log.d(TAG, "Device push token registered for user")
        } catch (e: Exception) {
          Log.e(TAG, "Failed to save device token: ${e.message}")
        }
      }
    }

    // Removes this device's FCM token on sign-out.
    fun unregisterDeviceToken(uid: String) {
      CoroutineScope(Dispatchers.IO).launch {
        try {
          FirebaseMessaging.getInstance().token.addOnSuccessListener { token ->
            val databaseId = NandhiRepository.firestoreDatabaseId?.takeIf { it.isNotBlank() } ?: return@addOnSuccessListener
            val db = FirebaseFirestore.getInstance(databaseId)

            db.collection("users")
              .document(uid)
              .collection("devices")
              .document(token)
              .delete()

            Log.d(TAG, "Device push token unregistered on sign-out")
          }
        } catch (e: Exception) {
          Log.w(TAG, "Could not unregister device token on sign-out: ${e.message}")
        }
      }
    }

    // Fetches the active FCM token and registers it for the signed-in user.
    fun syncCurrentDeviceToken(uid: String) {
      FirebaseMessaging.getInstance().token.addOnSuccessListener { token ->
        if (!token.isNullOrBlank()) {
          saveDeviceTokenToFirestore(uid, token)
        }
      }.addOnFailureListener { e ->
        Log.w(TAG, "Could not fetch FCM registration token: ${e.message}")
      }
    }

    // Posts a local system notification with an immutable PendingIntent.
    fun showSystemNotification(context: Context, title: String, message: String, channelId: String) {
      if (!hasNotificationPermission(context)) return
      createNotificationChannels(context)

      val intent = Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
      }

      val notifId = (System.currentTimeMillis() and 0xFFFFFFF).toInt()
      val pendingIntent = PendingIntent.getActivity(
        context,
        notifId,
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
      )

      val notificationBuilder = NotificationCompat.Builder(context, channelId)
        .setSmallIcon(R.drawable.ic_stat_notification)
        .setContentTitle(title)
        .setContentText(message)
        .setStyle(NotificationCompat.BigTextStyle().bigText(message))
        .setAutoCancel(true)
        .setContentIntent(pendingIntent)
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)

      val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
      try {
        notificationManager.notify(notifId, notificationBuilder.build())
      } catch (se: SecurityException) {
        Log.w(TAG, "Notification permission denied: ${se.message}")
      }
    }
  }
}
