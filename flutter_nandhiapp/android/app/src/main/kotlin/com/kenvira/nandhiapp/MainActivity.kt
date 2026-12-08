package com.kenvira.nandhiapp

import android.Manifest
import android.app.Activity
import android.app.Dialog
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.Base64
import android.view.Gravity
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.min

class MainActivity : FlutterActivity() {

    companion object {
        private const val CHANNEL_NATIVE = "com.nandhiapp/native_bridge"
        private const val CHANNEL_LEGACY = "com.nandhiapp/ios_native"
        private const val REQ_DOC_PICK = 4101
        private const val REQ_IMG_PICK = 4102
        private const val REQ_LOCATION_PERM = 4103
        private const val REQ_NOTIF_PERM = 4104

        private const val CH_LATEST_UPDATES = "nandhi_latest_updates"
        private const val CH_BOOKING_STATUS = "nandhi_booking_status"
        private const val CH_WORKSHOP_RECEIVED = "nandhi_workshop_received"
        private const val CH_LIVE_TRACKING = "nandhi_live_tracking"
        private const val LIVE_TRACKING_NOTIF_ID = 884201

        private val ALLOWED_URL_SCHEMES = setOf(
            "https", "tel", "mailto", "geo",
            "whatsapp", "upi", "tez", "phonepe", "paytmmp"
        )
    }

