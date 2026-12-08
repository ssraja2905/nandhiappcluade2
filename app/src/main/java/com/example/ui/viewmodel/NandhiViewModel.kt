package com.example.ui.viewmodel

import android.app.Activity
import android.app.Application
import android.content.Context
import android.util.Log
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.data.local.NandhiDatabase
import com.example.data.local.UserEntity
import com.example.data.model.*
import com.example.data.repository.NandhiRepository
import com.example.util.ValidationUtils
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseException
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed class Screen {
  object StartupSplash : Screen()
  object AuthLogin : Screen()
  object CustomerHome : Screen()
  object WorkshopExplore : Screen()
  object WorkshopDetail : Screen()
  object BookingFlow : Screen()
  object BookingDetail : Screen()
  object BookingsList : Screen()
  object Garage : Screen()
  object MaintenanceReminders : Screen()
  object OffersRewards : Screen()
  object CustomerProfile : Screen()
  object AiDiagnostics : Screen()

  // Customer Online Shop Screens
  object ShopHome : Screen()
  data class ShopCatalog(val initialCategoryId: String? = null, val initialQuery: String = "") : Screen()
  data class ShopProductDetail(val productId: String) : Screen()
  object ShopCart : Screen()
  data class ShopCheckout(val buyNowItem: CartItem? = null) : Screen()
  object ShopOrders : Screen()
  data class ShopOrderDetail(val orderId: String) : Screen()
  data class ShopPaymentSuccess(val shopOrderId: String, val orderNumber: String, val amount: Double) : Screen()
  data class ShopPaymentFailure(val shopOrderId: String, val errorMessage: String) : Screen()

  // Workshop Partner Screens
  object PartnerDashboard : Screen()
  object PartnerProfile : Screen()
  object PartnerServices : Screen()
  object PartnerOffers : Screen()
  object PartnerBookings : Screen()
  object PartnerSettlement : Screen()
  object PartnerBusinessSuite : Screen()
  object PartnerAvailability : Screen()
  object PartnerShop : Screen()

  // Admin Screens
  object AdminDashboard : Screen()
  object AdminApprovals : Screen()

  // iOS Cupertino Experience Preview
  object IosPreview : Screen()
}

class NandhiViewModel(application: Application) : AndroidViewModel(application) {

  private val database = NandhiDatabase.getDatabase(application)
  private val userDao = database.userDao()
  private val prefs = application.getSharedPreferences("nandhi_app_prefs", Context.MODE_PRIVATE)

  // Theme State (Bright / Dark Mode) with persistent storage
  private val _isDarkMode = MutableStateFlow(prefs.getBoolean("is_dark_mode", true))
  val isDarkMode: StateFlow<Boolean> = _isDarkMode.asStateFlow()

  fun toggleTheme() {
    val newMode = !_isDarkMode.value
    _isDarkMode.value = newMode
    prefs.edit().putBoolean("is_dark_mode", newMode).apply()
    authSession.value.currentUser?.let { user ->
      viewModelScope.launch(Dispatchers.IO) {
        userDao.updateThemePreference(user.id, newMode)
        NandhiRepository.syncUserPreferencesToCloud(isDarkMode = newMode)
      }
    }
  }

  // Biometric App Lock State with persistent storage
  private val _isBiometricEnabled = MutableStateFlow(prefs.getBoolean("biometric_lock_enabled", false))
  val isBiometricEnabled: StateFlow<Boolean> = _isBiometricEnabled.asStateFlow()

  fun setBiometricEnabled(enabled: Boolean) {
    _isBiometricEnabled.value = enabled
    prefs.edit().putBoolean("biometric_lock_enabled", enabled).apply()
    viewModelScope.launch(Dispatchers.IO) {
      NandhiRepository.syncUserPreferencesToCloud(isBiometricEnabled = enabled)
    }
  }

  fun handleNfcTagScanned(tagId: String) {
    viewModelScope.launch {
      Log.d("NandhiViewModel", "Scanned NFC vehicle tag: $tagId")
      // Check if tagId matches registered vehicle regNumber
      val matchingVehicle = vehicles.value.find { it.regNumber.replace(" ", "").equals(tagId.replace(" ", ""), ignoreCase = true) }
      if (matchingVehicle != null) {
        selectVehicle(matchingVehicle.id)
      }
    }
  }

  init {
    NandhiRepository.initializeFirestore(application)
  }

  // Auth & Session
  val authSession = NandhiRepository.authSession
  val currentRole = NandhiRepository.currentRole
  val currentLocation = NandhiRepository.currentLocation
  val userLatitude = NandhiRepository.userLatitude
  val userLongitude = NandhiRepository.userLongitude
  val isUsingGpsLocation = NandhiRepository.isUsingGpsLocation
  val cloudSyncStatus = NandhiRepository.cloudSyncStatus
  val lastCloudError = NandhiRepository.lastCloudError

  private val _authLoading = MutableStateFlow(false)
  val authLoading: StateFlow<Boolean> = _authLoading.asStateFlow()

  private val _authError = MutableStateFlow<String?>(null)
  val authError: StateFlow<String?> = _authError.asStateFlow()

  fun clearAuthError() {
    _authError.value = null
  }

  // Phone OTP Auth States
  private val _phoneAuthCodeSent = MutableStateFlow(false)
  val phoneAuthCodeSent: StateFlow<Boolean> = _phoneAuthCodeSent.asStateFlow()

  private val _phoneVerificationId = MutableStateFlow<String?>(null)
  val phoneVerificationId: StateFlow<String?> = _phoneVerificationId.asStateFlow()

  private val _phoneResendToken = MutableStateFlow<PhoneAuthProvider.ForceResendingToken?>(null)

  private val _phoneAuthStatusMessage = MutableStateFlow<String?>(null)
  val phoneAuthStatusMessage: StateFlow<String?> = _phoneAuthStatusMessage.asStateFlow()

  private val _phoneCountdownSeconds = MutableStateFlow(0)
  val phoneCountdownSeconds: StateFlow<Int> = _phoneCountdownSeconds.asStateFlow()

  private var countdownJob: kotlinx.coroutines.Job? = null

  // Strict 1-to-1 Email & Phone Identity Binding
  private val _pendingGoogleUser = MutableStateFlow<User?>(null)
  val pendingGoogleUser: StateFlow<User?> = _pendingGoogleUser.asStateFlow()

  private val _requirePhoneOtpBinding = MutableStateFlow(false)
  val requirePhoneOtpBinding: StateFlow<Boolean> = _requirePhoneOtpBinding.asStateFlow()

  private val _pendingPhoneForGoogleLinking = MutableStateFlow<String?>(null)
  val pendingPhoneForGoogleLinking: StateFlow<String?> = _pendingPhoneForGoogleLinking.asStateFlow()

  private val _requireGoogleLinking = MutableStateFlow(false)
  val requireGoogleLinking: StateFlow<Boolean> = _requireGoogleLinking.asStateFlow()

  fun cancelBindingFlow() {
    _pendingGoogleUser.value = null
    _requirePhoneOtpBinding.value = false
    _pendingPhoneForGoogleLinking.value = null
    _requireGoogleLinking.value = false
    resetPhoneAuth()
  }

  // Customer Data Flows
  val vehicles = NandhiRepository.vehicles
  val selectedVehicleId = NandhiRepository.selectedVehicleId
  val categories = NandhiRepository.categories
  val workshops = NandhiRepository.workshops
  val bookings = NandhiRepository.bookings
  val reminders = NandhiRepository.reminders
  val reviews = NandhiRepository.reviews
  val coupons = NandhiRepository.coupons
  val scratchCards = NandhiRepository.scratchCards
  val wallet = NandhiRepository.wallet

  // Approval & Notification Flows
  val approvalRequests = NandhiRepository.approvalRequests
  val workshopRegistrations = NandhiRepository.workshopRegistrations
  val notifications = NandhiRepository.notifications

  private val _pendingWorkshopRegistration = MutableStateFlow<WorkshopRegistrationRequest?>(null)
  val pendingWorkshopRegistration: StateFlow<WorkshopRegistrationRequest?> = _pendingWorkshopRegistration.asStateFlow()

  fun clearPendingWorkshopRegistration() {
    _pendingWorkshopRegistration.value = null
  }

  private val _adminVerificationMessage = MutableStateFlow<String?>(null)
  val adminVerificationMessage: StateFlow<String?> = _adminVerificationMessage.asStateFlow()

  fun clearAdminVerificationMessage() {
    _adminVerificationMessage.value = null
  }
  val platformStats = NandhiRepository.platformStats
  val partnerWorkshopId = NandhiRepository.partnerWorkshopId

  // Workshop Business Operations (CRM • ERP • HRMS) Flows
  val workshopCustomers = NandhiRepository.workshopCustomers
  val serviceReminderLeads = NandhiRepository.serviceReminderLeads
  val customerInquiries = NandhiRepository.customerInquiries
  val customerFeedbacks = NandhiRepository.customerFeedbacks

  val inventoryItems = NandhiRepository.inventoryItems
  val workshopBays = NandhiRepository.workshopBays
  val jobCards = NandhiRepository.jobCards
  val workshopExpenses = NandhiRepository.workshopExpenses

  val workshopEmployees = NandhiRepository.workshopEmployees
  val dailyAttendance = NandhiRepository.dailyAttendance
  val leaveApplications = NandhiRepository.leaveApplications

  // Garage management flows
  val estimates = NandhiRepository.estimates
  val payments = NandhiRepository.payments
  val stockMovements = NandhiRepository.stockMovements
  val suppliers = NandhiRepository.suppliers
  val purchaseOrders = NandhiRepository.purchaseOrders
  val goodsReceipts = NandhiRepository.goodsReceipts
  val supplierPayments = NandhiRepository.supplierPayments
  val auditEvents = NandhiRepository.auditEvents
  val odometerReadings = NandhiRepository.odometerReadings

  // Broadcast & Audit Log Flows (Admin Oversight)
  val broadcastNotifications = NandhiRepository.broadcastNotifications
  val dismissedBroadcastIds = NandhiRepository.dismissedBroadcastIds
  val shownBroadcastPopupIds = NandhiRepository.shownBroadcastPopupIds
  val settlementWithdrawals = NandhiRepository.settlementWithdrawals
  val auditLogs = NandhiRepository.auditLogs
  val activeStaffRole = NandhiRepository.activeStaffRole
  val activeEmployeeId = NandhiRepository.activeEmployeeId
  val verifiedJobCardBookingIds = NandhiRepository.verifiedJobCardBookingIds
  val recentCancellation = NandhiRepository.recentCancellation

  private val _pendingOpenJobCardForBookingId = MutableStateFlow<String?>(null)
  val pendingOpenJobCardForBookingId: StateFlow<String?> = _pendingOpenJobCardForBookingId.asStateFlow()

  private val _splashReturnScreen = MutableStateFlow<Screen?>(null)

  fun markBroadcastPopupShown(broadcastKey: String) =
    NandhiRepository.markBroadcastPopupShown(broadcastKey)

  fun dismissBroadcast(broadcastKey: String) =
    NandhiRepository.dismissBroadcast(broadcastKey)

  val selectedVehicle: StateFlow<Vehicle?> = combine(vehicles, selectedVehicleId) { list, id ->
    list.find { it.id == id } ?: list.firstOrNull()
  }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

  val activeBooking: StateFlow<Booking?> = bookings.map { list ->
    list.firstOrNull { it.status != BookingStatus.DELIVERED && it.status != BookingStatus.CANCELLED }
  }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

  val partnerWorkshop: StateFlow<Workshop?> = combine(workshops, partnerWorkshopId, authSession) { list, id, session ->
    val user = session.currentUser
    val exactById = list.find { it.id == id }
    if (user != null && user.role == UserRole.WORKSHOP_PARTNER) {
      val matchesOwner = exactById != null && (
        exactById.ownerUserId == user.id ||
          user.workshopId == exactById.id ||
          (user.email.isNotBlank() && exactById.email.equals(user.email, ignoreCase = true))
        )
      if (matchesOwner) {
        exactById
      } else {
        list.find { it.ownerUserId == user.id }
          ?: list.find { user.workshopId != null && it.id == user.workshopId }
          ?: list.find { user.email.isNotBlank() && it.email.equals(user.email, ignoreCase = true) }
          ?: exactById
          ?: list.firstOrNull()
      }
    } else {
      exactById ?: list.firstOrNull()
    }
  }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

  val shopCartCount: StateFlow<Int> = com.example.data.repository.ShopRepository.userCart
    .map { it.totalQuantity }
    .stateIn(viewModelScope, SharingStarted.Eagerly, 0)

  // Navigation State & Backstack (Starts with StartupSplash animation)
  private val _currentScreen = MutableStateFlow<Screen>(Screen.StartupSplash)
  val currentScreen: StateFlow<Screen> = _currentScreen.asStateFlow()

  private val screenBackStack = mutableListOf<Screen>(Screen.StartupSplash)

  fun replayStartupSplash() {
    val current = _currentScreen.value
    if (current !is Screen.StartupSplash) {
      _splashReturnScreen.value = when (currentRole.value) {
        UserRole.CUSTOMER -> Screen.CustomerHome
        UserRole.WORKSHOP_PARTNER -> Screen.PartnerDashboard
        UserRole.ADMIN -> Screen.AdminDashboard
      }
      _currentScreen.value = Screen.StartupSplash
    }
  }

