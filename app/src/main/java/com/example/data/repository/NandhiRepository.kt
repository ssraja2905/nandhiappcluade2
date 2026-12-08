package com.example.data.repository

import android.app.Activity
import android.content.Context
import android.util.Log
import com.example.R
import com.example.data.model.*
import com.google.android.gms.tasks.Task
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.OAuthProvider
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.UserProfileChangeRequest
import java.security.SecureRandom
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.storage.FirebaseStorage
import android.net.Uri
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.Calendar
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private suspend fun <T> Task<T>.awaitTask(): T = suspendCancellableCoroutine { continuation ->
  addOnSuccessListener { result ->
    if (continuation.isActive) continuation.resume(result)
  }
  addOnFailureListener { exception ->
    if (continuation.isActive) continuation.resumeWithException(exception)
  }
  addOnCanceledListener {
    if (continuation.isActive) continuation.cancel()
  }
}

enum class CloudSyncStatus {
  IDLE,
  SYNCING,
  LIVE,
  ERROR
}

data class RecentCancellationRecord(
  val bookingId: String,
  val bookingNumber: String,
  val previousStatus: BookingStatus,
  val previousTimeline: List<BookingTimelineItem>,
  val previousStatusHistory: List<StatusHistoryItem>,
  val remarks: String,
  val expiresAtMs: Long
)

data class AdminAccountRecord(
  val uid: String,
  val email: String,
  val name: String,
  val phone: String = "",
  val isRootAdmin: Boolean = false,
  val canCreateAdmins: Boolean = false,
  val isActive: Boolean = true,
  val createdByEmail: String = ""
)

object NandhiRepository {

  private const val TAG = "NandhiRepository"
  val ROOT_ADMIN_EMAILS = setOf(
    "ssraja2905@gmail.com",
    "nandhiapp@gmail.com",
    "support@nandhiapp.com"
  )

  fun isRootAdminEmail(email: String?): Boolean {
    return email?.trim()?.lowercase() in ROOT_ADMIN_EMAILS
  }
  private var firestoreDb: FirebaseFirestore? = null
  private var appPrefs: android.content.SharedPreferences? = null
  private val localProfileOverrides = mutableMapOf<String, Triple<String, String, String>>()
  var firestoreDatabaseId: String? = null
    private set

  var dataService: com.example.data.firestore.NandhiFirestoreDataService? = null
    private set

  internal var autoSeedOnPartnerLogin: Boolean = true

  private val _cloudSyncStatus = MutableStateFlow(CloudSyncStatus.IDLE)
  val cloudSyncStatus: StateFlow<CloudSyncStatus> = _cloudSyncStatus.asStateFlow()

  private val _lastCloudError = MutableStateFlow<String?>(null)
  val lastCloudError: StateFlow<String?> = _lastCloudError.asStateFlow()

  private val functions: FirebaseFunctions by lazy { FirebaseFunctions.getInstance() }
  private val storage: FirebaseStorage by lazy { FirebaseStorage.getInstance() }

  private val _platformUpiId = MutableStateFlow(com.example.BuildConfig.PLATFORM_UPI_ID)
  val platformUpiId: StateFlow<String> = _platformUpiId.asStateFlow()

  private val activeSnapshotListeners = mutableListOf<ListenerRegistration>()

  fun setFirestoreForTesting(
    db: FirebaseFirestore?,
    databaseId: String = "",
    autoSeedWorkspace: Boolean = false
  ) {
    firestoreDatabaseId = databaseId.takeIf { it.isNotBlank() }
    firestoreDb = db
    dataService = db?.let {
      val authInstance = firebaseAuth
      if (authInstance != null) {
        com.example.data.firestore.NandhiFirestoreDataService(db = it, auth = authInstance)
      } else {
        com.example.data.firestore.NandhiFirestoreDataService(db = it)
      }
    }
    autoSeedOnPartnerLogin = autoSeedWorkspace
    if (db == null) {
      stopAllFirestoreListeners()
      _cloudSyncStatus.value = CloudSyncStatus.IDLE
      _lastCloudError.value = null
    }
  }

  private fun handleFirestoreError(error: Throwable?, operation: String, path: String) {
    val msg = error?.message ?: "Unknown Firestore error"
    _lastCloudError.value = "$operation ($path): $msg"
    _cloudSyncStatus.value = CloudSyncStatus.ERROR
    try {
      Log.e(
        "FirestoreError",
        "{\"operation\":\"$operation\",\"path\":\"$path\",\"error\":\"${msg.replace("\"", "'")}\"}"
      )
    } catch (_: Throwable) {}
  }

  fun clearLastCloudError() {
    _lastCloudError.value = null
  }

  private fun resolveActiveWorkshopId(candidate: String?): String {
    val active = _partnerWorkshopId.value.trim().ifBlank {
      _authSession.value.currentUser?.workshopId?.trim().orEmpty()
    }
    val cleanCandidate = candidate?.trim().orEmpty()
    return when {
      cleanCandidate.isBlank() -> active.ifBlank { "ws_1" }
      cleanCandidate == "ws_1" && active.isNotBlank() && active != "ws_1" -> active
      else -> cleanCandidate
    }
  }

  private fun persistDoc(
    collection: String,
    docId: String,
    data: Map<String, Any>,
    merge: Boolean = true
  ) {
    val db = firestoreDb ?: return
    if (docId.isBlank()) return
    val auth = firebaseAuth
    if (auth != null && auth.currentUser == null) return
    try {
      val ref = db.collection(collection).document(docId)
      val task = if (merge) ref.set(data, SetOptions.merge()) else ref.set(data)
      task
        .addOnSuccessListener {
          _cloudSyncStatus.value = CloudSyncStatus.LIVE
          if (_lastCloudError.value?.contains("$collection/$docId") == true) {
            _lastCloudError.value = null
          }
        }
        .addOnFailureListener { e ->
          handleFirestoreError(e, "write", "$collection/$docId")
        }
    } catch (e: Exception) {
      handleFirestoreError(e, "write", "$collection/$docId")
    }
  }

  private fun persistWorkshopPatch(
    workshopId: String,
    patch: Map<String, Any>,
    onResult: ((Boolean, String?) -> Unit)? = null
  ) {
    val targetId = resolveActiveWorkshopId(workshopId)
    val db = firestoreDb
    val fbUser = firebaseAuth?.currentUser
    if (db == null || (firebaseAuth != null && fbUser == null)) {
      onResult?.invoke(true, null)
      return
    }
    if (targetId.isBlank()) {
      onResult?.invoke(false, "Workshop ID is missing.")
      return
    }
    val ref = db.collection("workshops").document(targetId)
    fun attemptWrite(retriedToken: Boolean) {
      ref.update(patch)
        .addOnSuccessListener {
          _cloudSyncStatus.value = CloudSyncStatus.LIVE
          _lastCloudError.value = null
          onResult?.invoke(true, null)
        }
        .addOnFailureListener { e ->
          val code = (e as? com.google.firebase.firestore.FirebaseFirestoreException)?.code
          if (code == com.google.firebase.firestore.FirebaseFirestoreException.Code.NOT_FOUND) {
            ref.set(patch, SetOptions.merge())
              .addOnSuccessListener {
                _cloudSyncStatus.value = CloudSyncStatus.LIVE
                _lastCloudError.value = null
                onResult?.invoke(true, null)
              }
              .addOnFailureListener { setErr ->
                handleFirestoreError(setErr, "write", "workshops/$targetId")
                onResult?.invoke(false, setErr.localizedMessage ?: "Failed to save workshop update to cloud.")
              }
          } else if (!retriedToken && fbUser != null && code == com.google.firebase.firestore.FirebaseFirestoreException.Code.PERMISSION_DENIED) {
            // Force refresh Firebase ID token in case custom claims (role/workshopId/partnerApproved) were updated on server
            fbUser.getIdToken(true)
              .addOnSuccessListener { attemptWrite(retriedToken = true) }
              .addOnFailureListener {
                handleFirestoreError(e, "write", "workshops/$targetId")
                onResult?.invoke(false, e.localizedMessage ?: "Permission denied updating workshop on cloud.")
              }
          } else {
            handleFirestoreError(e, "write", "workshops/$targetId")
            onResult?.invoke(false, e.localizedMessage ?: "Failed to sync workshop update to cloud.")
          }
        }
    }
    try {
      attemptWrite(retriedToken = false)
    } catch (e: Exception) {
      handleFirestoreError(e, "write", "workshops/$targetId")
      onResult?.invoke(false, e.localizedMessage ?: "Failed to sync workshop update to cloud.")
    }
  }

  private fun deleteDoc(collection: String, docId: String) {
    val db = firestoreDb ?: return
    if (docId.isBlank()) return
    val auth = firebaseAuth
    if (auth != null && auth.currentUser == null) return
    try {
      db.collection(collection).document(docId).delete()
        .addOnFailureListener { e ->
          handleFirestoreError(e, "delete", "$collection/$docId")
        }
    } catch (e: Exception) {
      handleFirestoreError(e, "delete", "$collection/$docId")
    }
  }

  private fun persistWorkshopAndServices(workshop: Workshop) {
    val fullMap = workshop.toFirestoreMap().toMutableMap()
    if (_authSession.value.currentUser?.role != UserRole.ADMIN) {
      // Never touch admin-guarded fields from partner writes so Firestore security rules always permit the update
      listOf(
        "isVerified", "rating", "reviewCount", "approvalStatus",
        "ownerUserId", "unsettledEarnings", "isProEnabled", "isShopEnabled", "isGstVerified"
      ).forEach { fullMap.remove(it) }
    }
    persistDoc("workshops", workshop.id, fullMap)
    val db = firestoreDb ?: return
    val auth = firebaseAuth
    if (auth != null && auth.currentUser == null) return
    workshop.services.forEach { svc ->
      try {
        db.collection("workshops").document(workshop.id)
          .collection("services").document(svc.id)
          .set(svc.toFirestoreMap(), SetOptions.merge())
          .addOnFailureListener { e ->
            handleFirestoreError(e, "write", "workshops/${workshop.id}/services/${svc.id}")
          }
      } catch (e: Exception) {
        handleFirestoreError(e, "write", "workshops/${workshop.id}/services/${svc.id}")
      }
    }
  }

  private fun <T> attachCollectionListener(
    query: com.google.firebase.firestore.Query,
    tag: String,
    mapper: (com.google.firebase.firestore.DocumentSnapshot) -> T?,
    onUpdate: (List<T>, Boolean) -> Unit
  ) {
    val reg = query.addSnapshotListener { snapshot, error ->
      if (error != null) {
        handleFirestoreError(error, "listen", tag)
        return@addSnapshotListener
      }
      if (snapshot == null) return@addSnapshotListener
      val parsed = snapshot.documents.mapNotNull { doc ->
        try {
          mapper(doc)
        } catch (e: Exception) {
          try { Log.w(TAG, "Failed parsing $tag doc ${doc.id}: ${e.message}") } catch (_: Throwable) {}
          null
        }
      }
      _cloudSyncStatus.value = CloudSyncStatus.LIVE
      if (_lastCloudError.value?.startsWith("listen ($tag)") == true) {
        _lastCloudError.value = null
      }
      onUpdate(parsed, snapshot.metadata.isFromCache)
    }
    activeSnapshotListeners.add(reg)
  }

  fun initializeFirestore(context: Context) {
    try {
      ShopRepository.initialize(context)
      appPrefs = context.applicationContext.getSharedPreferences("nandhi_profile_sync_prefs", Context.MODE_PRIVATE)
      val savedDismissed = appPrefs?.getStringSet("dismissed_broadcast_ids", emptySet())?.toSet() ?: emptySet()
      if (savedDismissed.isNotEmpty()) {
        _dismissedBroadcastIds.value = savedDismissed
      }
      val savedVerifiedJc = appPrefs?.getStringSet("verified_jobcard_booking_ids", emptySet())?.toSet() ?: emptySet()
      if (savedVerifiedJc.isNotEmpty()) {
        _verifiedJobCardBookingIds.value = savedVerifiedJc
      }
      _workshops.value = applyLocalWorkshopOverrides(_workshops.value)
      val databaseId = context.getString(R.string.firestore_database_id).trim()
      require(databaseId.isNotEmpty()) { "Missing R.string.firestore_database_id resource" }
      firestoreDatabaseId = databaseId
      val db = FirebaseFirestore.getInstance(databaseId)
      firestoreDb = db
      dataService = com.example.data.firestore.NandhiFirestoreDataService(
        db = db,
        auth = firebaseAuth ?: com.google.firebase.auth.FirebaseAuth.getInstance()
      )
      ShopRepository.initialize(context, db)
      Log.d(TAG, "Firebase Firestore initialized successfully with database ID: $databaseId")

      // Remote platform config: fetch dynamic platform UPI ID from Firestore config/platform
      CoroutineScope(Dispatchers.IO).launch {
        try {
          val cfgDoc = db.collection("config").document("platform").get().awaitTask()
          if (cfgDoc.exists()) {
            val remoteUpi = cfgDoc.getString("platformUpiId")
            if (!remoteUpi.isNullOrBlank()) {
              _platformUpiId.value = remoteUpi
              Log.d(TAG, "Loaded remote platform UPI handle: $remoteUpi")
            }
          }
        } catch (e: Exception) {
          Log.w(TAG, "Using default platform UPI from BuildConfig: ${e.message}")
        }
      }

      // Restore persisted session from Firebase Auth and Firestore if available
      CoroutineScope(Dispatchers.IO).launch {
        restoreSession()
      }
    } catch (e: Exception) {
      Log.e(TAG, "Error initializing Firebase Firestore: ${e.message}", e)
    }
  }

  private suspend fun seedWorkshopDefaultsIfUnseeded(db: FirebaseFirestore, workshopId: String) {
    try {
      val seedRef = db.collection("workshops").document(workshopId)
        .collection("counters").document("cloudSeeded_v1")
      val marker = seedRef.get().awaitTask()
      if (marker.exists()) return
      syncAllLocalWorkspaceToCloud(workshopId)
      seedRef.set(
        mapOf(
          "seeded" to true,
          "seededAt" to FieldValue.serverTimestamp()
        ),
        SetOptions.merge()
      ).awaitTask()
    } catch (e: Exception) {
      Log.w(TAG, "Skipping initial workspace seed check for $workshopId: ${e.message}")
    }
  }

  suspend fun syncAllLocalWorkspaceToCloud(workshopId: String) {
    val db = firestoreDb ?: return
    val currentUid = firebaseAuth?.currentUser?.uid ?: return
    try {
      _workshops.value.filter { it.id == workshopId }.forEach { ws ->
        val effectiveWs = if (ws.ownerUserId.isBlank()) ws.copy(ownerUserId = currentUid) else ws
        persistWorkshopAndServices(effectiveWs)
      }
      _workshopCustomers.value.filter { it.workshopId == workshopId }.forEach {
        persistDoc("workshopCustomers", it.id, it.toFirestoreMap())
      }
      _serviceReminderLeads.value.filter { it.workshopId == workshopId }.forEach {
        persistDoc("serviceReminderLeads", it.id, it.toFirestoreMap())
      }
      _customerInquiries.value.filter { it.workshopId == workshopId }.forEach {
        persistDoc("customerInquiries", it.id, it.toFirestoreMap())
      }
      _customerFeedbacks.value.filter { it.workshopId == workshopId }.forEach {
        persistDoc("customerFeedbacks", it.id, it.toFirestoreMap())
      }
      _workshopBays.value.filter { it.workshopId == workshopId }.forEach {
        persistDoc("workshopBays", it.id, it.toFirestoreMap())
      }
      _inventoryItems.value.filter { it.workshopId == workshopId }.forEach {
        persistDoc("inventoryItems", it.id, it.toFirestoreMap())
      }
      _suppliers.value.filter { it.workshopId == workshopId }.forEach {
        persistDoc("suppliers", it.id, it.toFirestoreMap())
      }
      _purchaseOrders.value.filter { it.workshopId == workshopId }.forEach {
        persistDoc("purchaseOrders", it.id, it.toFirestoreMap())
      }
      _goodsReceipts.value.filter { it.workshopId == workshopId }.forEach {
        persistDoc("goodsReceipts", it.id, it.toFirestoreMap())
      }
      _supplierPayments.value.filter { it.workshopId == workshopId }.forEach {
        persistDoc("supplierPayments", it.id, it.toFirestoreMap())
      }
      _workshopExpenses.value.filter { it.workshopId == workshopId }.forEach {
        persistDoc("workshopExpenses", it.id, it.toFirestoreMap())
      }
      _jobCards.value.filter { it.workshopId == workshopId }.forEach {
        persistDoc("jobCards", it.id, it.toFirestoreMap())
      }
      _estimates.value.filter { it.workshopId == workshopId || it.workshopId.isBlank() }.forEach {
        persistDoc("estimates", it.id, it.copy(workshopId = workshopId).toFirestoreMap())
      }
      _payments.value.filter { it.workshopId == workshopId || it.workshopId.isBlank() }.forEach {
        persistDoc("payments", it.id, it.copy(workshopId = workshopId).toFirestoreMap())
      }
      _workshopEmployees.value.filter { it.workshopId == workshopId }.forEach {
        persistDoc("workshopEmployees", it.id, it.toFirestoreMap())
      }
      _dailyAttendance.value.filter { it.workshopId == workshopId }.forEach {
        persistDoc("dailyAttendance", it.id, it.toFirestoreMap())
      }
      _leaveApplications.value.filter { it.workshopId == workshopId }.forEach {
        persistDoc("leaveApplications", it.id, it.toFirestoreMap())
      }
      Log.d(TAG, "Synced workspace defaults for $workshopId to Firestore ($db)")
    } catch (e: Exception) {
      handleFirestoreError(e, "syncAllLocalWorkspaceToCloud", "workshops/$workshopId")
    }
  }

  // Current Authentication Session (Starts unauthenticated so app lands on Login page)
  private val _authSession = MutableStateFlow(
    AuthSession(
      currentUser = null,
      isAuthenticated = false,
      token = null
    )
  )
  val authSession: StateFlow<AuthSession> = _authSession.asStateFlow()

  // Current Role
  private val _currentRole = MutableStateFlow(UserRole.CUSTOMER)
  val currentRole: StateFlow<UserRole> = _currentRole.asStateFlow()

  // Selected Service Area / Location
  private val _currentLocation = MutableStateFlow("Coimbatore, Tamil Nadu")
  val currentLocation: StateFlow<String> = _currentLocation.asStateFlow()

  private val _userLatitude = MutableStateFlow<Double?>(null)
  val userLatitude: StateFlow<Double?> = _userLatitude.asStateFlow()

  private val _userLongitude = MutableStateFlow<Double?>(null)
  val userLongitude: StateFlow<Double?> = _userLongitude.asStateFlow()

  private val _isUsingGpsLocation = MutableStateFlow(false)
  val isUsingGpsLocation: StateFlow<Boolean> = _isUsingGpsLocation.asStateFlow()

  // Vehicles
  private val _vehicles = MutableStateFlow<List<Vehicle>>(emptyList())
  val vehicles: StateFlow<List<Vehicle>> = _vehicles.asStateFlow()

  private val _selectedVehicleId = MutableStateFlow("veh_1")
  val selectedVehicleId: StateFlow<String> = _selectedVehicleId.asStateFlow()

  // Service Categories
  private val _categories = MutableStateFlow<List<ServiceCategory>>(initialCategories())
  val categories: StateFlow<List<ServiceCategory>> = _categories.asStateFlow()

  // Workshops
  private val _workshops = MutableStateFlow<List<Workshop>>(emptyList())
  val workshops: StateFlow<List<Workshop>> = _workshops.asStateFlow()

  // Bookings
  private val _bookings = MutableStateFlow<List<Booking>>(emptyList())
  val bookings: StateFlow<List<Booking>> = _bookings.asStateFlow()

  // Reminders
  private val _reminders = MutableStateFlow<List<MaintenanceReminder>>(emptyList())
  val reminders: StateFlow<List<MaintenanceReminder>> = _reminders.asStateFlow()

  // Reviews
  private val _reviews = MutableStateFlow<List<Review>>(emptyList())
  val reviews: StateFlow<List<Review>> = _reviews.asStateFlow()

  // Coupons
  private val _coupons = MutableStateFlow<List<OfferCoupon>>(emptyList())
  val coupons: StateFlow<List<OfferCoupon>> = _coupons.asStateFlow()

  // Scratch Cards
  private val _scratchCards = MutableStateFlow<List<ScratchCard>>(emptyList())
  val scratchCards: StateFlow<List<ScratchCard>> = _scratchCards.asStateFlow()

  // User Wallet Ledger
  private val _wallet = MutableStateFlow(Wallet(balance = 0.0, currency = "INR"))
  val wallet: StateFlow<Wallet> = _wallet.asStateFlow()

  // Approval Requests
  private val _approvalRequests = MutableStateFlow<List<ApprovalRequest>>(emptyList())
  val approvalRequests: StateFlow<List<ApprovalRequest>> = _approvalRequests.asStateFlow()

  // Admin-Gated Workshop Onboarding Registrations
  private val _workshopRegistrations = MutableStateFlow<List<WorkshopRegistrationRequest>>(emptyList())
  val workshopRegistrations: StateFlow<List<WorkshopRegistrationRequest>> = _workshopRegistrations.asStateFlow()

  // Notifications
  private val _notifications = MutableStateFlow<List<AppNotification>>(emptyList())
  val notifications: StateFlow<List<AppNotification>> = _notifications.asStateFlow()

  // Platform KPIs
  private val _platformStats = MutableStateFlow(PlatformStats())
  val platformStats: StateFlow<PlatformStats> = _platformStats.asStateFlow()

  // Active Partner Workshop ID (for workshop owner mode)
  private val _partnerWorkshopId = MutableStateFlow("ws_1")
  val partnerWorkshopId: StateFlow<String> = _partnerWorkshopId.asStateFlow()

  // Workshop CRM, ERP, and HRMS state flows

  // CRM
  private val _workshopCustomers = MutableStateFlow<List<WorkshopCustomer>>(emptyList())
  val workshopCustomers: StateFlow<List<WorkshopCustomer>> = _workshopCustomers.asStateFlow()

  private val _serviceReminderLeads = MutableStateFlow<List<ServiceReminderLead>>(emptyList())
  val serviceReminderLeads: StateFlow<List<ServiceReminderLead>> = _serviceReminderLeads.asStateFlow()

  private val _customerInquiries = MutableStateFlow<List<CustomerInquiryLead>>(emptyList())
  val customerInquiries: StateFlow<List<CustomerInquiryLead>> = _customerInquiries.asStateFlow()

  private val _customerFeedbacks = MutableStateFlow<List<CustomerFeedbackRecord>>(emptyList())
  val customerFeedbacks: StateFlow<List<CustomerFeedbackRecord>> = _customerFeedbacks.asStateFlow()

  // ERP
  private val _inventoryItems = MutableStateFlow<List<SparePartInventoryItem>>(emptyList())
  val inventoryItems: StateFlow<List<SparePartInventoryItem>> = _inventoryItems.asStateFlow()

  private val _workshopBays = MutableStateFlow<List<WorkshopBay>>(emptyList())
  val workshopBays: StateFlow<List<WorkshopBay>> = _workshopBays.asStateFlow()

  private val _jobCards = MutableStateFlow<List<JobCard>>(emptyList())
  val jobCards: StateFlow<List<JobCard>> = _jobCards.asStateFlow()

  private val _workshopExpenses = MutableStateFlow<List<WorkshopExpense>>(emptyList())
  val workshopExpenses: StateFlow<List<WorkshopExpense>> = _workshopExpenses.asStateFlow()

  // HRMS & Permissions (RBAC)
  private val _workshopEmployees = MutableStateFlow<List<WorkshopEmployee>>(emptyList())
  val workshopEmployees: StateFlow<List<WorkshopEmployee>> = _workshopEmployees.asStateFlow()

  private val _activeStaffRole = MutableStateFlow<EmployeeRole>(EmployeeRole.OWNER)
  val activeStaffRole: StateFlow<EmployeeRole> = _activeStaffRole.asStateFlow()

  private val _activeEmployeeId = MutableStateFlow<String?>("emp_1")
  val activeEmployeeId: StateFlow<String?> = _activeEmployeeId.asStateFlow()

  private val _dailyAttendance = MutableStateFlow<List<DailyAttendanceRecord>>(emptyList())
  val dailyAttendance: StateFlow<List<DailyAttendanceRecord>> = _dailyAttendance.asStateFlow()

  private val _leaveApplications = MutableStateFlow<List<LeaveApplication>>(emptyList())
  val leaveApplications: StateFlow<List<LeaveApplication>> = _leaveApplications.asStateFlow()

  // Additional Garage Management StateFlows
  private val _estimates = MutableStateFlow<List<Estimate>>(emptyList())
  val estimates: StateFlow<List<Estimate>> = _estimates.asStateFlow()

  private val _payments = MutableStateFlow<List<Payment>>(emptyList())
  val payments: StateFlow<List<Payment>> = _payments.asStateFlow()

  private val _stockMovements = MutableStateFlow<List<StockMovement>>(emptyList())
  val stockMovements: StateFlow<List<StockMovement>> = _stockMovements.asStateFlow()

  private val _suppliers = MutableStateFlow<List<Supplier>>(emptyList())
  val suppliers: StateFlow<List<Supplier>> = _suppliers.asStateFlow()

  private val _purchaseOrders = MutableStateFlow<List<PurchaseOrder>>(emptyList())
  val purchaseOrders: StateFlow<List<PurchaseOrder>> = _purchaseOrders.asStateFlow()

  private val _goodsReceipts = MutableStateFlow<List<GoodsReceipt>>(emptyList())
  val goodsReceipts: StateFlow<List<GoodsReceipt>> = _goodsReceipts.asStateFlow()

  private val _supplierPayments = MutableStateFlow<List<SupplierPayment>>(emptyList())
  val supplierPayments: StateFlow<List<SupplierPayment>> = _supplierPayments.asStateFlow()

  private val _auditEvents = MutableStateFlow<List<AuditEvent>>(emptyList())
  val auditEvents: StateFlow<List<AuditEvent>> = _auditEvents.asStateFlow()

  private val _odometerReadings = MutableStateFlow<List<OdometerReading>>(emptyList())
  val odometerReadings: StateFlow<List<OdometerReading>> = _odometerReadings.asStateFlow()

  // Broadcast Push Notifications (Admin)
  private val _broadcastNotifications = MutableStateFlow<List<BroadcastNotification>>(emptyList())
  val broadcastNotifications: StateFlow<List<BroadcastNotification>> = _broadcastNotifications.asStateFlow()

  // Platform Audit & Change Logs (Admin Oversight)
  private val _auditLogs = MutableStateFlow<List<AdminAuditLog>>(emptyList())
  val auditLogs: StateFlow<List<AdminAuditLog>> = _auditLogs.asStateFlow()

  // Workshop Customer Booking Time Slots Controls
  private val _disabledWorkshopSlots = MutableStateFlow<Map<String, Set<String>>>(emptyMap())
  val disabledWorkshopSlots: StateFlow<Map<String, Set<String>>> = _disabledWorkshopSlots.asStateFlow()

  // Settlement Withdrawals (Workshop raised -> Admin confirm/reject)
  private val _settlementWithdrawals = MutableStateFlow<List<SettlementWithdrawal>>(emptyList())
  val settlementWithdrawals: StateFlow<List<SettlementWithdrawal>> = _settlementWithdrawals.asStateFlow()

  // Broadcast First-Open & Persistent Dismissal State
  private val _dismissedBroadcastIds = MutableStateFlow<Set<String>>(emptySet())
  val dismissedBroadcastIds: StateFlow<Set<String>> = _dismissedBroadcastIds.asStateFlow()

  private val _adminAccounts = MutableStateFlow<List<AdminAccountRecord>>(emptyList())
  val adminAccounts: StateFlow<List<AdminAccountRecord>> = _adminAccounts.asStateFlow()

  private val _isRootAdminSession = MutableStateFlow(false)
  val isRootAdminSession: StateFlow<Boolean> = _isRootAdminSession.asStateFlow()

  private val _shownBroadcastPopupIds = MutableStateFlow<Set<String>>(emptySet())
  val shownBroadcastPopupIds: StateFlow<Set<String>> = _shownBroadcastPopupIds.asStateFlow()

  // Verified & Saved Job Cards gate for Booking -> Vehicle Received
  private val _verifiedJobCardBookingIds = MutableStateFlow<Set<String>>(emptySet())
  val verifiedJobCardBookingIds: StateFlow<Set<String>> = _verifiedJobCardBookingIds.asStateFlow()

  // Recent Booking Cancellation with 4-second revert window
  private val _recentCancellation = MutableStateFlow<RecentCancellationRecord?>(null)
  val recentCancellation: StateFlow<RecentCancellationRecord?> = _recentCancellation.asStateFlow()

  private val localWorkshopLocationOverrides = mutableMapOf<String, WorkshopLocationOverride>()
  private val localWorkshopAmenitiesOverrides = mutableMapOf<String, List<String>>()

  private data class WorkshopLocationOverride(
    val latitude: Double,
    val longitude: Double,
    val city: String,
    val state: String,
    val pincode: String,
    val locality: String,
    val address: String? = null
  )

  private fun persistWorkshopLocationPrefs(
    workshopId: String,
    latitude: Double,
    longitude: Double,
    city: String,
    state: String,
    pincode: String,
    locality: String,
    address: String? = null
  ) {
    localWorkshopLocationOverrides[workshopId] = WorkshopLocationOverride(
      latitude = latitude,
      longitude = longitude,
      city = city,
      state = state,
      pincode = pincode,
      locality = locality,
      address = address
    )
    appPrefs?.edit()?.apply {
      putString("ws_loc_${workshopId}_lat", latitude.toString())
      putString("ws_loc_${workshopId}_lon", longitude.toString())
      putString("ws_loc_${workshopId}_city", city)
      putString("ws_loc_${workshopId}_state", state)
      putString("ws_loc_${workshopId}_pincode", pincode)
      putString("ws_loc_${workshopId}_locality", locality)
      if (address != null) putString("ws_loc_${workshopId}_address", address)
      apply()
    }
  }

  private fun persistWorkshopAmenitiesPrefs(workshopId: String, amenities: List<String>) {
    localWorkshopAmenitiesOverrides[workshopId] = amenities
    appPrefs?.edit()?.putString("ws_amenities_${workshopId}", amenities.joinToString("|||"))?.apply()
  }

  private fun applyLocalWorkshopOverrides(workshopsList: List<Workshop>): List<Workshop> {
    if (firebaseAuth?.currentUser != null) {
      // Prefer Firestore data across devices whenever the user is signed in.
      return workshopsList
    }
    return workshopsList.map { ws ->
      val memLoc = localWorkshopLocationOverrides[ws.id]
      val prefLat = appPrefs?.getString("ws_loc_${ws.id}_lat", null)?.toDoubleOrNull()
      val prefLon = appPrefs?.getString("ws_loc_${ws.id}_lon", null)?.toDoubleOrNull()
      val prefCity = appPrefs?.getString("ws_loc_${ws.id}_city", null)
      val prefState = appPrefs?.getString("ws_loc_${ws.id}_state", null)
      val prefPin = appPrefs?.getString("ws_loc_${ws.id}_pincode", null)
      val prefLoc = appPrefs?.getString("ws_loc_${ws.id}_locality", null)
      val prefAddr = appPrefs?.getString("ws_loc_${ws.id}_address", null)

      val effLat = memLoc?.latitude ?: prefLat ?: ws.latitude
      val effLon = memLoc?.longitude ?: prefLon ?: ws.longitude
      val effCity = memLoc?.city ?: prefCity ?: ws.city
      val effState = memLoc?.state ?: prefState ?: ws.state
      val effPin = memLoc?.pincode ?: prefPin ?: ws.pincode
      val effLocality = memLoc?.locality ?: prefLoc ?: ws.locality
      val effAddr = memLoc?.address ?: prefAddr ?: ws.address

      val memAmenities = localWorkshopAmenitiesOverrides[ws.id]
      val prefAmenitiesRaw = appPrefs?.getString("ws_amenities_${ws.id}", null)
      val effAmenities = memAmenities ?: prefAmenitiesRaw?.split("|||")?.filter { it.isNotBlank() } ?: ws.amenities
      val hasProOverride = appPrefs?.contains("ws_pro_enabled_${ws.id}") == true
      val effProEnabled = if (hasProOverride) appPrefs?.getBoolean("ws_pro_enabled_${ws.id}", ws.isProEnabled) ?: ws.isProEnabled else ws.isProEnabled
      val hasShopOverride = appPrefs?.contains("ws_shop_enabled_${ws.id}") == true
      val effShopEnabled = if (hasShopOverride) appPrefs?.getBoolean("ws_shop_enabled_${ws.id}", ws.isShopEnabled) ?: ws.isShopEnabled else ws.isShopEnabled

      ws.copy(
        latitude = effLat,
        longitude = effLon,
        city = effCity,
        state = effState,
        pincode = effPin,
        locality = effLocality,
        address = effAddr,
        geohash = com.example.util.LocationUtils.encodeGeohash(effLat, effLon),
        amenities = effAmenities,
        isProEnabled = effProEnabled,
        isShopEnabled = effShopEnabled
      )
    }
  }

  private fun computeActiveOfferText(offers: List<WorkshopOffer>): String? {
    val active = offers.firstOrNull { it.status == ApprovalStatus.APPROVED && it.isActive } ?: return null
    return "${active.title} • ${active.discountPercent}% OFF (₹${active.offerPrice})"
  }

  fun markJobCardVerifiedForBooking(bookingId: String) {
    if (bookingId.isBlank()) return
    val updated = _verifiedJobCardBookingIds.value + bookingId
    _verifiedJobCardBookingIds.value = updated
    appPrefs?.edit()?.putStringSet("verified_jobcard_booking_ids", updated)?.apply()
    syncUserPreferencesToCloud()
  }

  fun isJobCardCompletedAndSaved(bookingId: String): Boolean {
    val booking = _bookings.value.find { it.id == bookingId } ?: return false
    val linkedJc = _jobCards.value.find {
      it.id == booking.jobCardId ||
        it.bookingId == booking.id ||
        (booking.vehicle.regNumber.isNotBlank() && it.vehicleRegNumber.equals(booking.vehicle.regNumber, ignoreCase = true) && it.workshopId == booking.workshopId)
    } ?: return false
    val hasRequiredDetails = linkedJc.odometerKm > 0 &&
      linkedJc.customerComplaints.isNotBlank() &&
      linkedJc.assignedTechnician.isNotBlank() &&
      linkedJc.serviceAdvisorName.isNotBlank()
    if (!hasRequiredDetails) return false
    // Either explicitly saved/verified via JobCard form OR already past CHECK_IN on floor
    return _verifiedJobCardBookingIds.value.contains(booking.id) ||
      linkedJc.stage.stepOrder >= JobCardStage.IN_PROGRESS.stepOrder
  }

  // Track part IDs that have already triggered a low-stock alert so we notify once per crossing
  private val _notifiedLowStockPartIds = mutableSetOf<String>("inv_2", "inv_4") // initial low stock items
  var expenseApprovalLimit = 5000 // Configurable limit for expense approval

  // Authentication and session management

  private val firebaseAuth: FirebaseAuth?
    get() = try {
      FirebaseAuth.getInstance()
    } catch (_: Throwable) {
      null
    }

  val currentFirebaseUser: FirebaseUser?
    get() = try {
      firebaseAuth?.currentUser
    } catch (_: Throwable) {
      null
    }

  suspend fun signInWithEmail(email: String, pass: String): Result<FirebaseUser> {
    val auth = firebaseAuth ?: return Result.failure(
      IllegalStateException("Firebase Auth is unavailable in current environment")
    )
    return try {
      val authResult = auth.signInWithEmailAndPassword(email.trim(), pass).awaitTask()
      val fbUser = authResult.user ?: return Result.failure(
        IllegalStateException("Firebase sign-in returned no user.")
      )
      Result.success(fbUser)
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  suspend fun registerWithEmail(name: String, email: String, pass: String): Result<FirebaseUser> {
    val auth = firebaseAuth ?: return Result.failure(
      IllegalStateException("Firebase Auth is unavailable in current environment")
    )
    return try {
      val authResult = auth.createUserWithEmailAndPassword(email.trim(), pass).awaitTask()
      val fbUser = authResult.user ?: return Result.failure(
        IllegalStateException("Firebase registration returned no user.")
      )
      if (name.isNotBlank()) {
        runCatching {
          val profile = com.google.firebase.auth.UserProfileChangeRequest.Builder()
            .setDisplayName(name.trim())
            .build()
          fbUser.updateProfile(profile).awaitTask()
        }
      }
      Result.success(fbUser)
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  suspend fun sendPasswordResetEmail(email: String): Result<Unit> {
    val auth = firebaseAuth ?: return Result.failure(IllegalStateException("Firebase Auth is unavailable in current environment"))
    return try {
      auth.sendPasswordResetEmail(email.trim()).awaitTask()
      Result.success(Unit)
    } catch (e: Exception) {
      try { Log.e(TAG, "FirebaseAuth sendPasswordResetEmail error: ${e.message}", e) } catch (_: Throwable) {}
      Result.failure(e)
    }
  }

  fun login(identifier: String, pass: String, role: UserRole): Boolean {
    // Local credential-free sessions are only available in debug builds.
    if (!com.example.BuildConfig.DEBUG) return false
    val user = when (role) {
      UserRole.CUSTOMER -> User(
        id = "usr_cust_${System.currentTimeMillis()}",
        name = if (identifier.contains("@")) identifier.substringBefore("@").replaceFirstChar { it.uppercase() } else "Raja Prasanna",
        email = if (identifier.contains("@")) identifier else "customer@nandhiapp.co.in",
        phone = if (!identifier.contains("@")) identifier else "",
        role = UserRole.CUSTOMER
      )
      UserRole.WORKSHOP_PARTNER -> {
        _partnerWorkshopId.value = "ws_1"
        User(
          id = "usr_partner_${System.currentTimeMillis()}",
          name = "S. Raja & Team",
          email = if (identifier.contains("@")) identifier else "partner@nandhiapp.co.in",
          phone = "7708044044",
          role = UserRole.WORKSHOP_PARTNER,
          workshopId = "ws_1"
        )
      }
      UserRole.ADMIN -> User(
        id = "usr_admin_1",
        name = "Kenvira Admin",
        email = "admin@kenvira.com",
        phone = "7708044044",
        role = UserRole.ADMIN
      )
    }

    _authSession.value = AuthSession(currentUser = user, isAuthenticated = true, token = "auth_token_${user.id}")
    _currentRole.value = role
    return true
  }

  private fun profileOverrideKey(userId: String): String = "profile_override_${userId.trim()}"

  private fun saveUserProfileOverride(user: User) {
    val cleanName = user.name.trim()
    val cleanPhone = user.phone.trim()
    val cleanEmail = user.email.trim()
    if (user.id.isBlank() || cleanName.isBlank()) return
    localProfileOverrides[user.id] = Triple(cleanName, cleanPhone, cleanEmail)
    appPrefs?.edit()
      ?.putString("${profileOverrideKey(user.id)}_name", cleanName)
      ?.putString("${profileOverrideKey(user.id)}_phone", cleanPhone)
      ?.putString("${profileOverrideKey(user.id)}_email", cleanEmail)
      ?.apply()
  }

  private fun applySavedProfileOverride(user: User): User {
    val inMem = localProfileOverrides[user.id]
    val pName = inMem?.first ?: appPrefs?.getString("${profileOverrideKey(user.id)}_name", null)
    val pPhone = inMem?.second ?: appPrefs?.getString("${profileOverrideKey(user.id)}_phone", null)
    val pEmail = inMem?.third ?: appPrefs?.getString("${profileOverrideKey(user.id)}_email", null)
    return if (!pName.isNullOrBlank()) {
      user.copy(
        name = if (user.name.isNotBlank() && !user.name.startsWith("User ")) user.name else pName,
        phone = user.phone.ifBlank { pPhone ?: "" },
        email = user.email.ifBlank { pEmail ?: "" }
      )
    } else {
      user
    }
  }

  internal fun clearLocalProfileOverridesForTesting() {
    localProfileOverrides.clear()
    _dismissedBroadcastIds.value = emptySet()
    _shownBroadcastPopupIds.value = emptySet()
    _settlementWithdrawals.value = emptyList()
    appPrefs?.edit()?.clear()?.apply()
  }

  fun markBroadcastPopupShown(broadcastKey: String) {
    if (broadcastKey.isBlank()) return
    if (broadcastKey !in _shownBroadcastPopupIds.value) {
      _shownBroadcastPopupIds.value = _shownBroadcastPopupIds.value + broadcastKey
    }
  }

  fun dismissBroadcast(broadcastKey: String) {
    if (broadcastKey.isBlank()) return
    _shownBroadcastPopupIds.value = _shownBroadcastPopupIds.value + broadcastKey
    val updated = _dismissedBroadcastIds.value + broadcastKey
    _dismissedBroadcastIds.value = updated
    appPrefs?.edit()?.putStringSet("dismissed_broadcast_ids", updated)?.apply()
    syncUserPreferencesToCloud()
  }

  suspend fun updateCustomerProfile(
    name: String,
    phone: String,
    email: String
  ): Result<User> {
    val cleanName = name.trim()
    val cleanPhone = phone.trim()
    val cleanEmail = email.trim()
    if (cleanName.isBlank()) {
      return Result.failure(IllegalArgumentException("Full name cannot be empty"))
    }
    val currentUser = _authSession.value.currentUser
      ?: return Result.failure(IllegalStateException("No authenticated user found"))

    val oldName = currentUser.name.trim()
    val oldBaseName = oldName.substringBefore(" (").trim()
    val oldPhoneDigits = currentUser.phone.filter { it.isDigit() }.takeLast(10)

    val updatedUser = currentUser.copy(
      name = cleanName,
      phone = cleanPhone,
      email = cleanEmail
    )

    saveUserProfileOverride(updatedUser)
    _authSession.value = _authSession.value.copy(currentUser = updatedUser)

    // Best-effort FirebaseAuth & Firestore sync
    try {
      firebaseAuth?.currentUser?.let { fbUser ->
        val req = UserProfileChangeRequest.Builder().setDisplayName(cleanName).build()
        fbUser.updateProfile(req).awaitTask()
      }
    } catch (_: Throwable) {}

    persistDoc(
      "users",
      updatedUser.id,
      cleanMap(
        "uid" to updatedUser.id,
        "name" to cleanName,
        "phone" to cleanPhone,
        "email" to cleanEmail.lowercase(),
        "role" to updatedUser.role.name,
        "updatedAt" to FieldValue.serverTimestamp()
      )
    )

    fun nameMatches(candidate: String): Boolean {
      val trimmed = candidate.trim()
      if (trimmed.isBlank()) return false
      return (oldName.isNotBlank() && trimmed.equals(oldName, ignoreCase = true)) ||
        (oldBaseName.isNotBlank() && trimmed.equals(oldBaseName, ignoreCase = true))
    }

    // Cascade edited customer details to Bookings, Job Cards, Reviews & Workshop CRM
    _bookings.value = _bookings.value.map { b ->
      val bPhoneDigits = b.customerPhone.filter { it.isDigit() }.takeLast(10)
      val matches = b.customerId == updatedUser.id ||
        (oldPhoneDigits.isNotBlank() && bPhoneDigits == oldPhoneDigits) ||
        nameMatches(b.customerName)
      if (matches) {
        val updatedBooking = b.copy(
          customerName = cleanName,
          customerPhone = cleanPhone,
          customerId = b.customerId.ifBlank { updatedUser.id }
        )
        persistDoc("bookings", updatedBooking.id, updatedBooking.toFirestoreMap())
        updatedBooking
      } else b
    }

    _jobCards.value = _jobCards.value.map { jc ->
      val jcPhoneDigits = jc.customerPhone.filter { it.isDigit() }.takeLast(10)
      val matches = jc.customerId == updatedUser.id ||
        (oldPhoneDigits.isNotBlank() && jcPhoneDigits == oldPhoneDigits) ||
        nameMatches(jc.customerName)
      if (matches) {
        val updatedJc = jc.copy(
          customerName = cleanName,
          customerPhone = cleanPhone,
          customerId = jc.customerId.ifBlank { updatedUser.id }
        )
        persistDoc("jobCards", updatedJc.id, updatedJc.toFirestoreMap())
        updatedJc
      } else jc
    }

    _reviews.value = _reviews.value.map { rev ->
      val matches = rev.customerId == updatedUser.id || nameMatches(rev.customerName)
      if (matches) {
        val updatedRev = rev.copy(customerName = cleanName)
        persistDoc("reviews", updatedRev.id, updatedRev.toFirestoreMap())
        updatedRev
      } else rev
    }

    var matchedCrmCustomer = false
    _workshopCustomers.value = _workshopCustomers.value.map { wc ->
      val wcPhoneDigits = wc.phone.filter { it.isDigit() }.takeLast(10)
      val matches = wc.id == updatedUser.id ||
        wc.customerId == updatedUser.id ||
        (oldPhoneDigits.isNotBlank() && wcPhoneDigits == oldPhoneDigits) ||
        nameMatches(wc.name)
      if (matches) {
        matchedCrmCustomer = true
        val updatedWc = wc.copy(name = cleanName, phone = cleanPhone, email = cleanEmail)
        persistDoc("workshopCustomers", updatedWc.id, updatedWc.toFirestoreMap())
        updatedWc
      } else wc
    }

    if (!matchedCrmCustomer && updatedUser.role == UserRole.CUSTOMER) {
      val targetWsId = _bookings.value.firstOrNull { it.customerId == updatedUser.id }?.workshopId
        ?: _partnerWorkshopId.value.ifBlank { "ws_1" }
      val crmRecord = WorkshopCustomer(
        id = "wc_${updatedUser.id}",
        workshopId = targetWsId,
        name = cleanName,
        phone = cleanPhone,
        email = cleanEmail,
        address = "",
        vehicles = _vehicles.value.map { "${it.make} ${it.model} (${it.regNumber})" },
        totalVisits = _bookings.value.count { it.customerId == updatedUser.id },
        totalSpend = _bookings.value.filter { it.customerId == updatedUser.id }.sumOf { it.totalAmount },
        loyaltyTier = LoyaltyTier.SILVER,
        lastVisitDate = "Recent",
        nextDueService = "Periodic Service",
        customerId = updatedUser.id
      )
      _workshopCustomers.value = listOf(crmRecord) + _workshopCustomers.value
      persistDoc("workshopCustomers", crmRecord.id, crmRecord.toFirestoreMap())
    }

    _serviceReminderLeads.value = _serviceReminderLeads.value.map { lead ->
      val leadPhoneDigits = lead.customerPhone.filter { it.isDigit() }.takeLast(10)
      val matches = lead.customerId == updatedUser.id ||
        (oldPhoneDigits.isNotBlank() && leadPhoneDigits == oldPhoneDigits) ||
        nameMatches(lead.customerName)
      if (matches) {
        val updatedLead = lead.copy(customerName = cleanName, customerPhone = cleanPhone)
        persistDoc("serviceReminderLeads", updatedLead.id, updatedLead.toFirestoreMap())
        updatedLead
      } else lead
    }

    _customerInquiries.value = _customerInquiries.value.map { inq ->
      val inqPhoneDigits = inq.customerPhone.filter { it.isDigit() }.takeLast(10)
      val matches = (oldPhoneDigits.isNotBlank() && inqPhoneDigits == oldPhoneDigits) ||
        nameMatches(inq.customerName)
      if (matches) {
        val updatedInq = inq.copy(customerName = cleanName, customerPhone = cleanPhone)
        persistDoc("customerInquiries", updatedInq.id, updatedInq.toFirestoreMap())
        updatedInq
      } else inq
    }

    return Result.success(updatedUser)
  }

  fun setAuthenticatedUser(user: User) {
    val isLiveCloud = firebaseAuth?.currentUser != null
    val effectiveUser = if (isLiveCloud) user else applySavedProfileOverride(user)
    if (effectiveUser.phone.isNotBlank()) {
      saveUserProfileOverride(effectiveUser)
    }
    _isRootAdminSession.value =
      effectiveUser.role == UserRole.ADMIN && isRootAdminEmail(effectiveUser.email)
    _authSession.value = AuthSession(currentUser = effectiveUser, isAuthenticated = true, token = "token_${effectiveUser.id}")
    _currentRole.value = effectiveUser.role
    if (effectiveUser.workshopId != null) {
      _partnerWorkshopId.value = effectiveUser.workshopId
      if (effectiveUser.role == UserRole.WORKSHOP_PARTNER && effectiveUser.phone.isNotBlank()) {
        _workshops.value = _workshops.value.map { ws ->
          if (ws.id == effectiveUser.workshopId && (ws.phone.isBlank() || ws.phone.contains("77080"))) {
            ws.copy(
              phone = effectiveUser.phone,
              email = ws.email.ifBlank { effectiveUser.email },
              ownerName = ws.ownerName.ifBlank { effectiveUser.name }
            )
          } else ws
        }
      }
    }
    startScopedFirestoreListeners(effectiveUser)
  }

  suspend fun signInWithGoogleCredential(idToken: String): Result<User> {
    val auth = firebaseAuth ?: return Result.failure(IllegalStateException("Firebase Auth unavailable"))
    return try {
      val credential = GoogleAuthProvider.getCredential(idToken, null)
      val authResult = auth.signInWithCredential(credential).awaitTask()
      val fbUser = authResult.user ?: return Result.failure(Exception("Google Sign-In returned null user"))

      // Force refresh token to obtain custom claims (role, workshopId)
      val tokenResult = fbUser.getIdToken(true).awaitTask()
      val claims = tokenResult.claims
      val roleClaim = claims["role"] as? String
      val workshopIdClaim = claims["workshopId"] as? String

      var resolvedRole = when (roleClaim?.lowercase()) {
        "admin" -> UserRole.ADMIN
        "partner" -> UserRole.WORKSHOP_PARTNER
        else -> UserRole.CUSTOMER
      }
      var resolvedWorkshopId = workshopIdClaim
      var resolvedName = fbUser.displayName
        ?: fbUser.email?.substringBefore("@")?.replaceFirstChar { it.uppercase() }
        ?: "Google User"
      val resolvedEmail = (fbUser.email ?: "").trim().lowercase()
      val resolvedPhone = normalizeIndianPhoneE164(fbUser.phoneNumber ?: "")

      val db = firestoreDb
      if (db != null) {
        val userDoc = runCatching { db.collection("users").document(fbUser.uid).get().awaitTask() }.getOrNull()
        if (userDoc != null && userDoc.exists()) {
          parseFirestoreRole(userDoc.getString("role"))?.let { resolvedRole = it }
          userDoc.getString("workshopId")?.takeIf { it.isNotBlank() }?.let { resolvedWorkshopId = it }
          userDoc.getString("name")?.takeIf { it.isNotBlank() }?.let { resolvedName = it }
          if (userDoc.getBoolean("isStaffAccount") == true) {
            val sRole = runCatching { EmployeeRole.valueOf(userDoc.getString("staffRole") ?: "") }.getOrNull()
            if (sRole != null) setActiveStaffRole(sRole, userDoc.getString("staffEmployeeId"))
          }
        }
        if (resolvedRole != UserRole.ADMIN && resolvedWorkshopId.isNullOrBlank()) {
          val staffMatch = resolveStaffCloudAccess(fbUser, resolvedEmail, resolvedPhone)
          if (staffMatch != null) {
            resolvedRole = UserRole.WORKSHOP_PARTNER
            resolvedWorkshopId = staffMatch.workshopId
            if (staffMatch.name.isNotBlank()) resolvedName = staffMatch.name
            setActiveStaffRole(staffMatch.role, staffMatch.employeeDocId)
          }
        }
      }

      val user = User(
        id = fbUser.uid,
        name = resolvedName,
        email = resolvedEmail.ifBlank { "user@gmail.com" },
        phone = resolvedPhone,
        role = resolvedRole,
        workshopId = resolvedWorkshopId ?: if (resolvedRole == UserRole.WORKSHOP_PARTNER) "ws_1" else null,
        authProvider = AuthProvider.GOOGLE
      )

      setAuthenticatedUser(user)

      addNotification(
        AppNotification(
          id = "notif_${System.currentTimeMillis()}",
          recipientUserId = user.id,
          recipientRole = resolvedRole,
          title = "Google Sign-In Successful",
          message = "Welcome to NandhiApp as ${resolvedRole.name.replace("_", " ")}!",
          type = "SYSTEM",
          timestamp = "Just now"
        )
      )
      Result.success(user)
    } catch (e: Exception) {
      Log.e(TAG, "Google Sign-In credential error: ${e.message}", e)
      Result.failure(e)
    }
  }

  sealed class RoleExclusivityCheck {
    object Allowed : RoleExclusivityCheck()
    data class Blocked(
      val reason: String,
      val existingRole: UserRole? = null,
      val pendingReferenceNumber: String? = null
    ) : RoleExclusivityCheck()
  }

  private fun parseFirestoreRole(raw: String?): UserRole? = when (raw?.trim()?.uppercase()) {
    "ADMIN" -> UserRole.ADMIN
    "WORKSHOP_PARTNER", "PARTNER" -> UserRole.WORKSHOP_PARTNER
    "CUSTOMER" -> UserRole.CUSTOMER
    else -> null
  }

  private fun safeEmailKey(email: String): String =
    email.trim().lowercase().replace(".", "_at_").replace("@", "_domain_")

  private fun generateLocalVerificationRef(): String {
    val dateStr = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
    val num = 100000 + SecureRandom().nextInt(900000)
    return "NWP-$dateStr-$num"
  }

  suspend fun checkRoleExclusivity(
    email: String,
    phone: String,
    targetRole: UserRole,
    isSignUp: Boolean = false
  ): RoleExclusivityCheck {
    if (targetRole == UserRole.ADMIN) return RoleExclusivityCheck.Allowed
    val cleanEmail = email.trim().lowercase()
    val normPhone = normalizeIndianPhoneE164(phone)
    val digits10 = normPhone.filter { it.isDigit() }.takeLast(10)

    try {
      val payload = hashMapOf<String, Any>(
        "email" to cleanEmail,
        "phone" to normPhone,
        "targetRole" to targetRole.name,
        "mode" to if (isSignUp) "SIGN_UP" else "SIGN_IN"
      )
      val fnRes = functions.getHttpsCallable("checkRoleExclusivity").call(payload).awaitTask()
      val map = fnRes.data as? Map<*, *>
      if (map != null) {
        val allowed = map["allowed"] as? Boolean ?: true
        if (!allowed) {
          val reason = (map["reason"] as? String)?.takeIf { it.isNotBlank() }
            ?: "This email or mobile number is already registered under a different account type."
          val existingRole = parseFirestoreRole(map["existingRole"] as? String)
          val pendingRef = (map["pendingReferenceNumber"] as? String)?.takeIf { it.isNotBlank() }
          return RoleExclusivityCheck.Blocked(reason, existingRole, pendingRef)
        }
        return RoleExclusivityCheck.Allowed
      }
    } catch (e: Exception) {
      Log.w(TAG, "checkRoleExclusivity function fallback: ${e.message}")
    }

    val discoveredRoles = mutableSetOf<UserRole>()
    var pendingRef: String? = null
    val matchingLocalReg = _workshopRegistrations.value.firstOrNull { reg ->
      val emailMatch = cleanEmail.isNotBlank() && reg.email.equals(cleanEmail, ignoreCase = true)
      val phoneMatch = digits10.length == 10 && reg.phone.filter { it.isDigit() }.endsWith(digits10)
      (emailMatch || phoneMatch) && reg.status != ApprovalStatus.REJECTED
    }
    if (matchingLocalReg != null) {
      discoveredRoles.add(UserRole.WORKSHOP_PARTNER)
      if (matchingLocalReg.status == ApprovalStatus.PENDING) pendingRef = matchingLocalReg.referenceNumber
    }

    val db = firestoreDb
    if (db != null && firebaseAuth?.currentUser != null) {
      if (cleanEmail.isNotBlank()) {
        runCatching {
          val eDoc = db.collection("email_mappings").document(safeEmailKey(cleanEmail)).get().awaitTask()
          if (eDoc.exists()) parseFirestoreRole(eDoc.getString("role"))?.let { discoveredRoles.add(it) }
        }
      }
      if (normPhone.isNotBlank()) {
        runCatching {
          val pDoc1 = db.collection("phone_mappings").document(normPhone).get().awaitTask()
          if (pDoc1.exists()) parseFirestoreRole(pDoc1.getString("role"))?.let { discoveredRoles.add(it) }
        }
        if (digits10.length == 10) {
          runCatching {
            val pDoc2 = db.collection("phone_mappings").document(digits10).get().awaitTask()
            if (pDoc2.exists()) parseFirestoreRole(pDoc2.getString("role"))?.let { discoveredRoles.add(it) }
          }
        }
      }
    }

    if (targetRole == UserRole.WORKSHOP_PARTNER) {
      if (discoveredRoles.contains(UserRole.CUSTOMER)) {
        return RoleExclusivityCheck.Blocked(
          "This email address or mobile number is already registered as a Customer account. One account cannot be used for both Customer and Workshop Partner logins.",
          existingRole = UserRole.CUSTOMER
        )
      }
      if (pendingRef != null) {
        return RoleExclusivityCheck.Blocked(
          "Your workshop registration (Ref: $pendingRef) is currently under Admin background verification. You will receive an email once approved.",
          existingRole = UserRole.WORKSHOP_PARTNER,
          pendingReferenceNumber = pendingRef
        )
      }
      if (isSignUp && discoveredRoles.contains(UserRole.WORKSHOP_PARTNER)) {
        return RoleExclusivityCheck.Blocked(
          "A Workshop Partner account with this email or mobile number already exists. Please sign in instead.",
          existingRole = UserRole.WORKSHOP_PARTNER
        )
      }
    } else if (targetRole == UserRole.CUSTOMER) {
      if (discoveredRoles.contains(UserRole.WORKSHOP_PARTNER)) {
        return RoleExclusivityCheck.Blocked(
          "This email address or mobile number is already registered under a Workshop Partner account. One account cannot be used for both Workshop Partner and Customer logins.",
          existingRole = UserRole.WORKSHOP_PARTNER
        )
      }
    }
    return RoleExclusivityCheck.Allowed
  }

  private suspend fun resolveAndValidateFirebaseSession(
    fbUser: FirebaseUser,
    requestedRole: UserRole,
    provider: AuthProvider,
    fallbackName: String? = null,
    fallbackEmail: String? = null
  ): Result<User> {
    val tokenResult = fbUser.getIdToken(true).awaitTask()
    val claims = tokenResult.claims
    val roleClaim = claims["role"] as? String
    val workshopIdClaim = claims["workshopId"] as? String
    val resolvedEmail = (fbUser.email ?: fallbackEmail.orEmpty()).trim().lowercase()
    val resolvedName = fbUser.displayName?.takeIf { it.isNotBlank() }
      ?: fallbackName?.takeIf { it.isNotBlank() }
      ?: resolvedEmail.substringBefore("@").ifBlank { "NandhiApp User" }
    var resolvedPhone = normalizeIndianPhoneE164(fbUser.phoneNumber ?: "")
    var resolvedRole = when {
      requestedRole == UserRole.CUSTOMER && isRootAdminEmail(resolvedEmail) -> UserRole.CUSTOMER
      roleClaim.equals("admin", ignoreCase = true) -> UserRole.ADMIN
      roleClaim.equals("partner", ignoreCase = true) -> UserRole.WORKSHOP_PARTNER
      else -> requestedRole
    }
    var workshopId = workshopIdClaim

    var finalName = resolvedName
    val db = firestoreDb
    if (db != null) {
      val userDoc = runCatching { db.collection("users").document(fbUser.uid).get().awaitTask() }.getOrNull()
      if (userDoc != null && userDoc.exists()) {
        val storedRole = parseFirestoreRole(userDoc.getString("role"))
        if (storedRole != null && !(requestedRole == UserRole.CUSTOMER && isRootAdminEmail(resolvedEmail))) {
          resolvedRole = storedRole
        }
        userDoc.getString("name")?.takeIf { it.isNotBlank() }?.let { finalName = it }
        val docPhone = userDoc.getString("phone")?.takeIf { it.isNotBlank() }
        if (!docPhone.isNullOrBlank()) resolvedPhone = normalizeIndianPhoneE164(docPhone)
        workshopId = userDoc.getString("workshopId")?.takeIf { it.isNotBlank() } ?: workshopId
        if (userDoc.getBoolean("isStaffAccount") == true) {
          val sRole = runCatching { EmployeeRole.valueOf(userDoc.getString("staffRole") ?: "") }.getOrNull()
          if (sRole != null) setActiveStaffRole(sRole, userDoc.getString("staffEmployeeId"))
        }
      } else if (requestedRole == UserRole.WORKSHOP_PARTNER) {
        val staffMatch = resolveStaffCloudAccess(fbUser, resolvedEmail, resolvedPhone)
        if (staffMatch != null) {
          resolvedRole = UserRole.WORKSHOP_PARTNER
          workshopId = staffMatch.workshopId
          if (staffMatch.name.isNotBlank()) finalName = staffMatch.name
          setActiveStaffRole(staffMatch.role, staffMatch.employeeDocId)
        }
      } else if (requestedRole == UserRole.CUSTOMER) {
        val exclusivity = checkRoleExclusivity(resolvedEmail, resolvedPhone, UserRole.CUSTOMER, isSignUp = true)
        if (exclusivity is RoleExclusivityCheck.Blocked) {
          runCatching { firebaseAuth?.signOut() }
          return Result.failure(IllegalStateException(exclusivity.reason))
        }
        val userData = hashMapOf<String, Any>(
          "uid" to fbUser.uid,
          "name" to finalName,
          "email" to resolvedEmail,
          "phone" to resolvedPhone,
          "role" to UserRole.CUSTOMER.name,
          "authProvider" to provider.name,
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp()
        )
        runCatching { db.collection("users").document(fbUser.uid).set(userData, SetOptions.merge()).awaitTask() }
      }
      if (requestedRole == UserRole.WORKSHOP_PARTNER && workshopId.isNullOrBlank()) {
        val staffMatch = resolveStaffCloudAccess(fbUser, resolvedEmail, resolvedPhone)
        if (staffMatch != null) {
          resolvedRole = UserRole.WORKSHOP_PARTNER
          workshopId = staffMatch.workshopId
          if (staffMatch.name.isNotBlank()) finalName = staffMatch.name
          setActiveStaffRole(staffMatch.role, staffMatch.employeeDocId)
        }
      }
    }

    if (requestedRole == UserRole.WORKSHOP_PARTNER && resolvedRole == UserRole.CUSTOMER) {
      runCatching { firebaseAuth?.signOut() }
      return Result.failure(
        IllegalStateException("This account ($resolvedEmail) is already registered as a Customer login. One account cannot be used for both Customer and Workshop Partner logins.")
      )
    }
    if (requestedRole == UserRole.CUSTOMER && resolvedRole == UserRole.WORKSHOP_PARTNER) {
      runCatching { firebaseAuth?.signOut() }
      return Result.failure(
        IllegalStateException("This account ($resolvedEmail) is already registered as a Workshop Partner login. One account cannot be used for Customer login.")
      )
    }
    if (requestedRole == UserRole.WORKSHOP_PARTNER && workshopId.isNullOrBlank()) {
      runCatching { firebaseAuth?.signOut() }
      return Result.failure(
        IllegalStateException("No Admin-approved Workshop Partner or Staff account is linked to $resolvedEmail. Please register your workshop or ask your Workshop Owner to add your email in HRMS Staff Directory.")
      )
    }

    val user = User(
      id = fbUser.uid,
      name = finalName,
      email = resolvedEmail,
      phone = resolvedPhone,
      role = resolvedRole,
      workshopId = workshopId,
      authProvider = provider
    )
    return Result.success(user)
  }

  // Signs in with Apple through Firebase Auth OAuthProvider.
  suspend fun signInWithAppleProvider(
    activity: Activity,
    requestedRole: UserRole = UserRole.CUSTOMER
  ): Result<User> {
    val auth = firebaseAuth ?: return Result.failure(IllegalStateException("Firebase Auth unavailable"))
    return try {
      val provider = OAuthProvider.newBuilder("apple.com").apply {
        scopes = listOf("email", "name")
      }.build()

      val pendingTask = auth.pendingAuthResult
      val authResult = if (pendingTask != null) {
        pendingTask.awaitTask()
      } else {
        auth.startActivityForSignInWithProvider(activity, provider).awaitTask()
      }

      val fbUser = authResult.user
        ?: return Result.failure(IllegalStateException("Sign in with Apple did not return a linked Apple account."))

      val profileMap = authResult.additionalUserInfo?.profile
      val profileEmail = (profileMap?.get("email") as? String)?.trim().orEmpty()
      val profileFirstName = (profileMap?.get("first_name") as? String)?.trim().orEmpty()
      val profileLastName = (profileMap?.get("last_name") as? String)?.trim().orEmpty()
      val profileFullName = listOf(profileFirstName, profileLastName).filter { it.isNotBlank() }.joinToString(" ")

      val validated = resolveAndValidateFirebaseSession(
        fbUser = fbUser,
        requestedRole = requestedRole,
        provider = AuthProvider.APPLE,
        fallbackName = profileFullName.ifBlank { null },
        fallbackEmail = profileEmail.ifBlank { null }
      )
      validated.onSuccess { user ->
        setAuthenticatedUser(user)
        addNotification(
          AppNotification(
            id = "notif_${System.currentTimeMillis()}",
            recipientUserId = user.id,
            recipientRole = user.role,
            title = "Sign in with Apple Successful",
            message = "Signed in with your Apple Account (${user.email.ifBlank { user.name }}).",
            type = "SYSTEM",
            timestamp = "Just now"
          )
        )
      }
      validated
    } catch (e: Exception) {
      Log.e(TAG, "Apple Sign-In OAuth error: ${e.message}", e)
      val raw = e.message.orEmpty()
      val friendly = when {
        raw.contains("canceled", ignoreCase = true) || raw.contains("cancelled", ignoreCase = true) ->
          "Sign in with Apple was cancelled."
        raw.contains("OPERATION_NOT_ALLOWED", ignoreCase = true) || raw.contains("invalid-credential", ignoreCase = true) ->
          "Sign in with Apple provider is not yet enabled in Firebase Console (Authentication -> Sign-in method -> Apple)."
        else -> e.localizedMessage ?: "Sign in with Apple failed. Please try again."
      }
      Result.failure(IllegalStateException(friendly, e))
    }
  }

  suspend fun submitWorkshopRegistrationRequest(
    workshopName: String,
    ownerName: String,
    email: String,
    phone: String,
    password: String,
    address: String = "",
    city: String = "Coimbatore",
    gstNumber: String = "",
    authProvider: String = "EMAIL_PASSWORD"
  ): Result<WorkshopRegistrationRequest> {
    val cleanWsName = workshopName.trim()
    val cleanOwner = ownerName.trim()
    val cleanEmail = email.trim().lowercase()
    val cleanPhone = normalizeIndianPhoneE164(phone)

    if (cleanWsName.length < 2) return Result.failure(IllegalArgumentException("Please enter your workshop / garage name."))
    if (cleanOwner.length < 2) return Result.failure(IllegalArgumentException("Please enter the workshop owner's full name."))
    if (!cleanEmail.contains("@") || !cleanEmail.contains(".")) return Result.failure(IllegalArgumentException("Please enter a valid email address."))
    if (cleanPhone.filter { it.isDigit() }.length < 10) return Result.failure(IllegalArgumentException("Please enter a valid 10-digit mobile number."))
    if (authProvider == "EMAIL_PASSWORD" && password.length < 6) {
      return Result.failure(IllegalArgumentException("Password must be at least 6 characters."))
    }

    val exclusivity = checkRoleExclusivity(cleanEmail, cleanPhone, UserRole.WORKSHOP_PARTNER, isSignUp = true)
    if (exclusivity is RoleExclusivityCheck.Blocked) {
      return Result.failure(IllegalStateException(exclusivity.reason))
    }

    try {
      val payload = hashMapOf<String, Any>(
        "workshopName" to cleanWsName,
        "ownerName" to cleanOwner,
        "email" to cleanEmail,
        "phone" to cleanPhone,
        "password" to password,
        "address" to address.trim(),
        "city" to city.trim().ifBlank { "Coimbatore" },
        "gstNumber" to gstNumber.trim().uppercase(),
        "authProvider" to authProvider
      )
      val fnRes = functions.getHttpsCallable("submitWorkshopRegistration").call(payload).awaitTask()
      val map = fnRes.data as? Map<*, *>
      val refNumber = (map?.get("referenceNumber") as? String)?.takeIf { it.isNotBlank() }
        ?: generateLocalVerificationRef()
      val emailStatus = (map?.get("emailNotificationStatus") as? String)?.ifBlank { "QUEUED" } ?: "QUEUED"
      val request = WorkshopRegistrationRequest(
        referenceNumber = refNumber,
        workshopName = cleanWsName,
        ownerName = cleanOwner,
        email = cleanEmail,
        phone = cleanPhone,
        address = address.trim(),
        city = city.trim().ifBlank { "Coimbatore" },
        gstNumber = gstNumber.trim().uppercase(),
        authProvider = authProvider,
        status = ApprovalStatus.PENDING,
        emailNotificationStatus = emailStatus,
        createdAt = "Just now",
        updatedAt = "Just now"
      )
      _workshopRegistrations.value = listOf(request) + _workshopRegistrations.value.filterNot { it.referenceNumber == refNumber }
      return Result.success(request)
    } catch (fnEx: com.google.firebase.functions.FirebaseFunctionsException) {
      if (fnEx.code == com.google.firebase.functions.FirebaseFunctionsException.Code.ALREADY_EXISTS ||
        fnEx.code == com.google.firebase.functions.FirebaseFunctionsException.Code.PERMISSION_DENIED ||
        fnEx.code == com.google.firebase.functions.FirebaseFunctionsException.Code.INVALID_ARGUMENT
      ) {
        return Result.failure(IllegalStateException(fnEx.message ?: "Workshop registration rejected."))
      }
      Log.w(TAG, "submitWorkshopRegistration fallback (${fnEx.code}): ${fnEx.message}")
    } catch (e: Exception) {
      Log.w(TAG, "submitWorkshopRegistration fallback: ${e.message}")
    }

    val db = firestoreDb ?: return Result.failure(
      IllegalStateException("Cloud Firestore is unavailable. Please check your internet connection and try again.")
    )
    val refNumber = generateLocalVerificationRef()
    val request = WorkshopRegistrationRequest(
      referenceNumber = refNumber,
      workshopName = cleanWsName,
      ownerName = cleanOwner,
      email = cleanEmail,
      phone = cleanPhone,
      address = address.trim(),
      city = city.trim().ifBlank { "Coimbatore" },
      gstNumber = gstNumber.trim().uppercase(),
      authProvider = authProvider,
      status = ApprovalStatus.PENDING,
      emailNotificationStatus = "QUEUED",
      createdAt = "Just now",
      updatedAt = "Just now"
    )
    try {
      db.collection("workshopRegistrations").document(refNumber).set(
        hashMapOf<String, Any>(
          "referenceNumber" to refNumber,
          "workshopName" to cleanWsName,
          "ownerName" to cleanOwner,
          "email" to cleanEmail,
          "phone" to cleanPhone,
          "address" to address.trim(),
          "city" to city.trim().ifBlank { "Coimbatore" },
          "state" to "Tamil Nadu",
          "pincode" to "",
          "gstNumber" to gstNumber.trim().uppercase(),
          "authProvider" to authProvider,
          "status" to "PENDING_VERIFICATION",
          "emailNotificationStatus" to "QUEUED",
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp()
        )
      ).awaitTask()
    } catch (err: Exception) {
      handleFirestoreError(err, "create", "workshopRegistrations/$refNumber")
      return Result.failure(
        IllegalStateException("Could not submit workshop verification to Cloud Firestore: ${err.localizedMessage ?: "Please check network and retry."}")
      )
    }
    _workshopRegistrations.value = listOf(request) + _workshopRegistrations.value.filterNot { it.referenceNumber == refNumber }
    return Result.success(request)
  }

  suspend fun refreshWorkshopRegistrations(): Result<List<WorkshopRegistrationRequest>> {
    val db = firestoreDb ?: return Result.success(_workshopRegistrations.value)
    if (firebaseAuth?.currentUser == null) return Result.success(_workshopRegistrations.value)
    return try {
      val snap = db.collection("workshopRegistrations").get().awaitTask()
      val parsed = snap.documents
        .mapNotNull { it.toWorkshopRegistrationOrNull() }
        .sortedWith(compareBy<WorkshopRegistrationRequest> { it.status != ApprovalStatus.PENDING }.thenByDescending { it.referenceNumber })
      _workshopRegistrations.value = parsed
      _cloudSyncStatus.value = CloudSyncStatus.LIVE
      _lastCloudError.value = null
      Result.success(parsed)
    } catch (e: Exception) {
      handleFirestoreError(e, "list", "workshopRegistrations")
      Result.failure(e)
    }
  }

  suspend fun approveWorkshopRegistration(referenceNumber: String): Result<String> {
    val refId = referenceNumber.trim()
    val existing = _workshopRegistrations.value.find { it.referenceNumber == refId }
    try {
      val fnRes = functions.getHttpsCallable("approveWorkshopRegistration")
        .call(mapOf("referenceNumber" to refId))
        .awaitTask()
      val map = fnRes.data as? Map<*, *>
      val wsId = (map?.get("workshopId") as? String)?.ifBlank { "ws_${refId.lowercase()}" } ?: "ws_${refId.lowercase()}"
      val uid = map?.get("uid") as? String
      _workshopRegistrations.value = _workshopRegistrations.value.map {
        if (it.referenceNumber == refId) it.copy(status = ApprovalStatus.APPROVED, approvedWorkshopId = wsId, approvedUid = uid, updatedAt = "Just now") else it
      }
      logAudit(
        actionType = AuditActionType.WORKSHOP_APPROVED,
        actorName = _authSession.value.currentUser?.name ?: "Platform Admin",
        actorRole = UserRole.ADMIN,
        entityName = existing?.workshopName ?: refId,
        description = "Verified & approved workshop ($refId); provisioned live on Firebase Auth & Firestore."
      )
      return Result.success(wsId)
    } catch (fnEx: com.google.firebase.functions.FirebaseFunctionsException) {
      if (fnEx.code == com.google.firebase.functions.FirebaseFunctionsException.Code.PERMISSION_DENIED ||
        fnEx.code == com.google.firebase.functions.FirebaseFunctionsException.Code.FAILED_PRECONDITION
      ) {
        return Result.failure(IllegalStateException(fnEx.message ?: "Admin approval failed."))
      }
      Log.w(TAG, "approveWorkshopRegistration fallback (${fnEx.code}): ${fnEx.message}")
    } catch (e: Exception) {
      Log.w(TAG, "approveWorkshopRegistration fallback: ${e.message}")
    }
    return Result.failure(IllegalStateException("Could not reach Cloud Function approveWorkshopRegistration."))
  }

  suspend fun rejectWorkshopRegistration(referenceNumber: String, rejectionReason: String): Result<Unit> {
    val refId = referenceNumber.trim()
    val cleanReason = rejectionReason.trim()
    if (cleanReason.isBlank()) return Result.failure(IllegalArgumentException("Please enter a rejection reason."))
    try {
      functions.getHttpsCallable("rejectWorkshopRegistration")
        .call(mapOf("referenceNumber" to refId, "rejectionReason" to cleanReason))
        .awaitTask()
      _workshopRegistrations.value = _workshopRegistrations.value.map {
        if (it.referenceNumber == refId) it.copy(status = ApprovalStatus.REJECTED, rejectionReason = cleanReason, updatedAt = "Just now") else it
      }
      logAudit(
        actionType = AuditActionType.WORKSHOP_REJECTED,
        actorName = _authSession.value.currentUser?.name ?: "Platform Admin",
        actorRole = UserRole.ADMIN,
        entityName = refId,
        description = "Rejected workshop application ($refId). Reason: $cleanReason"
      )
      return Result.success(Unit)
    } catch (e: Exception) {
      Log.e(TAG, "rejectWorkshopRegistration failed: ${e.message}", e)
      return Result.failure(e)
    }
  }

  private fun formatDocTimestamp(doc: com.google.firebase.firestore.DocumentSnapshot, field: String, fallback: String): String {
    return when (val raw = doc.get(field)) {
      is com.google.firebase.Timestamp -> SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US).format(raw.toDate())
      is Date -> SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US).format(raw)
      is String -> raw.takeIf { it.isNotBlank() } ?: fallback
      else -> fallback
    }
  }

  private fun com.google.firebase.firestore.DocumentSnapshot.toWorkshopRegistrationOrNull(): WorkshopRegistrationRequest? {
    val ref = (get("referenceNumber") as? String)?.takeIf { it.isNotBlank() } ?: id
    val wsName = (get("workshopName") as? String)?.takeIf { it.isNotBlank() } ?: return null
    val statusRaw = (get("status") as? String)?.uppercase() ?: "PENDING_VERIFICATION"
    val parsedStatus = when (statusRaw) {
      "APPROVED" -> ApprovalStatus.APPROVED
      "REJECTED" -> ApprovalStatus.REJECTED
      else -> ApprovalStatus.PENDING
    }
    val createdStr = formatDocTimestamp(this, "createdAt", "Recently")
    val updatedStr = formatDocTimestamp(this, "updatedAt", createdStr)
    return WorkshopRegistrationRequest(
      referenceNumber = ref,
      workshopName = wsName,
      ownerName = (get("ownerName") as? String) ?: "",
      email = (get("email") as? String) ?: "",
      phone = (get("phone") as? String) ?: "",
      address = (get("address") as? String) ?: "",
      city = (get("city") as? String) ?: "Coimbatore",
      state = (get("state") as? String) ?: "Tamil Nadu",
      pincode = (get("pincode") as? String) ?: "",
      gstNumber = (get("gstNumber") as? String) ?: "",
      authProvider = (get("authProvider") as? String) ?: "EMAIL_PASSWORD",
      status = parsedStatus,
      rejectionReason = get("rejectionReason") as? String,
      emailNotificationStatus = (get("emailNotificationStatus") as? String) ?: "QUEUED",
      createdAt = createdStr,
      updatedAt = updatedStr,
      approvedWorkshopId = get("approvedWorkshopId") as? String,
      approvedUid = get("approvedUid") as? String
    )
  }

  sealed class IdentityBindingStatus {
    object Valid : IdentityBindingStatus()
    data class PhoneAlreadyLinked(val linkedEmail: String) : IdentityBindingStatus()
    data class EmailAlreadyLinked(val linkedPhone: String) : IdentityBindingStatus()
  }

  suspend fun checkIdentityBinding(email: String, phone: String): IdentityBindingStatus {
    val cleanEmail = email.trim().lowercase()
    val cleanPhone = phone.trim().replace(" ", "").replace("-", "")
    val formattedPhone = if (cleanPhone.startsWith("+91")) cleanPhone else "+91$cleanPhone"
    val db = firestoreDb

    if (db != null) {
      try {
        // 1. Check phone mapping
        val phoneDoc = db.collection("phone_mappings").document(cleanPhone).get().awaitTask()
        if (phoneDoc.exists()) {
          val existingEmail = phoneDoc.getString("email")?.trim()?.lowercase()
          if (!existingEmail.isNullOrBlank() && existingEmail != cleanEmail) {
            return IdentityBindingStatus.PhoneAlreadyLinked(existingEmail)
          }
        }

        // 2. Check email mapping
        val safeEmailKey = cleanEmail.replace(".", "_at_").replace("@", "_domain_")
        val emailDoc = db.collection("email_mappings").document(safeEmailKey).get().awaitTask()
        if (emailDoc.exists()) {
          val existingPhone = emailDoc.getString("phone")?.trim()
          if (!existingPhone.isNullOrBlank()) {
            val cleanExistingPhone = existingPhone.replace(" ", "").replace("-", "")
            if (cleanExistingPhone != cleanPhone && cleanExistingPhone != formattedPhone) {
              return IdentityBindingStatus.EmailAlreadyLinked(existingPhone)
            }
          }
        }

        // 3. Redundancy check in users collection
        val phoneSnap = db.collection("users").whereEqualTo("phone", formattedPhone).limit(1).get().awaitTask()
        if (!phoneSnap.isEmpty) {
          val uEmail = phoneSnap.documents[0].getString("email")?.trim()?.lowercase()
          if (!uEmail.isNullOrBlank() && uEmail != cleanEmail) {
            return IdentityBindingStatus.PhoneAlreadyLinked(uEmail)
          }
        }

        val emailSnap = db.collection("users").whereEqualTo("email", cleanEmail).limit(1).get().awaitTask()
        if (!emailSnap.isEmpty) {
          val uPhone = emailSnap.documents[0].getString("phone")?.trim()
          if (!uPhone.isNullOrBlank()) {
            val cleanUPhone = uPhone.replace(" ", "").replace("-", "")
            if (cleanUPhone != cleanPhone && cleanUPhone != formattedPhone) {
              return IdentityBindingStatus.EmailAlreadyLinked(uPhone)
            }
          }
        }
      } catch (e: Exception) {
        Log.w(TAG, "checkIdentityBinding query warning: ${e.message}")
      }
    }
    return IdentityBindingStatus.Valid
  }

  suspend fun findExistingPhoneForEmail(email: String): String? {
    val cleanEmail = email.trim().lowercase()
    val db = firestoreDb ?: return null
    return try {
      val safeEmailKey = cleanEmail.replace(".", "_at_").replace("@", "_domain_")
      val doc = db.collection("email_mappings").document(safeEmailKey).get().awaitTask()
      if (doc.exists()) {
        doc.getString("phone")
      } else {
        val userSnap = db.collection("users").whereEqualTo("email", cleanEmail).limit(1).get().awaitTask()
        if (!userSnap.isEmpty) userSnap.documents[0].getString("phone") else null
      }
    } catch (e: Exception) {
      null
    }
  }

  suspend fun findExistingEmailForPhone(phone: String): String? {
    val cleanPhone = phone.trim().replace(" ", "").replace("-", "")
    val db = firestoreDb ?: return null
    return try {
      val doc = db.collection("phone_mappings").document(cleanPhone).get().awaitTask()
      if (doc.exists()) {
        doc.getString("email")
      } else {
        val formatted = if (cleanPhone.startsWith("+91")) cleanPhone else "+91$cleanPhone"
        val userSnap = db.collection("users").whereEqualTo("phone", formatted).limit(1).get().awaitTask()
        if (!userSnap.isEmpty) userSnap.documents[0].getString("email") else null
      }
    } catch (e: Exception) {
      null
    }
  }

  suspend fun recordIdentityBinding(
    uid: String,
    email: String,
    phone: String,
    name: String,
    role: UserRole
  ): Result<Unit> {
    val cleanEmail = email.trim().lowercase()
    val cleanPhone = phone.trim().replace(" ", "").replace("-", "")
    val formattedPhone = if (cleanPhone.startsWith("+91")) cleanPhone else "+91$cleanPhone"
    val db = firestoreDb ?: return Result.success(Unit)

    return try {
      val safeEmailKey = cleanEmail.replace(".", "_at_").replace("@", "_domain_")
      val batch = db.batch()

      val phoneRef = db.collection("phone_mappings").document(cleanPhone)
      batch.set(phoneRef, hashMapOf(
        "phone" to formattedPhone,
        "email" to cleanEmail,
        "uid" to uid,
        "linkedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
      ))

      val emailRef = db.collection("email_mappings").document(safeEmailKey)
      batch.set(emailRef, hashMapOf(
        "phone" to formattedPhone,
        "email" to cleanEmail,
        "uid" to uid,
        "linkedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
      ))

      val userRef = db.collection("users").document(uid)
      batch.set(userRef, hashMapOf(
        "uid" to uid,
        "email" to cleanEmail,
        "phone" to formattedPhone,
        "name" to name,
        "role" to role.name,
        "updatedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
      ), com.google.firebase.firestore.SetOptions.merge())

      batch.commit().awaitTask()
      Log.d(TAG, "Strict identity binding recorded: $cleanEmail <-> $formattedPhone")
      Result.success(Unit)
    } catch (e: Exception) {
      Log.e(TAG, "Error recording identity binding: ${e.message}", e)
      Result.failure(e)
    }
  }

  suspend fun restoreSession(): Boolean {
    val fbUser = firebaseAuth?.currentUser ?: return false
    val db = firestoreDb
    return try {
      val claims = runCatching { fbUser.getIdToken(false).awaitTask().claims }.getOrNull()
      val claimRole = (claims?.get("role") as? String)?.lowercase()
      var role = when (claimRole) {
        "admin" -> UserRole.ADMIN
        "partner" -> UserRole.WORKSHOP_PARTNER
        else -> UserRole.CUSTOMER
      }
      var name = fbUser.displayName ?: "User"
      var email = fbUser.email ?: ""
      var phone = fbUser.phoneNumber ?: ""
      var workshopId: String? = (claims?.get("workshopId") as? String)?.takeIf { it.isNotBlank() }

      if (db != null) {
        try {
          val userDoc = db.collection("users").document(fbUser.uid).get().awaitTask()
          if (userDoc.exists()) {
            val roleStr = userDoc.getString("role") ?: "CUSTOMER"
            role = when (roleStr.uppercase()) {
              "ADMIN" -> UserRole.ADMIN
              "WORKSHOP_PARTNER", "PARTNER" -> UserRole.WORKSHOP_PARTNER
              else -> role
            }
            name = userDoc.getString("name")?.takeIf { it.isNotBlank() } ?: name
            email = userDoc.getString("email")?.takeIf { it.isNotBlank() } ?: email
            phone = userDoc.getString("phone")?.takeIf { it.isNotBlank() } ?: phone
            workshopId = userDoc.getString("workshopId")?.takeIf { it.isNotBlank() } ?: workshopId
            if (userDoc.getBoolean("isStaffAccount") == true) {
              val sRole = runCatching { EmployeeRole.valueOf(userDoc.getString("staffRole") ?: "") }.getOrNull()
              if (sRole != null) setActiveStaffRole(sRole, userDoc.getString("staffEmployeeId"))
            }
          }
          if (role == UserRole.WORKSHOP_PARTNER && (workshopId.isNullOrBlank() || workshopId == "ws_1")) {
            val ownedSnap = runCatching {
              db.collection("workshops").whereEqualTo("ownerUserId", fbUser.uid).limit(1).get().awaitTask()
            }.getOrNull()
            val ownedWsId = ownedSnap?.documents?.firstOrNull()?.id
            if (!ownedWsId.isNullOrBlank()) {
              workshopId = ownedWsId
            }
          }
        } catch (dbEx: Exception) {
          Log.w(TAG, "restoreSession Firestore read warning: ${dbEx.message}")
        }
      }

      val user = User(
        id = fbUser.uid,
        name = name,
        email = email,
        phone = phone,
        role = role,
        workshopId = workshopId ?: if (role == UserRole.WORKSHOP_PARTNER) "ws_1" else null,
        authProvider = if (fbUser.phoneNumber != null) AuthProvider.PHONE else AuthProvider.EMAIL_PASSWORD
      )
      setAuthenticatedUser(user)
      true
    } catch (e: Exception) {
      Log.w(TAG, "restoreSession error: ${e.message}")
      false
    }
  }

  private fun normalizeIndianPhoneE164(raw: String): String {
    val digits = raw.filter { it.isDigit() }
    if (digits.isBlank()) return ""
    val last10 = if (digits.length >= 10) digits.takeLast(10) else digits
    return if (last10.length == 10) "+91$last10" else "+$digits"
  }

  private suspend fun resolveUnifiedPhoneSessionViaFunction(phone: String? = null): Map<*, *>? {
    return try {
      val data = hashMapOf<String, Any>()
      if (!phone.isNullOrBlank()) data["phone"] = phone.trim()
      val result = functions.getHttpsCallable("resolveUnifiedPhoneSession").call(data).awaitTask()
      result.data as? Map<*, *>
    } catch (e: Exception) {
      Log.w(TAG, "resolveUnifiedPhoneSession warning: ${e.message}")
      null
    }
  }

  suspend fun syncPhoneWithEmailViaFunction(phone: String, name: String, role: UserRole) {
    val e164 = normalizeIndianPhoneE164(phone)
    if (e164.isBlank()) return
    try {
      functions.getHttpsCallable("syncPhoneWithEmailAccount").call(
        mapOf(
          "phone" to e164,
          "name" to name.trim(),
          "role" to role.name
        )
      ).awaitTask()
    } catch (e: Exception) {
      Log.w(TAG, "syncPhoneWithEmailAccount warning: ${e.message}")
    }
  }

  suspend fun ensureWorkshopPartnerViaFunction(
    name: String,
    phone: String,
    workshopName: String? = null,
    preferredWorkshopId: String? = null
  ): Map<*, *>? {
    return try {
      val payload = hashMapOf<String, Any>(
        "name" to name.trim(),
        "phone" to normalizeIndianPhoneE164(phone)
      )
      if (!workshopName.isNullOrBlank()) payload["workshopName"] = workshopName.trim()
      if (!preferredWorkshopId.isNullOrBlank()) payload["preferredWorkshopId"] = preferredWorkshopId.trim()
      val result = functions.getHttpsCallable("ensureWorkshopPartnerProfile").call(payload).awaitTask()
      result.data as? Map<*, *>
    } catch (e: Exception) {
      Log.w(TAG, "ensureWorkshopPartnerProfile warning: ${e.message}")
      null
    }
  }

  suspend fun signInWithPhoneCredential(
    credential: PhoneAuthCredential,
    name: String,
    requestedRole: UserRole,
    workshopName: String? = null
  ): Result<User> {
    val auth = firebaseAuth ?: return Result.failure(IllegalStateException("Firebase Auth unavailable"))
    return try {
      val authResult = auth.signInWithCredential(credential).awaitTask()
      var fbUser = authResult.user ?: return Result.failure(Exception("Phone Auth returned null user"))
      val rawPhone = fbUser.phoneNumber ?: ""

      // Unify Phone OTP session with any pre-existing Email/Password (or Google) account sharing this number.
      val unifiedRes = resolveUnifiedPhoneSessionViaFunction(rawPhone)
      val unifiedProfile = unifiedRes?.get("profile") as? Map<*, *>
      val customToken = (unifiedRes?.get("customToken") as? String)?.trim().orEmpty()
      if (customToken.isNotEmpty()) {
        runCatching {
          val swapped = auth.signInWithCustomToken(customToken).awaitTask()
          swapped.user?.let { fbUser = it }
        }
      }

      val tokenResult = fbUser.getIdToken(true).awaitTask()
      val claims = tokenResult.claims
      val roleClaim = claims["role"] as? String
      val workshopIdClaim = claims["workshopId"] as? String

      val db = firestoreDb
      var resolvedRole = requestedRole
      var resolvedName = (unifiedProfile?.get("name") as? String)?.takeIf { it.isNotBlank() }
        ?: name.ifBlank { "User ${fbUser.phoneNumber?.takeLast(4) ?: ""}" }
      var resolvedEmail = (unifiedProfile?.get("email") as? String)?.takeIf { it.isNotBlank() }
        ?: fbUser.email
        ?: ""
      var resolvedPhone = normalizeIndianPhoneE164(
        (unifiedProfile?.get("phone") as? String)?.takeIf { it.isNotBlank() } ?: rawPhone
      )
      var workshopId = (unifiedProfile?.get("workshopId") as? String)?.takeIf { it.isNotBlank() }
        ?: workshopIdClaim

      (unifiedProfile?.get("role") as? String)?.let { pRole ->
        resolvedRole = when (pRole.uppercase()) {
          "ADMIN" -> UserRole.ADMIN
          "WORKSHOP_PARTNER", "PARTNER" -> UserRole.WORKSHOP_PARTNER
          else -> resolvedRole
        }
      }

      if (db != null) {
        try {
          val userDoc = db.collection("users").document(fbUser.uid).get().awaitTask()
          if (userDoc.exists()) {
            val roleStr = userDoc.getString("role")
            resolvedRole = when (roleStr?.uppercase()) {
              "ADMIN" -> UserRole.ADMIN
              "WORKSHOP_PARTNER", "PARTNER" -> UserRole.WORKSHOP_PARTNER
              else -> resolvedRole
            }
            resolvedName = userDoc.getString("name")?.takeIf { it.isNotBlank() } ?: resolvedName
            resolvedEmail = userDoc.getString("email")?.takeIf { it.isNotBlank() } ?: resolvedEmail
            resolvedPhone = userDoc.getString("phone")?.takeIf { it.isNotBlank() } ?: resolvedPhone
            workshopId = userDoc.getString("workshopId")?.takeIf { it.isNotBlank() } ?: workshopId
          } else {
            if (requestedRole == UserRole.ADMIN) {
              resolvedRole = UserRole.CUSTOMER
            }
            if (resolvedRole == UserRole.CUSTOMER) {
              val userData = hashMapOf<String, Any>(
                "uid" to fbUser.uid,
                "name" to resolvedName,
                "phone" to resolvedPhone,
                "role" to resolvedRole.name,
                "authProvider" to "PHONE",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
              )
              if (resolvedEmail.isNotBlank()) userData["email"] = resolvedEmail
              db.collection("users").document(fbUser.uid).set(userData, SetOptions.merge()).awaitTask()
            }
          }
        } catch (dbEx: Exception) {
          Log.w(TAG, "Firestore user profile in phone auth warning: ${dbEx.message}")
        }
      }

      if (roleClaim != null) {
        resolvedRole = when (roleClaim.lowercase()) {
          "admin" -> UserRole.ADMIN
          "partner" -> UserRole.WORKSHOP_PARTNER
          else -> resolvedRole
        }
      }

      if (resolvedRole == UserRole.WORKSHOP_PARTNER && workshopId.isNullOrBlank()) {
        val staffMatch = resolveStaffCloudAccess(fbUser, resolvedEmail, resolvedPhone)
        if (staffMatch != null) {
          workshopId = staffMatch.workshopId
          if (staffMatch.name.isNotBlank()) resolvedName = staffMatch.name
          setActiveStaffRole(staffMatch.role, staffMatch.employeeDocId)
        } else {
          val partnerRes = ensureWorkshopPartnerViaFunction(resolvedName, resolvedPhone, workshopName, workshopId)
          workshopId = (partnerRes?.get("workshopId") as? String)?.takeIf { it.isNotBlank() } ?: "ws_1"
          val pToken = (partnerRes?.get("customToken") as? String)?.trim().orEmpty()
          if (pToken.isNotEmpty()) {
            runCatching { auth.signInWithCustomToken(pToken).awaitTask() }
          }
        }
      }

      val user = User(
        id = fbUser.uid,
        name = resolvedName,
        email = resolvedEmail.ifBlank { "${resolvedPhone.replace("+", "")}@nandhiapp.co.in" },
        phone = resolvedPhone,
        role = resolvedRole,
        workshopId = workshopId,
        authProvider = AuthProvider.PHONE
      )

      setAuthenticatedUser(user)
      Result.success(user)
    } catch (e: Exception) {
      Log.e(TAG, "Phone Auth credential error: ${e.message}", e)
      Result.failure(e)
    }
  }

  /** Permanently deletes the signed-in account and personal data on the backend (Play/App Store requirement). */
  suspend fun deleteMyAccountViaFunction(): Result<Unit> {
    return try {
      functions.getHttpsCallable("deleteMyAccount").call().awaitTask()
      Result.success(Unit)
    } catch (e: Exception) {
      Log.e(TAG, "deleteMyAccount error: ${e.message}", e)
      Result.failure(e)
    }
  }

  suspend fun sendPhoneOtpViaFunction(phone: String): Result<String> {
    return try {
      val data = mapOf("phone" to phone)
      val result = functions.getHttpsCallable("sendOtp").call(data).awaitTask()
      val map = result.data as? Map<*, *>
      val msg = map?.get("message") as? String ?: "OTP sent successfully"
      Result.success(msg)
    } catch (e: Exception) {
      Log.e(TAG, "sendOtp error: ${e.message}", e)
      Result.failure(e)
    }
  }

  suspend fun verifyPhoneOtpViaFunction(phone: String, otp: String): Result<Boolean> {
    return try {
      val data = mapOf("phone" to phone, "otp" to otp)
      val result = functions.getHttpsCallable("verifyOtp").call(data).awaitTask()
      val map = result.data as? Map<*, *>
      val verified = map?.get("verified") as? Boolean ?: false
      Result.success(verified)
    } catch (e: Exception) {
      Log.e(TAG, "verifyOtp error: ${e.message}", e)
      Result.failure(e)
    }
  }

  suspend fun uploadImageToFirebaseStorage(uri: Uri, storagePath: String): Result<String> {
    return try {
      val ref = storage.reference.child(storagePath)
      ref.putFile(uri).awaitTask()
      val downloadUrl = ref.downloadUrl.awaitTask().toString()
      Result.success(downloadUrl)
    } catch (e: Exception) {
      Log.e(TAG, "Firebase Storage upload error: ${e.message}", e)
      Result.failure(e)
    }
  }

  suspend fun applyCouponViaFunction(couponCode: String, bookingAmount: Int, workshopId: String? = null): Result<Int> {
    return try {
      val data = mutableMapOf<String, Any>(
        "couponCode" to couponCode,
        "bookingAmount" to bookingAmount
      )
      if (!workshopId.isNullOrBlank()) {
        data["workshopId"] = workshopId
      }
      val result = functions.getHttpsCallable("applyCoupon").call(data).awaitTask()
      val map = result.data as? Map<*, *>
      val discount = (map?.get("discountAmount") as? Number)?.toInt() ?: 0
      Result.success(discount)
    } catch (e: Exception) {
      Log.w(TAG, "Server applyCoupon failed: ${e.message}")
      Result.failure(e)
    }
  }

  suspend fun advanceBookingStatusViaFunction(bookingId: String, targetStatus: String, reason: String? = null): Result<Boolean> {
    return try {
      val data = mutableMapOf<String, Any>(
        "bookingId" to bookingId,
        "targetStatus" to targetStatus
      )
      if (!reason.isNullOrBlank()) {
        data["reason"] = reason
      }
      functions.getHttpsCallable("advanceBookingStatus").call(data).awaitTask()
      Result.success(true)
    } catch (e: Exception) {
      Log.e(TAG, "advanceBookingStatus failed: ${e.message}", e)
      Result.failure(e)
    }
  }

  suspend fun lookupVehicleViaFunction(regNumber: String): Result<VahanVehicleDetails?> {
    return try {
      val data = mapOf("regNumber" to regNumber)
      val result = functions.getHttpsCallable("lookupVehicle").call(data).awaitTask()
      val resMap = result.data as? Map<*, *>
      val vMap = resMap?.get("vehicle") as? Map<*, *>
      if (vMap != null) {
        val details = VahanVehicleDetails(
          regNumber = vMap["regNumber"] as? String ?: regNumber,
          make = vMap["make"] as? String ?: "Hyundai",
          model = vMap["model"] as? String ?: "Creta",
          year = (vMap["year"] as? Number)?.toInt() ?: 2023,
          vehicleType = try { VehicleType.valueOf(vMap["vehicleType"] as? String ?: "CAR") } catch (_: Exception) { VehicleType.CAR },
          fuelType = try { FuelType.valueOf(vMap["fuelType"] as? String ?: "PETROL") } catch (_: Exception) { FuelType.PETROL },
          tyreSize = vMap["tyreSize"] as? String ?: "195/65 R15",
          registrationDate = vMap["registrationDate"] as? String ?: "15 Mar 2023",
          insuranceExpiryDate = vMap["insuranceExpiryDate"] as? String ?: "14 Mar 2027",
          pollutionExpiryDate = vMap["pollutionExpiryDate"] as? String ?: "15 Oct 2026",
          fitnessExpiryDate = vMap["fitnessExpiryDate"] as? String ?: "14 Mar 2038",
          rtoOffice = vMap["rtoOffice"] as? String ?: "Coimbatore RTO",
          ownerNameMasked = vMap["ownerNameMasked"] as? String ?: "S**** P*******"
        )
        Result.success(details)
      } else {
        Result.success(null)
      }
    } catch (e: Exception) {
      Log.w(TAG, "Server vehicle lookup failed: ${e.message}")
      Result.failure(e)
    }
  }

  suspend fun signInWithEmailAndRole(
    email: String,
    pass: String,
    requestedRole: UserRole = UserRole.CUSTOMER
  ): Result<User> {
    val cleanEmail = email.trim()
    val auth = firebaseAuth ?: return Result.failure(
      IllegalStateException("Firebase Auth is unavailable in current environment.")
    )

    return try {
      val authResult = auth.signInWithEmailAndPassword(cleanEmail, pass).awaitTask()
      val fbUser = authResult.user ?: return Result.failure(IllegalStateException("Sign-in returned null user"))
      val tokenResult = fbUser.getIdToken(true).awaitTask()
      val claims = tokenResult.claims
      val roleClaim = claims["role"] as? String
      val workshopIdClaim = claims["workshopId"] as? String

      var resolvedRole = when (requestedRole) {
        UserRole.WORKSHOP_PARTNER -> UserRole.WORKSHOP_PARTNER
        UserRole.ADMIN -> UserRole.ADMIN
        else -> UserRole.CUSTOMER
      }
      var resolvedName = fbUser.displayName?.takeIf { it.isNotBlank() } ?: cleanEmail.substringBefore("@")
      var resolvedPhone = normalizeIndianPhoneE164(fbUser.phoneNumber ?: "")
      var workshopId = workshopIdClaim

      val db = firestoreDb
      if (requestedRole == UserRole.ADMIN) {
        val verifyRes = verifyAdminSessionViaFunction()
        val authorizedByFunction = verifyRes?.get("authorized") == true
        var authorizedFallback = isRootAdminEmail(fbUser.email ?: cleanEmail) || roleClaim.equals("admin", ignoreCase = true)
        if (!authorizedByFunction && !authorizedFallback && db != null) {
          try {
            val adminDoc = db.collection("admin_accounts").document(fbUser.uid).get().awaitTask()
            if (adminDoc.exists() && adminDoc.getBoolean("isActive") != false) {
              authorizedFallback = true
              resolvedName = adminDoc.getString("name")?.takeIf { it.isNotBlank() } ?: resolvedName
              val aPhone = adminDoc.getString("phone")?.takeIf { it.isNotBlank() }
              if (!aPhone.isNullOrBlank()) resolvedPhone = normalizeIndianPhoneE164(aPhone)
            } else {
              val userDoc = db.collection("users").document(fbUser.uid).get().awaitTask()
              if (userDoc.getString("role")?.equals("ADMIN", ignoreCase = true) == true) {
                authorizedFallback = true
              }
            }
          } catch (_: Exception) {}
        }
        if (!authorizedByFunction && !authorizedFallback) {
          runCatching { auth.signOut() }
          return Result.failure(
            SecurityException("Access denied. Only authorized NandhiApp owner/support or approved admin accounts can access Admin login.")
          )
        }
        val customToken = (verifyRes?.get("customToken") as? String)?.trim().orEmpty()
        if (customToken.isNotEmpty()) {
          runCatching {
            auth.signInWithCustomToken(customToken).awaitTask()
            auth.currentUser?.getIdToken(true)?.awaitTask()
          }
        }
        resolvedName = (verifyRes?.get("name") as? String)?.takeIf { it.isNotBlank() } ?: resolvedName
        val vPhone = (verifyRes?.get("phone") as? String)?.takeIf { it.isNotBlank() }
        if (!vPhone.isNullOrBlank()) resolvedPhone = normalizeIndianPhoneE164(vPhone)
        resolvedRole = UserRole.ADMIN
      } else {
        if (db != null) {
          try {
            val userDoc = db.collection("users").document(fbUser.uid).get().awaitTask()
            if (userDoc.exists()) {
              val storedRole = userDoc.getString("role")?.uppercase().orEmpty()
              resolvedRole = when {
                requestedRole == UserRole.CUSTOMER && isRootAdminEmail(fbUser.email ?: cleanEmail) -> UserRole.CUSTOMER
                storedRole == "ADMIN" -> UserRole.ADMIN
                storedRole == "WORKSHOP_PARTNER" || storedRole == "PARTNER" -> UserRole.WORKSHOP_PARTNER
                else -> if (requestedRole == UserRole.WORKSHOP_PARTNER) UserRole.WORKSHOP_PARTNER else UserRole.CUSTOMER
              }
              resolvedName = userDoc.getString("name")?.takeIf { it.isNotBlank() } ?: resolvedName
              val docPhone = userDoc.getString("phone")?.takeIf { it.isNotBlank() }
              if (!docPhone.isNullOrBlank()) resolvedPhone = normalizeIndianPhoneE164(docPhone)
              workshopId = userDoc.getString("workshopId")?.takeIf { it.isNotBlank() } ?: workshopId
              if (requestedRole == UserRole.WORKSHOP_PARTNER && resolvedRole == UserRole.CUSTOMER) {
                runCatching { auth.signOut() }
                return Result.failure(
                  IllegalStateException("This account ($cleanEmail) is already registered as a Customer login. One account cannot be added or used under Workshop Partner login.")
                )
              }
              if (requestedRole == UserRole.CUSTOMER && resolvedRole == UserRole.WORKSHOP_PARTNER) {
                runCatching { auth.signOut() }
                return Result.failure(
                  IllegalStateException("This account ($cleanEmail) is already registered as a Workshop Partner login. One account cannot be used for Customer login.")
                )
              }
            } else if (resolvedRole == UserRole.CUSTOMER) {
              val userData = hashMapOf<String, Any>(
                "uid" to fbUser.uid,
                "name" to resolvedName,
                "email" to (fbUser.email ?: cleanEmail),
                "phone" to resolvedPhone,
                "role" to resolvedRole.name,
                "authProvider" to "EMAIL_PASSWORD",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
              )
              db.collection("users").document(fbUser.uid).set(userData, SetOptions.merge()).awaitTask()
            }
          } catch (dbEx: Exception) {
            Log.w(TAG, "Firestore user profile lookup warning: ${dbEx.message}")
          }
        }

        if (roleClaim != null && !(requestedRole == UserRole.CUSTOMER && isRootAdminEmail(fbUser.email ?: cleanEmail))) {
          resolvedRole = when (roleClaim.lowercase()) {
            "admin" -> UserRole.ADMIN
            "partner" -> UserRole.WORKSHOP_PARTNER
            else -> resolvedRole
          }
        }

        var matchedStaffAccount = false
        if (resolvedRole == UserRole.WORKSHOP_PARTNER) {
          if (db != null) {
            val staffMatch = if (workshopId.isNullOrBlank()) {
              resolveStaffCloudAccess(fbUser, fbUser.email ?: cleanEmail, resolvedPhone)
            } else {
              val existingUserDoc = runCatching { db.collection("users").document(fbUser.uid).get().awaitTask() }.getOrNull()
              if (existingUserDoc?.getBoolean("isStaffAccount") == true) {
                matchedStaffAccount = true
                val sRole = runCatching { EmployeeRole.valueOf(existingUserDoc.getString("staffRole") ?: "") }.getOrNull()
                if (sRole != null) setActiveStaffRole(sRole, existingUserDoc.getString("staffEmployeeId"))
              }
              null
            }
            if (staffMatch != null) {
              matchedStaffAccount = true
              workshopId = staffMatch.workshopId
              if (staffMatch.name.isNotBlank()) resolvedName = staffMatch.name
              setActiveStaffRole(staffMatch.role, staffMatch.employeeDocId)
            }
          }
          if (!matchedStaffAccount) {
            val partnerRes = ensureWorkshopPartnerViaFunction(resolvedName, resolvedPhone, null, workshopId)
            workshopId = (partnerRes?.get("workshopId") as? String)?.takeIf { it.isNotBlank() } ?: workshopId ?: "ws_1"
            val customToken = (partnerRes?.get("customToken") as? String)?.trim().orEmpty()
            if (customToken.isNotEmpty()) {
              runCatching {
                auth.signInWithCustomToken(customToken).awaitTask()
                auth.currentUser?.getIdToken(true)?.awaitTask()
              }
            }
          }
        }
      }

      val user = User(
        id = fbUser.uid,
        name = resolvedName,
        email = fbUser.email ?: cleanEmail,
        phone = resolvedPhone,
        role = resolvedRole,
        workshopId = workshopId,
        authProvider = AuthProvider.EMAIL_PASSWORD
      )
      setAuthenticatedUser(user)
      Result.success(user)
    } catch (e: Exception) {
      Log.e(TAG, "Email sign-in failed: ${e.message}", e)
      Result.failure(e)
    }
  }

  private suspend fun verifyAdminSessionViaFunction(): Map<*, *>? {
    return try {
      val res = functions.getHttpsCallable("verifyAdminSession").call(emptyMap<String, Any>()).awaitTask()
      res.data as? Map<*, *>
    } catch (e: Exception) {
      Log.w(TAG, "verifyAdminSession call warning: ${e.message}")
      null
    }
  }

  suspend fun registerWithEmailAndRole(
    name: String,
    email: String,
    pass: String,
    phone: String,
    role: UserRole,
    workshopName: String? = null
  ): Result<User> {
    if (role == UserRole.ADMIN) {
      return Result.failure(
        SecurityException("Public Admin account registration is disabled. Please sign in with an authorized Admin account.")
      )
    }
    if (role == UserRole.WORKSHOP_PARTNER) {
      return Result.failure(
        IllegalStateException("Workshop Partner accounts require Admin background verification before creation. Please use submitWorkshopRegistrationRequest.")
      )
    }
    val cleanEmail = email.trim()
    val cleanName = name.trim().ifBlank { cleanEmail.substringBefore("@") }
    val cleanPhone = normalizeIndianPhoneE164(phone)
    val exclusivity = checkRoleExclusivity(cleanEmail, cleanPhone, UserRole.CUSTOMER, isSignUp = true)
    if (exclusivity is RoleExclusivityCheck.Blocked) {
      return Result.failure(IllegalStateException(exclusivity.reason))
    }
    val auth = firebaseAuth ?: return Result.failure(
      IllegalStateException("Firebase Auth is unavailable in current environment.")
    )
    return try {
      val authResult = auth.createUserWithEmailAndPassword(cleanEmail, pass).awaitTask()
      val fbUser = authResult.user ?: return Result.failure(IllegalStateException("Registration returned null user"))
      runCatching {
        val profile = com.google.firebase.auth.UserProfileChangeRequest.Builder()
          .setDisplayName(cleanName)
          .build()
        fbUser.updateProfile(profile).awaitTask()
      }

      val resolvedRole = role
      var workshopId: String? = if (resolvedRole == UserRole.WORKSHOP_PARTNER) "ws_1" else null

      val db = firestoreDb
      if (db != null && resolvedRole == UserRole.CUSTOMER) {
        try {
          val userData = hashMapOf<String, Any>(
            "uid" to fbUser.uid,
            "name" to cleanName,
            "email" to (fbUser.email ?: cleanEmail),
            "phone" to cleanPhone,
            "role" to resolvedRole.name,
            "authProvider" to "EMAIL_PASSWORD",
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
          )
          db.collection("users").document(fbUser.uid).set(userData, SetOptions.merge()).awaitTask()
        } catch (dbEx: Exception) {
          Log.w(TAG, "Firestore user profile create warning: ${dbEx.message}")
        }
      }

      if (cleanPhone.isNotBlank()) {
        syncPhoneWithEmailViaFunction(cleanPhone, cleanName, resolvedRole)
      }

      if (resolvedRole == UserRole.WORKSHOP_PARTNER) {
        val partnerRes = ensureWorkshopPartnerViaFunction(cleanName, cleanPhone, workshopName, workshopId)
        workshopId = (partnerRes?.get("workshopId") as? String)?.takeIf { it.isNotBlank() } ?: "ws_1"
        val customToken = (partnerRes?.get("customToken") as? String)?.trim().orEmpty()
        if (customToken.isNotEmpty()) {
          runCatching { auth.signInWithCustomToken(customToken).awaitTask() }
        }
      }

      val user = User(
        id = fbUser.uid,
        name = cleanName,
        email = fbUser.email ?: cleanEmail,
        phone = cleanPhone,
        role = resolvedRole,
        workshopId = workshopId,
        authProvider = AuthProvider.EMAIL_PASSWORD
      )
      setAuthenticatedUser(user)
      Result.success(user)
    } catch (e: Exception) {
      Log.e(TAG, "Email registration failed: ${e.message}", e)
      Result.failure(e)
    }
  }

  suspend fun changeUserPassword(currentPassword: String, newPassword: String): Result<Unit> {
    if (newPassword.length < 6) {
      return Result.failure(IllegalArgumentException("New password must be at least 6 characters."))
    }
    val auth = firebaseAuth ?: return Result.failure(IllegalStateException("Firebase Auth unavailable."))
    val fbUser = auth.currentUser ?: return Result.failure(IllegalStateException("Please sign in to change your password."))
    return try {
      val email = fbUser.email?.trim().orEmpty()
      val hasPasswordProvider = fbUser.providerData.any { it.providerId == EmailAuthProvider.PROVIDER_ID }
      if (hasPasswordProvider && email.isNotBlank() && currentPassword.isNotBlank()) {
        val cred = EmailAuthProvider.getCredential(email, currentPassword)
        fbUser.reauthenticate(cred).awaitTask()
      }
      var clientUpdated = false
      try {
        fbUser.updatePassword(newPassword).awaitTask()
        clientUpdated = true
      } catch (_: Exception) {}
      try {
        functions.getHttpsCallable("updateAccountPassword")
          .call(mapOf("newPassword" to newPassword))
          .awaitTask()
      } catch (fnErr: Exception) {
        if (!clientUpdated) throw fnErr
      }
      firestoreDb?.collection("users")?.document(fbUser.uid)?.set(
        mapOf("updatedAt" to FieldValue.serverTimestamp()),
        SetOptions.merge()
      )
      Result.success(Unit)
    } catch (e: Exception) {
      Log.e(TAG, "changeUserPassword failed: ${e.message}", e)
      Result.failure(e)
    }
  }

  suspend fun createSubAdminAccount(
    name: String,
    email: String,
    password: String,
    phone: String
  ): Result<AdminAccountRecord> {
    return try {
      val payload = mapOf(
        "name" to name.trim(),
        "email" to email.trim().lowercase(),
        "password" to password,
        "phone" to phone.trim()
      )
      val res = functions.getHttpsCallable("createAdminAccount").call(payload).awaitTask()
      val resMap = res.data as? Map<*, *> ?: emptyMap<String, Any>()
      val acc = resMap["account"] as? Map<*, *> ?: emptyMap<String, Any>()
      val record = AdminAccountRecord(
        uid = acc["uid"]?.toString().orEmpty(),
        email = acc["email"]?.toString() ?: email.trim().lowercase(),
        name = acc["name"]?.toString() ?: name.trim(),
        phone = acc["phone"]?.toString() ?: phone.trim(),
        isRootAdmin = acc["isRootAdmin"] as? Boolean ?: false,
        canCreateAdmins = acc["canCreateAdmins"] as? Boolean ?: false,
        isActive = acc["isActive"] as? Boolean ?: true,
        createdByEmail = acc["createdByEmail"]?.toString().orEmpty()
      )
      if (record.uid.isNotBlank()) {
        _adminAccounts.value = (_adminAccounts.value.filterNot { it.uid == record.uid } + record)
      }
      Result.success(record)
    } catch (e: Exception) {
      Log.e(TAG, "createSubAdminAccount failed: ${e.message}", e)
      Result.failure(e)
    }
  }

  suspend fun fetchAdminAccounts(): Result<List<AdminAccountRecord>> {
    return try {
      val res = functions.getHttpsCallable("listAdminAccounts").call(emptyMap<String, Any>()).awaitTask()
      val resMap = res.data as? Map<*, *> ?: emptyMap<String, Any>()
      val rawList = (resMap["accounts"] as? List<*>) ?: emptyList<Any>()
      val parsed = rawList.mapNotNull { item ->
        val m = item as? Map<*, *> ?: return@mapNotNull null
        AdminAccountRecord(
          uid = m["uid"]?.toString().orEmpty(),
          email = m["email"]?.toString().orEmpty(),
          name = m["name"]?.toString().orEmpty(),
          phone = m["phone"]?.toString().orEmpty(),
          isRootAdmin = m["isRootAdmin"] as? Boolean ?: false,
          canCreateAdmins = m["canCreateAdmins"] as? Boolean ?: false,
          isActive = m["isActive"] as? Boolean ?: true,
          createdByEmail = m["createdByEmail"]?.toString().orEmpty()
        )
      }
      _adminAccounts.value = parsed
      Result.success(parsed)
    } catch (e: Exception) {
      Log.w(TAG, "fetchAdminAccounts warning: ${e.message}")
      Result.failure(e)
    }
  }

  suspend fun toggleSubAdminAccountStatus(targetUid: String, isActive: Boolean): Result<Unit> {
    return try {
      functions.getHttpsCallable("toggleAdminAccountStatus")
        .call(mapOf("targetUid" to targetUid, "isActive" to isActive))
        .awaitTask()
      _adminAccounts.value = _adminAccounts.value.map {
        if (it.uid == targetUid) it.copy(isActive = isActive) else it
      }
      Result.success(Unit)
    } catch (e: Exception) {
      Log.e(TAG, "toggleSubAdminAccountStatus failed: ${e.message}", e)
      Result.failure(e)
    }
  }

  fun syncUserPreferencesToCloud(isDarkMode: Boolean? = null, isBiometricEnabled: Boolean? = null) {
    val db = firestoreDb ?: return
    val currentUser = _authSession.value.currentUser ?: return
    if (firebaseAuth?.currentUser == null) return
    val payload = mutableMapOf<String, Any>(
      "uid" to currentUser.id,
      "currentLocation" to _currentLocation.value,
      "dismissedBroadcastIds" to _dismissedBroadcastIds.value.toList(),
      "verifiedJobCardBookingIds" to _verifiedJobCardBookingIds.value.toList(),
      "updatedAt" to FieldValue.serverTimestamp()
    )
    _userLatitude.value?.let { payload["userLatitude"] = it }
    _userLongitude.value?.let { payload["userLongitude"] = it }
    if (isDarkMode != null) payload["isDarkMode"] = isDarkMode
    if (isBiometricEnabled != null) payload["isBiometricEnabled"] = isBiometricEnabled
    db.collection("userPreferences").document(currentUser.id).set(payload, SetOptions.merge())
  }

  fun logout() {
    val currentUser = _authSession.value.currentUser
    if (currentUser != null) {
      try {
        com.example.service.NandhiFirebaseMessagingService.unregisterDeviceToken(currentUser.id)
      } catch (_: Throwable) {}
    }
    stopAllFirestoreListeners()
    try {
      firebaseAuth?.signOut()
    } catch (_: Throwable) {}
    _authSession.value = AuthSession(currentUser = null, isAuthenticated = false, token = null)
    _currentRole.value = UserRole.CUSTOMER
    _isRootAdminSession.value = false
    _adminAccounts.value = emptyList()
    _wallet.value = Wallet(balance = 0.0, currency = "INR")
    _scratchCards.value = emptyList()
    _vehicles.value = emptyList()
    _bookings.value = emptyList()
    _reminders.value = emptyList()
    _notifications.value = emptyList()
  }

  fun startScopedFirestoreListeners(user: User) {
    val db = firestoreDb
    if (db == null) {
      ShopRepository.hydrateLocalCachesForUser(user)
      return
    }
    stopAllFirestoreListeners()
    _cloudSyncStatus.value = CloudSyncStatus.SYNCING

    try {
      // Public listeners (allowed for all roles & pre-auth catalog preview)
      attachCollectionListener(db.collection("workshops"), "workshops", { it.toWorkshopOrNull() }) { parsed, _ ->
        if (parsed.isNotEmpty()) {
          val resolved = applyLocalWorkshopOverrides(parsed)
          _workshops.value = resolved
          val disabledMap = resolved.associate { ws -> ws.id to ws.disabledTimeSlots.toSet() }
          _disabledWorkshopSlots.value = _disabledWorkshopSlots.value + disabledMap
          val curUser = _authSession.value.currentUser
          val liveFbUid = firebaseAuth?.currentUser?.uid
          if (curUser != null && curUser.role == UserRole.WORKSHOP_PARTNER && liveFbUid != null) {
            val currentWsId = _partnerWorkshopId.value.trim()
            val currentMatch = resolved.find { it.id == currentWsId }
            val ownsCurrent = currentMatch != null && (
              currentMatch.ownerUserId == liveFbUid ||
                (curUser.email.isNotBlank() && currentMatch.email.equals(curUser.email, ignoreCase = true)) ||
                curUser.workshopId == currentMatch.id
              )
            if (!ownsCurrent) {
              val ownedWs = resolved.find { it.ownerUserId == liveFbUid }
                ?: resolved.find { curUser.workshopId != null && it.id == curUser.workshopId }
                ?: resolved.find { curUser.email.isNotBlank() && it.email.equals(curUser.email, ignoreCase = true) }
              if (ownedWs != null && ownedWs.id != currentWsId) {
                _partnerWorkshopId.value = ownedWs.id
                if (curUser.workshopId != ownedWs.id) {
                  _authSession.value = _authSession.value.copy(currentUser = curUser.copy(workshopId = ownedWs.id))
                }
              }
            }
          }
        }
      }
      attachCollectionListener(db.collection("reviews"), "reviews", { it.toReviewOrNull() }) { parsed, _ ->
        if (parsed.isNotEmpty()) _reviews.value = parsed
      }

      // Guard protected queries behind verified FirebaseAuth user so debug mock logins
      // without FirebaseAuth never flood logs with PERMISSION_DENIED errors.
      val fbUser = firebaseAuth?.currentUser

      // Start Online Shop & Admin Product Management listeners (respecting FirebaseAuth status)
      ShopRepository.startListeners(db, user, hasFirebaseAuth = fbUser != null)

      if (fbUser == null) {
        _cloudSyncStatus.value = CloudSyncStatus.LIVE
        return
      }

      attachCollectionListener(db.collection("broadcasts"), "broadcasts", { it.toBroadcastNotificationOrNull() }) { parsed, _ ->
        if (parsed.isNotEmpty()) _broadcastNotifications.value = parsed
      }
      attachCollectionListener(db.collection("coupons"), "coupons", { it.toOfferCouponOrNull() }) { parsed, _ ->
        if (parsed.isNotEmpty()) _coupons.value = parsed
      }

      // Live User Profile + Cloud Preferences + Wallet/Transactions/ScratchCards Sync Across Devices
      activeSnapshotListeners += db.collection("users").document(user.id).addSnapshotListener { doc, _ ->
        if (doc != null && doc.exists()) {
          val cur = _authSession.value.currentUser
          if (cur != null && cur.id == user.id) {
            val cloudName = doc.getString("name")?.takeIf { it.isNotBlank() } ?: cur.name
            val cloudPhone = doc.getString("phone")?.takeIf { it.isNotBlank() } ?: cur.phone
            val cloudEmail = doc.getString("email")?.takeIf { it.isNotBlank() } ?: cur.email
            val cloudWsId = doc.getString("workshopId")?.takeIf { it.isNotBlank() } ?: cur.workshopId
            val updated = cur.copy(name = cloudName, phone = cloudPhone, email = cloudEmail, workshopId = cloudWsId)
            if (updated != cur) {
              _authSession.value = _authSession.value.copy(currentUser = updated)
              saveUserProfileOverride(updated)
            }
          }
        }
      }

      activeSnapshotListeners += db.collection("userPreferences").document(user.id).addSnapshotListener { doc, _ ->
        if (doc != null && doc.exists()) {
          val loc = doc.getString("currentLocation")?.takeIf { it.isNotBlank() }
          if (loc != null) _currentLocation.value = loc
          val lat = doc.getDouble("userLatitude")
          val lon = doc.getDouble("userLongitude")
          if (lat != null && lon != null) {
            _userLatitude.value = lat
            _userLongitude.value = lon
          }
          val dismissed = (doc.get("dismissedBroadcastIds") as? List<*>)?.mapNotNull { it?.toString() }?.toSet()
          if (dismissed != null) _dismissedBroadcastIds.value = _dismissedBroadcastIds.value + dismissed
          val verifiedJcs = (doc.get("verifiedJobCardBookingIds") as? List<*>)?.mapNotNull { it?.toString() }?.toSet()
          if (verifiedJcs != null) _verifiedJobCardBookingIds.value = _verifiedJobCardBookingIds.value + verifiedJcs
        }
      }

      activeSnapshotListeners += db.collection("wallets").document(user.id).addSnapshotListener { doc, _ ->
        if (doc != null && doc.exists()) {
          val bal = doc.getDouble("balance") ?: _wallet.value.balance
          val cur = doc.getString("currency") ?: "INR"
          _wallet.value = _wallet.value.copy(balance = bal, currency = cur)
        }
      }

      activeSnapshotListeners += db.collection("wallets").document(user.id).collection("transactions")
        .addSnapshotListener { snap, _ ->
          if (snap != null) {
            val txs = snap.documents.mapNotNull { d ->
              val id = d.getString("id") ?: d.id
              WalletTransaction(
                id = id,
                type = d.getString("type") ?: "CREDIT",
                amount = d.getDouble("amount") ?: (d.getLong("amount")?.toDouble() ?: 0.0),
                source = d.getString("source") ?: "WALLET",
                description = d.getString("description") ?: "",
                createdAt = d.getLong("createdAt") ?: System.currentTimeMillis(),
                expiresAt = d.getLong("expiresAt")
              )
            }.sortedByDescending { it.createdAt }
            if (txs.isNotEmpty()) {
              _wallet.value = _wallet.value.copy(transactions = txs)
            }
          }
        }

      activeSnapshotListeners += db.collection("wallets").document(user.id).collection("scratchCards")
        .addSnapshotListener { snap, _ ->
          if (snap != null && !snap.isEmpty) {
            val cards = snap.documents.mapNotNull { d ->
              ScratchCard(
                id = d.getString("id") ?: d.id,
                title = d.getString("title") ?: "Reward Card",
                rewardText = d.getString("rewardText") ?: "",
                rewardAmount = (d.getLong("rewardAmount") ?: 0L).toInt(),
                isScratched = d.getBoolean("isScratched") ?: false
              )
            }
            if (cards.isNotEmpty()) _scratchCards.value = cards
          }
        }

      when (user.role) {
        UserRole.CUSTOMER -> {
          attachCollectionListener(
            db.collection("notifications").whereEqualTo("recipientUserId", user.id),
            "notifications/customer",
            { it.toAppNotificationOrNull() }
          ) { parsed, _ ->
            _notifications.value = parsed
          }

          attachCollectionListener(
            db.collection("vehicles").whereEqualTo("userId", user.id),
            "vehicles",
            { it.toVehicleOrNull() }
          ) { parsed, _ ->
            _vehicles.value = parsed
            val defaultId = parsed.firstOrNull { it.isDefault }?.id ?: parsed.firstOrNull()?.id
            if (defaultId != null && parsed.none { it.id == _selectedVehicleId.value }) {
              _selectedVehicleId.value = defaultId
            } else if (parsed.isEmpty()) {
              _selectedVehicleId.value = ""
            }
          }

          attachCollectionListener(
            db.collection("bookings").whereEqualTo("customerId", user.id),
            "bookings/customer",
            { it.toBookingOrNull() }
          ) { parsed, _ ->
            _bookings.value = parsed
          }

          attachCollectionListener(
            db.collection("maintenanceReminders").whereEqualTo("userId", user.id),
            "maintenanceReminders",
            { it.toMaintenanceReminderOrNull() }
          ) { parsed, _ ->
            _reminders.value = parsed
          }

          attachCollectionListener(
            db.collection("odometerReadings").whereEqualTo("customerId", user.id),
            "odometerReadings/customer",
            { it.toOdometerReadingOrNull() }
          ) { parsed, _ ->
            _odometerReadings.value = parsed
          }

          attachCollectionListener(
            db.collection("estimates").whereEqualTo("customerId", user.id),
            "estimates/customer",
            { it.toEstimateOrNull() }
          ) { parsed, _ ->
            _estimates.value = parsed
          }

          attachCollectionListener(
            db.collection("payments").whereEqualTo("customerId", user.id),
            "payments/customer",
            { it.toPaymentOrNull() }
          ) { parsed, _ ->
            _payments.value = parsed
          }

          attachCollectionListener(
            db.collection("jobCards").whereEqualTo("customerId", user.id),
            "jobCards/customer",
            { it.toJobCardOrNull() }
          ) { parsed, _ ->
            _jobCards.value = parsed
          }

          attachCollectionListener(
            db.collection("customerFeedbacks").whereEqualTo("customerId", user.id),
            "customerFeedbacks/customer",
            { it.toCustomerFeedbackRecordOrNull() }
          ) { parsed, _ ->
            _customerFeedbacks.value = parsed
          }
        }

        UserRole.WORKSHOP_PARTNER -> {
          val wsId = user.workshopId ?: _partnerWorkshopId.value.ifBlank { "ws_1" }
          if (autoSeedOnPartnerLogin) {
            CoroutineScope(Dispatchers.IO).launch {
              seedWorkshopDefaultsIfUnseeded(db, wsId)
            }
          }

          attachCollectionListener(
            db.collection("notifications").whereEqualTo("workshopId", wsId),
            "notifications/partner",
            { it.toAppNotificationOrNull() }
          ) { parsed, _ ->
            _notifications.value = parsed
          }

          attachCollectionListener(
            db.collection("bookings").whereEqualTo("workshopId", wsId),
            "bookings/partner",
            { it.toBookingOrNull() }
          ) { parsed, _ ->
            _bookings.value = parsed
          }

          // Workshop CRM
          attachCollectionListener(
            db.collection("workshopCustomers").whereEqualTo("workshopId", wsId),
            "workshopCustomers",
            { it.toWorkshopCustomerOrNull() }
          ) { parsed, _ ->
            _workshopCustomers.value = parsed
          }

          attachCollectionListener(
            db.collection("serviceReminderLeads").whereEqualTo("workshopId", wsId),
            "serviceReminderLeads",
            { it.toServiceReminderLeadOrNull() }
          ) { parsed, _ ->
            _serviceReminderLeads.value = parsed
          }

          attachCollectionListener(
            db.collection("customerInquiries").whereEqualTo("workshopId", wsId),
            "customerInquiries",
            { it.toCustomerInquiryLeadOrNull() }
          ) { parsed, _ ->
            _customerInquiries.value = parsed
          }

          attachCollectionListener(
            db.collection("customerFeedbacks").whereEqualTo("workshopId", wsId),
            "customerFeedbacks/partner",
            { it.toCustomerFeedbackRecordOrNull() }
          ) { parsed, _ ->
            _customerFeedbacks.value = parsed
          }

          // Workshop ERP
          attachCollectionListener(
            db.collection("workshopBays").whereEqualTo("workshopId", wsId),
            "workshopBays",
            { it.toWorkshopBayOrNull() }
          ) { parsed, _ ->
            _workshopBays.value = parsed
          }

          attachCollectionListener(
            db.collection("inventoryItems").whereEqualTo("workshopId", wsId),
            "inventoryItems",
            { it.toSparePartInventoryItemOrNull() }
          ) { parsed, _ ->
            _inventoryItems.value = parsed
          }

          attachCollectionListener(
            db.collection("stockMovements").whereEqualTo("workshopId", wsId),
            "stockMovements",
            { it.toStockMovementOrNull() }
          ) { parsed, _ ->
            _stockMovements.value = parsed
          }

          attachCollectionListener(
            db.collection("suppliers").whereEqualTo("workshopId", wsId),
            "suppliers",
            { it.toSupplierOrNull() }
          ) { parsed, _ ->
            _suppliers.value = parsed
          }

          attachCollectionListener(
            db.collection("purchaseOrders").whereEqualTo("workshopId", wsId),
            "purchaseOrders",
            { it.toPurchaseOrderOrNull() }
          ) { parsed, _ ->
            _purchaseOrders.value = parsed
          }

          attachCollectionListener(
            db.collection("goodsReceipts").whereEqualTo("workshopId", wsId),
            "goodsReceipts",
            { it.toGoodsReceiptOrNull() }
          ) { parsed, _ ->
            _goodsReceipts.value = parsed
          }

          attachCollectionListener(
            db.collection("supplierPayments").whereEqualTo("workshopId", wsId),
            "supplierPayments",
            { it.toSupplierPaymentOrNull() }
          ) { parsed, _ ->
            _supplierPayments.value = parsed
          }

          attachCollectionListener(
            db.collection("workshopExpenses").whereEqualTo("workshopId", wsId),
            "workshopExpenses",
            { it.toWorkshopExpenseOrNull() }
          ) { parsed, _ ->
            _workshopExpenses.value = parsed
          }

          attachCollectionListener(
            db.collection("jobCards").whereEqualTo("workshopId", wsId),
            "jobCards/partner",
            { it.toJobCardOrNull() }
          ) { parsed, _ ->
            _jobCards.value = parsed
          }

          attachCollectionListener(
            db.collection("estimates").whereEqualTo("workshopId", wsId),
            "estimates/partner",
            { it.toEstimateOrNull() }
          ) { parsed, _ ->
            _estimates.value = parsed
          }

          attachCollectionListener(
            db.collection("payments").whereEqualTo("workshopId", wsId),
            "payments/partner",
            { it.toPaymentOrNull() }
          ) { parsed, _ ->
            _payments.value = parsed
          }

          attachCollectionListener(
            db.collection("auditEvents").whereEqualTo("workshopId", wsId),
            "auditEvents",
            { it.toAuditEventOrNull() }
          ) { parsed, _ ->
            _auditEvents.value = parsed
          }

          attachCollectionListener(
            db.collection("odometerReadings").whereEqualTo("workshopId", wsId),
            "odometerReadings/partner",
            { it.toOdometerReadingOrNull() }
          ) { parsed, _ ->
            _odometerReadings.value = parsed
          }

          // Workshop HRMS
          attachCollectionListener(
            db.collection("workshopEmployees").whereEqualTo("workshopId", wsId),
            "workshopEmployees",
            { it.toWorkshopEmployeeOrNull() }
          ) { parsed, _ ->
            _workshopEmployees.value = parsed
          }

          attachCollectionListener(
            db.collection("dailyAttendance").whereEqualTo("workshopId", wsId),
            "dailyAttendance",
            { it.toDailyAttendanceRecordOrNull() }
          ) { parsed, _ ->
            _dailyAttendance.value = parsed
          }

          attachCollectionListener(
            db.collection("leaveApplications").whereEqualTo("workshopId", wsId),
            "leaveApplications",
            { it.toLeaveApplicationOrNull() }
          ) { parsed, _ ->
            _leaveApplications.value = parsed
          }

          attachCollectionListener(
            db.collection("approvalRequests").whereEqualTo("workshopId", wsId),
            "approvalRequests/partner",
            { it.toApprovalRequestOrNull() }
          ) { parsed, _ ->
            _approvalRequests.value = parsed
          }

          attachCollectionListener(
            db.collection("settlementWithdrawals").whereEqualTo("workshopId", wsId),
            "settlementWithdrawals/partner",
            { it.toSettlementWithdrawalOrNull() }
          ) { parsed, _ ->
            _settlementWithdrawals.value = parsed
          }
        }

        UserRole.ADMIN -> {
          attachCollectionListener(
            db.collection("workshopRegistrations"),
            "workshopRegistrations/admin",
            { it.toWorkshopRegistrationOrNull() }
          ) { parsed, _ ->
            _workshopRegistrations.value = parsed.sortedWith(
              compareBy<WorkshopRegistrationRequest> { it.status != ApprovalStatus.PENDING }
                .thenByDescending { it.referenceNumber }
            )
          }

          attachCollectionListener(
            db.collection("approvalRequests"),
            "approvalRequests/admin",
            { it.toApprovalRequestOrNull() }
          ) { parsed, _ ->
            _approvalRequests.value = parsed
          }

          attachCollectionListener(
            db.collection("bookings"),
            "bookings/admin",
            { it.toBookingOrNull() }
          ) { parsed, _ ->
            _bookings.value = parsed
          }

          attachCollectionListener(
            db.collection("notifications"),
            "notifications/admin",
            { it.toAppNotificationOrNull() }
          ) { parsed, _ ->
            _notifications.value = parsed
          }

          attachCollectionListener(
            db.collection("settlementWithdrawals"),
            "settlementWithdrawals/admin",
            { it.toSettlementWithdrawalOrNull() }
          ) { parsed, _ ->
            _settlementWithdrawals.value = parsed
          }

          attachCollectionListener(
            db.collection("adminAuditLogs"),
            "adminAuditLogs/admin",
            { it.toAdminAuditLogOrNull() }
          ) { parsed, _ ->
            if (parsed.isNotEmpty()) _auditLogs.value = parsed
          }

          // Full Cross-Workshop CRM / ERP / HRMS Cloud Oversight for Admin
          attachCollectionListener(
            db.collection("workshopCustomers"),
            "workshopCustomers/admin",
            { it.toWorkshopCustomerOrNull() }
          ) { parsed, _ -> _workshopCustomers.value = parsed }

          attachCollectionListener(
            db.collection("serviceReminderLeads"),
            "serviceReminderLeads/admin",
            { it.toServiceReminderLeadOrNull() }
          ) { parsed, _ -> _serviceReminderLeads.value = parsed }

          attachCollectionListener(
            db.collection("customerInquiries"),
            "customerInquiries/admin",
            { it.toCustomerInquiryLeadOrNull() }
          ) { parsed, _ -> _customerInquiries.value = parsed }

          attachCollectionListener(
            db.collection("customerFeedbacks"),
            "customerFeedbacks/admin",
            { it.toCustomerFeedbackRecordOrNull() }
          ) { parsed, _ -> _customerFeedbacks.value = parsed }

          attachCollectionListener(
            db.collection("workshopBays"),
            "workshopBays/admin",
            { it.toWorkshopBayOrNull() }
          ) { parsed, _ -> _workshopBays.value = parsed }

          attachCollectionListener(
            db.collection("inventoryItems"),
            "inventoryItems/admin",
            { it.toSparePartInventoryItemOrNull() }
          ) { parsed, _ -> _inventoryItems.value = parsed }

          attachCollectionListener(
            db.collection("suppliers"),
            "suppliers/admin",
            { it.toSupplierOrNull() }
          ) { parsed, _ -> _suppliers.value = parsed }

          attachCollectionListener(
            db.collection("purchaseOrders"),
            "purchaseOrders/admin",
            { it.toPurchaseOrderOrNull() }
          ) { parsed, _ -> _purchaseOrders.value = parsed }

          attachCollectionListener(
            db.collection("workshopExpenses"),
            "workshopExpenses/admin",
            { it.toWorkshopExpenseOrNull() }
          ) { parsed, _ -> _workshopExpenses.value = parsed }

          attachCollectionListener(
            db.collection("jobCards"),
            "jobCards/admin",
            { it.toJobCardOrNull() }
          ) { parsed, _ -> _jobCards.value = parsed }

          attachCollectionListener(
            db.collection("estimates"),
            "estimates/admin",
            { it.toEstimateOrNull() }
          ) { parsed, _ -> _estimates.value = parsed }

          attachCollectionListener(
            db.collection("payments"),
            "payments/admin",
            { it.toPaymentOrNull() }
          ) { parsed, _ -> _payments.value = parsed }

          attachCollectionListener(
            db.collection("workshopEmployees"),
            "workshopEmployees/admin",
            { it.toWorkshopEmployeeOrNull() }
          ) { parsed, _ -> _workshopEmployees.value = parsed }

          attachCollectionListener(
            db.collection("dailyAttendance"),
            "dailyAttendance/admin",
            { it.toDailyAttendanceRecordOrNull() }
          ) { parsed, _ -> _dailyAttendance.value = parsed }

          attachCollectionListener(
            db.collection("leaveApplications"),
            "leaveApplications/admin",
            { it.toLeaveApplicationOrNull() }
          ) { parsed, _ -> _leaveApplications.value = parsed }

          attachCollectionListener(
            db.collection("vehicles"),
            "vehicles/admin",
            { it.toVehicleOrNull() }
          ) { parsed, _ -> _vehicles.value = parsed }

          attachCollectionListener(
            db.collection("stockMovements"),
            "stockMovements/admin",
            { it.toStockMovementOrNull() }
          ) { parsed, _ -> _stockMovements.value = parsed }

          attachCollectionListener(
            db.collection("goodsReceipts"),
            "goodsReceipts/admin",
            { it.toGoodsReceiptOrNull() }
          ) { parsed, _ -> _goodsReceipts.value = parsed }

          attachCollectionListener(
            db.collection("supplierPayments"),
            "supplierPayments/admin",
            { it.toSupplierPaymentOrNull() }
          ) { parsed, _ -> _supplierPayments.value = parsed }

          attachCollectionListener(
            db.collection("auditEvents"),
            "auditEvents/admin",
            { it.toAuditEventOrNull() }
          ) { parsed, _ -> _auditEvents.value = parsed }

          attachCollectionListener(
            db.collection("odometerReadings"),
            "odometerReadings/admin",
            { it.toOdometerReadingOrNull() }
          ) { parsed, _ -> _odometerReadings.value = parsed }

          activeSnapshotListeners += db.collection("admin_accounts").addSnapshotListener { snap, _ ->
            if (snap != null) {
              _adminAccounts.value = snap.documents.map { d ->
                AdminAccountRecord(
                  uid = d.getString("uid") ?: d.id,
                  email = d.getString("email").orEmpty(),
                  name = d.getString("name").orEmpty(),
                  phone = d.getString("phone").orEmpty(),
                  isRootAdmin = d.getBoolean("isRootAdmin") ?: isRootAdminEmail(d.getString("email")),
                  canCreateAdmins = d.getBoolean("canCreateAdmins") ?: isRootAdminEmail(d.getString("email")),
                  isActive = d.getBoolean("isActive") != false,
                  createdByEmail = d.getString("createdByEmail").orEmpty()
                )
              }.sortedWith(compareByDescending<AdminAccountRecord> { it.isRootAdmin }.thenBy { it.email })
            }
          }
        }
      }
    } catch (e: Exception) {
      handleFirestoreError(e, "startListeners", "user/${user.id}")
    }
  }

  fun stopAllFirestoreListeners() {
    activeSnapshotListeners.forEach { it.remove() }
    activeSnapshotListeners.clear()
    ShopRepository.stopListeners()
  }

  fun signInWithApple(appleEmail: String, fullName: String, role: UserRole): User {
    // Kept as a clean stub behind a feature flag until iOS ships
    val cleanEmail = appleEmail.trim().lowercase()
    val displayName = fullName.ifBlank {
      if (cleanEmail.contains("@privaterelay.appleid.com")) "Apple User"
      else cleanEmail.substringBefore("@").replaceFirstChar { it.uppercase() }
    }
    val existingUser = _authSession.value.currentUser?.takeIf { it.email.equals(cleanEmail, ignoreCase = true) }
    val user = existingUser ?: User(
      id = "usr_apple_${System.currentTimeMillis()}",
      name = displayName,
      email = cleanEmail,
      phone = "",
      role = role,
      workshopId = if (role == UserRole.WORKSHOP_PARTNER) "ws_1" else null,
      authProvider = AuthProvider.APPLE
    )

    setAuthenticatedUser(user)
    return user
  }

  fun register(
    name: String,
    email: String,
    phone: String,
    role: UserRole,
    workshopName: String? = null,
    userId: String? = null
  ): User {
    val resolvedUid = userId ?: firebaseAuth?.currentUser?.uid ?: "usr_${System.currentTimeMillis()}"
    var wsId: String? = null
    if (role == UserRole.WORKSHOP_PARTNER && !workshopName.isNullOrBlank()) {
      wsId = "ws_${System.currentTimeMillis()}"
      val newWs = Workshop(
        id = wsId,
        name = workshopName,
        ownerName = name,
        phone = phone,
        email = email,
        address = "Cross Cut Road, Gandhipuram",
        locality = "Gandhipuram",
        city = "Coimbatore",
        state = "Tamil Nadu",
        pincode = "641012",
        latitude = 11.0182,
        longitude = 76.9674,
        distanceKm = 2.5,
        rating = 5.0,
        reviewCount = 0,
        startingPrice = 299,
        isVerified = false,
        isOpen = true,
        categories = listOf("cat_align", "cat_tyre", "cat_wash"),
        services = emptyList(),
        approvalStatus = ApprovalStatus.PENDING,
        ownerUserId = resolvedUid
      )
      val list = _workshops.value.toMutableList()
      list.add(newWs)
      _workshops.value = list
      _partnerWorkshopId.value = wsId
      persistDoc("workshops", wsId, newWs.toFirestoreMap())

      // Submit approval request for new workshop
      createApprovalRequest(
        ApprovalRequest(
          id = "req_ws_${System.currentTimeMillis()}",
          workshopId = wsId,
          workshopName = workshopName,
          userId = resolvedUid,
          requestType = ApprovalRequestType.NEW_WORKSHOP,
          entityId = wsId,
          title = "New Workshop Onboarding: $workshopName",
          description = "Workshop registration submitted by $name ($phone).",
          proposedValue = "Business: $workshopName, Owner: $name, Phone: $phone",
          status = ApprovalStatus.PENDING,
          createdAt = "Just now",
          updatedAt = "Just now"
        )
      )
    }

    val user = User(
      id = resolvedUid,
      name = name,
      email = email,
      phone = phone,
      role = role,
      workshopId = wsId,
      authProvider = AuthProvider.EMAIL_PASSWORD
    )

    val userMap = mutableMapOf<String, Any>(
      "uid" to user.id,
      "id" to user.id,
      "name" to user.name,
      "email" to user.email.trim().lowercase(),
      "phone" to user.phone,
      "role" to user.role.name,
      "authProvider" to user.authProvider.name,
      "updatedAt" to FieldValue.serverTimestamp()
    )
    if (!user.workshopId.isNullOrBlank()) {
      userMap["workshopId"] = user.workshopId
    }
    persistDoc("users", user.id, userMap)

    setAuthenticatedUser(user)
    return user
  }


  fun setRole(role: UserRole) {
    _currentRole.value = role
  }

  fun setLocation(loc: String) {
    _currentLocation.value = loc
    _isUsingGpsLocation.value = false
    val matchedWs = _workshops.value.find { ws ->
      ws.locality.isNotBlank() && loc.contains(ws.locality, ignoreCase = true)
    }
    val tnCity = com.example.util.LocationUtils.findTamilNaduCity(loc)
    val lat = matchedWs?.latitude ?: tnCity?.latitude
    val lon = matchedWs?.longitude ?: tnCity?.longitude
    if (lat != null && lon != null) {
      _userLatitude.value = lat
      _userLongitude.value = lon
      _workshops.value = com.example.util.LocationUtils.updateDistancesForUserLocation(lat, lon, _workshops.value)
    }
  }

  fun updateUserCoordinates(latitude: Double, longitude: Double, label: String? = null) {
    _userLatitude.value = latitude
    _userLongitude.value = longitude
    _isUsingGpsLocation.value = true
    val nearestCity = com.example.util.LocationUtils.findNearestTamilNaduCity(latitude, longitude)
    _currentLocation.value = label?.takeIf { it.isNotBlank() } ?: "GPS • ${nearestCity.name}, Tamil Nadu"
    _workshops.value = com.example.util.LocationUtils.updateDistancesForUserLocation(
      latitude,
      longitude,
      _workshops.value
    )
  }

  fun setSelectedVehicle(id: String) {
    _selectedVehicleId.value = id
    val currentUid = firebaseAuth?.currentUser?.uid ?: _authSession.value.currentUser?.id ?: ""
    val updated = _vehicles.value.map { v ->
      val nextDefault = (v.id == id)
      if (v.isDefault != nextDefault) {
        val copy = v.copy(isDefault = nextDefault)
        if (currentUid.isNotBlank() && (copy.userId == currentUid || copy.userId.isBlank())) {
          val stamped = copy.copy(userId = currentUid, customerId = copy.customerId.ifBlank { currentUid })
          persistDoc("vehicles", stamped.id, stamped.toFirestoreMap(currentUid))
          stamped
        } else {
          copy
        }
      } else v
    }
    _vehicles.value = updated
  }

  // Customer visibility filters: only approved workshops, active services, and active offers.
  fun getApprovedWorkshopsForCustomers(): List<Workshop> {
    return _workshops.value
      .filter { it.approvalStatus == ApprovalStatus.APPROVED && it.isVerified }
      .map { ws ->
        ws.copy(
          services = ws.services.filter { it.approvalStatus == ApprovalStatus.APPROVED && it.isAvailable },
          offers = ws.offers.filter { it.status == ApprovalStatus.APPROVED && it.isActive }
        )
      }
  }

  // Workshop service and pricing management

  fun submitNewService(workshopId: String, service: WorkshopService) {
    val ws = _workshops.value.find { it.id == workshopId } ?: return
    val pendingService = service.copy(approvalStatus = ApprovalStatus.PENDING)

    // Add to workshop's services list as PENDING
    val updatedWorkshops = _workshops.value.map { w ->
      if (w.id == workshopId) {
        val updatedServices = w.services.toMutableList()
        updatedServices.add(pendingService)
        w.copy(services = updatedServices)
      } else w
    }
    _workshops.value = updatedWorkshops
    updatedWorkshops.find { it.id == workshopId }?.let { persistWorkshopAndServices(it) }

    // Create approval request for Admin
    val req = ApprovalRequest(
      id = "req_svc_${System.currentTimeMillis()}",
      workshopId = workshopId,
      workshopName = ws.name,
      userId = _authSession.value.currentUser?.id ?: "unknown",
      requestType = ApprovalRequestType.NEW_SERVICE,
      entityId = service.id,
      title = "New Service: ${service.name}",
      description = service.description,
      previousValue = null,
      proposedValue = "Price: ₹${service.standardPrice}" + (service.offerPrice?.let { ", Offer: ₹$it" } ?: "") + ", Duration: ${service.durationMinutes} min",
      status = ApprovalStatus.PENDING,
      createdAt = "Just now",
      updatedAt = "Just now",
      servicePayload = pendingService
    )
    createApprovalRequest(req)

    // Notify Admin
    addNotification(
      AppNotification(
        id = "notif_${System.currentTimeMillis()}",
        recipientRole = UserRole.ADMIN,
        title = "New Service Approval Request",
        message = "${ws.name} submitted '${service.name}' for approval.",
        type = "APPROVAL",
        timestamp = "Just now"
      )
    )

    // Notify Workshop Owner
    addNotification(
      AppNotification(
        id = "notif_ws_${System.currentTimeMillis()}",
        recipientRole = UserRole.WORKSHOP_PARTNER,
        workshopId = workshopId,
        title = "Service Submitted for Review",
        message = "'${service.name}' is submitted and pending Admin approval before going live.",
        type = "APPROVAL",
        timestamp = "Just now"
      )
    )
  }

  fun submitServicePriceChange(workshopId: String, serviceId: String, newStandardPrice: Int, newOfferPrice: Int?) {
    val ws = _workshops.value.find { it.id == workshopId } ?: return
    val svc = ws.services.find { it.id == serviceId } ?: return

    val req = ApprovalRequest(
      id = "req_price_${System.currentTimeMillis()}",
      workshopId = workshopId,
      workshopName = ws.name,
      userId = _authSession.value.currentUser?.id ?: "unknown",
      requestType = ApprovalRequestType.SERVICE_PRICE_CHANGE,
      entityId = serviceId,
      title = "Price Change: ${svc.name}",
      description = "Price revision for ${svc.name}",
      previousValue = "Standard: ₹${svc.standardPrice}" + (svc.offerPrice?.let { ", Offer: ₹$it" } ?: ""),
      proposedValue = "Standard: ₹$newStandardPrice" + (newOfferPrice?.let { ", Offer: ₹$it" } ?: ""),
      status = ApprovalStatus.PENDING,
      createdAt = "Just now",
      updatedAt = "Just now",
      servicePayload = svc.copy(standardPrice = newStandardPrice, offerPrice = newOfferPrice)
    )
    createApprovalRequest(req)

    addNotification(
      AppNotification(
        id = "notif_${System.currentTimeMillis()}",
        recipientRole = UserRole.ADMIN,
        title = "Price Revision Request",
        message = "${ws.name} requested price change for '${svc.name}'.",
        type = "APPROVAL",
        timestamp = "Just now"
      )
    )
  }

  fun submitServiceUpdate(workshopId: String, updatedService: WorkshopService) {
    val ws = _workshops.value.find { it.id == workshopId } ?: return
    val oldSvc = ws.services.find { it.id == updatedService.id } ?: return

    // Mark current service in workshop as PENDING approval
    val pendingService = updatedService.copy(approvalStatus = ApprovalStatus.PENDING)
    val updatedWorkshops = _workshops.value.map { w ->
      if (w.id == workshopId) {
        val list = w.services.map { s ->
          if (s.id == updatedService.id) pendingService else s
        }
        w.copy(services = list)
      } else w
    }
    _workshops.value = updatedWorkshops
    updatedWorkshops.find { it.id == workshopId }?.let { persistWorkshopAndServices(it) }

    val req = ApprovalRequest(
      id = "req_svc_mod_${System.currentTimeMillis()}",
      workshopId = workshopId,
      workshopName = ws.name,
      userId = _authSession.value.currentUser?.id ?: "unknown",
      requestType = ApprovalRequestType.SERVICE_CHANGE,
      entityId = updatedService.id,
      title = "Edit Service: ${updatedService.name}",
      description = updatedService.description,
      previousValue = "${oldSvc.name} - ₹${oldSvc.standardPrice} (${oldSvc.durationMinutes} min)",
      proposedValue = "${updatedService.name} - ₹${updatedService.standardPrice}" + (updatedService.offerPrice?.let { " (Offer ₹$it)" } ?: "") + " (${updatedService.durationMinutes} min)",
      status = ApprovalStatus.PENDING,
      createdAt = "Just now",
      updatedAt = "Just now",
      servicePayload = pendingService
    )
    createApprovalRequest(req)

    addNotification(
      AppNotification(
        id = "notif_svc_edit_${System.currentTimeMillis()}",
        recipientRole = UserRole.ADMIN,
        title = "Service Revision Submitted",
        message = "${ws.name} modified service '${updatedService.name}' for approval.",
        type = "APPROVAL",
        timestamp = "Just now"
      )
    )
  }

  sealed class DeleteServiceResult {
    object Success : DeleteServiceResult()
    data class InactiveOnly(val activeBookingCount: Int) : DeleteServiceResult()
  }

  sealed class DeleteWorkshopResult {
    object Deleted : DeleteWorkshopResult()
    data class DeactivatedDueToBookings(val bookingCount: Int) : DeleteWorkshopResult()
  }

  fun deleteService(workshopId: String, serviceId: String): DeleteServiceResult {
    val ws = _workshops.value.find { it.id == workshopId } ?: return DeleteServiceResult.Success
    val svc = ws.services.find { it.id == serviceId } ?: return DeleteServiceResult.Success

    // Check if this service is referenced in any bookings (historical or active)
    val hasBookings = _bookings.value.any { b ->
      b.workshopId == workshopId && b.services.any { it.id == serviceId }
    }

    if (hasBookings) {
      // Safe handling: Soft-delete/deactivate so historical job-cards and invoices remain intact
      val updatedWorkshops = _workshops.value.map { w ->
        if (w.id == workshopId) {
          val list = w.services.map { s ->
            if (s.id == serviceId) s.copy(isDeleted = true, isAvailable = false) else s
          }
          w.copy(services = list)
        } else w
      }
      _workshops.value = updatedWorkshops
      updatedWorkshops.find { it.id == workshopId }?.let { persistWorkshopAndServices(it) }
      val count = _bookings.value.count { b ->
        b.workshopId == workshopId && b.services.any { it.id == serviceId }
      }
      return DeleteServiceResult.InactiveOnly(count)
    } else {
      // Safe to remove from workshop active catalogue
      val updatedWorkshops = _workshops.value.map { w ->
        if (w.id == workshopId) {
          val list = w.services.filterNot { it.id == serviceId }
          w.copy(services = list)
        } else w
      }
      _workshops.value = updatedWorkshops
      updatedWorkshops.find { it.id == workshopId }?.let { persistWorkshopAndServices(it) }
      val auth = firebaseAuth
      if (auth == null || auth.currentUser != null) {
        firestoreDb?.collection("workshops")?.document(workshopId)
          ?.collection("services")?.document(serviceId)?.delete()
          ?.addOnFailureListener { e ->
            handleFirestoreError(e, "delete", "workshops/$workshopId/services/$serviceId")
          }
      }
      return DeleteServiceResult.Success
    }
  }

  // Admin workshop management

  fun addWorkshop(workshop: Workshop) {
    val list = _workshops.value.toMutableList()
    list.add(0, workshop)
    _workshops.value = list
    persistWorkshopAndServices(workshop)
    addNotification(
      AppNotification(
        id = "notif_ws_add_${System.currentTimeMillis()}",
        recipientRole = UserRole.ADMIN,
        title = "Workshop Created",
        message = "Workshop '${workshop.name}' has been added to the platform.",
        type = "SYSTEM",
        timestamp = "Just now"
      )
    )
  }

  fun updateWorkshop(workshop: Workshop) {
    _workshops.value = _workshops.value.map {
      if (it.id == workshop.id) workshop else it
    }
    persistWorkshopAndServices(workshop)
  }

  fun updateWorkshopAvailability(
    workshopId: String,
    slots: List<String>,
    workingDays: List<String>,
    holidayDates: List<String>,
    disabledSlots: List<String>? = null
  ) {
    _workshops.value = _workshops.value.map {
      if (it.id == workshopId) {
        val nextDisabled = disabledSlots ?: it.disabledTimeSlots.filter { d -> slots.contains(d) }
        _disabledWorkshopSlots.value = _disabledWorkshopSlots.value + (workshopId to nextDisabled.toSet())
        it.copy(
          availableTimeSlots = slots,
          disabledTimeSlots = nextDisabled,
          workingDays = workingDays,
          holidayDates = holidayDates
        )
      } else it
    }
    val updatedWs = _workshops.value.find { it.id == workshopId }
    if (updatedWs != null) {
      persistDoc(
        "workshops",
        workshopId,
        mapOf(
          "availableTimeSlots" to updatedWs.availableTimeSlots,
          "disabledTimeSlots" to updatedWs.disabledTimeSlots,
          "workingDays" to updatedWs.workingDays,
          "holidayDates" to updatedWs.holidayDates,
          "updatedAt" to FieldValue.serverTimestamp()
        )
      )
    }
  }

  fun toggleWorkshopTimeSlot(workshopId: String, slot: String, enabled: Boolean) {
    _workshops.value = _workshops.value.map { ws ->
      if (ws.id == workshopId) {
        val updatedSlots = if (ws.availableTimeSlots.contains(slot)) ws.availableTimeSlots else ws.availableTimeSlots + slot
        val currentDisabled = ws.disabledTimeSlots.toMutableSet()
        if (enabled) {
          currentDisabled.remove(slot)
        } else {
          currentDisabled.add(slot)
        }
        val disabledList = currentDisabled.toList()
        _disabledWorkshopSlots.value = _disabledWorkshopSlots.value + (workshopId to currentDisabled.toSet())
        ws.copy(availableTimeSlots = updatedSlots, disabledTimeSlots = disabledList)
      } else ws
    }
    val updatedWs = _workshops.value.find { it.id == workshopId }
    if (updatedWs != null) {
      persistDoc(
        "workshops",
        workshopId,
        mapOf(
          "availableTimeSlots" to updatedWs.availableTimeSlots,
          "disabledTimeSlots" to updatedWs.disabledTimeSlots,
          "updatedAt" to FieldValue.serverTimestamp()
        )
      )
    }
  }

  fun deleteWorkshop(workshopId: String): DeleteWorkshopResult {
    val totalBookings = _bookings.value.count { it.workshopId == workshopId }
    if (totalBookings > 0) {
      // Soft-deactivate so bookings and historical records are not orphaned
      _workshops.value = _workshops.value.map {
        if (it.id == workshopId) it.copy(isActive = false, isOpen = false) else it
      }
      _workshops.value.find { it.id == workshopId }?.let { persistWorkshopAndServices(it) }
      return DeleteWorkshopResult.DeactivatedDueToBookings(totalBookings)
    } else {
      _workshops.value = _workshops.value.filterNot { it.id == workshopId }
      deleteDoc("workshops", workshopId)
      return DeleteWorkshopResult.Deleted
    }
  }

  fun toggleWorkshopActive(workshopId: String) {
    _workshops.value = _workshops.value.map {
      if (it.id == workshopId) {
        val nextActive = !it.isActive
        it.copy(isActive = nextActive, isOpen = if (!nextActive) false else it.isOpen)
      } else it
    }
    _workshops.value.find { it.id == workshopId }?.let { persistWorkshopAndServices(it) }
  }

  fun toggleWorkshopProEnabled(workshopId: String, enabled: Boolean? = null) {
    var targetWorkshop: Workshop? = null
    var prevState = false
    var nextState = false
    var nextShop = false
    var shopRevoked = false
    _workshops.value = _workshops.value.map {
      if (it.id == workshopId) {
        prevState = it.isProEnabled
        nextState = enabled ?: !it.isProEnabled
        nextShop = if (!nextState) {
          if (it.isShopEnabled) shopRevoked = true
          false
        } else it.isShopEnabled
        val updated = it.copy(isProEnabled = nextState, isShopEnabled = nextShop)
        targetWorkshop = updated
        updated
      } else it
    }
    targetWorkshop?.let { ws ->
      persistDoc(
        "workshops",
        workshopId,
        mapOf(
          "isProEnabled" to nextState,
          "isShopEnabled" to nextShop,
          "updatedAt" to FieldValue.serverTimestamp()
        )
      )
      CoroutineScope(Dispatchers.IO).launch {
        runCatching {
          functions.getHttpsCallable("adminUpdateWorkshopModules")
            .call(mapOf("workshopId" to workshopId, "isProEnabled" to nextState, "isShopEnabled" to nextShop))
            .awaitTask()
        }
      }
      val adminName = _authSession.value.currentUser?.name ?: "Platform Admin"
      logAudit(
        actionType = AuditActionType.WORKSHOP_PRO_TOGGLED,
        actorName = adminName,
        actorRole = _authSession.value.currentUser?.role ?: UserRole.ADMIN,
        entityName = ws.name,
        description = if (nextState) {
          "Enabled PRO Version (CRM/ERP/HRMS) for ${ws.name}"
        } else {
          "Revoked PRO Version access for ${ws.name}" + if (shopRevoked) " (and locked My Shop)" else ""
        },
        previousValue = if (prevState) "PRO Enabled" else "Standard",
        newValue = if (nextState) "PRO Enabled" else "Standard"
      )
      addNotification(
        AppNotification(
          id = "notif_ws_pro_${System.currentTimeMillis()}",
          recipientRole = UserRole.WORKSHOP_PARTNER,
          workshopId = workshopId,
          title = if (nextState) "PRO Version Unlocked" else "PRO Version Disabled",
          message = if (nextState) {
            "Admin enabled PRO Version for '${ws.name}'. Open the CRM/ERP PRO tab to access CRM Pro, ERP Floor, HRMS & My Shop."
          } else {
            "Admin disabled PRO Version access for '${ws.name}'. CRM Pro, ERP Floor, HRMS & My Shop are locked."
          },
          type = "SYSTEM",
          timestamp = "Just now"
        )
      )
    }
  }

  fun toggleWorkshopShopEnabled(workshopId: String, enabled: Boolean? = null) {
    var targetWorkshop: Workshop? = null
    var prevState = false
    var nextState = false
    var nextProState = false
    _workshops.value = _workshops.value.map {
      if (it.id == workshopId) {
        prevState = it.isShopEnabled
        nextState = enabled ?: !it.isShopEnabled
        nextProState = if (nextState) true else it.isProEnabled
        val updated = it.copy(isShopEnabled = nextState, isProEnabled = nextProState)
        targetWorkshop = updated
        updated
      } else it
    }
    targetWorkshop?.let { ws ->
      persistDoc(
        "workshops",
        workshopId,
        mapOf(
          "isProEnabled" to nextProState,
          "isShopEnabled" to nextState,
          "updatedAt" to FieldValue.serverTimestamp()
        )
      )
      CoroutineScope(Dispatchers.IO).launch {
        runCatching {
          functions.getHttpsCallable("adminUpdateWorkshopModules")
            .call(mapOf("workshopId" to workshopId, "isProEnabled" to nextProState, "isShopEnabled" to nextState))
            .awaitTask()
        }
      }
      val adminName = _authSession.value.currentUser?.name ?: "Platform Admin"
      logAudit(
        actionType = AuditActionType.WORKSHOP_SHOP_TOGGLED,
        actorName = adminName,
        actorRole = _authSession.value.currentUser?.role ?: UserRole.ADMIN,
        entityName = ws.name,
        description = if (nextState) "Authorized PRO My Shop publishing access for ${ws.name}" else "Revoked My Shop publishing access for ${ws.name}",
        previousValue = if (prevState) "Enabled" else "Locked",
        newValue = if (nextState) "Enabled" else "Locked"
      )
      addNotification(
        AppNotification(
          id = "notif_ws_shop_${System.currentTimeMillis()}",
          recipientRole = UserRole.WORKSHOP_PARTNER,
          workshopId = workshopId,
          title = if (nextState) "My Shop (PRO) Authorized" else "My Shop Access Disabled",
          message = if (nextState) {
            "Admin authorized Online Shop publishing for '${ws.name}'. Open CRM/ERP PRO → My Shop to publish products & manage orders."
          } else {
            "Admin temporarily disabled My Shop publishing access for '${ws.name}'. Existing workshop products are hidden from customers until re-enabled."
          },
          type = "SYSTEM",
          timestamp = "Just now"
        )
      )
    }
  }

  fun approveWorkshop(workshopId: String) {
    _workshops.value = _workshops.value.map {
      if (it.id == workshopId) it.copy(approvalStatus = ApprovalStatus.APPROVED, isVerified = true, isActive = true) else it
    }
    val ws = _workshops.value.find { it.id == workshopId }
    if (ws != null) {
      persistDoc(
        "workshops",
        workshopId,
        mapOf(
          "approvalStatus" to ApprovalStatus.APPROVED.name,
          "status" to ApprovalStatus.APPROVED.name,
          "isVerified" to true,
          "isActive" to true,
          "updatedAt" to FieldValue.serverTimestamp()
        )
      )
      CoroutineScope(Dispatchers.IO).launch {
        runCatching {
          functions.getHttpsCallable("adminUpdateWorkshopModules")
            .call(mapOf("workshopId" to workshopId, "approvalStatus" to "APPROVED", "isVerified" to true, "isActive" to true))
            .awaitTask()
        }
      }
    }
    addNotification(
      AppNotification(
        id = "notif_ws_appr_${System.currentTimeMillis()}",
        recipientRole = UserRole.WORKSHOP_PARTNER,
        workshopId = workshopId,
        title = "Workshop Approved ✓",
        message = "Workshop '${ws?.name ?: ""}' is approved and active.",
        type = "APPROVAL",
        timestamp = "Just now"
      )
    )
  }

  fun rejectWorkshop(workshopId: String, reason: String) {
    _workshops.value = _workshops.value.map {
      if (it.id == workshopId) it.copy(approvalStatus = ApprovalStatus.REJECTED, isActive = false) else it
    }
    persistDoc(
      "workshops",
      workshopId,
      mapOf(
        "approvalStatus" to ApprovalStatus.REJECTED.name,
        "status" to ApprovalStatus.REJECTED.name,
        "isActive" to false,
        "updatedAt" to FieldValue.serverTimestamp()
      )
    )
    CoroutineScope(Dispatchers.IO).launch {
      runCatching {
        functions.getHttpsCallable("adminUpdateWorkshopModules")
          .call(mapOf("workshopId" to workshopId, "approvalStatus" to "REJECTED", "isActive" to false, "rejectionReason" to reason))
          .awaitTask()
      }
    }
    addNotification(
      AppNotification(
        id = "notif_ws_rej_${System.currentTimeMillis()}",
        recipientRole = UserRole.WORKSHOP_PARTNER,
        workshopId = workshopId,
        title = "Workshop Rejected ✕",
        message = "Workshop onboarding rejected. Reason: $reason",
        type = "APPROVAL",
        timestamp = "Just now"
      )
    )
  }

  // Banking Details Management
  fun updateWorkshopBankingDetails(
    workshopId: String,
    banking: WorkshopBankingDetails,
    onResult: ((Boolean, String?) -> Unit)? = null
  ) {
    val targetId = resolveActiveWorkshopId(workshopId)
    val cleanBanking = banking.copy(
      accountHolderName = banking.accountHolderName.trim(),
      bankName = banking.bankName.trim(),
      accountNumber = banking.accountNumber.trim(),
      ifscCode = banking.ifscCode.trim().uppercase(),
      branchName = banking.branchName.trim(),
      upiId = banking.upiId?.trim()?.takeIf { it.isNotBlank() }
    )
    _workshops.value = _workshops.value.map {
      if (it.id == targetId) {
        it.copy(
          bankingDetails = cleanBanking,
          upiId = cleanBanking.upiId ?: it.upiId
        )
      } else it
    }
    val patch = mutableMapOf<String, Any>(
      "bankingDetails" to cleanBanking.toEmbeddedMap(),
      "updatedAt" to FieldValue.serverTimestamp()
    )
    cleanBanking.upiId?.takeIf { it.isNotBlank() }?.let { patch["upiId"] = it }
    persistWorkshopPatch(targetId, patch, onResult)
  }

  fun deleteWorkshopBankingDetails(
    workshopId: String,
    onResult: ((Boolean, String?) -> Unit)? = null
  ) {
    val targetId = resolveActiveWorkshopId(workshopId)
    _workshops.value = _workshops.value.map {
      if (it.id == targetId) it.copy(bankingDetails = null) else it
    }
    persistWorkshopPatch(
      targetId,
      mapOf(
        "bankingDetails" to FieldValue.delete(),
        "updatedAt" to FieldValue.serverTimestamp()
      ),
      onResult
    )
  }

  // Admin service management under workshops

  fun adminAddService(workshopId: String, service: WorkshopService) {
    val ws = _workshops.value.find { it.id == workshopId } ?: return
    val updatedServices = ws.services.toMutableList()
    updatedServices.add(service.copy(approvalStatus = ApprovalStatus.APPROVED, isAvailable = true, isDeleted = false))
    _workshops.value = _workshops.value.map {
      if (it.id == workshopId) it.copy(services = updatedServices) else it
    }
    _workshops.value.find { it.id == workshopId }?.let { persistWorkshopAndServices(it) }
  }

  fun adminUpdateService(workshopId: String, service: WorkshopService) {
    val ws = _workshops.value.find { it.id == workshopId } ?: return
    val updatedServices = ws.services.map {
      if (it.id == service.id) service else it
    }
    _workshops.value = _workshops.value.map {
      if (it.id == workshopId) it.copy(services = updatedServices) else it
    }
    _workshops.value.find { it.id == workshopId }?.let { persistWorkshopAndServices(it) }
  }

  fun adminDeleteService(workshopId: String, serviceId: String): DeleteServiceResult {
    return deleteService(workshopId, serviceId)
  }

  fun adminToggleServiceActive(workshopId: String, serviceId: String) {
    val ws = _workshops.value.find { it.id == workshopId } ?: return
    val updatedServices = ws.services.map {
      if (it.id == serviceId) it.copy(isAvailable = !it.isAvailable) else it
    }
    _workshops.value = _workshops.value.map {
      if (it.id == workshopId) it.copy(services = updatedServices) else it
    }
    _workshops.value.find { it.id == workshopId }?.let { persistWorkshopAndServices(it) }
  }

  // Vahan vehicle lookup

  fun lookupVahanVehicle(regNumber: String): VahanVehicleDetails {
    return VahanDatabase.lookup(regNumber)
  }

  // Workshop offers management

  fun submitNewOffer(workshopId: String, offer: WorkshopOffer) {
    val ws = _workshops.value.find { it.id == workshopId } ?: return
    val pendingOffer = offer.copy(status = ApprovalStatus.PENDING)

    // Append to workshop offers as PENDING
    val updatedWorkshops = _workshops.value.map { w ->
      if (w.id == workshopId) {
        val updatedOffers = w.offers.toMutableList()
        updatedOffers.add(pendingOffer)
        w.copy(offers = updatedOffers)
      } else w
    }
    _workshops.value = updatedWorkshops
    updatedWorkshops.find { it.id == workshopId }?.let { persistWorkshopAndServices(it) }

    val req = ApprovalRequest(
      id = "req_off_${System.currentTimeMillis()}",
      workshopId = workshopId,
      workshopName = ws.name,
      userId = _authSession.value.currentUser?.id ?: "unknown",
      requestType = ApprovalRequestType.NEW_OFFER,
      entityId = offer.id,
      title = "Promotional Offer: ${offer.title}",
      description = offer.description,
      previousValue = null,
      proposedValue = "${offer.discountPercent}% OFF • ₹${offer.offerPrice} on ${offer.applicableServiceName}",
      status = ApprovalStatus.PENDING,
      createdAt = "Just now",
      updatedAt = "Just now",
      offerPayload = pendingOffer
    )
    createApprovalRequest(req)

    addNotification(
      AppNotification(
        id = "notif_admin_${System.currentTimeMillis()}",
        recipientRole = UserRole.ADMIN,
        title = "New Offer Approval Request",
        message = "${ws.name} created offer '${offer.title}'.",
        type = "APPROVAL",
        timestamp = "Just now"
      )
    )
  }

  fun submitOfferEdit(workshopId: String, updatedOffer: WorkshopOffer) {
    val ws = _workshops.value.find { it.id == workshopId } ?: return
    val existing = ws.offers.find { it.id == updatedOffer.id }
    val pendingOffer = updatedOffer.copy(
      workshopId = workshopId,
      status = ApprovalStatus.PENDING,
      rejectionReason = null
    )

    val updatedWorkshops = _workshops.value.map { w ->
      if (w.id == workshopId) {
        val newOffers = if (existing != null) {
          w.offers.map { if (it.id == pendingOffer.id) pendingOffer else it }
        } else {
          listOf(pendingOffer) + w.offers
        }
        w.copy(
          offers = newOffers,
          activeOfferText = computeActiveOfferText(newOffers)
        )
      } else w
    }
    _workshops.value = updatedWorkshops
    updatedWorkshops.find { it.id == workshopId }?.let { persistWorkshopAndServices(it) }

    val prevSummary = existing?.let {
      "${it.title} (${it.discountPercent}% OFF • ₹${it.offerPrice} on ${it.applicableServiceName})"
    }
    val req = ApprovalRequest(
      id = "req_off_edit_${System.currentTimeMillis()}",
      workshopId = workshopId,
      workshopName = ws.name,
      userId = _authSession.value.currentUser?.id ?: "unknown",
      requestType = ApprovalRequestType.OFFER_CHANGE,
      entityId = pendingOffer.id,
      title = "Offer Edit: ${pendingOffer.title}",
      description = pendingOffer.description,
      previousValue = prevSummary,
      proposedValue = "${pendingOffer.discountPercent}% OFF • ₹${pendingOffer.offerPrice} on ${pendingOffer.applicableServiceName}",
      status = ApprovalStatus.PENDING,
      createdAt = "Just now",
      updatedAt = "Just now",
      offerPayload = pendingOffer
    )
    createApprovalRequest(req)

    addNotification(
      AppNotification(
        id = "notif_admin_${System.currentTimeMillis()}",
        recipientRole = UserRole.ADMIN,
        title = "Offer Edit Approval Request",
        message = "${ws.name} edited offer '${pendingOffer.title}' and awaits Admin approval.",
        type = "APPROVAL",
        timestamp = "Just now"
      )
    )
  }

  fun updateWorkshopLocation(
    workshopId: String,
    latitude: Double,
    longitude: Double,
    city: String,
    pincode: String,
    state: String = "Tamil Nadu",
    locality: String? = null,
    address: String? = null,
    onResult: ((Boolean, String?) -> Unit)? = null
  ) {
    val targetId = resolveActiveWorkshopId(workshopId)
    val ws = _workshops.value.find { it.id == targetId } ?: return
    val resolvedCity = city.trim().ifBlank { ws.city }
    val resolvedPin = pincode.trim().ifBlank { ws.pincode }
    val resolvedState = state.trim().ifBlank { ws.state }
    val resolvedLocality = locality?.trim()?.ifBlank { null } ?: ws.locality
    val resolvedAddress = address?.trim()?.ifBlank { null } ?: ws.address
    val resolvedGeohash = com.example.util.LocationUtils.encodeGeohash(latitude, longitude)
    val custCity = com.example.util.LocationUtils.findTamilNaduCity(_currentLocation.value)
    val resolvedDist = if (custCity != null) {
      com.example.util.LocationUtils.calculateDistanceKm(custCity.latitude, custCity.longitude, latitude, longitude)
    } else ws.distanceKm

    persistWorkshopLocationPrefs(
      workshopId = targetId,
      latitude = latitude,
      longitude = longitude,
      city = resolvedCity,
      state = resolvedState,
      pincode = resolvedPin,
      locality = resolvedLocality,
      address = resolvedAddress
    )

    _workshops.value = _workshops.value.map { w ->
      if (w.id == targetId) {
        w.copy(
          latitude = latitude,
          longitude = longitude,
          city = resolvedCity,
          state = resolvedState,
          pincode = resolvedPin,
          locality = resolvedLocality,
          address = resolvedAddress,
          geohash = resolvedGeohash,
          distanceKm = resolvedDist
        )
      } else w
    }
    _workshops.value.find { it.id == targetId }?.let { updatedWs ->
      persistWorkshopPatch(
        targetId,
        mapOf(
          "latitude" to updatedWs.latitude,
          "longitude" to updatedWs.longitude,
          "city" to updatedWs.city,
          "state" to updatedWs.state,
          "pincode" to updatedWs.pincode,
          "locality" to updatedWs.locality,
          "address" to updatedWs.address,
          "geohash" to updatedWs.geohash,
          "distanceKm" to updatedWs.distanceKm,
          "updatedAt" to FieldValue.serverTimestamp()
        ),
        onResult
      )
    }
  }

  fun updateWorkshopFacilities(
    workshopId: String,
    amenities: List<String>,
    onResult: ((Boolean, String?) -> Unit)? = null
  ) {
    val targetId = resolveActiveWorkshopId(workshopId)
    val cleaned = amenities.map { it.trim() }.filter { it.isNotBlank() }.distinct()
    persistWorkshopAmenitiesPrefs(targetId, cleaned)
    _workshops.value = _workshops.value.map { w ->
      if (w.id == targetId) w.copy(amenities = cleaned) else w
    }
    persistWorkshopPatch(
      targetId,
      mapOf(
        "amenities" to cleaned,
        "verifiedFacilities" to cleaned,
        "updatedAt" to FieldValue.serverTimestamp()
      ),
      onResult
    )
  }

  fun updateWorkshopDoorstepAvailable(
    workshopId: String,
    isAvailable: Boolean,
    onResult: ((Boolean, String?) -> Unit)? = null
  ) {
    val targetId = resolveActiveWorkshopId(workshopId)
    _workshops.value = _workshops.value.map { w ->
      if (w.id == targetId) w.copy(isDoorstepAvailable = isAvailable) else w
    }
    persistWorkshopPatch(
      targetId,
      mapOf(
        "isDoorstepAvailable" to isAvailable,
        "updatedAt" to FieldValue.serverTimestamp()
      ),
      onResult
    )
  }

  // Workshop profile updates

  fun updateWorkshopProfile(
    workshopId: String,
    update: WorkshopProfileUpdate,
    onResult: ((Boolean, String?) -> Unit)? = null
  ) {
    val targetId = resolveActiveWorkshopId(workshopId)
    val ws = _workshops.value.find { it.id == targetId } ?: run {
      onResult?.invoke(false, "Workshop profile not found.")
      return
    }

    val cleanName = update.name.trim().takeIf { it.length >= 2 } ?: ws.name.ifBlank { "Workshop" }
    val cleanOwnerName = update.ownerName.trim()
    val cleanPhone = update.phone.trim()
    val cleanEmail = update.email.trim()
    val cleanAddress = update.address.trim()
    val cleanAmenities = update.amenities.map { it.trim() }.filter { it.isNotBlank() }.distinct()

    val req = ApprovalRequest(
      id = "req_prof_${System.currentTimeMillis()}",
      workshopId = targetId,
      workshopName = cleanName,
      userId = _authSession.value.currentUser?.id ?: "unknown",
      requestType = ApprovalRequestType.WORKSHOP_PROFILE_CHANGE,
      entityId = targetId,
      title = "Profile Update: $cleanName",
      description = "Business details and timing changes",
      previousValue = "Hours: ${ws.openingHours}, Holidays: ${ws.weeklyHolidays}",
      proposedValue = "Hours: ${update.openingHours}, Holidays: ${update.weeklyHolidays}, Address: $cleanAddress",
      status = ApprovalStatus.PENDING,
      createdAt = "Just now",
      updatedAt = "Just now",
      profilePayload = update.copy(name = cleanName, ownerName = cleanOwnerName, amenities = cleanAmenities)
    )
    createApprovalRequest(req)

    val resolvedCity = update.city.trim().ifBlank { ws.city }
    val tnCity = com.example.util.LocationUtils.findTamilNaduCity(resolvedCity)
    val resolvedLat = update.latitude ?: if (!ws.city.equals(resolvedCity, ignoreCase = true) && tnCity != null) tnCity.latitude else ws.latitude
    val resolvedLon = update.longitude ?: if (!ws.city.equals(resolvedCity, ignoreCase = true) && tnCity != null) tnCity.longitude else ws.longitude
    val resolvedLocality = update.locality.trim().ifBlank { ws.locality.ifBlank { cleanAddress.substringBefore(",").trim() } }
    val resolvedGeohash = com.example.util.LocationUtils.encodeGeohash(resolvedLat, resolvedLon)
    val custCity = com.example.util.LocationUtils.findTamilNaduCity(_currentLocation.value)
    val resolvedDist = if (custCity != null) {
      com.example.util.LocationUtils.calculateDistanceKm(custCity.latitude, custCity.longitude, resolvedLat, resolvedLon)
    } else ws.distanceKm

    // Apply full workshop profile update directly to local state & cloud Firestore
    _workshops.value = _workshops.value.map { w ->
      if (w.id == targetId) {
        w.copy(
          name = cleanName,
          ownerName = cleanOwnerName,
          phone = cleanPhone,
          email = cleanEmail,
          address = cleanAddress,
          locality = resolvedLocality,
          city = resolvedCity,
          state = update.state.trim().ifBlank { ws.state },
          pincode = update.pincode.trim(),
          latitude = resolvedLat,
          longitude = resolvedLon,
          geohash = resolvedGeohash,
          distanceKm = resolvedDist,
          openingHours = update.openingHours.trim(),
          weeklyHolidays = update.weeklyHolidays.trim(),
          about = update.about.trim(),
          gstNumber = update.gstNumber.trim(),
          amenities = cleanAmenities,
          isDoorstepAvailable = update.isDoorstepAvailable,
          logoBase64 = update.logoBase64
        )
      } else w
    }
    if (firebaseAuth?.currentUser == null) {
      persistWorkshopLocationPrefs(
        workshopId = targetId,
        latitude = resolvedLat,
        longitude = resolvedLon,
        city = resolvedCity,
        state = update.state.trim().ifBlank { ws.state },
        pincode = update.pincode.trim(),
        locality = resolvedLocality,
        address = cleanAddress
      )
      persistWorkshopAmenitiesPrefs(targetId, cleanAmenities)
    }
    val wsPatch = mutableMapOf<String, Any>(
      "name" to cleanName,
      "ownerName" to cleanOwnerName,
      "phone" to cleanPhone,
      "email" to cleanEmail,
      "address" to cleanAddress,
      "locality" to resolvedLocality,
      "city" to resolvedCity,
      "state" to update.state.trim().ifBlank { ws.state },
      "pincode" to update.pincode.trim(),
      "latitude" to resolvedLat,
      "longitude" to resolvedLon,
      "geohash" to resolvedGeohash,
      "distanceKm" to resolvedDist,
      "openingHours" to update.openingHours.trim(),
      "weeklyHolidays" to update.weeklyHolidays.trim(),
      "about" to update.about.trim(),
      "gstNumber" to update.gstNumber.trim(),
      "amenities" to cleanAmenities,
      "verifiedFacilities" to cleanAmenities,
      "isDoorstepAvailable" to update.isDoorstepAvailable,
      "updatedAt" to FieldValue.serverTimestamp()
    )
    if (update.logoBase64 != null) {
      wsPatch["logoBase64"] = update.logoBase64
    } else if (ws.logoBase64 != null) {
      wsPatch["logoBase64"] = FieldValue.delete()
    }
    persistWorkshopPatch(targetId, wsPatch) { wsOk, wsErr ->
      val currentUser = _authSession.value.currentUser
      if (currentUser != null && (currentUser.workshopId == targetId || currentUser.role == UserRole.WORKSHOP_PARTNER)) {
        val syncedUser = currentUser.copy(
          name = cleanOwnerName.ifBlank { currentUser.name },
          phone = cleanPhone.ifBlank { currentUser.phone },
          email = cleanEmail.ifBlank { currentUser.email }
        )
        _authSession.value = _authSession.value.copy(currentUser = syncedUser)
        saveUserProfileOverride(syncedUser)
        val targetUid = firebaseAuth?.currentUser?.uid ?: currentUser.id
        val userPatch = mapOf(
          "name" to syncedUser.name,
          "phone" to syncedUser.phone,
          "email" to syncedUser.email.lowercase(),
          "workshopName" to cleanName,
          "updatedAt" to FieldValue.serverTimestamp()
        )
        val db = firestoreDb
        if (db != null && (firebaseAuth == null || firebaseAuth?.currentUser != null) && targetUid.isNotBlank()) {
          db.collection("users").document(targetUid).update(userPatch)
            .addOnFailureListener {
              persistDoc("users", targetUid, userPatch + ("uid" to targetUid))
            }
        }
      }
      onResult?.invoke(wsOk, wsErr)
    }
    if (ws.name != cleanName) {
      _bookings.value = _bookings.value.map { b ->
        if (b.workshopId == targetId) {
          val updatedBooking = b.copy(workshopName = cleanName)
          persistDoc("bookings", updatedBooking.id, updatedBooking.toFirestoreMap())
          updatedBooking
        } else b
      }
    }
  }

  // Admin approval processing

  fun approveApprovalRequest(requestId: String) {
    val req = _approvalRequests.value.find { it.id == requestId } ?: return
    val now = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date())

    // Update request state
    _approvalRequests.value = _approvalRequests.value.map {
      if (it.id == requestId) it.copy(status = ApprovalStatus.APPROVED, updatedAt = now) else it
    }
    _approvalRequests.value.find { it.id == requestId }?.let {
      persistDoc("approvalRequests", requestId, it.toFirestoreMap())
    }

    // Apply the change to live data
    when (req.requestType) {
      ApprovalRequestType.NEW_SERVICE, ApprovalRequestType.SERVICE_CHANGE -> {
        val svcPayload = req.servicePayload
        if (svcPayload != null) {
          _workshops.value = _workshops.value.map { ws ->
            if (ws.id == req.workshopId) {
              val exists = ws.services.any { it.id == svcPayload.id }
              val updated = if (exists) {
                ws.services.map { s ->
                  if (s.id == svcPayload.id) svcPayload.copy(approvalStatus = ApprovalStatus.APPROVED, rejectionReason = null) else s
                }
              } else {
                ws.services + svcPayload.copy(approvalStatus = ApprovalStatus.APPROVED, rejectionReason = null)
              }
              ws.copy(services = updated)
            } else ws
          }
        }
      }
      ApprovalRequestType.SERVICE_PRICE_CHANGE -> {
        val svcPayload = req.servicePayload
        if (svcPayload != null) {
          _workshops.value = _workshops.value.map { ws ->
            if (ws.id == req.workshopId) {
              val updated = ws.services.map { s ->
                if (s.id == svcPayload.id) s.copy(
                  standardPrice = svcPayload.standardPrice,
                  offerPrice = svcPayload.offerPrice,
                  approvalStatus = ApprovalStatus.APPROVED,
                  rejectionReason = null
                ) else s
              }
              ws.copy(services = updated)
            } else ws
          }
        }
      }
      ApprovalRequestType.NEW_OFFER, ApprovalRequestType.OFFER_CHANGE -> {
        val offPayload = req.offerPayload
        if (offPayload != null) {
          val approvedOffer = offPayload.copy(status = ApprovalStatus.APPROVED, rejectionReason = null)
          _workshops.value = _workshops.value.map { ws ->
            if (ws.id == req.workshopId) {
              val remainingOffers = ws.offers.filterNot { it.id == approvedOffer.id }
              val reorderedOffers = listOf(approvedOffer) + remainingOffers
              val targetServiceName = approvedOffer.applicableServiceName.trim()
              val matchedIdx = ws.services.indexOfFirst { s ->
                targetServiceName.isNotBlank() && (
                  s.name.equals(targetServiceName, ignoreCase = true) ||
                    s.name.contains(targetServiceName, ignoreCase = true) ||
                    targetServiceName.contains(s.name, ignoreCase = true)
                  )
              }
              val updatedServices = if (matchedIdx >= 0) {
                val matched = ws.services[matchedIdx].copy(
                  standardPrice = if (approvedOffer.originalPrice > 0) approvedOffer.originalPrice else ws.services[matchedIdx].standardPrice,
                  offerPrice = approvedOffer.offerPrice,
                  isAvailable = true,
                  approvalStatus = ApprovalStatus.APPROVED,
                  rejectionReason = null
                )
                listOf(matched) + ws.services.filterIndexed { i, _ -> i != matchedIdx }
              } else {
                val promoService = WorkshopService(
                  id = "svc_off_${approvedOffer.id}",
                  categoryId = ws.categories.firstOrNull() ?: "Periodic Service",
                  name = approvedOffer.applicableServiceName.ifBlank { approvedOffer.title },
                  description = approvedOffer.description.ifBlank { approvedOffer.title },
                  durationMinutes = 60,
                  standardPrice = approvedOffer.originalPrice.coerceAtLeast(approvedOffer.offerPrice),
                  offerPrice = approvedOffer.offerPrice,
                  isAvailable = true,
                  approvalStatus = ApprovalStatus.APPROVED
                )
                listOf(promoService) + ws.services.filterNot { it.id == promoService.id }
              }
              ws.copy(
                offers = reorderedOffers,
                services = updatedServices,
                activeOfferText = computeActiveOfferText(reorderedOffers)
              )
            } else ws
          }
        }
      }
      ApprovalRequestType.NEW_WORKSHOP -> {
        _workshops.value = _workshops.value.map { ws ->
          if (ws.id == req.workshopId) ws.copy(approvalStatus = ApprovalStatus.APPROVED, isVerified = true) else ws
        }
      }
      ApprovalRequestType.WORKSHOP_PROFILE_CHANGE -> {
        val prof = req.profilePayload
        if (prof != null) {
          val tnCity = com.example.util.LocationUtils.findTamilNaduCity(prof.city)
          _workshops.value = _workshops.value.map { ws ->
            if (ws.id == req.workshopId) {
              val lat = prof.latitude ?: if (!ws.city.equals(prof.city, ignoreCase = true) && tnCity != null) tnCity.latitude else ws.latitude
              val lon = prof.longitude ?: if (!ws.city.equals(prof.city, ignoreCase = true) && tnCity != null) tnCity.longitude else ws.longitude
              ws.copy(
                name = prof.name,
                ownerName = prof.ownerName,
                phone = prof.phone,
                email = prof.email,
                address = prof.address,
                locality = prof.locality.ifBlank { ws.locality },
                city = prof.city.ifBlank { ws.city },
                state = prof.state.ifBlank { ws.state },
                pincode = prof.pincode.ifBlank { ws.pincode },
                latitude = lat,
                longitude = lon,
                geohash = com.example.util.LocationUtils.encodeGeohash(lat, lon),
                openingHours = prof.openingHours,
                weeklyHolidays = prof.weeklyHolidays,
                about = prof.about,
                gstNumber = prof.gstNumber,
                amenities = prof.amenities,
                isDoorstepAvailable = prof.isDoorstepAvailable,
                logoBase64 = prof.logoBase64 ?: ws.logoBase64
              )
            } else ws
          }
        }
      }
    }
    _workshops.value.find { it.id == req.workshopId }?.let { persistWorkshopAndServices(it) }

    // Send Notification to Workshop Owner
    addNotification(
      AppNotification(
        id = "notif_appr_${System.currentTimeMillis()}",
        recipientRole = UserRole.WORKSHOP_PARTNER,
        workshopId = req.workshopId,
        title = "Request Approved ✓",
        message = "Your request '${req.title}' has been approved by Admin and is now LIVE!",
        type = "APPROVAL",
        timestamp = now
      )
    )
  }

  fun rejectApprovalRequest(requestId: String, reason: String) {
    val req = _approvalRequests.value.find { it.id == requestId } ?: return
    val now = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date())

    _approvalRequests.value = _approvalRequests.value.map {
      if (it.id == requestId) it.copy(status = ApprovalStatus.REJECTED, adminComments = reason, updatedAt = now) else it
    }
    _approvalRequests.value.find { it.id == requestId }?.let {
      persistDoc("approvalRequests", requestId, it.toFirestoreMap())
    }

    // Mark entity as rejected
    when (req.requestType) {
      ApprovalRequestType.NEW_SERVICE, ApprovalRequestType.SERVICE_PRICE_CHANGE -> {
        _workshops.value = _workshops.value.map { ws ->
          if (ws.id == req.workshopId) {
            val updated = ws.services.map { s ->
              if (s.id == req.entityId) s.copy(approvalStatus = ApprovalStatus.REJECTED, rejectionReason = reason) else s
            }
            ws.copy(services = updated)
          } else ws
        }
      }
      ApprovalRequestType.NEW_OFFER, ApprovalRequestType.OFFER_CHANGE -> {
        _workshops.value = _workshops.value.map { ws ->
          if (ws.id == req.workshopId) {
            val updated = ws.offers.map { o ->
              if (o.id == req.entityId) o.copy(status = ApprovalStatus.REJECTED, rejectionReason = reason) else o
            }
            ws.copy(offers = updated, activeOfferText = computeActiveOfferText(updated))
          } else ws
        }
      }
      ApprovalRequestType.NEW_WORKSHOP -> {
        _workshops.value = _workshops.value.map { ws ->
          if (ws.id == req.workshopId) ws.copy(approvalStatus = ApprovalStatus.REJECTED) else ws
        }
      }
      else -> {}
    }
    _workshops.value.find { it.id == req.workshopId }?.let { persistWorkshopAndServices(it) }

    // Send Notification to Workshop Owner with reason
    addNotification(
      AppNotification(
        id = "notif_rej_${System.currentTimeMillis()}",
        recipientRole = UserRole.WORKSHOP_PARTNER,
        workshopId = req.workshopId,
        title = "Request Rejected ✕",
        message = "'${req.title}' was rejected by Admin. Reason: $reason. You can edit and resubmit.",
        type = "APPROVAL",
        timestamp = now
      )
    )
  }

  private fun createApprovalRequest(request: ApprovalRequest) {
    val list = _approvalRequests.value.toMutableList()
    list.add(0, request)
    _approvalRequests.value = list
    persistDoc("approvalRequests", request.id, request.toFirestoreMap())
  }

  fun addNotification(notification: AppNotification) {
    val list = _notifications.value.toMutableList()
    list.add(0, notification)
    _notifications.value = list
    persistDoc("notifications", notification.id, notification.toFirestoreMap())
  }

  fun markNotificationRead(id: String) {
    _notifications.value = _notifications.value.map {
      if (it.id == id) it.copy(isRead = true) else it
    }
    persistDoc(
      "notifications",
      id,
      mapOf(
        "isRead" to true,
        "updatedAt" to FieldValue.serverTimestamp()
      )
    )
  }

  // Marketplace bookings and payments

  fun addVehicle(vehicle: Vehicle) {
    val currentUid = firebaseAuth?.currentUser?.uid ?: _authSession.value.currentUser?.id ?: ""
    val stamped = vehicle.copy(
      userId = vehicle.userId.ifBlank { currentUid },
      customerId = vehicle.customerId.ifBlank { currentUid }
    )
    val current = _vehicles.value.toMutableList()
    if (stamped.isDefault) {
      for (i in current.indices) {
        val prev = current[i]
        if (prev.isDefault) {
          val cleared = prev.copy(isDefault = false)
          current[i] = cleared
          val prevOwner = cleared.userId.ifBlank { currentUid }
          if (prevOwner.isNotBlank()) {
            persistDoc("vehicles", cleared.id, cleared.toFirestoreMap(prevOwner))
          }
        }
      }
    }
    current.add(0, stamped)
    _vehicles.value = current
    _selectedVehicleId.value = stamped.id
    if (stamped.userId.isNotBlank()) {
      persistDoc("vehicles", stamped.id, stamped.toFirestoreMap(stamped.userId))
    }
  }

  fun updateVehicle(vehicle: Vehicle) {
    val currentUid = firebaseAuth?.currentUser?.uid ?: _authSession.value.currentUser?.id ?: ""
    val stamped = vehicle.copy(
      userId = vehicle.userId.ifBlank { currentUid },
      customerId = vehicle.customerId.ifBlank { currentUid }
    )
    val current = _vehicles.value.toMutableList()
    if (stamped.isDefault) {
      for (i in current.indices) {
        val prev = current[i]
        if (prev.id != stamped.id && prev.isDefault) {
          val cleared = prev.copy(isDefault = false)
          current[i] = cleared
          val prevOwner = cleared.userId.ifBlank { currentUid }
          if (prevOwner.isNotBlank()) {
            persistDoc("vehicles", cleared.id, cleared.toFirestoreMap(prevOwner))
          }
        }
      }
    }
    val idx = current.indexOfFirst { it.id == stamped.id }
    if (idx != -1) {
      current[idx] = stamped
    } else {
      current.add(0, stamped)
    }
    _vehicles.value = current
    if (stamped.isDefault) {
      _selectedVehicleId.value = stamped.id
    }
    if (stamped.userId.isNotBlank()) {
      persistDoc("vehicles", stamped.id, stamped.toFirestoreMap(stamped.userId))
    }
  }

  fun removeVehicle(vehicleId: String) {
    val remaining = _vehicles.value.filter { it.id != vehicleId }
    _vehicles.value = remaining
    deleteDoc("vehicles", vehicleId)
    if (_selectedVehicleId.value == vehicleId) {
      if (remaining.isNotEmpty()) {
        setSelectedVehicle(remaining.first().id)
      } else {
        _selectedVehicleId.value = ""
      }
    }
  }

  fun createBooking(
    workshop: Workshop,
    vehicle: Vehicle,
    selectedServices: List<WorkshopService>,
    scheduledDate: String,
    timeSlot: String,
    isPickupRequired: Boolean,
    pickupAddress: String,
    customerNotes: String,
    discountAmount: Int,
    paymentMethod: String,
    isPaid: Boolean = !paymentMethod.startsWith("Pay at Workshop", ignoreCase = true)
  ): Booking {
    val subtotal = selectedServices.sumOf { it.effectivePrice }
    val total = (subtotal - discountAmount).coerceAtLeast(0)
    val id = "book_${System.currentTimeMillis()}"
    val bookingNumber = "NAN-${(10000..99999).random()}"
    val nowTime = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date())

    val initialTimeline = listOf(
      BookingTimelineItem(
        status = BookingStatus.REQUESTED,
        title = "Booking Requested",
        time = nowTime,
        note = "Appointment request received by ${workshop.name}",
        isCompleted = true
      ),
      BookingTimelineItem(
        status = BookingStatus.ACCEPTED,
        title = "Workshop Acceptance",
        time = "Pending",
        note = "Workshop team reviews service bay availability",
        isCompleted = false
      ),
      BookingTimelineItem(
        status = BookingStatus.VEHICLE_RECEIVED,
        title = "Vehicle Check-in",
        time = "Pending",
        note = "Vehicle arrival & initial digital inspection",
        isCompleted = false
      ),
      BookingTimelineItem(
        status = BookingStatus.SERVICE_STARTED,
        title = "Service in Progress",
        time = "Pending",
        note = "Technicians working on requested maintenance",
        isCompleted = false
      ),
      BookingTimelineItem(
        status = BookingStatus.READY_FOR_PICKUP,
        title = "Quality Check & Ready",
        time = "Pending",
        note = "Inspection passed, vehicle ready for handover",
        isCompleted = false
      )
    )

    val currentUser = _authSession.value.currentUser
    val currentUid = currentUser?.id?.takeIf { it.isNotBlank() } ?: vehicle.customerId.ifBlank { "usr_cust_test_1" }
    val resolvedName = currentUser?.name?.takeIf { it.isNotBlank() } ?: "Raja Prasanna"
    val resolvedPhone = currentUser?.phone?.takeIf { it.isNotBlank() }
      ?: if (currentUser == null) "+919876543210" else ""
    val stampedVehicle = vehicle.copy(
      userId = vehicle.userId.ifBlank { currentUid },
      customerId = vehicle.customerId.ifBlank { currentUid }
    )
    val newBooking = Booking(
      id = id,
      bookingNumber = bookingNumber,
      customerId = currentUid,
      customerName = resolvedName,
      customerPhone = resolvedPhone,
      workshopId = workshop.id,
      workshopName = workshop.name,
      workshopPhone = workshop.phone,
      workshopLocality = workshop.locality,
      vehicle = stampedVehicle,
      services = selectedServices,
      scheduledDate = scheduledDate,
      scheduledTimeSlot = timeSlot,
      isPickupRequired = isPickupRequired,
      pickupAddress = pickupAddress,
      customerNotes = customerNotes,
      subtotal = subtotal,
      discountAmount = discountAmount,
      totalAmount = total,
      paymentMethod = paymentMethod,
      isPaid = isPaid,
      status = BookingStatus.REQUESTED,
      timeline = initialTimeline,
      createdAt = nowTime
    )

    val list = _bookings.value.toMutableList()
    list.add(0, newBooking)
    _bookings.value = list
    persistDoc("bookings", newBooking.id, newBooking.toFirestoreMap(includeCreatedTimestamp = true))

    // Ensure matching WorkshopCustomer exists in CRM without creating duplicates
    val existingCustomer = _workshopCustomers.value.firstOrNull { wc ->
      (resolvedPhone.isNotBlank() && wc.phone == resolvedPhone) ||
        wc.id == currentUid ||
        wc.customerId == currentUid
    }
    if (existingCustomer == null) {
      val crmId = if (currentUid.isNotBlank()) "wc_$currentUid" else "wc_${System.currentTimeMillis()}"
      val newCrmCustomer = WorkshopCustomer(
        id = crmId,
        workshopId = workshop.id,
        name = resolvedName,
        phone = resolvedPhone,
        email = currentUser?.email ?: "",
        address = pickupAddress,
        vehicles = listOf("${stampedVehicle.make} ${stampedVehicle.model} • ${stampedVehicle.regNumber}"),
        totalVisits = 1,
        totalSpend = total,
        loyaltyTier = LoyaltyTier.SILVER,
        lastVisitDate = nowTime,
        nextDueService = scheduledDate,
        customerId = currentUid.ifBlank { crmId }
      )
      _workshopCustomers.value = _workshopCustomers.value + newCrmCustomer
      persistDoc("workshopCustomers", newCrmCustomer.id, newCrmCustomer.toFirestoreMap())
    }

    // Notify Workshop (in-app + system push notification)
    addNotification(
      AppNotification(
        id = "notif_bk_${System.currentTimeMillis()}",
        recipientRole = UserRole.WORKSHOP_PARTNER,
        workshopId = workshop.id,
        title = "New Booking Received!",
        message = "Appointment #${newBooking.bookingNumber} for ${vehicle.make} ${vehicle.model} on $scheduledDate.",
        type = "BOOKING",
        timestamp = nowTime
      )
    )
    com.example.NandhiApplication.appContext?.let { ctx ->
      com.example.service.NandhiFirebaseMessagingService.notifyWorkshopBookingReceived(
        context = ctx,
        bookingNumber = newBooking.bookingNumber,
        customerName = resolvedName,
        vehicleLabel = "${vehicle.make} ${vehicle.model} (${vehicle.regNumber})",
        serviceSummary = selectedServices.joinToString(", ") { it.name }.ifBlank { "Vehicle Service" },
        scheduledDate = "$scheduledDate $timeSlot"
      )
      com.example.service.NandhiFirebaseMessagingService.updateLiveTrackingNotification(
        context = ctx,
        bookingId = newBooking.id,
        bookingNumber = newBooking.bookingNumber,
        workshopName = workshop.name,
        vehicleLabel = "${vehicle.make} ${vehicle.model} (${vehicle.regNumber})",
        statusLabel = newBooking.status.display,
        stepIndex = 1,
        totalSteps = 7,
        etaLabel = "Slot: $timeSlot",
        isCompleted = false
      )
    }

    return newBooking
  }

  fun advanceBookingStatus(
    bookingId: String,
    serviceAdvisorName: String? = null,
    changedBy: String = "Workshop",
    technicianName: String? = null,
    requireJobCardSaved: Boolean = false
  ): Booking? {
    val currentBookings = _bookings.value.toMutableList()
    val index = currentBookings.indexOfFirst { it.id == bookingId }
    if (index == -1) return null

    val booking = currentBookings[index]
    val oldStatus = booking.status
    val nextStatus = when (booking.status) {
      BookingStatus.REQUESTED -> BookingStatus.ACCEPTED
      BookingStatus.ACCEPTED -> BookingStatus.VEHICLE_RECEIVED
      BookingStatus.VEHICLE_RECEIVED -> BookingStatus.SERVICE_STARTED
      BookingStatus.SERVICE_STARTED -> BookingStatus.SERVICE_COMPLETED
      BookingStatus.SERVICE_COMPLETED -> BookingStatus.READY_FOR_PICKUP
      BookingStatus.READY_FOR_PICKUP -> {
        // Payment happens AFTER Ready! Delivery requires payment completion.
        if (!booking.isPaid) {
          // If customer has not completed payment yet, stay in READY_FOR_PICKUP or require payment
          return booking
        }
        BookingStatus.DELIVERED
      }
      else -> booking.status
    }

    if (nextStatus == booking.status) return booking
    if (nextStatus == BookingStatus.VEHICLE_RECEIVED && requireJobCardSaved && !isJobCardCompletedAndSaved(booking.id)) {
      return booking
    }

    val timeNow = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date())
    val dateNow = SimpleDateFormat("dd-MM-yyyy", Locale.getDefault()).format(Date())

    val effectiveAdvisor = serviceAdvisorName?.ifBlank { null } ?: booking.serviceAdvisor
    val effectiveTechnician = technicianName?.ifBlank { null } ?: booking.technicianName

    val updatedTimeline = booking.timeline.map { item ->
      if (item.status == nextStatus) {
        item.copy(
          isCompleted = true,
          time = timeNow,
          serviceAdvisor = effectiveAdvisor ?: item.serviceAdvisor
        )
      } else item
    }

    // Record formal status history audit entry
    val newHistoryEntry = StatusHistoryItem(
      previousStatus = oldStatus,
      newStatus = nextStatus,
      date = dateNow,
      time = timeNow,
      changedBy = changedBy,
      serviceAdvisor = effectiveAdvisor
    )
    val updatedHistory = booking.statusHistory + newHistoryEntry

    // Create Invoice when Ready for Pickup (so customer can review and pay)
    val updatedInvoice = if (nextStatus == BookingStatus.READY_FOR_PICKUP || nextStatus == BookingStatus.DELIVERED) {
      (booking.invoice ?: Invoice(
        invoiceNumber = "INV-${booking.bookingNumber}",
        date = dateNow,
        partsTotal = (booking.totalAmount * 0.55).toInt(),
        labourTotal = (booking.totalAmount * 0.30).toInt(),
        discountTotal = booking.discountAmount,
        gstAmount = (booking.totalAmount * 0.15).toInt(),
        grandTotal = booking.totalAmount,
        paymentMode = booking.paymentMethod,
        isPaid = booking.isPaid,
        customerId = booking.customerId,
        workshopId = booking.workshopId
      )).let { inv ->
        inv.copy(
          workshopId = inv.workshopId.ifBlank { booking.workshopId },
          customerId = inv.customerId.ifBlank { booking.customerId }
        )
      }
    } else booking.invoice

    val updatedBooking = booking.copy(
      status = nextStatus,
      previousStatus = oldStatus,
      serviceAdvisor = effectiveAdvisor,
      technicianName = effectiveTechnician,
      timeline = updatedTimeline,
      invoice = updatedInvoice,
      statusHistory = updatedHistory
    )

    currentBookings[index] = updatedBooking
    _bookings.value = currentBookings

    if (nextStatus == BookingStatus.SERVICE_COMPLETED ||
        nextStatus == BookingStatus.READY_FOR_PICKUP ||
        nextStatus == BookingStatus.DELIVERED) {
      onServiceCompleted(updatedBooking)
    }

    // Sync linked JobCard stage & technician from Booking progression
    val linkedJc = _jobCards.value.find { it.id == updatedBooking.jobCardId || it.bookingId == updatedBooking.id }
    if (linkedJc != null) {
      val targetJcStage = when (nextStatus) {
        BookingStatus.VEHICLE_RECEIVED -> if (linkedJc.stage.stepOrder < JobCardStage.CHECK_IN.stepOrder) JobCardStage.CHECK_IN else null
        BookingStatus.SERVICE_STARTED -> if (linkedJc.stage.stepOrder < JobCardStage.IN_PROGRESS.stepOrder) JobCardStage.IN_PROGRESS else null
        BookingStatus.SERVICE_COMPLETED -> if (linkedJc.stage.stepOrder < JobCardStage.QUALITY_CHECK.stepOrder) JobCardStage.QUALITY_CHECK else null
        BookingStatus.READY_FOR_PICKUP -> if (linkedJc.stage.stepOrder < JobCardStage.READY_FOR_DELIVERY.stepOrder) JobCardStage.READY_FOR_DELIVERY else null
        BookingStatus.DELIVERED -> if (linkedJc.stage != JobCardStage.DELIVERED && linkedJc.stage != JobCardStage.CLOSED) JobCardStage.DELIVERED else null
        else -> null
      }
      val syncedTech = effectiveTechnician ?: linkedJc.assignedTechnician
      val nextStage = targetJcStage ?: linkedJc.stage
      val updatedJc = linkedJc.copy(
        stage = nextStage,
        assignedTechnician = syncedTech,
        serviceAdvisorName = effectiveAdvisor ?: linkedJc.serviceAdvisorName
      )
      _jobCards.value = _jobCards.value.map { if (it.id == updatedJc.id) updatedJc else it }
      persistDoc("jobCards", updatedJc.id, updatedJc.toFirestoreMap())
      if (nextStage == JobCardStage.DELIVERED || nextStage == JobCardStage.CLOSED) {
        releaseBayAndTechForJobCard(updatedJc)
      }
    }

    // Sync full Booking & Invoice to Firebase Firestore in Real-Time
    persistDoc("bookings", updatedBooking.id, updatedBooking.toFirestoreMap())
    if (updatedInvoice != null) {
      persistDoc("invoices", updatedInvoice.invoiceNumber, updatedInvoice.toFirestoreMap())
    }

    // Log this action to the Admin Audit Log
    logAudit(
      actionType = AuditActionType.BOOKING_STATUS_CHANGED,
      actorName = changedBy,
      actorRole = if (changedBy.contains("Admin", ignoreCase = true)) UserRole.ADMIN else UserRole.WORKSHOP_PARTNER,
      entityName = "Booking #${booking.bookingNumber}",
      description = "Status transitioned from '${oldStatus.display}' to '${nextStatus.display}'." +
        (effectiveTechnician?.let { " Assigned Technician: $it." } ?: "") +
        (effectiveAdvisor?.let { " Advisor: $it." } ?: "")
    )

    // Notify Customer about status change (in-app + system push + Live Tracking Widget)
    addNotification(
      AppNotification(
        id = "notif_cust_status_${System.currentTimeMillis()}",
        recipientUserId = updatedBooking.customerId.ifBlank { null },
        recipientRole = UserRole.CUSTOMER,
        workshopId = updatedBooking.workshopId,
        title = "Booking Status: ${nextStatus.display}",
        message = if (nextStatus == BookingStatus.READY_FOR_PICKUP) {
          "Your vehicle service is completed and ready for pickup at ${booking.workshopName}! Please complete your payment of ₹${booking.totalAmount}." +
            (effectiveTechnician?.let { " Serviced by Technician $it." } ?: "")
        } else {
          "Your booking #${booking.bookingNumber} at ${booking.workshopName} is now ${nextStatus.display}." +
            (effectiveTechnician?.let { " Serviced by: $it." } ?: "") +
            (effectiveAdvisor?.let { " Service Advisor: $it." } ?: "")
        },
        type = "BOOKING",
        timestamp = timeNow
      )
    )
    com.example.NandhiApplication.appContext?.let { ctx ->
      val vehicleLbl = "${booking.vehicle.make} ${booking.vehicle.model} (${booking.vehicle.regNumber})"
      com.example.service.NandhiFirebaseMessagingService.notifyCustomerBookingStatus(
        context = ctx,
        bookingNumber = booking.bookingNumber,
        statusLabel = nextStatus.display,
        workshopName = booking.workshopName,
        vehicleLabel = vehicleLbl,
        technicianName = effectiveTechnician,
        isReadyForPickup = nextStatus == BookingStatus.READY_FOR_PICKUP,
        totalAmount = booking.totalAmount
      )
      val stepIdx = when (nextStatus) {
        BookingStatus.REQUESTED -> 1
        BookingStatus.ACCEPTED -> 2
        BookingStatus.VEHICLE_RECEIVED -> 3
        BookingStatus.SERVICE_STARTED -> 4
        BookingStatus.SERVICE_COMPLETED -> 5
        BookingStatus.READY_FOR_PICKUP -> 6
        BookingStatus.DELIVERED -> 7
        else -> 1
      }
      com.example.service.NandhiFirebaseMessagingService.updateLiveTrackingNotification(
        context = ctx,
        bookingId = updatedBooking.id,
        bookingNumber = updatedBooking.bookingNumber,
        workshopName = updatedBooking.workshopName,
        vehicleLabel = vehicleLbl,
        statusLabel = nextStatus.display,
        stepIndex = stepIdx,
        totalSteps = 7,
        technicianName = effectiveTechnician,
        etaLabel = if (nextStatus == BookingStatus.READY_FOR_PICKUP) "Ready for Pickup" else "In Progress",
        isCompleted = nextStatus == BookingStatus.DELIVERED || nextStatus == BookingStatus.CANCELLED
      )
    }

    return updatedBooking
  }

  fun revertBookingStatus(bookingId: String, changedBy: String = "Workshop"): Booking? {
    val currentBookings = _bookings.value.toMutableList()
    val index = currentBookings.indexOfFirst { it.id == bookingId }
    if (index == -1) return null

    val booking = currentBookings[index]
    val oldStatus = booking.status
    val previousTargetStatus = when (booking.status) {
      BookingStatus.ACCEPTED -> BookingStatus.REQUESTED
      BookingStatus.VEHICLE_RECEIVED -> BookingStatus.ACCEPTED
      BookingStatus.SERVICE_STARTED -> BookingStatus.VEHICLE_RECEIVED
      BookingStatus.SERVICE_COMPLETED -> BookingStatus.SERVICE_STARTED
      BookingStatus.READY_FOR_PICKUP -> BookingStatus.SERVICE_COMPLETED
      BookingStatus.DELIVERED -> BookingStatus.READY_FOR_PICKUP
      else -> booking.status
    }

    if (previousTargetStatus == booking.status) return booking

    val timeNow = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date())
    val dateNow = SimpleDateFormat("dd-MM-yyyy", Locale.getDefault()).format(Date())

    val updatedTimeline = booking.timeline.map { item ->
      if (item.status == oldStatus) {
        item.copy(isCompleted = false, time = "Pending")
      } else item
    }

    val newHistoryEntry = StatusHistoryItem(
      previousStatus = oldStatus,
      newStatus = previousTargetStatus,
      date = dateNow,
      time = timeNow,
      changedBy = changedBy,
      serviceAdvisor = booking.serviceAdvisor
    )
    val updatedHistory = booking.statusHistory + newHistoryEntry

    val updatedBooking = booking.copy(
      status = previousTargetStatus,
      previousStatus = oldStatus,
      timeline = updatedTimeline,
      statusHistory = updatedHistory
    )

    currentBookings[index] = updatedBooking
    _bookings.value = currentBookings
    persistDoc("bookings", updatedBooking.id, updatedBooking.toFirestoreMap())

    addNotification(
      AppNotification(
        id = "notif_cust_status_rev_${System.currentTimeMillis()}",
        recipientUserId = updatedBooking.customerId.ifBlank { null },
        recipientRole = UserRole.CUSTOMER,
        workshopId = updatedBooking.workshopId,
        title = "Booking Status Reverted: ${previousTargetStatus.display}",
        message = "Your booking #${booking.bookingNumber} at ${booking.workshopName} was toggled back to ${previousTargetStatus.display} by the service workshop.",
        type = "BOOKING",
        timestamp = timeNow
      )
    )

    return updatedBooking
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
  ): Booking? {
    val currentBookings = _bookings.value.toMutableList()
    val index = currentBookings.indexOfFirst { it.id == bookingId }
    if (index == -1) return null

    val existing = currentBookings[index]
    val updatedVehicle = existing.vehicle.copy(
      make = vehicleMake.trim(),
      model = vehicleModel.trim(),
      regNumber = vehicleRegNumber.trim().uppercase()
    )
    val updatedBooking = existing.copy(
      customerName = customerName.trim(),
      customerPhone = customerPhone.trim(),
      vehicle = updatedVehicle,
      scheduledDate = scheduledDate.trim(),
      scheduledTimeSlot = scheduledTimeSlot.trim(),
      customerNotes = customerNotes.trim()
    )

    currentBookings[index] = updatedBooking
    _bookings.value = currentBookings
    persistDoc("bookings", updatedBooking.id, updatedBooking.toFirestoreMap())

    // Sync linked JobCard customer & vehicle details
    _jobCards.value = _jobCards.value.map { jc ->
      if (jc.id == updatedBooking.jobCardId || jc.bookingId == updatedBooking.id) {
        val syncedJc = jc.copy(
          customerName = updatedBooking.customerName,
          customerPhone = updatedBooking.customerPhone,
          vehicleRegNumber = updatedBooking.vehicle.regNumber,
          vehicleMakeModel = "${updatedBooking.vehicle.make} ${updatedBooking.vehicle.model}".trim()
        )
        persistDoc("jobCards", syncedJc.id, syncedJc.toFirestoreMap())
        syncedJc
      } else jc
    }

    logAudit(
      actionType = AuditActionType.BOOKING_STATUS_CHANGED,
      actorName = "Workshop Partner",
      actorRole = UserRole.WORKSHOP_PARTNER,
      entityName = "Job Card #${existing.bookingNumber}",
      description = "Customer & vehicle details updated by Workshop in Job Card: ${updatedBooking.customerName} (${updatedBooking.vehicle.regNumber})"
    )

    return updatedBooking
  }

  fun recordBookingPayment(bookingId: String, paymentMode: String, transactionRef: String? = null): Booking? {
    val currentBookings = _bookings.value.toMutableList()
    val index = currentBookings.indexOfFirst { it.id == bookingId }
    if (index == -1) return null

    val booking = currentBookings[index]
    val timeNow = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date())
    val dateNow = SimpleDateFormat("dd-MM-yyyy", Locale.getDefault()).format(Date())

    val updatedInvoice = (booking.invoice ?: Invoice(
      invoiceNumber = "INV-${booking.bookingNumber}",
      date = dateNow,
      partsTotal = (booking.totalAmount * 0.55).toInt(),
      labourTotal = (booking.totalAmount * 0.30).toInt(),
      discountTotal = booking.discountAmount,
      gstAmount = (booking.totalAmount * 0.15).toInt(),
      grandTotal = booking.totalAmount,
      paymentMode = paymentMode,
      isPaid = true,
      customerId = booking.customerId,
      workshopId = booking.workshopId
    )).copy(
      isPaid = true,
      paymentMode = paymentMode,
      customerId = booking.customerId,
      workshopId = booking.workshopId
    )

    val updatedBooking = booking.copy(
      isPaid = true,
      paymentMethod = paymentMode,
      invoice = updatedInvoice
    )

    currentBookings[index] = updatedBooking
    _bookings.value = currentBookings
    persistDoc("bookings", updatedBooking.id, updatedBooking.toFirestoreMap())
    persistDoc("invoices", updatedInvoice.invoiceNumber, updatedInvoice.toFirestoreMap())

    if (!booking.isPaid) {
      val currentWorkshops = _workshops.value.toMutableList()
      val wsIndex = currentWorkshops.indexOfFirst { it.id == booking.workshopId }
      if (wsIndex != -1) {
        val ws = currentWorkshops[wsIndex]
        val newEarnings = ws.unsettledEarnings + (booking.totalAmount * 0.90).toInt()
        currentWorkshops[wsIndex] = ws.copy(unsettledEarnings = newEarnings)
        _workshops.value = currentWorkshops
      }
    }

    // Notify Workshop Partner about completed payment
    addNotification(
      AppNotification(
        id = "notif_ws_paid_${System.currentTimeMillis()}",
        recipientRole = UserRole.WORKSHOP_PARTNER,
        workshopId = booking.workshopId,
        title = "Payment Received: ₹${booking.totalAmount}",
        message = "Customer ${booking.customerName} completed payment of ₹${booking.totalAmount} via $paymentMode for booking #${booking.bookingNumber}.",
        type = "BOOKING",
        timestamp = timeNow
      )
    )

    // Notify Customer receipt
    addNotification(
      AppNotification(
        id = "notif_cust_receipt_${System.currentTimeMillis()}",
        recipientUserId = updatedBooking.customerId.ifBlank { null },
        recipientRole = UserRole.CUSTOMER,
        workshopId = booking.workshopId,
        title = "Payment Successful ✓",
        message = "Payment of ₹${booking.totalAmount} via $paymentMode received. Tax Invoice ${updatedInvoice.invoiceNumber} generated.",
        type = "SYSTEM",
        timestamp = timeNow
      )
    )

    return updatedBooking
  }

  fun resolveCouponCode(
    rawCode: String,
    subtotal: Int,
    workshopId: String? = null
  ): Result<OfferCoupon> {
    val cleanCode = rawCode.trim().uppercase()
    if (cleanCode.isBlank()) {
      return Result.failure(IllegalArgumentException("Please enter a coupon code."))
    }

    // 1. Check in-app coupons
    val appCoupon = _coupons.value.find { it.code.equals(cleanCode, ignoreCase = true) }
    if (appCoupon != null) {
      if (subtotal < appCoupon.minSpend) {
        return Result.failure(IllegalArgumentException("Minimum spend of ₹${appCoupon.minSpend} required for ${appCoupon.code}."))
      }
      return Result.success(appCoupon)
    }

    // 2. Check Admin Broadcast promo codes
    val bcPromo = _broadcastNotifications.value.firstOrNull {
      !it.promoCode.isNullOrBlank() && it.promoCode.equals(cleanCode, ignoreCase = true)
    }
    if (bcPromo != null) {
      val percentMatch = Regex("(\\d{1,2})%").find("${bcPromo.title} ${bcPromo.message}")
      val pct = percentMatch?.groupValues?.getOrNull(1)?.toIntOrNull()?.coerceIn(5, 50) ?: 20
      return Result.success(
        OfferCoupon(
          id = "ext_bc_$cleanCode",
          code = cleanCode,
          title = bcPromo.title,
          description = bcPromo.message,
          discountPercent = pct,
          maxDiscount = 300,
          minSpend = 0,
          expiryDate = "Campaign Active"
        )
      )
    }

    // 3. Check Approved Workshop Offers matching code/title token
    val wsList = if (!workshopId.isNullOrBlank()) {
      _workshops.value.filter { it.id == workshopId }
    } else _workshops.value
    val wsOffer = wsList.flatMap { it.offers }
      .firstOrNull { offer ->
        offer.status == ApprovalStatus.APPROVED && offer.isActive && (
          offer.id.equals(cleanCode, ignoreCase = true) ||
            offer.title.replace(" ", "").equals(cleanCode, ignoreCase = true) ||
            offer.title.uppercase().contains(cleanCode)
          )
      }
    if (wsOffer != null) {
      val discountCap = (wsOffer.originalPrice - wsOffer.offerPrice).coerceAtLeast(100)
      return Result.success(
        OfferCoupon(
          id = "ws_off_${wsOffer.id}",
          code = cleanCode,
          title = wsOffer.title,
          description = wsOffer.description,
          discountPercent = wsOffer.discountPercent.coerceIn(5, 50),
          maxDiscount = discountCap,
          minSpend = 0,
          expiryDate = wsOffer.endDate
        )
      )
    }

    // 4. Recognized External Partner & Promotional Coupon Codes
    val externalCatalog = mapOf(
      "SAVE10" to OfferCoupon("ext_save10", "SAVE10", "External Partner 10% Off", "Save 10% up to ₹150 via partner promo", 10, 150, 0, "Partner Offer"),
      "EXT15" to OfferCoupon("ext_15", "EXT15", "External Campaign 15% Off", "Get 15% off up to ₹250 on services", 15, 250, 300, "Partner Offer"),
      "WELCOME100" to OfferCoupon("ext_w100", "WELCOME100", "Welcome Partner ₹100 Off", "Save up to ₹100 on your first booking", 25, 100, 350, "Partner Offer"),
      "PARTNER20" to OfferCoupon("ext_p20", "PARTNER20", "Partner Privilege 20% Off", "20% off up to ₹300 from external partner", 20, 300, 500, "Partner Offer"),
      "FEST25" to OfferCoupon("ext_f25", "FEST25", "Festival Special 25% Off", "25% off up to ₹400 on car care", 25, 400, 800, "Seasonal Offer")
    )
    externalCatalog[cleanCode]?.let { ext ->
      if (subtotal < ext.minSpend) {
        return Result.failure(IllegalArgumentException("Minimum spend of ₹${ext.minSpend} required for ${ext.code}."))
      }
      return Result.success(ext)
    }

    // Generic external partner promo pattern (e.g. EXT..., PROMO..., AUTO..., PARTNER..., VIP...)
    val isExternalPromoPattern = Regex("^(EXT|PROMO|PARTNER|AUTO|CAR|VIP|NANDHI)[A-Z0-9_-]{2,14}$").matches(cleanCode)
    if (isExternalPromoPattern) {
      return Result.success(
        OfferCoupon(
          id = "ext_$cleanCode",
          code = cleanCode,
          title = "External Promo ($cleanCode)",
          description = "External voucher 10% off (up to ₹250)",
          discountPercent = 10,
          maxDiscount = 250,
          minSpend = 0,
          expiryDate = "External Voucher"
        )
      )
    }

    return Result.failure(IllegalArgumentException("Invalid coupon code '$cleanCode'. Try NANDHI100, ALIGN50, SAVE10, or EXT15."))
  }

  fun applyCouponToBooking(bookingId: String, rawCode: String): Result<Booking> {
    val currentBookings = _bookings.value.toMutableList()
    val index = currentBookings.indexOfFirst { it.id == bookingId }
    if (index == -1) {
      return Result.failure(IllegalArgumentException("Booking not found"))
    }
    val existing = currentBookings[index]
    if (existing.isPaid) {
      return Result.failure(IllegalStateException("Cannot apply coupon after payment is completed"))
    }

    val couponResult = resolveCouponCode(rawCode, existing.subtotal, existing.workshopId)
    val coupon = couponResult.getOrElse { return Result.failure(it) }

    val calcDiscount = ((existing.subtotal * coupon.discountPercent) / 100)
      .coerceAtMost(coupon.maxDiscount)
      .coerceAtLeast(1)
      .coerceAtMost(existing.subtotal)

    val newTotal = (existing.subtotal - calcDiscount).coerceAtLeast(0)
    val updatedInvoice = existing.invoice?.copy(
      discountTotal = calcDiscount,
      grandTotal = newTotal
    )
    val updatedBooking = existing.copy(
      discountAmount = calcDiscount,
      totalAmount = newTotal,
      invoice = updatedInvoice
    )
    currentBookings[index] = updatedBooking
    _bookings.value = currentBookings
    persistDoc("bookings", updatedBooking.id, updatedBooking.toFirestoreMap())
    if (updatedInvoice != null) {
      persistDoc("invoices", updatedInvoice.invoiceNumber, updatedInvoice.toFirestoreMap())
    }
    return Result.success(updatedBooking)
  }

  fun recordPendingRazorpayPayment(bookingId: String, paymentId: String, orderId: String?): Booking? {
    val currentBookings = _bookings.value.toMutableList()
    val index = currentBookings.indexOfFirst { it.id == bookingId }
    if (index == -1) return null

    val booking = currentBookings[index]
    val updatedBooking = booking.copy(
      isPaid = false,
      paymentMethod = "Razorpay Online (Pending Server Verification - $paymentId)"
    )
    currentBookings[index] = updatedBooking
    _bookings.value = currentBookings
    persistDoc("bookings", updatedBooking.id, updatedBooking.toFirestoreMap())
    return updatedBooking
  }

  fun recordCustomerPaymentByStaff(
    bookingId: String,
    method: String,
    amount: Int,
    staffId: String,
    staffRole: String,
    reference: String? = null
  ): Boolean {
    val currentBookings = _bookings.value.toMutableList()
    val index = currentBookings.indexOfFirst { it.id == bookingId }
    if (index == -1) return false

    val booking = currentBookings[index]
    val timeNow = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date())
    val dateNow = SimpleDateFormat("dd-MM-yyyy", Locale.getDefault()).format(Date())

    val updatedInvoice = (booking.invoice ?: Invoice(
      invoiceNumber = "INV-${booking.bookingNumber}",
      date = dateNow,
      partsTotal = (amount * 0.55).toInt(),
      labourTotal = (amount * 0.30).toInt(),
      discountTotal = booking.discountAmount,
      gstAmount = (amount * 0.15).toInt(),
      grandTotal = amount,
      paymentMode = method,
      isPaid = true,
      customerId = booking.customerId,
      workshopId = booking.workshopId
    )).copy(
      isPaid = true,
      paymentMode = method,
      customerId = booking.customerId,
      workshopId = booking.workshopId
    )

    val updatedBooking = booking.copy(
      isPaid = true,
      paymentMethod = method,
      invoice = updatedInvoice
    )

    currentBookings[index] = updatedBooking
    _bookings.value = currentBookings

    val currentWorkshops = _workshops.value.toMutableList()
    val wsIndex = currentWorkshops.indexOfFirst { it.id == booking.workshopId }
    if (wsIndex != -1) {
      val ws = currentWorkshops[wsIndex]
      val newEarnings = ws.unsettledEarnings + (amount * 0.90).toInt()
      currentWorkshops[wsIndex] = ws.copy(unsettledEarnings = newEarnings)
      _workshops.value = currentWorkshops
    }

    val payMethodEnum = when {
      method.contains("Cash", ignoreCase = true) -> PaymentMethod.CASH
      method.contains("Card", ignoreCase = true) -> PaymentMethod.CARD
      method.contains("UPI", ignoreCase = true) -> PaymentMethod.UPI
      else -> PaymentMethod.BANK_TRANSFER
    }

    val payment = Payment(
      id = "pay_staff_${System.currentTimeMillis()}",
      invoiceId = updatedInvoice.invoiceNumber,
      amount = amount,
      method = payMethodEnum,
      reference = reference ?: "",
      receivedAt = dateNow,
      receivedBy = "$staffId ($staffRole)",
      type = PaymentType.FINAL,
      notes = "Staff $staffRole recorded payment via $method",
      workshopId = booking.workshopId,
      customerId = booking.customerId
    )
    recordPayment(payment, who = staffRole, userRole = UserRole.WORKSHOP_PARTNER)

    persistDoc("bookings", updatedBooking.id, updatedBooking.toFirestoreMap())
    persistDoc("invoices", updatedInvoice.invoiceNumber, updatedInvoice.toFirestoreMap())

    addNotification(
      AppNotification(
        id = "notif_staff_pay_${System.currentTimeMillis()}",
        recipientRole = UserRole.WORKSHOP_PARTNER,
        workshopId = booking.workshopId,
        title = "Counter Payment Recorded",
        message = "Staff $staffRole recorded payment of ₹$amount via $method for booking #${booking.bookingNumber}.",
        type = "PAYMENT",
        timestamp = timeNow
      )
    )

    return true
  }

  fun cancelBooking(
    bookingId: String,
    reason: String = "Cancelled by user",
    enableWorkshopRevertWindow: Boolean = false
  ) {
    val currentBookings = _bookings.value.toMutableList()
    val index = currentBookings.indexOfFirst { it.id == bookingId }
    if (index != -1) {
      val booking = currentBookings[index]
      val timeNow = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date())
      val dateNow = SimpleDateFormat("dd-MM-yyyy", Locale.getDefault()).format(Date())
      val cleanReason = reason.trim().ifBlank { "Cancelled by workshop" }
      val cancelHistory = StatusHistoryItem(
        previousStatus = booking.status,
        newStatus = BookingStatus.CANCELLED,
        date = dateNow,
        time = timeNow,
        changedBy = if (enableWorkshopRevertWindow) "Workshop ($cleanReason)" else cleanReason,
        serviceAdvisor = booking.serviceAdvisor
      )
      val noteSuffix = if (enableWorkshopRevertWindow) {
        if (booking.customerNotes.isBlank()) "[Cancel Remark: $cleanReason]" else "${booking.customerNotes} | [Cancel Remark: $cleanReason]"
      } else booking.customerNotes
      val updated = booking.copy(
        previousStatus = booking.status,
        status = BookingStatus.CANCELLED,
        statusHistory = booking.statusHistory + cancelHistory,
        customerNotes = noteSuffix
      )
      currentBookings[index] = updated
      _bookings.value = currentBookings
      persistDoc("bookings", updated.id, updated.toFirestoreMap())
      if (enableWorkshopRevertWindow) {
        _recentCancellation.value = RecentCancellationRecord(
          bookingId = booking.id,
          bookingNumber = booking.bookingNumber,
          previousStatus = booking.status,
          previousTimeline = booking.timeline,
          previousStatusHistory = booking.statusHistory,
          remarks = cleanReason,
          expiresAtMs = System.currentTimeMillis() + 4500L
        )
      }
    }
  }

  fun revertRecentCancellation(bookingId: String): Booking? {
    val record = _recentCancellation.value ?: return null
    if (record.bookingId != bookingId) return null
    val currentBookings = _bookings.value.toMutableList()
    val index = currentBookings.indexOfFirst { it.id == bookingId }
    if (index == -1) {
      _recentCancellation.value = null
      return null
    }
    val booking = currentBookings[index]
    val timeNow = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date())
    val dateNow = SimpleDateFormat("dd-MM-yyyy", Locale.getDefault()).format(Date())
    val revertHistory = StatusHistoryItem(
      previousStatus = BookingStatus.CANCELLED,
      newStatus = record.previousStatus,
      date = dateNow,
      time = timeNow,
      changedBy = "Cancellation Reverted by Workshop",
      serviceAdvisor = booking.serviceAdvisor
    )
    val restored = booking.copy(
      status = record.previousStatus,
      timeline = record.previousTimeline,
      statusHistory = booking.statusHistory + revertHistory
    )
    currentBookings[index] = restored
    _bookings.value = currentBookings
    _recentCancellation.value = null
    persistDoc("bookings", restored.id, restored.toFirestoreMap())
    return restored
  }

  fun dismissRecentCancellationBanner() {
    _recentCancellation.value = null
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
  ): Booking? {
    val currentBookings = _bookings.value.toMutableList()
    val index = currentBookings.indexOfFirst { it.id == bookingId }
    if (index == -1) return null

    val booking = currentBookings[index]
    val updatedVehicle = booking.vehicle.copy(
      make = vehicleMake,
      model = vehicleModel,
      regNumber = vehicleRegNumber
    )

    val updatedBooking = booking.copy(
      customerName = customerName,
      customerPhone = customerPhone,
      vehicle = updatedVehicle,
      scheduledDate = scheduledDate,
      scheduledTimeSlot = scheduledTimeSlot,
      isPickupRequired = isPickupRequired,
      pickupAddress = pickupAddress,
      customerNotes = customerNotes
    )

    currentBookings[index] = updatedBooking
    _bookings.value = currentBookings
    persistDoc("bookings", updatedBooking.id, updatedBooking.toFirestoreMap())

    logAudit(
      actionType = AuditActionType.BOOKING_STATUS_CHANGED,
      actorName = "Workshop",
      actorRole = UserRole.WORKSHOP_PARTNER,
      entityName = "Booking #${booking.bookingNumber}",
      description = "Customer booking details updated (Name: $customerName, Reg: $vehicleRegNumber, Slot: $scheduledDate $scheduledTimeSlot)."
    )

    return updatedBooking
  }

  fun submitReview(
    bookingId: String,
    workshopId: String,
    ratingQuality: Int,
    ratingCleanliness: Int,
    ratingBehaviour: Int,
    ratingPrice: Int,
    comment: String
  ) {
    val overall = (ratingQuality + ratingCleanliness + ratingBehaviour + ratingPrice) / 4.0
    val currentUid = firebaseAuth?.currentUser?.uid ?: _authSession.value.currentUser?.id ?: ""
    val newReview = Review(
      id = "rev_${System.currentTimeMillis()}",
      bookingId = bookingId,
      workshopId = workshopId,
      customerName = _authSession.value.currentUser?.name ?: "Customer",
      date = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date()),
      ratingQuality = ratingQuality,
      ratingCleanliness = ratingCleanliness,
      ratingBehaviour = ratingBehaviour,
      ratingPrice = ratingPrice,
      overallRating = overall,
      comment = comment,
      customerId = currentUid
    )
    val curReviews = _reviews.value.toMutableList()
    curReviews.add(0, newReview)
    _reviews.value = curReviews
    persistDoc("reviews", newReview.id, newReview.toFirestoreMap())

    val currentBookings = _bookings.value.toMutableList()
    val index = currentBookings.indexOfFirst { it.id == bookingId }
    if (index != -1) {
      val updatedBooking = currentBookings[index].copy(hasReview = true)
      currentBookings[index] = updatedBooking
      _bookings.value = currentBookings
      persistDoc("bookings", updatedBooking.id, updatedBooking.toFirestoreMap())
    }
  }

  fun scratchCard(id: String) {
    var rewardAmount = 0
    var scratchedCard: ScratchCard? = null
    _scratchCards.value = _scratchCards.value.map {
      if (it.id == id && !it.isScratched) {
        rewardAmount = it.rewardAmount
        val upd = it.copy(isScratched = true)
        scratchedCard = upd
        upd
      } else it
    }
    val currentUser = _authSession.value.currentUser
    if (currentUser != null && firestoreDb != null && scratchedCard != null) {
      val card = scratchedCard!!
      firestoreDb?.collection("wallets")?.document(currentUser.id)
        ?.collection("scratchCards")?.document(card.id)?.set(
          mapOf(
            "id" to card.id,
            "title" to card.title,
            "rewardText" to card.rewardText,
            "rewardAmount" to card.rewardAmount,
            "isScratched" to true,
            "updatedAt" to FieldValue.serverTimestamp()
          ),
          SetOptions.merge()
        )
    }
    if (rewardAmount > 0) {
      creditWallet(
        amount = rewardAmount.toDouble(),
        source = "SCRATCH_CARD",
        description = "Mystery Scratch Card Reward"
      )
    }
  }

  fun creditWallet(amount: Double, source: String, description: String) {
    val tx = WalletTransaction(
      id = "wtx_${System.currentTimeMillis()}",
      type = "CREDIT",
      amount = amount,
      source = source,
      description = description,
      createdAt = System.currentTimeMillis()
    )
    val newBal = _wallet.value.balance + amount
    _wallet.value = _wallet.value.copy(
      balance = newBal,
      transactions = listOf(tx) + _wallet.value.transactions
    )
    val currentUser = _authSession.value.currentUser
    if (currentUser != null && firestoreDb != null) {
      try {
        val walletRef = firestoreDb!!.collection("wallets").document(currentUser.id)
        walletRef.set(
          mapOf(
            "balance" to newBal,
            "currency" to "INR",
            "updatedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
          ),
          com.google.firebase.firestore.SetOptions.merge()
        )
        walletRef.collection("transactions").document(tx.id).set(
          mapOf(
            "id" to tx.id,
            "type" to tx.type,
            "amount" to tx.amount,
            "source" to tx.source,
            "description" to tx.description,
            "createdAt" to tx.createdAt
          ),
          SetOptions.merge()
        )
      } catch (e: Exception) {
        Log.w(TAG, "Failed to persist wallet credit to Firestore: ${e.message}")
      }
    }
  }

  fun debitWallet(amount: Double, description: String): Boolean {
    if (_wallet.value.balance < amount) return false
    val tx = WalletTransaction(
      id = "wtx_deb_${System.currentTimeMillis()}",
      type = "DEBIT",
      amount = amount,
      source = "BOOKING_PAYMENT",
      description = description,
      createdAt = System.currentTimeMillis()
    )
    val newBal = _wallet.value.balance - amount
    _wallet.value = _wallet.value.copy(
      balance = newBal,
      transactions = listOf(tx) + _wallet.value.transactions
    )
    val currentUser = _authSession.value.currentUser
    if (currentUser != null && firestoreDb != null) {
      try {
        val walletRef = firestoreDb!!.collection("wallets").document(currentUser.id)
        walletRef.set(
          mapOf(
            "balance" to newBal,
            "currency" to "INR",
            "updatedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
          ),
          com.google.firebase.firestore.SetOptions.merge()
        )
        walletRef.collection("transactions").document(tx.id).set(
          mapOf(
            "id" to tx.id,
            "type" to tx.type,
            "amount" to tx.amount,
            "source" to tx.source,
            "description" to tx.description,
            "createdAt" to tx.createdAt
          ),
          SetOptions.merge()
        )
      } catch (e: Exception) {
        Log.w(TAG, "Failed to persist wallet debit to Firestore: ${e.message}")
      }
    }
    return true
  }

  fun requestWithdrawal(workshopId: String, amount: Int): Result<Boolean> {
    val ws = _workshops.value.find { it.id == workshopId }
      ?: return Result.failure(Exception("Workshop not found"))
    val banking = ws.bankingDetails
      ?: return Result.failure(Exception("Please link verified bank account details first"))
    if (amount <= 0) {
      return Result.failure(Exception("Withdrawal amount must be greater than zero"))
    }
    val currentEarnings = ws.unsettledEarnings
    if (currentEarnings < amount) {
      return Result.failure(Exception("Requested amount ₹$amount exceeds available unsettled balance ₹$currentEarnings"))
    }
    val updatedEarnings = currentEarnings - amount
    _workshops.value = _workshops.value.map {
      if (it.id == workshopId) it.copy(unsettledEarnings = updatedEarnings) else it
    }
    persistDoc(
      "workshops",
      workshopId,
      mapOf(
        "unsettledEarnings" to updatedEarnings,
        "updatedAt" to FieldValue.serverTimestamp()
      )
    )
    val wdrId = "wdr_${System.currentTimeMillis()}"
    val nowStr = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date())
    val actorName = _authSession.value.currentUser?.name ?: ws.ownerName.ifBlank { "Workshop Owner" }
    val withdrawal = SettlementWithdrawal(
      id = wdrId,
      workshopId = workshopId,
      workshopName = ws.name,
      amount = amount,
      status = SettlementWithdrawalStatus.PENDING_CONFIRMATION,
      bankName = banking.bankName,
      accountNumberMasked = banking.maskedAccountNumber,
      ifscCode = banking.ifscCode,
      accountHolderName = banking.accountHolderName,
      upiId = banking.upiId,
      requestedBy = actorName,
      createdAt = nowStr
    )
    _settlementWithdrawals.value = listOf(withdrawal) + _settlementWithdrawals.value
    persistDoc("settlementWithdrawals", wdrId, withdrawal.toFirestoreMap(), merge = false)

    addNotification(
      AppNotification(
        id = "notif_wdr_admin_${System.currentTimeMillis()}",
        recipientRole = UserRole.ADMIN,
        workshopId = workshopId,
        title = "New Settlement Request: ₹$amount",
        message = "${ws.name} requested withdrawal of ₹$amount to ${banking.bankName} (${banking.maskedAccountNumber}).",
        type = "SETTLEMENT_REQUEST",
        timestamp = nowStr
      )
    )
    logAudit(
      actionType = AuditActionType.PAYOUT_REQUESTED,
      actorName = actorName,
      actorRole = UserRole.WORKSHOP_PARTNER,
      entityName = "${ws.name} • $wdrId",
      description = "Settlement withdrawal raised for ₹$amount to ${banking.bankName} (${banking.maskedAccountNumber}).",
      previousValue = "Balance ₹$currentEarnings",
      newValue = "Pending ₹$amount (Rem ₹$updatedEarnings)"
    )
    return Result.success(true)
  }

  fun confirmSettlementWithdrawal(
    withdrawalId: String,
    transactionRef: String,
    adminNote: String? = null
  ): Result<SettlementWithdrawal> {
    val existing = _settlementWithdrawals.value.find { it.id == withdrawalId }
      ?: return Result.failure(Exception("Settlement withdrawal request not found"))
    if (existing.status != SettlementWithdrawalStatus.PENDING_CONFIRMATION) {
      return Result.failure(Exception("Settlement request is already ${existing.status.display}"))
    }
    val nowStr = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date())
    val adminName = _authSession.value.currentUser?.name ?: "Kenvira Platform Master"
    val cleanRef = transactionRef.trim().ifBlank { "UTR${System.currentTimeMillis().toString().takeLast(8)}" }
    val updated = existing.copy(
      status = SettlementWithdrawalStatus.CONFIRMED,
      confirmedAt = nowStr,
      confirmedBy = adminName,
      transactionRef = cleanRef,
      adminNote = adminNote?.trim()?.ifBlank { null }
    )
    _settlementWithdrawals.value = _settlementWithdrawals.value.map {
      if (it.id == withdrawalId) updated else it
    }
    persistDoc("settlementWithdrawals", withdrawalId, updated.toFirestoreMap())

    addNotification(
      AppNotification(
        id = "notif_wdr_conf_${System.currentTimeMillis()}",
        recipientRole = UserRole.WORKSHOP_PARTNER,
        workshopId = updated.workshopId,
        title = "Settlement Confirmed: ₹${updated.amount}",
        message = "Your payout of ₹${updated.amount} has been confirmed by Admin (Ref: $cleanRef).",
        type = "SETTLEMENT_CONFIRMED",
        timestamp = nowStr
      )
    )
    logAudit(
      actionType = AuditActionType.PAYMENT_PROCESSED,
      actorName = adminName,
      actorRole = UserRole.ADMIN,
      entityName = "${updated.workshopName} • ${updated.id}",
      description = "Admin confirmed settlement withdrawal of ₹${updated.amount}. Bank Ref: $cleanRef",
      previousValue = SettlementWithdrawalStatus.PENDING_CONFIRMATION.display,
      newValue = "Confirmed ($cleanRef)"
    )
    return Result.success(updated)
  }

  fun rejectSettlementWithdrawal(
    withdrawalId: String,
    reason: String
  ): Result<SettlementWithdrawal> {
    val existing = _settlementWithdrawals.value.find { it.id == withdrawalId }
      ?: return Result.failure(Exception("Settlement withdrawal request not found"))
    if (existing.status != SettlementWithdrawalStatus.PENDING_CONFIRMATION) {
      return Result.failure(Exception("Settlement request is already ${existing.status.display}"))
    }
    val cleanReason = reason.trim()
    if (cleanReason.isBlank()) {
      return Result.failure(Exception("Please provide a reason for rejecting this settlement request"))
    }
    val nowStr = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date())
    val adminName = _authSession.value.currentUser?.name ?: "Kenvira Platform Master"
    val updated = existing.copy(
      status = SettlementWithdrawalStatus.REJECTED,
      confirmedAt = nowStr,
      confirmedBy = adminName,
      adminNote = cleanReason
    )
    _settlementWithdrawals.value = _settlementWithdrawals.value.map {
      if (it.id == withdrawalId) updated else it
    }
    persistDoc("settlementWithdrawals", withdrawalId, updated.toFirestoreMap())

    // Refund unsettled earnings back to the workshop
    val ws = _workshops.value.find { it.id == updated.workshopId }
    if (ws != null) {
      val refundedBalance = ws.unsettledEarnings + updated.amount
      _workshops.value = _workshops.value.map {
        if (it.id == ws.id) it.copy(unsettledEarnings = refundedBalance) else it
      }
      persistDoc(
        "workshops",
        ws.id,
        mapOf(
          "unsettledEarnings" to refundedBalance,
          "updatedAt" to FieldValue.serverTimestamp()
        )
      )
    }

    addNotification(
      AppNotification(
        id = "notif_wdr_rej_${System.currentTimeMillis()}",
        recipientRole = UserRole.WORKSHOP_PARTNER,
        workshopId = updated.workshopId,
        title = "Settlement Rejected: ₹${updated.amount} Refunded",
        message = "Withdrawal was declined ($cleanReason). ₹${updated.amount} has been restored to your payout wallet.",
        type = "SETTLEMENT_REJECTED",
        timestamp = nowStr
      )
    )
    logAudit(
      actionType = AuditActionType.PAYOUT_REQUESTED,
      actorName = adminName,
      actorRole = UserRole.ADMIN,
      entityName = "${updated.workshopName} • ${updated.id}",
      description = "Admin rejected settlement of ₹${updated.amount} ($cleanReason) and refunded wallet balance.",
      previousValue = SettlementWithdrawalStatus.PENDING_CONFIRMATION.display,
      newValue = "Rejected & Refunded ₹${updated.amount}"
    )
    return Result.success(updated)
  }

  fun dismissReminder(id: String) {
    val currentUid = firebaseAuth?.currentUser?.uid ?: _authSession.value.currentUser?.id ?: ""
    _reminders.value = _reminders.value.map { rem ->
      if (rem.id == id) {
        val updated = rem.copy(
          isDismissed = true,
          userId = rem.userId.ifBlank { currentUid }
        )
        if (updated.userId.isNotBlank()) {
          persistDoc("maintenanceReminders", updated.id, updated.toFirestoreMap(currentUid))
        }
        updated
      } else rem
    }
  }

  fun onServiceCompleted(booking: Booking) {
    val matchingCategories = booking.services.map { it.categoryId }.toSet()
    val matchingNames = booking.services.map { it.name.lowercase() }
    val currentUid = firebaseAuth?.currentUser?.uid ?: _authSession.value.currentUser?.id ?: ""
    _reminders.value = _reminders.value.map { rem ->
      val matchesType = when (rem.type) {
        ReminderType.WHEEL_ALIGNMENT ->
          matchingCategories.contains("cat_align") ||
          matchingNames.any { it.contains("alignment") || it.contains("balancing") || it.contains("wheel") }
        ReminderType.ENGINE_OIL ->
          matchingCategories.contains("cat_service") ||
          matchingNames.any { it.contains("oil") || it.contains("periodic") || it.contains("general") }
        ReminderType.BATTERY_CHECK ->
          matchingCategories.contains("cat_battery") ||
          matchingNames.any { it.contains("battery") || it.contains("electric") }
        ReminderType.BRAKE_PADS ->
          matchingNames.any { it.contains("brake") }
        ReminderType.AC_DISINFECTION ->
          matchingCategories.contains("cat_ac") ||
          matchingNames.any { it.contains("ac") || it.contains("disinfection") || it.contains("cool") }
        ReminderType.TYRE_ROTATION ->
          matchingCategories.contains("cat_tyres") ||
          matchingNames.any { it.contains("tyre") || it.contains("rotation") }
        ReminderType.POLLUTION_CERTIFICATE ->
          matchingNames.any { it.contains("puc") || it.contains("pollution") || it.contains("emission") }
        ReminderType.INSURANCE_RENEWAL ->
          matchingNames.any { it.contains("insurance") }
      }
      val matchesVehicle = rem.vehicleId == booking.vehicle.id ||
          booking.vehicle.model.contains(rem.vehicleName, ignoreCase = true) ||
          rem.vehicleName.contains(booking.vehicle.model, ignoreCase = true)
      if (matchesType && matchesVehicle) {
        val updated = rem.copy(
          isDismissed = true,
          userId = rem.userId.ifBlank { booking.customerId.ifBlank { currentUid } }
        )
        if (updated.userId.isNotBlank() && (updated.userId == currentUid || _authSession.value.currentUser?.role == UserRole.ADMIN)) {
          persistDoc("maintenanceReminders", updated.id, updated.toFirestoreMap(updated.userId))
        }
        updated
      } else {
        rem
      }
    }
  }

  fun addReminder(reminder: MaintenanceReminder) {
    val currentUid = firebaseAuth?.currentUser?.uid ?: _authSession.value.currentUser?.id ?: ""
    val stamped = if (reminder.userId.isBlank()) reminder.copy(userId = currentUid) else reminder
    val list = _reminders.value.toMutableList()
    list.add(0, stamped)
    _reminders.value = list
    if (stamped.userId.isNotBlank()) {
      persistDoc("maintenanceReminders", stamped.id, stamped.toFirestoreMap())
    }
  }

  fun toggleWorkshopOpen(workshopId: String) {
    _workshops.value = _workshops.value.map { ws ->
      if (ws.id == workshopId) {
        val updated = ws.copy(isOpen = !ws.isOpen)
        persistDoc(
          "workshops",
          workshopId,
          mapOf("isOpen" to updated.isOpen, "updatedAt" to FieldValue.serverTimestamp())
        )
        updated
      } else ws
    }
  }

  fun toggleServiceAvailability(workshopId: String, serviceId: String) {
    _workshops.value = _workshops.value.map { ws ->
      if (ws.id == workshopId) {
        var toggledSvc: WorkshopService? = null
        val updatedServices = ws.services.map { svc ->
          if (svc.id == serviceId) {
            val next = svc.copy(isAvailable = !svc.isAvailable)
            toggledSvc = next
            next
          } else svc
        }
        val updated = ws.copy(services = updatedServices)
        persistDoc(
          "workshops",
          workshopId,
          mapOf(
            "services" to updatedServices.map { it.toFirestoreMap() },
            "updatedAt" to FieldValue.serverTimestamp()
          )
        )
        toggledSvc?.let { svc ->
          val auth = firebaseAuth
          if (auth == null || auth.currentUser != null) {
            firestoreDb?.collection("workshops")?.document(workshopId)
              ?.collection("services")?.document(svc.id)
              ?.set(svc.toFirestoreMap(), SetOptions.merge())
              ?.addOnFailureListener { e ->
                handleFirestoreError(e, "write", "workshops/$workshopId/services/${svc.id}")
              }
          }
        }
        updated
      } else ws
    }
  }

  // Default seed data

  private fun initialVehicles(): List<Vehicle> = listOf(
    Vehicle(
      id = "veh_1",
      make = "Hyundai",
      model = "Creta SX (O)",
      year = 2023,
      type = VehicleType.SUV,
      fuelType = FuelType.PETROL,
      regNumber = "TN 38 CC 9999",
      tyreSize = "215/60 R17",
      odometerKm = 24500,
      lastServiceDate = "15 Jun 2026",
      insuranceExpiryDate = "20 Nov 2026",
      pollutionExpiryDate = "10 Oct 2026",
      isDefault = true
    ),
    Vehicle(
      id = "veh_2",
      make = "Tata",
      model = "Nexon EV Max",
      year = 2024,
      type = VehicleType.SUV,
      fuelType = FuelType.EV,
      regNumber = "TN 37 EV 1008",
      tyreSize = "215/60 R16",
      odometerKm = 11200,
      lastServiceDate = "10 Jul 2026",
      insuranceExpiryDate = "14 Mar 2027",
      pollutionExpiryDate = "N/A (EV)",
      isDefault = false
    )
  )

  private fun initialCategories(): List<ServiceCategory> = listOf(
    ServiceCategory("cat_align", "Wheel Alignment", "alignment", "3D Camera Alignment & Balancing", 350, true),
    ServiceCategory("cat_tyre", "Tyre & Nitrogen", "tyre", "Tyre Replacement, Puncture & Air", 150, true),
    ServiceCategory("cat_wash", "Water & Foam Wash", "wash", "Body Wash, Interior Vacuum & Polish", 399, true),
    ServiceCategory("cat_detail", "Ceramic & Detailing", "detailing", "Paint Protection Film, Teflon & Glass", 1499, true),
    ServiceCategory("cat_service", "Periodic Service", "service", "Engine Oil, Filters & 40-Point Check", 1899, true),
    ServiceCategory("cat_battery", "Battery & Electrics", "battery", "Battery Health, Jumpstart & Sales", 450, false),
    ServiceCategory("cat_ac", "AC Repair & Gas", "ac", "Cooling Coil, Compressor & Gas Refill", 699, false),
    ServiceCategory("cat_dent", "Denting & Painting", "paint", "Tinkering, Scratch Removal & Touchup", 1200, false),
    ServiceCategory("cat_parts", "Parts & Spares", "parts", "Genuine OEM Filters, Belts & Plugs", 299, false)
  )

  private fun initialWorkshops(): List<Workshop> = listOf(
    Workshop(
      id = "ws_1",
      name = "Sri Nandhi Automotive Hub",
      ownerName = "S. Raja & Team",
      phone = "77080 44044",
      email = "contact@nandhiapp.co.in",
      address = "42, Avinashi Road, Near Fun Republic Mall, Peelamedu",
      locality = "Peelamedu",
      city = "Coimbatore",
      state = "Tamil Nadu",
      pincode = "641004",
      latitude = 11.0267,
      longitude = 77.0028,
      distanceKm = 1.4,
      rating = 4.9,
      reviewCount = 312,
      startingPrice = 349,
      isVerified = true,
      isOpen = true,
      openingHours = "08:00 AM - 09:00 PM",
      weeklyHolidays = "None (Open 7 Days)",
      about = "Official NandhiApp partner hub providing 3D computerized wheel alignment, tyre care, foam washing, and periodic maintenance.",
      amenities = listOf("AC Customer Lounge", "High-Speed Wi-Fi", "Free Pickup & Drop", "Live CCTV Bay View", "UPI / Card Accepted"),
      categories = listOf("cat_align", "cat_tyre", "cat_wash", "cat_service", "cat_detail", "cat_battery"),
      activeOfferText = "FLAT ₹150 OFF on 3D Alignment & Wheel Balancing combo",
      services = listOf(
        WorkshopService("s_1", "cat_align", "3D Computerized Wheel Alignment", "Front & Rear camber/toe precision adjustment with printout report", 35, 450, 399, approvalStatus = ApprovalStatus.APPROVED),
        WorkshopService("s_2", "cat_align", "High-Speed Wheel Balancing (4 Wheels)", "Dynamic computerized balancing with calibrated zinc weights", 40, 400, 349, approvalStatus = ApprovalStatus.APPROVED),
        WorkshopService("s_3", "cat_tyre", "Pure Nitrogen Fill (All 5 Tyres)", "High purity nitrogen for cooler running and stable tyre pressure", 15, 200, 149, approvalStatus = ApprovalStatus.APPROVED),
        WorkshopService("s_4", "cat_wash", "Super Foam Wash & Deep Interior Vacuum", "Foam bath, underbody spray, tyre dressing and interior sanitization", 60, 699, 599, approvalStatus = ApprovalStatus.APPROVED),
        WorkshopService("s_5", "cat_service", "Comprehensive 40-Point Periodic Service", "Engine oil change, oil filter, air filter cleaning, brake fluid top-up", 120, 2499, 2199, approvalStatus = ApprovalStatus.APPROVED),
        WorkshopService("s_6", "cat_battery", "Computerized Battery Health & Load Test", "CCA testing, terminal anti-corrosion grease & alternator test", 20, 300, 199, approvalStatus = ApprovalStatus.APPROVED)
      ),
      offers = listOf(
        WorkshopOffer(
          id = "off_1",
          workshopId = "ws_1",
          title = "Alignment & Balancing Combo Special",
          description = "Flat ₹150 discount when booking 3D Alignment and Wheel Balancing together.",
          applicableServiceName = "3D Computerized Wheel Alignment",
          originalPrice = 850,
          offerPrice = 699,
          discountPercent = 18,
          startDate = "01 Oct 2026",
          endDate = "31 Oct 2026",
          terms = "Applicable on cars and compact SUVs.",
          status = ApprovalStatus.APPROVED,
          isActive = true
        )
      ),
      approvalStatus = ApprovalStatus.APPROVED,
      bankingDetails = WorkshopBankingDetails(
        accountHolderName = "Sri Nandhi Automotive Hub LLP",
        bankName = "HDFC Bank Ltd",
        accountNumber = "50200084729103",
        ifscCode = "HDFC0001234",
        branchName = "Peelamedu Branch, Coimbatore",
        upiId = "srinandhi@okhdfcbank"
      ),
      unsettledEarnings = 2450,
      registrationDate = "10 Jan 2026",
      isActive = true,
      isProEnabled = true
    ),
    Workshop(
      id = "ws_2",
      name = "SpeedWheel Tyre & Alignment Centre",
      ownerName = "K. Murugan",
      phone = "98422 10123",
      email = "speedwheel@gmail.com",
      address = "120, Cross Cut Road, Gandhipuram",
      locality = "Gandhipuram",
      city = "Coimbatore",
      state = "Tamil Nadu",
      pincode = "641012",
      latitude = 11.0182,
      longitude = 76.9674,
      distanceKm = 2.8,
      rating = 4.8,
      reviewCount = 184,
      startingPrice = 299,
      isVerified = true,
      isOpen = true,
      openingHours = "08:30 AM - 08:30 PM",
      weeklyHolidays = "Sunday Afternoons",
      about = "Specialized alignment and balancing center with Bridgestone and MRF tyre distributorship.",
      amenities = listOf("AC Lounge", "Card / UPI Accepted", "Express Bay (30 min)"),
      categories = listOf("cat_align", "cat_tyre", "cat_battery"),
      activeOfferText = "Free Nitrogen Fill with any 4-wheel alignment",
      services = listOf(
        WorkshopService("s_7", "cat_align", "3D Wheel Alignment", "Precise steering centering and tyre angle calibration", 30, 400, 350, approvalStatus = ApprovalStatus.APPROVED),
        WorkshopService("s_8", "cat_tyre", "Tubeless Puncture Repair (Mushroom Patch)", "Permanent vulcanized mushroom plug repair", 20, 250, 199, approvalStatus = ApprovalStatus.APPROVED),
        WorkshopService("s_9", "cat_tyre", "Tyre Rotation & Inspection", "Even tread wear rotation pattern & tread depth analysis", 25, 200, 150, approvalStatus = ApprovalStatus.APPROVED)
      ),
      approvalStatus = ApprovalStatus.APPROVED,
      bankingDetails = WorkshopBankingDetails(
        accountHolderName = "SpeedWheel Tyre Centre",
        bankName = "State Bank of India",
        accountNumber = "319200481230",
        ifscCode = "SBIN0004567",
        branchName = "Gandhipuram Main Branch, Coimbatore",
        upiId = "speedwheel@oksbi"
      ),
      registrationDate = "18 Feb 2026",
      isActive = true
    ),
    Workshop(
      id = "ws_3",
      name = "AquaGleam Detailing Studio & Car Spa",
      ownerName = "V. Karthik",
      phone = "97900 88210",
      email = "aquagleam.cbe@gmail.com",
      address = "15, DB Road, RS Puram",
      locality = "RS Puram",
      city = "Coimbatore",
      state = "Tamil Nadu",
      pincode = "641002",
      latitude = 11.0089,
      longitude = 76.9511,
      distanceKm = 3.6,
      rating = 4.9,
      reviewCount = 240,
      startingPrice = 499,
      isVerified = true,
      isOpen = true,
      openingHours = "09:00 AM - 08:00 PM",
      weeklyHolidays = "None",
      about = "High-end automotive detailing studio specializing in graphene and 9H ceramic coatings.",
      amenities = listOf("Air Conditioned Lounge", "Café Bar", "Free Wi-Fi", "Dust-Free Studio"),
      categories = listOf("cat_wash", "cat_detail"),
      activeOfferText = "Monsoon Special: 20% OFF on 9H Ceramic Coating",
      services = listOf(
        WorkshopService("s_10", "cat_wash", "Full Exterior Snow Foam Wash", "pH neutral foam wash, microfiber dry, streak-free glass clean", 45, 599, 499, approvalStatus = ApprovalStatus.APPROVED),
        WorkshopService("s_11", "cat_detail", "Deep Interior Steam Sanitization & Detailing", "Roof upholstery, leather conditioning, AC vent steam sanitization", 90, 1799, 1499, approvalStatus = ApprovalStatus.APPROVED),
        WorkshopService("s_12", "cat_detail", "3-Stage Paint Correction & High Gloss Wax", "Swirl mark reduction, polymer sealant layer and mirror gloss finish", 150, 3200, 2699, approvalStatus = ApprovalStatus.APPROVED)
      ),
      approvalStatus = ApprovalStatus.APPROVED,
      bankingDetails = WorkshopBankingDetails(
        accountHolderName = "AquaGleam Auto Detailing",
        bankName = "ICICI Bank",
        accountNumber = "002805012398",
        ifscCode = "ICIC0000028",
        branchName = "RS Puram Branch, Coimbatore",
        upiId = "aquagleam@icici"
      ),
      registrationDate = "05 Mar 2026",
      isActive = true
    )
  )

  private fun initialApprovalRequests(): List<ApprovalRequest> = listOf(
    ApprovalRequest(
      id = "req_demo_1",
      workshopId = "ws_1",
      workshopName = "Sri Nandhi Automotive Hub",
      userId = "usr_partner_1",
      requestType = ApprovalRequestType.NEW_SERVICE,
      entityId = "s_demo_ppf",
      title = "Paint Protection Film (PPF) - Front Kit",
      description = "Self-healing TPU film covering front bumper, bonnet, and mirrors against stone chips.",
      previousValue = null,
      proposedValue = "Standard: ₹14,500, Offer: ₹12,999, Duration: 240 mins",
      status = ApprovalStatus.PENDING,
      createdAt = "Today, 10:15 AM",
      updatedAt = "Today, 10:15 AM",
      servicePayload = WorkshopService(
        id = "s_demo_ppf",
        categoryId = "cat_detail",
        name = "Paint Protection Film (PPF) - Front Kit",
        description = "Self-healing TPU film covering front bumper, bonnet, and mirrors against stone chips.",
        durationMinutes = 240,
        standardPrice = 14500,
        offerPrice = 12999,
        approvalStatus = ApprovalStatus.PENDING
      )
    ),
    ApprovalRequest(
      id = "req_demo_2",
      workshopId = "ws_2",
      workshopName = "SpeedWheel Tyre & Alignment Centre",
      userId = "usr_partner_2",
      requestType = ApprovalRequestType.SERVICE_PRICE_CHANGE,
      entityId = "s_7",
      title = "Price Change: 3D Wheel Alignment",
      description = "Updated equipment calibration costs",
      previousValue = "Standard: ₹400, Offer: ₹350",
      proposedValue = "Standard: ₹450, Offer: ₹399",
      status = ApprovalStatus.PENDING,
      createdAt = "Yesterday, 04:30 PM",
      updatedAt = "Yesterday, 04:30 PM",
      servicePayload = WorkshopService(
        id = "s_7",
        categoryId = "cat_align",
        name = "3D Wheel Alignment",
        description = "Precise steering centering and tyre angle calibration",
        durationMinutes = 30,
        standardPrice = 450,
        offerPrice = 399,
        approvalStatus = ApprovalStatus.PENDING
      )
    ),
    ApprovalRequest(
      id = "req_demo_3",
      workshopId = "ws_1",
      workshopName = "Sri Nandhi Automotive Hub",
      userId = "usr_partner_1",
      requestType = ApprovalRequestType.NEW_OFFER,
      entityId = "off_demo_monsoon",
      title = "Monsoon Anti-Rust Underbody Coating Special",
      description = "Dinitrol rubberized anti-corrosion coating with 3-year warranty.",
      previousValue = null,
      proposedValue = "25% OFF • Offer Price: ₹1,875 (Regular ₹2,500)",
      status = ApprovalStatus.PENDING,
      createdAt = "02 Oct, 11:00 AM",
      updatedAt = "02 Oct, 11:00 AM",
      offerPayload = WorkshopOffer(
        id = "off_demo_monsoon",
        workshopId = "ws_1",
        title = "Monsoon Anti-Rust Underbody Coating Special",
        description = "Dinitrol rubberized anti-corrosion coating with 3-year warranty.",
        applicableServiceName = "Underbody Anti-Rust Coating",
        originalPrice = 2500,
        offerPrice = 1875,
        discountPercent = 25,
        startDate = "01 Oct 2026",
        endDate = "15 Nov 2026",
        terms = "Valid for hatchbacks and sedans.",
        status = ApprovalStatus.PENDING
      )
    )
  )

  private fun initialNotifications(): List<AppNotification> = listOf(
    AppNotification(
      id = "n_1",
      recipientRole = UserRole.ADMIN,
      title = "New Service Approval Request",
      message = "Sri Nandhi Automotive Hub submitted 'Paint Protection Film (PPF)' for review.",
      type = "APPROVAL",
      timestamp = "Today, 10:15 AM"
    ),
    AppNotification(
      id = "n_2",
      recipientRole = UserRole.WORKSHOP_PARTNER,
      workshopId = "ws_1",
      title = "Booking Confirmed",
      message = "Appointment #NAN-54120 scheduled for Creta SX (O) today at 11:30 AM.",
      type = "BOOKING",
      timestamp = "Today, 09:20 AM"
    ),
    AppNotification(
      id = "n_3",
      recipientRole = UserRole.CUSTOMER,
      title = "Service in Progress",
      message = "Sri Nandhi Automotive Hub has begun 3D Wheel Alignment on your Creta SX (O).",
      type = "BOOKING",
      timestamp = "Today, 11:10 AM"
    )
  )

  private fun initialBookings(): List<Booking> = listOf(
    Booking(
      id = "book_active_1",
      bookingNumber = "NAN-54120",
      customerName = "Raja Prasanna",
      customerPhone = "+919876543210",
      customerId = "usr_cust_test_1",
      workshopId = "ws_1",
      workshopName = "Sri Nandhi Automotive Hub",
      workshopPhone = "77080 44044",
      workshopLocality = "Peelamedu",
      vehicle = Vehicle(
        id = "veh_1",
        make = "Hyundai",
        model = "Creta SX (O)",
        year = 2023,
        type = VehicleType.SUV,
        fuelType = FuelType.PETROL,
        regNumber = "TN 38 CC 9999",
        tyreSize = "215/60 R17",
        odometerKm = 24500,
        isDefault = true
      ),
      services = listOf(
        WorkshopService("s_1", "cat_align", "3D Computerized Wheel Alignment", "Front & Rear camber/toe precision adjustment with printout report", 35, 450, 399),
        WorkshopService("s_2", "cat_align", "High-Speed Wheel Balancing (4 Wheels)", "Dynamic computerized balancing with calibrated zinc weights", 40, 400, 349)
      ),
      scheduledDate = "Today",
      scheduledTimeSlot = "11:30 AM - 12:30 PM",
      isPickupRequired = true,
      pickupAddress = "Plot 12, Lakshmi Mills Layout, Coimbatore",
      customerNotes = "Slight steering vibration at 80 km/h on highway. Please check tyre balance weights.",
      subtotal = 748,
      discountAmount = 100,
      totalAmount = 648,
      paymentMethod = "UPI (Google Pay)",
      isPaid = true,
      status = BookingStatus.SERVICE_STARTED,
      timeline = listOf(
        BookingTimelineItem(BookingStatus.REQUESTED, "Booking Requested", "Today, 09:15 AM", "Received via NandhiApp", true),
        BookingTimelineItem(BookingStatus.ACCEPTED, "Workshop Accepted", "Today, 09:22 AM", "Bay 3 assigned to technician Arumugam", true),
        BookingTimelineItem(BookingStatus.VEHICLE_RECEIVED, "Vehicle Received", "Today, 10:45 AM", "Chassis & tyre condition check logged", true),
        BookingTimelineItem(BookingStatus.SERVICE_STARTED, "Service in Progress", "Today, 11:10 AM", "3D laser sensor mounted on 4 wheels", true),
        BookingTimelineItem(BookingStatus.SERVICE_COMPLETED, "Service Completed", "Pending", "Pending post-service wheel torque verification", false),
        BookingTimelineItem(BookingStatus.READY_FOR_PICKUP, "Ready for Handover", "Pending", "Vehicle washed & sanitised for customer", false)
      ),
      createdAt = "Today, 09:15 AM"
    )
  )

  private fun initialReminders(): List<MaintenanceReminder> = listOf(
    MaintenanceReminder(
      id = "rem_1",
      vehicleId = "veh_1",
      vehicleName = "Hyundai Creta SX (O)",
      type = ReminderType.WHEEL_ALIGNMENT,
      title = "Wheel Alignment & Balancing",
      dueInfo = "Due in 15 days or 500 km (Recommended every 5,000 km)",
      isUrgent = true
    ),
    MaintenanceReminder(
      id = "rem_2",
      vehicleId = "veh_1",
      vehicleName = "Hyundai Creta SX (O)",
      type = ReminderType.POLLUTION_CERTIFICATE,
      title = "PUC Pollution Certificate Renewal",
      dueInfo = "Expires in 7 days (10 Oct 2026)",
      isUrgent = true
    )
  )

  private fun initialReviews(): List<Review> = listOf(
    Review(
      id = "rev_1",
      bookingId = "book_active_1",
      workshopId = "ws_1",
      customerName = "Raja Prasanna",
      date = "15 Sep 2026",
      ratingQuality = 5,
      ratingCleanliness = 5,
      ratingBehaviour = 5,
      ratingPrice = 5,
      overallRating = 5.0,
      comment = "Sri Nandhi Automotive Hub has state-of-the-art 3D wheel alignment equipment. My Creta's steering pulling issue was diagnosed and solved in 30 minutes! Highly recommended."
    )
  )

  private fun initialCoupons(): List<OfferCoupon> = listOf(
    OfferCoupon(
      id = "c_1",
      code = "NANDHI100",
      title = "Welcome Discount",
      description = "Get flat ₹100 OFF on any service above ₹500",
      discountPercent = 15,
      maxDiscount = 100,
      minSpend = 500,
      expiryDate = "Valid till 31 Oct"
    ),
    OfferCoupon(
      id = "c_2",
      code = "ALIGN50",
      title = "Wheel Alignment Special",
      description = "₹50 extra off on 3D computerized alignment",
      discountPercent = 12,
      maxDiscount = 50,
      minSpend = 350,
      expiryDate = "Valid this week"
    )
  )

  private fun initialScratchCards(): List<ScratchCard> = listOf(
    ScratchCard("sc_1", "Weekend Care Reward", "Flat ₹75 Off Next Foam Wash", 75, false),
    ScratchCard("sc_2", "First Booking Surprise", "₹150 Nandhi Wallet Cashback", 150, true)
  )

  // Workshop CRM, ERP, and HRMS actions

  // CRM actions

  fun addWorkshopCustomer(customer: WorkshopCustomer) {
    val resolved = customer.copy(workshopId = resolveActiveWorkshopId(customer.workshopId))
    _workshopCustomers.value = listOf(resolved) + _workshopCustomers.value
    persistDoc("workshopCustomers", resolved.id, resolved.toFirestoreMap())
  }

  fun updateWorkshopCustomer(customer: WorkshopCustomer) {
    val previous = _workshopCustomers.value.find { it.id == customer.id }
    val oldPhone = previous?.phone?.trim().orEmpty()
    val oldName = previous?.name?.trim().orEmpty()

    _workshopCustomers.value = _workshopCustomers.value.map {
      if (it.id == customer.id) customer else it
    }
    persistDoc("workshopCustomers", customer.id, customer.toFirestoreMap())

    // Cascade customer updates across all CRM, ERP Job Cards, and Bookings tabs
    _serviceReminderLeads.value = _serviceReminderLeads.value.map { lead ->
      val matches = lead.workshopId == customer.workshopId && (
        lead.customerId == customer.id ||
          (oldPhone.isNotBlank() && lead.customerPhone.trim() == oldPhone)
      )
      if (matches) {
        val updated = lead.copy(customerName = customer.name, customerPhone = customer.phone)
        persistDoc("serviceReminderLeads", updated.id, updated.toFirestoreMap())
        updated
      } else lead
    }

    _customerInquiries.value = _customerInquiries.value.map { inq ->
      val matches = inq.workshopId == customer.workshopId && (
        (oldPhone.isNotBlank() && inq.customerPhone.trim() == oldPhone) ||
          (oldName.isNotBlank() && inq.customerName.equals(oldName, ignoreCase = true) && inq.customerPhone.trim() == customer.phone.trim())
      )
      if (matches) {
        val updated = inq.copy(customerName = customer.name, customerPhone = customer.phone)
        persistDoc("customerInquiries", updated.id, updated.toFirestoreMap())
        updated
      } else inq
    }

    _jobCards.value = _jobCards.value.map { jc ->
      val matches = jc.workshopId == customer.workshopId && (
        jc.customerId == customer.id ||
          (oldPhone.isNotBlank() && jc.customerPhone.trim() == oldPhone)
      )
      if (matches) {
        val updated = jc.copy(customerName = customer.name, customerPhone = customer.phone)
        persistDoc("jobCards", updated.id, updated.toFirestoreMap())
        updated
      } else jc
    }

    _bookings.value = _bookings.value.map { b ->
      val matches = b.workshopId == customer.workshopId && (
        b.customerId == customer.id ||
          (oldPhone.isNotBlank() && b.customerPhone.trim() == oldPhone)
      )
      if (matches) {
        val updated = b.copy(customerName = customer.name, customerPhone = customer.phone)
        persistDoc("bookings", updated.id, updated.toFirestoreMap())
        updated
      } else b
    }

    _customerFeedbacks.value = _customerFeedbacks.value.map { fb ->
      val matches = fb.workshopId == customer.workshopId && (
        fb.customerId == customer.id ||
          (oldName.isNotBlank() && fb.customerName.equals(oldName, ignoreCase = true))
      )
      if (matches) {
        val updated = fb.copy(customerName = customer.name)
        persistDoc("customerFeedbacks", updated.id, updated.toFirestoreMap())
        updated
      } else fb
    }
  }

  fun addServiceReminderLead(lead: ServiceReminderLead) {
    val resolved = lead.copy(workshopId = resolveActiveWorkshopId(lead.workshopId))
    _serviceReminderLeads.value = listOf(resolved) + _serviceReminderLeads.value
    addNotification(
      AppNotification(
        id = "notif_rem_${resolved.id}",
        recipientUserId = resolved.customerId.ifBlank { null },
        recipientRole = UserRole.CUSTOMER,
        workshopId = resolved.workshopId,
        title = "Vehicle Maintenance Alert: ${resolved.serviceType}",
        message = "Your vehicle ${resolved.vehicleName} is due for ${resolved.serviceType} on ${resolved.dueDate}.",
        timestamp = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date())
      )
    )
    persistDoc("serviceReminderLeads", resolved.id, resolved.toFirestoreMap())
  }

  fun updateReminderLeadStatus(leadId: String, newStatus: ReminderLeadStatus, notes: String? = null) {
    val timestamp = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date())
    _serviceReminderLeads.value = _serviceReminderLeads.value.map {
      if (it.id == leadId) {
        val updated = it.copy(
          status = newStatus,
          lastContactedAt = timestamp,
          followUpNotes = notes ?: it.followUpNotes
        )
        persistDoc("serviceReminderLeads", updated.id, updated.toFirestoreMap())
        updated
      } else it
    }
  }

  fun updateServiceReminderLead(lead: ServiceReminderLead) {
    _serviceReminderLeads.value = _serviceReminderLeads.value.map { if (it.id == lead.id) lead else it }
    persistDoc("serviceReminderLeads", lead.id, lead.toFirestoreMap())
  }

  fun deleteServiceReminderLead(leadId: String) {
    _serviceReminderLeads.value = _serviceReminderLeads.value.filterNot { it.id == leadId }
    deleteDoc("serviceReminderLeads", leadId)
  }

  fun deleteWorkshopCustomer(customerId: String) {
    _workshopCustomers.value = _workshopCustomers.value.filterNot { it.id == customerId }
    deleteDoc("workshopCustomers", customerId)
  }

  fun addCustomerInquiry(inquiry: CustomerInquiryLead) {
    val resolved = inquiry.copy(workshopId = resolveActiveWorkshopId(inquiry.workshopId))
    _customerInquiries.value = listOf(resolved) + _customerInquiries.value
    persistDoc("customerInquiries", resolved.id, resolved.toFirestoreMap())
  }

  fun updateCustomerInquiry(inquiry: CustomerInquiryLead) {
    _customerInquiries.value = _customerInquiries.value.map { if (it.id == inquiry.id) inquiry else it }
    persistDoc("customerInquiries", inquiry.id, inquiry.toFirestoreMap())
  }

  fun deleteCustomerInquiry(inquiryId: String) {
    _customerInquiries.value = _customerInquiries.value.filterNot { it.id == inquiryId }
    deleteDoc("customerInquiries", inquiryId)
  }

  fun updateInquiryStage(inquiryId: String, newStage: LeadStage, notes: String? = null) {
    _customerInquiries.value = _customerInquiries.value.map {
      if (it.id == inquiryId) {
        val updated = it.copy(stage = newStage, notes = notes ?: it.notes)
        persistDoc("customerInquiries", updated.id, updated.toFirestoreMap())
        updated
      } else it
    }
  }

  fun addCustomerFeedback(feedback: CustomerFeedbackRecord) {
    val currentUid = firebaseAuth?.currentUser?.uid ?: _authSession.value.currentUser?.id ?: ""
    val resolvedWs = resolveActiveWorkshopId(feedback.workshopId)
    val stamped = feedback.copy(
      customerId = feedback.customerId.ifBlank { currentUid },
      workshopId = resolvedWs
    )
    _customerFeedbacks.value = listOf(stamped) + _customerFeedbacks.value
    persistDoc("customerFeedbacks", stamped.id, stamped.toFirestoreMap())
  }

  fun replyToCustomerFeedback(feedbackId: String, replyText: String) {
    _customerFeedbacks.value = _customerFeedbacks.value.map { fb ->
      if (fb.id == feedbackId) {
        val updated = fb.copy(ownerReply = replyText.trim(), status = "Responded")
        persistDoc("customerFeedbacks", updated.id, updated.toFirestoreMap())
        updated
      } else fb
    }
  }

  fun mergeCustomers(sourceCustomerId: String, targetCustomerId: String, who: String = "Owner") {
    val now = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date())
    val sourceWsId = _workshopCustomers.value.find { it.id == sourceCustomerId }?.workshopId
      ?: _partnerWorkshopId.value.ifBlank { "ws_1" }
    val currentUid = firebaseAuth?.currentUser?.uid ?: _authSession.value.currentUser?.id ?: ""
    val isAdmin = _authSession.value.currentUser?.role == UserRole.ADMIN

    // 1. Mark source customer as merged & persist
    _workshopCustomers.value = _workshopCustomers.value.map { cust ->
      if (cust.id == sourceCustomerId) {
        val updated = cust.copy(mergedInto = targetCustomerId)
        persistDoc("workshopCustomers", updated.id, updated.toFirestoreMap())
        updated
      } else cust
    }
    // 2. Re-link vehicles (only persist to Firestore if Admin or actual owner)
    _vehicles.value = _vehicles.value.map { v ->
      if (v.customerId == sourceCustomerId) {
        val updated = v.copy(customerId = targetCustomerId)
        if (isAdmin || updated.userId == currentUid) {
          persistDoc("vehicles", updated.id, updated.toFirestoreMap(updated.userId.ifBlank { currentUid }))
        }
        updated
      } else v
    }
    // 3. Re-link job cards & persist
    _jobCards.value = _jobCards.value.map { jc ->
      if (jc.customerId == sourceCustomerId) {
        val updated = jc.copy(customerId = targetCustomerId)
        persistDoc("jobCards", updated.id, updated.toFirestoreMap())
        updated
      } else jc
    }
    // 4. Re-link bookings & persist
    _bookings.value = _bookings.value.map { b ->
      if (b.customerId == sourceCustomerId) {
        val updated = b.copy(customerId = targetCustomerId)
        persistDoc("bookings", updated.id, updated.toFirestoreMap())
        updated
      } else b
    }
    // 5. Re-link inquiries & persist
    _customerInquiries.value = _customerInquiries.value.map { inq ->
      if (inq.customerPhone == sourceCustomerId || inq.id == sourceCustomerId) {
        val updated = inq.copy(notes = "${inq.notes} [Merged to $targetCustomerId]")
        persistDoc("customerInquiries", updated.id, updated.toFirestoreMap())
        updated
      } else inq
    }
    // 6. Audit Event (immutable)
    recordAuditEvent(
      AuditEvent(
        who = who,
        action = "CUSTOMER_MERGE",
        entityType = "WorkshopCustomer",
        entityId = sourceCustomerId,
        reason = "Merged into $targetCustomerId",
        at = now,
        previousState = sourceCustomerId,
        newState = targetCustomerId,
        workshopId = sourceWsId
      )
    )
  }

  suspend fun convertInquiryToBookingOrJobCard(
    inquiryId: String,
    workshopId: String,
    createJobCard: Boolean = true
  ): JobCard? {
    val inq = _customerInquiries.value.find { it.id == inquiryId } ?: return null
    val now = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date())

    val ws = _workshops.value.find { it.id == workshopId }
    val existingCustomer = _workshopCustomers.value.find { it.phone == inq.customerPhone.trim() }
    val customer = existingCustomer ?: run {
      val newCust = WorkshopCustomer(
        id = "wc_${System.currentTimeMillis()}",
        workshopId = workshopId,
        name = inq.customerName,
        phone = inq.customerPhone,
        email = "${inq.customerPhone}@customer.nandhi.in",
        address = "${ws?.city?.ifBlank { "Coimbatore" } ?: "Coimbatore"}, ${ws?.state?.ifBlank { "Tamil Nadu" } ?: "Tamil Nadu"}",
        vehicles = listOf(inq.vehicleDescription),
        totalVisits = 1,
        totalSpend = 0,
        loyaltyTier = LoyaltyTier.SILVER,
        lastVisitDate = now,
        nextDueService = "In 3 Months",
        leadSource = inq.leadSource
      )
      addWorkshopCustomer(newCust)
      newCust
    }

    // 2. Find or create vehicle
    val normReg = inq.vehicleDescription.filter { it.isLetterOrDigit() }.uppercase()
    val existingVehicle = _vehicles.value.find { it.registrationNumber == normReg || it.customerId == customer.id }
    val vehicleId = existingVehicle?.id ?: "veh_${System.currentTimeMillis()}"

    // 3. Update inquiry stage to CONVERTED
    updateInquiryStage(inquiryId, LeadStage.CONVERTED, "Converted to ${if (createJobCard) "Job Card" else "Booking"}")

    // 4. Create Job Card if requested
    if (createJobCard) {
      val jcNumber = generateJobCardNumber(workshopId)
      val openBay = _workshopBays.value.firstOrNull { it.workshopId == workshopId && !it.isEffectivelyOccupied(_jobCards.value) }
        ?: _workshopBays.value.firstOrNull { it.workshopId == workshopId }
      val activeTech = _workshopEmployees.value.firstOrNull {
        it.workshopId == workshopId && it.isActive && it.role == EmployeeRole.TECHNICIAN && it.status != EmployeeWorkStatus.ON_LEAVE
      } ?: _workshopEmployees.value.firstOrNull { it.workshopId == workshopId && it.isActive }
      val newJobCard = JobCard(
        id = "jc_${System.currentTimeMillis()}",
        jobCardNumber = jcNumber,
        workshopId = workshopId,
        customerName = customer.name,
        customerPhone = customer.phone,
        vehicleRegNumber = if (existingVehicle != null) existingVehicle.regNumber else inq.vehicleDescription,
        vehicleMakeModel = inq.vehicleDescription,
        odometerKm = existingVehicle?.odometerKm ?: 25000,
        fuelLevel = "1/2",
        assignedBay = openBay?.name ?: "Bay 1",
        bayId = openBay?.id ?: "",
        assignedTechnician = activeTech?.name ?: "Santhosh Raj",
        technicianId = activeTech?.id ?: "",
        stage = JobCardStage.CHECK_IN,
        customerComplaints = inq.serviceRequested,
        estimatedDeliveryTime = "Today, 6:00 PM",
        createdAt = now,
        totalEstimatedCost = inq.estimatedQuote,
        customerId = customer.id,
        vehicleId = vehicleId,
        source = JobCardSource.WALK_IN
      )
      createJobCard(newJobCard)
      return newJobCard
    }
    return null
  }

  fun autoGenerateServiceReminders(workshopId: String) {
    val now = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date())
    val existingReminders = _serviceReminderLeads.value

    _vehicles.value.forEach { v ->
      val customer = _workshopCustomers.value.find { it.id == v.customerId }
      val custName = customer?.name ?: "Valued Customer"
      val custPhone = customer?.phone ?: ""
      val vName = "${v.make} ${v.model} (${v.regNumber})"

      // Rule 1: Next Service Date
      if (v.nextServiceDate.isNotBlank() && v.nextServiceDate != "Not scheduled") {
        val alreadyExists = existingReminders.any {
          it.vehicleId == v.id && it.serviceType == "Periodic General Service" && it.dueDate == v.nextServiceDate
        }
        if (!alreadyExists) {
          addServiceReminderLead(
            ServiceReminderLead(
              id = "rem_${System.currentTimeMillis()}_${v.id.takeLast(4)}",
              workshopId = workshopId,
              customerName = custName,
              customerPhone = custPhone,
              vehicleName = vName,
              serviceType = "Periodic General Service",
              dueDate = v.nextServiceDate,
              status = ReminderLeadStatus.DUE,
              customerId = v.customerId,
              vehicleId = v.id
            )
          )
        }
      }

      // Rule 2: Next Service KM vs Current Odometer
      if (v.nextServiceKm > 0 && v.odometerKm >= (v.nextServiceKm - 500)) {
        val alreadyExists = existingReminders.any {
          it.vehicleId == v.id && it.serviceType.contains("Mileage Due")
        }
        if (!alreadyExists) {
          addServiceReminderLead(
            ServiceReminderLead(
              id = "rem_km_${System.currentTimeMillis()}_${v.id.takeLast(4)}",
              workshopId = workshopId,
              customerName = custName,
              customerPhone = custPhone,
              vehicleName = vName,
              serviceType = "Engine Oil & Filter (Mileage Due: ${v.nextServiceKm} KM)",
              dueDate = now,
              status = ReminderLeadStatus.DUE,
              customerId = v.customerId,
              vehicleId = v.id
            )
          )
        }
      }

      // Rule 3: Insurance Expiry
      if (v.insuranceExpiryDate.isNotBlank() && v.insuranceExpiryDate != "N/A") {
        val alreadyExists = existingReminders.any {
          it.vehicleId == v.id && it.serviceType == "Comprehensive Insurance Renewal"
        }
        if (!alreadyExists) {
          addServiceReminderLead(
            ServiceReminderLead(
              id = "rem_ins_${System.currentTimeMillis()}_${v.id.takeLast(4)}",
              workshopId = workshopId,
              customerName = custName,
              customerPhone = custPhone,
              vehicleName = vName,
              serviceType = "Comprehensive Insurance Renewal",
              dueDate = v.insuranceExpiryDate,
              status = ReminderLeadStatus.DUE,
              customerId = v.customerId,
              vehicleId = v.id
            )
          )
        }
      }
    }

    // Rule 4: Unpaid Invoices
    _bookings.value.filter { it.workshopId == workshopId && it.invoice != null && !it.invoice.isPaid }.forEach { b ->
      val inv = b.invoice ?: return@forEach
      val alreadyExists = existingReminders.any {
        it.serviceType.contains(inv.invoiceNumber)
      }
      if (!alreadyExists) {
        addServiceReminderLead(
          ServiceReminderLead(
            id = "rem_inv_${System.currentTimeMillis()}_${b.id.takeLast(4)}",
            workshopId = workshopId,
            customerName = b.customerName,
            customerPhone = b.customerPhone,
            vehicleName = "${b.vehicle.make} ${b.vehicle.model}",
            serviceType = "Pending Payment for Invoice #${inv.invoiceNumber} (₹${inv.grandTotal})",
            dueDate = now,
            status = ReminderLeadStatus.DUE,
            customerId = b.customerId,
            vehicleId = b.vehicle.id
          )
        )
      }
    }

    // Rule 5: Pending Estimate Older than 2 Days
    _estimates.value.filter { it.status == EstimateStatus.SENT || it.status == EstimateStatus.DRAFT }.forEach { est ->
      val jc = _jobCards.value.find { it.id == est.jobCardId }
      val custName = jc?.customerName ?: "Customer"
      val custPhone = jc?.customerPhone ?: ""
      val vehName = jc?.vehicleMakeModel ?: "Vehicle"
      val alreadyExists = existingReminders.any {
        it.serviceType.contains("Pending Estimate") && it.serviceType.contains(est.id.takeLast(6))
      }
      if (!alreadyExists) {
        addServiceReminderLead(
          ServiceReminderLead(
            id = "rem_est_${System.currentTimeMillis()}_${est.id.takeLast(4)}",
            workshopId = workshopId,
            customerName = custName,
            customerPhone = custPhone,
            vehicleName = vehName,
            serviceType = "Pending Estimate #${est.id.takeLast(6)} Approval (₹${est.calculatedTotal})",
            dueDate = now,
            status = ReminderLeadStatus.DUE,
            customerId = jc?.customerId ?: "",
            vehicleId = jc?.vehicleId ?: ""
          )
        )
      }
    }
  }

  // ERP actions

  fun addInventoryItem(item: SparePartInventoryItem, who: String = "Inventory Manager") {
    val resolved = item.copy(workshopId = resolveActiveWorkshopId(item.workshopId))
    _inventoryItems.value = listOf(resolved) + _inventoryItems.value
    if (resolved.stockQuantity > 0) {
      val now = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date())
      val openMv = StockMovement(
        id = "sm_open_${System.currentTimeMillis()}",
        partId = resolved.id,
        type = StockMovementType.OPENING,
        qty = resolved.stockQuantity,
        reason = "Initial opening stock upon item creation",
        doneBy = who,
        at = now,
        previousQty = 0,
        newQty = resolved.stockQuantity,
        referenceNumber = "OPENING",
        workshopId = resolved.workshopId
      )
      _stockMovements.value = listOf(openMv) + _stockMovements.value
      persistDoc("stockMovements", openMv.id, openMv.toFirestoreMap(), merge = false)
    }
    persistDoc("inventoryItems", resolved.id, resolved.toFirestoreMap())
  }

  fun updateInventoryItem(item: SparePartInventoryItem) {
    _inventoryItems.value = _inventoryItems.value.map {
      if (it.id == item.id) item else it
    }
    persistDoc("inventoryItems", item.id, item.toFirestoreMap())
  }

  fun deleteInventoryItem(itemId: String) {
    _inventoryItems.value = _inventoryItems.value.filter { it.id != itemId }
    deleteDoc("inventoryItems", itemId)
  }

  fun adjustInventoryStock(partId: String, quantityChange: Int, who: String = "Inventory Manager", reason: String = "") {
    val today = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date())
    val now = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date())
    _inventoryItems.value = _inventoryItems.value.map { it ->
      if (it.id == partId) {
        val previousQty = it.stockQuantity
        val newQty = (previousQty + quantityChange).coerceAtLeast(0)
        val updated = it.copy(
          stockQuantity = newQty,
          lastRestockedDate = if (quantityChange > 0) today else it.lastRestockedDate
        )

        // Low stock crossing notification (once per crossing, no repeats)
        if (newQty <= updated.reorderLevel) {
          if (!it.isLowStock || !_notifiedLowStockPartIds.contains(partId)) {
            _notifiedLowStockPartIds.add(partId)
            recordAuditEvent(
              AuditEvent(
                who = "System Inventory Monitor",
                action = "LOW_STOCK_ALERT",
                entityType = "SparePartInventoryItem",
                entityId = partId,
                reason = "LOW STOCK ALERT: ${updated.name} (SKU: ${updated.sku}) reached $newQty ${updated.unit} (reorder level: ${updated.reorderLevel}). Supplier: ${updated.supplierName}",
                at = now,
                workshopId = updated.workshopId
              )
            )
          }
        } else {
          // Recovered above reorder level -> clear flag so future dip triggers alert again
          _notifiedLowStockPartIds.remove(partId)
        }

        persistDoc("inventoryItems", updated.id, updated.toFirestoreMap())
        updated
      } else it
    }
  }

  private fun syncEmployeeBayStatus(
    workshopId: String,
    technicianName: String?,
    bayName: String?,
    occupied: Boolean
  ) {
    if (technicianName.isNullOrBlank() || technicianName.equals("Unassigned", ignoreCase = true)) return
    _workshopEmployees.value = _workshopEmployees.value.map { emp ->
      val matches = emp.workshopId == workshopId && (
        emp.name.equals(technicianName.trim(), ignoreCase = true) ||
          technicianName.contains(emp.name, ignoreCase = true)
      )
      if (!matches) {
        emp
      } else if (occupied) {
        val updated = emp.copy(
          status = EmployeeWorkStatus.IN_BAY,
          currentBay = bayName?.takeIf { it.isNotBlank() } ?: emp.currentBay
        )
        persistDoc("workshopEmployees", updated.id, updated.toFirestoreMap())
        updated
      } else {
        val stillInAnotherBay = _workshopBays.value.any { b ->
          b.workshopId == workshopId &&
            b.isOccupied &&
            (bayName == null || !b.name.equals(bayName, ignoreCase = true)) &&
            b.assignedTechnicianName?.contains(emp.name, ignoreCase = true) == true
        }
        if (stillInAnotherBay) {
          emp
        } else {
          val nextStatus = if (emp.status == EmployeeWorkStatus.ON_LEAVE || emp.status == EmployeeWorkStatus.OFF_DUTY) {
            emp.status
          } else {
            EmployeeWorkStatus.ON_DUTY
          }
          val updated = emp.copy(status = nextStatus, currentBay = null)
          persistDoc("workshopEmployees", updated.id, updated.toFirestoreMap())
          updated
        }
      }
    }
  }

  private fun releaseBayAndTechForJobCard(jc: JobCard) {
    _workshopBays.value = _workshopBays.value.map { bay ->
      if (bay.matchesJobCard(jc)) {
        val freedBay = bay.copy(
          isOccupied = false,
          currentJobCardNumber = null,
          currentVehicleReg = null,
          statusNote = "Ready for allocation"
        )
        persistDoc("workshopBays", freedBay.id, freedBay.toFirestoreMap())
        freedBay
      } else bay
    }
    syncEmployeeBayStatus(jc.workshopId, jc.assignedTechnician, jc.assignedBay, false)
  }

  fun createJobCard(jobCard: JobCard) {
    val resolvedCard = jobCard.copy(workshopId = resolveActiveWorkshopId(jobCard.workshopId))
    @Suppress("NAME_SHADOWING")
    val jobCard = resolvedCard
    _jobCards.value = listOf(jobCard) + _jobCards.value
    val now = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date())
    // Save OdometerReading
    if (jobCard.odometerKm > 0 && jobCard.vehicleId.isNotBlank()) {
      recordOdometerReading(
        OdometerReading(
          id = "odo_${System.currentTimeMillis()}",
          vehicleId = jobCard.vehicleId,
          km = jobCard.odometerKm,
          recordedAt = now,
          jobCardId = jobCard.id,
          customerId = jobCard.customerId,
          workshopId = jobCard.workshopId
        )
      )
    }
    // Audit Event
    recordAuditEvent(
      AuditEvent(
        who = jobCard.serviceAdvisorName,
        action = "JOB_CARD_CREATED",
        entityType = "JobCard",
        entityId = jobCard.jobCardNumber,
        reason = "Created for ${jobCard.customerName} (${jobCard.vehicleRegNumber})",
        at = now,
        workshopId = jobCard.workshopId
      )
    )
    persistDoc("jobCards", jobCard.id, jobCard.toFirestoreMap())
    // If assigned to a bay and active on floor, update and persist that bay + technician status
    if (jobCard.stage.isActiveFloorStage() &&
      jobCard.assignedBay.isNotBlank() &&
      !jobCard.assignedBay.equals("Unassigned", ignoreCase = true)
    ) {
      var matchedBayName = jobCard.assignedBay
      _workshopBays.value = _workshopBays.value.map { bay ->
        if (bay.matchesJobCard(jobCard)) {
          matchedBayName = bay.name
          val updatedBay = bay.copy(
            isOccupied = true,
            currentJobCardNumber = jobCard.jobCardNumber,
            currentVehicleReg = jobCard.vehicleRegNumber,
            assignedTechnicianName = jobCard.assignedTechnician.ifBlank { bay.assignedTechnicianName },
            statusNote = "Job in progress: ${jobCard.stage.displayName}"
          )
          persistDoc("workshopBays", updatedBay.id, updatedBay.toFirestoreMap())
          updatedBay
        } else bay
      }
      syncEmployeeBayStatus(jobCard.workshopId, jobCard.assignedTechnician, matchedBayName, true)
    }
    if (!jobCard.bookingId.isNullOrBlank()) {
      _bookings.value = _bookings.value.map { b ->
        if (b.id == jobCard.bookingId) {
          val updatedBooking = b.copy(
            jobCardId = jobCard.id,
            technicianName = jobCard.assignedTechnician.ifBlank { b.technicianName }
          )
          persistDoc("bookings", updatedBooking.id, updatedBooking.toFirestoreMap())
          updatedBooking
        } else b
      }
    }
  }

  fun updateJobCard(updated: JobCard) {
    val previous = _jobCards.value.find { it.id == updated.id }
    _jobCards.value = _jobCards.value.map { if (it.id == updated.id) updated else it }
    persistDoc("jobCards", updated.id, updated.toFirestoreMap())

    // Sync Bay allocation when bay, technician, or stage changes
    val isActive = updated.stage.isActiveFloorStage()
    val hasBay = updated.assignedBay.isNotBlank() && !updated.assignedBay.equals("Unassigned", ignoreCase = true)
    var targetBayName: String? = null

    _workshopBays.value = _workshopBays.value.map { bay ->
      val wasOnThisBay = previous != null && bay.matchesJobCard(previous)
      val isNowOnThisBay = isActive && hasBay && bay.matchesJobCard(updated)
      when {
        isNowOnThisBay -> {
          targetBayName = bay.name
          val syncedBay = bay.copy(
            isOccupied = true,
            currentJobCardNumber = updated.jobCardNumber,
            currentVehicleReg = updated.vehicleRegNumber,
            assignedTechnicianName = updated.assignedTechnician.ifBlank { bay.assignedTechnicianName },
            statusNote = "Job in progress: ${updated.stage.displayName}"
          )
          persistDoc("workshopBays", syncedBay.id, syncedBay.toFirestoreMap())
          syncedBay
        }
        wasOnThisBay -> {
          val freedBay = bay.copy(
            isOccupied = false,
            currentJobCardNumber = null,
            currentVehicleReg = null,
            statusNote = "Ready for allocation"
          )
          persistDoc("workshopBays", freedBay.id, freedBay.toFirestoreMap())
          freedBay
        }
        else -> bay
      }
    }

    if (previous != null && !previous.assignedTechnician.equals(updated.assignedTechnician, ignoreCase = true)) {
      syncEmployeeBayStatus(previous.workshopId, previous.assignedTechnician, previous.assignedBay, false)
    }
    if (isActive && hasBay) {
      syncEmployeeBayStatus(updated.workshopId, updated.assignedTechnician, targetBayName ?: updated.assignedBay, true)
    } else {
      syncEmployeeBayStatus(updated.workshopId, updated.assignedTechnician, updated.assignedBay, false)
    }

    // Sync linked Booking
    if (!updated.bookingId.isNullOrBlank() || _bookings.value.any { it.jobCardId == updated.id }) {
      _bookings.value = _bookings.value.map { b ->
        if (b.id == updated.bookingId || b.jobCardId == updated.id) {
          val synced = b.copy(
            customerName = updated.customerName,
            customerPhone = updated.customerPhone,
            technicianName = updated.assignedTechnician.ifBlank { b.technicianName }
          )
          persistDoc("bookings", synced.id, synced.toFirestoreMap())
          synced
        } else b
      }
    }
  }

  fun deleteJobCard(jobCardId: String) {
    val jc = _jobCards.value.find { it.id == jobCardId }
    _jobCards.value = _jobCards.value.filter { it.id != jobCardId }
    if (jc != null) {
      releaseBayAndTechForJobCard(jc)
    }
    deleteDoc("jobCards", jobCardId)
  }

  fun updateJobCardObservations(jobCardId: String, observations: String) {
    _jobCards.value = _jobCards.value.map { jc ->
      if (jc.id == jobCardId) {
        val updated = jc.copy(technicianObservations = observations)
        persistDoc("jobCards", updated.id, updated.toFirestoreMap())
        updated
      } else jc
    }
  }

  fun submitJobCardForQualityCheck(jobCardId: String, who: String = "Technician") {
    updateJobCardStage(jobCardId, JobCardStage.QUALITY_CHECK, reason = "Submitted by technician for final quality inspection", who = who)
  }

  fun createJobCardFromBooking(booking: Booking, who: String = "Service Advisor"): JobCard {
    val existing = _jobCards.value.find {
      it.id == booking.jobCardId ||
        it.bookingId == booking.id ||
        (booking.vehicle.regNumber.isNotBlank() &&
          it.workshopId == booking.workshopId &&
          it.vehicleRegNumber.equals(booking.vehicle.regNumber, ignoreCase = true) &&
          it.stage.isActiveFloorStage())
    }
    if (existing != null) {
      if (booking.jobCardId != existing.id) {
        _bookings.value = _bookings.value.map {
          if (it.id == booking.id) {
            val linked = it.copy(jobCardId = existing.id)
            persistDoc("bookings", linked.id, linked.toFirestoreMap())
            linked
          } else it
        }
      }
      return existing
    }

    val now = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date())
    val year = SimpleDateFormat("yyyy", Locale.getDefault()).format(Date())
    val count = _jobCards.value.count { it.workshopId == booking.workshopId } + 1
    val jcNumber = "JC-$year-%04d".format(count)
    val servicesDesc = booking.services.joinToString { it.name }.ifBlank { "Vehicle General Service" }
    val newJc = JobCard(
      id = "jc_${System.currentTimeMillis()}",
      jobCardNumber = jcNumber,
      workshopId = booking.workshopId,
      customerName = booking.customerName,
      customerPhone = booking.customerPhone,
      vehicleRegNumber = booking.vehicle.regNumber,
      vehicleMakeModel = "${booking.vehicle.make} ${booking.vehicle.model}",
      odometerKm = booking.vehicle.odometerKm,
      fuelLevel = "1/2",
      assignedBay = "Bay 1",
      assignedTechnician = booking.technicianName ?: "Santhosh Raj",
      stage = JobCardStage.CHECK_IN,
      customerComplaints = servicesDesc,
      estimatedDeliveryTime = "${booking.scheduledDate}, 6:00 PM",
      createdAt = now,
      totalEstimatedCost = booking.totalAmount,
      customerId = booking.customerId,
      vehicleId = booking.vehicle.id,
      bookingId = booking.id,
      source = JobCardSource.BOOKING
    )
    createJobCard(newJc)
    // NEVER mark the booking Completed just because a job card exists.
    // Link jobCardId on booking and advance REQUESTED/ACCEPTED to SERVICE_STARTED so customer sees active live bay work
    _bookings.value = _bookings.value.map {
      if (it.id == booking.id) {
        val nextStatus = if (it.status == BookingStatus.REQUESTED || it.status == BookingStatus.ACCEPTED) {
          BookingStatus.SERVICE_STARTED
        } else it.status
        val updatedBooking = it.copy(status = nextStatus, jobCardId = newJc.id)
        persistDoc("bookings", updatedBooking.id, updatedBooking.toFirestoreMap())
        updatedBooking
      } else it
    }
    markJobCardVerifiedForBooking(booking.id)
    return newJc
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
    val booking = _bookings.value.find { it.id == bookingId } ?: return null
    val existingJc = _jobCards.value.find {
      it.id == booking.jobCardId ||
        it.bookingId == booking.id ||
        (booking.vehicle.regNumber.isNotBlank() && it.vehicleRegNumber.equals(booking.vehicle.regNumber, ignoreCase = true) && it.workshopId == booking.workshopId)
    }
    val now = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date())
    val safeAdvisor = serviceAdvisorName.trim().ifBlank { booking.serviceAdvisor ?: "Service Advisor" }
    val safeTech = technicianName.trim().ifBlank { booking.technicianName ?: "" }
    val safeOdometer = odometerKm.coerceAtLeast(1)
    val safeComplaints = customerComplaints.trim().ifBlank {
      booking.services.joinToString { it.name }.ifBlank { "General Inspection & Service" }
    }

    val savedJc = if (existingJc != null) {
      val updated = existingJc.copy(
        odometerKm = safeOdometer,
        fuelLevel = fuelLevel.ifBlank { "1/2" },
        fuelLevelGauge = fuelLevel.ifBlank { "1/2" },
        vinNumber = vinNumber.trim(),
        engineNumber = engineNumber.trim(),
        serviceAdvisorName = safeAdvisor,
        assignedTechnician = safeTech.ifBlank { existingJc.assignedTechnician },
        spareWheelPresent = spareWheelPresent,
        toolkitPresent = toolkitPresent,
        floorMatsPresent = floorMatsPresent,
        musicSystemPresent = musicSystemPresent,
        scratchesReport = scratchesReport.trim(),
        customerComplaints = safeComplaints,
        bookingId = booking.id
      )
      updateJobCard(updated)
      updated
    } else {
      val year = SimpleDateFormat("yyyy", Locale.getDefault()).format(Date())
      val count = _jobCards.value.count { it.workshopId == booking.workshopId } + 1
      val jcNumber = "JC-$year-%04d".format(count)
      val openBay = _workshopBays.value.firstOrNull {
        it.workshopId == booking.workshopId && !it.isOccupied
      }?.name ?: "Bay 1"
      val created = JobCard(
        id = "jc_${System.currentTimeMillis()}",
        jobCardNumber = jcNumber,
        workshopId = booking.workshopId,
        customerName = booking.customerName,
        customerPhone = booking.customerPhone,
        vehicleRegNumber = booking.vehicle.regNumber,
        vehicleMakeModel = "${booking.vehicle.make} ${booking.vehicle.model}",
        odometerKm = safeOdometer,
        fuelLevel = fuelLevel.ifBlank { "1/2" },
        assignedBay = openBay,
        assignedTechnician = safeTech.ifBlank { "Workshop Technician" },
        stage = JobCardStage.CHECK_IN,
        customerComplaints = safeComplaints,
        estimatedDeliveryTime = "${booking.scheduledDate}, 6:00 PM",
        createdAt = now,
        totalEstimatedCost = booking.totalAmount,
        serviceAdvisorName = safeAdvisor,
        vinNumber = vinNumber.trim(),
        engineNumber = engineNumber.trim(),
        fuelLevelGauge = fuelLevel.ifBlank { "1/2" },
        spareWheelPresent = spareWheelPresent,
        toolkitPresent = toolkitPresent,
        floorMatsPresent = floorMatsPresent,
        musicSystemPresent = musicSystemPresent,
        scratchesReport = scratchesReport.trim(),
        customerId = booking.customerId,
        vehicleId = booking.vehicle.id,
        bookingId = booking.id,
        source = JobCardSource.BOOKING
      )
      createJobCard(created)
      created
    }

    // Keep booking linked & synced (without skipping VEHICLE_RECEIVED)
    _bookings.value = _bookings.value.map { b ->
      if (b.id == booking.id) {
        val synced = b.copy(
          jobCardId = savedJc.id,
          serviceAdvisor = safeAdvisor,
          technicianName = safeTech.ifBlank { b.technicianName },
          vehicle = b.vehicle.copy(odometerKm = safeOdometer)
        )
        persistDoc("bookings", synced.id, synced.toFirestoreMap())
        synced
      } else b
    }
    markJobCardVerifiedForBooking(booking.id)
    return savedJc
  }

  fun updateJobCardStage(
    jobCardId: String,
    newStage: JobCardStage,
    reason: String = "",
    who: String = "Service Advisor"
  ) {
    val now = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date())
    val today = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date())
    var updatedJc: JobCard? = null
    _jobCards.value = _jobCards.value.map { jc ->
      if (jc.id == jobCardId) {
        val historyEntry = JobCardStageHistoryItem(
          stage = newStage,
          changedBy = who,
          changedAt = now,
          reason = reason
        )
        val prevStage = jc.stage
        val updated = jc.copy(
          stage = newStage,
          stageHistory = jc.stageHistory + historyEntry
        )
        // If delivered or closed, free up the bay, employee, and update customer stats
        if (!newStage.isActiveFloorStage()) {
          _workshopBays.value = _workshopBays.value.map { bay ->
            if (bay.matchesJobCard(jc)) {
              val freedBay = bay.copy(
                isOccupied = false,
                currentJobCardNumber = null,
                currentVehicleReg = null,
                assignedTechnicianName = null,
                statusNote = "Cleaned and available"
              )
              persistDoc("workshopBays", freedBay.id, freedBay.toFirestoreMap())
              freedBay
            } else bay
          }
          syncEmployeeBayStatus(jc.workshopId, jc.assignedTechnician, jc.assignedBay, false)
          if ((newStage == JobCardStage.DELIVERED || newStage == JobCardStage.CLOSED) &&
            prevStage != JobCardStage.DELIVERED && prevStage != JobCardStage.CLOSED
          ) {
            _workshopEmployees.value = _workshopEmployees.value.map { emp ->
              if (emp.workshopId == jc.workshopId &&
                (emp.id == jc.technicianId || emp.name.equals(jc.assignedTechnician, ignoreCase = true) || jc.assignedTechnician.contains(emp.name, ignoreCase = true))
              ) {
                val bumped = emp.copy(jobsCompletedThisMonth = emp.jobsCompletedThisMonth + 1)
                persistDoc("workshopEmployees", bumped.id, bumped.toFirestoreMap())
                bumped
              } else emp
            }
          }
          // Update customer visit history
          if (newStage == JobCardStage.CLOSED) {
            _workshopCustomers.value = _workshopCustomers.value.map { cust ->
              if (cust.id == jc.customerId || (jc.customerPhone.isNotBlank() && cust.phone == jc.customerPhone)) {
                val updatedCust = cust.copy(
                  totalVisits = cust.totalVisits + 1,
                  totalSpend = cust.totalSpend + jc.calculatedTotalCost,
                  lastVisitDate = today
                )
                persistDoc("workshopCustomers", updatedCust.id, updatedCust.toFirestoreMap())
                updatedCust
              } else cust
            }
          }
        } else {
          // Update occupied bay statusNote to stay synced with live floor stage
          _workshopBays.value = _workshopBays.value.map { bay ->
            if (bay.matchesJobCard(jc)) {
              val syncedBay = bay.copy(
                isOccupied = true,
                currentJobCardNumber = jc.jobCardNumber,
                currentVehicleReg = jc.vehicleRegNumber,
                statusNote = "Job #${jc.jobCardNumber}: ${newStage.displayName}"
              )
              persistDoc("workshopBays", syncedBay.id, syncedBay.toFirestoreMap())
              syncedBay
            } else bay
          }
        }
        recordAuditEvent(
          AuditEvent(
            who = who,
            action = "STAGE_CHANGE",
            entityType = "JobCard",
            entityId = jc.jobCardNumber,
            reason = if (reason.isNotBlank()) reason else "Stage updated to ${newStage.displayName}",
            at = now,
            previousState = jc.stage.name,
            newState = newStage.name,
            workshopId = jc.workshopId
          )
        )
        updatedJc = updated
        updated
      } else jc
    }
    updatedJc?.let { jc ->
      persistDoc("jobCards", jc.id, jc.toFirestoreMap())
      // Sync linked Booking status in real-time
      val dateOnly = SimpleDateFormat("dd-MM-yyyy", Locale.getDefault()).format(Date())
      _bookings.value = _bookings.value.map { b ->
        if (b.id == jc.bookingId || b.jobCardId == jc.id) {
          val mappedStatus = when (newStage) {
            JobCardStage.CHECK_IN, JobCardStage.INSPECTION, JobCardStage.ESTIMATE_PREPARED, JobCardStage.AWAITING_CUSTOMER_APPROVAL ->
              if (b.status.ordinal < BookingStatus.VEHICLE_RECEIVED.ordinal) BookingStatus.VEHICLE_RECEIVED else b.status
            JobCardStage.APPROVED, JobCardStage.APPROVED_ESTIMATE, JobCardStage.IN_PROGRESS, JobCardStage.SPARES_FITTED ->
              if (b.status.ordinal < BookingStatus.SERVICE_STARTED.ordinal) BookingStatus.SERVICE_STARTED else b.status
            JobCardStage.QUALITY_CHECK ->
              if (b.status.ordinal < BookingStatus.SERVICE_COMPLETED.ordinal) BookingStatus.SERVICE_COMPLETED else b.status
            JobCardStage.READY_FOR_DELIVERY ->
              if (b.status.ordinal < BookingStatus.READY_FOR_PICKUP.ordinal) BookingStatus.READY_FOR_PICKUP else b.status
            JobCardStage.DELIVERED, JobCardStage.CLOSED ->
              if (b.isPaid) BookingStatus.DELIVERED else if (b.status.ordinal < BookingStatus.READY_FOR_PICKUP.ordinal) BookingStatus.READY_FOR_PICKUP else b.status
            else -> b.status
          }
          if (mappedStatus != b.status && b.status != BookingStatus.CANCELLED) {
            val updatedTimeline = b.timeline.map { item ->
              if (item.status.ordinal <= mappedStatus.ordinal) {
                item.copy(isCompleted = true, time = if (item.time == "Pending") now else item.time)
              } else item
            }
            val syncedBooking = b.copy(
              status = mappedStatus,
              previousStatus = b.status,
              technicianName = jc.assignedTechnician.ifBlank { b.technicianName },
              timeline = updatedTimeline,
              statusHistory = b.statusHistory + StatusHistoryItem(
                previousStatus = b.status,
                newStatus = mappedStatus,
                date = dateOnly,
                time = now,
                changedBy = who,
                serviceAdvisor = jc.serviceAdvisorName
              )
            )
            persistDoc("bookings", syncedBooking.id, syncedBooking.toFirestoreMap())
            syncedBooking
          } else b
        } else b
      }
      addNotification(
        AppNotification(
          id = "notif_jc_stage_${System.currentTimeMillis()}",
          recipientUserId = jc.customerId.ifBlank { null },
          recipientRole = UserRole.CUSTOMER,
          workshopId = jc.workshopId,
          title = "Job Card Stage: ${newStage.displayName}",
          message = "Job card #${jc.jobCardNumber} for ${jc.vehicleMakeModel} is now at ${newStage.displayName}.",
          type = "JOB_CARD",
          timestamp = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date())
        )
      )
    }
  }

  fun addPartToJobCard(jobCardId: String, partItem: JobCardPartItem, who: String = "Store Keeper"): Boolean {
    val jc = _jobCards.value.find { it.id == jobCardId } ?: return false
    val invItem = _inventoryItems.value.find { it.id == partItem.partId }
    val workshop = _workshops.value.find { it.id == jc.workshopId }
    val allowNegative = workshop?.allowNegativeStock ?: false
    if (!allowNegative && invItem != null && invItem.stockQuantity < partItem.quantity) {
      return false // Blocked: Insufficient inventory stock
    }

    _jobCards.value = _jobCards.value.map {
      if (it.id == jobCardId) it.copy(partsUsed = it.partsUsed + partItem) else it
    }

    val now = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date())
    val movement = StockMovement(
      id = "sm_${System.currentTimeMillis()}",
      partId = partItem.partId,
      type = StockMovementType.ISSUE_TO_JOB,
      qty = partItem.quantity,
      reason = "Fitted to Job Card #${jc.jobCardNumber}",
      jobCardId = jc.id,
      doneBy = who,
      at = now,
      workshopId = jc.workshopId
    )
    _stockMovements.value = listOf(movement) + _stockMovements.value
    adjustInventoryStock(partItem.partId, -partItem.quantity)

    val updatedJc = _jobCards.value.find { it.id == jobCardId }
    if (updatedJc != null) {
      persistDoc("jobCards", updatedJc.id, updatedJc.toFirestoreMap())
    }
    persistDoc("stockMovements", movement.id, movement.toFirestoreMap(), merge = false)

    recordAuditEvent(
      AuditEvent(
        who = who,
        action = "ISSUE_SPARES_TO_JOB",
        entityType = "JobCard",
        entityId = jc.jobCardNumber,
        reason = "${partItem.partName} x${partItem.quantity} issued to bay",
        at = now,
        workshopId = jc.workshopId
      )
    )
    return true
  }

  fun flagAdditionalWork(jobCardId: String, notes: String, who: String = "Technician") {
    val now = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date())
    var updatedJc: JobCard? = null
    _jobCards.value = _jobCards.value.map { jc ->
      if (jc.id == jobCardId) {
        val updated = jc.copy(
          isAdditionalWorkFlagged = true,
          additionalWorkNotes = notes
        )
        updatedJc = updated
        updated
      } else jc
    }
    updatedJc?.let { jc ->
      persistDoc("jobCards", jc.id, jc.toFirestoreMap())
      recordAuditEvent(
        AuditEvent(
          who = who,
          action = "ADDITIONAL_WORK_FLAGGED",
          entityType = "JobCard",
          entityId = jobCardId,
          reason = notes,
          at = now,
          workshopId = jc.workshopId
        )
      )
    }
  }

  fun updatePartInJobCard(
    jobCardId: String,
    partIndex: Int,
    updatedPart: JobCardPartItem,
    who: String = "Store Keeper"
  ): Boolean {
    val jc = _jobCards.value.find { it.id == jobCardId } ?: return false
    if (partIndex !in jc.partsUsed.indices) return false
    val oldPart = jc.partsUsed[partIndex]
    val qtyDelta = updatedPart.quantity - oldPart.quantity
    val invItem = _inventoryItems.value.find { it.id == updatedPart.partId }
    val workshop = _workshops.value.find { it.id == jc.workshopId }
    val allowNegative = workshop?.allowNegativeStock ?: false

    if (qtyDelta > 0 && !allowNegative && invItem != null && invItem.stockQuantity < qtyDelta) {
      return false
    }

    val newParts = jc.partsUsed.toMutableList().apply { set(partIndex, updatedPart) }
    val newTotal = newParts.sumOf { it.totalPrice } + jc.laborItems.sumOf { it.charge }
    var persistedJc: JobCard? = null
    _jobCards.value = _jobCards.value.map {
      if (it.id == jobCardId) {
        val updated = it.copy(partsUsed = newParts, totalEstimatedCost = newTotal)
        persistedJc = updated
        updated
      } else it
    }

    val now = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date())
    if (qtyDelta != 0 && invItem != null) {
      adjustInventoryStock(updatedPart.partId, -qtyDelta)
      val movement = StockMovement(
        id = "sm_${System.currentTimeMillis()}",
        partId = updatedPart.partId,
        type = if (qtyDelta > 0) StockMovementType.ISSUE_TO_JOB else StockMovementType.RETURN,
        qty = kotlin.math.abs(qtyDelta),
        reason = if (qtyDelta > 0) "Additional qty issued to #${jc.jobCardNumber}" else "Excess qty returned from #${jc.jobCardNumber}",
        jobCardId = jc.id,
        doneBy = who,
        at = now,
        workshopId = jc.workshopId
      )
      _stockMovements.value = listOf(movement) + _stockMovements.value
      persistDoc("stockMovements", movement.id, movement.toFirestoreMap(), merge = false)
    }

    persistedJc?.let { persistDoc("jobCards", it.id, it.toFirestoreMap()) }
    recordAuditEvent(
      AuditEvent(
        who = who,
        action = "UPDATE_JOB_CARD_PART",
        entityType = "JobCard",
        entityId = jc.jobCardNumber,
        reason = "Updated ${updatedPart.partName} (qty ${oldPart.quantity} -> ${updatedPart.quantity}, ₹${updatedPart.unitPrice})",
        at = now,
        workshopId = jc.workshopId
      )
    )
    return true
  }

  fun removePartFromJobCard(
    jobCardId: String,
    partIndex: Int,
    who: String = "Store Keeper"
  ): Boolean {
    val jc = _jobCards.value.find { it.id == jobCardId } ?: return false
    if (partIndex !in jc.partsUsed.indices) return false
    val removedPart = jc.partsUsed[partIndex]
    val newParts = jc.partsUsed.toMutableList().apply { removeAt(partIndex) }
    val newTotal = newParts.sumOf { it.totalPrice } + jc.laborItems.sumOf { it.charge }
    var persistedJc: JobCard? = null
    _jobCards.value = _jobCards.value.map {
      if (it.id == jobCardId) {
        val updated = it.copy(partsUsed = newParts, totalEstimatedCost = newTotal)
        persistedJc = updated
        updated
      } else it
    }

    val now = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date())
    val invItem = _inventoryItems.value.find { it.id == removedPart.partId }
    if (invItem != null) {
      adjustInventoryStock(removedPart.partId, removedPart.quantity)
      val movement = StockMovement(
        id = "sm_${System.currentTimeMillis()}",
        partId = removedPart.partId,
        type = StockMovementType.RETURN,
        qty = removedPart.quantity,
        reason = "Removed from Job Card #${jc.jobCardNumber}",
        jobCardId = jc.id,
        doneBy = who,
        at = now,
        workshopId = jc.workshopId
      )
      _stockMovements.value = listOf(movement) + _stockMovements.value
      persistDoc("stockMovements", movement.id, movement.toFirestoreMap(), merge = false)
    }

    persistedJc?.let { persistDoc("jobCards", it.id, it.toFirestoreMap()) }
    recordAuditEvent(
      AuditEvent(
        who = who,
        action = "REMOVE_JOB_CARD_PART",
        entityType = "JobCard",
        entityId = jc.jobCardNumber,
        reason = "Removed ${removedPart.partName} x${removedPart.quantity} and restored stock",
        at = now,
        workshopId = jc.workshopId
      )
    )
    return true
  }

  fun addLaborToJobCard(jobCardId: String, laborItem: JobCardLaborItem) {
    _jobCards.value = _jobCards.value.map { jc ->
      if (jc.id == jobCardId) {
        val newLabor = jc.laborItems + laborItem
        val newTotal = jc.partsUsed.sumOf { it.totalPrice } + newLabor.sumOf { it.charge }
        val updated = jc.copy(laborItems = newLabor, totalEstimatedCost = newTotal)
        persistDoc("jobCards", updated.id, updated.toFirestoreMap())
        updated
      } else jc
    }
  }

  fun updateLaborInJobCard(jobCardId: String, laborIndex: Int, updatedLabor: JobCardLaborItem): Boolean {
    val jc = _jobCards.value.find { it.id == jobCardId } ?: return false
    if (laborIndex !in jc.laborItems.indices) return false
    _jobCards.value = _jobCards.value.map { item ->
      if (item.id == jobCardId) {
        val newLabor = item.laborItems.toMutableList().apply { set(laborIndex, updatedLabor) }
        val newTotal = item.partsUsed.sumOf { it.totalPrice } + newLabor.sumOf { it.charge }
        val updated = item.copy(laborItems = newLabor, totalEstimatedCost = newTotal)
        persistDoc("jobCards", updated.id, updated.toFirestoreMap())
        updated
      } else item
    }
    return true
  }

  fun removeLaborFromJobCard(jobCardId: String, laborIndex: Int): Boolean {
    val jc = _jobCards.value.find { it.id == jobCardId } ?: return false
    if (laborIndex !in jc.laborItems.indices) return false
    _jobCards.value = _jobCards.value.map { item ->
      if (item.id == jobCardId) {
        val newLabor = item.laborItems.toMutableList().apply { removeAt(laborIndex) }
        val newTotal = item.partsUsed.sumOf { it.totalPrice } + newLabor.sumOf { it.charge }
        val updated = item.copy(laborItems = newLabor, totalEstimatedCost = newTotal)
        persistDoc("jobCards", updated.id, updated.toFirestoreMap())
        updated
      } else item
    }
    return true
  }

  fun updateBayAllocation(bayId: String, isOccupied: Boolean, jobCardNo: String?, regNumber: String?, techName: String?, statusNote: String) {
    val previousBay = _workshopBays.value.find { it.id == bayId } ?: return
    var updatedBayRef: WorkshopBay? = null
    _workshopBays.value = _workshopBays.value.map { bay ->
      if (bay.id == bayId) {
        val updated = bay.copy(
          isOccupied = isOccupied,
          currentJobCardNumber = if (isOccupied) jobCardNo else null,
          currentVehicleReg = if (isOccupied) regNumber else null,
          assignedTechnicianName = techName,
          statusNote = statusNote
        )
        persistDoc("workshopBays", updated.id, updated.toFirestoreMap())
        updatedBayRef = updated
        updated
      } else bay
    }
    val targetBay = updatedBayRef ?: previousBay

    if (!isOccupied) {
      // Detach any active JobCard tied to this bay so live bay occupancy updates cleanly
      _jobCards.value = _jobCards.value.map { jc ->
        val matches = jc.stage.isActiveFloorStage() &&
          (previousBay.matchesJobCard(jc) || (!previousBay.currentJobCardNumber.isNullOrBlank() && jc.jobCardNumber == previousBay.currentJobCardNumber))
        if (matches) {
          val detached = jc.copy(assignedBay = "Unassigned", bayId = "")
          persistDoc("jobCards", detached.id, detached.toFirestoreMap())
          detached
        } else jc
      }
      syncEmployeeBayStatus(targetBay.workshopId, previousBay.assignedTechnicianName, previousBay.name, false)
      syncEmployeeBayStatus(targetBay.workshopId, techName, targetBay.name, false)
    } else {
      if (!jobCardNo.isNullOrBlank()) {
        _jobCards.value = _jobCards.value.map { jc ->
          if (jc.workshopId == targetBay.workshopId && jc.jobCardNumber.equals(jobCardNo.trim(), ignoreCase = true)) {
            val linked = jc.copy(
              assignedBay = targetBay.name,
              bayId = targetBay.id,
              assignedTechnician = techName?.takeIf { it.isNotBlank() && !it.equals("Unassigned", ignoreCase = true) } ?: jc.assignedTechnician
            )
            persistDoc("jobCards", linked.id, linked.toFirestoreMap())
            linked
          } else jc
        }
      }
      if (!previousBay.assignedTechnicianName.equals(techName, ignoreCase = true)) {
        syncEmployeeBayStatus(targetBay.workshopId, previousBay.assignedTechnicianName, targetBay.name, false)
      }
      syncEmployeeBayStatus(targetBay.workshopId, techName, targetBay.name, true)
    }
  }

  fun addWorkshopBay(bay: WorkshopBay) {
    val resolved = bay.copy(workshopId = resolveActiveWorkshopId(bay.workshopId))
    _workshopBays.value = _workshopBays.value + resolved
    persistDoc("workshopBays", resolved.id, resolved.toFirestoreMap())
  }

  fun updateWorkshopBay(bay: WorkshopBay) {
    val previousBay = _workshopBays.value.find { it.id == bay.id }
    _workshopBays.value = _workshopBays.value.map { if (it.id == bay.id) bay else it }
    persistDoc("workshopBays", bay.id, bay.toFirestoreMap())

    val prevTech = previousBay?.assignedTechnicianName
    val newTech = bay.assignedTechnicianName
    if (!prevTech.equals(newTech, ignoreCase = true)) {
      syncEmployeeBayStatus(bay.workshopId, prevTech, previousBay?.name ?: bay.name, false)
    }

    if (!bay.isOccupied) {
      _jobCards.value = _jobCards.value.map { jc ->
        val matches = jc.stage.isActiveFloorStage() &&
          (bay.matchesJobCard(jc) || (previousBay != null && previousBay.matchesJobCard(jc)))
        if (matches) {
          val detached = jc.copy(assignedBay = "Unassigned", bayId = "")
          persistDoc("jobCards", detached.id, detached.toFirestoreMap())
          detached
        } else jc
      }
      syncEmployeeBayStatus(bay.workshopId, newTech, bay.name, false)
    } else {
      val cleanTech = newTech?.takeIf { it.isNotBlank() && !it.equals("Unassigned", ignoreCase = true) }
      _jobCards.value = _jobCards.value.map { jc ->
        val matches = jc.stage.isActiveFloorStage() && (
          bay.matchesJobCard(jc) ||
            (!bay.currentJobCardNumber.isNullOrBlank() && jc.jobCardNumber.equals(bay.currentJobCardNumber, ignoreCase = true))
        )
        if (matches) {
          val synced = jc.copy(
            assignedBay = bay.name,
            bayId = bay.id,
            assignedTechnician = cleanTech ?: jc.assignedTechnician
          )
          persistDoc("jobCards", synced.id, synced.toFirestoreMap())
          synced
        } else jc
      }
      syncEmployeeBayStatus(bay.workshopId, cleanTech, bay.name, true)
    }
  }

  fun deleteWorkshopBay(bayId: String) {
    val existing = _workshopBays.value.find { it.id == bayId }
    _workshopBays.value = _workshopBays.value.filterNot { it.id == bayId }
    if (existing != null) {
      _jobCards.value = _jobCards.value.map { jc ->
        if (existing.matchesJobCard(jc)) {
          val detached = jc.copy(assignedBay = "Unassigned", bayId = "")
          persistDoc("jobCards", detached.id, detached.toFirestoreMap())
          detached
        } else jc
      }
      syncEmployeeBayStatus(existing.workshopId, existing.assignedTechnicianName, existing.name, false)
    }
    deleteDoc("workshopBays", bayId)
  }

  fun addWorkshopExpense(expense: WorkshopExpense, who: String = "Workshop Partner") {
    val resolvedWsExpense = expense.copy(workshopId = resolveActiveWorkshopId(expense.workshopId))
    val needsApproval = resolvedWsExpense.amount > expenseApprovalLimit
    val finalExpense = if (needsApproval) {
      resolvedWsExpense.copy(
        isApproved = false,
        approvalStatus = ExpenseApprovalStatus.PENDING_APPROVAL
      )
    } else {
      resolvedWsExpense.copy(
        isApproved = true,
        approvalStatus = ExpenseApprovalStatus.APPROVED
      )
    }
    _workshopExpenses.value = listOf(finalExpense) + _workshopExpenses.value
    persistDoc("workshopExpenses", finalExpense.id, finalExpense.toFirestoreMap())
    recordAuditEvent(
      AuditEvent(
        who = who,
        action = if (needsApproval) "EXPENSE_PENDING_APPROVAL" else "EXPENSE_RECORDED",
        entityType = "WorkshopExpense",
        entityId = finalExpense.id,
        reason = "Recorded ₹${finalExpense.amount} under ${finalExpense.category}: ${finalExpense.title}${if (needsApproval) " (Awaiting Owner Approval > ₹$expenseApprovalLimit)" else ""}",
        at = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date()),
        workshopId = finalExpense.workshopId
      )
    )
  }

  fun updateExpenseApproval(expenseId: String, isApproved: Boolean, approvedBy: String, rejectionReason: String? = null) {
    var wsId = _partnerWorkshopId.value.ifBlank { "ws_1" }
    _workshopExpenses.value = _workshopExpenses.value.map { exp ->
      if (exp.id == expenseId) {
        val updated = exp.copy(
          isApproved = isApproved,
          approvedBy = if (isApproved) approvedBy else null,
          approvalStatus = if (isApproved) ExpenseApprovalStatus.APPROVED else ExpenseApprovalStatus.REJECTED,
          rejectionReason = if (!isApproved) rejectionReason else null
        )
        wsId = updated.workshopId
        persistDoc("workshopExpenses", updated.id, updated.toFirestoreMap())
        updated
      } else exp
    }
    recordAuditEvent(
      AuditEvent(
        who = approvedBy,
        action = if (isApproved) "EXPENSE_APPROVED" else "EXPENSE_REJECTED",
        entityType = "WorkshopExpense",
        entityId = expenseId,
        reason = if (isApproved) "Expense approved by $approvedBy" else "Expense rejected by $approvedBy: ${rejectionReason ?: "Disallowed"}",
        at = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date()),
        workshopId = wsId
      )
    )
  }

  fun updateWorkshopExpense(expense: WorkshopExpense) {
    val needsApproval = expense.amount > expenseApprovalLimit
    val finalExpense = if (needsApproval && expense.approvalStatus == ExpenseApprovalStatus.APPROVED && expense.approvedBy == "Owner") {
      expense
    } else if (needsApproval) {
      expense.copy(isApproved = false, approvalStatus = ExpenseApprovalStatus.PENDING_APPROVAL)
    } else {
      expense
    }
    _workshopExpenses.value = _workshopExpenses.value.map { if (it.id == finalExpense.id) finalExpense else it }
    persistDoc("workshopExpenses", finalExpense.id, finalExpense.toFirestoreMap())
  }

  fun deleteWorkshopExpense(expenseId: String) {
    _workshopExpenses.value = _workshopExpenses.value.filterNot { it.id == expenseId }
    deleteDoc("workshopExpenses", expenseId)
  }

  // HRMS actions and role checks

  private data class StaffCloudMatch(
    val employeeDocId: String,
    val workshopId: String,
    val workshopName: String,
    val name: String,
    val role: EmployeeRole
  )

  private fun staffAccessKeysFor(email: String, phone: String): List<String> {
    val keys = mutableListOf<String>()
    val cleanEmail = email.trim().lowercase()
    if (cleanEmail.contains("@") && cleanEmail.contains(".")) {
      keys.add("email_${safeEmailKey(cleanEmail)}")
    }
    val digits = phone.filter { it.isDigit() }
    val digits10 = if (digits.length >= 10) digits.takeLast(10) else ""
    if (digits10.length == 10) {
      keys.add("phone_$digits10")
      keys.add("phone_+91$digits10")
    }
    return keys.distinct()
  }

  private fun syncStaffAccessDocs(employee: WorkshopEmployee, previous: WorkshopEmployee? = null) {
    val newKeys = staffAccessKeysFor(employee.email, employee.phone)
    val oldKeys = previous?.let { staffAccessKeysFor(it.email, it.phone) }.orEmpty()
    val obsoleteKeys = oldKeys.filterNot { it in newKeys }
    obsoleteKeys.forEach { oldKey -> deleteDoc("staff_access", oldKey) }

    val wsName = _workshops.value.find { it.id == employee.workshopId }?.name.orEmpty()
    newKeys.forEach { accessKey ->
      val payload = mutableMapOf<String, Any>(
        "accessKey" to accessKey,
        "employeeDocId" to employee.id,
        "employeeCode" to employee.employeeId,
        "workshopId" to employee.workshopId,
        "workshopName" to wsName,
        "name" to employee.name,
        "role" to employee.role.name,
        "email" to employee.email.trim().lowercase(),
        "phone" to employee.phone.trim(),
        "isActive" to employee.isActive,
        "loginEnabled" to employee.loginEnabled,
        "updatedAt" to FieldValue.serverTimestamp()
      )
      employee.authUid?.takeIf { it.isNotBlank() }?.let { payload["authUid"] = it }
      persistDoc("staff_access", accessKey, payload)
    }
  }

  private fun deleteStaffAccessDocs(employee: WorkshopEmployee) {
    staffAccessKeysFor(employee.email, employee.phone).forEach { key ->
      deleteDoc("staff_access", key)
    }
  }

  private suspend fun resolveStaffCloudAccess(
    fbUser: FirebaseUser,
    email: String,
    phone: String
  ): StaffCloudMatch? {
    val db = firestoreDb ?: return null
    val candidateKeys = staffAccessKeysFor(email, phone)
    for (key in candidateKeys) {
      val doc = runCatching { db.collection("staff_access").document(key).get().awaitTask() }.getOrNull()
      if (doc != null && doc.exists()) {
        val isActive = doc.getBoolean("isActive") ?: true
        val loginEnabled = doc.getBoolean("loginEnabled") ?: true
        val wsId = doc.getString("workshopId")?.trim().orEmpty()
        val empDocId = doc.getString("employeeDocId")?.trim().orEmpty()
        if (!isActive || !loginEnabled || wsId.isBlank() || empDocId.isBlank()) continue

        val roleStr = doc.getString("role")?.trim().orEmpty()
        val role = runCatching { EmployeeRole.valueOf(roleStr) }.getOrDefault(EmployeeRole.TECHNICIAN)
        val empName = doc.getString("name")?.trim().orEmpty()
        val wsName = doc.getString("workshopName")?.trim().orEmpty()

        // Link authUid to staff_access & workshopEmployees, and create/update staff users/{uid} doc
        runCatching {
          db.collection("staff_access").document(key).set(
            mapOf(
              "authUid" to fbUser.uid,
              "lastLoginAt" to FieldValue.serverTimestamp(),
              "updatedAt" to FieldValue.serverTimestamp()
            ),
            SetOptions.merge()
          ).awaitTask()
        }
        runCatching {
          db.collection("workshopEmployees").document(empDocId).set(
            mapOf(
              "authUid" to fbUser.uid,
              "lastLoginAt" to FieldValue.serverTimestamp(),
              "updatedAt" to FieldValue.serverTimestamp()
            ),
            SetOptions.merge()
          ).awaitTask()
        }
        val userPayload = hashMapOf<String, Any>(
          "uid" to fbUser.uid,
          "name" to empName.ifBlank { fbUser.displayName ?: email.substringBefore("@").ifBlank { "Workshop Staff" } },
          "email" to email.trim().lowercase(),
          "phone" to phone.trim(),
          "role" to UserRole.WORKSHOP_PARTNER.name,
          "workshopId" to wsId,
          "workshopName" to wsName,
          "staffEmployeeId" to empDocId,
          "staffRole" to role.name,
          "isStaffAccount" to true,
          "updatedAt" to FieldValue.serverTimestamp()
        )
        runCatching {
          db.collection("users").document(fbUser.uid).set(userPayload, SetOptions.merge()).awaitTask()
        }
        return StaffCloudMatch(
          employeeDocId = empDocId,
          workshopId = wsId,
          workshopName = wsName,
          name = empName,
          role = role
        )
      }
    }
    return null
  }

  fun setActiveStaffRole(role: EmployeeRole, employeeId: String? = null) {
    _activeStaffRole.value = role
    _activeEmployeeId.value = employeeId ?: _workshopEmployees.value.firstOrNull { it.role == role && it.isActive }?.id
      ?: _workshopEmployees.value.firstOrNull { it.role == role }?.id
  }

  fun addEmployee(employee: WorkshopEmployee, who: String = "Owner") {
    val resolved = employee.copy(
      workshopId = resolveActiveWorkshopId(employee.workshopId),
      name = employee.name.trim(),
      phone = employee.phone.trim(),
      email = employee.email.trim().lowercase()
    )
    _workshopEmployees.value = listOf(resolved) + _workshopEmployees.value
    persistDoc("workshopEmployees", resolved.id, resolved.toFirestoreMap())
    syncStaffAccessDocs(resolved)
    recordAuditEvent(
      AuditEvent(
        who = who,
        action = "STAFF_ADDED",
        entityType = "WorkshopEmployee",
        entityId = resolved.id,
        reason = "Onboarded staff ${resolved.name} (${resolved.employeeId}, ${resolved.role.displayName}, Shift: ${resolved.shift})",
        workshopId = resolved.workshopId
      )
    )
  }

  fun updateEmployee(employee: WorkshopEmployee, who: String = "Owner", callerRole: EmployeeRole = _activeStaffRole.value) {
    val prev = _workshopEmployees.value.find { it.id == employee.id }
    val normalized = employee.copy(
      workshopId = resolveActiveWorkshopId(employee.workshopId.ifBlank { prev?.workshopId }),
      name = employee.name.trim(),
      phone = employee.phone.trim(),
      email = employee.email.trim().lowercase()
    )

    // Role changes restricted to Owner/Manager
    if (prev != null && prev.role != normalized.role && !WorkshopRolePermissionManager.canChangeRoles(callerRole)) {
      recordAuditEvent(
        AuditEvent(
          who = who,
          action = "PERMISSION_DENIED",
          entityType = "WorkshopEmployee",
          entityId = normalized.id,
          reason = "Unauthorized role modification attempt by $callerRole (Only Owner/Manager can change staff roles)",
          workshopId = normalized.workshopId
        )
      )
      return
    }

    _workshopEmployees.value = _workshopEmployees.value.map {
      if (it.id == normalized.id) normalized else it
    }
    persistDoc("workshopEmployees", normalized.id, normalized.toFirestoreMap())
    syncStaffAccessDocs(normalized, prev)

    // Cascade name updates across job cards, bookings, attendance, leaves, feedbacks, bays
    if (prev != null && prev.name != normalized.name) {
      _jobCards.value = _jobCards.value.map { jc ->
        var updated = jc
        if (jc.technicianId == normalized.id || jc.assignedTechnician == prev.name) {
          updated = updated.copy(assignedTechnician = normalized.name, technicianId = normalized.id)
        }
        if (jc.serviceAdvisorId == normalized.id || jc.serviceAdvisorName == prev.name) {
          updated = updated.copy(serviceAdvisorName = normalized.name, serviceAdvisorId = normalized.id)
        }
        if (updated != jc) {
          persistDoc("jobCards", updated.id, updated.toFirestoreMap())
        }
        updated
      }

      _bookings.value = _bookings.value.map { b ->
        var updated = b
        if (b.technicianName == prev.name) {
          updated = updated.copy(technicianName = normalized.name)
        }
        if (b.serviceAdvisor == prev.name) {
          updated = updated.copy(serviceAdvisor = normalized.name)
        }
        if (updated != b) {
          persistDoc("bookings", updated.id, updated.toFirestoreMap())
        }
        updated
      }

      _dailyAttendance.value = _dailyAttendance.value.map { att ->
        if (att.employeeId == normalized.id) {
          val updated = att.copy(employeeName = normalized.name)
          persistDoc("dailyAttendance", updated.id, updated.toFirestoreMap())
          updated
        } else att
      }

      _leaveApplications.value = _leaveApplications.value.map { la ->
        if (la.employeeId == normalized.id) {
          val updated = la.copy(employeeName = normalized.name)
          persistDoc("leaveApplications", updated.id, updated.toFirestoreMap())
          updated
        } else la
      }

      _customerFeedbacks.value = _customerFeedbacks.value.map { fb ->
        if (fb.technicianId == normalized.id || fb.technicianName == prev.name) {
          val updated = fb.copy(technicianName = normalized.name, technicianId = normalized.id)
          persistDoc("customerFeedbacks", updated.id, updated.toFirestoreMap())
          updated
        } else fb
      }

      _workshopBays.value = _workshopBays.value.map { bay ->
        if (bay.assignedTechnicianName == prev.name) {
          val updated = bay.copy(assignedTechnicianName = normalized.name)
          persistDoc("workshopBays", updated.id, updated.toFirestoreMap())
          updated
        } else bay
      }
    }

    if (prev != null && prev.role != normalized.role) {
      val now = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date())
      recordAuditEvent(
        AuditEvent(
          who = who,
          action = "STAFF_ROLE_CHANGE",
          entityType = "WorkshopEmployee",
          entityId = normalized.id,
          reason = "Role changed from ${prev.role.displayName} to ${normalized.role.displayName}",
          at = now,
          previousState = prev.role.name,
          newState = normalized.role.name,
          workshopId = normalized.workshopId
        )
      )
    }
  }

  /**
   * Deactivating an employee with open job cards reassigns them;
   * Revokes cloud login access in staff_access immediately.
   */
  fun deactivateEmployee(employeeId: String, reassignToEmployeeId: String? = null, who: String = "Owner") {
    val employee = _workshopEmployees.value.find { it.id == employeeId } ?: return
    val reassignTarget = if (reassignToEmployeeId != null) _workshopEmployees.value.find { it.id == reassignToEmployeeId } else null

    // If reassign target specified, reassign all non-finished job cards
    if (reassignTarget != null) {
      val openStages = listOf(
        JobCardStage.DRAFT, JobCardStage.CHECK_IN, JobCardStage.INSPECTION,
        JobCardStage.ESTIMATE_PREPARED, JobCardStage.AWAITING_CUSTOMER_APPROVAL,
        JobCardStage.APPROVED, JobCardStage.APPROVED_ESTIMATE,
        JobCardStage.IN_PROGRESS, JobCardStage.SPARES_FITTED, JobCardStage.QUALITY_CHECK,
        JobCardStage.READY_FOR_DELIVERY
      )

      _jobCards.value = _jobCards.value.map { jc ->
        if (openStages.contains(jc.stage) && (jc.technicianId == employeeId || jc.assignedTechnician == employee.name)) {
          val updated = jc.copy(
            assignedTechnician = reassignTarget.name,
            technicianId = reassignTarget.id,
            internalNotes = "${jc.internalNotes} [Reassigned from ${employee.name} to ${reassignTarget.name} on deactivation]".trim()
          )
          persistDoc("jobCards", updated.id, updated.toFirestoreMap())
          updated
        } else if (openStages.contains(jc.stage) && (jc.serviceAdvisorId == employeeId || jc.serviceAdvisorName == employee.name)) {
          val updated = jc.copy(
            serviceAdvisorName = reassignTarget.name,
            serviceAdvisorId = reassignTarget.id,
            internalNotes = "${jc.internalNotes} [Advisor reassigned from ${employee.name} to ${reassignTarget.name} on deactivation]".trim()
          )
          persistDoc("jobCards", updated.id, updated.toFirestoreMap())
          updated
        } else jc
      }
    }

    // Set employee inactive & persist + revoke staff_access
    _workshopEmployees.value = _workshopEmployees.value.map {
      if (it.id == employeeId) {
        val updated = it.copy(
          isActive = false,
          status = EmployeeWorkStatus.OFF_DUTY,
          currentBay = null
        )
        persistDoc("workshopEmployees", updated.id, updated.toFirestoreMap())
        syncStaffAccessDocs(updated, it)
        updated
      } else it
    }

    recordAuditEvent(
      AuditEvent(
        who = who,
        action = "STAFF_DEACTIVATED",
        entityType = "WorkshopEmployee",
        entityId = employeeId,
        reason = "Deactivated staff ${employee.name} (${employee.employeeId}). Reassigned open jobs to ${reassignTarget?.name ?: "None"}",
        workshopId = employee.workshopId
      )
    )
  }

  fun reactivateEmployee(employeeId: String, who: String = "Owner") {
    var wsId = _partnerWorkshopId.value.ifBlank { "ws_1" }
    _workshopEmployees.value = _workshopEmployees.value.map {
      if (it.id == employeeId) {
        val updated = it.copy(isActive = true, status = EmployeeWorkStatus.ON_DUTY)
        wsId = updated.workshopId
        persistDoc("workshopEmployees", updated.id, updated.toFirestoreMap())
        syncStaffAccessDocs(updated, it)
        updated
      } else it
    }
    recordAuditEvent(
      AuditEvent(
        who = who,
        action = "STAFF_REACTIVATED",
        entityType = "WorkshopEmployee",
        entityId = employeeId,
        reason = "Reactivated staff account",
        workshopId = wsId
      )
    )
  }

  /**
   * Deletes an employee from local state, Cloud Firestore `workshopEmployees`, and `staff_access`.
   * When forceDelete is true, detaches any open job cards/bays before permanent removal.
   */
  fun deleteEmployee(employeeId: String, who: String = "Owner", forceDelete: Boolean = false): Result<String> {
    val emp = _workshopEmployees.value.find { it.id == employeeId }
      ?: return Result.failure(Exception("Employee not found"))

    val hasJobCards = _jobCards.value.any { it.technicianId == employeeId || it.assignedTechnician == emp.name || it.serviceAdvisorId == employeeId || it.serviceAdvisorName == emp.name }
    val hasBookings = _bookings.value.any { it.technicianName == emp.name || it.serviceAdvisor == emp.name }
    val hasStockMovements = _stockMovements.value.any { it.doneBy.contains(emp.name, ignoreCase = true) }
    val hasAttendance = _dailyAttendance.value.any { it.employeeId == employeeId }
    val hasLeaves = _leaveApplications.value.any { it.employeeId == employeeId }

    if (!forceDelete && (hasJobCards || hasBookings || hasStockMovements || hasAttendance || hasLeaves)) {
      recordAuditEvent(
        AuditEvent(
          who = who,
          action = "DELETE_DENIED",
          entityType = "WorkshopEmployee",
          entityId = employeeId,
          reason = "Cannot delete ${emp.name} because they are referenced in historical audit/work records. Confirm force delete or deactivate.",
          workshopId = emp.workshopId
        )
      )
      return Result.failure(
        IllegalStateException("Staff member '${emp.name}' is referenced in existing records. Confirm permanent delete to unassign active jobs and remove from cloud.")
      )
    }

    if (forceDelete) {
      val openStages = listOf(
        JobCardStage.DRAFT, JobCardStage.CHECK_IN, JobCardStage.INSPECTION,
        JobCardStage.ESTIMATE_PREPARED, JobCardStage.AWAITING_CUSTOMER_APPROVAL,
        JobCardStage.APPROVED, JobCardStage.APPROVED_ESTIMATE,
        JobCardStage.IN_PROGRESS, JobCardStage.SPARES_FITTED, JobCardStage.QUALITY_CHECK,
        JobCardStage.READY_FOR_DELIVERY
      )
      _jobCards.value = _jobCards.value.map { jc ->
        var updated = jc
        if (openStages.contains(jc.stage) && (jc.technicianId == employeeId || jc.assignedTechnician == emp.name)) {
          updated = updated.copy(assignedTechnician = "Unassigned", technicianId = "")
        }
        if (openStages.contains(jc.stage) && (jc.serviceAdvisorId == employeeId || jc.serviceAdvisorName == emp.name)) {
          updated = updated.copy(serviceAdvisorName = "Unassigned", serviceAdvisorId = "")
        }
        if (updated != jc) persistDoc("jobCards", updated.id, updated.toFirestoreMap())
        updated
      }
      _workshopBays.value = _workshopBays.value.map { bay ->
        if (bay.assignedTechnicianName == emp.name) {
          val updated = bay.copy(assignedTechnicianName = null)
          persistDoc("workshopBays", updated.id, updated.toFirestoreMap())
          updated
        } else bay
      }
    }

    _workshopEmployees.value = _workshopEmployees.value.filterNot { it.id == employeeId }
    deleteDoc("workshopEmployees", employeeId)
    deleteStaffAccessDocs(emp)
    recordAuditEvent(
      AuditEvent(
        who = who,
        action = "STAFF_DELETED",
        entityType = "WorkshopEmployee",
        entityId = employeeId,
        reason = "Deleted staff record ${emp.name} (${emp.employeeId}) from workshop & cloud access",
        workshopId = emp.workshopId
      )
    )
    return Result.success("Staff member '${emp.name}' deleted from workshop and cloud")
  }

  fun updateEmployeeStatus(employeeId: String, status: EmployeeWorkStatus, bay: String? = null) {
    _workshopEmployees.value = _workshopEmployees.value.map {
      if (it.id == employeeId) {
        val updated = it.copy(status = status, currentBay = bay ?: it.currentBay)
        persistDoc("workshopEmployees", updated.id, updated.toFirestoreMap())
        updated
      } else it
    }
  }

  fun markAttendance(
    employeeId: String,
    status: AttendanceStatus,
    checkIn: String? = null,
    shift: String = "General (9 AM - 6 PM)",
    notes: String? = null
  ) {
    val today = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date())
    val existing = _dailyAttendance.value.find { it.employeeId == employeeId && it.date == today }
    val emp = _workshopEmployees.value.find { it.id == employeeId }
    val empName = emp?.name ?: "Technician"
    val empRole = emp?.role?.displayName ?: "Mechanic"

    if (existing != null) {
      _dailyAttendance.value = _dailyAttendance.value.map {
        if (it.id == existing.id) {
          val updated = it.copy(
            workshopId = resolveActiveWorkshopId(it.workshopId),
            status = status,
            checkInTime = checkIn ?: it.checkInTime,
            shift = shift,
            notes = notes ?: it.notes
          )
          persistDoc("dailyAttendance", updated.id, updated.toFirestoreMap())
          updated
        } else it
      }
    } else {
      val newRecord = DailyAttendanceRecord(
        id = "att_${System.currentTimeMillis()}",
        workshopId = resolveActiveWorkshopId(emp?.workshopId),
        employeeId = employeeId,
        employeeName = empName,
        role = empRole,
        date = today,
        checkInTime = checkIn ?: SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date()),
        status = status,
        shift = shift,
        notes = notes
      )
      _dailyAttendance.value = listOf(newRecord) + _dailyAttendance.value
      persistDoc("dailyAttendance", newRecord.id, newRecord.toFirestoreMap())
    }

    // Sync attendance state to HRMS Staff Directory employee status
    _workshopEmployees.value = _workshopEmployees.value.map { staff ->
      if (staff.id == employeeId) {
        val updatedStaff = when (status) {
          AttendanceStatus.ABSENT -> staff.copy(status = EmployeeWorkStatus.OFF_DUTY, currentBay = null)
          AttendanceStatus.ON_LEAVE -> staff.copy(status = EmployeeWorkStatus.ON_LEAVE, currentBay = null)
          AttendanceStatus.PRESENT, AttendanceStatus.LATE, AttendanceStatus.HALF_DAY -> {
            val keepStatus = if (staff.status == EmployeeWorkStatus.IN_BAY && !staff.currentBay.isNullOrBlank()) {
              EmployeeWorkStatus.IN_BAY
            } else {
              EmployeeWorkStatus.ON_DUTY
            }
            staff.copy(status = keepStatus)
          }
        }
        persistDoc("workshopEmployees", updatedStaff.id, updatedStaff.toFirestoreMap())
        updatedStaff
      } else staff
    }
  }

  fun submitLeaveApplication(application: LeaveApplication) {
    val resolved = application.copy(workshopId = resolveActiveWorkshopId(application.workshopId))
    _leaveApplications.value = listOf(resolved) + _leaveApplications.value
    persistDoc("leaveApplications", resolved.id, resolved.toFirestoreMap())
  }

  fun reviewLeaveApplication(
    applicationId: String,
    status: ApprovalStatus,
    reviewedBy: String = "Manager",
    reviewReason: String? = null
  ) {
    val app = _leaveApplications.value.find { it.id == applicationId } ?: return
    var updatedBalance = app.leaveBalanceRemaining

    // Deduct leave balance and sync employee status to ON_LEAVE if approved
    if (status == ApprovalStatus.APPROVED) {
      _workshopEmployees.value = _workshopEmployees.value.map { emp ->
        if (emp.id == app.employeeId) {
          updatedBalance = (emp.leaveBalance - 1).coerceAtLeast(0)
          val updatedEmp = emp.copy(
            leaveBalance = updatedBalance,
            status = EmployeeWorkStatus.ON_LEAVE,
            currentBay = null
          )
          persistDoc("workshopEmployees", updatedEmp.id, updatedEmp.toFirestoreMap())
          updatedEmp
        } else emp
      }
      markAttendance(
        employeeId = app.employeeId,
        status = AttendanceStatus.ON_LEAVE,
        checkIn = "On Leave",
        notes = "${app.leaveType}: ${app.reason}"
      )
    }

    _leaveApplications.value = _leaveApplications.value.map {
      if (it.id == applicationId) {
        val updated = it.copy(
          status = status,
          reviewedBy = reviewedBy,
          reviewReason = reviewReason,
          leaveBalanceRemaining = updatedBalance
        )
        persistDoc("leaveApplications", updated.id, updated.toFirestoreMap())
        updated
      } else it
    }

    recordAuditEvent(
      AuditEvent(
        who = reviewedBy,
        action = if (status == ApprovalStatus.APPROVED) "LEAVE_APPROVED" else "LEAVE_REJECTED",
        entityType = "LeaveApplication",
        entityId = applicationId,
        reason = "${status.display} leave for ${app.employeeName} (${app.leaveType}). Note: ${reviewReason ?: "None"}",
        workshopId = app.workshopId
      )
    )
  }

  // Workshop-scoped operations and sequence counters

  fun observeWorkshopCustomers(workshopId: String): Flow<List<WorkshopCustomer>> {
    return _workshopCustomers.map { list -> list.filter { it.workshopId == workshopId } }
  }

  fun observeWorkshopJobCards(workshopId: String): Flow<List<JobCard>> {
    return _jobCards.map { list -> list.filter { it.workshopId == workshopId } }
  }

  fun observeWorkshopInventory(workshopId: String): Flow<List<SparePartInventoryItem>> {
    return _inventoryItems.map { list -> list.filter { it.workshopId == workshopId } }
  }

  fun observeWorkshopExpenses(workshopId: String): Flow<List<WorkshopExpense>> {
    return _workshopExpenses.map { list -> list.filter { it.workshopId == workshopId } }
  }

  fun observeWorkshopEmployees(workshopId: String): Flow<List<WorkshopEmployee>> {
    return _workshopEmployees.map { list -> list.filter { it.workshopId == workshopId } }
  }

  fun observeEstimates(jobCardId: String): Flow<List<Estimate>> {
    return _estimates.map { list -> list.filter { it.jobCardId == jobCardId } }
  }

  fun observePayments(invoiceId: String): Flow<List<Payment>> {
    return _payments.map { list -> list.filter { it.invoiceId == invoiceId } }
  }

  fun observeStockMovements(partId: String): Flow<List<StockMovement>> {
    return _stockMovements.map { list -> list.filter { it.partId == partId } }
  }

  fun observeSuppliers(workshopId: String): Flow<List<Supplier>> {
    return _suppliers.map { list -> list.filter { it.workshopId == workshopId } }
  }

  fun observePurchaseOrders(workshopId: String): Flow<List<PurchaseOrder>> {
    return _purchaseOrders.map { list -> list.filter { it.workshopId == workshopId } }
  }

  fun observeGoodsReceipts(workshopId: String): Flow<List<GoodsReceipt>> {
    return _goodsReceipts.map { list -> list.filter { it.workshopId == workshopId } }
  }

  fun observeSupplierPayments(workshopId: String): Flow<List<SupplierPayment>> {
    return _supplierPayments.map { list -> list.filter { it.workshopId == workshopId } }
  }

  fun observeAuditEvents(entityId: String? = null): Flow<List<AuditEvent>> {
    return _auditEvents.map { list ->
      if (entityId.isNullOrBlank()) list else list.filter { it.entityId == entityId }
    }
  }

  fun observeOdometerReadings(vehicleId: String): Flow<List<OdometerReading>> {
    return _odometerReadings.map { list -> list.filter { it.vehicleId == vehicleId } }
  }

  fun observeVehiclesForCustomer(customerId: String): Flow<List<Vehicle>> {
    return _vehicles.map { list -> list.filter { it.customerId == customerId } }
  }

  // Sequential reference counters

  suspend fun generateJobCardNumber(workshopId: String): String {
    val year = SimpleDateFormat("yyyy", Locale.getDefault()).format(Date())
    val db = firestoreDb
    if (db != null) {
      try {
        val counterRef = db.collection("workshops").document(workshopId)
          .collection("counters").document("jobCards_$year")
        val seq = db.runTransaction { tx ->
          val snapshot = tx.get(counterRef)
          val current = (snapshot.getLong("current") ?: 0L) + 1L
          tx.set(counterRef, mapOf("current" to current), SetOptions.merge())
          current
        }.await()
        return "JC-$year-%04d".format(seq)
      } catch (e: Exception) {
        Log.w(TAG, "Falling back to local counter for JobCard: ${e.message}")
      }
    }
    val count = _jobCards.value.count { it.workshopId == workshopId } + 1
    return "JC-$year-%04d".format(count)
  }

  suspend fun generateInvoiceNumber(workshopId: String): String {
    val cal = Calendar.getInstance()
    val month = cal.get(Calendar.MONTH) // 0-indexed, April is 3
    val startYear = if (month >= Calendar.APRIL) cal.get(Calendar.YEAR) else cal.get(Calendar.YEAR) - 1
    val endYear = (startYear + 1) % 100
    val fyStr = "%04d-%02d".format(startYear, endYear)
    val db = firestoreDb
    if (db != null) {
      try {
        val counterRef = db.collection("workshops").document(workshopId)
          .collection("counters").document("invoices_$fyStr")
        val seq = db.runTransaction { tx ->
          val snapshot = tx.get(counterRef)
          val current = (snapshot.getLong("current") ?: 0L) + 1L
          tx.set(counterRef, mapOf("current" to current), SetOptions.merge())
          current
        }.await()
        return "INV-$fyStr-%04d".format(seq)
      } catch (e: Exception) {
        Log.w(TAG, "Falling back to local counter for Invoice: ${e.message}")
      }
    }
    val count = _bookings.value.count { it.workshopId == workshopId && it.invoice != null } + 1
    return "INV-$fyStr-%04d".format(count)
  }

  suspend fun generatePurchaseOrderNumber(workshopId: String): String {
    val db = firestoreDb
    if (db != null) {
      try {
        val counterRef = db.collection("workshops").document(workshopId)
          .collection("counters").document("purchaseOrders")
        val seq = db.runTransaction { tx ->
          val snapshot = tx.get(counterRef)
          val current = (snapshot.getLong("current") ?: 0L) + 1L
          tx.set(counterRef, mapOf("current" to current), SetOptions.merge())
          current
        }.await()
        return "PO-%04d".format(seq)
      } catch (e: Exception) {
        Log.w(TAG, "Falling back to local counter for PO: ${e.message}")
      }
    }
    val count = _purchaseOrders.value.count { it.workshopId == workshopId } + 1
    return "PO-%04d".format(count)
  }

  // Audit event logging

  fun recordAuditEvent(event: AuditEvent) {
    val stamped = event.copy(
      id = event.id.ifBlank { "audit_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}" },
      workshopId = event.workshopId.ifBlank { _partnerWorkshopId.value.ifBlank { "ws_1" } }
    )
    _auditEvents.value = listOf(stamped) + _auditEvents.value
    persistDoc("auditEvents", stamped.id, stamped.toFirestoreMap(), merge = false)
  }

  // Estimates, invoices, stock, and supplier operations

  data class EstimateCalculatedResult(
    val partsTotal: Int,
    val labourTotal: Int,
    val discount: Int,
    val subtotal: Int,
    val cgst: Int,
    val sgst: Int,
    val igst: Int,
    val gstAmount: Int,
    val grandTotal: Int
  )

  fun calculateEstimateTotals(
    labourItems: List<JobCardLaborItem>,
    partItems: List<JobCardPartItem>,
    discount: Int = 0,
    isInterstate: Boolean = false
  ): EstimateCalculatedResult {
    val partsSum = partItems.sumOf { it.totalPrice }
    val labourSum = labourItems.sumOf { it.charge }
    val sub = (partsSum + labourSum - discount).coerceAtLeast(0)
    val gstRate = 0.18
    val gstTotal = (sub * gstRate).toInt()
    val cgst = if (isInterstate) 0 else gstTotal / 2
    val sgst = if (isInterstate) 0 else gstTotal / 2
    val igst = if (isInterstate) gstTotal else 0
    return EstimateCalculatedResult(
      partsTotal = partsSum,
      labourTotal = labourSum,
      discount = discount,
      subtotal = sub,
      cgst = cgst,
      sgst = sgst,
      igst = igst,
      gstAmount = gstTotal,
      grandTotal = sub + gstTotal
    )
  }

  fun saveEstimate(estimate: Estimate, who: String = "Service Advisor") {
    val existing = _estimates.value.find { it.id == estimate.id }
    val jc = _jobCards.value.find { it.id == estimate.jobCardId }
    // If editing after sending, increment version +1 & stamp workshopId/customerId
    val baseEstimate = if (existing != null && existing.status != EstimateStatus.DRAFT && existing.status != estimate.status) {
      estimate.copy(version = existing.version + 1)
    } else {
      estimate
    }
    val finalEstimate = baseEstimate.copy(
      workshopId = baseEstimate.workshopId.ifBlank { jc?.workshopId ?: _partnerWorkshopId.value.ifBlank { "ws_1" } },
      customerId = baseEstimate.customerId.ifBlank { jc?.customerId ?: "" }
    )

    if (existing != null) {
      _estimates.value = _estimates.value.map { if (it.id == finalEstimate.id) finalEstimate else it }
    } else {
      _estimates.value = listOf(finalEstimate) + _estimates.value
    }

    // Sync to Job Card
    if (jc != null) {
      when (finalEstimate.status) {
        EstimateStatus.SENT -> {
          _jobCards.value = _jobCards.value.map {
            if (it.id == jc.id) it.copy(
              approvalStatus = JobCardApprovalStatus.PENDING_CUSTOMER,
              stage = JobCardStage.AWAITING_CUSTOMER_APPROVAL
            ) else it
          }
          // Notify Customer
          addNotification(
            AppNotification(
              id = "notif_est_sent_${System.currentTimeMillis()}",
              recipientUserId = jc.customerId.ifBlank { null },
              recipientRole = UserRole.CUSTOMER,
              workshopId = jc.workshopId,
              title = "Estimate v${finalEstimate.version} Awaiting Approval",
              message = "Detailed estimate for ${jc.vehicleMakeModel} is ready (₹${finalEstimate.calculatedTotal}). Please approve to start bay operations.",
              type = "ESTIMATE",
              timestamp = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date())
            )
          )
        }
        EstimateStatus.APPROVED -> {
          _jobCards.value = _jobCards.value.map {
            if (it.id == jc.id) it.copy(
              approvalStatus = JobCardApprovalStatus.APPROVED,
              stage = JobCardStage.APPROVED,
              partsUsed = if (finalEstimate.partItems.isNotEmpty()) finalEstimate.partItems else it.partsUsed,
              laborItems = if (finalEstimate.labourItems.isNotEmpty()) finalEstimate.labourItems else it.laborItems,
              totalEstimatedCost = finalEstimate.calculatedTotal
            ) else it
          }
          addNotification(
            AppNotification(
              id = "notif_est_appr_${System.currentTimeMillis()}",
              recipientRole = UserRole.WORKSHOP_PARTNER,
              workshopId = jc.workshopId,
              title = "Estimate Approved ✓",
              message = "Estimate v${finalEstimate.version} approved by ${finalEstimate.approvedBy ?: who}. Amount: ₹${finalEstimate.approvedAmount.takeIf { it > 0 } ?: finalEstimate.calculatedTotal}.",
              type = "ESTIMATE",
              timestamp = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date())
            )
          )
        }
        EstimateStatus.REJECTED -> {
          _jobCards.value = _jobCards.value.map {
            if (it.id == jc.id) it.copy(
              approvalStatus = JobCardApprovalStatus.REJECTED,
              stage = JobCardStage.REJECTED
            ) else it
          }
        }
        else -> {}
      }
    }

    persistDoc("estimates", finalEstimate.id, finalEstimate.toFirestoreMap())
    if (jc != null) {
      val updatedJc = _jobCards.value.find { it.id == jc.id }
      if (updatedJc != null) {
        persistDoc("jobCards", updatedJc.id, updatedJc.toFirestoreMap())
      }
    }

    recordAuditEvent(
      AuditEvent(
        who = who,
        action = if (existing == null) "ESTIMATE_CREATED" else "ESTIMATE_UPDATED",
        entityType = "Estimate",
        entityId = finalEstimate.id,
        reason = "Version ${finalEstimate.version} ${finalEstimate.status.displayName} - Amount ₹${finalEstimate.calculatedTotal}",
        at = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date()),
        workshopId = finalEstimate.workshopId
      )
    )
  }

  fun generateInvoiceFromJobCard(
    jobCardId: String,
    customerGstin: String = "",
    isInterstate: Boolean = false,
    who: String = "Accountant"
  ): Invoice? {
    val jc = _jobCards.value.find { it.id == jobCardId } ?: return null
    val workshop = _workshops.value.find { it.id == jc.workshopId }
    val approvedEst = _estimates.value.find { it.jobCardId == jobCardId && it.status == EstimateStatus.APPROVED }

    val partsList = if (approvedEst != null && approvedEst.partItems.isNotEmpty()) approvedEst.partItems else jc.partsUsed
    val labourList = if (approvedEst != null && approvedEst.labourItems.isNotEmpty()) approvedEst.labourItems else jc.laborItems

    val invoiceItems = mutableListOf<InvoiceItemDetail>()
    partsList.forEach { p ->
      invoiceItems.add(
        InvoiceItemDetail(
          itemId = p.partId,
          description = p.partName,
          quantity = p.quantity.toDouble(),
          unitPrice = p.unitPrice,
          total = p.totalPrice,
          itemType = "PART",
          hsnSac = p.hsnSac,
          gstRate = p.gstRate
        )
      )
    }
    labourList.forEach { l ->
      invoiceItems.add(
        InvoiceItemDetail(
          itemId = "labour_${invoiceItems.size}",
          description = l.description,
          quantity = l.hours,
          unitPrice = l.charge,
          total = l.charge,
          itemType = "LABOUR",
          hsnSac = l.hsnSac,
          gstRate = l.gstRate
        )
      )
    }

    val partsTotal = invoiceItems.filter { it.itemType == "PART" }.sumOf { it.total }
    val labourTotal = invoiceItems.filter { it.itemType == "LABOUR" }.sumOf { it.total }
    val discountTotal = approvedEst?.discount ?: 0
    val subtotal = (partsTotal + labourTotal - discountTotal).coerceAtLeast(0)
    val gstAmount = (subtotal * 0.18).toInt()
    val cgst = if (isInterstate) 0 else gstAmount / 2
    val sgst = if (isInterstate) 0 else gstAmount / 2
    val igst = if (isInterstate) gstAmount else 0
    val grandTotal = subtotal + gstAmount

    val invNumber = "INV-${System.currentTimeMillis().toString().takeLast(6)}"
    val now = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date())

    val existingPayments = _payments.value.filter { it.invoiceId == invNumber }
    val paidAmount = existingPayments.sumOf { it.amount }
    val isPaid = paidAmount >= grandTotal

    val invoice = Invoice(
      invoiceNumber = invNumber,
      date = now,
      partsTotal = partsTotal,
      labourTotal = labourTotal,
      discountTotal = discountTotal,
      gstAmount = gstAmount,
      grandTotal = grandTotal,
      paymentMode = if (isPaid) "Paid" else "Pending",
      isPaid = isPaid,
      jobCardId = jc.id,
      customerId = jc.customerId,
      items = invoiceItems,
      subtotal = subtotal,
      discount = discountTotal,
      cgst = cgst,
      sgst = sgst,
      igst = igst,
      total = grandTotal,
      status = if (isPaid) InvoiceStatus.ISSUED else InvoiceStatus.DRAFT,
      issuedAt = now,
      workshopGstin = if (workshop?.isGstUnregistered == true) "UNREGISTERED" else (workshop?.gstNumber?.takeIf { it.isNotBlank() } ?: "PENDING_VERIFICATION"),
      customerGstin = customerGstin,
      paidAmount = paidAmount,
      workshopId = jc.workshopId
    )

    // Save invoice to bookings if linked & persist updated booking
    if (jc.bookingId != null) {
      _bookings.value = _bookings.value.map { b ->
        if (b.id == jc.bookingId) {
          val updatedBooking = b.copy(invoice = invoice)
          persistDoc("bookings", updatedBooking.id, updatedBooking.toFirestoreMap())
          updatedBooking
        } else b
      }
    }

    _jobCards.value = _jobCards.value.map {
      if (it.id == jobCardId) {
        val updatedJc = it.copy(
          paymentStatus = if (isPaid) JobCardPaymentStatus.PAID else if (paidAmount > 0) JobCardPaymentStatus.PARTIAL else JobCardPaymentStatus.PENDING
        )
        persistDoc("jobCards", updatedJc.id, updatedJc.toFirestoreMap())
        updatedJc
      } else it
    }

    persistDoc("invoices", invoice.invoiceNumber, invoice.toFirestoreMap())

    recordAuditEvent(
      AuditEvent(
        who = who,
        action = "INVOICE_GENERATED",
        entityType = "Invoice",
        entityId = invNumber,
        reason = "Grand Total ₹$grandTotal for Job Card #${jc.jobCardNumber}",
        at = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date()),
        workshopId = jc.workshopId
      )
    )

    return invoice
  }

  fun recordPayment(
    payment: Payment,
    who: String = "Cashier",
    userRole: UserRole = UserRole.WORKSHOP_PARTNER,
    reason: String = ""
  ): String? {
    // 1. Idempotency Key check: ignore second submission with same key
    if (payment.idempotencyKey.isNotBlank()) {
      val duplicate = _payments.value.find { it.idempotencyKey == payment.idempotencyKey }
      if (duplicate != null) {
        return null // Successfully deduplicated without error
      }
    }

    // 2. Refund / Credit Note permission check: strictly Owner/Manager only
    if (payment.type == PaymentType.REFUND || payment.type == PaymentType.CREDIT_NOTE) {
      if (!WorkshopRolePermissionManager.canIssueRefunds(_activeStaffRole.value) &&
          userRole != UserRole.WORKSHOP_PARTNER && userRole != UserRole.ADMIN) {
        return "Refunds and Credit Notes require Owner/Manager role."
      }
      if (reason.isBlank() && payment.notes.isBlank()) {
        return "Reason is strictly mandatory for Refunds and Credit Notes."
      }
    }

    // 3. Overpayment protection check
    val targetBooking = _bookings.value.find { it.invoice?.invoiceNumber == payment.invoiceId }
    val invoice = targetBooking?.invoice

    if (invoice != null && payment.type != PaymentType.REFUND && payment.type != PaymentType.CREDIT_NOTE) {
      if (payment.amount > invoice.balanceAmount) {
        return "Overpayment blocked! Amount ₹${payment.amount} exceeds invoice balance ₹${invoice.balanceAmount}."
      }
    }

    val resolvedWsId = payment.workshopId.ifBlank {
      targetBooking?.workshopId ?: invoice?.workshopId ?: _partnerWorkshopId.value.ifBlank { "ws_1" }
    }
    val resolvedCustId = payment.customerId.ifBlank {
      targetBooking?.customerId ?: invoice?.customerId ?: ""
    }
    val finalPayment = payment.copy(
      id = payment.id.ifBlank { "pay_${System.currentTimeMillis()}" },
      workshopId = resolvedWsId,
      customerId = resolvedCustId
    )
    _payments.value = listOf(finalPayment) + _payments.value

    // Update invoice balance and isPaid
    if (invoice != null) {
      val newPaidAmount = if (finalPayment.type == PaymentType.REFUND) {
        (invoice.paidAmount - finalPayment.amount).coerceAtLeast(0)
      } else {
        invoice.paidAmount + finalPayment.amount
      }
      val isFullyPaid = newPaidAmount >= invoice.grandTotal
      val updatedInvoice = invoice.copy(
        paidAmount = newPaidAmount,
        isPaid = isFullyPaid,
        status = if (isFullyPaid) InvoiceStatus.ISSUED else InvoiceStatus.DRAFT,
        workshopId = invoice.workshopId.ifBlank { resolvedWsId },
        customerId = invoice.customerId.ifBlank { resolvedCustId }
      )
      _bookings.value = _bookings.value.map { b ->
        if (b.invoice?.invoiceNumber == invoice.invoiceNumber) {
          val updatedBooking = b.copy(
            invoice = updatedInvoice,
            isPaid = isFullyPaid,
            paymentMethod = finalPayment.method.displayName
          )
          persistDoc("bookings", updatedBooking.id, updatedBooking.toFirestoreMap())
          updatedBooking
        } else b
      }
      persistDoc("invoices", updatedInvoice.invoiceNumber, updatedInvoice.toFirestoreMap())

      if (invoice.jobCardId.isNotBlank()) {
        _jobCards.value = _jobCards.value.map { jc ->
          if (jc.id == invoice.jobCardId) {
            val updatedJc = jc.copy(
              paymentStatus = if (isFullyPaid) JobCardPaymentStatus.PAID else if (newPaidAmount > 0) JobCardPaymentStatus.PARTIAL else JobCardPaymentStatus.PENDING
            )
            persistDoc("jobCards", updatedJc.id, updatedJc.toFirestoreMap())
            updatedJc
          } else jc
        }
      }
    }

    persistDoc("payments", finalPayment.id, finalPayment.toFirestoreMap())

    recordAuditEvent(
      AuditEvent(
        who = who,
        action = if (payment.type == PaymentType.REFUND) "REFUND" else "PAYMENT_RECEIVED",
        entityType = "Payment",
        entityId = finalPayment.id,
        reason = "Amount ₹${payment.amount} via ${payment.method.displayName} (${payment.type.displayName})${if (reason.isNotBlank()) " - $reason" else ""}",
        at = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date()),
        workshopId = resolvedWsId
      )
    )
    return null // Success, no error
  }

  fun recordStockMovement(movement: StockMovement, who: String = "Inventory Manager") {
    val currentPart = _inventoryItems.value.firstOrNull { it.id == movement.partId }
    val resolvedWsId = currentPart?.workshopId
      ?: movement.workshopId.ifBlank { _partnerWorkshopId.value.ifBlank { "ws_1" } }

    // Stock adjustments strictly Owner/Manager only
    if (movement.type == StockMovementType.ADJUSTMENT && !WorkshopRolePermissionManager.canAdjustStock(_activeStaffRole.value)) {
      val now = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date())
      recordAuditEvent(
        AuditEvent(
          who = who,
          action = "PERMISSION_DENIED",
          entityType = "SparePartInventoryItem",
          entityId = movement.partId,
          reason = "Unauthorized stock adjustment attempt by ${_activeStaffRole.value.displayName} (Only Owner/Manager can perform stock adjustments)",
          at = now,
          workshopId = resolvedWsId
        )
      )
      return
    }

    val previousQty = currentPart?.stockQuantity ?: 0
    val delta = movement.qty * movement.type.multiplier
    val newQty = (previousQty + delta).coerceAtLeast(0)
    val now = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date())
    val enriched = movement.copy(
      previousQty = previousQty,
      newQty = newQty,
      doneBy = if (movement.doneBy.isNotBlank()) movement.doneBy else who,
      at = if (movement.at.isNotBlank()) movement.at else now,
      workshopId = resolvedWsId
    )
    _stockMovements.value = listOf(enriched) + _stockMovements.value
    // Deduct/add in inventory stockQuantity
    adjustInventoryStock(movement.partId, delta, who, movement.reason)
    persistDoc("stockMovements", enriched.id, enriched.toFirestoreMap(), merge = false)
    recordAuditEvent(
      AuditEvent(
        who = who,
        action = "STOCK_MOVEMENT",
        entityType = "SparePartInventoryItem",
        entityId = movement.partId,
        reason = "${movement.type.displayName}: ${movement.qty} qty (${movement.reason}). Qty changed from $previousQty to $newQty",
        at = now,
        workshopId = resolvedWsId
      )
    )
  }

  fun recordOdometerReading(reading: OdometerReading) {
    val currentUid = firebaseAuth?.currentUser?.uid ?: _authSession.value.currentUser?.id ?: ""
    val matchingVehicle = _vehicles.value.find { it.id == reading.vehicleId }
    val stamped = reading.copy(
      customerId = reading.customerId.ifBlank { matchingVehicle?.customerId?.ifBlank { matchingVehicle.userId } ?: currentUid },
      workshopId = reading.workshopId.ifBlank { _partnerWorkshopId.value.ifBlank { "ws_1" } }
    )
    _odometerReadings.value = listOf(stamped) + _odometerReadings.value
    val isAdmin = _authSession.value.currentUser?.role == UserRole.ADMIN
    // Update Vehicle's odometerKm
    _vehicles.value = _vehicles.value.map { v ->
      if (v.id == stamped.vehicleId) {
        val updatedVehicle = v.copy(
          odometerKm = stamped.km,
          odometerUpdatedAt = stamped.recordedAt
        )
        if (isAdmin || updatedVehicle.userId == currentUid) {
          persistDoc("vehicles", updatedVehicle.id, updatedVehicle.toFirestoreMap(updatedVehicle.userId.ifBlank { currentUid }))
        }
        updatedVehicle
      } else v
    }
    persistDoc("odometerReadings", stamped.id, stamped.toFirestoreMap())
  }

  fun addSupplier(supplier: Supplier) {
    val resolved = supplier.copy(workshopId = resolveActiveWorkshopId(supplier.workshopId))
    _suppliers.value = listOf(resolved) + _suppliers.value
    persistDoc("suppliers", resolved.id, resolved.toFirestoreMap())
  }

  fun updateSupplier(supplier: Supplier) {
    val resolved = supplier.copy(workshopId = resolveActiveWorkshopId(supplier.workshopId))
    _suppliers.value = _suppliers.value.map { if (it.id == resolved.id) resolved else it }
    persistDoc("suppliers", resolved.id, resolved.toFirestoreMap())
  }

  fun deleteSupplier(supplierId: String) {
    _suppliers.value = _suppliers.value.filterNot { it.id == supplierId }
    deleteDoc("suppliers", supplierId)
  }

  fun createPurchaseOrder(po: PurchaseOrder) {
    val resolved = po.copy(workshopId = resolveActiveWorkshopId(po.workshopId))
    _purchaseOrders.value = listOf(resolved) + _purchaseOrders.value
    persistDoc("purchaseOrders", resolved.id, resolved.toFirestoreMap())
    recordAuditEvent(
      AuditEvent(
        who = resolved.createdBy.ifBlank { "Store Manager" },
        action = "PO_CREATED",
        entityType = "PurchaseOrder",
        entityId = resolved.id,
        reason = "Created PO ${resolved.poNumber} for ${resolved.supplierName} with ${resolved.items.size} items (₹${resolved.totalAmount})",
        at = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date()),
        workshopId = resolved.workshopId
      )
    )
  }

  fun updatePurchaseOrder(po: PurchaseOrder) {
    val resolved = po.copy(workshopId = resolveActiveWorkshopId(po.workshopId))
    _purchaseOrders.value = _purchaseOrders.value.map { if (it.id == resolved.id) resolved else it }
    persistDoc("purchaseOrders", resolved.id, resolved.toFirestoreMap())
  }

  fun deletePurchaseOrder(poId: String) {
    _purchaseOrders.value = _purchaseOrders.value.filterNot { it.id == poId }
    deleteDoc("purchaseOrders", poId)
  }

  fun recordGoodsReceipt(grn: GoodsReceipt, who: String = "Store Keeper", invoiceNumber: String = "", invoiceAmount: Int = 0) {
    val resolvedGrn = grn.copy(workshopId = resolveActiveWorkshopId(grn.workshopId))
    @Suppress("NAME_SHADOWING")
    val grn = resolvedGrn
    _goodsReceipts.value = listOf(grn) + _goodsReceipts.value
    val now = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date())
    // Update PO items and status (partial allowed)
    _purchaseOrders.value = _purchaseOrders.value.map { po ->
      if (po.id == grn.purchaseOrderId) {
        val updatedItems = po.items.map { poItem ->
          val recItem = grn.itemsReceived.firstOrNull { it.partId == poItem.partId }
          if (recItem != null) {
            poItem.copy(receivedQuantity = poItem.receivedQuantity + recItem.receivedQuantity)
          } else poItem
        }
        val allFulfilled = updatedItems.isNotEmpty() && updatedItems.all { it.receivedQuantity >= it.orderQuantity }
        val partiallyFulfilled = updatedItems.any { it.receivedQuantity > 0 }
        val newStatus = when {
          allFulfilled -> PurchaseOrderStatus.RECEIVED
          partiallyFulfilled -> PurchaseOrderStatus.PARTIALLY_RECEIVED
          else -> po.status
        }
        val updatedPo = po.copy(items = updatedItems, status = newStatus)
        persistDoc("purchaseOrders", updatedPo.id, updatedPo.toFirestoreMap())
        updatedPo
      } else po
    }
    // Update stock in inventory: stock increases ONLY on goods receipt!
    grn.itemsReceived.forEach { item ->
      if (item.receivedQuantity > 0) {
        recordStockMovement(
          StockMovement(
            id = "sm_${System.currentTimeMillis()}_${item.partId}",
            partId = item.partId,
            type = StockMovementType.PURCHASE,
            qty = item.receivedQuantity,
            reason = "Received against GRN ${grn.grnNumber} (PO: ${grn.purchaseOrderId})",
            purchaseId = grn.purchaseOrderId,
            doneBy = who,
            at = now,
            referenceNumber = grn.grnNumber,
            workshopId = grn.workshopId
          ),
          who = who
        )
      }
    }
    // Record bill on supplier if invoice amount is provided
    val billAmt = if (invoiceAmount > 0) invoiceAmount else grn.invoiceAmount
    val invNum = if (invoiceNumber.isNotBlank()) invoiceNumber else grn.invoiceNumber
    if (billAmt > 0) {
      recordSupplierBill(
        supplierId = grn.supplierId,
        invoiceNumber = invNum.ifBlank { "BILL-${grn.grnNumber}" },
        billAmount = billAmt,
        notes = "Auto-billed from Goods Receipt ${grn.grnNumber}",
        who = who,
        workshopId = grn.workshopId
      )
    }
    persistDoc("goodsReceipts", grn.id, grn.toFirestoreMap())
  }

  fun recordSupplierBill(
    supplierId: String,
    invoiceNumber: String,
    billAmount: Int,
    notes: String = "",
    who: String = "Accounts",
    workshopId: String = ""
  ) {
    var resolvedWsId = workshopId.ifBlank { _partnerWorkshopId.value.ifBlank { "ws_1" } }
    _suppliers.value = _suppliers.value.map { s ->
      if (s.id == supplierId) {
        val updated = s.copy(balancePayable = s.balancePayable + billAmount)
        resolvedWsId = updated.workshopId
        persistDoc("suppliers", updated.id, updated.toFirestoreMap())
        updated
      } else s
    }
    recordAuditEvent(
      AuditEvent(
        who = who,
        action = "SUPPLIER_BILL",
        entityType = "Supplier",
        entityId = supplierId,
        reason = "Recorded Supplier Bill $invoiceNumber for ₹$billAmount ($notes)",
        at = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date()),
        workshopId = resolvedWsId
      )
    )
  }

  fun recordPurchaseReturn(
    supplierId: String,
    partId: String,
    returnQty: Int,
    reason: String,
    who: String = "Inventory Manager"
  ) {
    val part = _inventoryItems.value.firstOrNull { it.id == partId } ?: return
    val returnAmount = (returnQty * part.purchasePrice).toInt()
    val now = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date())
    val movement = StockMovement(
      id = "sm_ret_${System.currentTimeMillis()}",
      partId = partId,
      type = StockMovementType.PURCHASE_RETURN,
      qty = returnQty,
      reason = "Purchase Return to ${part.supplierName}: $reason",
      doneBy = who,
      at = now,
      workshopId = part.workshopId
    )
    recordStockMovement(movement, who)
    // Reduce supplier balance payable
    _suppliers.value = _suppliers.value.map { s ->
      if (s.id == supplierId) {
        val updated = s.copy(balancePayable = (s.balancePayable - returnAmount).coerceAtLeast(0))
        persistDoc("suppliers", updated.id, updated.toFirestoreMap())
        updated
      } else s
    }
    recordAuditEvent(
      AuditEvent(
        who = who,
        action = "PURCHASE_RETURN",
        entityType = "Supplier",
        entityId = supplierId,
        reason = "Returned $returnQty ${part.unit} of ${part.name} (Credit ₹$returnAmount). Reason: $reason",
        at = now,
        workshopId = part.workshopId
      )
    )
  }

  fun recordSupplierPayment(sp: SupplierPayment, who: String = "Accounts") {
    val resolvedSp = sp.copy(workshopId = resolveActiveWorkshopId(sp.workshopId))
    @Suppress("NAME_SHADOWING")
    val sp = resolvedSp
    _supplierPayments.value = listOf(sp) + _supplierPayments.value
    // Deduct from supplier balance
    _suppliers.value = _suppliers.value.map { s ->
      if (s.id == sp.supplierId) {
        val updated = s.copy(balancePayable = (s.balancePayable - sp.amount).coerceAtLeast(0))
        persistDoc("suppliers", updated.id, updated.toFirestoreMap())
        updated
      } else s
    }
    persistDoc("supplierPayments", sp.id, sp.toFirestoreMap())
    recordAuditEvent(
      AuditEvent(
        who = who,
        action = "SUPPLIER_PAYMENT",
        entityType = "Supplier",
        entityId = sp.supplierId,
        reason = "Paid ₹${sp.amount} via ${sp.method.displayName}",
        at = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date()),
        workshopId = sp.workshopId
      )
    )
  }

  fun cancelInvoice(invoiceNumber: String, reason: String, who: String = "Workshop Manager") {
    var resolvedWsId = _partnerWorkshopId.value.ifBlank { "ws_1" }
    _bookings.value = _bookings.value.map { b ->
      if (b.invoice?.invoiceNumber == invoiceNumber) {
        resolvedWsId = b.workshopId
        val updatedInv = b.invoice.copy(
          status = InvoiceStatus.CANCELLED,
          workshopId = b.invoice.workshopId.ifBlank { b.workshopId },
          customerId = b.invoice.customerId.ifBlank { b.customerId }
        )
        val updatedBooking = b.copy(invoice = updatedInv)
        persistDoc("bookings", updatedBooking.id, updatedBooking.toFirestoreMap())
        persistDoc("invoices", updatedInv.invoiceNumber, updatedInv.toFirestoreMap())
        updatedBooking
      } else b
    }
    recordAuditEvent(
      AuditEvent(
        who = who,
        action = "INVOICE_CANCEL",
        entityType = "Invoice",
        entityId = invoiceNumber,
        reason = reason,
        at = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date()),
        workshopId = resolvedWsId
      )
    )
  }

  // Seed data for workshop operations

  private fun initialWorkshopCustomers(): List<WorkshopCustomer> = listOf(
    WorkshopCustomer(
      id = "wc_1",
      workshopId = "ws_1",
      name = "Raja Prasanna",
      phone = "+919876543210",
      email = "ssraja2905@gmail.com",
      address = "12B, Gandhipuram 4th Street, Coimbatore",
      vehicles = listOf("Hyundai Creta SX(O) • TN 38 BZ 4090", "Tata Nexon EV • TN 38 CX 8891"),
      totalVisits = 6,
      totalSpend = 18450,
      loyaltyTier = LoyaltyTier.PLATINUM,
      lastVisitDate = "15 Sep 2026",
      nextDueService = "15 Dec 2026",
      notes = "Prefers Shell Fully Synthetic Oil. Requested reminder before insurance renewal.",
      customerId = "usr_cust_test_1"
    ),
    WorkshopCustomer(
      id = "wc_2",
      workshopId = "ws_1",
      name = "Karthik Subramanian",
      phone = "9443215678",
      email = "karthik.sub@gmail.com",
      address = "74, Race Course Road, Coimbatore",
      vehicles = listOf("Maruti Swift ZXI • TN 37 BK 5005"),
      totalVisits = 4,
      totalSpend = 11200,
      loyaltyTier = LoyaltyTier.GOLD,
      lastVisitDate = "28 Aug 2026",
      nextDueService = "28 Oct 2026",
      notes = "Strict about wheel alignment printout and 3D calibration."
    ),
    WorkshopCustomer(
      id = "wc_3",
      workshopId = "ws_1",
      name = "Dr. Ananya Natarajan",
      phone = "9842233445",
      email = "ananya.doc@yahoo.com",
      address = "45, Saibaba Colony, Coimbatore",
      vehicles = listOf("Toyota Innova Crysta • TN 38 AX 1122"),
      totalVisits = 8,
      totalSpend = 34500,
      loyaltyTier = LoyaltyTier.PLATINUM,
      lastVisitDate = "05 Sep 2026",
      nextDueService = "05 Nov 2026",
      notes = "High-priority customer. Needs doorstep pick-and-drop service."
    ),
    WorkshopCustomer(
      id = "wc_4",
      workshopId = "ws_1",
      name = "Vignesh Murugesan",
      phone = "9789123450",
      email = "vignesh.m@gmail.com",
      address = "18, Peelamedu, Coimbatore",
      vehicles = listOf("Kia Seltos HTX • TN 66 AB 9090"),
      totalVisits = 2,
      totalSpend = 6800,
      loyaltyTier = LoyaltyTier.SILVER,
      lastVisitDate = "10 Jul 2026",
      nextDueService = "10 Oct 2026",
      notes = "Interested in Ceramic coating package."
    )
  )

  private fun initialServiceReminderLeads(): List<ServiceReminderLead> = listOf(
    ServiceReminderLead(
      id = "srl_1",
      workshopId = "ws_1",
      customerName = "Raja Prasanna",
      customerPhone = "",
      vehicleName = "Hyundai Creta SX(O)",
      serviceType = "3D Wheel Alignment & Wheel Balancing",
      dueDate = "10 Oct 2026",
      status = ReminderLeadStatus.DUE_SOON,
      lastContactedAt = "07 Oct 2026, 11:30 AM",
      followUpNotes = "Sent WhatsApp notification. Customer confirmed bringing vehicle on Saturday."
    ),
    ServiceReminderLead(
      id = "srl_2",
      workshopId = "ws_1",
      customerName = "Vignesh Murugesan",
      customerPhone = "9789123450",
      vehicleName = "Kia Seltos HTX",
      serviceType = "10,000 KM Engine Oil & Filter Service",
      dueDate = "02 Oct 2026",
      status = ReminderLeadStatus.OVERDUE,
      lastContactedAt = "04 Oct 2026, 04:15 PM",
      followUpNotes = "Follow up call done. Promised to schedule after festival holidays."
    ),
    ServiceReminderLead(
      id = "srl_3",
      workshopId = "ws_1",
      customerName = "Dr. Ananya Natarajan",
      customerPhone = "9842233445",
      vehicleName = "Toyota Innova Crysta",
      serviceType = "Comprehensive AC Gas Recharge & Disinfection",
      dueDate = "14 Oct 2026",
      status = ReminderLeadStatus.DUE_SOON,
      lastContactedAt = null,
      followUpNotes = "Automated reminder scheduled."
    ),
    ServiceReminderLead(
      id = "srl_4",
      workshopId = "ws_1",
      customerName = "Karthik Subramanian",
      customerPhone = "9443215678",
      vehicleName = "Maruti Swift ZXI",
      serviceType = "Front Brake Pad Inspection & Rotor Polish",
      dueDate = "28 Sep 2026",
      status = ReminderLeadStatus.BOOKED,
      lastContactedAt = "29 Sep 2026, 10:00 AM",
      followUpNotes = "Booked job card JC-2026-0812."
    )
  )

  private fun initialCustomerInquiries(): List<CustomerInquiryLead> = listOf(
    CustomerInquiryLead(
      id = "inq_1",
      workshopId = "ws_1",
      customerName = "Suresh Pandian",
      customerPhone = "9944112233",
      vehicleDescription = "Mahindra Thar 4x4",
      serviceRequested = "Suspension Check & Underbody Anti-Rust Coating",
      estimatedQuote = 4500,
      leadSource = "Nandhi App",
      stage = LeadStage.NEW_INQUIRY,
      createdAt = "08 Oct 2026, 09:30 AM",
      notes = "Customer noticed creaking noise over speed breakers."
    ),
    CustomerInquiryLead(
      id = "inq_2",
      workshopId = "ws_1",
      customerName = "Bala Krishnan",
      customerPhone = "9842109876",
      vehicleDescription = "Honda City 5th Gen",
      serviceRequested = "Full Body 3-Stage Polish & Ceramic Detail",
      estimatedQuote = 8500,
      leadSource = "Walk-in",
      stage = LeadStage.QUOTATION_SENT,
      createdAt = "07 Oct 2026, 03:20 PM",
      notes = "Sent quotation with 3-year warranty option via PDF."
    ),
    CustomerInquiryLead(
      id = "inq_3",
      workshopId = "ws_1",
      customerName = "Meenakshi Sundaram",
      customerPhone = "9790456123",
      vehicleDescription = "Tata Punch",
      serviceRequested = "Clutch Hardness & 20,000 km Periodic Service",
      estimatedQuote = 5200,
      leadSource = "Google / Web",
      stage = LeadStage.FOLLOW_UP,
      createdAt = "06 Oct 2026, 11:15 AM",
      notes = "Waiting for customer confirmation on Saturday morning drop-off."
    )
  )

  private fun initialCustomerFeedbacks(): List<CustomerFeedbackRecord> = listOf(
    CustomerFeedbackRecord(
      id = "cfb_1",
      workshopId = "ws_1",
      customerName = "Raja Prasanna",
      rating = 5,
      serviceTaken = "3D Computerized Wheel Alignment",
      feedbackText = "Top-tier accuracy with digital printout. Smooth steering calibration and courteous staff.",
      status = "Appreciated",
      date = "15 Sep 2026"
    ),
    CustomerFeedbackRecord(
      id = "cfb_2",
      workshopId = "ws_1",
      customerName = "Karthik Subramanian",
      rating = 5,
      serviceTaken = "Front Brake Pad Replacement",
      feedbackText = "Genuine Bosch pads fitted right in front of me. Very transparent billing.",
      status = "Appreciated",
      date = "28 Aug 2026"
    )
  )

  private fun initialInventoryItems(): List<SparePartInventoryItem> = listOf(
    SparePartInventoryItem(
      id = "inv_1",
      workshopId = "ws_1",
      partNumber = "MOBIL-5W30-3.5L",
      name = "Mobil 1 Fully Synthetic 5W-30 (3.5L)",
      category = "Lubricants & Fluids",
      stockQuantity = 14,
      minReorderThreshold = 5,
      costPrice = 2450,
      sellingPrice = 3200,
      supplierName = "Southern Auto Spares & Lubes",
      shelfLocation = "Rack A-01 (Oils)",
      lastRestockedDate = "02 Oct 2026",
      sku = "MOBIL-5W30-3.5L",
      barcode = "8901030456123",
      brand = "Mobil 1",
      unit = "Litres",
      compatibleVehicles = listOf("Hyundai Creta", "Kia Seltos", "Maruti Grand Vitara", "Honda City"),
      purchasePrice = 2450.0,
      gstRate = 18.0,
      reorderLevel = 5,
      location = "Rack A-01 (Oils)",
      warrantyMonths = 6,
      batchOrSerial = "LOT-2026-09A"
    ),
    SparePartInventoryItem(
      id = "inv_2",
      workshopId = "ws_1",
      partNumber = "BOSCH-BP-CRETA",
      name = "Bosch Ceramic Front Brake Pads (Creta/Seltos)",
      category = "Braking System",
      stockQuantity = 4,
      minReorderThreshold = 6,
      costPrice = 1150,
      sellingPrice = 1650,
      supplierName = "Bosch Direct Distributors",
      shelfLocation = "Rack B-03 (Brakes)",
      lastRestockedDate = "24 Sep 2026",
      sku = "BOSCH-BP-CRETA",
      barcode = "8904567890123",
      brand = "Bosch",
      unit = "Sets",
      compatibleVehicles = listOf("Hyundai Creta 2020+", "Kia Seltos 2019+"),
      purchasePrice = 1150.0,
      gstRate = 18.0,
      reorderLevel = 6,
      location = "Rack B-03 (Brakes)",
      warrantyMonths = 12,
      batchOrSerial = "BS-PAD-4421"
    ),
    SparePartInventoryItem(
      id = "inv_3",
      workshopId = "ws_1",
      partNumber = "MANN-OF-HU800",
      name = "Mann-Filter OE Oil Filter Cartridge",
      category = "Filters & Plugs",
      stockQuantity = 22,
      minReorderThreshold = 8,
      costPrice = 220,
      sellingPrice = 380,
      supplierName = "Southern Auto Spares & Lubes",
      shelfLocation = "Bin 08 (Filters)",
      lastRestockedDate = "05 Oct 2026",
      sku = "MANN-OF-HU800",
      barcode = "8907890123456",
      brand = "Mann-Filter",
      unit = "Pcs",
      compatibleVehicles = listOf("BMW 3-Series", "Audi A4", "Skoda Octavia", "VW Taigun"),
      purchasePrice = 220.0,
      gstRate = 18.0,
      reorderLevel = 8,
      location = "Bin 08 (Filters)",
      warrantyMonths = 6,
      batchOrSerial = "MF-2026-88"
    ),
    SparePartInventoryItem(
      id = "inv_4",
      workshopId = "ws_1",
      partNumber = "EXIDE-DIN55-RED",
      name = "Exide Mileage 12V 55Ah Maintenance Free Battery",
      category = "Electrical & Battery",
      stockQuantity = 3,
      minReorderThreshold = 4,
      costPrice = 4800,
      sellingPrice = 5900,
      supplierName = "Exide Power Solutions Coimbatore",
      shelfLocation = "Battery Bay 02",
      lastRestockedDate = "18 Sep 2026",
      sku = "EXIDE-DIN55-RED",
      barcode = "8903216549870",
      brand = "Exide",
      unit = "Pcs",
      compatibleVehicles = listOf("Honda City", "Hyundai Verna", "Toyota Yaris", "Maruti Ciaz"),
      purchasePrice = 4800.0,
      gstRate = 28.0,
      reorderLevel = 4,
      location = "Battery Bay 02",
      warrantyMonths = 36,
      batchOrSerial = "EX-BAT-90219"
    ),
    SparePartInventoryItem(
      id = "inv_5",
      workshopId = "ws_1",
      partNumber = "CASTROL-DOT4-500ML",
      name = "Castrol Response Synthetic DOT 4 Brake Fluid",
      category = "Lubricants & Fluids",
      stockQuantity = 18,
      minReorderThreshold = 6,
      costPrice = 160,
      sellingPrice = 240,
      supplierName = "Southern Auto Spares & Lubes",
      shelfLocation = "Rack A-02",
      lastRestockedDate = "01 Oct 2026",
      sku = "CASTROL-DOT4-500ML",
      barcode = "8906549873210",
      brand = "Castrol",
      unit = "Bottles",
      compatibleVehicles = listOf("Universal All Vehicles"),
      purchasePrice = 160.0,
      gstRate = 18.0,
      reorderLevel = 6,
      location = "Rack A-02",
      warrantyMonths = 24,
      batchOrSerial = "CAS-BF-2026"
    ),
    SparePartInventoryItem(
      id = "inv_6",
      workshopId = "ws_1",
      partNumber = "3M-AC-FOAM-500",
      name = "3M Automotive AC Evaporator Foam Cleaner",
      category = "Consumables & Care",
      stockQuantity = 9,
      minReorderThreshold = 5,
      costPrice = 420,
      sellingPrice = 650,
      supplierName = "3M Auto Care Depot",
      shelfLocation = "Cabinet C-01",
      lastRestockedDate = "28 Sep 2026",
      sku = "3M-AC-FOAM-500",
      barcode = "8909876543210",
      brand = "3M",
      unit = "Cans",
      compatibleVehicles = listOf("Universal AC Cleaning"),
      purchasePrice = 420.0,
      gstRate = 18.0,
      reorderLevel = 5,
      location = "Cabinet C-01",
      warrantyMonths = 12,
      batchOrSerial = "3M-FM-502"
    )
  )

  private fun initialWorkshopBays(): List<WorkshopBay> = listOf(
    WorkshopBay(
      id = "bay_1",
      workshopId = "ws_1",
      bayNumber = 1,
      name = "Bay 1 - Quick Service & Fluids",
      isOccupied = true,
      currentJobCardNumber = "JC-2026-0812",
      currentVehicleReg = "TN 38 BZ 4090",
      assignedTechnicianName = "Muthu Kumar (Master Tech)",
      statusNote = "Draining oil & changing oil filter"
    ),
    WorkshopBay(
      id = "bay_2",
      workshopId = "ws_1",
      bayNumber = 2,
      name = "Bay 2 - Heavy Mechanical Lift",
      isOccupied = true,
      currentJobCardNumber = "JC-2026-0814",
      currentVehicleReg = "TN 37 BK 5005",
      assignedTechnicianName = "Santhosh Raj (Underchassis)",
      statusNote = "Brake rotor resurfacing & suspension check"
    ),
    WorkshopBay(
      id = "bay_3",
      workshopId = "ws_1",
      bayNumber = 3,
      name = "Bay 3 - 3D Laser Alignment & Wheel Bay",
      isOccupied = false,
      currentJobCardNumber = null,
      currentVehicleReg = null,
      assignedTechnicianName = "Karthik Raja (Alignment Tech)",
      statusNote = "Available • Calibrated & Clean"
    ),
    WorkshopBay(
      id = "bay_4",
      workshopId = "ws_1",
      bayNumber = 4,
      name = "Bay 4 - Electrical & AC Diagnostic",
      isOccupied = false,
      currentJobCardNumber = null,
      currentVehicleReg = null,
      assignedTechnicianName = "Praveen V (AC Specialist)",
      statusNote = "Available for diagnostic scanner jobs"
    ),
    WorkshopBay(
      id = "bay_5",
      workshopId = "ws_1",
      bayNumber = 5,
      name = "Bay 5 - Hydro Wash & Foam Detailing",
      isOccupied = true,
      currentJobCardNumber = "JC-2026-0810",
      currentVehicleReg = "TN 38 CX 8891",
      assignedTechnicianName = "Ramesh Babu (Detailer)",
      statusNote = "Snow foam application & interior vacuum"
    )
  )

  private fun initialJobCards(): List<JobCard> = listOf(
    JobCard(
      id = "jc_1",
      jobCardNumber = "JC-2026-0812",
      workshopId = "ws_1",
      customerName = "Raja Prasanna",
      customerPhone = "",
      vehicleRegNumber = "TN 38 BZ 4090",
      vehicleMakeModel = "Hyundai Creta SX (O) 1.5L Petrol",
      odometerKm = 24500,
      fuelLevel = "60%",
      assignedBay = "Bay 1 - Quick Service",
      assignedTechnician = "Muthu Kumar",
      stage = JobCardStage.IN_PROGRESS,
      partsUsed = listOf(
        JobCardPartItem("inv_1", "Mobil 1 Fully Synthetic 5W-30 (3.5L)", 1, 3200),
        JobCardPartItem("inv_3", "Mann-Filter OE Oil Filter Cartridge", 1, 380)
      ),
      laborItems = listOf(
        JobCardLaborItem("Engine Oil & Filter Periodic Labor", 0.75, 450),
        JobCardLaborItem("General 40-Point Health Checkup", 0.5, 300)
      ),
      customerComplaints = "Engine oil change overdue. Slight steering vibration above 80 km/h.",
      estimatedDeliveryTime = "Today, 05:30 PM",
      createdAt = "08 Oct 2026, 10:15 AM",
      totalEstimatedCost = 4330
    ),
    JobCard(
      id = "jc_2",
      jobCardNumber = "JC-2026-0814",
      workshopId = "ws_1",
      customerName = "Karthik Subramanian",
      customerPhone = "9443215678",
      vehicleRegNumber = "TN 37 BK 5005",
      vehicleMakeModel = "Maruti Swift ZXI",
      odometerKm = 42100,
      fuelLevel = "40%",
      assignedBay = "Bay 2 - Heavy Mechanical Lift",
      assignedTechnician = "Santhosh Raj",
      stage = JobCardStage.SPARES_FITTED,
      partsUsed = listOf(
        JobCardPartItem("inv_2", "Bosch Ceramic Front Brake Pads", 1, 1650),
        JobCardPartItem("inv_5", "Castrol DOT 4 Brake Fluid (500ml)", 1, 240)
      ),
      laborItems = listOf(
        JobCardLaborItem("Front Brake Pad Overhaul & Bleeding", 1.0, 550)
      ),
      customerComplaints = "Squealing sound from front wheels when braking.",
      estimatedDeliveryTime = "Today, 04:00 PM",
      createdAt = "08 Oct 2026, 09:00 AM",
      totalEstimatedCost = 2440
    )
  )

  private fun initialWorkshopExpenses(): List<WorkshopExpense> = listOf(
    WorkshopExpense(
      id = "exp_1",
      workshopId = "ws_1",
      title = "Compressor Servicing & Oil Replacement",
      category = "Maintenance",
      amount = 1850,
      date = "06 Oct 2026",
      paidBy = "Workshop Cash Ledger",
      paymentMethod = PaymentMethod.CASH,
      reference = "CASH-VOUCH-102",
      isApproved = true,
      approvalStatus = ExpenseApprovalStatus.APPROVED,
      approvedBy = "Owner"
    ),
    WorkshopExpense(
      id = "exp_2",
      workshopId = "ws_1",
      title = "Shop Electricity & 3-Phase Power Bill",
      category = "Utilities",
      amount = 4600,
      date = "03 Oct 2026",
      paidBy = "HDFC Bank Account",
      paymentMethod = PaymentMethod.BANK_TRANSFER,
      reference = "TNEB-OCT-9921",
      isApproved = true,
      approvalStatus = ExpenseApprovalStatus.APPROVED,
      approvedBy = "Owner"
    ),
    WorkshopExpense(
      id = "exp_3",
      workshopId = "ws_1",
      title = "Degreaser Drum & Microfiber Cleaning Towels",
      category = "Consumables",
      amount = 1200,
      date = "01 Oct 2026",
      paidBy = "Petty Cash",
      paymentMethod = PaymentMethod.CASH,
      reference = "PETTY-441",
      isApproved = true,
      approvalStatus = ExpenseApprovalStatus.APPROVED,
      approvedBy = "Owner"
    ),
    WorkshopExpense(
      id = "exp_4",
      workshopId = "ws_1",
      title = "Workshop Main Bay Monthly Lease",
      category = "Rent",
      amount = 35000,
      date = "01 Oct 2026",
      paidBy = "HDFC Current Account",
      paymentMethod = PaymentMethod.BANK_TRANSFER,
      reference = "NEFT-RENT-OCT26",
      isApproved = true,
      approvalStatus = ExpenseApprovalStatus.APPROVED,
      approvedBy = "Owner"
    ),
    WorkshopExpense(
      id = "exp_5",
      workshopId = "ws_1",
      title = "Technician Weekly Advance & Apprentice Stipend",
      category = "Wages",
      amount = 14500,
      date = "05 Oct 2026",
      paidBy = "Cash Ledger",
      paymentMethod = PaymentMethod.CASH,
      reference = "WAGE-PAY-WK40",
      isApproved = true,
      approvalStatus = ExpenseApprovalStatus.APPROVED,
      approvedBy = "Owner"
    ),
    WorkshopExpense(
      id = "exp_6",
      workshopId = "ws_1",
      title = "Snap-on Digital Diagnostic Scan Tool Update",
      category = "Maintenance",
      amount = 9500,
      date = "08 Oct 2026",
      paidBy = "Service Manager",
      paymentMethod = PaymentMethod.UPI,
      reference = "UPI-REF-992837",
      isApproved = false,
      approvalStatus = ExpenseApprovalStatus.PENDING_APPROVAL,
      approvedBy = null
    )
  )

  private fun initialWorkshopEmployees(): List<WorkshopEmployee> = listOf(
    WorkshopEmployee(
      id = "emp_1",
      workshopId = "ws_1",
      employeeId = "EMP-001",
      name = "Muthu Kumar",
      role = EmployeeRole.OWNER,
      phone = "9843110022",
      email = "muthu.owner@nandhiapp.co.in",
      monthlySalary = 75000,
      commissionPercent = 0.0,
      status = EmployeeWorkStatus.ON_DUTY,
      currentBay = null,
      jobsCompletedThisMonth = 0,
      efficiencyScore = 100,
      skills = listOf("Workshop Operations", "Customer Disputes", "Financial Oversight"),
      joinedDate = "01 Jan 2022",
      isActive = true,
      branchId = "BR-01",
      shift = "General (9 AM - 6 PM)",
      leaveBalance = 24,
      averageTimePerJobHours = 0.0,
      customerRating = 5.0,
      reworkCount = 0
    ),
    WorkshopEmployee(
      id = "emp_2",
      workshopId = "ws_1",
      employeeId = "EMP-002",
      name = "Santhosh Raj",
      role = EmployeeRole.MANAGER,
      phone = "9790223344",
      email = "santhosh.mgr@nandhiapp.co.in",
      monthlySalary = 45000,
      commissionPercent = 2.0,
      status = EmployeeWorkStatus.ON_DUTY,
      currentBay = null,
      jobsCompletedThisMonth = 38,
      efficiencyScore = 96,
      skills = listOf("Floor Supervision", "Job Dispatch", "Customer Relations", "Billing Approval"),
      joinedDate = "01 Jun 2022",
      isActive = true,
      branchId = "BR-01",
      shift = "General (9 AM - 6 PM)",
      leaveBalance = 18,
      averageTimePerJobHours = 1.8,
      customerRating = 4.9,
      reworkCount = 0
    ),
    WorkshopEmployee(
      id = "emp_3",
      workshopId = "ws_1",
      employeeId = "EMP-003",
      name = "Vigneshwaran K",
      role = EmployeeRole.SERVICE_ADVISOR,
      phone = "9788112233",
      email = "vignesh.advisor@nandhiapp.co.in",
      monthlySalary = 28000,
      commissionPercent = 3.0,
      status = EmployeeWorkStatus.ON_DUTY,
      currentBay = null,
      jobsCompletedThisMonth = 42,
      efficiencyScore = 95,
      skills = listOf("Customer Estimation", "Insurance Claims", "Parts Sourcing", "Job Card Walkaround"),
      joinedDate = "15 Jan 2023",
      isActive = true,
      branchId = "BR-01",
      shift = "Morning (8 AM - 5 PM)",
      leaveBalance = 16,
      averageTimePerJobHours = 1.5,
      customerRating = 4.8,
      reworkCount = 0
    ),
    WorkshopEmployee(
      id = "emp_4",
      workshopId = "ws_1",
      employeeId = "EMP-004",
      name = "Karthik Raja",
      role = EmployeeRole.TECHNICIAN,
      phone = "9655443322",
      email = "karthik.tech@nandhiapp.co.in",
      monthlySalary = 27000,
      commissionPercent = 4.5,
      status = EmployeeWorkStatus.IN_BAY,
      currentBay = "Bay 1",
      jobsCompletedThisMonth = 28,
      efficiencyScore = 98,
      skills = listOf("alignment", "balancing", "tyres", "suspension", "brake overhaul"),
      joinedDate = "10 Aug 2023",
      isActive = true,
      branchId = "BR-01",
      shift = "General (9 AM - 6 PM)",
      leaveBalance = 17,
      averageTimePerJobHours = 2.2,
      customerRating = 4.9,
      reworkCount = 0
    ),
    WorkshopEmployee(
      id = "emp_5",
      workshopId = "ws_1",
      employeeId = "EMP-005",
      name = "Praveen V",
      role = EmployeeRole.TECHNICIAN,
      phone = "9942556677",
      email = "praveen.tech@nandhiapp.co.in",
      monthlySalary = 26000,
      commissionPercent = 4.5,
      status = EmployeeWorkStatus.IN_BAY,
      currentBay = "Bay 4",
      jobsCompletedThisMonth = 22,
      efficiencyScore = 94,
      skills = listOf("AC", "electrical", "battery", "starter motor", "wiring loom"),
      joinedDate = "05 Mar 2024",
      isActive = true,
      branchId = "BR-01",
      shift = "General (9 AM - 6 PM)",
      leaveBalance = 15,
      averageTimePerJobHours = 2.6,
      customerRating = 4.7,
      reworkCount = 0
    ),
    WorkshopEmployee(
      id = "emp_6",
      workshopId = "ws_1",
      employeeId = "EMP-006",
      name = "Saravanan M",
      role = EmployeeRole.INVENTORY_MANAGER,
      phone = "9842119900",
      email = "saravanan.store@nandhiapp.co.in",
      monthlySalary = 25000,
      commissionPercent = 0.0,
      status = EmployeeWorkStatus.ON_DUTY,
      currentBay = null,
      jobsCompletedThisMonth = 0,
      efficiencyScore = 99,
      skills = listOf("Spare Parts Catalog", "Stock Ledger", "PO Tracking", "GRN Inward", "Supplier Returns"),
      joinedDate = "01 Feb 2024",
      isActive = true,
      branchId = "BR-01",
      shift = "Morning (8 AM - 5 PM)",
      leaveBalance = 18,
      averageTimePerJobHours = 0.0,
      customerRating = 5.0,
      reworkCount = 0
    ),
    WorkshopEmployee(
      id = "emp_7",
      workshopId = "ws_1",
      employeeId = "EMP-007",
      name = "Deepa Lakshmi",
      role = EmployeeRole.ACCOUNTANT,
      phone = "9790554433",
      email = "deepa.accounts@nandhiapp.co.in",
      monthlySalary = 26000,
      commissionPercent = 0.0,
      status = EmployeeWorkStatus.ON_DUTY,
      currentBay = null,
      jobsCompletedThisMonth = 0,
      efficiencyScore = 100,
      skills = listOf("GST Invoicing", "Petty Cash Ledger", "Supplier Payments", "E-Way Bills"),
      joinedDate = "15 Nov 2023",
      isActive = true,
      branchId = "BR-01",
      shift = "General (9 AM - 6 PM)",
      leaveBalance = 18,
      averageTimePerJobHours = 0.0,
      customerRating = 5.0,
      reworkCount = 0
    ),
    WorkshopEmployee(
      id = "emp_8",
      workshopId = "ws_1",
      employeeId = "EMP-008",
      name = "Ramesh Babu",
      role = EmployeeRole.HELPER,
      phone = "9842667788",
      email = "ramesh.helper@nandhiapp.co.in",
      monthlySalary = 18000,
      commissionPercent = 2.0,
      status = EmployeeWorkStatus.IN_BAY,
      currentBay = "Bay 5",
      jobsCompletedThisMonth = 52,
      efficiencyScore = 97,
      skills = listOf("wash", "polishing", "interior vacuum", "tyre air & torque", "bay cleanup"),
      joinedDate = "12 Nov 2023",
      isActive = true,
      branchId = "BR-01",
      shift = "General (9 AM - 6 PM)",
      leaveBalance = 18,
      averageTimePerJobHours = 1.0,
      customerRating = 4.9,
      reworkCount = 0
    )
  )

  private fun initialDailyAttendance(): List<DailyAttendanceRecord> = listOf(
    DailyAttendanceRecord(
      id = "att_1",
      workshopId = "ws_1",
      employeeId = "emp_1",
      employeeName = "Muthu Kumar",
      role = "Owner",
      date = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date()),
      checkInTime = "08:15 AM",
      checkOutTime = null,
      status = AttendanceStatus.PRESENT,
      shift = "General (9 AM - 6 PM)",
      notes = "Workshop open on time."
    ),
    DailyAttendanceRecord(
      id = "att_2",
      workshopId = "ws_1",
      employeeId = "emp_2",
      employeeName = "Santhosh Raj",
      role = "Manager",
      date = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date()),
      checkInTime = "08:20 AM",
      checkOutTime = null,
      status = AttendanceStatus.PRESENT,
      shift = "General (9 AM - 6 PM)",
      notes = "Briefed technician bay priorities."
    ),
    DailyAttendanceRecord(
      id = "att_3",
      workshopId = "ws_1",
      employeeId = "emp_3",
      employeeName = "Vigneshwaran K",
      role = "Service Advisor",
      date = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date()),
      checkInTime = "08:30 AM",
      checkOutTime = null,
      status = AttendanceStatus.PRESENT,
      shift = "Morning (8 AM - 5 PM)",
      notes = "Walkaround inspections queued."
    ),
    DailyAttendanceRecord(
      id = "att_4",
      workshopId = "ws_1",
      employeeId = "emp_4",
      employeeName = "Karthik Raja",
      role = "Technician",
      date = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date()),
      checkInTime = "08:35 AM",
      checkOutTime = null,
      status = AttendanceStatus.PRESENT,
      shift = "General (9 AM - 6 PM)",
      notes = "Bay 1 alignment lift active."
    ),
    DailyAttendanceRecord(
      id = "att_5",
      workshopId = "ws_1",
      employeeId = "emp_5",
      employeeName = "Praveen V",
      role = "Technician",
      date = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date()),
      checkInTime = "09:12 AM",
      checkOutTime = null,
      status = AttendanceStatus.LATE,
      shift = "General (9 AM - 6 PM)",
      notes = "Late by 12 mins due to traffic."
    ),
    DailyAttendanceRecord(
      id = "att_6",
      workshopId = "ws_1",
      employeeId = "emp_6",
      employeeName = "Saravanan M",
      role = "Inventory Manager",
      date = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date()),
      checkInTime = "08:25 AM",
      checkOutTime = null,
      status = AttendanceStatus.PRESENT,
      shift = "Morning (8 AM - 5 PM)",
      notes = "Receiving Castrol GRN consignment."
    ),
    DailyAttendanceRecord(
      id = "att_7",
      workshopId = "ws_1",
      employeeId = "emp_7",
      employeeName = "Deepa Lakshmi",
      role = "Accountant",
      date = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date()),
      checkInTime = "09:00 AM",
      checkOutTime = null,
      status = AttendanceStatus.PRESENT,
      shift = "General (9 AM - 6 PM)",
      notes = "Reconciling daily settlement."
    ),
    DailyAttendanceRecord(
      id = "att_8",
      workshopId = "ws_1",
      employeeId = "emp_8",
      employeeName = "Ramesh Babu",
      role = "Helper",
      date = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date()),
      checkInTime = "08:10 AM",
      checkOutTime = null,
      status = AttendanceStatus.PRESENT,
      shift = "General (9 AM - 6 PM)",
      notes = "Washing bay pressure tested."
    )
  )

  private fun initialLeaveApplications(): List<LeaveApplication> = listOf(
    LeaveApplication(
      id = "la_1",
      workshopId = "ws_1",
      employeeId = "emp_5",
      employeeName = "Praveen V",
      leaveType = "Casual Leave",
      startDate = "18 Oct 2026",
      endDate = "19 Oct 2026",
      reason = "Family function in Madurai.",
      status = ApprovalStatus.PENDING,
      leaveBalanceRemaining = 15,
      appliedAt = "10 Oct 2026"
    ),
    LeaveApplication(
      id = "la_2",
      workshopId = "ws_1",
      employeeId = "emp_4",
      employeeName = "Karthik Raja",
      leaveType = "Medical Leave",
      startDate = "02 Oct 2026",
      endDate = "03 Oct 2026",
      reason = "Dental checkup and recovery.",
      status = ApprovalStatus.APPROVED,
      leaveBalanceRemaining = 17,
      appliedAt = "01 Oct 2026",
      reviewedBy = "Santhosh Raj (Manager)",
      reviewReason = "Approved - cover arranged on Bay 1."
    )
  )

  // Admin broadcast notifications

  fun sendBroadcastNotification(broadcast: BroadcastNotification) {
    _broadcastNotifications.value = listOf(broadcast) + _broadcastNotifications.value

    val now = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date())
    when (broadcast.targetAudience) {
      BroadcastAudience.ALL_USERS -> {
        addNotification(
          AppNotification(
            id = "notif_bc_c_${System.currentTimeMillis()}",
            recipientRole = UserRole.CUSTOMER,
            title = broadcast.title,
            message = broadcast.message,
            type = "BROADCAST",
            timestamp = now
          )
        )
        addNotification(
          AppNotification(
            id = "notif_bc_w_${System.currentTimeMillis()}",
            recipientRole = UserRole.WORKSHOP_PARTNER,
            title = broadcast.title,
            message = broadcast.message,
            type = "BROADCAST",
            timestamp = now
          )
        )
      }
      BroadcastAudience.CUSTOMERS_ONLY -> {
        addNotification(
          AppNotification(
            id = "notif_bc_${System.currentTimeMillis()}",
            recipientRole = UserRole.CUSTOMER,
            title = broadcast.title,
            message = broadcast.message,
            type = "BROADCAST",
            timestamp = now
          )
        )
      }
      BroadcastAudience.WORKSHOPS_ONLY -> {
        addNotification(
          AppNotification(
            id = "notif_bc_${System.currentTimeMillis()}",
            recipientRole = UserRole.WORKSHOP_PARTNER,
            title = broadcast.title,
            message = broadcast.message,
            type = "BROADCAST",
            timestamp = now
          )
        )
      }
    }

    com.example.NandhiApplication.appContext?.let { ctx ->
      com.example.service.NandhiFirebaseMessagingService.notifyLatestUpdate(
        context = ctx,
        title = broadcast.title,
        message = broadcast.message
      )
    }

    persistDoc(
      "broadcasts",
      broadcast.id,
      cleanMap(
        "id" to broadcast.id,
        "title" to broadcast.title,
        "message" to broadcast.message,
        "targetAudience" to broadcast.targetAudience.name,
        "category" to broadcast.category.name,
        "senderName" to broadcast.senderName,
        "timestamp" to broadcast.timestamp,
        "promoCode" to broadcast.promoCode,
        "recipientCount" to broadcast.recipientCount,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
      ),
      merge = false
    )

    logAudit(
      actionType = AuditActionType.BROADCAST_SENT,
      actorName = broadcast.senderName,
      actorRole = UserRole.ADMIN,
      entityName = "Broadcast: ${broadcast.title}",
      description = "Push broadcast dispatched to ${broadcast.targetAudience.display}. Category: ${broadcast.category.display}. Promo: ${broadcast.promoCode ?: "None"}"
    )
  }

  // Admin audit logging

  fun logAudit(
    actionType: AuditActionType,
    actorName: String,
    actorRole: UserRole,
    entityName: String,
    description: String,
    previousValue: String? = null,
    newValue: String? = null
  ) {
    val timestamp = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date())
    val entry = AdminAuditLog(
      id = "audit_${System.currentTimeMillis()}_${(100..999).random()}",
      actionType = actionType,
      actorName = actorName,
      actorRole = actorRole,
      entityName = entityName,
      description = description,
      timestamp = timestamp,
      previousValue = previousValue,
      newValue = newValue
    )
    _auditLogs.value = listOf(entry) + _auditLogs.value
    if (_authSession.value.currentUser?.role == UserRole.ADMIN) {
      persistDoc(
        "adminAuditLogs",
        entry.id,
        cleanMap(
          "id" to entry.id,
          "actionType" to entry.actionType.name,
          "actorName" to entry.actorName,
          "actorRole" to entry.actorRole.name,
          "entityName" to entry.entityName,
          "description" to entry.description,
          "timestamp" to entry.timestamp,
          "previousValue" to entry.previousValue,
          "newValue" to entry.newValue,
          "createdAt" to FieldValue.serverTimestamp()
        ),
        merge = false
      )
    }
  }

  private fun initialBroadcastNotifications(): List<BroadcastNotification> = listOf(
    BroadcastNotification(
      id = "bc_1",
      title = "Monsoon Care 20% Off General Service Camp",
      message = "Prepare your car for heavy rains with complimentary 40-point inspection and wiper blades discount.",
      targetAudience = BroadcastAudience.CUSTOMERS_ONLY,
      category = BroadcastCategory.SPECIAL_OFFER,
      senderName = "Kenvira Platform Master",
      timestamp = "08 Oct 2026, 10:00 AM",
      promoCode = "MONSOON20",
      recipientCount = 1420
    ),
    BroadcastNotification(
      id = "bc_2",
      title = "Important: GST Invoice Mandatory on All Job Cards",
      message = "All workshop partners are requested to attach digital invoices with GST breakdown before marking vehicles ready for pickup.",
      targetAudience = BroadcastAudience.WORKSHOPS_ONLY,
      category = BroadcastCategory.SYSTEM_UPDATE,
      senderName = "Kenvira Platform Master",
      timestamp = "07 Oct 2026, 03:30 PM",
      recipientCount = 18
    ),
    BroadcastNotification(
      id = "bc_3",
      title = "New 3D Laser Alignment Bays Added in Coimbatore",
      message = "Sri Nandhi Automotive Hub and partner garages have upgraded to computerized 3D alignment sensors.",
      targetAudience = BroadcastAudience.ALL_USERS,
      category = BroadcastCategory.NEWS_FEED,
      senderName = "Kenvira Platform Master",
      timestamp = "05 Oct 2026, 11:15 AM",
      recipientCount = 1438
    )
  )

  private fun initialAuditLogs(): List<AdminAuditLog> = listOf(
    AdminAuditLog(
      id = "log_1",
      actionType = AuditActionType.SERVICE_MODIFIED,
      actorName = "Sri Nandhi Automotive (Workshop)",
      actorRole = UserRole.WORKSHOP_PARTNER,
      entityName = "3D Wheel Alignment",
      description = "Offer price updated from ₹800 to ₹599. Approved and Live.",
      timestamp = "08 Oct 2026, 04:30 PM",
      previousValue = "₹800",
      newValue = "₹599"
    ),
    AdminAuditLog(
      id = "log_2",
      actionType = AuditActionType.PAYMENT_PROCESSED,
      actorName = "Kenvira Platform Master (Admin)",
      actorRole = UserRole.ADMIN,
      entityName = "Payout #PO-2026-8819",
      description = "Settlement payout of ₹42,500 transferred to HDFC Bank (A/C: XXXX XXXX 4589) for Sri Nandhi Automotive Hub.",
      timestamp = "07 Oct 2026, 06:15 PM"
    ),
    AdminAuditLog(
      id = "log_3",
      actionType = AuditActionType.WORKSHOP_PROFILE_UPDATED,
      actorName = "Sri Nandhi Automotive (Workshop)",
      actorRole = UserRole.WORKSHOP_PARTNER,
      entityName = "Sri Nandhi Automotive Hub",
      description = "Updated operational hours to '08:30 AM - 08:30 PM' and added AC customer lounge.",
      timestamp = "06 Oct 2026, 11:20 AM"
    ),
    AdminAuditLog(
      id = "log_4",
      actionType = AuditActionType.BANKING_DETAILS_MODIFIED,
      actorName = "Sri Nandhi Automotive (Workshop)",
      actorRole = UserRole.WORKSHOP_PARTNER,
      entityName = "Bank Details",
      description = "Verified UPI ID 'nandhiauto@hdfcbank' and IFSC code 'HDFC0001234'.",
      timestamp = "05 Oct 2026, 02:45 PM"
    ),
    AdminAuditLog(
      id = "log_5",
      actionType = AuditActionType.WORKSHOP_APPROVED,
      actorName = "Admin Kenvira (Super Admin)",
      actorRole = UserRole.ADMIN,
      entityName = "ABC Premier Care Centre",
      description = "Approved new workshop onboarding registration after physical bay inspection.",
      timestamp = "04 Oct 2026, 09:10 AM"
    ),
    AdminAuditLog(
      id = "log_6",
      actionType = AuditActionType.BROADCAST_SENT,
      actorName = "Admin Kenvira (Super Admin)",
      actorRole = UserRole.ADMIN,
      entityName = "Broadcast Push #BC-109",
      description = "Dispatched 'Monsoon Care 20% Off' push notification to 1,420 registered customers.",
      timestamp = "03 Oct 2026, 10:00 AM"
    ),
    AdminAuditLog(
      id = "log_7",
      actionType = AuditActionType.BOOKING_STATUS_CHANGED,
      actorName = "Muthu Kumar (Technician)",
      actorRole = UserRole.WORKSHOP_PARTNER,
      entityName = "Booking #NANDHI-2026-001",
      description = "Vehicle status advanced to 'Ready for Pickup'. Assigned Technician: Muthu Kumar.",
      timestamp = "08 Oct 2026, 05:15 PM"
    )
  )

  // Seed data for estimates, payments, and suppliers

  private fun initialEstimates(): List<Estimate> = listOf(
    Estimate(
      id = "est_1",
      jobCardId = "jc_1",
      version = 1,
      labourItems = listOf(
        JobCardLaborItem("General Inspection & Brake Cleaning", 1.5, 950),
        JobCardLaborItem("Wheel Alignment & Balancing", 1.0, 750)
      ),
      partItems = listOf(
        JobCardPartItem("sp_1", "Shell Helix Ultra 5W-40 Synthetic (3.5L)", 1, 2850),
        JobCardPartItem("sp_2", "Bosch Premium Oil Filter (Hyundai/Kia)", 1, 380)
      ),
      discount = 200,
      gstAmount = 851,
      cgst = 425,
      sgst = 426,
      total = 5581,
      validTill = "20 Oct 2026",
      status = EstimateStatus.APPROVED,
      approvedAt = "08 Oct 2026, 11:30 AM",
      approvedBy = "Raja Prasanna"
    )
  )

  private fun initialPayments(): List<Payment> = listOf(
    Payment(
      id = "pay_1",
      invoiceId = "INV-2026-27-0001",
      amount = 5580,
      method = PaymentMethod.UPI,
      reference = "UPI/9876543210/9283719",
      receivedAt = "08 Oct 2026, 05:45 PM",
      receivedBy = "Santhosh Raj",
      type = PaymentType.FINAL,
      notes = "GPay settled at counter"
    )
  )

  private fun initialStockMovements(): List<StockMovement> = listOf(
    StockMovement(
      id = "sm_1",
      partId = "sp_1",
      type = StockMovementType.OPENING,
      qty = 25,
      reason = "Opening audited stock",
      doneBy = "Santhosh Raj",
      at = "01 Oct 2026"
    ),
    StockMovement(
      id = "sm_2",
      partId = "sp_1",
      type = StockMovementType.ISSUE_TO_JOB,
      qty = -1,
      reason = "Issued for Job JC-2026-0001",
      jobCardId = "jc_1",
      doneBy = "Muthu Kumar",
      at = "08 Oct 2026"
    )
  )

  private fun initialSuppliers(): List<Supplier> = listOf(
    Supplier(
      id = "sup_1",
      workshopId = "ws_1",
      name = "TVS Auto Spares & Lubricants",
      phone = "9443219870",
      email = "sales@tvsautospares.in",
      gstin = "33AAACT1234F1Z5",
      address = "42, Mill Road, Gandhipuram",
      city = "Coimbatore",
      paymentTermsDays = 30,
      balancePayable = 24500,
      isActive = true,
      notes = "Primary OEM lubricants, fluids and filters distributor",
      products = listOf("Mobil 1 5W-30 Synthetic", "Castrol DOT 4 Brake Fluid", "Mann OE Filters", "Shell Coolant")
    ),
    Supplier(
      id = "sup_2",
      workshopId = "ws_1",
      name = "Bosch Mobility Spares Hub",
      phone = "9842154321",
      email = "coimbatore@boschspares.com",
      gstin = "33AABCB5678G2Z1",
      address = "12, Crosscut Road",
      city = "Coimbatore",
      paymentTermsDays = 45,
      balancePayable = 12000,
      isActive = true,
      notes = "Brake pads, wiper blades, spark plugs, sensors",
      products = listOf("Bosch Ceramic Brake Pads", "Bosch Wiper Blades", "Bosch Spark Plugs", "Bosch Horns")
    ),
    Supplier(
      id = "sup_3",
      workshopId = "ws_1",
      name = "Exide Power Solutions Coimbatore",
      phone = "9842277889",
      email = "sales@exidepowercbe.in",
      gstin = "33AAACE9081J1Z8",
      address = "88, Trichy Road, Singanallur",
      city = "Coimbatore",
      paymentTermsDays = 30,
      balancePayable = 14400,
      isActive = true,
      notes = "Direct automotive and commercial vehicle batteries distributor",
      products = listOf("Exide Mileage 12V 55Ah", "Exide Matrix DIN65", "Exide Ride 35Ah", "Battery Terminals")
    )
  )

  private fun initialPurchaseOrders(): List<PurchaseOrder> = listOf(
    PurchaseOrder(
      id = "po_1",
      poNumber = "PO-0001",
      workshopId = "ws_1",
      supplierId = "sup_1",
      supplierName = "TVS Auto Spares & Lubricants",
      items = listOf(
        PurchaseOrderItem("sp_1", "Shell Helix Ultra 5W-40 Synthetic (3.5L)", 10, 2200, 10),
        PurchaseOrderItem("sp_2", "Bosch Premium Oil Filter (Hyundai/Kia)", 20, 260, 20)
      ),
      subtotal = 27200,
      taxAmount = 4896,
      totalAmount = 32096,
      status = PurchaseOrderStatus.RECEIVED,
      orderedAt = "02 Oct 2026",
      expectedDeliveryAt = "04 Oct 2026",
      createdBy = "Santhosh Raj",
      notes = "Monthly restocking order"
    )
  )

  private fun initialGoodsReceipts(): List<GoodsReceipt> = listOf(
    GoodsReceipt(
      id = "grn_1",
      grnNumber = "GRN-2026-0001",
      purchaseOrderId = "po_1",
      supplierId = "sup_1",
      workshopId = "ws_1",
      itemsReceived = listOf(
        PurchaseOrderItem("sp_1", "Shell Helix Ultra 5W-40 Synthetic (3.5L)", 10, 2200, 10),
        PurchaseOrderItem("sp_2", "Bosch Premium Oil Filter (Hyundai/Kia)", 20, 260, 20)
      ),
      receivedAt = "04 Oct 2026",
      receivedBy = "Santhosh Raj",
      invoiceNumber = "TVS-INV-9921",
      invoiceAmount = 32096
    )
  )

  private fun initialSupplierPayments(): List<SupplierPayment> = listOf(
    SupplierPayment(
      id = "spay_1",
      supplierId = "sup_1",
      workshopId = "ws_1",
      amount = 15000,
      method = PaymentMethod.BANK_TRANSFER,
      reference = "NEFT/SBIN82937102",
      paidAt = "05 Oct 2026",
      paidBy = "Workshop Owner",
      purchaseOrderId = "po_1",
      notes = "Part payment towards TVS-INV-9921"
    )
  )

  private fun initialAuditEvents(): List<AuditEvent> = listOf(
    AuditEvent(
      id = "audit_1",
      who = "Santhosh Raj",
      action = "STAGE_CHANGE",
      entityType = "JobCard",
      entityId = "jc_1",
      reason = "Technician completed diagnostic inspection",
      at = "08 Oct 2026, 10:15 AM",
      previousState = "CHECK_IN",
      newState = "INSPECTION"
    )
  )

  private fun initialOdometerReadings(): List<OdometerReading> = listOf(
    OdometerReading(
      id = "odo_1",
      vehicleId = "veh_1",
      km = 28450,
      recordedAt = "08 Oct 2026, 09:30 AM",
      jobCardId = "jc_1"
    )
  )

}
