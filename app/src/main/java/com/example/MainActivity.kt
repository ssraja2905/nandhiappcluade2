package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import android.nfc.NfcAdapter
import android.nfc.Tag
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.service.NandhiFirebaseMessagingService
import com.example.ui.NandhiMainApp
import com.example.ui.theme.NandhiAppTheme
import com.example.ui.viewmodel.NandhiViewModel
import com.example.util.awaitTask
import com.example.util.configureAppCheck
import com.razorpay.Checkout
import com.razorpay.PaymentData
import com.razorpay.PaymentResultWithDataListener
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.lang.ref.WeakReference
import java.util.Locale

class MainActivity : FragmentActivity(), PaymentResultWithDataListener {

  companion object {
    private var instanceRef: WeakReference<MainActivity>? = null
    fun getInstance(): MainActivity? = instanceRef?.get()
  }

  private var activeViewModel: NandhiViewModel? = null

  private var pendingRazorpayBookingId: String? = null
  private var pendingRazorpayIsNewBooking: Boolean = false
  private var pendingRazorpayAmount: Int = 0
  private var pendingRazorpayModeLabel: String = "Razorpay Online (Cards / NetBanking)"

  // Online Shop Razorpay Checkout State
  private var pendingShopOrderId: String? = null
  private var pendingShopOrderNumber: String = ""
  private var pendingShopOrderAmount: Double = 0.0

  private var pendingUpiBookingId: String? = null
  private var pendingUpiIsNewBooking: Boolean = false
  private var pendingUpiAmount: Double = 0.0
  private var pendingUpiAppLabel: String = "Instant UPI (Google Pay, PhonePe, Paytm)"

  private val requestPermissionLauncher = registerForActivityResult(
    ActivityResultContracts.RequestPermission()
  ) { _ ->
    // Notification permission result handled
  }

  private val upiLauncher = registerForActivityResult(
    ActivityResultContracts.StartActivityForResult()
  ) { result ->
    val data = result.data
    val response = data?.getStringExtra("response")
      ?: data?.dataString
      ?: if (result.resultCode == RESULT_OK) "Status=SUCCESS" else "Status=FAILED"
    handleUpiResponse(response)
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    instanceRef = WeakReference(this)

    configureAppCheck(this, intent)
    enableEdgeToEdge()
    NandhiFirebaseMessagingService.createNotificationChannels(this)

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      if (ContextCompat.checkSelfPermission(
          this,
          Manifest.permission.POST_NOTIFICATIONS
        ) != PackageManager.PERMISSION_GRANTED
      ) {
        requestPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
      }
    }

    setContent {
      val nandhiViewModel: NandhiViewModel = viewModel()
      activeViewModel = nandhiViewModel
      val isDark by nandhiViewModel.isDarkMode.collectAsState()
      NandhiAppTheme(darkTheme = isDark) {
        Surface(modifier = Modifier.fillMaxSize()) {
          NandhiMainApp(viewModel = nandhiViewModel)
        }
      }
    }

