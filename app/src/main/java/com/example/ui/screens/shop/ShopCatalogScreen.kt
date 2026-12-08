package com.example.ui.screens.shop

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.ProductCategory
import com.example.data.model.SellerFilterMode
import com.example.data.model.ShopFilterState
import com.example.data.model.ShopSortOption
import com.example.ui.viewmodel.ShopViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShopCatalogScreen(
  shopViewModel: ShopViewModel,
  initialCategoryId: String? = null,
  initialQuery: String = "",
  initialWishlistOnly: Boolean = false,
  onNavigateBack: () -> Unit,
  onOpenProductDetail: (String) -> Unit,
  onOpenCart: () -> Unit,
  modifier: Modifier = Modifier
) {
  BackHandler { onNavigateBack() }

  LaunchedEffect(initialCategoryId, initialQuery) {
    if (initialCategoryId != null) shopViewModel.setCategoryFilter(initialCategoryId)
    if (initialQuery.isNotBlank()) shopViewModel.updateSearchQuery(initialQuery)
  }

  val pagedProducts by shopViewModel.pagedCatalogProducts.collectAsState()
  val allFiltered by shopViewModel.filteredCatalogProducts.collectAsState()
  val allActive by shopViewModel.activeProducts.collectAsState()
  val categories by shopViewModel.categories.collectAsState()
  val filterState by shopViewModel.filterState.collectAsState()
  val sortOption by shopViewModel.sortOption.collectAsState()
  val searchQuery by shopViewModel.searchQuery.collectAsState()
  val wishlist by shopViewModel.wishlist.collectAsState()
  val cartCount by shopViewModel.cartItemCount.collectAsState()
  val isOffline by shopViewModel.isOfflineCache.collectAsState()

  var wishlistOnly by remember(initialWishlistOnly) { mutableStateOf(initialWishlistOnly) }
  var showFilterSheet by remember { mutableStateOf(false) }
  var showSortSheet by remember { mutableStateOf(false) }

  val displayedProducts = remember(pagedProducts, allActive, wishlistOnly, wishlist.productIds) {
    if (wishlistOnly) allActive.filter { it.id in wishlist.productIds }
    else pagedProducts
  }

  val availableBrands = remember(allActive) {
    allActive.mapNotNull { it.brand.trim().takeIf { b -> b.isNotBlank() } }.distinct().sorted()
  }

  val gridState = rememberLazyGridState()
  val shouldLoadMore by remember {
    derivedStateOf {
      val layoutInfo = gridState.layoutInfo
      val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
      !wishlistOnly && layoutInfo.totalItemsCount > 0 && lastVisible >= layoutInfo.totalItemsCount - 4
    }
  }
  LaunchedEffect(shouldLoadMore) {
    if (shouldLoadMore) {
      shopViewModel.loadMoreCatalogProducts()
    }
  }

  Scaffold(
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    topBar = {
      ShopScreenTopBar(
        title = if (wishlistOnly) "Saved Wishlist" else "Product Catalog",
        onBack = onNavigateBack,
        cartCount = cartCount,
        onCartClick = onOpenCart
      )
    }
  ) { innerPadding ->
    Column(
      modifier = modifier
        .fillMaxSize()
        .padding(innerPadding)
        .background(MaterialTheme.colorScheme.background)
    ) {
      ShopOfflineBanner(isOffline = isOffline)

      // Search & Control Bar
      Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        OutlinedTextField(
          value = searchQuery,
          onValueChange = { shopViewModel.updateSearchQuery(it) },
          placeholder = { Text("Search name, brand, SKU, category", maxLines = 1, overflow = TextOverflow.Ellipsis) },
          leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search") },
          trailingIcon = {
            if (searchQuery.isNotBlank()) {
              IconButton(onClick = { shopViewModel.updateSearchQuery("") }) {
                Icon(Icons.Default.Clear, contentDescription = "Clear")
              }
            }
          },
          singleLine = true,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth().testTag("catalog_search_input")
        )

        Spacer(modifier = Modifier.height(8.dp))

        Row(
          modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          FilledTonalButton(
            onClick = { showSortSheet = true },
            modifier = Modifier.heightIn(min = 48.dp).testTag("catalog_sort_button")
          ) {
            Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Sort: ${sortOption.label}")
          }

          OutlinedButton(
            onClick = { showFilterSheet = true },
            modifier = Modifier.heightIn(min = 48.dp).testTag("catalog_filters_button")
          ) {
            Icon(Icons.Default.FilterList, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(if (filterState.activeCount > 0) "Filters (Active)" else "Filters")
          }

          FilterChip(
            selected = wishlistOnly,
            onClick = { wishlistOnly = !wishlistOnly },
            leadingIcon = {
              Icon(
                if (wishlistOnly) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                contentDescription = null,
                modifier = Modifier.size(16.dp)
              )
            },
            label = { Text("Wishlist (${wishlist.productIds.size})") },
            modifier = Modifier.heightIn(min = 48.dp)
          )
        }

        // Quick Category Filter Chips (direct 1-tap filtering over active /products)
        val activeCategories = remember(categories) { categories.filter { it.isActive } }
        if (activeCategories.isNotEmpty()) {
          Spacer(modifier = Modifier.height(6.dp))
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .horizontalScroll(rememberScrollState())
              .testTag("catalog_category_filter_row"),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            FilterChip(
              selected = filterState.categoryId.isNullOrBlank(),
              onClick = { shopViewModel.setCategoryFilter(null) },
              label = { Text("All Categories", fontWeight = FontWeight.SemiBold) },
              modifier = Modifier.testTag("catalog_cat_chip_all")
            )
            activeCategories.forEach { cat ->
              val isSelected = filterState.categoryId == cat.id
              FilterChip(
                selected = isSelected,
                onClick = { shopViewModel.setCategoryFilter(if (isSelected) null else cat.id) },
                leadingIcon = {
                  Icon(
                    imageVector = resolveShopCategoryIcon(cat.iconName),
                    contentDescription = null,
                    modifier = Modifier.size(15.dp)
                  )
                },
                label = { Text(cat.name, fontWeight = FontWeight.SemiBold) },
                modifier = Modifier.testTag("catalog_cat_chip_${cat.id}")
              )
            }
          }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          SellerFilterMode.entries.forEach { mode ->
            FilterChip(
              selected = filterState.sellerFilter == mode,
              onClick = { shopViewModel.setSellerFilter(mode) },
              leadingIcon = when (mode) {
                SellerFilterMode.NANDHI_DIRECT -> { { Icon(Icons.Default.Verified, contentDescription = null, modifier = Modifier.size(15.dp)) } }
                SellerFilterMode.WORKSHOP_PARTNERS -> { { Icon(Icons.Default.Storefront, contentDescription = null, modifier = Modifier.size(15.dp)) } }
                SellerFilterMode.ALL -> null
              },
              label = { Text(mode.label, fontWeight = FontWeight.SemiBold) },
              modifier = Modifier.testTag("catalog_seller_chip_${mode.name}")
            )
          }
        }

        // Active Filter Chips + Clear All
        if (filterState.activeCount > 0) {
          Spacer(modifier = Modifier.height(6.dp))
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            if (!filterState.categoryId.isNullOrBlank()) {
              val catName = categories.firstOrNull { it.id == filterState.categoryId }?.name ?: "Category"
              InputChip(
                selected = true,
                onClick = { shopViewModel.setCategoryFilter(null) },
                label = { Text(catName) },
                trailingIcon = { Icon(Icons.Default.Close, contentDescription = "Remove category", modifier = Modifier.size(14.dp)) }
              )
            }
            filterState.selectedBrands.forEach { brand ->
              InputChip(
                selected = true,
                onClick = {
                  shopViewModel.applyFilters(filterState.copy(selectedBrands = filterState.selectedBrands - brand))
                },
                label = { Text(brand) },
                trailingIcon = { Icon(Icons.Default.Close, contentDescription = "Remove brand", modifier = Modifier.size(14.dp)) }
              )
            }
            if (filterState.minPrice != null || filterState.maxPrice != null) {
              InputChip(
                selected = true,
                onClick = { shopViewModel.applyFilters(filterState.copy(minPrice = null, maxPrice = null)) },
                label = { Text("₹${filterState.minPrice?.toInt() ?: 0} - ₹${filterState.maxPrice?.toInt() ?: "Any"}") },
                trailingIcon = { Icon(Icons.Default.Close, contentDescription = "Clear price", modifier = Modifier.size(14.dp)) }
              )
            }
            if (filterState.minRating != null) {
              InputChip(
                selected = true,
                onClick = { shopViewModel.applyFilters(filterState.copy(minRating = null)) },
                label = { Text("${filterState.minRating}+ ★") },
                trailingIcon = { Icon(Icons.Default.Close, contentDescription = "Clear rating", modifier = Modifier.size(14.dp)) }
              )
            }
            if (filterState.inStockOnly) {
              InputChip(
                selected = true,
                onClick = { shopViewModel.applyFilters(filterState.copy(inStockOnly = false)) },
                label = { Text("In Stock") },
                trailingIcon = { Icon(Icons.Default.Close, contentDescription = "Clear stock", modifier = Modifier.size(14.dp)) }
              )
            }
            if (filterState.minDiscountPercent != null) {
              InputChip(
                selected = true,
                onClick = { shopViewModel.applyFilters(filterState.copy(minDiscountPercent = null)) },
                label = { Text("${filterState.minDiscountPercent}%+ off") },
                trailingIcon = { Icon(Icons.Default.Close, contentDescription = "Clear discount", modifier = Modifier.size(14.dp)) }
              )
            }
            if (filterState.sellerFilter != SellerFilterMode.ALL) {
              InputChip(
                selected = true,
                onClick = { shopViewModel.setSellerFilter(SellerFilterMode.ALL) },
                label = { Text(filterState.sellerFilter.label) },
                trailingIcon = { Icon(Icons.Default.Close, contentDescription = "Clear seller filter", modifier = Modifier.size(14.dp)) }
              )
            }
            TextButton(
              onClick = { shopViewModel.clearAllFilters() },
              modifier = Modifier.testTag("catalog_clear_all_filters")
            ) {
              Text("Clear all", fontWeight = FontWeight.Bold)
            }
          }
        }
      }

      if (displayedProducts.isEmpty()) {
        ShopEmptyProductsState(
          subtitle = if (wishlistOnly) "Your wishlist is empty. Tap the heart on any product to save it here."
          else "Try clearing search or adjusting your active filters.",
          onResetFilters = if (filterState.activeCount > 0 || searchQuery.isNotBlank()) {
            {
              shopViewModel.updateSearchQuery("")
              shopViewModel.clearAllFilters()
              wishlistOnly = false
            }
          } else null
        )
      } else {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
          val columns = when {
            maxWidth >= 840.dp -> 4
            maxWidth >= 600.dp -> 3
            else -> 2
          }
          LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Fixed(columns),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize().testTag("shop_catalog_grid")
          ) {
            items(displayedProducts, key = { it.id }) { product ->
              ShopProductCard(
                product = product,
                isWishlisted = product.id in wishlist.productIds,
                onToggleWishlist = { shopViewModel.toggleWishlist(product.id) },
                onClick = { onOpenProductDetail(product.id) }
              )
            }
            if (!wishlistOnly && pagedProducts.size < allFiltered.size) {
              item(span = { GridItemSpan(columns) }) {
                Box(
                  modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                  contentAlignment = Alignment.Center
                ) {
                  OutlinedButton(
                    onClick = { shopViewModel.loadMoreCatalogProducts() },
                    modifier = Modifier.heightIn(min = 48.dp)
                  ) {
                    Text("Load more (${allFiltered.size - pagedProducts.size} remaining)")
                  }
                }
              }
            }
          }
        }
      }
    }
  }

  if (showSortSheet) {
    ModalBottomSheet(onDismissRequest = { showSortSheet = false }) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 8.dp)
          .navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
      ) {
        Text(
          "Sort Products",
          style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
          modifier = Modifier.padding(bottom = 8.dp)
        )
        ShopSortOption.entries.forEach { option ->
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(min = 48.dp)
              .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            RadioButton(
              selected = sortOption == option,
              onClick = {
                shopViewModel.setSortOption(option)
                showSortSheet = false
              }
            )
            Spacer(modifier = Modifier.width(8.dp))
            TextButton(
              onClick = {
                shopViewModel.setSortOption(option)
                showSortSheet = false
              },
              modifier = Modifier.fillMaxWidth()
            ) {
              Text(option.label, modifier = Modifier.fillMaxWidth())
            }
          }
        }
        Spacer(modifier = Modifier.height(12.dp))
      }
    }
  }

  if (showFilterSheet) {
    CatalogFilterBottomSheet(
      current = filterState,
      categories = categories,
      availableBrands = availableBrands,
      onApply = {
        shopViewModel.applyFilters(it)
        showFilterSheet = false
      },
      onClear = {
        shopViewModel.clearAllFilters()
        showFilterSheet = false
      },
      onDismiss = { showFilterSheet = false }
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun CatalogFilterBottomSheet(
  current: ShopFilterState,
  categories: List<ProductCategory>,
  availableBrands: List<String>,
  onApply: (ShopFilterState) -> Unit,
  onClear: () -> Unit,
  onDismiss: () -> Unit
) {
  var selectedCategoryId by remember { mutableStateOf(current.categoryId) }
  var selectedBrands by remember { mutableStateOf(current.selectedBrands) }
  var minPriceText by remember { mutableStateOf(current.minPrice?.toInt()?.toString() ?: "") }
  var maxPriceText by remember { mutableStateOf(current.maxPrice?.toInt()?.toString() ?: "") }
  var minRating by remember { mutableStateOf(current.minRating) }
  var inStockOnly by remember { mutableStateOf(current.inStockOnly) }
  var minDiscount by remember { mutableStateOf(current.minDiscountPercent) }
  var sellerFilter by remember { mutableStateOf(current.sellerFilter) }

  ModalBottomSheet(onDismissRequest = onDismiss) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .padding(16.dp)
        .navigationBarsPadding(),
      verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text("Filters", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
        TextButton(onClick = onClear) { Text("Clear all") }
      }

      if (categories.isNotEmpty()) {
        Text("Category", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          FilterChip(
            selected = selectedCategoryId == null,
            onClick = { selectedCategoryId = null },
            label = { Text("All") }
          )
          categories.filter { it.isActive }.forEach { cat ->
            FilterChip(
              selected = selectedCategoryId == cat.id,
              onClick = { selectedCategoryId = if (selectedCategoryId == cat.id) null else cat.id },
              label = { Text(cat.name) }
            )
          }
        }
      }

      if (availableBrands.isNotEmpty()) {
        Text("Brand", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          availableBrands.forEach { brand ->
            val checked = brand in selectedBrands
            FilterChip(
              selected = checked,
              onClick = {
                selectedBrands = if (checked) selectedBrands - brand else selectedBrands + brand
              },
              label = { Text(brand) }
            )
          }
        }
      }

      Text("Price Range (₹)", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
      Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
          value = minPriceText,
          onValueChange = { minPriceText = it.filter { ch -> ch.isDigit() } },
          label = { Text("Min ₹") },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          singleLine = true,
          modifier = Modifier.weight(1f)
        )
        OutlinedTextField(
          value = maxPriceText,
          onValueChange = { maxPriceText = it.filter { ch -> ch.isDigit() } },
          label = { Text("Max ₹") },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          singleLine = true,
          modifier = Modifier.weight(1f)
        )
      }

      Text("Minimum Rating", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(null to "Any", 4.0 to "4★ & up", 3.0 to "3★ & up").forEach { (r, label) ->
          FilterChip(
            selected = minRating == r,
            onClick = { minRating = r },
            label = { Text(label) }
          )
        }
      }

      Text("Minimum Discount", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(null to "Any", 10 to "10%+", 25 to "25%+", 40 to "40%+").forEach { (d, label) ->
          FilterChip(
            selected = minDiscount == d,
            onClick = { minDiscount = d },
            label = { Text(label) }
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text("In Stock Only", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
        Switch(checked = inStockOnly, onCheckedChange = { inStockOnly = it })
      }

      Text("Seller Source", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
      FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SellerFilterMode.entries.forEach { mode ->
          FilterChip(
            selected = sellerFilter == mode,
            onClick = { sellerFilter = mode },
            label = { Text(mode.label) }
          )
        }
      }

      Button(
        onClick = {
          onApply(
            ShopFilterState(
              categoryId = selectedCategoryId,
              selectedBrands = selectedBrands,
              minPrice = minPriceText.toDoubleOrNull(),
              maxPrice = maxPriceText.toDoubleOrNull(),
              minRating = minRating,
              inStockOnly = inStockOnly,
              minDiscountPercent = minDiscount,
              sellerFilter = sellerFilter
            )
          )
        },
        modifier = Modifier.fillMaxWidth().height(50.dp)
      ) {
        Text("Apply Filters", fontWeight = FontWeight.Bold)
      }
    }
  }
}
