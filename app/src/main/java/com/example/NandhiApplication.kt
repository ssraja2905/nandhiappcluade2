package com.example

import android.app.Application
import android.content.Context
import android.util.Log
import com.example.service.NandhiFirebaseMessagingService

// Initializes push notification channels at process startup.
// App Check is configured in MainActivity.onCreate so launch intent extras can be read first.
class NandhiApplication : Application() {

  override fun onCreate() {
    super.onCreate()
    appContext = applicationContext
    Log.d(TAG, "NandhiApplication onCreate: initializing Push Channels.")
    NandhiFirebaseMessagingService.createNotificationChannels(this)
  }

  companion object {
    private const val TAG = "NandhiApplication"

    @Volatile
    var appContext: Context? = null
      private set
  }
}
