package com.example.ui

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.model.UserRole
import com.example.ui.components.*
import com.example.ui.screens.admin.AdminDashboardScreen
import com.example.ui.screens.auth.AuthLoginScreen
import com.example.ui.screens.customer.*
import com.example.ui.screens.partner.*
import com.example.ui.screens.splash.NandhiStartupSplashScreen
import com.example.ui.screens.shop.*
import com.example.ui.theme.*
import com.example.ui.viewmodel.CartViewModel
import com.example.ui.viewmodel.NandhiViewModel
import com.example.ui.viewmodel.Screen
import com.example.ui.viewmodel.ShopViewModel

@Composable
fun NandhiMainApp(
  viewModel: NandhiViewModel = viewModel(),
  shopViewModel: ShopViewModel = viewModel(),
  cartViewModel: CartViewModel = viewModel()
) {
  val authSession by viewModel.authSession.collectAsState()
  val currentScreen by viewModel.currentScreen.collectAsState()
  val currentRole by viewModel.currentRole.collectAsState()
  val currentLocation by viewModel.currentLocation.collectAsState()
  val vehicles by viewModel.vehicles.collectAsState()
  val vmCartCount by viewModel.shopCartCount.collectAsState()
  val rtCartCount by cartViewModel.totalItemCount.collectAsState()
  val shopCartCount = if (rtCartCount > 0) rtCartCount else vmCartCount
  var catalogWishlistOnly by remember { mutableStateOf(false) }

  // Dialog triggers
  val showEmergency by viewModel.showEmergencyDialog.collectAsState()
  val showLocation by viewModel.showLocationDialog.collectAsState()
  val showAddVehicle by viewModel.showAddVehicleDialog.collectAsState()
  val reviewingBooking by viewModel.reviewingBooking.collectAsState()
  val viewingInvoice by viewModel.viewingInvoice.collectAsState()
  val showAddReminder by viewModel.showAddReminderDialog.collectAsState()

  // If at startup splash screen, show brief 3D logo animation
  if (currentScreen is Screen.StartupSplash) {
    val isDark = viewModel.isDarkMode.collectAsState().value
    NandhiStartupSplashScreen(
      onAnimationComplete = { viewModel.onStartupComplete() },
      isDarkTheme = isDark
    )
    return
  }

  // If user is not authenticated or explicitly at AuthLogin screen, show login
  if (!authSession.isAuthenticated || currentScreen is Screen.AuthLogin) {
    AuthLoginScreen(viewModel = viewModel)
    return
  }

  val isCustomer = currentRole == UserRole.CUSTOMER
  val isWorkshop = currentRole == UserRole.WORKSHOP_PARTNER
  val context = LocalContext.current
  var showExitOrLogoutDialog by remember { mutableStateOf(false) }
  val allBookings by viewModel.bookings.collectAsState()
  val activeLiveBooking = remember(allBookings) {
    allBookings.firstOrNull {
      it.status != com.example.data.model.BookingStatus.DELIVERED &&
        it.status != com.example.data.model.BookingStatus.CANCELLED
    }
  }

  // Subscribe device to role & latest updates FCM topics whenever user role changes
  LaunchedEffect(authSession.isAuthenticated, currentRole, authSession.currentUser?.workshopId) {
    if (authSession.isAuthenticated) {
      com.example.service.NandhiFirebaseMessagingService.subscribeRoleTopics(
        context = context,
        role = currentRole.name,
        workshopId = authSession.currentUser?.workshopId
      )
    }
  }

  val hasOpenOverlayDialog = showEmergency || showLocation || showAddVehicle ||
    reviewingBooking != null || viewingInvoice != null || showAddReminder
  val isAtHomeRoot = !hasOpenOverlayDialog && when (currentRole) {
    UserRole.CUSTOMER -> currentScreen == Screen.CustomerHome
    UserRole.WORKSHOP_PARTNER -> currentScreen == Screen.PartnerDashboard
    UserRole.ADMIN -> currentScreen == Screen.AdminDashboard || currentScreen == Screen.AdminApprovals
  }

  BackHandler(enabled = isAtHomeRoot) {
    showExitOrLogoutDialog = true
  }

  val isCustomerBottomNavVisible = isCustomer && (
    currentScreen == Screen.CustomerHome ||
    currentScreen == Screen.ShopHome ||
    currentScreen is Screen.ShopCatalog ||
    currentScreen == Screen.WorkshopExplore ||
    currentScreen == Screen.Garage ||
    currentScreen == Screen.BookingsList ||
    currentScreen == Screen.CustomerProfile
  )

  val isWorkshopBottomNavVisible = isWorkshop && (
    currentScreen == Screen.PartnerDashboard ||
    currentScreen == Screen.PartnerBookings ||
    currentScreen == Screen.PartnerServices ||
    currentScreen == Screen.PartnerOffers ||
    currentScreen == Screen.PartnerSettlement ||
    currentScreen == Screen.PartnerBusinessSuite ||
    currentScreen == Screen.PartnerProfile
  )

  val recentCancellation by viewModel.recentCancellation.collectAsState()
  val isExploreMapView by viewModel.isMapView.collectAsState()

  val customerRootTabs = remember {
    listOf(
      Screen.CustomerHome,
      Screen.ShopHome,
      Screen.WorkshopExplore,
      Screen.BookingsList,
      Screen.CustomerProfile
    )
  }
  val workshopRootTabs = remember {
    listOf(
      Screen.PartnerDashboard,
      Screen.PartnerBookings,
      Screen.PartnerServices,
      Screen.PartnerOffers,
      Screen.PartnerSettlement,
      Screen.PartnerBusinessSuite,
      Screen.PartnerProfile
    )
  }

  Scaffold(
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    topBar = {
      if (isCustomer && currentScreen == Screen.CustomerHome) {
        val isDark = viewModel.isDarkMode.collectAsState().value
        NandhiTopBar(
          currentLocation = currentLocation,
          currentRole = currentRole,
          onLocationClick = { viewModel.openLocationDialog(true) },
          onRoleClick = { viewModel.logout() },
          onEmergencyClick = { viewModel.openEmergencyDialog(true) },
          cartItemCount = shopCartCount,
          onCartClick = { viewModel.navigateTo(Screen.ShopCart) },
          onLogoClick = { viewModel.replayStartupSplash() },
          isDarkMode = isDark,
          onToggleTheme = { viewModel.toggleTheme() }
        )
      }
    },
    bottomBar = {
      if (isCustomerBottomNavVisible) {
        NavigationBar(
          containerColor = MaterialTheme.colorScheme.surface,
          tonalElevation = 4.dp,
          windowInsets = WindowInsets.navigationBars,
          modifier = Modifier.testTag("customer_bottom_nav")
        ) {
          NavigationBarItem(
            selected = currentScreen == Screen.CustomerHome,
            onClick = { viewModel.navigateTo(Screen.CustomerHome) },
            icon = { Icon(if (currentScreen == Screen.CustomerHome) Icons.Default.Home else Icons.Outlined.Home, contentDescription = "Home") },
            label = { Text("Home", fontSize = 11.sp) },
            colors = NavigationBarItemDefaults.colors(
              selectedIconColor = NandhiRed,
              selectedTextColor = NandhiRed,
              indicatorColor = NandhiRedSoft
            )
          )

          NavigationBarItem(
            selected = currentScreen == Screen.ShopHome || currentScreen is Screen.ShopCatalog,
            onClick = {
              catalogWishlistOnly = false
              viewModel.navigateTo(Screen.ShopHome)
            },
            icon = {
              Icon(
                if (currentScreen == Screen.ShopHome || currentScreen is Screen.ShopCatalog) Icons.Default.Storefront
                else Icons.Outlined.Storefront,
                contentDescription = "Shop"
              )
            },
            label = { Text("Shop", fontSize = 11.sp) },
            colors = NavigationBarItemDefaults.colors(
              selectedIconColor = NandhiRed,
              selectedTextColor = NandhiRed,
              indicatorColor = NandhiRedSoft
            ),
            modifier = Modifier.testTag("bottom_nav_shop_tab")
          )

          NavigationBarItem(
            selected = currentScreen == Screen.WorkshopExplore,
            onClick = { viewModel.navigateTo(Screen.WorkshopExplore) },
            icon = { Icon(if (currentScreen == Screen.WorkshopExplore) Icons.Default.Search else Icons.Outlined.Search, contentDescription = "Explore") },
            label = { Text("Find Care", fontSize = 11.sp) },
            colors = NavigationBarItemDefaults.colors(
              selectedIconColor = NandhiRed,
              selectedTextColor = NandhiRed,
              indicatorColor = NandhiRedSoft
            )
          )

          NavigationBarItem(
            selected = currentScreen == Screen.BookingsList,
            onClick = { viewModel.navigateTo(Screen.BookingsList) },
            icon = { Icon(if (currentScreen == Screen.BookingsList) Icons.Default.ReceiptLong else Icons.Outlined.ReceiptLong, contentDescription = "Bookings") },
            label = { Text("Bookings", fontSize = 11.sp) },
            colors = NavigationBarItemDefaults.colors(
              selectedIconColor = NandhiRed,
              selectedTextColor = NandhiRed,
              indicatorColor = NandhiRedSoft
            )
          )

          NavigationBarItem(
            selected = currentScreen == Screen.CustomerProfile,
            onClick = { viewModel.navigateTo(Screen.CustomerProfile) },
            icon = { Icon(if (currentScreen == Screen.CustomerProfile) Icons.Default.Person else Icons.Outlined.Person, contentDescription = "Profile") },
            label = { Text("Profile", fontSize = 11.sp) },
            colors = NavigationBarItemDefaults.colors(
              selectedIconColor = NandhiRed,
              selectedTextColor = NandhiRed,
              indicatorColor = NandhiRedSoft
            )
          )
        }
      } else if (isWorkshopBottomNavVisible) {
        WorkshopPartnerFooterBar(
          currentScreen = currentScreen,
          onNavigate = { viewModel.navigateTo(it) }
        )
      }
    }
  ) { innerPadding ->
    val activeSwipeTabs: List<Screen>? = when {
      isCustomer && currentScreen in customerRootTabs &&
        !(currentScreen == Screen.WorkshopExplore && isExploreMapView) -> customerRootTabs
      isWorkshop && currentScreen in workshopRootTabs -> workshopRootTabs
      else -> null
    }
    Box(
      modifier = Modifier
        .fillMaxSize()
        .padding(
          top = if (isCustomer && currentScreen == Screen.CustomerHome) innerPadding.calculateTopPadding() else 0.dp,
          bottom = innerPadding.calculateBottomPadding()
        )
        .swipeToSwitchTab(
          enabled = activeSwipeTabs != null,
          onSwipeLeftToNext = {
            activeSwipeTabs?.let { tabs ->
              val idx = tabs.indexOf(currentScreen)
              if (idx in 0 until tabs.lastIndex) {
                catalogWishlistOnly = false
                viewModel.navigateTo(tabs[idx + 1])
              }
            }
          },
          onSwipeRightToPrevious = {
            activeSwipeTabs?.let { tabs ->
              val idx = tabs.indexOf(currentScreen)
              if (idx > 0) {
                catalogWishlistOnly = false
                viewModel.navigateTo(tabs[idx - 1])
              }
            }
          }
        )
    ) {
      when (currentScreen) {
        // Startup Animation
        is Screen.StartupSplash -> NandhiStartupSplashScreen(
          onAnimationComplete = { viewModel.onStartupComplete() },
          isDarkTheme = viewModel.isDarkMode.collectAsState().value
        )

        // Customer Experience
        is Screen.AuthLogin -> AuthLoginScreen(viewModel = viewModel)
        is Screen.CustomerHome -> CustomerHomeScreen(viewModel = viewModel)
        is Screen.WorkshopExplore -> WorkshopExploreScreen(viewModel = viewModel)
        is Screen.WorkshopDetail -> WorkshopDetailScreen(viewModel = viewModel)
        is Screen.BookingFlow -> BookingFlowScreen(viewModel = viewModel)
        is Screen.BookingDetail -> BookingDetailScreen(viewModel = viewModel)
        is Screen.BookingsList -> CustomerBookingsListScreen(viewModel = viewModel)
        is Screen.Garage -> GarageScreen(viewModel = viewModel)
        is Screen.MaintenanceReminders -> MaintenanceRemindersScreen(viewModel = viewModel)
        is Screen.OffersRewards -> OffersAndRewardsScreen(viewModel = viewModel)
        is Screen.CustomerProfile -> CustomerProfileScreen(viewModel = viewModel)
        is Screen.AiDiagnostics -> com.example.ui.screens.ai.AiDiagnosticsScreen(viewModel = viewModel)

        // Customer Online Shop Experience
        is Screen.ShopHome -> ShopHomeScreen(
          shopViewModel = shopViewModel,
          onNavigateBack = { viewModel.navigateTo(Screen.CustomerHome) },
          onOpenCatalog = { catId, query ->
            catalogWishlistOnly = false
            viewModel.navigateTo(Screen.ShopCatalog(initialCategoryId = catId, initialQuery = query))
          },
          onOpenWishlist = {
            catalogWishlistOnly = true
            viewModel.navigateTo(Screen.ShopCatalog())
          },
          onOpenProductDetail = { pid -> viewModel.navigateTo(Screen.ShopProductDetail(pid)) },
          onOpenCart = { viewModel.navigateTo(Screen.ShopCart) },
          onOpenOrders = { viewModel.navigateTo(Screen.ShopOrders) }
        )
        is Screen.ShopCatalog -> {
          val dest = currentScreen as Screen.ShopCatalog
          ShopCatalogScreen(
            shopViewModel = shopViewModel,
            initialCategoryId = dest.initialCategoryId,
            initialQuery = dest.initialQuery,
            initialWishlistOnly = catalogWishlistOnly,
            onNavigateBack = {
              catalogWishlistOnly = false
              viewModel.navigateTo(Screen.ShopHome)
            },
            onOpenProductDetail = { pid -> viewModel.navigateTo(Screen.ShopProductDetail(pid)) },
            onOpenCart = { viewModel.navigateTo(Screen.ShopCart) }
          )
        }
        is Screen.ShopProductDetail -> {
          val dest = currentScreen as Screen.ShopProductDetail
          ShopProductDetailScreen(
            productId = dest.productId,
            shopViewModel = shopViewModel,
            onNavigateBack = { viewModel.navigateTo(Screen.ShopHome) },
            onOpenCart = { viewModel.navigateTo(Screen.ShopCart) },
            onBuyNow = { item -> viewModel.navigateTo(Screen.ShopCheckout(buyNowItem = item)) },
            onOpenRelatedProduct = { pid -> viewModel.navigateTo(Screen.ShopProductDetail(pid)) }
          )
        }
        is Screen.ShopCart -> ShopCartScreen(
          shopViewModel = shopViewModel,
          onNavigateBack = { viewModel.navigateTo(Screen.ShopHome) },
          onOpenProductDetail = { pid -> viewModel.navigateTo(Screen.ShopProductDetail(pid)) },
          onProceedToCheckout = { viewModel.navigateTo(Screen.ShopCheckout(buyNowItem = null)) }
        )
        is Screen.ShopCheckout -> {
          val dest = currentScreen as Screen.ShopCheckout
          val user = authSession.currentUser
          ShopCheckoutScreen(
            shopViewModel = shopViewModel,
            buyNowItem = dest.buyNowItem,
            customerName = user?.name ?: "Customer",
            customerPhone = user?.phone.orEmpty(),
            customerEmail = user?.email.orEmpty(),
            onNavigateBack = {
              if (dest.buyNowItem != null) viewModel.navigateTo(Screen.ShopProductDetail(dest.buyNowItem.productId))
              else viewModel.navigateTo(Screen.ShopCart)
            },
            onOrderConfirmed = { oid, orderNum, amount ->
              viewModel.navigateTo(Screen.ShopPaymentSuccess(oid, orderNum, amount))
            },
            onOrderFailedScreen = { oid, msg ->
              viewModel.navigateTo(Screen.ShopPaymentFailure(oid, msg))
            }
          )
        }
        is Screen.ShopOrders -> ShopOrdersScreen(
          shopViewModel = shopViewModel,
          onNavigateBack = { viewModel.navigateTo(Screen.ShopHome) },
          onOpenOrderDetail = { oid -> viewModel.navigateTo(Screen.ShopOrderDetail(oid)) }
        )
        is Screen.ShopOrderDetail -> {
          val dest = currentScreen as Screen.ShopOrderDetail
          ShopOrderDetailScreen(
            orderId = dest.orderId,
            shopViewModel = shopViewModel,
            onNavigateBack = { viewModel.navigateTo(Screen.ShopOrders) }
          )
        }
        is Screen.ShopPaymentSuccess -> {
          val dest = currentScreen as Screen.ShopPaymentSuccess
          ShopPaymentSuccessScreen(
            orderId = dest.shopOrderId,
            orderNumber = dest.orderNumber,
            amount = dest.amount,
            onViewOrder = { oid -> viewModel.navigateTo(Screen.ShopOrderDetail(oid)) },
            onContinueShopping = { viewModel.navigateTo(Screen.ShopHome) }
          )
        }
        is Screen.ShopPaymentFailure -> {
          val dest = currentScreen as Screen.ShopPaymentFailure
          ShopPaymentFailureScreen(
            errorMessage = dest.errorMessage,
            onRetryPayment = { viewModel.navigateTo(Screen.ShopCheckout(buyNowItem = null)) },
            onBackToShop = { viewModel.navigateTo(Screen.ShopHome) }
          )
        }

        // Workshop Partner Experience
        is Screen.PartnerDashboard -> PartnerDashboardScreen(viewModel = viewModel)
        is Screen.PartnerProfile -> PartnerProfileScreen(viewModel = viewModel)
        is Screen.PartnerServices -> PartnerServicesScreen(viewModel = viewModel)
        is Screen.PartnerOffers -> PartnerOffersScreen(viewModel = viewModel)
        is Screen.PartnerBookings -> PartnerBookingsScreen(viewModel = viewModel)
        is Screen.PartnerSettlement -> PartnerSettlementScreen(viewModel = viewModel)
        is Screen.PartnerBusinessSuite -> PartnerOperationsSuiteScreen(viewModel = viewModel, shopViewModel = shopViewModel)
        is Screen.PartnerAvailability -> com.example.ui.screens.partner.PartnerAvailabilityScreen(viewModel = viewModel)
        is Screen.PartnerShop -> PartnerOperationsSuiteScreen(viewModel = viewModel, shopViewModel = shopViewModel, initialTab = 3)

        // Admin (Kenvira) Experience
        is Screen.AdminDashboard -> AdminDashboardScreen(viewModel = viewModel, shopViewModel = shopViewModel)
        is Screen.AdminApprovals -> AdminDashboardScreen(viewModel = viewModel, shopViewModel = shopViewModel)

        // iOS Cupertino Preview Experience fallback
        is Screen.IosPreview -> CustomerHomeScreen(viewModel = viewModel)

        else -> CustomerHomeScreen(viewModel = viewModel)
      }

      // Floating Live Service Tracking Pill across secondary Customer tabs
      if (isCustomer &&
        activeLiveBooking != null &&
        currentScreen != Screen.CustomerHome &&
        currentScreen !is Screen.BookingDetail &&
        isCustomerBottomNavVisible
      ) {
        FloatingLiveTrackingPill(
          booking = activeLiveBooking,
          onClick = { viewModel.openBookingDetails(activeLiveBooking) },
          modifier = Modifier.align(Alignment.BottomCenter)
        )
      }

      // Global 4-second Workshop Booking Cancellation Revert Banner
      if (isWorkshop && recentCancellation != null) {
        val rec = recentCancellation!!
        var remainingSeconds by remember(rec.bookingId, rec.expiresAtMs) {
          val initialMs = (rec.expiresAtMs - System.currentTimeMillis()).coerceAtLeast(0L)
          mutableIntStateOf(((initialMs + 999L) / 1000L).toInt().coerceIn(1, 4))
        }
        LaunchedEffect(rec.bookingId, rec.expiresAtMs) {
          while (true) {
            val leftMs = rec.expiresAtMs - System.currentTimeMillis()
            if (leftMs <= 0L) {
              viewModel.dismissRecentCancellationBanner()
              break
            }
            remainingSeconds = ((leftMs + 999L) / 1000L).toInt().coerceIn(1, 4)
            kotlinx.coroutines.delay(250L)
          }
        }
        Surface(
          shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
          color = Color(0xFF1E293B),
          shadowElevation = 8.dp,
          modifier = Modifier
            .align(Alignment.BottomCenter)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .fillMaxWidth()
            .testTag("workshop_cancel_revert_banner")
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
              Text(
                "Cancelled #${rec.bookingNumber}",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp
              )
              if (rec.remarks.isNotBlank()) {
                Text(
                  "Remark: ${rec.remarks}",
                  color = Color(0xFFCBD5E1),
                  fontSize = 11.sp,
                  maxLines = 1
                )
              }
            }
            Button(
              onClick = { viewModel.revertRecentCancellation(rec.bookingId) },
              colors = ButtonDefaults.buttonColors(containerColor = NandhiRed, contentColor = Color.White),
              shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp),
              contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
              modifier = Modifier.testTag("workshop_cancel_revert_button")
            ) {
              Text("REVERT (${remainingSeconds}s)", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 11.5.sp, maxLines = 1, softWrap = false)
            }
          }
        }
      }
    }
  }

  // Modal dialogs & sheets
  if (showEmergency) {
    EmergencyAssistanceDialog(
      onDismiss = { viewModel.openEmergencyDialog(false) }
    )
  }

  if (showLocation) {
    val allWorkshops by viewModel.workshops.collectAsState()
    LocationPickerDialog(
      currentLocation = currentLocation,
      workshops = allWorkshops,
      onSelectLocation = { viewModel.setLocation(it) },
      onDismiss = { viewModel.openLocationDialog(false) }
    )
  }

  if (showAddVehicle) {
    AddVehicleDialog(
      onDismiss = { viewModel.openAddVehicleDialog(false) },
      onAddVehicle = { viewModel.addVehicle(it) }
    )
  }

  if (reviewingBooking != null) {
    RateWorkshopDialog(
      booking = reviewingBooking!!,
      onDismiss = { viewModel.openRateDialog(null) },
      onSubmitReview = { quality, clean, behavior, price, comment ->
        viewModel.submitReview(quality, clean, behavior, price, comment)
      }
    )
  }

  if (viewingInvoice != null) {
    val allWorkshops by viewModel.workshops.collectAsState()
    val allJobCards by viewModel.jobCards.collectAsState()
    val b = viewModel.selectedBooking.collectAsState().value ?: viewModel.bookings.collectAsState().value.firstOrNull()
    if (b != null) {
      val ws = allWorkshops.find { it.id == b.workshopId }
      val jc = allJobCards.find { it.bookingId == b.id || it.vehicleRegNumber == b.vehicle.regNumber }
      InvoiceDialog(
        invoice = viewingInvoice!!,
        booking = b,
        workshop = ws,
        jobCard = jc,
        onDismiss = { viewModel.openInvoiceDialog(null) }
      )
    }
  }

  if (showAddReminder) {
    AddReminderDialog(
      vehicles = vehicles,
      onDismiss = { viewModel.openAddReminderDialog(false) },
      onAddReminder = { viewModel.addReminder(it) }
    )
  }

  if (showExitOrLogoutDialog) {
    AlertDialog(
      onDismissRequest = { showExitOrLogoutDialog = false },
      title = {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Default.Logout, contentDescription = null, tint = NandhiRed, modifier = Modifier.size(22.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text("Leave NandhiApp?", fontWeight = FontWeight.Bold)
        }
      },
      text = {
        Text(
          "Do you want to log out of your current account or close NandhiApp?",
          fontSize = 13.5.sp
        )
      },
      confirmButton = {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedButton(
            onClick = {
              showExitOrLogoutDialog = false
              (context as? Activity)?.finishAffinity()
            },
            modifier = Modifier.testTag("confirm_exit_app_button")
          ) {
            Text("Exit App", fontWeight = FontWeight.Bold)
          }
          Button(
            onClick = {
              showExitOrLogoutDialog = false
              viewModel.logout()
            },
            colors = ButtonDefaults.buttonColors(containerColor = NandhiRed),
            modifier = Modifier.testTag("confirm_logout_app_button")
          ) {
            Text("Logout", color = Color.White, fontWeight = FontWeight.Bold)
          }
        }
      },
      dismissButton = {
        TextButton(
          onClick = { showExitOrLogoutDialog = false },
          modifier = Modifier.testTag("stay_in_app_button")
        ) {
          Text("Stay")
        }
      }
    )
  }
}
