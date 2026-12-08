package com.example.ui.screens.shop

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.model.Product
import com.example.data.model.formatInr
import com.example.ui.components.NandhiLogoBadge
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.WarningAmber

@Composable
fun ShopScreenTopBar(
  title: String,
  onBack: (() -> Unit)? = null,
  cartCount: Int = 0,
  onCartClick: (() -> Unit)? = null,
  onOrdersClick: (() -> Unit)? = null,
  onWishlistClick: (() -> Unit)? = null,
  showBrandTagline: Boolean = false
) {
  Surface(
    color = MaterialTheme.colorScheme.surface,
    tonalElevation = 2.dp,
    shadowElevation = 2.dp,
    modifier = Modifier.fillMaxWidth()
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .statusBarsPadding()
        .padding(horizontal = 8.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      if (onBack != null) {
        IconButton(
          onClick = onBack,
          modifier = Modifier.size(48.dp).testTag("shop_top_back_button")
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = "Back",
            tint = MaterialTheme.colorScheme.onSurface
          )
        }
      }

      if (showBrandTagline) {
        NandhiLogoBadge(
          size = 34.dp,
          showText = true,
          isDarkBackground = MaterialTheme.colorScheme.surface == MaterialTheme.colorScheme.background ||
            MaterialTheme.colorScheme.onSurface.red > 0.5f,
          tagline = "Everything Automotive. One App",
          modifier = Modifier.weight(1f).padding(start = 6.dp)
        )
      } else {
        Column(modifier = Modifier.weight(1f).padding(start = if (onBack == null) 8.dp else 2.dp)) {
          Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
          Text(
            text = "Everything Automotive. One App",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
      }

      if (onWishlistClick != null) {
        IconButton(
          onClick = onWishlistClick,
          modifier = Modifier.size(48.dp).testTag("shop_top_wishlist_button")
        ) {
          Icon(
            imageVector = Icons.Outlined.FavoriteBorder,
            contentDescription = "Wishlist",
            tint = MaterialTheme.colorScheme.onSurface
          )
        }
      }

      if (onOrdersClick != null) {
        IconButton(
          onClick = onOrdersClick,
          modifier = Modifier.size(48.dp).testTag("shop_top_orders_button")
        ) {
          Icon(
            imageVector = Icons.Default.Inventory2,
            contentDescription = "Shop Orders",
            tint = MaterialTheme.colorScheme.onSurface
          )
        }
      }

      if (onCartClick != null) {
        Box(
          modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .semantics(mergeDescendants = true) {
              contentDescription = "Cart, $cartCount items"
            }
            .clickable { onCartClick() }
            .testTag("shop_header_cart_button"),
          contentAlignment = Alignment.Center
        ) {
          BadgedBox(
            badge = {
              if (cartCount > 0) {
                Badge(
                  containerColor = MaterialTheme.colorScheme.tertiary,
                  contentColor = MaterialTheme.colorScheme.onTertiary
                ) {
                  Text(if (cartCount > 99) "99+" else cartCount.toString(), fontSize = 10.sp)
                }
              }
            }
          ) {
            Icon(
              imageVector = Icons.Outlined.ShoppingCart,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary
            )
          }
        }
      }
    }
  }
}

@Composable
fun ShopOfflineBanner(
  isOffline: Boolean,
  modifier: Modifier = Modifier
) {
  if (!isOffline) return
  Surface(
    color = MaterialTheme.colorScheme.secondaryContainer,
    shape = RoundedCornerShape(12.dp),
    modifier = modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp, vertical = 6.dp)
      .testTag("shop_offline_banner")
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      Icon(
        imageVector = Icons.Default.CloudOff,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = Modifier.size(18.dp)
      )
      Text(
        text = "Offline mode — showing cached catalog",
        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
        color = MaterialTheme.colorScheme.onSecondaryContainer
      )
    }
  }
}

@Composable
fun ShopEmptyProductsState(
  subtitle: String = "Check back soon as new genuine parts and accessories are added.",
  onResetFilters: (() -> Unit)? = null,
  modifier: Modifier = Modifier
) {
  Card(
    shape = RoundedCornerShape(16.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    modifier = modifier
      .fillMaxWidth()
      .padding(16.dp)
      .testTag("shop_empty_products_state")
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(28.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      Box(
        modifier = Modifier
          .size(56.dp)
          .clip(CircleShape)
          .background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center
      ) {
        Icon(
          imageVector = Icons.Default.Inventory2,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(28.dp)
        )
      }
      Text(
        text = "No products yet",
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.onSurface
      )
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )
      if (onResetFilters != null) {
        OutlinedButton(
          onClick = onResetFilters,
          modifier = Modifier.heightIn(min = 48.dp)
        ) {
          Text("Reset Filters")
        }
      }
    }
  }
}