    handleNfcIntent(intent)
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    handleNfcIntent(intent)
  }

  private fun handleNfcIntent(intent: Intent?) {
    if (intent == null) return
    val action = intent.action
    if (NfcAdapter.ACTION_NDEF_DISCOVERED == action ||
        NfcAdapter.ACTION_TAG_DISCOVERED == action ||
        NfcAdapter.ACTION_TECH_DISCOVERED == action) {
      val tag: Tag? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        intent.getParcelableExtra(NfcAdapter.EXTRA_TAG, Tag::class.java)
      } else {
        @Suppress("DEPRECATION")
        intent.getParcelableExtra(NfcAdapter.EXTRA_TAG)
      }
      val tagIdBytes = tag?.id ?: intent.getByteArrayExtra(NfcAdapter.EXTRA_ID)
      val tagIdHex = tagIdBytes?.joinToString("") { "%02X".format(it) } ?: "VEHICLE_TAG"
      Log.d("MainActivity", "NFC vehicle tag discovered: $tagIdHex")
      showToast("NFC Vehicle Tag Detected: $tagIdHex")
      activeViewModel?.handleNfcTagScanned(tagIdHex)
    }
  }

  fun authenticateWithBiometrics(
    title: String = "Biometric Verification",
    subtitle: String = "Confirm your fingerprint or face to proceed",
    onSuccess: () -> Unit,
    onError: (String) -> Unit
  ) {
    val biometricManager = BiometricManager.from(this)
    val canAuthenticate = biometricManager.canAuthenticate(
      BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.BIOMETRIC_WEAK
    )

    if (canAuthenticate != BiometricManager.BIOMETRIC_SUCCESS) {
      Log.w("MainActivity", "Biometrics not available or not enrolled ($canAuthenticate)")
      onSuccess() // Gracefully proceed if hardware is unavailable
      return
    }

    val executor = ContextCompat.getMainExecutor(this)
    val prompt = BiometricPrompt(
      this,
      executor,
      object : BiometricPrompt.AuthenticationCallback() {
        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
          super.onAuthenticationSucceeded(result)
          onSuccess()
        }

        override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
          super.onAuthenticationError(errorCode, errString)
          onError(errString.toString())
        }

        override fun onAuthenticationFailed() {
          super.onAuthenticationFailed()
          onError("Biometric authentication failed")
        }
      }
    )

    val promptInfo = BiometricPrompt.PromptInfo.Builder()
      .setTitle(title)
      .setSubtitle(subtitle)
      .setNegativeButtonText("Use PIN / Password")
      .build()

    prompt.authenticate(promptInfo)
  }

  fun startRazorpayCheckout(
    bookingId: String,
    bookingNumber: String,
    amount: Int,
    customerName: String,
    customerPhone: String,
    customerEmail: String,
    isNewBooking: Boolean = false,
    paymentModeLabel: String = "Online Razorpay Payment"
  ) {
    pendingRazorpayBookingId = bookingId
    pendingRazorpayIsNewBooking = isNewBooking
    pendingRazorpayAmount = amount
    pendingRazorpayModeLabel = paymentModeLabel

    val keyId = BuildConfig.RAZORPAY_KEY_ID
    if (keyId.isBlank() || (keyId == "rzp_test_placeholder_key" && !BuildConfig.DEBUG)) {
      showToast("Payment gateway is currently unavailable. Please try again.")
      if (isNewBooking) {
        showToast("Payment was not completed. Booking not placed.")
      }
      return
    }

    lifecycleScope.launch {
      var orderId: String? = null
      try {
        val functions = com.google.firebase.functions.FirebaseFunctions.getInstance()
        val data = hashMapOf(
          "amount" to amount,
          "bookingId" to bookingId,
          "customerName" to customerName,
          "customerPhone" to customerPhone
        )
        val result = functions.getHttpsCallable("createPaymentOrder").call(data).awaitTask()
        val resp = result.data as? Map<*, *>
        orderId = resp?.get("orderId") as? String
      } catch (e: Exception) {
        Log.w("MainActivity", "Cloud function createPaymentOrder error: ${e.message}")
        if (!BuildConfig.DEBUG && !keyId.startsWith("rzp_test")) {
          showToast("Payment gateway is currently unavailable. Please try again.")
          if (isNewBooking) {
            showToast("Payment was not completed. Booking not placed.")
          }
          return@launch
        }
      }

      try {
        val checkout = Checkout()
        checkout.setKeyID(keyId)
        val options = JSONObject()
        options.put("name", "NandhiApp Auto Care")
        options.put("description", "Booking #$bookingNumber")
        options.put("currency", "INR")
        options.put("amount", amount * 100) // in paise

        val retryObj = JSONObject()
        retryObj.put("enabled", true)
        retryObj.put("max_count", 4)
        options.put("retry", retryObj)

        val prefill = JSONObject()
        if (customerPhone.isNotBlank()) prefill.put("contact", customerPhone)
        if (customerEmail.isNotBlank()) prefill.put("email", customerEmail)
        options.put("prefill", prefill)

        if (!orderId.isNullOrBlank()) {
          options.put("order_id", orderId)
        }

        checkout.open(this@MainActivity, options)
      } catch (e: Exception) {
        Log.e("MainActivity", "Razorpay Checkout error: ${e.message}", e)
        showToast("Payment gateway is currently unavailable. Please try again.")
        if (isNewBooking) {
          showToast("Payment was not completed. Booking not placed.")
        }
      }
    }
  }

  fun startShopRazorpayCheckout(
    shopOrderId: String,
    orderNumber: String,
    razorpayOrderId: String,
    amount: Double,
    keyId: String,
    customerName: String,
    customerPhone: String,
    customerEmail: String
  ) {
    pendingRazorpayBookingId = null
    pendingShopOrderId = shopOrderId
    pendingShopOrderNumber = orderNumber
    pendingShopOrderAmount = amount

    val effectiveKey = keyId.ifBlank { BuildConfig.RAZORPAY_KEY_ID }
    if (effectiveKey.isBlank() || (effectiveKey == "rzp_test_placeholder_key" && !BuildConfig.DEBUG)) {
      showToast("Payment gateway is currently unavailable. Please try again.")
      activeViewModel?.handleShopPaymentFailure(shopOrderId, "Payment gateway unavailable.")
      return
    }

    try {
      val checkout = Checkout()
      checkout.setKeyID(effectiveKey)
      val options = JSONObject()
      options.put("name", "NandhiApp Shop")
      options.put("description", "Order #$orderNumber")
      options.put("currency", "INR")
      options.put("amount", kotlin.math.round(amount * 100).toLong())
      if (razorpayOrderId.isNotBlank()) {
        options.put("order_id", razorpayOrderId)
      }

      val retryObj = JSONObject()
      retryObj.put("enabled", true)
      retryObj.put("max_count", 4)
      options.put("retry", retryObj)

      val prefill = JSONObject()
      if (customerPhone.isNotBlank()) prefill.put("contact", customerPhone)
      if (customerEmail.isNotBlank()) prefill.put("email", customerEmail)
      if (customerName.isNotBlank()) prefill.put("name", customerName)
      options.put("prefill", prefill)

      checkout.open(this@MainActivity, options)
    } catch (e: Exception) {
      Log.e("MainActivity", "Shop Razorpay Checkout error: ${e.message}", e)
      pendingShopOrderId = null
      showToast("Unable to launch payment gateway. Please retry.")
      activeViewModel?.handleShopPaymentFailure(shopOrderId, e.localizedMessage ?: "Payment launch failed.")
    }
  }

  override fun onPaymentSuccess(razorpayPaymentID: String?, paymentData: PaymentData?) {
    val paymentId = razorpayPaymentID ?: paymentData?.paymentId ?: "rzp_${System.currentTimeMillis()}"
    val shopOrderId = pendingShopOrderId
    if (!shopOrderId.isNullOrBlank()) {
      pendingShopOrderId = null
      activeViewModel?.handleShopPaymentSuccess(
        shopOrderId = shopOrderId,
        orderNumber = pendingShopOrderNumber,
        amount = pendingShopOrderAmount,
        razorpayOrderId = paymentData?.orderId ?: "",
        razorpayPaymentId = paymentId,
        razorpaySignature = paymentData?.signature ?: ""
      )
      showToast("Payment received! Verifying order...")
      return
    }

    val bookingId = pendingRazorpayBookingId
    val isNew = pendingRazorpayIsNewBooking

    lifecycleScope.launch {
      try {
        val functions = com.google.firebase.functions.FirebaseFunctions.getInstance()
        val verifyData = hashMapOf(
          "orderId" to (paymentData?.orderId ?: ""),
          "paymentId" to paymentId,
          "signature" to (paymentData?.signature ?: ""),
          "bookingId" to (bookingId ?: "")
        )
        functions.getHttpsCallable("verifyRazorpayPayment").call(verifyData).awaitTask()
      } catch (e: Exception) {
        Log.w("MainActivity", "verifyRazorpayPayment callable note: ${e.message}")
      }
    }

    activeViewModel?.handlePaymentSuccess(
      bookingId = bookingId,
      paymentMode = pendingRazorpayModeLabel,
      transactionRef = paymentId,
      isNewBooking = isNew
    )
    showToast("Payment Successful! Ref: $paymentId")
  }

  override fun onPaymentError(errorCode: Int, response: String?, paymentData: PaymentData?) {
    val shopOrderId = pendingShopOrderId
    if (!shopOrderId.isNullOrBlank()) {
      pendingShopOrderId = null
      val msg = "Payment cancelled or failed (Code: $errorCode)"
      showToast(msg)
      activeViewModel?.handleShopPaymentFailure(shopOrderId, msg)
      return
    }

    showToast("Payment cancelled or failed (Code: $errorCode)")
    if (pendingRazorpayIsNewBooking) {
      showToast("Payment was not completed. Booking not placed.")
    }
    activeViewModel?.handlePaymentFailure(isNewBooking = pendingRazorpayIsNewBooking)
  }

  fun launchUpiPayment(
    payeeVpa: String,
    payeeName: String,
    amount: Double,
    note: String,
    txnRef: String,
    bookingId: String,
    isNewBooking: Boolean = false,
    targetPackage: String? = null,
    targetAppLabel: String? = null
  ) {
    pendingUpiBookingId = bookingId
    pendingUpiIsNewBooking = isNewBooking
    pendingUpiAmount = amount
    pendingUpiAppLabel = if (!targetAppLabel.isNullOrBlank()) {
      "UPI ($targetAppLabel)"
    } else {
      "Instant UPI (Google Pay, PhonePe, Paytm)"
    }

    val formattedAmount = String.format(Locale.US, "%.2f", amount)
    val fallbackUpi = com.example.data.repository.NandhiRepository.platformUpiId.value.ifBlank { BuildConfig.PLATFORM_UPI_ID }
    val effectiveVpa = payeeVpa.ifBlank { fallbackUpi }
    val uri = Uri.parse("upi://pay")
      .buildUpon()
      .appendQueryParameter("pa", effectiveVpa)
      .appendQueryParameter("pn", payeeName)
      .appendQueryParameter("am", formattedAmount)
      .appendQueryParameter("cu", "INR")
      .appendQueryParameter("tn", note)
      .appendQueryParameter("tr", txnRef)
      .build()

    val upiIntent = Intent(Intent.ACTION_VIEW, uri).apply {
      if (!targetPackage.isNullOrBlank()) {
        setPackage(targetPackage)
      }
    }
    val chooser = Intent.createChooser(Intent(Intent.ACTION_VIEW, uri), "Select UPI App (GPay/PhonePe/Paytm)")

    try {
      if (!targetPackage.isNullOrBlank() && upiIntent.resolveActivity(packageManager) != null) {
        upiLauncher.launch(upiIntent)
      } else if (upiIntent.resolveActivity(packageManager) != null || chooser.resolveActivity(packageManager) != null) {
        upiLauncher.launch(chooser)
      } else {
        showToast("No UPI app found. Please install PhonePe, GPay or Paytm.")
        if (isNewBooking) {
          showToast("Payment was not completed. Booking not placed.")
        }
      }
    } catch (e: Exception) {
      Log.e("MainActivity", "UPI launch error: ${e.message}", e)
      showToast("No UPI app found. Please install PhonePe, GPay or Paytm.")
      if (isNewBooking) {
        showToast("Payment was not completed. Booking not placed.")
      }
    }
  }

  private fun handleUpiResponse(response: String) {
    val bookingId = pendingUpiBookingId
    val amount = pendingUpiAmount
    val isNew = pendingUpiIsNewBooking

    val lower = response.lowercase()
    val isSuccess = lower.contains("status=success") || lower.contains("status=00") || lower.contains("responsecode=00")
    val isSubmitted = lower.contains("status=submitted")

    if (isSuccess) {
      val formattedAmount = String.format(Locale.US, "%.2f", amount)
      showToast("Payment of Rs $formattedAmount received successfully via UPI!")
      activeViewModel?.handlePaymentSuccess(
        bookingId = bookingId,
        paymentMode = pendingUpiAppLabel,
        transactionRef = "UPI_${System.currentTimeMillis()}",
        isNewBooking = isNew
      )
    } else if (isSubmitted) {
      showToast("pending verification by workshop")
      activeViewModel?.handleUpiSubmitted(
        bookingId = bookingId,
        isNewBooking = isNew
      )
    } else {
      if (isNew) {
        showToast("Payment was not completed. Booking not placed.")
        activeViewModel?.handlePaymentFailure(isNewBooking = true)
      } else {
        showToast("Payment was not completed. Booking remains unpaid.")
        activeViewModel?.handlePaymentFailure(isNewBooking = false)
      }
    }
  }

  fun showToast(message: String) {
    runOnUiThread {
      Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }
  }

  override fun onDestroy() {
    super.onDestroy()
    if (instanceRef?.get() == this) {
      instanceRef = null
    }
  }
}
