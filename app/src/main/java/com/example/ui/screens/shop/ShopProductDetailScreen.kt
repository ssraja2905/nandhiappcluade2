package com.example.ui.screens.shop

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.model.CartItem
import com.example.data.model.Product
import com.example.data.model.formatInr
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.WarningAmber
import com.example.ui.viewmodel.ShopViewModel

@Composable
fun ShopProductDetailScreen(
  productId: String,
  shopViewModel: ShopViewModel,
  onNavigateBack: () -> Unit,
  onOpenCart: () -> Unit,
  onBuyNow: (CartItem) -> Unit,
  onOpenRelatedProduct: (String) -> Unit,
  modifier: Modifier = Modifier
) {
  BackHandler { onNavigateBack() }

  val products by shopViewModel.activeProducts.collectAsState()
  val wishlist by shopViewModel.wishlist.collectAsState()
  val cartCount by shopViewModel.cartItemCount.collectAsState()
  val shopConfig by shopViewModel.shopConfig.collectAsState()
  val feedback by shopViewModel.uiFeedbackMessage.collectAsState()

  val product = remember(products, productId) { products.firstOrNull { it.id == productId } }
  val relatedProducts = remember(products, product) {
    if (product == null) emptyList()
    else products.filter {
      it.id != product.id && (it.categoryId == product.categoryId || it.brand.equals(product.brand, ignoreCase = true))
    }.take(8)
  }

  var quantity by remember(productId) { mutableIntStateOf(1) }
  val maxLimit = remember(product) {
    if (product == null) 1 else minOf(product.stockQty.coerceAtLeast(0), product.maxOrderQuantity.coerceAtLeast(1))
  }
  LaunchedEffect(maxLimit) {
    if (maxLimit >= 1 && quantity > maxLimit) quantity = maxLimit
  }

  val snackbarHostState = remember { SnackbarHostState() }
  LaunchedEffect(feedback) {
    if (!feedback.isNullOrBlank()) {
      snackbarHostState.showSnackbar(feedback!!)
      shopViewModel.clearFeedbackMessage()
    }
  }

  Scaffold(
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    snackbarHost = { SnackbarHost(snackbarHostState) },
    topBar = {
      ShopScreenTopBar(
        title = product?.brand?.ifBlank { "Product Detail" } ?: "Product Detail",
        onBack = onNavigateBack,
        cartCount = cartCount,
        onCartClick = onOpenCart
      )
    },
    bottomBar = {
      if (product != null) {
        Surface(
          color = MaterialTheme.colorScheme.surface,
          tonalElevation = 4.dp,
          shadowElevation = 6.dp,
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .navigationBarsPadding()
              .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
          ) {
            OutlinedButton(
              onClick = { shopViewModel.addToCart(product, quantity = quantity) },
              enabled = product.isInStock && maxLimit > 0,
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier
                .weight(1f)
                .height(50.dp)
                .testTag("product_add_to_cart_button")
            ) {
              Text("Add to cart", fontWeight = FontWeight.Bold)
            }
            Button(
              onClick = {
                onBuyNow(
                  CartItem(
                    productId = product.id,
                    variant = "",
                    quantity = quantity,
                    addedPriceSnapshot = product.price
                  )
                )
              },
              enabled = product.isInStock && maxLimit > 0,
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier
                .weight(1f)
                .height(50.dp)
                .testTag("product_buy_now_button")
            ) {
              Text("Buy now", fontWeight = FontWeight.Bold)
            }
          }
        }
      }
    }
  ) { innerPadding ->
    if (product == null) {
      Box(
        modifier = modifier
          .fillMaxSize()
          .padding(innerPadding)
          .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center
      ) {
        ShopEmptyProductsState(
          subtitle = "This product is unavailable or has been discontinued.",
          onResetFilters = onNavigateBack
        )
      }
      return@Scaffold
    }

    val isWishlisted = product.id in wishlist.productIds
    val images = remember(product) {
      val list = (listOf(product.primaryImageUrl) + product.imageUrls)
        .filter { it.isNotBlank() }
        .distinct()
      list
    }

    LazyColumn(
      modifier = modifier
        .fillMaxSize()
        .padding(innerPadding)
        .background(MaterialTheme.colorScheme.background),
      contentPadding = PaddingValues(bottom = 24.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
      // Pinch-to-zoom Image Gallery with Dots
      item {
        ProductImageGallery(
          images = images,
          productName = product.name,
          discountPercent = product.discountPercent,
          isWishlisted = isWishlisted,
          onToggleWishlist = { shopViewModel.toggleWishlist(product.id) }
        )
      }

      // Main Info Card
      item {
        Card(
          shape = RoundedCornerShape(16.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
        ) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              if (product.brand.isNotBlank()) {
                Text(
                  text = product.brand.uppercase(),
                  style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                  color = MaterialTheme.colorScheme.primary
                )
              }
              Text(
                text = "SKU: ${product.productCode}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
            }

            Text(
              text = product.name,
              style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
              color = MaterialTheme.colorScheme.onSurface
            )

            // Seller Differentiation Card (Workshop Partner vs NandhiApp Direct)
            val isWorkshopSeller = product.isWorkshopProduct
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = if (isWorkshopSeller) Color(0xFFFEF3C7) else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
              border = BorderStroke(
                width = 1.dp,
                color = if (isWorkshopSeller) Color(0xFFD97706) else MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
              ),
              modifier = Modifier.fillMaxWidth().testTag("product_detail_seller_banner")
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
              ) {
                Icon(
                  imageVector = if (isWorkshopSeller) Icons.Default.Storefront else Icons.Default.Verified,
                  contentDescription = null,
                  tint = if (isWorkshopSeller) Color(0xFFB45309) else MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(18.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = if (isWorkshopSeller) "Sold by Workshop Partner" else "NandhiApp Direct Official Store",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = if (isWorkshopSeller) Color(0xFF92400E) else MaterialTheme.colorScheme.primary
                  )
                  Text(
                    text = if (isWorkshopSeller) product.workshopName else "Direct NandhiApp Fulfilled & Quality Checked",
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.ExtraBold),
                    color = if (isWorkshopSeller) Color(0xFF78350F) else MaterialTheme.colorScheme.onSurface
                  )
                }
                Surface(
                  color = if (isWorkshopSeller) Color(0xFFD97706) else MaterialTheme.colorScheme.primary,
                  shape = RoundedCornerShape(6.dp)
                ) {
                  Text(
                    text = if (isWorkshopSeller) "WORKSHOP" else "DIRECT",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Black, fontSize = 9.5.sp),
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                  )
                }
              }
            }

            if (product.reviewCount > 0) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Surface(color = SuccessGreen, shape = RoundedCornerShape(6.dp)) {
                  Row(
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    Text(
                      String.format("%.1f", product.ratingAvg),
                      color = Color.White,
                      style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)
                    )
                    Icon(Icons.Default.Star, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
                  }
                }
                Text(
                  "${product.reviewCount} verified reviews",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant
                )
              }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline)

            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
              Text(
                text = formatInr(product.price),
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Black),
                color = MaterialTheme.colorScheme.onSurface
              )
              if (product.mrp > product.price) {
                Text(
                  text = formatInr(product.mrp),
                  style = MaterialTheme.typography.bodyMedium.copy(textDecoration = TextDecoration.LineThrough),
                  color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                  text = "${product.discountPercent}% OFF",
                  style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                  color = MaterialTheme.colorScheme.tertiary
                )
              }
            }

            Text(
              text = product.gstNote,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            val stockColor = when {
              !product.isInStock -> ErrorRed
              product.stockQty <= 3 -> WarningAmber
              else -> SuccessGreen
            }
            Text(
              text = product.stockLabel,
              style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
              color = stockColor
            )

            if (product.isInStock && maxLimit > 0) {
              Spacer(modifier = Modifier.height(4.dp))
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Text("Quantity (Max $maxLimit)", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                  OutlinedIconButton(
                    onClick = { if (quantity > 1) quantity-- },
                    enabled = quantity > 1,
                    modifier = Modifier.size(48.dp)
                  ) {
                    Icon(Icons.Default.Remove, contentDescription = "Decrease quantity")
                  }
                  Text(
                    text = quantity.toString(),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    modifier = Modifier.testTag("product_detail_qty_text")
                  )
                  OutlinedIconButton(
                    onClick = { if (quantity < maxLimit) quantity++ },
                    enabled = quantity < maxLimit,
                    modifier = Modifier.size(48.dp)
                  ) {
                    Icon(Icons.Default.Add, contentDescription = "Increase quantity")
                  }
                }
              }
            }
          }
        }
      }

      // Description
      if (product.shortDescription.isNotBlank() || product.description.isNotBlank()) {
        item {
          ProductDetailSectionCard(title = "Product Description") {
            if (product.shortDescription.isNotBlank()) {
              Text(
                product.shortDescription,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
              )
              Spacer(modifier = Modifier.height(6.dp))
            }
            if (product.description.isNotBlank()) {
              Text(
                product.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
            }
          }
        }
      }

      // Specifications Key-Value Table
      if (product.specifications.isNotEmpty()) {
        item {
          ProductDetailSectionCard(title = "Specifications") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
              product.specifications.forEachIndexed { idx, spec ->
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .background(
                      if (idx % 2 == 0) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                      else Color.Transparent,
                      RoundedCornerShape(6.dp)
                    )
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                  horizontalArrangement = Arrangement.SpaceBetween
                ) {
                  Text(
                    text = spec.key,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(0.45f)
                  )
                  Text(
                    text = spec.value,
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(0.55f)
                  )
                }
              }
            }
          }
        }
      }

      // Compatible Vehicles
      if (product.compatibleVehicles.isNotEmpty()) {
        item {
          ProductDetailSectionCard(title = "Compatible Vehicles") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
              product.compatibleVehicles.forEach { v ->
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                  Icon(Icons.Default.DirectionsCar, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                  Text(
                    text = "${v.make} ${v.model} (${v.yearFrom}–${v.yearTo}) • ${v.fuelType}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                  )
                }
              }
            }
          }
        }
      }

      // Delivery, Return Policy & Warranty
      item {
        val deliveryText = product.deliveryEstimateText.ifBlank {
          "Standard (${shopConfig.standardDeliveryEta}), Express (${shopConfig.expressDeliveryEta}). Free shipping above ${formatInr(shopConfig.freeDeliveryThreshold)}."
        }
        val returnText = product.returnPolicyText.ifBlank { shopConfig.defaultReturnPolicyText }
        val warrantyText = product.warrantyText.ifBlank { shopConfig.defaultWarrantyText }

        ProductDetailSectionCard(title = "Delivery, Warranty & Returns") {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PolicyRow(Icons.Default.LocalShipping, "Delivery", deliveryText)
            PolicyRow(Icons.Default.Replay, "Returns", returnText)
            PolicyRow(Icons.Default.VerifiedUser, "Warranty", warrantyText)
          }
        }
      }

      // Related Products
      if (relatedProducts.isNotEmpty()) {
        item {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
              text = "Related Products",
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
              modifier = Modifier.padding(horizontal = 16.dp)
            )
            LazyRow(
              contentPadding = PaddingValues(horizontal = 16.dp),
              horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
              items(relatedProducts, key = { it.id }) { related ->
                ShopProductCard(
                  product = related,
                  isWishlisted = related.id in wishlist.productIds,
                  onToggleWishlist = { shopViewModel.toggleWishlist(related.id) },
                  onClick = { onOpenRelatedProduct(related.id) },
                  modifier = Modifier.width(168.dp)
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun ProductImageGallery(
  images: List<String>,
  productName: String,
  discountPercent: Int,
  isWishlisted: Boolean,
  onToggleWishlist: () -> Unit
) {
  val pageCount = images.size.coerceAtLeast(1)
  val pagerState = rememberPagerState(pageCount = { pageCount })

  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .height(276.dp)
        .background(MaterialTheme.colorScheme.surface)
    ) {
      HorizontalPager(
        state = pagerState,
        modifier = Modifier.fillMaxSize()
      ) { page ->
        val imageUrl = images.getOrNull(page).orEmpty()
        var scale by remember(page) { mutableFloatStateOf(1f) }
        var offsetX by remember(page) { mutableFloatStateOf(0f) }
        var offsetY by remember(page) { mutableFloatStateOf(0f) }

        Box(
          modifier = Modifier
            .fillMaxSize()
            .pointerInput(page) {
              detectTransformGestures { _, pan, zoom, _ ->
                val newScale = (scale * zoom).coerceIn(1f, 3f)
                scale = newScale
                if (newScale > 1f) {
                  offsetX = (offsetX + pan.x).coerceIn(-300f, 300f)
                  offsetY = (offsetY + pan.y).coerceIn(-300f, 300f)
                } else {
                  offsetX = 0f
                  offsetY = 0f
                }
              }
            }
            .pointerInput("doubleTap_$page") {
              detectTapGestures(
                onDoubleTap = {
                  scale = 1f
                  offsetX = 0f
                  offsetY = 0f
                }
              )
            },
          contentAlignment = Alignment.Center
        ) {
          if (imageUrl.isNotBlank()) {
            AsyncImage(
              model = imageUrl,
              contentDescription = productName,
              contentScale = ContentScale.Fit,
              modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
                .graphicsLayer(
                  scaleX = scale,
                  scaleY = scale,
                  translationX = offsetX,
                  translationY = offsetY
                )
            )
          } else {
            Icon(
              imageVector = Icons.Default.Inventory2,
              contentDescription = productName,
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(64.dp)
            )
          }
        }
      }

      if (discountPercent > 0) {
        Surface(
          color = MaterialTheme.colorScheme.tertiary,
          shape = RoundedCornerShape(bottomEnd = 12.dp),
          modifier = Modifier.align(Alignment.TopStart)
        ) {
          Text(
            "$discountPercent% OFF",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
            color = MaterialTheme.colorScheme.onTertiary,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
          )
        }
      }

      IconButton(
        onClick = onToggleWishlist,
        modifier = Modifier
          .align(Alignment.TopEnd)
          .padding(8.dp)
          .size(48.dp)
          .testTag("product_detail_wishlist_button")
      ) {
        Surface(
          shape = CircleShape,
          color = MaterialTheme.colorScheme.surfaceVariant,
          modifier = Modifier.size(38.dp)
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = if (isWishlisted) Icons.Default.Favorite else Icons.Outlined.FavoriteBorder,
              contentDescription = if (isWishlisted) "Remove from wishlist" else "Save to wishlist",
              tint = if (isWishlisted) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        }
      }
    }

    if (pageCount > 1) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center
      ) {
        repeat(pageCount) { idx ->
          val active = pagerState.currentPage == idx
          Box(
            modifier = Modifier
              .padding(horizontal = 3.dp)
              .size(width = if (active) 18.dp else 7.dp, height = 7.dp)
              .clip(CircleShape)
              .background(
                if (active) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.outlineVariant
              )
          )
        }
      }
    }
  }
}

@Composable
private fun ProductDetailSectionCard(
  title: String,
  content: @Composable ColumnScope.() -> Unit
) {
  Card(
    shape = RoundedCornerShape(16.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp)
  ) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Text(title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
      content()
    }
  }
}

@Composable
private fun PolicyRow(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  label: String,
  body: String
) {
  Row(
    verticalAlignment = Alignment.Top,
    horizontalArrangement = Arrangement.spacedBy(10.dp)
  ) {
    Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
    Column {
      Text(label, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
      Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
  }
}
