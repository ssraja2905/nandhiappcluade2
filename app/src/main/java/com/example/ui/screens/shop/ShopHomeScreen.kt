package com.example.ui.screens.shop

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.model.BannerActionType
import com.example.data.model.Product
import com.example.data.model.ProductCategory
import com.example.data.model.ShopBanner
import com.example.ui.viewmodel.ShopViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShopHomeScreen(
  shopViewModel: ShopViewModel,
  onNavigateBack: () -> Unit,
  onOpenCatalog: (categoryId: String?, query: String) -> Unit,
  onOpenWishlist: () -> Unit,
  onOpenProductDetail: (String) -> Unit,
  onOpenCart: () -> Unit,
  onOpenOrders: () -> Unit,
  modifier: Modifier = Modifier
) {
  BackHandler { onNavigateBack() }

  val activeProducts by shopViewModel.activeProducts.collectAsState()
  val categories by shopViewModel.categories.collectAsState()
  val banners by shopViewModel.banners.collectAsState()
  val deals by shopViewModel.dealsProducts.collectAsState()
  val newArrivals by shopViewModel.newArrivalProducts.collectAsState()
  val bestSellers by shopViewModel.bestSellerProducts.collectAsState()
  val wishlist by shopViewModel.wishlist.collectAsState()
  val cartCount by shopViewModel.cartItemCount.collectAsState()
  val isLoading by shopViewModel.isLoadingCatalog.collectAsState()
  val isRefreshing by shopViewModel.isRefreshing.collectAsState()
  val isOffline by shopViewModel.isOfflineCache.collectAsState()
  val shopError by shopViewModel.shopError.collectAsState()

  var searchInput by remember { mutableStateOf("") }
  val activeBanners = remember(banners) { banners.filter { it.active } }
  val activeCategories = remember(categories) { categories.filter { it.isActive } }

  val quickMatches = remember(searchInput, activeProducts) {
    val q = searchInput.trim()
    if (q.isBlank()) emptyList()
    else activeProducts.filter { p ->
      p.name.contains(q, ignoreCase = true) ||
        p.brand.contains(q, ignoreCase = true) ||
        p.productCode.contains(q, ignoreCase = true) ||
        p.categoryName.contains(q, ignoreCase = true)
    }.take(5)
  }

  Scaffold(
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    topBar = {
      ShopScreenTopBar(
        title = "Nandhi Shop",
        showBrandTagline = true,
        cartCount = cartCount,
        onCartClick = onOpenCart,
        onOrdersClick = onOpenOrders,
        onWishlistClick = onOpenWishlist
      )
    }
  ) { innerPadding ->
    PullToRefreshBox(
      isRefreshing = isRefreshing,
      onRefresh = { shopViewModel.refreshCatalog(isAdmin = false) },
      modifier = modifier
        .fillMaxSize()
        .padding(innerPadding)
        .background(MaterialTheme.colorScheme.background)
    ) {
      LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        item { ShopOfflineBanner(isOffline = isOffline) }

        if (shopError != null) {
          item {
            ShopErrorRetryBanner(
              errorMessage = shopError!!,
              onRetry = { shopViewModel.retryCatalogLoad(isAdmin = false) }
            )
          }
        }

        // Top Search Bar
        item {
          Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
            OutlinedTextField(
              value = searchInput,
              onValueChange = { searchInput = it },
              placeholder = {
                Text(
                  "Search parts, oils, batteries, SKU or category...",
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  style = MaterialTheme.typography.bodySmall
                )
              },
              leadingIcon = {
                Icon(Icons.Default.Search, contentDescription = "Search Shop", tint = MaterialTheme.colorScheme.primary)
              },
              trailingIcon = {
                if (searchInput.isNotBlank()) {
                  IconButton(onClick = { searchInput = "" }) {
                    Icon(Icons.Default.Clear, contentDescription = "Clear search")
                  }
                } else {
                  IconButton(onClick = { onOpenCatalog(null, "") }) {
                    Icon(Icons.Default.Tune, contentDescription = "All Filters")
                  }
                }
              },
              singleLine = true,
              keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
              keyboardActions = KeyboardActions(onSearch = { onOpenCatalog(null, searchInput.trim()) }),
              shape = RoundedCornerShape(14.dp),
              colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface
              ),
              modifier = Modifier
                .fillMaxWidth()
                .testTag("shop_home_search_input")
            )

            if (quickMatches.isNotEmpty()) {
              Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(top = 6.dp)
              ) {
                Column {
                  quickMatches.forEachIndexed { idx, p ->
                    Row(
                      modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenProductDetail(p.id) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                      Column(modifier = Modifier.weight(1f)) {
                        Text(p.name, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                          Text("${p.brand} • SKU ${p.productCode}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                          Surface(
                            color = if (p.isWorkshopProduct) Color(0xFFFEF3C7) else MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(4.dp)
                          ) {
                            Text(
                              text = p.sellerDisplayName,
                              style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 9.5.sp),
                              color = if (p.isWorkshopProduct) Color(0xFFB45309) else MaterialTheme.colorScheme.primary,
                              modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                          }
                        }
                      }
                      Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (idx < quickMatches.lastIndex) HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                  }
                  TextButton(
                    onClick = { onOpenCatalog(null, searchInput.trim()) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                  ) {
                    Text("See all matching results")
                  }
                }
              }
            }
          }
        }

        // Promotional Banner Carousel (real banners from Firestore `banners`)
        if (activeBanners.isNotEmpty()) {
          item {
            ShopBannerCarousel(
              banners = activeBanners,
              onBannerClick = { banner ->
                when (banner.actionType) {
                  BannerActionType.PRODUCT -> if (banner.actionTarget.isNotBlank()) onOpenProductDetail(banner.actionTarget) else onOpenCatalog(null, "")
                  BannerActionType.CATEGORY -> onOpenCatalog(banner.actionTarget.ifBlank { null }, "")
                  BannerActionType.SEARCH -> onOpenCatalog(null, banner.actionTarget)
                  BannerActionType.NONE -> onOpenCatalog(null, "")
                }
              }
            )
          }
        }

        // Categories Grid (real categories from Firestore `productCategories`)
        if (activeCategories.isNotEmpty()) {
          item {
            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Text(
                  "Shop by Category",
                  style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
                TextButton(
                  onClick = { onOpenCatalog(null, "") },
                  modifier = Modifier.heightIn(min = 48.dp)
                ) {
                  Text("View All")
                }
              }
              ShopCategoryGrid(
                categories = activeCategories,
                onCategoryClick = { cat -> onOpenCatalog(cat.id, "") }
              )
            }
          }
        }

        // Skeleton Loaders while loading & catalog empty
        if (isLoading && activeProducts.isEmpty()) {
          item {
            LazyRow(
              contentPadding = PaddingValues(horizontal = 16.dp),
              horizontalArrangement = Arrangement.spacedBy(12.dp),
              modifier = Modifier.testTag("shop_skeleton_row")
            ) {
              items(4) { ShopSkeletonProductCard() }
            }
          }
        } else if (activeProducts.isEmpty()) {
          item {
            ShopEmptyProductsState(
              subtitle = "No products yet in the store catalog. Pull down to refresh once products are published."
            )
          }
        } else {
          // Horizontal Product Rows
          if (deals.isNotEmpty()) {
            item {
              ShopProductSectionRow(
                title = "Deals",
                badgeText = "HOT OFFERS",
                products = deals,
                wishlistedIds = wishlist.productIds,
                onToggleWishlist = { shopViewModel.toggleWishlist(it) },
                onViewAll = { onOpenCatalog(null, "") },
                onProductClick = onOpenProductDetail
              )
            }
          }
          if (newArrivals.isNotEmpty()) {
            item {
              ShopProductSectionRow(
                title = "New arrivals",
                badgeText = "FRESH STOCK",
                products = newArrivals,
                wishlistedIds = wishlist.productIds,
                onToggleWishlist = { shopViewModel.toggleWishlist(it) },
                onViewAll = { onOpenCatalog(null, "") },
                onProductClick = onOpenProductDetail
              )
            }
          }
          if (bestSellers.isNotEmpty()) {
            item {
              ShopProductSectionRow(
                title = "Best sellers",
                badgeText = "TOP RATED",
                products = bestSellers,
                wishlistedIds = wishlist.productIds,
                onToggleWishlist = { shopViewModel.toggleWishlist(it) },
                onViewAll = { onOpenCatalog(null, "") },
                onProductClick = onOpenProductDetail
              )
            }
          }

          // Always display All Store Products so every published Admin & Workshop item is immediately visible
          item {
            ShopProductSectionRow(
              title = "All Store Products",
              badgeText = "${activeProducts.size} LIVE",
              products = activeProducts.take(20),
              wishlistedIds = wishlist.productIds,
              onToggleWishlist = { shopViewModel.toggleWishlist(it) },
              onViewAll = { onOpenCatalog(null, "") },
              onProductClick = onOpenProductDetail
            )
          }
        }
      }
    }
  }
}

