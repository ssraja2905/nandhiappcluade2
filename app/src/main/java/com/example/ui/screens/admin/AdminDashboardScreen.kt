package com.example.ui.screens.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.*
import com.example.ui.components.ChangePasswordDialog
import com.example.ui.components.StatusBadge
import com.example.ui.components.swipeToSwitchTab
import com.example.ui.theme.*
import com.example.ui.viewmodel.NandhiViewModel
import com.example.ui.viewmodel.Screen
import com.example.ui.viewmodel.ShopViewModel

@Composable
fun AdminDashboardScreen(
  viewModel: NandhiViewModel,
  modifier: Modifier = Modifier,
  shopViewModel: ShopViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
) {
  val stats by viewModel.platformStats.collectAsState()
  val allRequests by viewModel.approvalRequests.collectAsState()
  val workshopRegistrations by viewModel.workshopRegistrations.collectAsState()
  val adminVerificationMessage by viewModel.adminVerificationMessage.collectAsState()
  val allWorkshops by viewModel.workshops.collectAsState()
  val allBookings by viewModel.bookings.collectAsState()
  val allBroadcasts by viewModel.broadcastNotifications.collectAsState()
  val allSettlements by viewModel.settlementWithdrawals.collectAsState()
  val allLogs by viewModel.auditLogs.collectAsState()
  val adminAccounts by viewModel.adminAccounts.collectAsState()
  val isRootAdmin by viewModel.isRootAdminSession.collectAsState()

  var showChangePasswordDialog by remember { mutableStateOf(false) }
  var showCreateAdminDialog by remember { mutableStateOf(false) }

  val shopOrders by shopViewModel.shopOrders.collectAsState()
  val categories by shopViewModel.categories.collectAsState()

  var selectedCategoryTab by remember { mutableIntStateOf(0) } // 0: Operations, 1: Shop & Store, 2: Finance, 3: Governance
  var adminTab by remember { mutableIntStateOf(0) } // 0: Approvals, 1: KPIs, 2: Workshops, 3: Bookings, 4: Broadcasts, 5: Settlements, 6: Logs, 7: Shop Products, 8: Catalog & Banners, 9: Shop Orders
  var showProductForm by remember { mutableStateOf(false) }
  var editingProduct by remember { mutableStateOf<Product?>(null) }
  var shopProductBannerMsg by remember { mutableStateOf<String?>(null) }

  var filterStatus by remember { mutableStateOf<ApprovalStatus?>(ApprovalStatus.PENDING) }
  var settlementFilterStatus by remember { mutableStateOf<SettlementWithdrawalStatus?>(SettlementWithdrawalStatus.PENDING_CONFIRMATION) }
  var confirmingSettlement by remember { mutableStateOf<SettlementWithdrawal?>(null) }
  var settlementRefInput by remember { mutableStateOf("") }
  var settlementNoteInput by remember { mutableStateOf("") }
  var rejectingSettlement by remember { mutableStateOf<SettlementWithdrawal?>(null) }
  var settlementRejectReason by remember { mutableStateOf("") }

  var rejectingRequest by remember { mutableStateOf<ApprovalRequest?>(null) }
  var rejectionReason by remember { mutableStateOf("") }
  var viewingRequestDetails by remember { mutableStateOf<ApprovalRequest?>(null) }
  var rejectingWorkshopReg by remember { mutableStateOf<WorkshopRegistrationRequest?>(null) }
  var workshopRegRejectReason by remember { mutableStateOf("") }

  // Broadcast Notification Dialog State
  var showBroadcastDialog by remember { mutableStateOf(false) }
  var broadcastTitle by remember { mutableStateOf("") }
  var broadcastMessage by remember { mutableStateOf("") }
  var broadcastAudience by remember { mutableStateOf(BroadcastAudience.ALL_USERS) }
  var broadcastCategory by remember { mutableStateOf(BroadcastCategory.SPECIAL_OFFER) }
  var broadcastPromo by remember { mutableStateOf("") }
  var broadcastFilterAudience by remember { mutableStateOf<BroadcastAudience?>(null) }

  // Log Filter State
  var logFilterType by remember { mutableStateOf<AuditActionType?>(null) }

  val filteredRequests = remember(allRequests, filterStatus) {
    if (filterStatus == null) allRequests else allRequests.filter { it.status == filterStatus }
  }
  val filteredWorkshopRegs = remember(workshopRegistrations, filterStatus) {
    if (filterStatus == null) workshopRegistrations else workshopRegistrations.filter { it.status == filterStatus }
  }

  val pendingCount = allRequests.count { it.status == ApprovalStatus.PENDING } +
    workshopRegistrations.count { it.status == ApprovalStatus.PENDING }
  val pendingSettlementsCount = allSettlements.count { it.status == SettlementWithdrawalStatus.PENDING_CONFIRMATION }
  val pendingShopOrdersCount = shopOrders.count { it.status == ShopOrderStatus.PLACED }

  if (showProductForm) {
    AdminProductFormScreen(
      initialProduct = editingProduct,
      categories = categories,
      shopViewModel = shopViewModel,
      onClose = { savedMsg ->
        showProductForm = false
        editingProduct = null
        if (!savedMsg.isNullOrBlank()) shopProductBannerMsg = savedMsg
      }
    )
    return
  }

  Scaffold(
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    topBar = {
      Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 3.dp,
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(modifier = Modifier.statusBarsPadding()) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 14.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Box(
                modifier = Modifier
                  .size(38.dp)
                  .clip(CircleShape)
                  .background(Color(0xFF7E22CE)),
                contentAlignment = Alignment.Center
              ) {
                Icon(Icons.Default.AdminPanelSettings, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
              }
              Spacer(modifier = Modifier.width(10.dp))
              val adminUser = viewModel.authSession.collectAsState().value.currentUser
              Column {
                Text(adminUser?.name?.ifBlank { null } ?: "Kenvira Platform Master", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                Text(
                  buildString {
                    append("NandhiApp Admin Oversight")
                    val ph = adminUser?.phone?.trim().orEmpty()
                    if (ph.isNotBlank()) append(" • $ph")
                  },
                  fontSize = 11.sp,
                  color = AutomotiveGray
                )
              }
            }

            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
              val isDark = viewModel.isDarkMode.collectAsState().value
              IconButton(
                onClick = { viewModel.toggleTheme() },
                modifier = Modifier
                  .size(36.dp)
                  .clip(CircleShape)
                  .background(if (isDark) Color(0xFF26282E) else Color(0xFFE2E8F0))
                  .testTag("admin_theme_toggle_button")
              ) {
                Icon(
                  imageVector = if (isDark) Icons.Default.LightMode else Icons.Default.DarkMode,
                  contentDescription = if (isDark) "Switch to Bright Mode" else "Switch to Dark Mode",
                  tint = if (isDark) Color(0xFFFFD54F) else Color(0xFF1E293B),
                  modifier = Modifier.size(18.dp)
                )
              }

              IconButton(
                onClick = { showChangePasswordDialog = true },
                modifier = Modifier.testTag("admin_change_password_icon")
              ) {
                Icon(Icons.Default.LockReset, contentDescription = "Change Password", tint = Color(0xFF7E22CE))
              }

              IconButton(
                onClick = { viewModel.logout() },
                modifier = Modifier.testTag("admin_logout_button")
              ) {
                Icon(Icons.Default.Logout, contentDescription = "Logout", tint = AutomotiveGray)
              }
            }
          }

          // Primary Category Tabs (4 clean categories)
          TabRow(
            selectedTabIndex = selectedCategoryTab,
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = Color(0xFF7E22CE)
          ) {
            Tab(
              selected = selectedCategoryTab == 0,
              onClick = {
                selectedCategoryTab = 0
                if (adminTab !in listOf(0, 2, 3)) adminTab = 0
              },
              modifier = Modifier.testTag("admin_category_tab_operations"),
              text = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Text("Operations", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                  if (pendingCount > 0) {
                    Spacer(modifier = Modifier.width(4.dp))
                    Surface(shape = RoundedCornerShape(10.dp), color = NandhiRed) {
                      Text(
                        "$pendingCount",
                        color = Color.White,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                      )
                    }
                  }
                }
              }
            )
            Tab(
              selected = selectedCategoryTab == 1,
              onClick = {
                selectedCategoryTab = 1
                if (adminTab !in listOf(7, 8, 9)) adminTab = 7
              },
              modifier = Modifier.testTag("admin_category_tab_shop"),
              text = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Text("Shop", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                  if (pendingShopOrdersCount > 0) {
                    Spacer(modifier = Modifier.width(4.dp))
                    Surface(shape = RoundedCornerShape(10.dp), color = NandhiRed) {
                      Text(
                        "$pendingShopOrdersCount",
                        color = Color.White,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                      )
                    }
                  }
                }
              }
            )
            Tab(
              selected = selectedCategoryTab == 2,
              onClick = {
                selectedCategoryTab = 2
                if (adminTab !in listOf(5, 1)) adminTab = 5
              },
              modifier = Modifier.testTag("admin_category_tab_finance"),
              text = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Text("Finance", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                  if (pendingSettlementsCount > 0) {
                    Spacer(modifier = Modifier.width(4.dp))
                    Surface(shape = RoundedCornerShape(10.dp), color = NandhiRed) {
                      Text(
                        "$pendingSettlementsCount",
                        color = Color.White,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                      )
                    }
                  }
                }
              }
            )
            Tab(
              selected = selectedCategoryTab == 3,
              onClick = {
                selectedCategoryTab = 3
                if (adminTab !in listOf(4, 6)) adminTab = 4
              },
              modifier = Modifier.testTag("admin_category_tab_governance"),
              text = { Text("Governance", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
            )
          }

          // Contextual Sub-Tab Strip for Selected Category
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
              .horizontalScroll(rememberScrollState())
              .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            when (selectedCategoryTab) {
              0 -> {
                FilterChip(
                  selected = adminTab == 0,
                  onClick = { adminTab = 0 },
                  leadingIcon = { Icon(Icons.Default.VerifiedUser, contentDescription = null, modifier = Modifier.size(16.dp)) },
                  label = {
                    Text(
                      if (pendingCount > 0) "Approvals ($pendingCount)" else "Approvals",
                      fontSize = 12.sp,
                      fontWeight = FontWeight.SemiBold
                    )
                  }
                )
                FilterChip(
                  selected = adminTab == 2,
                  onClick = { adminTab = 2 },
                  leadingIcon = { Icon(Icons.Default.Build, contentDescription = null, modifier = Modifier.size(16.dp)) },
                  label = { Text("Workshops (${allWorkshops.size})", fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
                )
                FilterChip(
                  selected = adminTab == 3,
                  onClick = { adminTab = 3 },
                  leadingIcon = { Icon(Icons.Default.EventNote, contentDescription = null, modifier = Modifier.size(16.dp)) },
                  label = { Text("Bookings (${allBookings.size})", fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
                )
              }
              1 -> {
                FilterChip(
                  selected = adminTab == 7,
                  onClick = { adminTab = 7 },
                  leadingIcon = { Icon(Icons.Default.Inventory2, contentDescription = null, modifier = Modifier.size(16.dp)) },
                  label = { Text("Shop Products", fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
                  modifier = Modifier.testTag("admin_tab_shop_products")
                )
                FilterChip(
                  selected = adminTab == 8,
                  onClick = { adminTab = 8 },
                  leadingIcon = { Icon(Icons.Default.Category, contentDescription = null, modifier = Modifier.size(16.dp)) },
                  label = { Text("Catalog & Banners", fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
                  modifier = Modifier.testTag("admin_tab_shop_catalog")
                )
                FilterChip(
                  selected = adminTab == 9,
                  onClick = { adminTab = 9 },
                  leadingIcon = { Icon(Icons.Default.ShoppingBag, contentDescription = null, modifier = Modifier.size(16.dp)) },
                  label = { Text("Shop Orders (${shopOrders.size})", fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
                  modifier = Modifier.testTag("admin_tab_shop_orders")
                )
              }
              2 -> {
                FilterChip(
                  selected = adminTab == 5,
                  onClick = { adminTab = 5 },
                  leadingIcon = { Icon(Icons.Default.AccountBalanceWallet, contentDescription = null, modifier = Modifier.size(16.dp)) },
                  label = {
                    Text(
                      if (pendingSettlementsCount > 0) "Settlements ($pendingSettlementsCount)" else "Settlements",
                      fontSize = 12.sp,
                      fontWeight = FontWeight.SemiBold
                    )
                  },
                  modifier = Modifier.testTag("admin_tab_settlements")
                )
                FilterChip(
                  selected = adminTab == 1,
                  onClick = { adminTab = 1 },
                  leadingIcon = { Icon(Icons.Default.Analytics, contentDescription = null, modifier = Modifier.size(16.dp)) },
                  label = { Text("KPIs", fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
                )
              }
              3 -> {
                FilterChip(
                  selected = adminTab == 4,
                  onClick = { adminTab = 4 },
                  leadingIcon = { Icon(Icons.Default.Campaign, contentDescription = null, modifier = Modifier.size(16.dp)) },
                  label = { Text("Broadcasts", fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
                )
                FilterChip(
                  selected = adminTab == 6,
                  onClick = { adminTab = 6 },
                  leadingIcon = { Icon(Icons.Default.HistoryEdu, contentDescription = null, modifier = Modifier.size(16.dp)) },
                  label = { Text("Audit Logs (${allLogs.size})", fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
                )
                FilterChip(
                  selected = adminTab == 10,
                  onClick = {
                    adminTab = 10
                    viewModel.refreshAdminAccounts()
                  },
                  leadingIcon = { Icon(Icons.Default.AdminPanelSettings, contentDescription = null, modifier = Modifier.size(16.dp)) },
                  label = { Text("Admins & Security", fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
                  modifier = Modifier.testTag("admin_tab_security")
                )
              }
            }
          }
        }
      }
    }
  ) { innerPadding ->
    val orderedAdminTabs = remember { listOf(0, 2, 3, 7, 8, 9, 5, 1, 4, 6, 10) }
    val syncCategoryForAdminTab: (Int) -> Int = { tab ->
      when (tab) {
        0, 2, 3 -> 0
        7, 8, 9 -> 1
        5, 1 -> 2
        else -> 3
      }
    }
    Box(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .consumeWindowInsets(innerPadding)
        .swipeToSwitchTab(
          onSwipeLeftToNext = {
            val idx = orderedAdminTabs.indexOf(adminTab).coerceAtLeast(0)
            if (idx < orderedAdminTabs.lastIndex) {
              val nextTab = orderedAdminTabs[idx + 1]
              adminTab = nextTab
              selectedCategoryTab = syncCategoryForAdminTab(nextTab)
            }
          },
          onSwipeRightToPrevious = {
            val idx = orderedAdminTabs.indexOf(adminTab).coerceAtLeast(0)
            if (idx > 0) {
              val prevTab = orderedAdminTabs[idx - 1]
              adminTab = prevTab
              selectedCategoryTab = syncCategoryForAdminTab(prevTab)
            }
          }
        )
    ) {
    if (adminTab == 7) {
      AdminShopProductsTab(
        shopViewModel = shopViewModel,
        externalBannerMessage = shopProductBannerMsg,
        onClearExternalBanner = { shopProductBannerMsg = null },
        onOpenProductForm = { product ->
          editingProduct = product
          showProductForm = true
        },
        modifier = Modifier.fillMaxSize()
      )
    } else if (adminTab == 8) {
      AdminShopCatalogConfigTab(shopViewModel = shopViewModel, modifier = Modifier.fillMaxSize())
    } else if (adminTab == 9) {
      AdminShopOrdersTab(shopViewModel = shopViewModel, modifier = Modifier.fillMaxSize())
    } else {
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .background(MaterialTheme.colorScheme.background),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
      when (adminTab) {
        0 -> {
          // APPROVAL REQUESTS ENGINE
          item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
              Text("Approval Requests Queue", fontWeight = FontWeight.Bold, fontSize = 16.sp)
              Text(
                "Audit workshop additions and revisions. Approved services & offers automatically go LIVE to customers.",
                fontSize = 12.sp,
                color = AutomotiveGray
              )

              // High-Density Platform Oversight KPI Grid
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
              ) {
                AdminMetricCard(
                  title = "Pending Audits",
                  value = "$pendingCount",
                  subtext = if (pendingCount > 0) "Requires action" else "Queue clear",
                  icon = Icons.Default.PendingActions,
                  trendTag = if (pendingCount > 0) "Review" else "Clear",
                  color = if (pendingCount > 0) StatusOrange else StatusGreen,
                  modifier = Modifier.weight(1f)
                )
                AdminMetricCard(
                  title = "Live Catalog",
                  value = "${allRequests.count { it.status == ApprovalStatus.APPROVED }}",
                  subtext = "Approved additions",
                  icon = Icons.Default.Verified,
                  trendTag = "Active",
                  color = StatusGreen,
                  modifier = Modifier.weight(1f)
                )
              }

              // Filter Chips
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                  selected = filterStatus == ApprovalStatus.PENDING,
                  onClick = { filterStatus = ApprovalStatus.PENDING },
                  label = { Text("Pending ($pendingCount)", fontSize = 11.5.sp) }
                )
                FilterChip(
                  selected = filterStatus == ApprovalStatus.APPROVED,
                  onClick = { filterStatus = ApprovalStatus.APPROVED },
                  label = { Text("Approved", fontSize = 11.5.sp) }
                )
                FilterChip(
                  selected = filterStatus == ApprovalStatus.REJECTED,
                  onClick = { filterStatus = ApprovalStatus.REJECTED },
                  label = { Text("Rejected", fontSize = 11.5.sp) }
                )
                FilterChip(
                  selected = filterStatus == null,
                  onClick = { filterStatus = null },
                  label = { Text("All (${allRequests.size + workshopRegistrations.size})", fontSize = 11.5.sp) }
                )
              }
              if (!adminVerificationMessage.isNullOrBlank()) {
                Surface(
                  color = StatusGreenBg,
                  shape = RoundedCornerShape(10.dp),
                  modifier = Modifier.fillMaxWidth()
                ) {
                  Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                  ) {
                    Text(
                      adminVerificationMessage!!,
                      fontSize = 12.sp,
                      color = StatusGreen,
                      fontWeight = FontWeight.SemiBold,
                      modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { viewModel.clearAdminVerificationMessage() }) {
                      Icon(Icons.Default.Close, contentDescription = "Dismiss message", tint = StatusGreen, modifier = Modifier.size(18.dp))
                    }
                  }
                }
              }
            }
          }

          if (filteredWorkshopRegs.isNotEmpty()) {
            item {
              Text(
                "New Workshop Account Verifications (${filteredWorkshopRegs.size})",
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                color = NandhiRed
              )
            }
            items(filteredWorkshopRegs, key = { "wsreg_${it.referenceNumber}" }) { reg ->
              Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth().testTag("workshop_reg_card_${reg.referenceNumber}")
              ) {
                Column(modifier = Modifier.padding(16.dp)) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    Surface(shape = RoundedCornerShape(6.dp), color = StatusBlueBg) {
                      Text(
                        "Ref: ${reg.referenceNumber}",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, color = StatusBlue),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                      )
                    }
                    Surface(
                      shape = RoundedCornerShape(6.dp),
                      color = when (reg.status) {
                        ApprovalStatus.APPROVED -> StatusGreenBg
                        ApprovalStatus.PENDING -> StatusOrangeBg
                        ApprovalStatus.REJECTED -> Color(0xFFFEE2E2)
                      }
                    ) {
                      Text(
                        text = if (reg.status == ApprovalStatus.PENDING) "UNDER VERIFICATION" else reg.status.display,
                        style = MaterialTheme.typography.labelSmall.copy(
                          fontWeight = FontWeight.Bold,
                          color = when (reg.status) {
                            ApprovalStatus.APPROVED -> StatusGreen
                            ApprovalStatus.PENDING -> StatusOrange
                            ApprovalStatus.REJECTED -> NandhiRed
                          }
                        ),
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                      )
                    }
                  }
                  Spacer(modifier = Modifier.height(8.dp))
                  Text(reg.workshopName, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                  Text("Owner: ${reg.ownerName}", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                  Text("Email: ${reg.email} • Phone: ${reg.phone}", fontSize = 12.sp, color = AutomotiveGray)
                  if (reg.address.isNotBlank() || reg.city.isNotBlank()) {
                    Text(
                      "Location: ${listOf(reg.address, reg.city, reg.state).filter { it.isNotBlank() }.joinToString(", ")}",
                      fontSize = 12.sp,
                      color = AutomotiveGray
                    )
                  }
                  if (reg.gstNumber.isNotBlank()) {
                    Text("GSTIN: ${reg.gstNumber}", fontSize = 11.5.sp, color = AutomotiveGray)
                  }
                  Text("Submitted: ${reg.createdAt} • Owner Mail: ${reg.emailNotificationStatus}", fontSize = 11.sp, color = AutomotiveGray)
                  if (!reg.rejectionReason.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Surface(shape = RoundedCornerShape(6.dp), color = Color(0xFFFEF2F2), modifier = Modifier.fillMaxWidth()) {
                      Text("Rejection Reason: ${reg.rejectionReason}", fontSize = 11.5.sp, color = NandhiRed, modifier = Modifier.padding(8.dp))
                    }
                  }
                  if (reg.status == ApprovalStatus.PENDING) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                      OutlinedButton(
                        onClick = {
                          workshopRegRejectReason = ""
                          rejectingWorkshopReg = reg
                        },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = NandhiRed),
                        border = androidx.compose.foundation.BorderStroke(1.dp, NandhiRed.copy(alpha = 0.5f)),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.weight(1f).testTag("reject_wsreg_${reg.referenceNumber}")
                      ) {
                        Text("Reject", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                      }
                      Button(
                        onClick = { viewModel.approveWorkshopRegistration(reg.referenceNumber) },
                        colors = ButtonDefaults.buttonColors(containerColor = StatusGreen, contentColor = Color.White),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.weight(1f).testTag("approve_wsreg_${reg.referenceNumber}")
                      ) {
                        Text("Approve & Go Live", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                      }
                    }
                  }
                }
              }
            }
          }

          if (filteredRequests.isEmpty() && filteredWorkshopRegs.isEmpty()) {
            item {
              Box(modifier = Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
                Text("No requests found under this status filter.", color = AutomotiveGray)
              }
            }
          } else {
            items(filteredRequests) { req ->
              Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth().testTag("approval_req_${req.id}")
              ) {
                Column(modifier = Modifier.padding(16.dp)) {
                  // Request Header: Type & Status
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    Surface(
                      shape = RoundedCornerShape(6.dp),
                      color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                      Text(
                        req.requestType.display,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                      )
                    }

                    Surface(
                      shape = RoundedCornerShape(6.dp),
                      color = when (req.status) {
                        ApprovalStatus.APPROVED -> StatusGreenBg
                        ApprovalStatus.PENDING -> StatusOrangeBg
                        ApprovalStatus.REJECTED -> Color(0xFFFEE2E2)
                      }
                    ) {
                      Text(
                        text = req.status.display,
                        style = MaterialTheme.typography.labelSmall.copy(
                          fontWeight = FontWeight.Bold,
                          color = when (req.status) {
                            ApprovalStatus.APPROVED -> StatusGreen
                            ApprovalStatus.PENDING -> StatusOrange
                            ApprovalStatus.REJECTED -> NandhiRed
                          }
                        ),
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                      )
                    }
                  }

                  Spacer(modifier = Modifier.height(8.dp))
                  Text(req.title, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                  Text("Workshop: ${req.workshopName}", fontSize = 12.sp, color = AutomotiveGray, fontWeight = FontWeight.SemiBold)
                  Text("Submitted: ${req.createdAt}", fontSize = 11.sp, color = AutomotiveGray)

                  if (req.previousValue != null) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("Previous: ${req.previousValue}", fontSize = 11.5.sp, color = AutomotiveGray)
                  }
                  Spacer(modifier = Modifier.height(2.dp))
                  Text("Proposed: ${req.proposedValue}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = NandhiRed)

                  if (!req.adminComments.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Surface(
                      shape = RoundedCornerShape(6.dp),
                      color = Color(0xFFFEF2F2),
                      modifier = Modifier.fillMaxWidth()
                    ) {
                      Text("Reason for Rejection: ${req.adminComments}", fontSize = 11.5.sp, color = NandhiRed, modifier = Modifier.padding(8.dp))
                    }
                  }

                  Spacer(modifier = Modifier.height(12.dp))

                  // Actions for Pending Requests
                  if (req.status == ApprovalStatus.PENDING) {
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                      OutlinedButton(
                        onClick = {
                          rejectionReason = ""
                          rejectingRequest = req
                        },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = NandhiRed),
                        border = androidx.compose.foundation.BorderStroke(1.dp, NandhiRed.copy(alpha = 0.5f)),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        modifier = Modifier.weight(1f).testTag("reject_req_btn_${req.id}")
                      ) {
                        Text("Reject", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                      }

                      Button(
                        onClick = { viewModel.approveApprovalRequest(req.id) },
                        colors = ButtonDefaults.buttonColors(
                          containerColor = StatusGreen,
                          contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        modifier = Modifier.weight(1f).testTag("approve_req_btn_${req.id}")
                      ) {
                        Text("Approve", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, softWrap = false)
                      }
                    }
                  } else {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                      TextButton(onClick = { viewingRequestDetails = req }) {
                        Text("View Audit Details", fontSize = 12.sp)
                      }
                    }
                  }
                }
              }
            }
          }
        }

        1 -> {
          // KPIS & PLATFORM METRICS
          item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
              Text(
                "Executive Platform Oversight",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
              )

              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AdminMetricCard(
                  title = "Platform Gross Volume",
                  value = "₹${stats.totalPlatformRevenue}",
                  subtext = "Marketplace GMV volume",
                  icon = Icons.Default.CurrencyRupee,
                  trendTag = "+18% MoM",
                  color = StatusGreen,
                  modifier = Modifier.weight(1f)
                )
                AdminMetricCard(
                  title = "Platform Fee (10%)",
                  value = "₹${stats.platformCommissionEarned}",
                  subtext = "Retained net revenue",
                  icon = Icons.Default.AccountBalanceWallet,
                  trendTag = "Net Revenue",
                  color = Color(0xFF7E22CE),
                  modifier = Modifier.weight(1f)
                )
              }
              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AdminMetricCard(
                  title = "Partner Garages",
                  value = "${allWorkshops.size}",
                  subtext = "${allWorkshops.count { it.isVerified }} verified centres",
                  icon = Icons.Default.Storefront,
                  trendTag = "Active",
                  color = StatusBlue,
                  modifier = Modifier.weight(1f)
                )
                AdminMetricCard(
                  title = "Total Bookings",
                  value = "${allBookings.size}",
                  subtext = "${allBookings.count { it.isPaid }} paid settlements",
                  icon = Icons.Default.ReceiptLong,
                  trendTag = "Orders",
                  color = NandhiRed,
                  modifier = Modifier.weight(1f)
                )
              }
            }
          }
        }

        2 -> {
          // ADMIN -> WORKSHOPS & SERVICES MANAGEMENT MODULE
          item {
            AdminWorkshopsManagement(viewModel = viewModel)
          }
        }

        3 -> {
          // ALL BOOKINGS
          item {
            Text("All Marketplace Bookings (${allBookings.size})", fontWeight = FontWeight.Bold, fontSize = 15.sp)
          }

          items(allBookings) { b ->
            Card(
              shape = RoundedCornerShape(12.dp),
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
              modifier = Modifier.fillMaxWidth()
            ) {
              Column(modifier = Modifier.padding(14.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                  Text(b.bookingNumber, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                  StatusBadge(status = b.status)
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text("Workshop: ${b.workshopName}", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Text("Customer: ${b.customerName} • ${b.vehicle.make} ${b.vehicle.model}", fontSize = 12.sp, color = AutomotiveGray)
                Text("Services: ${b.services.joinToString { it.name }}", fontSize = 11.5.sp)
                Spacer(modifier = Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                  Text("Total: ₹${b.totalAmount} (${if (b.isPaid) "PAID" else "UNPAID"})", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                  Text("10% Comm: ₹${(b.totalAmount * 0.10).toInt()}", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF7E22CE))
                }
              }
            }
          }
        }

        4 -> {
          // BROADCAST PUSH NOTIFICATIONS ENGINE
          item {
            Card(
              shape = RoundedCornerShape(16.dp),
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
              elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
              modifier = Modifier.fillMaxWidth()
            ) {
              Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Box(
                      modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF7E22CE)),
                      contentAlignment = Alignment.Center
                    ) {
                      Icon(Icons.Default.Campaign, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                      Text("Broadcast Push Engine", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                      Text("Dispatch real-time messages to Customer & Workshop Owners", fontSize = 12.sp, color = AutomotiveGray)
                    }
                  }

                  Button(
                    onClick = {
                      broadcastAudience = BroadcastAudience.ALL_USERS
                      showBroadcastDialog = true
                    },
                    colors = ButtonDefaults.buttonColors(
                      containerColor = Color(0xFF7E22CE),
                      contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("admin_new_broadcast_button")
                  ) {
                    Icon(Icons.Default.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Push All", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, softWrap = false)
                  }
                }

                // Separate Direct Push Controls for Customer Owners vs Workshop Owners
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                  Button(
                    onClick = {
                      broadcastAudience = BroadcastAudience.CUSTOMERS_ONLY
                      showBroadcastDialog = true
                    },
                    colors = ButtonDefaults.buttonColors(
                      containerColor = StatusBlue,
                      contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier.weight(1f).testTag("admin_push_customers_button")
                  ) {
                    Icon(Icons.Default.Person, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text("Push Customer Owners", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, softWrap = false)
                  }

                  Button(
                    onClick = {
                      broadcastAudience = BroadcastAudience.WORKSHOPS_ONLY
                      showBroadcastDialog = true
                    },
                    colors = ButtonDefaults.buttonColors(
                      containerColor = NandhiRed,
                      contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier.weight(1f).testTag("admin_push_workshops_button")
                  ) {
                    Icon(Icons.Default.Storefront, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text("Push Workshop Owners", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, softWrap = false)
                  }
                }
              }
            }
          }

          val filteredBroadcasts = if (broadcastFilterAudience == null) allBroadcasts
          else allBroadcasts.filter { it.targetAudience == broadcastFilterAudience }

          item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Text("Dispatched Broadcast Feeds (${filteredBroadcasts.size})", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text("Live Cloud Delivery", fontSize = 11.sp, color = StatusGreen, fontWeight = FontWeight.SemiBold)
              }

              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
              ) {
                FilterChip(
                  selected = broadcastFilterAudience == null,
                  onClick = { broadcastFilterAudience = null },
                  label = { Text("All (${allBroadcasts.size})", fontSize = 11.sp) }
                )
                FilterChip(
                  selected = broadcastFilterAudience == BroadcastAudience.CUSTOMERS_ONLY,
                  onClick = { broadcastFilterAudience = BroadcastAudience.CUSTOMERS_ONLY },
                  label = { Text("Customer Owners", fontSize = 11.sp) },
                  modifier = Modifier.testTag("filter_broadcast_customers")
                )
                FilterChip(
                  selected = broadcastFilterAudience == BroadcastAudience.WORKSHOPS_ONLY,
                  onClick = { broadcastFilterAudience = BroadcastAudience.WORKSHOPS_ONLY },
                  label = { Text("Workshop Owners", fontSize = 11.sp) },
                  modifier = Modifier.testTag("filter_broadcast_workshops")
                )
                FilterChip(
                  selected = broadcastFilterAudience == BroadcastAudience.ALL_USERS,
                  onClick = { broadcastFilterAudience = BroadcastAudience.ALL_USERS },
                  label = { Text("All Users", fontSize = 11.sp) }
                )
              }
            }
          }

          if (filteredBroadcasts.isEmpty()) {
            item {
              Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                Text("No broadcast notifications sent under this audience channel yet.", color = AutomotiveGray, fontSize = 13.sp)
              }
            }
          } else {
            items(filteredBroadcasts) { bc ->
              Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth().testTag("broadcast_card_${bc.id}")
              ) {
                Column(modifier = Modifier.padding(14.dp)) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                      Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = when (bc.category) {
                          BroadcastCategory.SPECIAL_OFFER -> NandhiRedSoft
                          BroadcastCategory.SYSTEM_UPDATE -> StatusBlueBg
                          BroadcastCategory.NEWS_FEED -> StatusGreenBg
                          BroadcastCategory.CRITICAL_ALERT -> StatusOrangeBg
                        }
                      ) {
                        Text(
                          text = bc.category.display,
                          fontSize = 10.sp,
                          fontWeight = FontWeight.Bold,
                          color = when (bc.category) {
                            BroadcastCategory.SPECIAL_OFFER -> NandhiRed
                            BroadcastCategory.SYSTEM_UPDATE -> StatusBlue
                            BroadcastCategory.NEWS_FEED -> StatusGreen
                            BroadcastCategory.CRITICAL_ALERT -> StatusOrange
                          },
                          modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                      }

                      val audLabel = when (bc.targetAudience) {
                        BroadcastAudience.CUSTOMERS_ONLY -> "Customer Owners"
                        BroadcastAudience.WORKSHOPS_ONLY -> "Workshop Owners"
                        BroadcastAudience.ALL_USERS -> "All Users"
                      }
                      val audBg = when (bc.targetAudience) {
                        BroadcastAudience.CUSTOMERS_ONLY -> StatusBlueBg
                        BroadcastAudience.WORKSHOPS_ONLY -> NandhiRedSoft
                        BroadcastAudience.ALL_USERS -> Color(0xFFF3E8FF)
                      }
                      val audFg = when (bc.targetAudience) {
                        BroadcastAudience.CUSTOMERS_ONLY -> StatusBlue
                        BroadcastAudience.WORKSHOPS_ONLY -> NandhiRed
                        BroadcastAudience.ALL_USERS -> Color(0xFF7E22CE)
                      }
                      Surface(shape = RoundedCornerShape(6.dp), color = audBg) {
                        Text(
                          text = audLabel,
                          fontSize = 10.sp,
                          fontWeight = FontWeight.Bold,
                          color = audFg,
                          modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                      }
                    }

                    Text(bc.timestamp, fontSize = 11.sp, color = AutomotiveGray)
                  }

                  Spacer(modifier = Modifier.height(8.dp))
                  Text(bc.title, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                  Spacer(modifier = Modifier.height(4.dp))
                  Text(bc.message, fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f))

                  if (!bc.promoCode.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                      shape = RoundedCornerShape(6.dp),
                      color = AutomotiveDarkCard,
                      border = androidx.compose.foundation.BorderStroke(1.dp, NandhiRed.copy(alpha = 0.5f))
                    ) {
                      Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                      ) {
                        Icon(Icons.Default.LocalOffer, contentDescription = null, tint = NandhiRed, modifier = Modifier.size(12.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("PROMO: ${bc.promoCode}", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 11.sp)
                      }
                    }
                  }

                  Spacer(modifier = Modifier.height(10.dp))
                  HorizontalDivider(color = AutomotiveBorder.copy(alpha = 0.5f))
                  Spacer(modifier = Modifier.height(8.dp))

                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    Text("Channel: ${bc.targetAudience.display}", fontSize = 11.sp, color = AutomotiveGray, fontWeight = FontWeight.Medium)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                      Icon(Icons.Default.People, contentDescription = null, tint = StatusBlue, modifier = Modifier.size(14.dp))
                      Spacer(modifier = Modifier.width(4.dp))
                      Text("${bc.recipientCount} Recipients", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = StatusBlue)
                    }
                  }
                }
              }
            }
          }
        }

        5 -> {
          // WORKSHOP SETTLEMENT WITHDRAWAL CONFIRMATIONS
          val filteredSettlements = if (settlementFilterStatus == null) allSettlements
          else allSettlements.filter { it.status == settlementFilterStatus }
          val totalPendingAmount = allSettlements
            .filter { it.status == SettlementWithdrawalStatus.PENDING_CONFIRMATION }
            .sumOf { it.amount }
          val totalConfirmedAmount = allSettlements
            .filter { it.status == SettlementWithdrawalStatus.CONFIRMED }
            .sumOf { it.amount }

          item {
            Card(
              shape = RoundedCornerShape(16.dp),
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
              elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
              modifier = Modifier.fillMaxWidth()
            ) {
              Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Box(
                    modifier = Modifier
                      .size(40.dp)
                      .clip(CircleShape)
                      .background(StatusGreenBg),
                    contentAlignment = Alignment.Center
                  ) {
                    Icon(Icons.Default.AccountBalanceWallet, contentDescription = null, tint = StatusGreen, modifier = Modifier.size(22.dp))
                  }
                  Spacer(modifier = Modifier.width(12.dp))
                  Column(modifier = Modifier.weight(1f)) {
                    Text("Workshop Settlement Payouts", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text("Verify bank details and confirm workshop payout withdrawals", fontSize = 12.sp, color = AutomotiveGray)
                  }
                }

                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                  AdminMetricCard(
                    title = "Pending Payouts",
                    value = "₹$totalPendingAmount",
                    subtext = "$pendingSettlementsCount request(s)",
                    icon = Icons.Default.PendingActions,
                    trendTag = if (pendingSettlementsCount > 0) "Action" else "Clear",
                    color = if (pendingSettlementsCount > 0) StatusOrange else StatusGreen,
                    modifier = Modifier.weight(1f)
                  )
                  AdminMetricCard(
                    title = "Confirmed Paid",
                    value = "₹$totalConfirmedAmount",
                    subtext = "${allSettlements.count { it.status == SettlementWithdrawalStatus.CONFIRMED }} settled",
                    icon = Icons.Default.Verified,
                    trendTag = "Disbursed",
                    color = StatusGreen,
                    modifier = Modifier.weight(1f)
                  )
                }

                Row(
                  modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                  horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                  FilterChip(
                    selected = settlementFilterStatus == SettlementWithdrawalStatus.PENDING_CONFIRMATION,
                    onClick = { settlementFilterStatus = SettlementWithdrawalStatus.PENDING_CONFIRMATION },
                    label = { Text("Pending ($pendingSettlementsCount)", fontSize = 11.5.sp) }
                  )
                  FilterChip(
                    selected = settlementFilterStatus == SettlementWithdrawalStatus.CONFIRMED,
                    onClick = { settlementFilterStatus = SettlementWithdrawalStatus.CONFIRMED },
                    label = { Text("Confirmed (${allSettlements.count { it.status == SettlementWithdrawalStatus.CONFIRMED }})", fontSize = 11.5.sp) }
                  )
                  FilterChip(
                    selected = settlementFilterStatus == SettlementWithdrawalStatus.REJECTED,
                    onClick = { settlementFilterStatus = SettlementWithdrawalStatus.REJECTED },
                    label = { Text("Rejected", fontSize = 11.5.sp) }
                  )
                  FilterChip(
                    selected = settlementFilterStatus == null,
                    onClick = { settlementFilterStatus = null },
                    label = { Text("All (${allSettlements.size})", fontSize = 11.5.sp) }
                  )
                }
              }
            }
          }

          if (filteredSettlements.isEmpty()) {
            item {
              Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth()
              ) {
                Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                  Text("No settlement withdrawal requests in this queue.", color = AutomotiveGray, fontSize = 13.sp)
                }
              }
            }
          } else {
            items(filteredSettlements, key = { it.id }) { settlement ->
              val (badgeBg, badgeFg) = when (settlement.status) {
                SettlementWithdrawalStatus.PENDING_CONFIRMATION -> StatusOrangeBg to StatusOrange
                SettlementWithdrawalStatus.CONFIRMED -> StatusGreenBg to StatusGreen
                SettlementWithdrawalStatus.REJECTED -> NandhiRedSoft to NandhiRed
              }
              Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth().testTag("admin_settlement_card_${settlement.id}")
              ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    Column(modifier = Modifier.weight(1f)) {
                      Text(settlement.workshopName, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                      Text("Req #${settlement.id} • ${settlement.createdAt}", fontSize = 11.sp, color = AutomotiveGray)
                    }
                    Surface(shape = RoundedCornerShape(6.dp), color = badgeBg) {
                      Text(
                        text = settlement.status.display,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = badgeFg,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                      )
                    }
                  }

                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    Text("Withdrawal Amount:", fontSize = 12.sp, color = AutomotiveGray)
                    Text("₹${settlement.amount}", fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, color = StatusGreen)
                  }

                  Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth()
                  ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                      Text("Beneficiary: ${settlement.accountHolderName.ifBlank { settlement.workshopName }}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                      Text("Bank: ${settlement.bankName} • A/C: ${settlement.accountNumberMasked}", fontSize = 11.5.sp, color = AutomotiveGray)
                      Text("IFSC: ${settlement.ifscCode.ifBlank { "N/A" }}${if (!settlement.upiId.isNullOrBlank()) " • UPI: ${settlement.upiId}" else ""}", fontSize = 11.5.sp, color = AutomotiveGray)
                    }
                  }

                  if (!settlement.transactionRef.isNullOrBlank()) {
                    Text("Bank UTR / Ref: ${settlement.transactionRef} (${settlement.confirmedAt ?: ""})", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = StatusGreen)
                  }
                  if (!settlement.adminNote.isNullOrBlank()) {
                    Text("Admin Note: ${settlement.adminNote}", fontSize = 11.5.sp, color = AutomotiveGray)
                  }

                  if (settlement.status == SettlementWithdrawalStatus.PENDING_CONFIRMATION) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                      OutlinedButton(
                        onClick = {
                          rejectingSettlement = settlement
                          settlementRejectReason = ""
                        },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = NandhiRed),
                        border = androidx.compose.foundation.BorderStroke(1.dp, NandhiRed),
                        modifier = Modifier.weight(1f).testTag("admin_reject_settlement_${settlement.id}")
                      ) {
                        Text("Reject & Refund", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                      }
                      Button(
                        onClick = {
                          confirmingSettlement = settlement
                          settlementRefInput = "IMPS${(100000..999999).random()}"
                          settlementNoteInput = ""
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = StatusGreen, contentColor = Color.White),
                        modifier = Modifier.weight(1f).testTag("admin_confirm_settlement_${settlement.id}")
                      ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Confirm & Pay", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, softWrap = false)
                      }
                    }
                  }
                }
              }
            }
          }
        }

        6 -> {
          // AUDIT LOGS & PLATFORM CHANGE TRACKER
          item {
            Card(
              shape = RoundedCornerShape(16.dp),
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
              elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
              modifier = Modifier.fillMaxWidth()
            ) {
              Column(modifier = Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Box(
                    modifier = Modifier
                      .size(40.dp)
                      .clip(CircleShape)
                      .background(AutomotiveDarkCard),
                    contentAlignment = Alignment.Center
                  ) {
                    Icon(Icons.Default.HistoryEdu, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
                  }
                  Spacer(modifier = Modifier.width(12.dp))
                  Column {
                    Text("Master Audit & Change Logs", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text("Tracks changes made by workshops, users & admins", fontSize = 12.sp, color = AutomotiveGray)
                  }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Filter Row
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                  horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                  FilterChip(
                    selected = logFilterType == null,
                    onClick = { logFilterType = null },
                    label = { Text("All Logs (${allLogs.size})", fontSize = 11.sp) }
                  )
                  FilterChip(
                    selected = logFilterType == AuditActionType.SERVICE_MODIFIED,
                    onClick = { logFilterType = AuditActionType.SERVICE_MODIFIED },
                    label = { Text("Services", fontSize = 11.sp) }
                  )
                  FilterChip(
                    selected = logFilterType == AuditActionType.WORKSHOP_PROFILE_UPDATED,
                    onClick = { logFilterType = AuditActionType.WORKSHOP_PROFILE_UPDATED },
                    label = { Text("Workshop Profile", fontSize = 11.sp) }
                  )
                  FilterChip(
                    selected = logFilterType == AuditActionType.PAYOUT_REQUESTED,
                    onClick = { logFilterType = AuditActionType.PAYOUT_REQUESTED },
                    label = { Text("Payouts", fontSize = 11.sp) }
                  )
                  FilterChip(
                    selected = logFilterType == AuditActionType.PAYMENT_PROCESSED,
                    onClick = { logFilterType = AuditActionType.PAYMENT_PROCESSED },
                    label = { Text("Payments", fontSize = 11.sp) }
                  )
                  FilterChip(
                    selected = logFilterType == AuditActionType.BOOKING_STATUS_CHANGED,
                    onClick = { logFilterType = AuditActionType.BOOKING_STATUS_CHANGED },
                    label = { Text("Status Changes", fontSize = 11.sp) }
                  )
                  FilterChip(
                    selected = logFilterType == AuditActionType.BROADCAST_SENT,
                    onClick = { logFilterType = AuditActionType.BROADCAST_SENT },
                    label = { Text("Broadcasts", fontSize = 11.sp) }
                  )
                  FilterChip(
                    selected = logFilterType == AuditActionType.BANKING_DETAILS_MODIFIED,
                    onClick = { logFilterType = AuditActionType.BANKING_DETAILS_MODIFIED },
                    label = { Text("Bank Details", fontSize = 11.sp) }
                  )
                }
              }
            }
          }

          val displayedLogs = if (logFilterType == null) allLogs else allLogs.filter { it.actionType == logFilterType }

          if (displayedLogs.isEmpty()) {
            item {
              Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                Text("No change logs under selected filter.", color = AutomotiveGray, fontSize = 13.sp)
              }
            }
          } else {
            items(displayedLogs) { log ->
              Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth().testTag("audit_log_card_${log.id}")
              ) {
                Column(modifier = Modifier.padding(14.dp)) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    Surface(
                      shape = RoundedCornerShape(6.dp),
                      color = when (log.actionType) {
                        AuditActionType.SERVICE_ADDED, AuditActionType.SERVICE_MODIFIED -> StatusBlueBg
                        AuditActionType.WORKSHOP_APPROVED, AuditActionType.WORKSHOP_CREATED -> StatusGreenBg
                        AuditActionType.PAYOUT_REQUESTED, AuditActionType.PAYMENT_PROCESSED -> Color(0xFFF3E8FF)
                        AuditActionType.BOOKING_STATUS_CHANGED -> NandhiRedSoft
                        AuditActionType.BROADCAST_SENT -> StatusOrangeBg
                        else -> MaterialTheme.colorScheme.surfaceVariant
                      }
                    ) {
                      Text(
                        text = log.actionType.display,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = when (log.actionType) {
                          AuditActionType.SERVICE_ADDED, AuditActionType.SERVICE_MODIFIED -> StatusBlue
                          AuditActionType.WORKSHOP_APPROVED, AuditActionType.WORKSHOP_CREATED -> StatusGreen
                          AuditActionType.PAYOUT_REQUESTED, AuditActionType.PAYMENT_PROCESSED -> Color(0xFF7E22CE)
                          AuditActionType.BOOKING_STATUS_CHANGED -> NandhiRed
                          AuditActionType.BROADCAST_SENT -> StatusOrange
                          else -> AutomotiveBlack
                        },
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                      )
                    }

                    Text(log.timestamp, fontSize = 11.sp, color = AutomotiveGray)
                  }

                  Spacer(modifier = Modifier.height(8.dp))
                  Text(log.entityName, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                  Spacer(modifier = Modifier.height(4.dp))
                  Text(log.description, fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f))

                  if (log.previousValue != null || log.newValue != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                      if (log.previousValue != null) {
                        Surface(shape = RoundedCornerShape(4.dp), color = NandhiRedSoft) {
                          Text(
                            "Prev: ${log.previousValue}",
                            fontSize = 10.5.sp,
                            color = NandhiRed,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                          )
                        }
                      }
                      if (log.newValue != null) {
                        Surface(shape = RoundedCornerShape(4.dp), color = StatusGreenBg) {
                          Text(
                            "New: ${log.newValue}",
                            fontSize = 10.5.sp,
                            color = StatusGreen,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                          )
                        }
                      }
                    }
                  }

                  Spacer(modifier = Modifier.height(10.dp))
                  HorizontalDivider(color = AutomotiveBorder.copy(alpha = 0.5f))
                  Spacer(modifier = Modifier.height(8.dp))

                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                      Icon(Icons.Default.Person, contentDescription = null, tint = AutomotiveGray, modifier = Modifier.size(13.dp))
                      Spacer(modifier = Modifier.width(4.dp))
                      Text(log.actorName, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                    }

                    Surface(
                      shape = RoundedCornerShape(4.dp),
                      color = when (log.actorRole) {
                        UserRole.ADMIN -> Color(0xFFF3E8FF)
                        UserRole.WORKSHOP_PARTNER -> NandhiRedSoft
                        UserRole.CUSTOMER -> StatusBlueBg
                      }
                    ) {
                      Text(
                        text = log.actorRole.name,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = when (log.actorRole) {
                          UserRole.ADMIN -> Color(0xFF7E22CE)
                          UserRole.WORKSHOP_PARTNER -> NandhiRed
                          UserRole.CUSTOMER -> StatusBlue
                        },
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                      )
                    }
                  }
                }
              }
            }
          }
        }

        10 -> {
          // ADMIN SECURITY, PASSWORD & MASTER ADMIN ACCOUNT CREATION
          item {
            Card(
              shape = RoundedCornerShape(16.dp),
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
              modifier = Modifier.fillMaxWidth()
            ) {
              Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Icon(Icons.Default.LockReset, contentDescription = null, tint = Color(0xFF7E22CE))
                  Spacer(modifier = Modifier.width(8.dp))
                  Text("Admin Security & Cloud Password", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }
                Text(
                  "Update your Admin password on Firebase Cloud Auth so the new password works across all devices.",
                  fontSize = 12.sp,
                  color = AutomotiveGray
                )
                Button(
                  onClick = { showChangePasswordDialog = true },
                  colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7E22CE), contentColor = Color.White),
                  shape = RoundedCornerShape(10.dp),
                  modifier = Modifier.fillMaxWidth().testTag("admin_change_password_button")
                ) {
                  Icon(Icons.Default.Password, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("Change My Admin Password", color = Color.White, fontWeight = FontWeight.Bold)
                }
              }
            }
          }

          item {
            Card(
              shape = RoundedCornerShape(16.dp),
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
              modifier = Modifier.fillMaxWidth()
            ) {
              Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text("Admin Login Access (${adminAccounts.size})", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text(
                      if (isRootAdmin) {
                        "Master Owner / Support access active. You can create new Admin accounts."
                      } else {
                        "Full Admin oversight active. New Admin creation is restricted to Master Owner & Support accounts."
                      },
                      fontSize = 11.5.sp,
                      color = AutomotiveGray
                    )
                  }
                  if (isRootAdmin) {
                    Button(
                      onClick = { showCreateAdminDialog = true },
                      colors = ButtonDefaults.buttonColors(containerColor = NandhiRed, contentColor = Color.White),
                      shape = RoundedCornerShape(10.dp),
                      modifier = Modifier.testTag("open_create_admin_btn")
                    ) {
                      Icon(Icons.Default.PersonAdd, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                      Spacer(modifier = Modifier.width(4.dp))
                      Text("Add Admin", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                  }
                }
              }
            }
          }

          items(adminAccounts) { acc ->
            Card(
              shape = RoundedCornerShape(12.dp),
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
              modifier = Modifier.fillMaxWidth()
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(acc.name.ifBlank { acc.email }, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Surface(
                      shape = RoundedCornerShape(6.dp),
                      color = if (acc.isRootAdmin) Color(0xFFF3E8FF) else StatusBlueBg
                    ) {
                      Text(
                        if (acc.isRootAdmin) "MASTER" else "SUB-ADMIN",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (acc.isRootAdmin) Color(0xFF7E22CE) else StatusBlue,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                      )
                    }
                  }
                  Text(acc.email, fontSize = 12.sp, color = AutomotiveGray)
                  if (acc.phone.isNotBlank()) {
                    Text(acc.phone, fontSize = 11.5.sp, color = StatusBlue)
                  }
                }
                if (isRootAdmin && !acc.isRootAdmin) {
                  Switch(
                    checked = acc.isActive,
                    onCheckedChange = { enabled ->
                      viewModel.toggleSubAdminStatus(acc.uid, enabled)
                    }
                  )
                } else {
                  Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (acc.isActive) StatusGreenBg else Color(0xFFFEE2E2)
                  ) {
                    Text(
                      if (acc.isActive) "ACTIVE" else "DISABLED",
                      fontSize = 10.sp,
                      fontWeight = FontWeight.Bold,
                      color = if (acc.isActive) StatusGreen else NandhiRed,
                      modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                  }
                }
              }
            }
          }
        }
      }
    }
    }
    }
  }

  // Reject Request Dialog (Requires mandatory reason)
  if (rejectingRequest != null) {
    val req = rejectingRequest!!
    AlertDialog(
      onDismissRequest = { rejectingRequest = null },
      confirmButton = {
        Button(
          onClick = {
            if (rejectionReason.isNotBlank()) {
              viewModel.rejectApprovalRequest(req.id, rejectionReason.trim())
              rejectingRequest = null
            }
          },
          enabled = rejectionReason.isNotBlank(),
          colors = ButtonDefaults.buttonColors(
            containerColor = NandhiRed,
            contentColor = Color.White
          ),
          modifier = Modifier.testTag("confirm_reject_button")
        ) {
          Text("Confirm Rejection", color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
        }
      },
      dismissButton = {
        TextButton(onClick = { rejectingRequest = null }) { Text("Cancel") }
      },
      title = { Text("Reject Approval Request", fontWeight = FontWeight.Bold) },
      text = {
        Column(
          modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding(),
          verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          Text("Provide a mandatory reason for rejecting '${req.title}'. The workshop owner will receive this feedback so they can correct and resubmit:", fontSize = 12.5.sp)
          OutlinedTextField(
            value = rejectionReason,
            onValueChange = { rejectionReason = it },
            label = { Text("Reason for Rejection (Required)") },
            placeholder = { Text("e.g. Price exceeds regional guideline, missing warranty clause...") },
            minLines = 3,
            modifier = Modifier.fillMaxWidth().testTag("rejection_reason_input")
          )
        }
      }
    )
  }

  if (rejectingWorkshopReg != null) {
    val reg = rejectingWorkshopReg!!
    AlertDialog(
      onDismissRequest = { rejectingWorkshopReg = null },
      confirmButton = {
        Button(
          onClick = {
            if (workshopRegRejectReason.isNotBlank()) {
              viewModel.rejectWorkshopRegistration(reg.referenceNumber, workshopRegRejectReason.trim())
              rejectingWorkshopReg = null
            }
          },
          enabled = workshopRegRejectReason.isNotBlank(),
          colors = ButtonDefaults.buttonColors(containerColor = NandhiRed, contentColor = Color.White),
          modifier = Modifier.testTag("confirm_reject_wsreg_button")
        ) {
          Text("Reject Application", color = Color.White, fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = { rejectingWorkshopReg = null }) { Text("Cancel") }
      },
      title = { Text("Reject Workshop Application", fontWeight = FontWeight.Bold) },
      text = {
        Column(
          modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding(),
          verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          Text(
            "Provide a mandatory reason for rejecting '${reg.workshopName}' (Ref: ${reg.referenceNumber}). An email will be sent to ${reg.email} and no live account will be created.",
            fontSize = 12.5.sp
          )
          OutlinedTextField(
            value = workshopRegRejectReason,
            onValueChange = { workshopRegRejectReason = it },
            label = { Text("Verification Rejection Reason *") },
            minLines = 3,
            modifier = Modifier.fillMaxWidth().testTag("wsreg_rejection_reason_input")
          )
        }
      }
    )
  }

  // Audit Details Dialog
  if (viewingRequestDetails != null) {
    val req = viewingRequestDetails!!
    AlertDialog(
      onDismissRequest = { viewingRequestDetails = null },
      confirmButton = {
        Button(onClick = { viewingRequestDetails = null }) { Text("Close") }
      },
      title = { Text(req.title, fontWeight = FontWeight.Bold) },
      text = {
        Column(
          modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding(),
          verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Text("Type: ${req.requestType.display}", fontSize = 12.sp)
          Text("Workshop: ${req.workshopName}", fontSize = 12.sp)
          Text("Submitted: ${req.createdAt}", fontSize = 12.sp)
          Text("Status: ${req.status.display}", fontWeight = FontWeight.Bold, fontSize = 12.sp)
          if (req.previousValue != null) {
            Text("Previous: ${req.previousValue}", fontSize = 12.sp, color = AutomotiveGray)
          }
          Text("Proposed: ${req.proposedValue}", fontSize = 12.sp, fontWeight = FontWeight.Bold)
          if (!req.adminComments.isNullOrBlank()) {
            Text("Admin Notes: ${req.adminComments}", fontSize = 12.sp, color = NandhiRed)
          }
        }
      }
    )
  }

  // Admin Broadcast Push Dispatch Dialog
  if (showBroadcastDialog) {
    AlertDialog(
      onDismissRequest = { showBroadcastDialog = false },
      title = {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Default.Campaign, contentDescription = null, tint = Color(0xFF7E22CE), modifier = Modifier.size(24.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text("Send Broadcast Push", fontWeight = FontWeight.Bold)
        }
      },
      text = {
        Column(
          modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding(),
          verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          Text(
            "Send real-time broadcast message, offer notification, or platform news to users.",
            fontSize = 12.sp,
            color = AutomotiveGray
          )

          OutlinedTextField(
            value = broadcastTitle,
            onValueChange = { broadcastTitle = it },
            label = { Text("Notification Title") },
            placeholder = { Text("e.g. Monsoon Service Camp 20% Off") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("broadcast_title_input")
          )

          OutlinedTextField(
            value = broadcastMessage,
            onValueChange = { broadcastMessage = it },
            label = { Text("Message Body") },
            placeholder = { Text("Enter the full broadcast message content...") },
            minLines = 3,
            modifier = Modifier.fillMaxWidth().testTag("broadcast_message_input")
          )

          Text("Target Owner Audience:", fontWeight = FontWeight.Bold, fontSize = 12.sp)
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            listOf(
              BroadcastAudience.CUSTOMERS_ONLY to "Customer Owners",
              BroadcastAudience.WORKSHOPS_ONLY to "Workshop Owners",
              BroadcastAudience.ALL_USERS to "All Users"
            ).forEach { (aud, label) ->
              FilterChip(
                selected = broadcastAudience == aud,
                onClick = { broadcastAudience = aud },
                label = { Text(label, fontSize = 11.sp) },
                modifier = Modifier.testTag("audience_chip_${aud.name}")
              )
            }
          }

          Text("Category:", fontWeight = FontWeight.Bold, fontSize = 12.sp)
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            BroadcastCategory.values().forEach { cat ->
              FilterChip(
                selected = broadcastCategory == cat,
                onClick = { broadcastCategory = cat },
                label = { Text(cat.display, fontSize = 11.sp) }
              )
            }
          }

          OutlinedTextField(
            value = broadcastPromo,
            onValueChange = { broadcastPromo = it },
            label = { Text("Promo Code (Optional)") },
            placeholder = { Text("e.g. MONSOON20") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("broadcast_promo_input")
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            if (broadcastTitle.isNotBlank() && broadcastMessage.isNotBlank()) {
              viewModel.sendBroadcastNotification(
                title = broadcastTitle.trim(),
                message = broadcastMessage.trim(),
                targetAudience = broadcastAudience,
                category = broadcastCategory,
                promoCode = broadcastPromo.trim().ifBlank { null }
              )
              showBroadcastDialog = false
              broadcastTitle = ""
              broadcastMessage = ""
              broadcastPromo = ""
            }
          },
          enabled = broadcastTitle.isNotBlank() && broadcastMessage.isNotBlank(),
          colors = ButtonDefaults.buttonColors(
            containerColor = Color(0xFF7E22CE),
            contentColor = Color.White
          ),
          modifier = Modifier.testTag("confirm_send_broadcast_button")
        ) {
          Icon(Icons.Default.Send, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Dispatch Push", color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
        }
      },
      dismissButton = {
        TextButton(onClick = { showBroadcastDialog = false }) {
          Text("Cancel")
        }
      }
    )
  }

  // Confirm Settlement Payout Dialog
  if (confirmingSettlement != null) {
    val item = confirmingSettlement!!
    AlertDialog(
      onDismissRequest = { confirmingSettlement = null },
      title = {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Default.CheckCircle, contentDescription = null, tint = StatusGreen)
          Spacer(modifier = Modifier.width(8.dp))
          Text("Confirm Settlement Payout", fontWeight = FontWeight.Bold)
        }
      },
      text = {
        Column(
          modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding(),
          verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          Text(
            "Confirm bank transfer of ₹${item.amount} to ${item.workshopName} (${item.bankName} ${item.accountNumberMasked}).",
            fontSize = 12.5.sp
          )
          OutlinedTextField(
            value = settlementRefInput,
            onValueChange = { settlementRefInput = it },
            label = { Text("Bank UTR / IMPS / NEFT Ref *") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("admin_settlement_utr_input")
          )
          OutlinedTextField(
            value = settlementNoteInput,
            onValueChange = { settlementNoteInput = it },
            label = { Text("Remarks (Optional)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("admin_settlement_note_input")
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            if (settlementRefInput.isNotBlank()) {
              viewModel.confirmSettlementWithdrawal(item.id, settlementRefInput, settlementNoteInput)
              confirmingSettlement = null
            }
          },
          enabled = settlementRefInput.isNotBlank(),
          colors = ButtonDefaults.buttonColors(containerColor = StatusGreen, contentColor = Color.White),
          modifier = Modifier.testTag("admin_confirm_settlement_submit")
        ) {
          Text("Confirm Payout", color = Color.White, fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = { confirmingSettlement = null }) { Text("Cancel") }
      }
    )
  }

  // Reject Settlement Payout Dialog
  if (rejectingSettlement != null) {
    val item = rejectingSettlement!!
    AlertDialog(
      onDismissRequest = { rejectingSettlement = null },
      title = { Text("Reject & Refund Settlement", fontWeight = FontWeight.Bold) },
      text = {
        Column(
          modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding(),
          verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          Text(
            "Rejecting ₹${item.amount} for ${item.workshopName} will immediately refund ₹${item.amount} back to their workshop wallet.",
            fontSize = 12.5.sp
          )
          OutlinedTextField(
            value = settlementRejectReason,
            onValueChange = { settlementRejectReason = it },
            label = { Text("Rejection Reason *") },
            placeholder = { Text("e.g. IFSC mismatch, bank account verification pending") },
            minLines = 2,
            modifier = Modifier.fillMaxWidth().testTag("admin_reject_settlement_reason_input")
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            if (settlementRejectReason.isNotBlank()) {
              viewModel.rejectSettlementWithdrawal(item.id, settlementRejectReason)
              rejectingSettlement = null
            }
          },
          enabled = settlementRejectReason.isNotBlank(),
          colors = ButtonDefaults.buttonColors(containerColor = NandhiRed, contentColor = Color.White),
          modifier = Modifier.testTag("admin_reject_settlement_submit")
        ) {
          Text("Confirm Reject & Refund", color = Color.White, fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = { rejectingSettlement = null }) { Text("Cancel") }
      }
    )
  }

  if (showChangePasswordDialog) {
    ChangePasswordDialog(
      onDismiss = { showChangePasswordDialog = false },
      onSubmit = { curPass, newPass, onDone ->
        viewModel.changePassword(curPass, newPass, onDone)
      }
    )
  }

  if (showCreateAdminDialog && isRootAdmin) {
    var adminName by remember { mutableStateOf("") }
    var adminEmail by remember { mutableStateOf("") }
    var adminPhone by remember { mutableStateOf("") }
    var adminPass by remember { mutableStateOf("Asdfg@54321") }
    var isCreating by remember { mutableStateOf(false) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var createSuccess by remember { mutableStateOf(false) }

    AlertDialog(
      onDismissRequest = { showCreateAdminDialog = false },
      title = { Text("Create Authorized Admin Account", fontWeight = FontWeight.Bold, fontSize = 17.sp) },
      text = {
        Column(
          modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding(),
          verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          Text(
            "Only owner & support master accounts can create new Admin logins. Created admins share full approval, workshop & shop oversight privileges.",
            fontSize = 12.sp,
            color = AutomotiveGray
          )
          if (statusMsg != null) {
            Surface(
              shape = RoundedCornerShape(8.dp),
              color = if (createSuccess) StatusGreenBg else Color(0xFFFEE2E2)
            ) {
              Text(
                statusMsg!!,
                color = if (createSuccess) StatusGreen else NandhiRed,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(10.dp)
              )
            }
          }
          OutlinedTextField(
            value = adminName,
            onValueChange = { adminName = it; statusMsg = null },
            label = { Text("Full Name *") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
          )
          OutlinedTextField(
            value = adminEmail,
            onValueChange = { adminEmail = it; statusMsg = null },
            label = { Text("Admin Email Address *") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
          )
          OutlinedTextField(
            value = adminPhone,
            onValueChange = { adminPhone = it; statusMsg = null },
            label = { Text("Phone Number (Optional)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
          )
          OutlinedTextField(
            value = adminPass,
            onValueChange = { adminPass = it; statusMsg = null },
            label = { Text("Initial Password (min 6 chars) *") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
          )
        }
      },
      confirmButton = {
        if (createSuccess) {
          Button(onClick = { showCreateAdminDialog = false }, colors = ButtonDefaults.buttonColors(containerColor = StatusGreen)) {
            Text("Done", color = Color.White)
          }
        } else {
          Button(
            onClick = {
              if (adminEmail.isBlank() || !adminEmail.contains("@")) {
                statusMsg = "Please enter a valid admin email address."
                return@Button
              }
              if (adminPass.length < 6) {
                statusMsg = "Password must be at least 6 characters."
                return@Button
              }
              isCreating = true
              viewModel.createSubAdminAccount(adminName, adminEmail, adminPass, adminPhone) { ok, msg ->
                isCreating = false
                createSuccess = ok
                statusMsg = msg
              }
            },
            enabled = !isCreating,
            colors = ButtonDefaults.buttonColors(containerColor = NandhiRed)
          ) {
            if (isCreating) {
              CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
            } else {
              Text("Create Admin Login", color = Color.White, fontWeight = FontWeight.Bold)
            }
          }
        }
      },
      dismissButton = {
        TextButton(onClick = { showCreateAdminDialog = false }) { Text("Close") }
      }
    )
  }
}

@Composable
private fun AdminMetricCard(
  title: String,
  value: String,
  subtext: String,
  icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
  trendTag: String? = null,
  color: Color,
  modifier: Modifier = Modifier
) {
  Card(
    shape = RoundedCornerShape(14.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = androidx.compose.foundation.BorderStroke(
      1.dp,
      MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    ),
    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    modifier = modifier
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(14.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        if (icon != null) {
          Box(
            modifier = Modifier
              .size(32.dp)
              .clip(RoundedCornerShape(8.dp))
              .background(color.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
          ) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(17.dp))
          }
        } else {
          Spacer(modifier = Modifier.width(1.dp))
        }

        if (trendTag != null) {
          Surface(
            shape = RoundedCornerShape(6.dp),
            color = color.copy(alpha = 0.12f)
          ) {
            Text(
              text = trendTag,
              style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Bold,
                color = color,
                fontSize = 9.5.sp
              ),
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(8.dp))

      Text(
        text = value,
        style = MaterialTheme.typography.displaySmall.copy(
          fontWeight = FontWeight.Black,
          fontSize = 22.sp,
          color = color,
          letterSpacing = (-0.3).sp
        )
      )

      Spacer(modifier = Modifier.height(2.dp))

      Text(
        text = title,
        style = MaterialTheme.typography.labelMedium.copy(
          color = AutomotiveGray,
          fontWeight = FontWeight.SemiBold,
          fontSize = 11.5.sp
        )
      )

      if (subtext.isNotBlank()) {
        Spacer(modifier = Modifier.height(2.dp))
        Text(
          text = subtext,
          style = MaterialTheme.typography.bodySmall.copy(
            fontSize = 10.sp,
            color = AutomotiveGray
          )
        )
      }
    }
  }
}