  fun onStartupComplete() {
    if (_currentScreen.value is Screen.StartupSplash) {
      val replayReturn = _splashReturnScreen.value
      if (replayReturn != null) {
        _splashReturnScreen.value = null
        screenBackStack.clear()
        screenBackStack.add(replayReturn)
        _currentScreen.value = replayReturn
        return
      }
      val target = if (authSession.value.isAuthenticated && authSession.value.currentUser != null) {
        when (currentRole.value) {
          UserRole.CUSTOMER -> Screen.CustomerHome
          UserRole.WORKSHOP_PARTNER -> Screen.PartnerDashboard
          UserRole.ADMIN -> Screen.AdminDashboard
        }
      } else {
        Screen.AuthLogin
      }

      if (isBiometricEnabled.value && authSession.value.isAuthenticated) {
        val mainAct = com.example.MainActivity.getInstance()
        if (mainAct != null) {
          mainAct.authenticateWithBiometrics(
            title = "Unlock NandhiApp",
            subtitle = "Verify your fingerprint or face to proceed",
            onSuccess = {
              screenBackStack.clear()
              screenBackStack.add(target)
              _currentScreen.value = target
            },
            onError = { _ ->
              screenBackStack.clear()
              screenBackStack.add(Screen.AuthLogin)
              _currentScreen.value = Screen.AuthLogin
            }
          )
          return
        }
      }

      screenBackStack.clear()
      screenBackStack.add(target)
      _currentScreen.value = target
    }
  }

  // Explore / Filter States
  private val _searchQuery = MutableStateFlow("")
  val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

  private val _selectedCategoryId = MutableStateFlow<String?>(null)
  val selectedCategoryId: StateFlow<String?> = _selectedCategoryId.asStateFlow()

  private val _sortBy = MutableStateFlow("DISTANCE") // DISTANCE, RATING, PRICE_LOW
  val sortBy: StateFlow<String> = _sortBy.asStateFlow()

  private val _openNowOnly = MutableStateFlow(false)
  val openNowOnly: StateFlow<Boolean> = _openNowOnly.asStateFlow()

  private val _isMapView = MutableStateFlow(false)
  val isMapView: StateFlow<Boolean> = _isMapView.asStateFlow()

  // Selected Entities for Details
  private val _selectedWorkshop = MutableStateFlow<Workshop?>(null)
  val selectedWorkshop: StateFlow<Workshop?> = _selectedWorkshop.asStateFlow()

  private val _selectedBooking = MutableStateFlow<Booking?>(null)
  val selectedBooking: StateFlow<Booking?> = _selectedBooking.asStateFlow()

  // Draft Booking State
  private val _draftServices = MutableStateFlow<Set<WorkshopService>>(emptySet())
  val draftServices: StateFlow<Set<WorkshopService>> = _draftServices.asStateFlow()

  private val _draftDate = MutableStateFlow("Tomorrow, 10:00 AM")
  val draftDate: StateFlow<String> = _draftDate.asStateFlow()

  private val _draftTimeSlot = MutableStateFlow("10:00 AM - 11:30 AM")
  val draftTimeSlot: StateFlow<String> = _draftTimeSlot.asStateFlow()

  private val _draftIsPickup = MutableStateFlow(false)
  val draftIsPickup: StateFlow<Boolean> = _draftIsPickup.asStateFlow()

  private val _draftPickupAddress = MutableStateFlow("Plot 12, Lakshmi Mills Layout, Coimbatore")
  val draftPickupAddress: StateFlow<String> = _draftPickupAddress.asStateFlow()

  private val _draftNotes = MutableStateFlow("")
  val draftNotes: StateFlow<String> = _draftNotes.asStateFlow()

  private val _draftAppliedCoupon = MutableStateFlow<OfferCoupon?>(null)
  val draftAppliedCoupon: StateFlow<OfferCoupon?> = _draftAppliedCoupon.asStateFlow()

  private val _draftPaymentMethod = MutableStateFlow("Pay at Workshop")
  val draftPaymentMethod: StateFlow<String> = _draftPaymentMethod.asStateFlow()

  // Dialog States
  private val _showEmergencyDialog = MutableStateFlow(false)
  val showEmergencyDialog: StateFlow<Boolean> = _showEmergencyDialog.asStateFlow()

  private val _showLocationDialog = MutableStateFlow(false)
  val showLocationDialog: StateFlow<Boolean> = _showLocationDialog.asStateFlow()

  private val _showAddVehicleDialog = MutableStateFlow(false)
  val showAddVehicleDialog: StateFlow<Boolean> = _showAddVehicleDialog.asStateFlow()

  private val _reviewingBooking = MutableStateFlow<Booking?>(null)
  val reviewingBooking: StateFlow<Booking?> = _reviewingBooking.asStateFlow()

  private val _viewingInvoice = MutableStateFlow<Invoice?>(null)
  val viewingInvoice: StateFlow<Invoice?> = _viewingInvoice.asStateFlow()

  private val _showAddReminderDialog = MutableStateFlow(false)
  val showAddReminderDialog: StateFlow<Boolean> = _showAddReminderDialog.asStateFlow()

  // Customer visibility filtering

  /**
   * Filtered workshops for Customers:
   * Only APPROVED workshops, with only APPROVED services and APPROVED offers.
   */
  private fun sanitizeWorkshopForCustomer(ws: Workshop): Workshop {
    val approvedOffers = ws.offers.filter { it.status == ApprovalStatus.APPROVED && it.isActive }
    val approvedServices = ws.services.filter { it.approvalStatus == ApprovalStatus.APPROVED && it.isAvailable }
    val matchedAndPromoted = mutableListOf<WorkshopService>()
    val remainingServices = approvedServices.toMutableList()

    approvedOffers.forEach { offer ->
      val targetName = offer.applicableServiceName.trim()
      val idx = remainingServices.indexOfFirst { s ->
        targetName.isNotBlank() && (
          s.name.equals(targetName, ignoreCase = true) ||
            s.name.contains(targetName, ignoreCase = true) ||
            targetName.contains(s.name, ignoreCase = true)
          )
      }
      if (idx >= 0) {
        val existing = remainingServices.removeAt(idx)
        matchedAndPromoted.add(
          existing.copy(
            standardPrice = if (offer.originalPrice > 0) offer.originalPrice else existing.standardPrice,
            offerPrice = offer.offerPrice
          )
        )
      } else {
        matchedAndPromoted.add(
          WorkshopService(
            id = "svc_off_${offer.id}",
            categoryId = ws.categories.firstOrNull() ?: "Periodic Service",
            name = offer.applicableServiceName.ifBlank { offer.title },
            description = offer.description.ifBlank { offer.title },
            durationMinutes = 60,
            standardPrice = offer.originalPrice.coerceAtLeast(offer.offerPrice),
            offerPrice = offer.offerPrice,
            isAvailable = true,
            approvalStatus = ApprovalStatus.APPROVED
          )
        )
      }
    }

    val discountedOthers = remainingServices.filter { it.offerPrice != null && it.offerPrice < it.standardPrice }
    val regularOthers = remainingServices.filterNot { it.offerPrice != null && it.offerPrice < it.standardPrice }
    val orderedServices = (matchedAndPromoted + discountedOthers + regularOthers).distinctBy { it.id }

    val resolvedOfferText = ws.activeOfferText?.takeIf { it.isNotBlank() } ?: approvedOffers.firstOrNull()?.let {
      "${it.title} • ${it.discountPercent}% OFF (₹${it.offerPrice})"
    }

    return ws.copy(
      services = orderedServices,
      offers = approvedOffers,
      activeOfferText = resolvedOfferText
    )
  }

  val customerVisibleWorkshops: StateFlow<List<Workshop>> = combine(
    combine(workshops, currentLocation) { list, location -> list to location },
    searchQuery,
    selectedCategoryId,
    sortBy,
    openNowOnly
  ) { (list, location), query, catId, sort, openOnly ->
    var approvedList = list
      .filter { it.approvalStatus == ApprovalStatus.APPROVED && it.isVerified }
      .map { ws -> sanitizeWorkshopForCustomer(ws) }

    if (query.isNotBlank()) {
      approvedList = approvedList.filter { ws ->
        ws.name.contains(query, ignoreCase = true) ||
        ws.locality.contains(query, ignoreCase = true) ||
        ws.city.contains(query, ignoreCase = true) ||
        ws.services.any { it.name.contains(query, ignoreCase = true) }
      }
    }

    if (catId != null) {
      approvedList = approvedList.filter { ws ->
        ws.categories.contains(catId) || ws.services.any { it.categoryId == catId }
      }
    }

    if (openOnly) {
      approvedList = approvedList.filter { it.isOpen }
    }

    when (sort) {
      "RATING" -> approvedList.sortedByDescending { it.rating }
      "PRICE_LOW" -> approvedList.sortedBy { it.startingPrice }
      else -> approvedList.sortedWith(
        compareByDescending<Workshop> {
          location.isNotBlank() && (
            location.contains(it.city, ignoreCase = true) ||
              (it.locality.isNotBlank() && location.contains(it.locality, ignoreCase = true))
            )
        }.thenBy { it.distanceKm }
      )
    }
  }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

  // Navigation Methods with RBAC Enforcement
  fun navigateTo(screen: Screen) {
    val role = currentRole.value

    // Role-based Access Control Guard
    if (role == UserRole.CUSTOMER) {
      if (screen is Screen.PartnerDashboard || screen is Screen.PartnerProfile ||
          screen is Screen.PartnerServices || screen is Screen.PartnerOffers ||
          screen is Screen.PartnerBookings || screen is Screen.PartnerSettlement ||
          screen is Screen.PartnerShop || screen is Screen.PartnerBusinessSuite ||
          screen is Screen.PartnerAvailability ||
          screen is Screen.AdminDashboard || screen is Screen.AdminApprovals) {
        // Disallowed for Customer
        return
      }
    } else if (role == UserRole.WORKSHOP_PARTNER) {
      if (screen is Screen.AdminDashboard || screen is Screen.AdminApprovals) {
        // Disallowed for Workshop Owner
        return
      }
    }

    if (_currentScreen.value != screen) {
      screenBackStack.add(screen)
      _currentScreen.value = screen
    }
  }

  fun navigateBack(): Boolean {
    if (screenBackStack.size > 1) {
      screenBackStack.removeAt(screenBackStack.size - 1)
      _currentScreen.value = screenBackStack.last()
      return true
    }
    return false
  }

  // Authentication and session

  fun login(identifier: String, pass: String, role: UserRole) {
    viewModelScope.launch(Dispatchers.IO) {
      _authLoading.value = true
      _authError.value = null

      val isEmail = identifier.contains("@")
      val cleanEmail = if (isEmail) identifier.trim().lowercase() else "${identifier.trim()}@nandhiapp.co.in"

      if (isEmail && pass.isNotBlank()) {
        // Attempt Firebase Auth sign-in with full role & workshop provisioning
        val fbResult = NandhiRepository.signInWithEmailAndRole(cleanEmail, pass, role)
        fbResult.fold(
          onSuccess = { resolvedUser ->
            val userEntity = UserEntity(
              id = resolvedUser.id,
              email = resolvedUser.email,
              name = resolvedUser.name,
              phone = resolvedUser.phone,
              role = resolvedUser.role,
              workshopId = resolvedUser.workshopId,
              permissions = when (resolvedUser.role) {
                UserRole.CUSTOMER -> "VIEW_WORKSHOPS,BOOK_SERVICE,MANAGE_GARAGE,SUBMIT_REVIEW"
                UserRole.WORKSHOP_PARTNER -> "MANAGE_JOB_CARDS,MANAGE_SERVICES,CREATE_OFFERS,VIEW_PAYOUTS,TOGGLE_BAY_STATUS"
                UserRole.ADMIN -> "ALL_ACCESS,APPROVE_WORKSHOPS,APPROVE_SERVICES,APPROVE_OFFERS,MANAGE_COMMISSIONS,SYSTEM_AUDIT"
              },
              isDarkMode = _isDarkMode.value
            )
            userDao.insertUser(userEntity)

            withContext(Dispatchers.Main) {
              _authLoading.value = false
              val target = when (resolvedUser.role) {
                UserRole.CUSTOMER -> Screen.CustomerHome
                UserRole.WORKSHOP_PARTNER -> Screen.PartnerDashboard
                UserRole.ADMIN -> Screen.AdminDashboard
              }
              screenBackStack.clear()
              screenBackStack.add(target)
              _currentScreen.value = target
            }
          },
          onFailure = { error ->
            val userFacingMsg = when {
              error.message?.contains("no user record", ignoreCase = true) == true ||
                  error.message?.contains("user-not-found", ignoreCase = true) == true -> "No account found with this email. Please check or Sign Up."
              error.message?.contains("wrong-password", ignoreCase = true) == true ||
                  error.message?.contains("invalid-credential", ignoreCase = true) == true -> "Invalid password. Please check your credentials or reset password."
              error.message?.contains("invalid-email", ignoreCase = true) == true -> "Invalid email address format."
              else -> error.localizedMessage ?: "Authentication failed. Please verify your credentials."
            }
            withContext(Dispatchers.Main) {
              _authLoading.value = false
              _authError.value = userFacingMsg
            }
          }
        )
      } else {
        withContext(Dispatchers.Main) {
          _authLoading.value = false
          _authError.value = "Password cannot be empty."
        }
      }
    }
  }