@Composable
private fun ShopBannerCarousel(
  banners: List<ShopBanner>,
  onBannerClick: (ShopBanner) -> Unit
) {
  val pagerState = rememberPagerState(pageCount = { banners.size })
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    HorizontalPager(
      state = pagerState,
      contentPadding = PaddingValues(horizontal = 16.dp),
      pageSpacing = 12.dp,
      modifier = Modifier
        .fillMaxWidth()
        .height(152.dp)
        .testTag("shop_banner_carousel")
    ) { page ->
      val banner = banners[page]
      Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondary),
        modifier = Modifier
          .fillMaxSize()
          .clickable { onBannerClick(banner) }
      ) {
        Box(modifier = Modifier.fillMaxSize()) {
          if (banner.imageUrl.isNotBlank()) {
            AsyncImage(
              model = banner.imageUrl,
              contentDescription = banner.title,
              contentScale = ContentScale.Crop,
              modifier = Modifier.fillMaxSize()
            )
            Box(
              modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f))
            )
          }
          Column(
            modifier = Modifier
              .fillMaxSize()
              .padding(16.dp),
            verticalArrangement = Arrangement.Center
          ) {
            if (banner.title.isNotBlank()) {
              Text(
                text = banner.title,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                color = MaterialTheme.colorScheme.onSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
              )
            }
            if (banner.subtitle.isNotBlank()) {
              Spacer(modifier = Modifier.height(4.dp))
              Text(
                text = banner.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondary.copy(alpha = 0.9f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
              )
            }
          }
        }
      }
    }

    if (banners.size > 1) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
      ) {
        repeat(banners.size) { index ->
          val selected = pagerState.currentPage == index
          Box(
            modifier = Modifier
              .padding(horizontal = 3.dp)
              .size(width = if (selected) 18.dp else 6.dp, height = 6.dp)
              .clip(CircleShape)
              .background(
                if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.outlineVariant
              )
          )
        }
      }
    }
  }
}