@Composable
fun ShopErrorRetryBanner(
  errorMessage: String,
  onRetry: () -> Unit,
  modifier: Modifier = Modifier
) {
  Card(
    shape = RoundedCornerShape(14.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f)),
    border = BorderStroke(1.dp, ErrorRed.copy(alpha = 0.4f)),
    modifier = modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp, vertical = 6.dp)
      .testTag("shop_error_retry_card")
  ) {
    Row(
      modifier = Modifier.padding(12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = ErrorRed)
      Text(
        text = errorMessage,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.weight(1f)
      )
      TextButton(onClick = onRetry, modifier = Modifier.heightIn(min = 48.dp)) {
        Text("Retry", fontWeight = FontWeight.Bold)
      }
    }
  }
}

@Composable
fun ShopSkeletonProductCard(modifier: Modifier = Modifier) {
  val transition = rememberInfiniteTransition(label = "skeleton")
  val alpha by transition.animateFloat(
    initialValue = 0.35f,
    targetValue = 0.75f,
    animationSpec = infiniteRepeatable(tween(800), RepeatMode.Reverse),
    label = "skeletonAlpha"
  )
  val shimmer = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = alpha)

  Card(
    shape = RoundedCornerShape(14.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    modifier = modifier.width(172.dp)
  ) {
    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(110.dp)
          .clip(RoundedCornerShape(10.dp))
          .background(shimmer)
      )
      Box(modifier = Modifier.fillMaxWidth(0.55f).height(12.dp).clip(RoundedCornerShape(4.dp)).background(shimmer))
      Box(modifier = Modifier.fillMaxWidth().height(14.dp).clip(RoundedCornerShape(4.dp)).background(shimmer))
      Box(modifier = Modifier.fillMaxWidth(0.45f).height(16.dp).clip(RoundedCornerShape(4.dp)).background(shimmer))
    }
  }
}