    private var pendingDocResult: MethodChannel.Result? = null
    private var pendingImgResult: MethodChannel.Result? = null
    private var pendingLocationResult: MethodChannel.Result? = null
    private var pendingNotifPermResult: MethodChannel.Result? = null

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)
        ensureNotificationChannels()
        val handler = MethodChannel.MethodCallHandler { call, result ->
            handleMethodCall(call, result)
        }
        MethodChannel(flutterEngine.dartExecutor.binaryMessenger, CHANNEL_NATIVE)
            .setMethodCallHandler(handler)
        MethodChannel(flutterEngine.dartExecutor.binaryMessenger, CHANNEL_LEGACY)
            .setMethodCallHandler(handler)
    }

    private fun handleMethodCall(call: MethodCall, result: MethodChannel.Result) {
        when (call.method) {
            "shareFile" -> handleShareFile(call, result)
            "shareText" -> handleShareText(call, result)
            "openUrl" -> handleOpenUrl(call, result)
            "canOpenUrl" -> handleCanOpenUrl(call, result)
            "pickDocument" -> handlePickDocument(result)
            "pickImageBase64" -> handlePickImageBase64(result)
            "getCurrentLocation" -> handleGetCurrentLocation(result)
            "requestNotificationPermission" -> handleRequestNotificationPermission(result)
            "showPushNotification" -> handleShowPushNotification(call, result)
            "startOrUpdateLiveTracking" -> handleStartOrUpdateLiveTracking(call, result)
            "stopLiveTracking" -> handleStopLiveTracking(result)
            "copyToClipboard" -> handleCopyToClipboard(call, result)
            "getFirebaseConfig" -> handleGetFirebaseConfig(result)
            "verifyPhoneRecaptcha" -> handleVerifyPhoneRecaptcha(call, result)
            else -> result.notImplemented()
        }
    }

    private fun handleGetFirebaseConfig(result: MethodChannel.Result) {
        try {
            result.success(
                mapOf(
                    "projectId" to "kenvira-nandhiapp",
                    "databaseId" to getString(R.string.firestore_database_id),
                    "storageBucket" to "kenvira-nandhiapp.firebasestorage.app",
                    "recaptchaSiteKey" to getString(R.string.recaptcha_site_key),
                    "mapsApiKey" to getString(R.string.maps_api_key)
                )
            )
        } catch (_: Exception) {
            result.success(emptyMap<String, String>())
        }
    }

    // -------------------------------------------------------------------------
    // Push Notifications & Ongoing Live Tracking Widget (Android 13-16 Ready)
    // -------------------------------------------------------------------------

    private fun ensureNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channels = listOf(
                NotificationChannel(
                    CH_BOOKING_STATUS,
                    "Booking Status Updates (Customer)",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Real-time updates when your workshop accepts, starts, completes, or readies your vehicle."
                    enableVibration(true)
                },
                NotificationChannel(
                    CH_WORKSHOP_RECEIVED,
                    "Booking Received Alerts (Workshop)",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Instant alerts when customers book a service or approve estimates."
                    enableVibration(true)
                },
                NotificationChannel(
                    CH_LATEST_UPDATES,
                    "Latest Updates & Announcements",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "NandhiApp platform updates, seasonal offers, and announcements."
                },
                NotificationChannel(
                    CH_LIVE_TRACKING,
                    "Live Service Tracking Widget",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Persistent live progress tracker for active vehicle servicing."
                    setShowBadge(false)
                }
            )
            nm.createNotificationChannels(channels)
        }
    }

    private fun hasNotificationPermission(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun handleRequestNotificationPermission(result: MethodChannel.Result) {
        ensureNotificationChannels()
        if (hasNotificationPermission()) {
            result.success(true)
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pendingNotifPermResult?.success(false)
            pendingNotifPermResult = result
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                REQ_NOTIF_PERM
            )
        } else {
            result.success(true)
        }
    }

    private fun handleShowPushNotification(call: MethodCall, result: MethodChannel.Result) {
        ensureNotificationChannels()
        if (!hasNotificationPermission()) {
            result.success(false)
            return
        }
        val title = call.argument<String>("title") ?: "NandhiApp"
        val body = call.argument<String>("body") ?: ""
        val channelKey = call.argument<String>("channel") ?: "booking_status"
        val channelId = when (channelKey) {
            "latest_updates" -> CH_LATEST_UPDATES
            "workshop_received" -> CH_WORKSHOP_RECEIVED
            "live_tracking" -> CH_LIVE_TRACKING
            else -> CH_BOOKING_STATUS
        }

        val notifId = (System.currentTimeMillis() and 0xFFFFFFF).toInt()
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pi = PendingIntent.getActivity(
            this,
            notifId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notif = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.drawable.ic_stat_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setContentIntent(pi)
            .build()

        try {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.notify(notifId, notif)
            result.success(true)
        } catch (_: SecurityException) {
            result.success(false)
        }
    }

    private fun handleStartOrUpdateLiveTracking(call: MethodCall, result: MethodChannel.Result) {
        ensureNotificationChannels()
        val bookingId = call.argument<String>("bookingId") ?: "active"
        val bookingNumber = call.argument<String>("bookingNumber") ?: ""
        val workshopName = call.argument<String>("workshopName") ?: "NandhiApp Workshop"
        val vehicle = call.argument<String>("vehicle") ?: ""
        val statusLabel = call.argument<String>("statusLabel") ?: "In Progress"
        val stepIndex = (call.argument<Int>("stepIndex") ?: 1).coerceAtLeast(1)
        val totalSteps = (call.argument<Int>("totalSteps") ?: 7).coerceAtLeast(1)
        val technician = call.argument<String>("technician") ?: ""
        val eta = call.argument<String>("eta") ?: "In Progress"
        val isCompleted = call.argument<Boolean>("isCompleted") ?: false

        // Always update Android Home Screen AppWidget
        NandhiLiveTrackingWidgetProvider.saveAndRefresh(
            context = this,
            bookingId = bookingId,
            bookingNumber = bookingNumber,
            workshopName = workshopName,
            vehicle = vehicle,
            statusLabel = statusLabel,
            stepIndex = stepIndex,
            totalSteps = totalSteps,
            technician = technician,
            eta = eta,
            isActive = !isCompleted
        )

        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (isCompleted) {
            nm.cancel(LIVE_TRACKING_NOTIF_ID)
            result.success(true)
            return
        }
        if (!hasNotificationPermission()) {
            result.success(false)
            return
        }

        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pi = PendingIntent.getActivity(
            this,
            LIVE_TRACKING_NOTIF_ID,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val safeStep = stepIndex.coerceIn(1, totalSteps)
        val techSuffix = if (technician.isNotBlank()) " • Tech: $technician" else ""
        val notif = NotificationCompat.Builder(this, CH_LIVE_TRACKING)
            .setSmallIcon(R.drawable.ic_stat_notification)
            .setContentTitle("LIVE • #$bookingNumber $statusLabel")
            .setContentText("$workshopName • $vehicle$techSuffix")
            .setSubText("Step $safeStep/$totalSteps • $eta")
            .setProgress(totalSteps, safeStep, false)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(pi)
            .build()

        try {
            nm.notify(LIVE_TRACKING_NOTIF_ID, notif)
            result.success(true)
        } catch (_: SecurityException) {
            result.success(false)
        }
    }

    private fun handleStopLiveTracking(result: MethodChannel.Result) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(LIVE_TRACKING_NOTIF_ID)
        NandhiLiveTrackingWidgetProvider.clearAndRefresh(this)
        result.success(true)
    }

    // -------------------------------------------------------------------------
    // Secure Clipboard, File Sharing, URL Allowlist & Photo Picker
    // -------------------------------------------------------------------------

    private fun handleCopyToClipboard(call: MethodCall, result: MethodChannel.Result) {
        val text = call.argument<String>("text") ?: ""
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("NandhiApp", text))
        result.success(true)
    }

    private fun handleShareFile(call: MethodCall, result: MethodChannel.Result) {
        val rawFilename = call.argument<String>("filename") ?: "nandhi_export.pdf"
        // Sanitize filename to prevent path traversal attacks
        val safeFilename = File(rawFilename).name.ifBlank { "nandhi_export.pdf" }
        val bytes = call.argument<ByteArray>("bytes")
        val text = call.argument<String>("text") ?: ""
        val preferWhatsApp = call.argument<Boolean>("preferWhatsApp") ?: false
        if (bytes == null) {
            result.error("INVALID_ARGS", "Missing file bytes", null)
            return
        }
        try {
            val dir = File(cacheDir, "shared")
            if (!dir.exists()) dir.mkdirs()
            val outFile = File(dir, safeFilename)
            outFile.writeBytes(bytes)

            val uri = FileProvider.getUriForFile(
                this,
                "$packageName.fileprovider",
                outFile
            )
            val mime = when {
                safeFilename.endsWith(".pdf", true) -> "application/pdf"
                safeFilename.endsWith(".xlsx", true) ->
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                safeFilename.endsWith(".csv", true) -> "text/csv"
                else -> "application/octet-stream"
            }

            fun buildIntent(targetPkg: String?): Intent = Intent(Intent.ACTION_SEND).apply {
                type = mime
                putExtra(Intent.EXTRA_STREAM, uri)
                if (text.isNotEmpty()) putExtra(Intent.EXTRA_TEXT, text)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (!targetPkg.isNullOrBlank()) setPackage(targetPkg)
            }

            if (preferWhatsApp) {
                for (pkg in listOf("com.whatsapp", "com.whatsapp.w4b")) {
                    val waIntent = buildIntent(pkg)
                    if (waIntent.resolveActivity(packageManager) != null) {
                        try {
                            startActivity(waIntent)
                            result.success(true)
                            return
                        } catch (_: Exception) {
                        }
                    }
                }
            }

            val chooser = Intent.createChooser(
                buildIntent(null),
                if (preferWhatsApp) "Send PDF via WhatsApp" else "Share $safeFilename"
            )
            chooser.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            startActivity(chooser)
            result.success(true)
        } catch (e: Exception) {
            result.error("SHARE_ERR", e.localizedMessage, null)
        }
    }

    private fun handleShareText(call: MethodCall, result: MethodChannel.Result) {
        val text = call.argument<String>("text") ?: ""
        val subject = call.argument<String>("subject") ?: "NandhiApp"
        if (text.isEmpty()) {
            result.success(false)
            return
        }
        try {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, subject)
                putExtra(Intent.EXTRA_TEXT, text)
            }
            startActivity(Intent.createChooser(intent, subject))
            result.success(true)
        } catch (_: Exception) {
            result.success(false)
        }
    }

    private fun isAllowedUri(uri: Uri): Boolean {
        val scheme = uri.scheme?.lowercase() ?: return false
        return scheme in ALLOWED_URL_SCHEMES
    }

    private fun handleOpenUrl(call: MethodCall, result: MethodChannel.Result) {
        val urlStr = call.argument<String>("url") ?: ""
        if (urlStr.isEmpty()) {
            result.success(false)
            return
        }
        try {
            val uri = Uri.parse(urlStr)
            if (!isAllowedUri(uri)) {
                result.success(false)
                return
            }
            val action = if (urlStr.startsWith("tel:", true)) {
                Intent.ACTION_DIAL
            } else {
                Intent.ACTION_VIEW
            }
            val intent = Intent(action, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(intent)
            result.success(true)
        } catch (_: Exception) {
            result.success(false)
        }
    }

    private fun handleCanOpenUrl(call: MethodCall, result: MethodChannel.Result) {
        val urlStr = call.argument<String>("url") ?: ""
        if (urlStr.isEmpty()) {
            result.success(false)
            return
        }
        try {
            val uri = Uri.parse(urlStr)
            if (!isAllowedUri(uri)) {
                result.success(false)
                return
            }
            val intent = Intent(Intent.ACTION_VIEW, uri)
            val canOpen = intent.resolveActivity(packageManager) != null
            result.success(canOpen)
        } catch (_: Exception) {
            result.success(false)
        }
    }

    private fun handlePickDocument(result: MethodChannel.Result) {
        pendingDocResult?.success(null)
        pendingDocResult = result
        try {
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "*/*"
                putExtra(
                    Intent.EXTRA_MIME_TYPES,
                    arrayOf(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                        "text/csv",
                        "text/comma-separated-values",
                        "application/csv",
                        "application/octet-stream"
                    )
                )
            }
            startActivityForResult(intent, REQ_DOC_PICK)
        } catch (e: Exception) {
            pendingDocResult = null
            result.error("DOC_PICK_ERR", e.localizedMessage, null)
        }
    }

    private fun handlePickImageBase64(result: MethodChannel.Result) {
        pendingImgResult?.success(null)
        pendingImgResult = result
        try {
            // Play Store compliant zero-permission Android Photo Picker on API 33+
            val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                Intent(MediaStore.ACTION_PICK_IMAGES).apply {
                    type = "image/*"
                }
            } else {
                Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "image/*"
                }
            }
            startActivityForResult(intent, REQ_IMG_PICK)
        } catch (e: Exception) {
            pendingImgResult = null
            result.error("IMG_PICK_ERR", e.localizedMessage, null)
        }
    }

    private fun handleGetCurrentLocation(result: MethodChannel.Result) {
        val hasFine = ContextCompat.checkSelfPermission(
            this, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(
            this, Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasFine && !hasCoarse) {
            pendingLocationResult?.success(mapOf("error" to "PERMISSION_DENIED"))
            pendingLocationResult = result
            ActivityCompat.requestPermissions(
                this,
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                ),
                REQ_LOCATION_PERM
            )
            return
        }
        resolveBestLocation(result)
    }

    @Suppress("MissingPermission")
    private fun resolveBestLocation(result: MethodChannel.Result) {
        try {
            val lm = getSystemService(Context.LOCATION_SERVICE) as LocationManager
            val providers = lm.getProviders(true)
            var best: Location? = null
            for (provider in providers) {
                val loc = lm.getLastKnownLocation(provider) ?: continue
                if (best == null || loc.accuracy < best.accuracy) {
                    best = loc
                }
            }
            if (best != null) {
                result.success(
                    mapOf(
                        "latitude" to best.latitude,
                        "longitude" to best.longitude,
                        "accuracy" to best.accuracy.toDouble()
                    )
                )
                return
            }

            val activeProvider = when {
                lm.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
                lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
                else -> null
            }
            if (activeProvider == null) {
                result.success(mapOf("error" to "GPS_DISABLED"))
                return
            }

            var replied = false
            val handler = Handler(Looper.getMainLooper())
            val listener = object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    if (replied) return
                    replied = true
                    lm.removeUpdates(this)
                    result.success(
                        mapOf(
                            "latitude" to location.latitude,
                            "longitude" to location.longitude,
                            "accuracy" to location.accuracy.toDouble()
                        )
                    )
                }

                @Deprecated("Deprecated in Android Q")
                override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
                override fun onProviderEnabled(provider: String) {}
                override fun onProviderDisabled(provider: String) {}
            }
            lm.requestLocationUpdates(activeProvider, 0L, 0f, listener, Looper.getMainLooper())
            handler.postDelayed({
                if (!replied) {
                    replied = true
                    lm.removeUpdates(listener)
                    result.success(mapOf("error" to "LOCATION_TIMEOUT"))
                }
            }, 6000)
        } catch (e: Exception) {
            result.success(mapOf("error" to (e.localizedMessage ?: "LOCATION_ERROR")))
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_LOCATION_PERM) {
            val cb = pendingLocationResult ?: return
            pendingLocationResult = null
            val granted = grantResults.any { it == PackageManager.PERMISSION_GRANTED }
            if (granted) {
                resolveBestLocation(cb)
            } else {
                cb.success(mapOf("error" to "PERMISSION_DENIED"))
            }
        } else if (requestCode == REQ_NOTIF_PERM) {
            val cb = pendingNotifPermResult ?: return
            pendingNotifPermResult = null
            val granted = grantResults.any { it == PackageManager.PERMISSION_GRANTED }
            cb.success(granted)
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_DOC_PICK) {
            val cb = pendingDocResult
            pendingDocResult = null
            if (resultCode == Activity.RESULT_OK && data?.data != null) {
                try {
                    val bytes = contentResolver.openInputStream(data.data!!)?.use { it.readBytes() }
                    cb?.success(bytes)
                } catch (_: Exception) {
                    cb?.success(null)
                }
            } else {
                cb?.success(null)
            }
        } else if (requestCode == REQ_IMG_PICK) {
            val cb = pendingImgResult
            pendingImgResult = null
            if (resultCode == Activity.RESULT_OK && data?.data != null) {
                try {
                    val raw = contentResolver.openInputStream(data.data!!)?.use { it.readBytes() }
                    if (raw != null) {
                        val bmp = BitmapFactory.decodeByteArray(raw, 0, raw.size)
                        if (bmp != null) {
                            val maxDim = 900.0
                            val scale = min(1.0, min(maxDim / bmp.width, maxDim / bmp.height))
                            val resized = if (scale < 1.0) {
                                Bitmap.createScaledBitmap(
                                    bmp,
                                    (bmp.width * scale).toInt().coerceAtLeast(1),
                                    (bmp.height * scale).toInt().coerceAtLeast(1),
                                    true
                                )
                            } else bmp
                            val out = ByteArrayOutputStream()
                            resized.compress(Bitmap.CompressFormat.JPEG, 72, out)
                            cb?.success(Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP))
                        } else {
                            cb?.success(Base64.encodeToString(raw, Base64.NO_WRAP))
                        }
                    } else {
                        cb?.success(null)
                    }
                } catch (_: Exception) {
                    cb?.success(null)
                }
            } else {
                cb?.success(null)
            }
        }
    }

    private fun handleVerifyPhoneRecaptcha(call: MethodCall, result: MethodChannel.Result) {
        val siteKey = (call.argument<String>("siteKey") ?: "").trim()
        val authDomain = (call.argument<String>("authDomain") ?: "kenvira-nandhiapp.firebaseapp.com").trim()
        if (siteKey.isEmpty()) {
            result.success(null)
            return
        }
        val completed = AtomicBoolean(false)
        fun finishOnce(token: String?) {
            if (completed.compareAndSet(false, true)) {
                Handler(Looper.getMainLooper()).post { result.success(token) }
            }
        }

        runOnUiThread {
            try {
                val dialog = Dialog(this, android.R.style.Theme_Material_Light_NoActionBar)
                val root = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setBackgroundColor(Color.WHITE)
                }
                val topBar = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(32, 24, 24, 24)
                    setBackgroundColor(Color.parseColor("#0F172A"))
                }
                val title = TextView(this).apply {
                    text = "Verify Phone Request"
                    setTextColor(Color.WHITE)
                    textSize = 16f
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                }
                val closeBtn = Button(this).apply {
                    text = "Cancel"
                    setTextColor(Color.WHITE)
                    setBackgroundColor(Color.TRANSPARENT)
                    setOnClickListener {
                        dialog.dismiss()
                        finishOnce(null)
                    }
                }
                topBar.addView(title)
                topBar.addView(closeBtn)

                val webView = WebView(this).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    webChromeClient = WebChromeClient()
                    webViewClient = WebViewClient()
                }
                val bridge = object {
                    @JavascriptInterface
                    fun onToken(token: String) {
                        runOnUiThread { dialog.dismiss() }
                        finishOnce(token)
                    }

                    @JavascriptInterface
                    fun onError(msg: String) {
                        runOnUiThread { dialog.dismiss() }
                        finishOnce(null)
                    }
                }
                webView.addJavascriptInterface(bridge, "NandhiRecaptcha")

                val safeKey = siteKey.replace("'", "")
                val html = """
                    <!DOCTYPE html>
                    <html>
                      <head>
                        <meta name="viewport" content="width=device-width, initial-scale=1.0">
                        <style>
                          body { font-family: sans-serif; display: flex; flex-direction: column; align-items: center; justify-content: center; min-height: 85vh; margin: 0; background: #f8fafc; color: #0f172a; }
                          .card { background: #fff; padding: 24px; border-radius: 16px; box-shadow: 0 4px 18px rgba(15,23,42,0.08); text-align: center; }
                          h3 { margin: 0 0 8px 0; font-size: 18px; }
                          p { margin: 0 0 18px 0; font-size: 13px; color: #475569; }
                        </style>
                        <script>
                          function onRecaptchaLoad() {
                            grecaptcha.render('rc', {
                              'sitekey': '$safeKey',
                              'callback': function(token) { NandhiRecaptcha.onToken(token); },
                              'expired-callback': function() { NandhiRecaptcha.onError('expired'); },
                              'error-callback': function() { NandhiRecaptcha.onError('error'); }
                            });
                          }
                        </script>
                        <script src="https://www.google.com/recaptcha/api.js?onload=onRecaptchaLoad&render=explicit" async defer></script>
                      </head>
                      <body>
                        <div class="card">
                          <h3>Google SMS Security Check</h3>
                          <p>Complete verification to receive your SMS OTP.</p>
                          <div id="rc"></div>
                        </div>
                      </body>
                    </html>
                """.trimIndent()

                root.addView(topBar)
                root.addView(webView)
                dialog.setContentView(root)
                dialog.setOnCancelListener { finishOnce(null) }
                dialog.show()
                webView.loadDataWithBaseURL("https://$authDomain/", html, "text/html", "UTF-8", null)
            } catch (_: Exception) {
                finishOnce(null)
            }
        }
    }
}
