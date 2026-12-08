package com.example.ui.screens.partner

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Product
import com.example.data.model.ShopOrderStatus
import com.example.ui.screens.admin.AdminProductFormScreen
import com.example.ui.screens.admin.AdminShopCatalogConfigTab
import com.example.ui.screens.admin.AdminShopOrdersTab
import com.example.ui.screens.admin.AdminShopProductsTab
import com.example.ui.theme.AutomotiveGray
import com.example.ui.theme.StatusGreen
import com.example.ui.theme.StatusGreenBg
import com.example.ui.viewmodel.NandhiViewModel
import com.example.ui.viewmodel.Screen
import com.example.ui.viewmodel.ShopViewModel

/**
 * Reusable PRO "My Shop" content embedded inside PartnerOperationsSuiteScreen (CRM/ERP PRO tab).
 */
@Composable
fun PartnerShopContent(
  viewModel: NandhiViewModel,
  shopViewModel: ShopViewModel,
  modifier: Modifier = Modifier
) {
  val workshop by viewModel.partnerWorkshop.collectAsState()
  val categories by shopViewModel.categories.collectAsState()
  val allProducts by shopViewModel.products.collectAsState()
  val shopOrders by shopViewModel.shopOrders.collectAsState()

  var selectedTab by remember { mutableIntStateOf(0) } // 0: Products, 1: Catalog & Config, 2: Orders
  var showProductForm by remember { mutableStateOf(false) }
  var editingProduct by remember { mutableStateOf<Product?>(null) }
  var externalBannerMsg by remember { mutableStateOf<String?>(null) }

  val wsId = workshop?.id.orEmpty()
  val wsName = workshop?.name ?: "Workshop Store"
  val isAuthorized = workshop?.isProEnabled == true && workshop?.isShopEnabled == true && workshop?.isActive == true

  val wsProductsCount = remember(allProducts, wsId) {
    if (wsId.isBlank()) 0 else allProducts.count { it.workshopId == wsId }
  }
  val wsOrdersCount = remember(shopOrders, allProducts, wsId) {
    if (wsId.isBlank()) 0 else shopOrders.count { order ->
      order.status == ShopOrderStatus.PLACED &&
        order.items.any { item ->
          item.workshopId == wsId || allProducts.firstOrNull { it.id == item.productId }?.workshopId == wsId
        }
    }
  }

  if (isAuthorized && showProductForm) {
    AdminProductFormScreen(
      initialProduct = editingProduct,
      categories = categories,
      shopViewModel = shopViewModel,
      sellerWorkshopId = wsId,
      sellerWorkshopName = wsName,
      onClose = { savedMsg ->
        showProductForm = false
        editingProduct = null
        if (!savedMsg.isNullOrBlank()) externalBannerMsg = savedMsg
      },
      modifier = modifier.fillMaxSize()
    )
    return
  }

  if (!isAuthorized) {
    Box(
      modifier = modifier
        .fillMaxSize()
        .background(MaterialTheme.colorScheme.background)
        .verticalScroll(rememberScrollState())
        .padding(20.dp)
        .testTag("workshop_shop_locked_state"),
      contentAlignment = Alignment.Center
    ) {
      Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, Color(0xFFD97706).copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(
          modifier = Modifier.padding(22.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
          Box(
            modifier = Modifier
              .size(64.dp)
              .clip(CircleShape)
              .background(Color(0xFFFEF3C7)),
            contentAlignment = Alignment.Center
          ) {
            Icon(
              imageVector = Icons.Default.Lock,
              contentDescription = "Shop Locked",
              tint = Color(0xFFD97706),
              modifier = Modifier.size(32.dp)
            )
          }
          Text(
            text = "Admin Authorization Required",
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
            textAlign = TextAlign.Center
          )
          Text(
            text = if (workshop?.isActive == false) {
              "Your workshop account is currently inactive. Once Platform Admin activates your workshop and enables PRO My Shop access, you can sell products to NandhiApp customers."
            } else {
              "My Shop product publishing for '$wsName' is a PRO feature locked until authorized. Ask Platform Admin to enable 'Authorize My Shop Feature' inside Admin → Workshops."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = AutomotiveGray,
            textAlign = TextAlign.Center
          )
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.fillMaxWidth()
          ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Text("Included once authorized:", fontWeight = FontWeight.Bold, fontSize = 12.sp)
              Text("• Publish spare parts, oils & accessories directly to Customer Shop", fontSize = 11.5.sp, color = AutomotiveGray)
              Text("• Bulk Excel (.xlsx/.csv) import, export & sample template", fontSize = 11.5.sp, color = AutomotiveGray)
              Text("• Highlighted '${wsName}' partner badge on customer product cards", fontSize = 11.5.sp, color = AutomotiveGray)
              Text("• Manage categories, banners, stock & customer shop orders", fontSize = 11.5.sp, color = AutomotiveGray)
            }
          }
        }
      }
    }
    return
  }

  Column(
    modifier = modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background)
  ) {
    Surface(
      color = MaterialTheme.colorScheme.surface,
      tonalElevation = 1.dp,
      modifier = Modifier.fillMaxWidth()
    ) {
      Column(modifier = Modifier.fillMaxWidth()) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "My Shop • PRO Seller Console",
              style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
            Text(
              text = "$wsName • Admin Authorized",
              fontSize = 11.sp,
              color = StatusGreen,
              fontWeight = FontWeight.SemiBold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
          }
          Surface(
            shape = RoundedCornerShape(8.dp),
            color = StatusGreenBg
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
              Icon(Icons.Default.Verified, contentDescription = null, tint = StatusGreen, modifier = Modifier.size(13.dp))
              Text("LIVE", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = StatusGreen)
            }
          }
        }

        TabRow(selectedTabIndex = selectedTab.coerceIn(0, 1)) {
          Tab(
            selected = selectedTab == 0,
            onClick = { selectedTab = 0 },
            text = { Text("Products ($wsProductsCount)", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1) },
            modifier = Modifier.testTag("partner_shop_tab_products")
          )
          Tab(
            selected = selectedTab == 1,
            onClick = { selectedTab = 1 },
            text = {
              Text(
                if (wsOrdersCount > 0) "Orders ($wsOrdersCount)" else "Orders",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
              )
            },
            modifier = Modifier.testTag("partner_shop_tab_orders")
          )
        }
      }
    }

    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
      when (selectedTab.coerceIn(0, 1)) {
        0 -> AdminShopProductsTab(
          shopViewModel = shopViewModel,
          externalBannerMessage = externalBannerMsg,
          onClearExternalBanner = { externalBannerMsg = null },
          onOpenProductForm = { prod ->
            editingProduct = prod
            showProductForm = true
          },
          sellerWorkshopId = wsId,
          sellerWorkshopName = wsName,
          modifier = Modifier.fillMaxSize()
        )
        else -> AdminShopOrdersTab(
          shopViewModel = shopViewModel,
          sellerWorkshopId = wsId,
          modifier = Modifier.fillMaxSize()
        )
      }
    }
  }
}

@Composable
fun PartnerShopScreen(
  viewModel: NandhiViewModel,
  shopViewModel: ShopViewModel,
  modifier: Modifier = Modifier
) {
  BackHandler {
    viewModel.navigateTo(Screen.PartnerBusinessSuite)
  }

  Scaffold(
    modifier = modifier.fillMaxSize(),
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    topBar = {
      Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 8.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          IconButton(
            onClick = { viewModel.navigateTo(Screen.PartnerBusinessSuite) },
            modifier = Modifier.size(48.dp).testTag("partner_shop_back_button")
          ) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to CRM/ERP PRO")
          }
          Text(
            text = "Workshop Online Shop (PRO)",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
      }
    }
  ) { innerPadding ->
    PartnerShopContent(
      viewModel = viewModel,
      shopViewModel = shopViewModel,
      modifier = Modifier.fillMaxSize().padding(innerPadding)
    )
  }
}