@Composable
fun ShopProductCard(
  product: Product,
  isWishlisted: Boolean,
  onToggleWishlist: (() -> Unit)? = null,
  onClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  val isWorkshop = product.isWorkshopProduct
  val isDarkSurface = MaterialTheme.colorScheme.surface.red < 0.25f
  val cardContainer = if (isWorkshop) {
    if (isDarkSurface) Color(0xFF281F12) else Color(0xFFFFFBEB)
  } else {
    MaterialTheme.colorScheme.surface
  }
  val cardBorderColor = if (isWorkshop) Color(0xFFD97706) else MaterialTheme.colorScheme.outline

  Card(
    shape = RoundedCornerShape(14.dp),
    colors = CardDefaults.cardColors(containerColor = cardContainer),
    border = BorderStroke(if (isWorkshop) 1.5.dp else 1.dp, cardBorderColor),
    elevation = CardDefaults.cardElevation(defaultElevation = if (isWorkshop) 2.dp else 1.dp),
    modifier = modifier
      .clip(RoundedCornerShape(14.dp))
      .clickable { onClick() }
      .testTag("shop_product_card_${product.id}")
  ) {
    Column(modifier = Modifier.padding(10.dp)) {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(126.dp)
          .clip(RoundedCornerShape(10.dp))
          .background(MaterialTheme.colorScheme.surfaceVariant)
      ) {
        val img = product.thumbnailUrl.ifBlank { product.primaryImageUrl }
        if (img.isNotBlank()) {
          AsyncImage(
            model = img,
            contentDescription = product.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
          )
        } else {
          Icon(
            imageVector = Icons.Default.BuildCircle,
            contentDescription = product.name,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(40.dp).align(Alignment.Center)
          )
        }

        if (product.discountPercent > 0) {
          Surface(
            color = MaterialTheme.colorScheme.tertiary,
            shape = RoundedCornerShape(bottomEnd = 10.dp),
            modifier = Modifier.align(Alignment.TopStart)
          ) {
            Text(
              text = "${product.discountPercent}% OFF",
              style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.ExtraBold,
                fontSize = 10.sp
              ),
              color = MaterialTheme.colorScheme.onTertiary,
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
            )
          }
        }

        if (onToggleWishlist != null) {
          IconButton(
            onClick = onToggleWishlist,
            modifier = Modifier
              .align(Alignment.TopEnd)
              .size(40.dp)
              .testTag("wishlist_toggle_${product.id}")
          ) {
            Surface(
              shape = CircleShape,
              color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
              modifier = Modifier.size(28.dp)
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = if (isWishlisted) Icons.Default.Favorite else Icons.Outlined.FavoriteBorder,
                  contentDescription = if (isWishlisted) "Remove from wishlist" else "Add to wishlist",
                  tint = if (isWishlisted) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.size(16.dp)
                )
              }
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(8.dp))

      // Seller Source Badge (Workshop Name vs NandhiApp Direct)
      Surface(
        color = if (isWorkshop) Color(0xFFD97706) else MaterialTheme.colorScheme.primaryContainer,
        shape = RoundedCornerShape(6.dp),
        modifier = Modifier.testTag("seller_badge_${product.id}")
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
          Icon(
            imageVector = if (isWorkshop) Icons.Default.Storefront else Icons.Default.Verified,
            contentDescription = null,
            tint = if (isWorkshop) Color.White else MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(10.dp)
          )
          Text(
            text = if (isWorkshop) product.workshopName else "NandhiApp Direct",
            style = MaterialTheme.typography.labelSmall.copy(
              fontWeight = FontWeight.Bold,
              fontSize = 9.5.sp
            ),
            color = if (isWorkshop) Color.White else MaterialTheme.colorScheme.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
      }

      Spacer(modifier = Modifier.height(4.dp))

      if (product.brand.isNotBlank()) {
        Text(
          text = product.brand.uppercase(),
          style = MaterialTheme.typography.labelSmall.copy(
            fontWeight = FontWeight.Bold,
            fontSize = 10.sp
          ),
          color = MaterialTheme.colorScheme.primary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }

      Text(
        text = product.name,
        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, fontSize = 13.5.sp),
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        minLines = 2
      )

      Spacer(modifier = Modifier.height(4.dp))

      if (product.reviewCount > 0) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
          Surface(
            color = SuccessGreen,
            shape = RoundedCornerShape(4.dp)
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
              verticalAlignment = Alignment.CenterVertically
            ) {
              Text(
                text = String.format("%.1f", product.ratingAvg),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                color = Color.White
              )
              Icon(Icons.Default.Star, contentDescription = null, tint = Color.White, modifier = Modifier.size(10.dp))
            }
          }
          Text(
            text = "(${product.reviewCount})",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }
        Spacer(modifier = Modifier.height(4.dp))
      }

      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        Text(
          text = formatInr(product.price),
          style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold, fontSize = 15.sp),
          color = MaterialTheme.colorScheme.onSurface
        )
        if (product.mrp > product.price) {
          Text(
            text = formatInr(product.mrp),
            style = MaterialTheme.typography.bodySmall.copy(
              textDecoration = TextDecoration.LineThrough,
              fontSize = 11.sp
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }
      }

      Spacer(modifier = Modifier.height(4.dp))

      val stockColor = when {
        !product.isInStock -> ErrorRed
        product.stockQty <= 3 -> WarningAmber
        else -> SuccessGreen
      }
      Text(
        text = product.stockLabel,
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 10.5.sp),
        color = stockColor,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )
    }
  }
}

fun resolveShopCategoryIcon(iconName: String): ImageVector = when (iconName.lowercase()) {
  "oil", "lubricants", "fluids" -> Icons.Default.Opacity
  "battery", "electrical" -> Icons.Default.BatteryChargingFull
  "tyre", "tyres", "wheels" -> Icons.Default.TireRepair
  "brake", "brakes" -> Icons.Default.DiscFull
  "filter", "filters" -> Icons.Default.FilterAlt
  "tools", "spares", "parts" -> Icons.Default.Build
  "care", "wash", "detailing" -> Icons.Default.LocalCarWash
  "lights", "lighting" -> Icons.Default.LightMode
  "ac", "cooling" -> Icons.Default.AcUnit
  "accessories", "interior" -> Icons.Default.DirectionsCar
  else -> Icons.Default.Category
}