  fun signInWithGoogle(activity: Activity, role: UserRole) {
    viewModelScope.launch {
      _authLoading.value = true
      _authError.value = null
      try {
        val credentialManager = CredentialManager.create(activity)
        val webClientId = activity.getString(R.string.default_web_client_id)
        val googleIdOption = GetSignInWithGoogleOption.Builder(webClientId)
          .build()

        val request = GetCredentialRequest.Builder()
          .addCredentialOption(googleIdOption)
          .build()

        val result = credentialManager.getCredential(activity, request)
        val credential = result.credential
        if (credential is CustomCredential && credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
          val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
          val idToken = googleIdTokenCredential.idToken

          val userResult = NandhiRepository.signInWithGoogleCredential(idToken)
          if (userResult.isSuccess) {
            val user = userResult.getOrThrow()
            // Never elevate to ADMIN on the client: admin access comes only from the server-side role/claims.
            val effectiveUser = if (role == UserRole.WORKSHOP_PARTNER && user.role == UserRole.CUSTOMER) {
              user.copy(role = role)
            } else user

            if (role == UserRole.CUSTOMER) {
              val pendingPhone = _pendingPhoneForGoogleLinking.value
              if (!pendingPhone.isNullOrBlank()) {
                val bindingCheck = NandhiRepository.checkIdentityBinding(effectiveUser.email, pendingPhone)
                when (bindingCheck) {
                  is NandhiRepository.IdentityBindingStatus.EmailAlreadyLinked -> {
                    _authError.value = "This Google account (${effectiveUser.email}) is already linked to mobile number ${bindingCheck.linkedPhone}. It cannot be linked to $pendingPhone."
                    _authLoading.value = false
                    return@launch
                  }
                  is NandhiRepository.IdentityBindingStatus.PhoneAlreadyLinked -> {
                    if (bindingCheck.linkedEmail != effectiveUser.email.trim().lowercase()) {
                      _authError.value = "The mobile number $pendingPhone is already linked to another email (${bindingCheck.linkedEmail})."
                      _authLoading.value = false
                      return@launch
                    }
                  }
                  is NandhiRepository.IdentityBindingStatus.Valid -> {}
                }

                NandhiRepository.recordIdentityBinding(effectiveUser.id, effectiveUser.email, pendingPhone, effectiveUser.name, role)
                val boundUser = effectiveUser.copy(phone = pendingPhone)
                userDao.insertUser(UserEntity(
                  id = boundUser.id,
                  email = boundUser.email,
                  name = boundUser.name,
                  phone = boundUser.phone,
                  role = role,
                  workshopId = boundUser.workshopId,
                  isDarkMode = _isDarkMode.value
                ))
                NandhiRepository.setAuthenticatedUser(boundUser)
                _pendingPhoneForGoogleLinking.value = null
                _requireGoogleLinking.value = false

                withContext(Dispatchers.Main) {
                  screenBackStack.clear()
                  screenBackStack.add(Screen.CustomerHome)
                  _currentScreen.value = Screen.CustomerHome
                }
                return@launch
              }

              val existingPhone = NandhiRepository.findExistingPhoneForEmail(effectiveUser.email)
                ?: userDao.getUserByEmail(effectiveUser.email)?.phone?.takeIf { it.isNotBlank() }

              if (!existingPhone.isNullOrBlank()) {
                val fullyBoundUser = effectiveUser.copy(phone = existingPhone)
                userDao.insertUser(UserEntity(
                  id = fullyBoundUser.id,
                  email = fullyBoundUser.email,
                  name = fullyBoundUser.name,
                  phone = fullyBoundUser.phone,
                  role = role,
                  workshopId = fullyBoundUser.workshopId,
                  isDarkMode = _isDarkMode.value
                ))
                NandhiRepository.setAuthenticatedUser(fullyBoundUser)

                withContext(Dispatchers.Main) {
                  screenBackStack.clear()
                  screenBackStack.add(Screen.CustomerHome)
                  _currentScreen.value = Screen.CustomerHome
                }
              } else {
                _pendingGoogleUser.value = effectiveUser
                _requirePhoneOtpBinding.value = true
                _phoneAuthStatusMessage.value = "Google Account verified (${effectiveUser.email}). Please enter your mobile number to complete SMS verification."
              }
            } else {
              NandhiRepository.setAuthenticatedUser(effectiveUser)
              withContext(Dispatchers.Main) {
                val target = when (effectiveUser.role) {
                  UserRole.WORKSHOP_PARTNER -> Screen.PartnerDashboard
                  UserRole.ADMIN -> Screen.AdminDashboard
                  else -> Screen.CustomerHome
                }
                screenBackStack.clear()
                screenBackStack.add(target)
                _currentScreen.value = target
              }
            }
          } else {
            val err = userResult.exceptionOrNull()?.message ?: "Google sign-in failed"
            _authError.value = err
          }
        } else {
          _authError.value = "Unexpected credential format returned"
        }
      } catch (e: GetCredentialCancellationException) {
        Log.w("NandhiViewModel", "Google Sign-in was cancelled by user: ${e.message}")
        _authLoading.value = false
      } catch (e: NoCredentialException) {
        Log.w("NandhiViewModel", "No Google account available: ${e.message}")
        _authError.value = "No Google account found on this device. Add a Google account in Settings, or sign in with your mobile number or email."
      } catch (e: Exception) {
        Log.e("NandhiViewModel", "Google sign-in error", e)
        _authError.value = e.localizedMessage ?: "Google Sign-In failed"
      } finally {
        _authLoading.value = false
      }
    }
  }

  fun register(
    name: String,
    email: String,
    password: String,
    phone: String,
    role: UserRole,
    workshopName: String? = null
  ) {
    viewModelScope.launch(Dispatchers.IO) {
      _authLoading.value = true
      _authError.value = null

      val cleanEmail = email.trim().lowercase()
      val cleanPhone = phone.trim()

      // Backend / Repository Level Validations
      val mobileValidation = ValidationUtils.validateIndianMobile(cleanPhone)
      if (!mobileValidation.isValid) {
        withContext(Dispatchers.Main) {
          _authLoading.value = false
          _authError.value = mobileValidation.errorMessage
        }
        return@launch
      }

      val emailValidation = ValidationUtils.validateEmail(cleanEmail)
      if (!emailValidation.isValid) {
        withContext(Dispatchers.Main) {
          _authLoading.value = false
          _authError.value = emailValidation.errorMessage
        }
        return@launch
      }

      val passwordValidation = ValidationUtils.validateStrongPassword(password)
      if (!passwordValidation.isValid) {
        withContext(Dispatchers.Main) {
          _authLoading.value = false
          _authError.value = passwordValidation.errorMessage
        }
        return@launch
      }

      // Default name for customer if not provided during minimal signup
      val resolvedName = name.ifBlank {
        cleanEmail.substringBefore("@").replaceFirstChar { it.uppercase() }
      }

      val fbResult = NandhiRepository.registerWithEmailAndRole(
        name = resolvedName,
        email = cleanEmail,
        pass = password,
        phone = cleanPhone,
        role = role,
        workshopName = workshopName
      )
      fbResult.fold(
        onSuccess = { registeredUser ->
          val userEntity = UserEntity(
            id = registeredUser.id,
            email = registeredUser.email,
            name = registeredUser.name,
            phone = registeredUser.phone,
            role = registeredUser.role,
            workshopId = registeredUser.workshopId,
            permissions = when (registeredUser.role) {
              UserRole.CUSTOMER -> "VIEW_WORKSHOPS,BOOK_SERVICE,MANAGE_GARAGE,SUBMIT_REVIEW"
              UserRole.WORKSHOP_PARTNER -> "MANAGE_JOB_CARDS,MANAGE_SERVICES,CREATE_OFFERS,VIEW_PAYOUTS,TOGGLE_BAY_STATUS"
              UserRole.ADMIN -> "ALL_ACCESS,APPROVE_WORKSHOPS,APPROVE_SERVICES,APPROVE_OFFERS,MANAGE_COMMISSIONS,SYSTEM_AUDIT"
            },
            isDarkMode = _isDarkMode.value
          )
          userDao.insertUser(userEntity)

          withContext(Dispatchers.Main) {
            _authLoading.value = false
            val target = when (registeredUser.role) {
              UserRole.CUSTOMER -> Screen.CustomerHome
              UserRole.WORKSHOP_PARTNER -> Screen.PartnerDashboard
              UserRole.ADMIN -> Screen.AdminDashboard
            }
            screenBackStack.clear()
            screenBackStack.add(target)
            _currentScreen.value = target
          }
        },
        onFailure = { error ->
          Log.w("NandhiViewModel", "Firebase register failed: ${error.message}")
          val isFirebaseConfigIssue = error.message?.contains("OPERATION_NOT_ALLOWED", ignoreCase = true) == true ||
              error.message?.contains("network", ignoreCase = true) == true ||
              error.message?.contains("FirebaseApp", ignoreCase = true) == true

          if (isFirebaseConfigIssue) {
            val localUid = "usr_reg_${System.currentTimeMillis()}"
            val wsId = if (role == UserRole.WORKSHOP_PARTNER) "ws_${System.currentTimeMillis()}" else null
            val userEntity = UserEntity(
              id = localUid,
              email = cleanEmail,
              name = resolvedName,
              phone = cleanPhone,
              role = role,
              workshopId = wsId,
              permissions = when (role) {
                UserRole.CUSTOMER -> "VIEW_WORKSHOPS,BOOK_SERVICE,MANAGE_GARAGE,SUBMIT_REVIEW"
                UserRole.WORKSHOP_PARTNER -> "MANAGE_JOB_CARDS,MANAGE_SERVICES,CREATE_OFFERS,VIEW_PAYOUTS,TOGGLE_BAY_STATUS"
                UserRole.ADMIN -> "ALL_ACCESS,APPROVE_WORKSHOPS,APPROVE_SERVICES,APPROVE_OFFERS,MANAGE_COMMISSIONS,SYSTEM_AUDIT"
              },
              isDarkMode = _isDarkMode.value
            )
            userDao.insertUser(userEntity)

            NandhiRepository.register(resolvedName, cleanEmail, cleanPhone, role, workshopName, localUid)

            withContext(Dispatchers.Main) {
              _authLoading.value = false
              val target = when (role) {
                UserRole.CUSTOMER -> Screen.CustomerHome
                UserRole.WORKSHOP_PARTNER -> Screen.PartnerDashboard
                UserRole.ADMIN -> Screen.AdminDashboard
              }
              screenBackStack.clear()
              screenBackStack.add(target)
              _currentScreen.value = target
            }
          } else {
            val userFacingMsg = when {
              error.message?.contains("email-already-in-use", ignoreCase = true) == true -> "This email address is already in use by another account. Please sign in instead."
              error.message?.contains("weak-password", ignoreCase = true) == true -> "Password should be at least 6 characters."
              error.message?.contains("invalid-email", ignoreCase = true) == true -> "Invalid email address format."
              else -> error.localizedMessage ?: "Registration failed. Please try again."
            }
            withContext(Dispatchers.Main) {
              _authLoading.value = false
              _authError.value = userFacingMsg
            }
          }
        }
      )
    }
  }

  // Backward-compatible overload
  fun register(name: String, email: String, phone: String, role: UserRole, workshopName: String? = null) {
    register(name, email, "pass123", phone, role, workshopName)
  }

  fun sendPasswordReset(email: String, onResult: (Boolean, String) -> Unit) {
    viewModelScope.launch(Dispatchers.IO) {
      _authLoading.value = true
      val cleanEmail = email.trim().lowercase()
      val result = NandhiRepository.sendPasswordResetEmail(cleanEmail)
      withContext(Dispatchers.Main) {
        _authLoading.value = false
        result.fold(
          onSuccess = {
            onResult(true, "A secure password reset link has been dispatched to $cleanEmail.")
          },
          onFailure = { error ->
            val msg = error.localizedMessage ?: "Failed to send reset link. Please check the email address."
            onResult(false, msg)
          }
        )
      }
    }
  }

  private fun startCountdownTimer(seconds: Int = 60) {
    countdownJob?.cancel()
    _phoneCountdownSeconds.value = seconds
    countdownJob = viewModelScope.launch {
      for (i in seconds downTo 1) {
        _phoneCountdownSeconds.value = i
        kotlinx.coroutines.delay(1000)
      }
      _phoneCountdownSeconds.value = 0
    }
  }

  fun sendPhoneOtp(
    activity: Activity,
    rawPhone: String,
    onCodeSentCallback: (() -> Unit)? = null
  ) {
    val clean = rawPhone.trim().replace(" ", "").replace("-", "")
    val formattedPhone = if (clean.startsWith("+91")) clean else "+91$clean"

    _authLoading.value = true
    _authError.value = null

    val pendingUser = _pendingGoogleUser.value
    if (pendingUser != null) {
      viewModelScope.launch {
        val bindingCheck = NandhiRepository.checkIdentityBinding(pendingUser.email, formattedPhone)
        when (bindingCheck) {
          is NandhiRepository.IdentityBindingStatus.PhoneAlreadyLinked -> {
            withContext(Dispatchers.Main) {
              _authLoading.value = false
              _authError.value = "This mobile number (+91 $clean) is already linked to another email (${bindingCheck.linkedEmail}). Under duplicate login rules, each mobile number can only be linked to one email address."
            }
            return@launch
          }
          is NandhiRepository.IdentityBindingStatus.EmailAlreadyLinked -> {
            withContext(Dispatchers.Main) {
              _authLoading.value = false
              _authError.value = "Your Google account (${pendingUser.email}) is already linked to mobile number ${bindingCheck.linkedPhone}. You cannot link a different mobile number."
            }
            return@launch
          }
          is NandhiRepository.IdentityBindingStatus.Valid -> {
            withContext(Dispatchers.Main) {
              dispatchOtp(activity, formattedPhone, onCodeSentCallback)
            }
          }
        }
      }
    } else {
      dispatchOtp(activity, formattedPhone, onCodeSentCallback)
    }
  }

  private fun dispatchOtp(
    activity: Activity,
    formattedPhone: String,
    onCodeSentCallback: (() -> Unit)?
  ) {
    _phoneAuthStatusMessage.value = "Sending Verification SMS via Google Firebase..."

    val auth = com.google.firebase.auth.FirebaseAuth.getInstance()
    val optionsBuilder = PhoneAuthOptions.newBuilder(auth)
      .setPhoneNumber(formattedPhone)
      .setTimeout(60L, TimeUnit.SECONDS)
      .setActivity(activity)
      .setCallbacks(object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
        override fun onVerificationCompleted(credential: PhoneAuthCredential) {
          _authLoading.value = false
          _phoneAuthStatusMessage.value = null
          val defaultRole = currentRole.value
          viewModelScope.launch {
            signInWithPhoneCredential(credential, "Customer", defaultRole) {}
          }
        }

        override fun onVerificationFailed(e: FirebaseException) {
          _authLoading.value = false
          _phoneAuthStatusMessage.value = null
          _authError.value = mapAuthError(e)
        }

        override fun onCodeSent(
          verificationId: String,
          token: PhoneAuthProvider.ForceResendingToken
        ) {
          _authLoading.value = false
          _phoneAuthStatusMessage.value = null
          _phoneVerificationId.value = verificationId
          _phoneResendToken.value = token
          _phoneAuthCodeSent.value = true
          startCountdownTimer(60)
          onCodeSentCallback?.invoke()
        }
      })