@Composable
private fun ShopCategoryGrid(
  categories: List<ProductCategory>,
  onCategoryClick: (ProductCategory) -> Unit
) {
  val rows = remember(categories) { categories.chunked(4) }
  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    rows.forEach { rowItems ->
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        rowItems.forEach { category ->
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier
              .weight(1f)
              .heightIn(min = 84.dp)
              .clip(RoundedCornerShape(12.dp))
              .clickable { onCategoryClick(category) }
              .testTag("shop_category_chip_${category.id}")
          ) {
            Column(
              modifier = Modifier.padding(8.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.Center
            ) {
              Box(
                modifier = Modifier
                  .size(38.dp)
                  .clip(CircleShape)
                  .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
              ) {
                Icon(
                  imageVector = resolveShopCategoryIcon(category.iconName),
                  contentDescription = category.name,
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(20.dp)
                )
              }
              Spacer(modifier = Modifier.height(6.dp))
              Text(
                text = category.name,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold, fontSize = 11.sp),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
              )
            }
          }
        }
        repeat(4 - rowItems.size) {
          Spacer(modifier = Modifier.weight(1f))
        }
      }
    }
  }
}

@Composable
private fun ShopProductSectionRow(
  title: String,
  badgeText: String,
  products: List<Product>,
  wishlistedIds: List<String>,
  onToggleWishlist: (String) -> Unit,
  onViewAll: () -> Unit,
  onProductClick: (String) -> Unit
) {
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
        )
        Surface(
          color = MaterialTheme.colorScheme.tertiaryContainer,
          shape = RoundedCornerShape(6.dp)
        ) {
          Text(
            text = badgeText,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, fontWeight = FontWeight.ExtraBold),
            color = MaterialTheme.colorScheme.onTertiaryContainer,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
          )
        }
      }
      TextButton(
        onClick = onViewAll,
        modifier = Modifier.heightIn(min = 48.dp)
      ) {
        Text("See all")
      }
    }

    LazyRow(
      contentPadding = PaddingValues(horizontal = 16.dp),
      horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      items(products, key = { "${title}_${it.id}" }) { product ->
        ShopProductCard(
          product = product,
          isWishlisted = product.id in wishlistedIds,
          onToggleWishlist = { onToggleWishlist(product.id) },
          onClick = { onProductClick(product.id) },
          modifier = Modifier.width(172.dp)
        )
      }
    }
  }
}