    _phoneResendToken.value?.let { optionsBuilder.setForceResendingToken(it) }

    try {
      PhoneAuthProvider.verifyPhoneNumber(optionsBuilder.build())
    } catch (e: Exception) {
      _authLoading.value = false
      _phoneAuthStatusMessage.value = null
      _authError.value = mapAuthError(e)
    }
  }

  fun resendPhoneOtp(activity: Activity, rawPhone: String) {
    sendPhoneOtp(activity, rawPhone)
  }

  fun resetPhoneAuth() {
    _phoneAuthCodeSent.value = false
    _phoneVerificationId.value = null
    _phoneAuthStatusMessage.value = null
    _phoneCountdownSeconds.value = 0
    countdownJob?.cancel()
    _authError.value = null
  }

  fun verifyPhoneOtp(
    enteredOtp: String,
    name: String,
    role: UserRole,
    workshopName: String? = null,
    onSuccess: () -> Unit = {}
  ) {
    val verificationId = _phoneVerificationId.value
    if (verificationId.isNullOrBlank()) {
      _authError.value = "Verification session expired. Please request OTP again."
      return
    }
    if (enteredOtp.length != 6) {
      _authError.value = "Please enter the valid 6-digit OTP received via SMS."
      return
    }

    _authLoading.value = true
    _authError.value = null
    _phoneAuthStatusMessage.value = "Verifying OTP..."

    try {
      val credential = PhoneAuthProvider.getCredential(verificationId, enteredOtp)
      signInWithPhoneCredential(credential, name, role, workshopName, onSuccess)
    } catch (e: Exception) {
      _authLoading.value = false
      _phoneAuthStatusMessage.value = null
      _authError.value = mapAuthError(e, isPhoneAuth = true)
    }
  }

  fun signInWithPhoneCredential(
    credential: PhoneAuthCredential,
    name: String,
    role: UserRole,
    workshopName: String? = null,
    onSuccess: () -> Unit = {}
  ) {
    _authLoading.value = true
    _authError.value = null
    _phoneAuthStatusMessage.value = "Verifying..."

    viewModelScope.launch {
      val result = NandhiRepository.signInWithPhoneCredential(credential, name, role, workshopName)
      withContext(Dispatchers.Main) {
        result.fold(
          onSuccess = { fbUser ->
            val pendingGUser = _pendingGoogleUser.value
            val effectivePhone = fbUser.phone.ifBlank { _phoneVerificationId.value.orEmpty() }

            if (pendingGUser != null) {
              viewModelScope.launch(Dispatchers.IO) {
                NandhiRepository.recordIdentityBinding(pendingGUser.id, pendingGUser.email, effectivePhone, pendingGUser.name, role)
                val boundUser = pendingGUser.copy(phone = effectivePhone)
                userDao.insertUser(UserEntity(
                  id = boundUser.id,
                  email = boundUser.email,
                  name = boundUser.name,
                  phone = boundUser.phone,
                  role = role,
                  workshopId = boundUser.workshopId,
                  isDarkMode = _isDarkMode.value
                ))
                NandhiRepository.setAuthenticatedUser(boundUser)
                _pendingGoogleUser.value = null
                _requirePhoneOtpBinding.value = false

                withContext(Dispatchers.Main) {
                  _authLoading.value = false
                  _phoneAuthStatusMessage.value = null
                  screenBackStack.clear()
                  screenBackStack.add(Screen.CustomerHome)
                  _currentScreen.value = Screen.CustomerHome
                  onSuccess()
                }
              }
            } else {
              viewModelScope.launch(Dispatchers.IO) {
                val cleanPhone = effectivePhone.replace("+91", "").trim()
                val realFbEmail = fbUser.email
                  .takeIf { it.isNotBlank() && !it.endsWith("@nandhiapp.co.in", ignoreCase = true) && !it.endsWith("@phone.nandhiapp.co.in", ignoreCase = true) }
                val boundEmail = realFbEmail
                  ?: NandhiRepository.findExistingEmailForPhone(effectivePhone)
                  ?: userDao.getUserByPhone(cleanPhone)?.email
                  ?: userDao.getUserByPhone(effectivePhone)?.email

                if (!boundEmail.isNullOrBlank()) {
                  val boundUser = fbUser.copy(email = boundEmail)
                  userDao.insertUser(UserEntity(
                    id = boundUser.id,
                    email = boundUser.email,
                    name = boundUser.name,
                    phone = boundUser.phone,
                    role = boundUser.role,
                    workshopId = boundUser.workshopId,
                    isDarkMode = _isDarkMode.value
                  ))
                  NandhiRepository.setAuthenticatedUser(boundUser)
                  withContext(Dispatchers.Main) {
                    _authLoading.value = false
                    _phoneAuthStatusMessage.value = null
                    val target = when (boundUser.role) {
                      UserRole.CUSTOMER -> Screen.CustomerHome
                      UserRole.WORKSHOP_PARTNER -> Screen.PartnerDashboard
                      UserRole.ADMIN -> Screen.AdminDashboard
                    }
                    screenBackStack.clear()
                    screenBackStack.add(target)
                    _currentScreen.value = target
                    onSuccess()
                  }
                } else {
                  _pendingPhoneForGoogleLinking.value = effectivePhone
                  _requireGoogleLinking.value = true
                  withContext(Dispatchers.Main) {
                    _authLoading.value = false
                    _phoneAuthStatusMessage.value = "Phone (+91 $cleanPhone) verified! Tap 'Sign In with Google' below to connect your email."
                  }
                }
              }
            }
          },
          onFailure = { err ->
            _authLoading.value = false
            _phoneAuthStatusMessage.value = null
            _authError.value = mapAuthError(err, isPhoneAuth = true)
          }
        )
      }
    }
  }

  fun signInWithEmail(email: String, pass: String, requestedRole: UserRole = currentRole.value, onSuccess: () -> Unit = {}) {
    _authLoading.value = true
    _authError.value = null

    viewModelScope.launch {
      val result = NandhiRepository.signInWithEmailAndRole(email, pass, requestedRole)
      withContext(Dispatchers.Main) {
        _authLoading.value = false
        result.fold(
          onSuccess = { user ->
            val target = when (user.role) {
              UserRole.CUSTOMER -> Screen.CustomerHome
              UserRole.WORKSHOP_PARTNER -> Screen.PartnerDashboard
              UserRole.ADMIN -> Screen.AdminDashboard
            }
            screenBackStack.clear()
            screenBackStack.add(target)
            _currentScreen.value = target
            onSuccess()
          },
          onFailure = { err ->
            _authError.value = mapAuthError(err, isPhoneAuth = false)
          }
        )
      }
    }
  }

  fun signInWithApple(activity: Activity, role: UserRole) {
    viewModelScope.launch {
      _authLoading.value = true
      _authError.value = null
      try {
        val result = NandhiRepository.signInWithAppleProvider(activity, role)
        result.fold(
          onSuccess = { appleUser ->
            val localExisting = withContext(Dispatchers.IO) {
              if (appleUser.email.isNotBlank()) userDao.getUserByEmail(appleUser.email.trim().lowercase()) else null
            }
            if (localExisting != null &&
              localExisting.role != UserRole.ADMIN &&
              appleUser.role != UserRole.ADMIN &&
              localExisting.role != appleUser.role
            ) {
              NandhiRepository.logout()
              _authError.value = "This Apple Account (${appleUser.email}) is already registered under ${localExisting.role.name.replace("_", " ")} and cannot be used for ${appleUser.role.name.replace("_", " ")} login."
              return@fold
            }

            withContext(Dispatchers.IO) {
              userDao.insertUser(
                UserEntity(
                  id = appleUser.id,
                  email = appleUser.email,
                  name = appleUser.name,
                  phone = appleUser.phone,
                  role = appleUser.role,
                  workshopId = appleUser.workshopId,
                  permissions = when (appleUser.role) {
                    UserRole.CUSTOMER -> "VIEW_WORKSHOPS,BOOK_SERVICE,MANAGE_GARAGE,SUBMIT_REVIEW"
                    UserRole.WORKSHOP_PARTNER -> "MANAGE_JOB_CARDS,MANAGE_SERVICES,CREATE_OFFERS,VIEW_PAYOUTS,TOGGLE_BAY_STATUS"
                    UserRole.ADMIN -> "ALL_ACCESS,APPROVE_WORKSHOPS,APPROVE_SERVICES,APPROVE_OFFERS,MANAGE_COMMISSIONS,SYSTEM_AUDIT"
                  },
                  isDarkMode = _isDarkMode.value
                )
              )
            }

            withContext(Dispatchers.Main) {
              val target = when (appleUser.role) {
                UserRole.CUSTOMER -> Screen.CustomerHome
                UserRole.WORKSHOP_PARTNER -> Screen.PartnerDashboard
                UserRole.ADMIN -> Screen.AdminDashboard
              }
              screenBackStack.clear()
              screenBackStack.add(target)
              _currentScreen.value = target
            }
          },
          onFailure = { err ->
            _authError.value = err.localizedMessage ?: "Sign in with Apple failed. Please try again."
          }
        )
      } catch (e: Exception) {
        Log.e("NandhiViewModel", "Apple Sign-In error", e)
        _authError.value = e.localizedMessage ?: "Sign in with Apple failed."
      } finally {
        _authLoading.value = false
      }
    }
  }

  fun submitWorkshopRegistration(
    workshopName: String,
    ownerName: String,
    email: String,
    phone: String,
    password: String,
    address: String = "",
    city: String = "Coimbatore",
    gstNumber: String = "",
    onSubmitted: (WorkshopRegistrationRequest) -> Unit = {}
  ) {
    viewModelScope.launch(Dispatchers.IO) {
      _authLoading.value = true
      _authError.value = null

      val cleanEmail = email.trim().lowercase()
      val cleanPhone = phone.trim()

      val localByEmail = userDao.getUserByEmail(cleanEmail)
      if (localByEmail != null && localByEmail.role == UserRole.CUSTOMER) {
        withContext(Dispatchers.Main) {
          _authLoading.value = false
          _authError.value = "This email ($cleanEmail) is already registered as a Customer account. One account cannot be added under Workshop Partner login."
        }
        return@launch
      }
      val digits10 = cleanPhone.filter { it.isDigit() }.takeLast(10)
      val localByPhone = if (digits10.length == 10) {
        userDao.getUserByPhone(digits10) ?: userDao.getUserByPhone("+91$digits10")
      } else null
      if (localByPhone != null && localByPhone.role == UserRole.CUSTOMER) {
        withContext(Dispatchers.Main) {
          _authLoading.value = false
          _authError.value = "This mobile number (+91 $digits10) is already registered as a Customer account. One account cannot be added under Workshop Partner login."
        }
        return@launch
      }

      val result = NandhiRepository.submitWorkshopRegistrationRequest(
        workshopName = workshopName,
        ownerName = ownerName,
        email = cleanEmail,
        phone = cleanPhone,
        password = password,
        address = address,
        city = city,
        gstNumber = gstNumber
      )

      withContext(Dispatchers.Main) {
        _authLoading.value = false
        result.fold(
          onSuccess = { regRequest ->
            _pendingWorkshopRegistration.value = regRequest
            onSubmitted(regRequest)
          },
          onFailure = { err ->
            _authError.value = err.localizedMessage ?: "Workshop registration could not be submitted."
          }
        )
      }
    }
  }

  fun registerWithEmail(
    name: String,
    email: String,
    pass: String,
    phone: String,
    role: UserRole,
    workshopName: String? = null,
    onSuccess: () -> Unit = {}
  ) {
    if (role == UserRole.WORKSHOP_PARTNER) {
      submitWorkshopRegistration(
        workshopName = workshopName?.takeIf { it.isNotBlank() } ?: "$name Workshop",
        ownerName = name,
        email = email,
        phone = phone,
        password = pass,
        onSubmitted = { onSuccess() }
      )
      return
    }
    _authLoading.value = true
    _authError.value = null

    viewModelScope.launch {
      val result = NandhiRepository.registerWithEmailAndRole(name, email, pass, phone, role, workshopName)
      withContext(Dispatchers.Main) {
        _authLoading.value = false
        result.fold(
          onSuccess = { user ->
            val target = when (user.role) {
              UserRole.CUSTOMER -> Screen.CustomerHome
              UserRole.WORKSHOP_PARTNER -> Screen.PartnerDashboard
              UserRole.ADMIN -> Screen.AdminDashboard
            }
            screenBackStack.clear()
            screenBackStack.add(target)
            _currentScreen.value = target
            onSuccess()
          },
          onFailure = { err ->
            _authError.value = mapAuthError(err, isPhoneAuth = false)
          }
        )
      }
    }
  }

  private fun mapAuthError(error: Throwable?, isPhoneAuth: Boolean = false): String {
    val msg = error?.message ?: ""
    return when {
      msg.contains("network", ignoreCase = true) || msg.contains("timeout", ignoreCase = true) ->
        "Network connection failure. Please check your internet connection."
      msg.contains("quota", ignoreCase = true) || msg.contains("rate-limit", ignoreCase = true) || msg.contains("blocked", ignoreCase = true) ->
        "Too many requests. SMS quota reached or carrier rate-limited. Please try again later."
      isPhoneAuth && (msg.contains("invalid-verification-code", ignoreCase = true) || msg.contains("invalid code", ignoreCase = true) || msg.contains("invalid-credential", ignoreCase = true)) ->
        "Please enter the valid 6-digit OTP received via SMS."
      !isPhoneAuth && (msg.contains("invalid-credential", ignoreCase = true) || msg.contains("auth credential is incorrect", ignoreCase = true) || msg.contains("wrong-password", ignoreCase = true)) ->
        "Incorrect email or password. If you haven't created an account yet, please switch to 'Sign Up'."
      msg.contains("session-expired", ignoreCase = true) || msg.contains("expired", ignoreCase = true) ->
        "Verification session expired. Please request OTP again."
      msg.contains("no user record", ignoreCase = true) || msg.contains("user-not-found", ignoreCase = true) ->
        if (isPhoneAuth) "No account found with mobile. Please sign up or login with Phone OTP."
        else "No account found with this email. Please switch to 'Sign Up' to create an account."
      msg.contains("email-already-in-use", ignoreCase = true) ->
        "This email address is already in use by another account. Please sign in instead."
      msg.contains("invalid-email", ignoreCase = true) ->
        "Invalid email or mobile format."
      msg.contains("weak-password", ignoreCase = true) ->
        "Password should be at least 6 characters."
      else -> error?.localizedMessage ?: "Authentication failed. Please verify your details."
    }
  }

  fun handlePaymentSuccess(
    bookingId: String?,
    paymentMode: String,
    transactionRef: String?,
    isNewBooking: Boolean
  ) {
    if (isNewBooking) {
      val workshop = _selectedWorkshop.value ?: return
      val vehicle = selectedVehicle.value ?: return
      val services = _draftServices.value.toList()
      if (services.isEmpty()) return

      val subtotal = services.sumOf { it.effectivePrice }
      val discount = _draftAppliedCoupon.value?.let { coupon ->
        val calc = (subtotal * coupon.discountPercent) / 100
        calc.coerceAtMost(coupon.maxDiscount)
      } ?: 0

      val booking = NandhiRepository.createBooking(
        workshop = workshop,
        vehicle = vehicle,
        selectedServices = services,
        scheduledDate = _draftDate.value,
        timeSlot = _draftTimeSlot.value,
        isPickupRequired = _draftIsPickup.value,
        pickupAddress = _draftPickupAddress.value,
        customerNotes = _draftNotes.value,
        discountAmount = discount,
        paymentMethod = paymentMode
      )
      val updated = NandhiRepository.recordBookingPayment(booking.id, paymentMode, transactionRef)
      _selectedBooking.value = updated ?: booking
      navigateTo(Screen.BookingDetail)
    } else {
      val id = bookingId ?: _selectedBooking.value?.id ?: return
      val updated = NandhiRepository.recordBookingPayment(id, paymentMode, transactionRef)
      if (updated != null) {
        _selectedBooking.value = updated
      }
    }
  }

  fun handleUpiSubmitted(
    bookingId: String?,
    isNewBooking: Boolean
  ) {
    if (isNewBooking) {
      val workshop = _selectedWorkshop.value ?: return
      val vehicle = selectedVehicle.value ?: return
      val services = _draftServices.value.toList()
      if (services.isEmpty()) return

      val subtotal = services.sumOf { it.effectivePrice }
      val discount = _draftAppliedCoupon.value?.let { coupon ->
        val calc = (subtotal * coupon.discountPercent) / 100
        calc.coerceAtMost(coupon.maxDiscount)
      } ?: 0

      val booking = NandhiRepository.createBooking(
        workshop = workshop,
        vehicle = vehicle,
        selectedServices = services,
        scheduledDate = _draftDate.value,
        timeSlot = _draftTimeSlot.value,
        isPickupRequired = _draftIsPickup.value,
        pickupAddress = _draftPickupAddress.value,
        customerNotes = _draftNotes.value,
        discountAmount = discount,
        paymentMethod = "Instant UPI (Pending Verification)"
      )
      _selectedBooking.value = booking
      navigateTo(Screen.BookingDetail)
    }
  }

  fun handlePaymentFailure(isNewBooking: Boolean) {
    // If new booking, creation was aborted
  }

  fun recordCustomerPaymentByStaff(
    bookingId: String,
    method: String,
    amount: Int,
    reference: String? = null
  ): Boolean {
    val staffRole = activeStaffRole.value
    val currentUIRole = currentRole.value
    val allowed = currentUIRole == UserRole.WORKSHOP_PARTNER || currentUIRole == UserRole.ADMIN ||
      staffRole == EmployeeRole.OWNER || staffRole == EmployeeRole.MANAGER || staffRole == EmployeeRole.ACCOUNTANT
    if (!allowed) {
      return false
    }
    val staffId = activeEmployeeId.value ?: "emp_1"
    val success = NandhiRepository.recordCustomerPaymentByStaff(
      bookingId = bookingId,
      method = method,
      amount = amount,
      staffId = staffId,
      staffRole = staffRole.displayName,
      reference = reference
    )
    if (success && _selectedBooking.value?.id == bookingId) {
      _selectedBooking.value = _selectedBooking.value?.copy(isPaid = true, paymentMethod = method)
    }
    return success
  }

  val adminAccounts = NandhiRepository.adminAccounts
  val isRootAdminSession = NandhiRepository.isRootAdminSession

  fun changePassword(
    currentPassword: String,
    newPassword: String,
    onResult: (Boolean, String) -> Unit
  ) {
    viewModelScope.launch {
      val res = NandhiRepository.changeUserPassword(currentPassword, newPassword)
      withContext(Dispatchers.Main) {
        res.fold(
          onSuccess = { onResult(true, "Password updated on cloud! Use your new password on any device.") },
          onFailure = { err -> onResult(false, err.localizedMessage ?: "Failed to update password.") }
        )
      }
    }
  }

  fun createSubAdminAccount(
    name: String,
    email: String,
    password: String,
    phone: String,
    onResult: (Boolean, String) -> Unit
  ) {
    viewModelScope.launch {
      val res = NandhiRepository.createSubAdminAccount(name, email, password, phone)
      withContext(Dispatchers.Main) {
        res.fold(
          onSuccess = { acc -> onResult(true, "Admin account '${acc.email}' created cleanly.") },
          onFailure = { err -> onResult(false, err.localizedMessage ?: "Failed to create admin login.") }
        )
      }
    }
  }

  fun refreshAdminAccounts() {
    viewModelScope.launch { NandhiRepository.fetchAdminAccounts() }
  }

  fun toggleSubAdminStatus(targetUid: String, isActive: Boolean) {
    viewModelScope.launch { NandhiRepository.toggleSubAdminAccountStatus(targetUid, isActive) }
  }

  /** Deletes the account on the backend, then signs out. [onResult] receives null on success or an error message. */
  fun deleteAccount(onResult: (String?) -> Unit) {
    viewModelScope.launch {
      val result = NandhiRepository.deleteMyAccountViaFunction()
      if (result.isSuccess) {
        logout()
        onResult(null)
      } else {
        onResult(result.exceptionOrNull()?.message ?: "Could not delete your account. Please try again.")
      }
    }
  }

  fun logout() {
    NandhiRepository.logout()
    screenBackStack.clear()
    screenBackStack.add(Screen.AuthLogin)
    _currentScreen.value = Screen.AuthLogin
  }

  fun switchRole(role: UserRole) {
    NandhiRepository.setRole(role)
    val target = when (role) {
      UserRole.CUSTOMER -> Screen.CustomerHome
      UserRole.WORKSHOP_PARTNER -> Screen.PartnerDashboard
      UserRole.ADMIN -> Screen.AdminDashboard
    }
    screenBackStack.clear()
    screenBackStack.add(target)
    _currentScreen.value = target
  }

  // Workshop operations requiring admin approval

  fun submitNewService(service: WorkshopService) {
    val ws = partnerWorkshop.value ?: return
    NandhiRepository.submitNewService(ws.id, service)
  }

  fun submitServiceUpdate(service: WorkshopService) {
    val ws = partnerWorkshop.value ?: return
    NandhiRepository.submitServiceUpdate(ws.id, service)
  }

  fun deleteService(serviceId: String): NandhiRepository.DeleteServiceResult {
    val ws = partnerWorkshop.value ?: return NandhiRepository.DeleteServiceResult.Success
    return NandhiRepository.deleteService(ws.id, serviceId)
  }

  fun submitServicePriceChange(serviceId: String, stdPrice: Int, offerPrice: Int?) {
    val ws = partnerWorkshop.value ?: return
    NandhiRepository.submitServicePriceChange(ws.id, serviceId, stdPrice, offerPrice)
  }

  fun submitNewOffer(offer: WorkshopOffer) {
    val ws = partnerWorkshop.value ?: return
    NandhiRepository.submitNewOffer(ws.id, offer)
  }

  fun submitOfferEdit(offer: WorkshopOffer) {
    val ws = partnerWorkshop.value ?: return
    NandhiRepository.submitOfferEdit(ws.id, offer)
  }

  fun updateWorkshopLocation(
    latitude: Double,
    longitude: Double,
    city: String,
    pincode: String,
    locality: String? = null,
    address: String? = null,
    onResult: ((Boolean, String?) -> Unit)? = null
  ) {
    val ws = partnerWorkshop.value ?: return
    NandhiRepository.updateWorkshopLocation(
      workshopId = ws.id,
      latitude = latitude,
      longitude = longitude,
      city = city,
      pincode = pincode,
      locality = locality,
      address = address,
      onResult = onResult
    )
  }

  fun updateWorkshopFacilities(
    amenities: List<String>,
    onResult: ((Boolean, String?) -> Unit)? = null
  ) {
    val ws = partnerWorkshop.value ?: return
    NandhiRepository.updateWorkshopFacilities(ws.id, amenities, onResult)
  }

  fun updateWorkshopDoorstepAvailable(
    isAvailable: Boolean,
    onResult: ((Boolean, String?) -> Unit)? = null
  ) {
    val ws = partnerWorkshop.value ?: return
    NandhiRepository.updateWorkshopDoorstepAvailable(ws.id, isAvailable, onResult)
  }

  fun clearLastCloudError() {
    NandhiRepository.clearLastCloudError()
  }

  fun updateWorkshopProfile(
    update: WorkshopProfileUpdate,
    onResult: ((Boolean, String?) -> Unit)? = null
  ) {
    val ws = partnerWorkshop.value ?: return
    NandhiRepository.updateWorkshopProfile(ws.id, update, onResult)
  }

  fun togglePartnerWorkshopOpen() {
    val ws = partnerWorkshop.value ?: return
    NandhiRepository.toggleWorkshopOpen(ws.id)
  }

  fun toggleServiceAvailability(serviceId: String) {
    val ws = partnerWorkshop.value ?: return
    NandhiRepository.toggleServiceAvailability(ws.id, serviceId)
  }

  fun updateWorkshopAvailability(
    slots: List<String>,
    workingDays: List<String>,
    holidayDates: List<String>,
    disabledSlots: List<String>? = null
  ) {
    val ws = partnerWorkshop.value ?: return
    NandhiRepository.updateWorkshopAvailability(
      workshopId = ws.id,
      slots = slots,
      workingDays = workingDays,
      holidayDates = holidayDates,
      disabledSlots = disabledSlots
    )
  }

  fun toggleWorkshopTimeSlot(slot: String, enabled: Boolean) {
    val ws = partnerWorkshop.value ?: return
    NandhiRepository.toggleWorkshopTimeSlot(ws.id, slot, enabled)
  }

  // Workshop CRM, ERP, and HRMS operations

  // CRM
  fun addWorkshopCustomer(customer: WorkshopCustomer) =
    NandhiRepository.addWorkshopCustomer(customer)

  fun updateWorkshopCustomer(customer: WorkshopCustomer) =
    NandhiRepository.updateWorkshopCustomer(customer)

  fun deleteWorkshopCustomer(customerId: String) =
    NandhiRepository.deleteWorkshopCustomer(customerId)

  fun addServiceReminderLead(lead: ServiceReminderLead) =
    NandhiRepository.addServiceReminderLead(lead)

  fun updateServiceReminderLead(lead: ServiceReminderLead) =
    NandhiRepository.updateServiceReminderLead(lead)

  fun deleteServiceReminderLead(leadId: String) =
    NandhiRepository.deleteServiceReminderLead(leadId)

  fun updateReminderLeadStatus(leadId: String, newStatus: ReminderLeadStatus, notes: String? = null) =
    NandhiRepository.updateReminderLeadStatus(leadId, newStatus, notes)

  fun addCustomerInquiry(inquiry: CustomerInquiryLead) =
    NandhiRepository.addCustomerInquiry(inquiry)

  fun updateCustomerInquiry(inquiry: CustomerInquiryLead) =
    NandhiRepository.updateCustomerInquiry(inquiry)

  fun deleteCustomerInquiry(inquiryId: String) =
    NandhiRepository.deleteCustomerInquiry(inquiryId)

  fun updateInquiryStage(inquiryId: String, newStage: LeadStage, notes: String? = null) =
    NandhiRepository.updateInquiryStage(inquiryId, newStage, notes)

  fun addCustomerFeedback(feedback: CustomerFeedbackRecord) =
    NandhiRepository.addCustomerFeedback(feedback)

  fun replyToCustomerFeedback(feedbackId: String, replyText: String) =
    NandhiRepository.replyToCustomerFeedback(feedbackId, replyText)

  fun mergeCustomers(sourceCustomerId: String, targetCustomerId: String, who: String = "Owner") =
    NandhiRepository.mergeCustomers(sourceCustomerId, targetCustomerId, who)

  fun convertInquiryToBookingOrJobCard(inquiryId: String, workshopId: String, createJobCard: Boolean = true) {
    viewModelScope.launch {
      NandhiRepository.convertInquiryToBookingOrJobCard(inquiryId, workshopId, createJobCard)
    }
  }

  fun autoGenerateServiceReminders(workshopId: String) =
    NandhiRepository.autoGenerateServiceReminders(workshopId)

  fun recordOdometerReading(reading: OdometerReading) =
    NandhiRepository.recordOdometerReading(reading)

  // ERP
  fun addInventoryItem(item: SparePartInventoryItem) =
    NandhiRepository.addInventoryItem(item)

  fun updateInventoryItem(item: SparePartInventoryItem) =
    NandhiRepository.updateInventoryItem(item)

  fun deleteInventoryItem(itemId: String) =
    NandhiRepository.deleteInventoryItem(itemId)

  fun adjustInventoryStock(partId: String, quantityChange: Int) =
    NandhiRepository.adjustInventoryStock(partId, quantityChange)

  fun createJobCard(jobCard: JobCard) =
    NandhiRepository.createJobCard(jobCard)

  fun updateJobCard(jobCard: JobCard) =
    NandhiRepository.updateJobCard(jobCard)

  fun deleteJobCard(jobCardId: String) =
    NandhiRepository.deleteJobCard(jobCardId)

  fun createJobCardFromBooking(booking: Booking, who: String = "Service Advisor") =
    NandhiRepository.createJobCardFromBooking(booking, who)

  fun updateJobCardStage(jobCardId: String, newStage: JobCardStage, reason: String = "", who: String = "Service Advisor") =
    NandhiRepository.updateJobCardStage(jobCardId, newStage, reason, who)

  fun addPartToJobCard(jobCardId: String, partItem: JobCardPartItem, who: String = "Store Keeper"): Boolean =
    NandhiRepository.addPartToJobCard(jobCardId, partItem, who)

  fun updatePartInJobCard(jobCardId: String, partIndex: Int, updatedPart: JobCardPartItem, who: String = "Store Keeper"): Boolean =
    NandhiRepository.updatePartInJobCard(jobCardId, partIndex, updatedPart, who)

  fun removePartFromJobCard(jobCardId: String, partIndex: Int, who: String = "Store Keeper"): Boolean =
    NandhiRepository.removePartFromJobCard(jobCardId, partIndex, who)

  fun flagAdditionalWork(jobCardId: String, notes: String, who: String = "Technician") =
    NandhiRepository.flagAdditionalWork(jobCardId, notes, who)

  fun updateJobCardObservations(jobCardId: String, observations: String) =
    NandhiRepository.updateJobCardObservations(jobCardId, observations)

  fun submitJobCardForQualityCheck(jobCardId: String, who: String = "Technician") =
    NandhiRepository.submitJobCardForQualityCheck(jobCardId, who)

  fun addLaborToJobCard(jobCardId: String, laborItem: JobCardLaborItem) =
    NandhiRepository.addLaborToJobCard(jobCardId, laborItem)

  fun updateLaborInJobCard(jobCardId: String, laborIndex: Int, updatedLabor: JobCardLaborItem): Boolean =
    NandhiRepository.updateLaborInJobCard(jobCardId, laborIndex, updatedLabor)

  fun removeLaborFromJobCard(jobCardId: String, laborIndex: Int): Boolean =
    NandhiRepository.removeLaborFromJobCard(jobCardId, laborIndex)

  fun calculateEstimateTotals(labour: List<JobCardLaborItem>, parts: List<JobCardPartItem>, discount: Int = 0, isInterstate: Boolean = false) =
    NandhiRepository.calculateEstimateTotals(labour, parts, discount, isInterstate)

  fun generateInvoiceFromJobCard(jobCardId: String, customerGstin: String = "", isInterstate: Boolean = false, who: String = "Accountant") =
    NandhiRepository.generateInvoiceFromJobCard(jobCardId, customerGstin, isInterstate, who)

  fun recordPayment(payment: Payment, who: String = "Cashier", userRole: UserRole = UserRole.WORKSHOP_PARTNER, reason: String = "") =
    NandhiRepository.recordPayment(payment, who, userRole, reason)

  fun updateBayAllocation(bayId: String, isOccupied: Boolean, jobCardNo: String?, regNumber: String?, techName: String?, statusNote: String) =
    NandhiRepository.updateBayAllocation(bayId, isOccupied, jobCardNo, regNumber, techName, statusNote)

  fun addWorkshopBay(bay: WorkshopBay) =
    NandhiRepository.addWorkshopBay(bay)

  fun updateWorkshopBay(bay: WorkshopBay) =
    NandhiRepository.updateWorkshopBay(bay)

  fun deleteWorkshopBay(bayId: String) =
    NandhiRepository.deleteWorkshopBay(bayId)

  fun addWorkshopExpense(expense: WorkshopExpense) =
    NandhiRepository.addWorkshopExpense(expense)

  fun updateWorkshopExpense(expense: WorkshopExpense) =
    NandhiRepository.updateWorkshopExpense(expense)

  fun deleteWorkshopExpense(expenseId: String) =
    NandhiRepository.deleteWorkshopExpense(expenseId)

  // HRMS & Permissions (RBAC)
  fun setActiveStaffRole(role: com.example.data.model.EmployeeRole, employeeId: String? = null) =
    NandhiRepository.setActiveStaffRole(role, employeeId)

  fun addEmployee(employee: WorkshopEmployee, who: String = "Owner") =
    NandhiRepository.addEmployee(employee, who)

  fun updateEmployee(employee: WorkshopEmployee, who: String = "Owner") =
    NandhiRepository.updateEmployee(employee, who)

  fun deactivateEmployee(employeeId: String, reassignToEmployeeId: String? = null, who: String = "Owner") =
    NandhiRepository.deactivateEmployee(employeeId, reassignToEmployeeId, who)

  fun reactivateEmployee(employeeId: String, who: String = "Owner") =
    NandhiRepository.reactivateEmployee(employeeId, who)

  fun deleteEmployee(employeeId: String, who: String = "Owner", forceDelete: Boolean = false) =
    NandhiRepository.deleteEmployee(employeeId, who, forceDelete)

  fun updateEmployeeStatus(employeeId: String, status: EmployeeWorkStatus, bay: String? = null) =
    NandhiRepository.updateEmployeeStatus(employeeId, status, bay)

  fun markAttendance(
    employeeId: String,
    status: AttendanceStatus,
    checkIn: String? = null,
    shift: String = "General (9 AM - 6 PM)",
    notes: String? = null
  ) = NandhiRepository.markAttendance(employeeId, status, checkIn, shift, notes)

  fun submitLeaveApplication(application: LeaveApplication) =
    NandhiRepository.submitLeaveApplication(application)

  fun reviewLeaveApplication(
    applicationId: String,
    status: ApprovalStatus,
    reviewedBy: String = "Manager",
    reviewReason: String? = null
  ) = NandhiRepository.reviewLeaveApplication(applicationId, status, reviewedBy, reviewReason)

  // Admin approval actions

  fun approveApprovalRequest(requestId: String) {
    NandhiRepository.approveApprovalRequest(requestId)
  }

  fun rejectApprovalRequest(requestId: String, reason: String) {
    NandhiRepository.rejectApprovalRequest(requestId, reason)
  }

  fun approveWorkshopRegistration(referenceNumber: String) {
    viewModelScope.launch(Dispatchers.IO) {
      val result = NandhiRepository.approveWorkshopRegistration(referenceNumber)
      withContext(Dispatchers.Main) {
        result.fold(
          onSuccess = { wsId ->
            _adminVerificationMessage.value = "Workshop registration $referenceNumber approved! Live account & workshop ($wsId) published to Firebase & Firestore, and activation email queued."
          },
          onFailure = { err ->
            _adminVerificationMessage.value = err.localizedMessage ?: "Failed to approve workshop registration $referenceNumber."
          }
        )
      }
    }
  }

  fun rejectWorkshopRegistration(referenceNumber: String, reason: String) {
    viewModelScope.launch(Dispatchers.IO) {
      val result = NandhiRepository.rejectWorkshopRegistration(referenceNumber, reason)
      withContext(Dispatchers.Main) {
        result.fold(
          onSuccess = {
            _adminVerificationMessage.value = "Workshop registration $referenceNumber rejected. Notification email queued and no live account created."
          },
          onFailure = { err ->
            _adminVerificationMessage.value = err.localizedMessage ?: "Failed to reject workshop registration $referenceNumber."
          }
        )
      }
    }
  }

  fun refreshWorkshopRegistrations() {
    viewModelScope.launch(Dispatchers.IO) {
      NandhiRepository.refreshWorkshopRegistrations()
    }
  }

  // Admin workshop management

  fun addWorkshop(workshop: Workshop) = NandhiRepository.addWorkshop(workshop)
  fun updateWorkshop(workshop: Workshop) = NandhiRepository.updateWorkshop(workshop)
  fun deleteWorkshop(workshopId: String): NandhiRepository.DeleteWorkshopResult = NandhiRepository.deleteWorkshop(workshopId)
  fun toggleWorkshopActive(workshopId: String) = NandhiRepository.toggleWorkshopActive(workshopId)
  fun toggleWorkshopProEnabled(workshopId: String, enabled: Boolean? = null) =
    NandhiRepository.toggleWorkshopProEnabled(workshopId, enabled)
  fun toggleWorkshopShopEnabled(workshopId: String, enabled: Boolean? = null) =
    NandhiRepository.toggleWorkshopShopEnabled(workshopId, enabled)
  fun approveWorkshop(workshopId: String) = NandhiRepository.approveWorkshop(workshopId)
  fun rejectWorkshop(workshopId: String, reason: String) = NandhiRepository.rejectWorkshop(workshopId, reason)

  // Workshop banking details

  fun updateWorkshopBankingDetails(
    workshopId: String,
    banking: WorkshopBankingDetails,
    onResult: ((Boolean, String?) -> Unit)? = null
  ) =
    NandhiRepository.updateWorkshopBankingDetails(workshopId, banking, onResult)

  fun deleteWorkshopBankingDetails(
    workshopId: String,
    onResult: ((Boolean, String?) -> Unit)? = null
  ) =
    NandhiRepository.deleteWorkshopBankingDetails(workshopId, onResult)

  fun requestWithdrawal(workshopId: String, amount: Int): Result<Boolean> =
    NandhiRepository.requestWithdrawal(workshopId, amount)

  fun confirmSettlementWithdrawal(
    withdrawalId: String,
    transactionRef: String,
    adminNote: String? = null
  ): Result<SettlementWithdrawal> =
    NandhiRepository.confirmSettlementWithdrawal(withdrawalId, transactionRef, adminNote)

  fun rejectSettlementWithdrawal(
    withdrawalId: String,
    reason: String
  ): Result<SettlementWithdrawal> =
    NandhiRepository.rejectSettlementWithdrawal(withdrawalId, reason)

  fun creditWallet(amount: Double, source: String, description: String) =
    NandhiRepository.creditWallet(amount, source, description)

  fun debitWallet(amount: Double, description: String): Boolean =
    NandhiRepository.debitWallet(amount, description)

  // Admin workshop service management

  fun adminAddService(workshopId: String, service: WorkshopService) =
    NandhiRepository.adminAddService(workshopId, service)

  fun adminUpdateService(workshopId: String, service: WorkshopService) =
    NandhiRepository.adminUpdateService(workshopId, service)

  fun adminDeleteService(workshopId: String, serviceId: String): NandhiRepository.DeleteServiceResult =
    NandhiRepository.adminDeleteService(workshopId, serviceId)

  fun adminToggleServiceActive(workshopId: String, serviceId: String) =
    NandhiRepository.adminToggleServiceActive(workshopId, serviceId)

  // Vahan vehicle lookup

  fun lookupVahanVehicle(regNumber: String): VahanVehicleDetails =
    NandhiRepository.lookupVahanVehicle(regNumber)

  // Customer booking flow

  fun openWorkshop(workshop: Workshop) {
    // Only customer-approved services with offer services promoted first
    val sanitized = sanitizeWorkshopForCustomer(workshop)
    _selectedWorkshop.value = sanitized
    _draftServices.value = sanitized.services.firstOrNull()?.let { setOf(it) } ?: emptySet()
    navigateTo(Screen.WorkshopDetail)
  }

  fun toggleDraftService(service: WorkshopService) {
    val current = _draftServices.value.toMutableSet()
    if (current.contains(service)) current.remove(service) else current.add(service)
    _draftServices.value = current
  }

  fun startBookingFlow(workshop: Workshop) {
    val sanitized = sanitizeWorkshopForCustomer(workshop)
    _selectedWorkshop.value = sanitized
    if (_draftServices.value.isEmpty()) {
      sanitized.services.firstOrNull()?.let { _draftServices.value = setOf(it) }
    }
    _draftAppliedCoupon.value = null
    navigateTo(Screen.BookingFlow)
  }

  fun setDraftDate(date: String) { _draftDate.value = date }
  fun setDraftTimeSlot(slot: String) { _draftTimeSlot.value = slot }
  fun setDraftIsPickup(pickup: Boolean) { _draftIsPickup.value = pickup }
  fun setDraftPickupAddress(addr: String) { _draftPickupAddress.value = addr }
  fun setDraftNotes(notes: String) { _draftNotes.value = notes }
  fun setDraftPaymentMethod(method: String) { _draftPaymentMethod.value = method }
  fun applyCoupon(coupon: OfferCoupon?) { _draftAppliedCoupon.value = coupon }

  fun startBookingWithService(workshop: Workshop, service: WorkshopService) {
    val sanitized = sanitizeWorkshopForCustomer(workshop)
    _selectedWorkshop.value = sanitized
    val targetService = sanitized.services.find { it.id == service.id || it.name.equals(service.name, ignoreCase = true) } ?: service
    _draftServices.value = setOf(targetService)
    _draftAppliedCoupon.value = null
    navigateTo(Screen.BookingFlow)
  }

  fun applyCouponCodeToDraft(code: String): Result<OfferCoupon> {
    val subtotal = _draftServices.value.sumOf { it.effectivePrice }
    val res = NandhiRepository.resolveCouponCode(code, subtotal, _selectedWorkshop.value?.id)
    res.onSuccess { coupon ->
      _draftAppliedCoupon.value = coupon
    }
    return res
  }

  fun applyCouponCodeToBooking(bookingId: String, code: String): Result<Booking> {
    val res = NandhiRepository.applyCouponToBooking(bookingId, code)
    res.onSuccess { updated ->
      if (_selectedBooking.value?.id == updated.id) {
        _selectedBooking.value = updated
      }
    }
    return res
  }

  fun confirmBooking(): Booking? {
    val workshop = _selectedWorkshop.value ?: return null
    val vehicle = selectedVehicle.value ?: return null
    val services = _draftServices.value.toList()
    if (services.isEmpty()) return null

    val subtotal = services.sumOf { it.effectivePrice }
    val discount = _draftAppliedCoupon.value?.let { coupon ->
      val calc = (subtotal * coupon.discountPercent) / 100
      calc.coerceAtMost(coupon.maxDiscount)
    } ?: 0

    val booking = NandhiRepository.createBooking(
      workshop = workshop,
      vehicle = vehicle,
      selectedServices = services,
      scheduledDate = _draftDate.value,
      timeSlot = _draftTimeSlot.value,
      isPickupRequired = _draftIsPickup.value,
      pickupAddress = _draftPickupAddress.value,
      customerNotes = _draftNotes.value,
      discountAmount = discount,
      paymentMethod = _draftPaymentMethod.value
    )

    _selectedBooking.value = booking
    navigateTo(Screen.BookingDetail)
    return booking
  }

  fun openBookingDetails(booking: Booking) {
    _selectedBooking.value = booking
    navigateTo(Screen.BookingDetail)
  }

  fun isJobCardCompletedAndSaved(bookingId: String): Boolean =
    NandhiRepository.isJobCardCompletedAndSaved(bookingId)

  fun requestOpenJobCardForBooking(bookingId: String) {
    _pendingOpenJobCardForBookingId.value = bookingId
  }

  fun consumePendingJobCardRequest() {
    _pendingOpenJobCardForBookingId.value = null
  }

  fun saveAndVerifyJobCardForBooking(
    bookingId: String,
    odometerKm: Int,
    fuelLevel: String,
    vinNumber: String,
    engineNumber: String,
    serviceAdvisorName: String,
    technicianName: String,
    spareWheelPresent: Boolean,
    toolkitPresent: Boolean,
    floorMatsPresent: Boolean,
    musicSystemPresent: Boolean,
    scratchesReport: String,
    customerComplaints: String
  ): JobCard? {
    val saved = NandhiRepository.saveAndVerifyJobCardForBooking(
      bookingId = bookingId,
      odometerKm = odometerKm,
      fuelLevel = fuelLevel,
      vinNumber = vinNumber,
      engineNumber = engineNumber,
      serviceAdvisorName = serviceAdvisorName,
      technicianName = technicianName,
      spareWheelPresent = spareWheelPresent,
      toolkitPresent = toolkitPresent,
      floorMatsPresent = floorMatsPresent,
      musicSystemPresent = musicSystemPresent,
      scratchesReport = scratchesReport,
      customerComplaints = customerComplaints
    )
    NandhiRepository.bookings.value.find { it.id == bookingId }?.let {
      if (_selectedBooking.value?.id == bookingId) _selectedBooking.value = it
    }
    return saved
  }

  fun advanceSelectedBookingStatus(serviceAdvisorName: String? = null, technicianName: String? = null) {
    val current = _selectedBooking.value ?: return
    val roleName = when (currentRole.value) {
      UserRole.CUSTOMER -> "Customer"
      UserRole.WORKSHOP_PARTNER -> "Workshop"
      UserRole.ADMIN -> "Admin"
    }
    val requireGate = currentRole.value == UserRole.WORKSHOP_PARTNER && current.status == BookingStatus.ACCEPTED
    val updated = NandhiRepository.advanceBookingStatus(
      bookingId = current.id,
      serviceAdvisorName = serviceAdvisorName,
      changedBy = roleName,
      technicianName = technicianName,
      requireJobCardSaved = requireGate
    )
    if (updated != null) {
      _selectedBooking.value = updated
    }
  }

  fun tryAdvanceBookingFromWorkshop(
    bookingId: String,
    serviceAdvisorName: String? = null,
    technicianName: String? = null
  ): Boolean {
    val live = NandhiRepository.bookings.value.find { it.id == bookingId } ?: _selectedBooking.value ?: return false
    if (live.status == BookingStatus.ACCEPTED && !NandhiRepository.isJobCardCompletedAndSaved(live.id)) {
      return false
    }
    val updated = NandhiRepository.advanceBookingStatus(
      bookingId = live.id,
      serviceAdvisorName = serviceAdvisorName,
      changedBy = "Workshop",
      technicianName = technicianName,
      requireJobCardSaved = true
    )
    if (updated != null && _selectedBooking.value?.id == live.id) {
      _selectedBooking.value = updated
    }
    return updated != null && updated.status != live.status
  }

  fun revertSelectedBookingStatus() {
    val current = _selectedBooking.value ?: return
    val roleName = when (currentRole.value) {
      UserRole.CUSTOMER -> "Customer"
      UserRole.WORKSHOP_PARTNER -> "Workshop"
      UserRole.ADMIN -> "Admin"
    }
    val updated = NandhiRepository.revertBookingStatus(current.id, roleName)
    if (updated != null) {
      _selectedBooking.value = updated
    }
  }

  fun revertBookingStatusById(bookingId: String) {
    val updated = NandhiRepository.revertBookingStatus(bookingId, "Workshop")
    if (updated != null && _selectedBooking.value?.id == bookingId) {
      _selectedBooking.value = updated
    }
  }

  fun advanceBookingWithAdvisor(bookingId: String, serviceAdvisorName: String, technicianName: String? = null) {
    val updated = NandhiRepository.advanceBookingStatus(bookingId, serviceAdvisorName, "Workshop", technicianName)
    if (updated != null) {
      _selectedBooking.value = updated
    }
  }

  fun updateBookingCustomerDetails(
    bookingId: String,
    customerName: String,
    customerPhone: String,
    vehicleMake: String,
    vehicleModel: String,
    vehicleRegNumber: String,
    scheduledDate: String,
    scheduledTimeSlot: String,
    customerNotes: String
  ) {
    val updated = NandhiRepository.updateBookingCustomerDetails(
      bookingId = bookingId,
      customerName = customerName,
      customerPhone = customerPhone,
      vehicleMake = vehicleMake,
      vehicleModel = vehicleModel,
      vehicleRegNumber = vehicleRegNumber,
      scheduledDate = scheduledDate,
      scheduledTimeSlot = scheduledTimeSlot,
      customerNotes = customerNotes
    )
    if (updated != null) {
      _selectedBooking.value = updated
    }
  }

  fun sendBroadcastNotification(
    title: String,
    message: String,
    targetAudience: BroadcastAudience,
    category: BroadcastCategory,
    promoCode: String? = null
  ) {
    val id = "bc_${System.currentTimeMillis()}"
    val timestamp = java.text.SimpleDateFormat("dd MMM yyyy, hh:mm a", java.util.Locale.getDefault()).format(java.util.Date())
    val recipientCount = when (targetAudience) {
      BroadcastAudience.ALL_USERS -> 1438
      BroadcastAudience.CUSTOMERS_ONLY -> 1420
      BroadcastAudience.WORKSHOPS_ONLY -> 18
    }
    val item = BroadcastNotification(
      id = id,
      title = title,
      message = message,
      targetAudience = targetAudience,
      category = category,
      senderName = "Kenvira Platform Master",
      timestamp = timestamp,
      promoCode = if (promoCode.isNullOrBlank()) null else promoCode.trim().uppercase(),
      recipientCount = recipientCount
    )
    NandhiRepository.sendBroadcastNotification(item)
  }

  fun payBooking(bookingId: String, paymentMode: String = "UPI (Google Pay / PhonePe)", transactionRef: String? = null) {
    val updated = NandhiRepository.recordBookingPayment(bookingId, paymentMode, transactionRef)
    if (updated != null) {
      _selectedBooking.value = updated
    }
  }

  fun cancelBooking(bookingId: String) {
    NandhiRepository.cancelBooking(bookingId)
    _selectedBooking.value?.let {
      if (it.id == bookingId) {
        _selectedBooking.value = it.copy(status = BookingStatus.CANCELLED)
      }
    }
  }

  fun cancelBookingWithRemarks(bookingId: String, remarks: String) {
    NandhiRepository.cancelBooking(bookingId, reason = remarks, enableWorkshopRevertWindow = true)
    NandhiRepository.bookings.value.find { it.id == bookingId }?.let { updated ->
      if (_selectedBooking.value?.id == bookingId) {
        _selectedBooking.value = updated
      }
    }
  }

  fun revertRecentCancellation(bookingId: String) {
    val restored = NandhiRepository.revertRecentCancellation(bookingId)
    if (restored != null && _selectedBooking.value?.id == bookingId) {
      _selectedBooking.value = restored
    }
  }

  fun dismissRecentCancellationBanner() {
    NandhiRepository.dismissRecentCancellationBanner()
  }

  fun updateCustomerBookingDetails(
    bookingId: String,
    customerName: String,
    customerPhone: String,
    vehicleMake: String,
    vehicleModel: String,
    vehicleRegNumber: String,
    scheduledDate: String,
    scheduledTimeSlot: String,
    isPickupRequired: Boolean,
    pickupAddress: String,
    customerNotes: String
  ) {
    val updated = NandhiRepository.updateCustomerBookingDetails(
      bookingId = bookingId,
      customerName = customerName,
      customerPhone = customerPhone,
      vehicleMake = vehicleMake,
      vehicleModel = vehicleModel,
      vehicleRegNumber = vehicleRegNumber,
      scheduledDate = scheduledDate,
      scheduledTimeSlot = scheduledTimeSlot,
      isPickupRequired = isPickupRequired,
      pickupAddress = pickupAddress,
      customerNotes = customerNotes
    )
    if (updated != null && _selectedBooking.value?.id == bookingId) {
      _selectedBooking.value = updated
    }
  }

  // Filter setters
  fun setSearchQuery(q: String) { _searchQuery.value = q }
  fun selectCategory(catId: String?) {
    _selectedCategoryId.value = if (_selectedCategoryId.value == catId) null else catId
  }
  fun setSortBy(sort: String) { _sortBy.value = sort }
  fun toggleOpenNow() { _openNowOnly.value = !_openNowOnly.value }
  fun toggleMapView() { _isMapView.value = !_isMapView.value }
  fun openMapExplore() {
    _isMapView.value = true
    navigateTo(Screen.WorkshopExplore)
  }

  // Dialog Controls
  fun openEmergencyDialog(open: Boolean) { _showEmergencyDialog.value = open }
  fun openLocationDialog(open: Boolean) { _showLocationDialog.value = open }
  fun openAddVehicleDialog(open: Boolean) { _showAddVehicleDialog.value = open }
  fun openRateDialog(booking: Booking?) { _reviewingBooking.value = booking }
  fun openInvoiceDialog(invoice: Invoice?) { _viewingInvoice.value = invoice }
  fun openAddReminderDialog(open: Boolean) { _showAddReminderDialog.value = open }

  fun addVehicle(vehicle: Vehicle) = NandhiRepository.addVehicle(vehicle)
  fun updateVehicle(vehicle: Vehicle) = NandhiRepository.updateVehicle(vehicle)
  fun selectVehicle(id: String) = NandhiRepository.setSelectedVehicle(id)
  fun removeVehicle(id: String) = NandhiRepository.removeVehicle(id)
  fun setLocation(loc: String) = NandhiRepository.setLocation(loc)
  fun updateUserCoordinates(latitude: Double, longitude: Double, label: String? = null) =
    NandhiRepository.updateUserCoordinates(latitude, longitude, label)

  fun updateCustomerProfile(
    name: String,
    phone: String,
    email: String,
    onResult: (Result<User>) -> Unit = {}
  ) {
    viewModelScope.launch {
      val result = NandhiRepository.updateCustomerProfile(name, phone, email)
      result.onSuccess { updatedUser ->
        withContext(Dispatchers.IO) {
          val existingEntity = userDao.getUserById(updatedUser.id)
          if (existingEntity != null) {
            userDao.updateUser(
              existingEntity.copy(
                name = updatedUser.name,
                phone = updatedUser.phone,
                email = updatedUser.email
              )
            )
          } else {
            userDao.insertUser(
              UserEntity(
                id = updatedUser.id,
                email = updatedUser.email,
                name = updatedUser.name,
                phone = updatedUser.phone,
                role = updatedUser.role,
                workshopId = updatedUser.workshopId,
                permissions = "VIEW_WORKSHOPS,BOOK_SERVICE,MANAGE_GARAGE,SUBMIT_REVIEW",
                isDarkMode = _isDarkMode.value
              )
            )
          }
        }
        val sel = _selectedBooking.value
        if (sel != null) {
          NandhiRepository.bookings.value.find { it.id == sel.id }?.let {
            _selectedBooking.value = it
          }
        }
      }
      onResult(result)
    }
  }

  fun scratchCard(id: String) = NandhiRepository.scratchCard(id)
  fun dismissReminder(id: String) = NandhiRepository.dismissReminder(id)
  fun addReminder(reminder: MaintenanceReminder) = NandhiRepository.addReminder(reminder)

  fun submitReview(quality: Int, clean: Int, behavior: Int, price: Int, comment: String) {
    val b = _reviewingBooking.value ?: return
    NandhiRepository.submitReview(
      bookingId = b.id,
      workshopId = b.workshopId,
      ratingQuality = quality,
      ratingCleanliness = clean,
      ratingBehaviour = behavior,
      ratingPrice = price,
      comment = comment
    )
    _reviewingBooking.value = null
  }

  // Garage management helpers
  fun observeEstimates(jobCardId: String) = NandhiRepository.observeEstimates(jobCardId)
  fun observePayments(invoiceId: String) = NandhiRepository.observePayments(invoiceId)
  fun observeStockMovements(partId: String) = NandhiRepository.observeStockMovements(partId)
  fun observeSuppliers(workshopId: String) = NandhiRepository.observeSuppliers(workshopId)
  fun observePurchaseOrders(workshopId: String) = NandhiRepository.observePurchaseOrders(workshopId)
  fun observeGoodsReceipts(workshopId: String) = NandhiRepository.observeGoodsReceipts(workshopId)
  fun observeSupplierPayments(workshopId: String) = NandhiRepository.observeSupplierPayments(workshopId)
  fun observeAuditEvents(entityId: String? = null) = NandhiRepository.observeAuditEvents(entityId)

  fun saveEstimate(estimate: com.example.data.model.Estimate, who: String = "Service Advisor") = NandhiRepository.saveEstimate(estimate, who)
  fun recordStockMovement(movement: com.example.data.model.StockMovement) = NandhiRepository.recordStockMovement(movement)
  fun addSupplier(supplier: com.example.data.model.Supplier) = NandhiRepository.addSupplier(supplier)
  fun updateSupplier(supplier: com.example.data.model.Supplier) = NandhiRepository.updateSupplier(supplier)
  fun deleteSupplier(supplierId: String) = NandhiRepository.deleteSupplier(supplierId)
  fun createPurchaseOrder(po: com.example.data.model.PurchaseOrder) = NandhiRepository.createPurchaseOrder(po)
  fun updatePurchaseOrder(po: com.example.data.model.PurchaseOrder) = NandhiRepository.updatePurchaseOrder(po)
  fun deletePurchaseOrder(poId: String) = NandhiRepository.deletePurchaseOrder(poId)
  fun recordGoodsReceipt(grn: com.example.data.model.GoodsReceipt, invoiceNumber: String = "", invoiceAmount: Int = 0) =
    NandhiRepository.recordGoodsReceipt(grn, invoiceNumber = invoiceNumber, invoiceAmount = invoiceAmount)
  fun recordSupplierPayment(sp: com.example.data.model.SupplierPayment) = NandhiRepository.recordSupplierPayment(sp)
  fun cancelInvoice(invoiceNumber: String, reason: String) = NandhiRepository.cancelInvoice(invoiceNumber, reason)
  fun recordAuditEvent(event: com.example.data.model.AuditEvent) = NandhiRepository.recordAuditEvent(event)

  fun recordPurchaseReturn(supplierId: String, partId: String, returnQty: Int, reason: String, who: String = "Inventory Manager") =
    NandhiRepository.recordPurchaseReturn(supplierId, partId, returnQty, reason, who)

  fun recordSupplierBill(supplierId: String, invoiceNumber: String, billAmount: Int, notes: String = "", who: String = "Accounts") =
    NandhiRepository.recordSupplierBill(supplierId, invoiceNumber, billAmount, notes, who)

  fun updateExpenseApproval(expenseId: String, isApproved: Boolean, approvedBy: String, reason: String? = null) =
    NandhiRepository.updateExpenseApproval(expenseId, isApproved, approvedBy, reason)

  fun recordStockAdjustment(partId: String, delta: Int, reason: String, who: String = "Workshop Manager") {
    val movement = com.example.data.model.StockMovement(
      id = "sm_adj_${System.currentTimeMillis()}",
      partId = partId,
      type = com.example.data.model.StockMovementType.ADJUSTMENT,
      qty = delta,
      reason = reason,
      doneBy = who
    )
    NandhiRepository.recordStockMovement(movement, who)
  }

  // Vehicle diagnostics and chat state
  private val _aiDiagnosticState = MutableStateFlow<AiDiagnosticUiState>(AiDiagnosticUiState.Idle)
  val aiDiagnosticState: StateFlow<AiDiagnosticUiState> = _aiDiagnosticState.asStateFlow()

  private val _chatMessages = MutableStateFlow<List<com.example.ai.AiChatMessage>>(
    listOf(
      com.example.ai.AiChatMessage(
        sender = "gemini",
        text = "Hello! I am your Nandhi AI Technical Advisor powered by Gemini. You can describe any vehicle symptom, warning light, weird noise, or ask for maintenance advice."
      )
    )
  )
  val chatMessages: StateFlow<List<com.example.ai.AiChatMessage>> = _chatMessages.asStateFlow()

  private val _isAiThinking = MutableStateFlow(false)
  val isAiThinking: StateFlow<Boolean> = _isAiThinking.asStateFlow()

  fun runVehicleDiagnostic(symptoms: String, photo: android.graphics.Bitmap? = null) {
    if (symptoms.isBlank() && photo == null) return
    viewModelScope.launch {
      _aiDiagnosticState.value = AiDiagnosticUiState.Loading
      try {
        val vehicle = selectedVehicle.value
        val vInfo = if (vehicle != null) {
          "${vehicle.make} ${vehicle.model} (${vehicle.year}, ${vehicle.fuelType}, Reg: ${vehicle.regNumber})"
        } else {
          "Indian Passenger Vehicle (Hatchback/Sedan/SUV)"
        }
        val report = com.example.ai.NandhiGeminiManager.diagnoseVehicleIssue(vInfo, symptoms, photo)
        _aiDiagnosticState.value = AiDiagnosticUiState.Success(report)
      } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
      } catch (e: Throwable) {
        Log.w("NandhiViewModel", "Gemini diagnostic remote call failed/timed out: ${e.message}. Using intelligent diagnostic model.")
        val vehicle = selectedVehicle.value
        val vInfo = if (vehicle != null) "${vehicle.make} ${vehicle.model}" else "Vehicle"
        val fallbackReport = generateFallbackDiagnosticReport(vInfo, symptoms)
        _aiDiagnosticState.value = AiDiagnosticUiState.Success(fallbackReport)
      }
    }
  }

  private fun generateFallbackDiagnosticReport(vehicleInfo: String, symptoms: String): com.example.ai.VehicleDiagnosticReport {
    val sym = symptoms.lowercase()
    val isBrake = sym.contains("brake") || sym.contains("pedal") || sym.contains("stopping")
    val isTyre = sym.contains("tyre") || sym.contains("tire") || sym.contains("vibration") || sym.contains("alignment")
    val isEngine = sym.contains("engine") || sym.contains("smoke") || sym.contains("oil") || sym.contains("start") || sym.contains("battery")
    val isAc = sym.contains("ac") || sym.contains("cooling") || sym.contains("air")

    return when {
      isBrake -> com.example.ai.VehicleDiagnosticReport(
        symptomSummary = "Brake system performance check for $vehicleInfo: $symptoms",
        primaryIssue = "Worn Brake Pads or Rotor Runout",
        severity = "HIGH",
        rootCauses = listOf("Worn friction material", "Low brake fluid level", "Brake caliper guide pin stiffness"),
        estimatedCostMin = 1200,
        estimatedCostMax = 3500,
        recommendedServiceCategory = "Brake & Safety Inspection",
        categoryId = "cat_mech",
        safeToDrive = false,
        immediateActionAdvice = "Avoid high-speed driving. Inspect brake fluid reservoir and schedule immediate caliper inspection.",
        technicianNotes = listOf("Inspect front & rear brake pad thickness", "Measure rotor thickness with micrometer", "Check DOT4 brake fluid moisture content")
      )
      isTyre -> com.example.ai.VehicleDiagnosticReport(
        symptomSummary = "Tyre, steering or balance anomaly for $vehicleInfo: $symptoms",
        primaryIssue = "Wheel Misalignment or Imbalanced Tread",
        severity = "MEDIUM",
        rootCauses = listOf("Uneven tire wear", "Camber / Toe angle drift", "Wheel rim weight displacement"),
        estimatedCostMin = 650,
        estimatedCostMax = 1800,
        recommendedServiceCategory = "3D Wheel Alignment & Balancing",
        categoryId = "cat_tyres",
        safeToDrive = true,
        immediateActionAdvice = "Maintain recommended tyre pressure and have computerized 3D laser alignment performed.",
        technicianNotes = listOf("Mount vehicle on 3D laser aligner", "Inspect tread depth across 3 zones", "Check tie rod ends and ball joints")
      )
      isAc -> com.example.ai.VehicleDiagnosticReport(
        symptomSummary = "Cabin HVAC & climate cooling issue for $vehicleInfo: $symptoms",
        primaryIssue = "Low Refrigerant Gas or Clogged Cabin Filter",
        severity = "LOW",
        rootCauses = listOf("Clogged pollen filter", "Condenser fin dirt accumulation", "Slow R134a refrigerant leak"),
        estimatedCostMin = 850,
        estimatedCostMax = 2400,
        recommendedServiceCategory = "AC Disinfection & Gas Topup",
        categoryId = "cat_wash",
        safeToDrive = true,
        immediateActionAdvice = "Clean cabin filter and check for refrigerant gas leakage in evaporator core.",
        technicianNotes = listOf("Pressure test AC manifold lines", "Inspect compressor clutch engagement", "Replace activated carbon cabin air filter")
      )
      else -> com.example.ai.VehicleDiagnosticReport(
        symptomSummary = symptoms.ifBlank { "Periodic vehicle health assessment for $vehicleInfo" },
        primaryIssue = "General Powertrain & Sensor Calibration Check",
        severity = "MEDIUM",
        rootCauses = listOf("Periodic service interval due", "Sensor calibration drift", "Fluid degradation"),
        estimatedCostMin = 1500,
        estimatedCostMax = 4200,
        recommendedServiceCategory = "General Periodic Service",
        categoryId = "cat_mech",
        safeToDrive = true,
        immediateActionAdvice = "Schedule comprehensive 40-point vehicle inspection at an authorized Nandhi partner workshop.",
        technicianNotes = listOf("Scan OBD2 diagnostic trouble codes", "Inspect engine oil, coolant, and transmission fluid", "Verify battery health and alternator voltage")
      )
    }
  }

  fun clearAiDiagnosis() {
    _aiDiagnosticState.value = AiDiagnosticUiState.Idle
  }

  fun sendAiChatMessage(userQuestion: String) {
    if (userQuestion.isBlank()) return
    val userMsg = com.example.ai.AiChatMessage(sender = "user", text = userQuestion.trim())
    val updatedList = _chatMessages.value + userMsg
    _chatMessages.value = updatedList
    _isAiThinking.value = true

    viewModelScope.launch {
      val aiMsgId = java.util.UUID.randomUUID().toString()
      val initialAiMsg = com.example.ai.AiChatMessage(id = aiMsgId, sender = "gemini", text = "", isStreaming = true)
      _chatMessages.value = _chatMessages.value + initialAiMsg

      val accumulated = java.lang.StringBuilder()
      try {
        val vehicle = selectedVehicle.value
        val vInfo = if (vehicle != null) "${vehicle.make} ${vehicle.model} (${vehicle.year})" else "Car Owner"
        com.example.ai.NandhiGeminiManager.streamAutomotiveChat(vInfo, updatedList, userQuestion).collect { chunk ->
          accumulated.append(chunk)
          _chatMessages.value = _chatMessages.value.map { msg ->
            if (msg.id == aiMsgId) msg.copy(text = accumulated.toString(), isStreaming = true) else msg
          }
        }
        _chatMessages.value = _chatMessages.value.map { msg ->
          if (msg.id == aiMsgId) msg.copy(text = accumulated.toString(), isStreaming = false) else msg
        }
      } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
        _chatMessages.value = _chatMessages.value.map { msg ->
          if (msg.id == aiMsgId) msg.copy(text = accumulated.toString().ifEmpty { "Response timed out. Please try again." }, isStreaming = false) else msg
        }
      } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e("NandhiViewModel", "Chat streaming failed", e)
        _chatMessages.value = _chatMessages.value.map { msg ->
          if (msg.id == aiMsgId) msg.copy(text = "AI communication error: ${e.localizedMessage ?: "Please retry"}", isStreaming = false) else msg
        }
      } finally {
        _isAiThinking.value = false
      }
    }
  }

  // Shop payment verification callbacks
  private val _isVerifyingShopPayment = MutableStateFlow(false)
  val isVerifyingShopPayment: StateFlow<Boolean> = _isVerifyingShopPayment.asStateFlow()

  fun handleShopPaymentSuccess(
    shopOrderId: String,
    orderNumber: String,
    amount: Double,
    razorpayOrderId: String,
    razorpayPaymentId: String,
    razorpaySignature: String
  ) {
    viewModelScope.launch {
      _isVerifyingShopPayment.value = true
      val res = com.example.data.repository.ShopRepository.verifyShopPayment(
        shopOrderId = shopOrderId,
        razorpayOrderId = razorpayOrderId,
        razorpayPaymentId = razorpayPaymentId,
        razorpaySignature = razorpaySignature
      )
      _isVerifyingShopPayment.value = false
      res.fold(
        onSuccess = {
          navigateTo(Screen.ShopPaymentSuccess(shopOrderId = shopOrderId, orderNumber = orderNumber, amount = amount))
        },
        onFailure = { err ->
          navigateTo(
            Screen.ShopPaymentFailure(
              shopOrderId = shopOrderId,
              errorMessage = err.localizedMessage ?: "Payment verification failed on server."
            )
          )
        }
      )
    }
  }

  fun handleShopPaymentFailure(shopOrderId: String?, message: String) {
    val oid = shopOrderId ?: return
    navigateTo(Screen.ShopPaymentFailure(shopOrderId = oid, errorMessage = message))
  }
}

sealed interface AiDiagnosticUiState {
  data object Idle : AiDiagnosticUiState
  data object Loading : AiDiagnosticUiState
  data class Success(val report: com.example.ai.VehicleDiagnosticReport) : AiDiagnosticUiState
  data class Error(val message: String) : AiDiagnosticUiState
}

