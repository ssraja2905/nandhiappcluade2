package com.example.ui.components

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.BookingStatus
import com.example.data.model.ServiceCategory
import com.example.data.model.UserRole
import com.example.ui.theme.*

@Composable
fun NandhiLogoBadge(
  modifier: Modifier = Modifier,
  size: Dp = 34.dp,
  showText: Boolean = true,
  isDarkBackground: Boolean = MaterialTheme.colorScheme.background.luminance() < 0.5f,
  tagline: String = "Everything Automotive. One App"
) {
  Row(
    modifier = modifier,
    verticalAlignment = Alignment.CenterVertically
  ) {
    // Official NandhiApp Logo directly (Uploaded logo alone, no AI edits)
    Image(
      painter = painterResource(id = R.drawable.nandhi_logo),
      contentDescription = "NandhiApp Logo",
      modifier = Modifier
        .size(size)
        .testTag("brand_logo_emblem")
    )

    if (showText) {
      Spacer(modifier = Modifier.width(6.dp))
      Column(
        verticalArrangement = Arrangement.Center,
        modifier = Modifier.weight(1f, fill = false)
      ) {
        Text(
          text = buildAnnotatedString {
            withStyle(SpanStyle(color = if (isDarkBackground) Color(0xFFF8FAFC) else Color(0xFF0F172A), fontWeight = FontWeight.Black)) {
              append("Nandhi")
            }
            withStyle(SpanStyle(color = NandhiRed, fontWeight = FontWeight.Black)) {
              append("App")
            }
            withStyle(SpanStyle(color = if (isDarkBackground) Color(0xFF94A3B8) else Color(0xFF64748B), fontWeight = FontWeight.Bold, fontSize = 8.5.sp, baselineShift = BaselineShift.Superscript)) {
              append("®")
            }
          },
          fontSize = 16.sp,
          letterSpacing = 0.1.sp,
          maxLines = 1,
          softWrap = false
        )
        Text(
          text = tagline,
          style = MaterialTheme.typography.labelSmall.copy(
            fontWeight = FontWeight.Bold,
            fontSize = 8.5.sp,
            letterSpacing = 0.sp,
            color = if (isDarkBackground) Color(0xFFCBD5E1) else AutomotiveGray
          ),
          maxLines = 1,
          softWrap = false,
          overflow = TextOverflow.Ellipsis
        )
      }
    }
  }
}

@Composable
fun NandhiTopBar(
  currentLocation: String,
  currentRole: UserRole,
  onLocationClick: () -> Unit,
  onRoleClick: () -> Unit,
  onEmergencyClick: () -> Unit = {},
  cartItemCount: Int = 0,
  onCartClick: () -> Unit = {},
  onLogoClick: () -> Unit = {},
  isDarkMode: Boolean = true,
  onToggleTheme: () -> Unit = {},
  modifier: Modifier = Modifier
) {
  val barBg = if (isDarkMode) AutomotiveBlack else Color.White
  val borderCol = if (isDarkMode) Color(0xFF2E3038) else Color(0xFFE2E8F0)
  val textColor = if (isDarkMode) Color.White else Color(0xFF0F172A)
  val controlBg = if (isDarkMode) AutomotiveDarkCard else Color(0xFFF1F5F9)

  Surface(
    modifier = modifier.fillMaxWidth(),
    color = barBg,
    tonalElevation = 2.dp,
    shadowElevation = 2.dp
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .statusBarsPadding()
        .padding(horizontal = 12.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween
    ) {
      // 1. Logo and Brand with Location directly underneath
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.weight(1f, fill = false)
      ) {
        Image(
          painter = painterResource(id = R.drawable.nandhi_header_logo),
          contentDescription = "NandhiApp Logo",
          modifier = Modifier
            .size(46.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable { onLogoClick() }
            .testTag("brand_logo_emblem")
        )

        Spacer(modifier = Modifier.width(8.dp))

        Column(
          verticalArrangement = Arrangement.Center
        ) {
          Text(
            text = buildAnnotatedString {
              withStyle(SpanStyle(color = if (isDarkMode) Color(0xFFF8FAFC) else Color(0xFF0F172A), fontWeight = FontWeight.Black)) {
                append("Nandhi")
              }
              withStyle(SpanStyle(color = NandhiRed, fontWeight = FontWeight.Black)) {
                append("App")
              }
              withStyle(SpanStyle(color = if (isDarkMode) Color(0xFF94A3B8) else Color(0xFF64748B), fontWeight = FontWeight.Bold, fontSize = 9.sp, baselineShift = BaselineShift.Superscript)) {
                append("®")
              }
            },
            fontSize = 20.sp,
            letterSpacing = 0.1.sp,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier
              .clip(RoundedCornerShape(6.dp))
              .clickable { onLogoClick() }
              .testTag("top_bar_logo_title")
          )

          // Location Selector directly under Brand Name
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
              .clip(RoundedCornerShape(6.dp))
              .clickable { onLocationClick() }
              .padding(vertical = 1.dp)
              .testTag("location_selector_pill")
          ) {
            Icon(
              imageVector = Icons.Default.LocationOn,
              contentDescription = "Location",
              tint = NandhiRed,
              modifier = Modifier.size(12.dp)
            )
            Spacer(modifier = Modifier.width(2.dp))
            Text(
              text = currentLocation.substringBefore(",").ifBlank { "Coimbatore" },
              style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = 11.sp,
                color = if (isDarkMode) Color(0xFFCBD5E1) else AutomotiveGray
              ),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.width(1.dp))
            Icon(
              imageVector = Icons.Default.ArrowDropDown,
              contentDescription = "Select City",
              tint = if (isDarkMode) Color(0xFFCBD5E1) else AutomotiveGray,
              modifier = Modifier.size(13.dp)
            )
          }
        }
      }

      Spacer(modifier = Modifier.width(8.dp))

      // 2. Right-Aligned Action Icons: Cart, Theme, Logout (Evenly spaced, fixed size, 48dp accessible cart target)
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        // Shop Cart Button with live badge (hidden when empty)
        Box(
          modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .semantics(mergeDescendants = true) {
              contentDescription = "Cart, $cartItemCount items"
            }
            .clickable { onCartClick() }
            .testTag("top_bar_cart_button"),
          contentAlignment = Alignment.Center
        ) {
          BadgedBox(
            badge = {
              if (cartItemCount > 0) {
                Badge(
                  containerColor = AccentOrange,
                  contentColor = Color.White,
                  modifier = Modifier.testTag("top_bar_cart_badge")
                ) {
                  Text(
                    text = if (cartItemCount > 99) "99+" else cartItemCount.toString(),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                  )
                }
              }
            }
          ) {
            Box(
              modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary)
                .border(BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)), CircleShape),
              contentAlignment = Alignment.Center
            ) {
              Icon(
                imageVector = Icons.Outlined.ShoppingCart,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(18.dp)
              )
            }
          }
        }

        // Dark / Light Theme Toggle Button
        Box(
          modifier = Modifier
            .size(32.dp)
            .clip(CircleShape)
            .background(controlBg)
            .border(BorderStroke(1.dp, borderCol), CircleShape)
            .clickable { onToggleTheme() }
            .testTag("theme_toggle_button"),
          contentAlignment = Alignment.Center
        ) {
          Icon(
            imageVector = if (isDarkMode) Icons.Default.LightMode else Icons.Default.DarkMode,
            contentDescription = if (isDarkMode) "Switch to Light Mode" else "Switch to Dark Mode",
            tint = if (isDarkMode) Color(0xFFFFD54F) else Color(0xFF1E293B),
            modifier = Modifier.size(16.dp)
          )
        }

        // Logout Button
        Box(
          modifier = Modifier
            .size(32.dp)
            .clip(CircleShape)
            .background(controlBg)
            .border(BorderStroke(1.dp, borderCol), CircleShape)
            .clickable { onRoleClick() }
            .testTag("top_bar_logout_button"),
          contentAlignment = Alignment.Center
        ) {
          Icon(
            imageVector = Icons.Default.Logout,
            contentDescription = "Sign Out",
            tint = if (isDarkMode) Color(0xFFF87171) else NandhiRed,
            modifier = Modifier.size(16.dp)
          )
        }
      }
    }
  }
}

@Composable
fun StatusBadge(
  status: BookingStatus,
  modifier: Modifier = Modifier
) {
  val (bgColor, textColor, icon) = when (status) {
    BookingStatus.REQUESTED -> Triple(StatusOrangeBg, StatusOrange, Icons.Default.Schedule)
    BookingStatus.ACCEPTED -> Triple(StatusBlueBg, StatusBlue, Icons.Default.Done)
    BookingStatus.VEHICLE_RECEIVED -> Triple(Color(0xFFEDE9FE), Color(0xFF7C3AED), Icons.Default.DirectionsCar)
    BookingStatus.SERVICE_STARTED -> Triple(StatusBlueBg, StatusBlue, Icons.Default.Handyman)
    BookingStatus.SERVICE_COMPLETED -> Triple(StatusGreenBg, StatusGreen, Icons.Default.CheckCircle)
    BookingStatus.READY_FOR_PICKUP -> Triple(StatusGreenBg, StatusGreen, Icons.Default.Key)
    BookingStatus.DELIVERED -> Triple(Color(0xFFE2E8F0), AutomotiveGray, Icons.Default.Verified)
    BookingStatus.CANCELLED -> Triple(NandhiRedSoft, NandhiRed, Icons.Default.Close)
  }

  Surface(
    shape = RoundedCornerShape(12.dp),
    color = bgColor,
    modifier = modifier
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = textColor,
        modifier = Modifier.size(13.dp)
      )
      Spacer(modifier = Modifier.width(4.dp))
      Text(
        text = status.display,
        style = MaterialTheme.typography.labelSmall.copy(
          color = textColor,
          fontWeight = FontWeight.Bold,
          fontSize = 11.sp
        )
      )
    }
  }
}

@Composable
fun RatingStarRow(
  rating: Double,
  reviewCount: Int? = null,
  modifier: Modifier = Modifier,
  starSize: Dp = 14.dp,
  fontSize: Int = 12
) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier = modifier
  ) {
    Surface(
      shape = RoundedCornerShape(6.dp),
      color = Color(0xFF16A34A),
      modifier = Modifier.padding(end = 4.dp)
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
      ) {
        Text(
          text = String.format("%.1f", rating),
          style = MaterialTheme.typography.labelSmall.copy(
            color = Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = fontSize.sp
          )
        )
        Spacer(modifier = Modifier.width(2.dp))
        Icon(
          imageVector = Icons.Default.Star,
          contentDescription = null,
          tint = Color.White,
          modifier = Modifier.size(starSize)
        )
      }
    }
    if (reviewCount != null) {
      Text(
        text = "($reviewCount reviews)",
        style = MaterialTheme.typography.bodySmall.copy(
          color = AutomotiveGray,
          fontSize = (fontSize - 1).sp
        )
      )
    }
  }
}

@Composable
fun PriceDisplay(
  standardPrice: Int,
  offerPrice: Int?,
  modifier: Modifier = Modifier,
  textSize: Int = 15
) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier = modifier
  ) {
    val effectivePrice = offerPrice ?: standardPrice
    Text(
      text = "₹$effectivePrice",
      style = MaterialTheme.typography.titleMedium.copy(
        fontWeight = FontWeight.Bold,
        fontSize = textSize.sp,
        color = NandhiRed
      )
    )
    if (offerPrice != null && offerPrice < standardPrice) {
      Spacer(modifier = Modifier.width(6.dp))
      Text(
        text = "₹$standardPrice",
        style = MaterialTheme.typography.bodySmall.copy(
          fontSize = (textSize - 3).sp,
          color = AutomotiveGray,
          textDecoration = TextDecoration.LineThrough
        )
      )
    }
  }
}

@Composable
fun CategoryIcon(
  iconName: String,
  modifier: Modifier = Modifier,
  tint: Color = NandhiRed
) {
  val vector: ImageVector = when (iconName) {
    "alignment" -> Icons.Default.SyncAlt
    "tyre" -> Icons.Default.DonutLarge
    "wash" -> Icons.Default.LocalCarWash
    "detailing" -> Icons.Default.AutoAwesome
    "service" -> Icons.Default.BuildCircle
    "battery" -> Icons.Default.BatteryChargingFull
    "ac" -> Icons.Default.AcUnit
    "paint" -> Icons.Default.ColorLens
    "parts" -> Icons.Default.Handyman
    else -> Icons.Default.DirectionsCar
  }
  Icon(
    imageVector = vector,
    contentDescription = iconName,
    tint = tint,
    modifier = modifier
  )
}

@Composable
fun CategoryArtwork(
  iconName: String,
  modifier: Modifier = Modifier
) {
  val resId = when (iconName) {
    "alignment" -> R.drawable.cat_wheel_alignment
    "tyre" -> R.drawable.cat_tyre_nitrogen
    "wash" -> R.drawable.cat_foam_wash
    "detailing" -> R.drawable.cat_ceramic_detailing
    "service" -> R.drawable.cat_periodic_service
    "battery" -> R.drawable.cat_battery_electrics
    "ac" -> R.drawable.cat_ac_repair
    "paint" -> R.drawable.cat_denting_painting
    "parts" -> R.drawable.cat_parts_spares
    else -> R.drawable.cat_wheel_alignment
  }
  Image(
    painter = painterResource(id = resId),
    contentDescription = null,
    contentScale = ContentScale.Fit,
    modifier = modifier
  )
}

/**
 * Service Category Card matching Image 2 visual direction:
 * - Rounded Charcoal card with vibrant Nandhi Red glowing border
 * - Top-right Red pill badge with "From ₹xxx"
 * - High-resolution 3D automotive illustration
 * - Bold, crisp white category title centered at bottom
 */
@Composable
fun ServiceCategoryCard(
  category: ServiceCategory,
  onClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = Color(0xFF141419),
    border = BorderStroke(1.5.dp, NandhiRed.copy(alpha = 0.9f)),
    shadowElevation = 4.dp,
    modifier = modifier
      .aspectRatio(0.95f)
      .clip(RoundedCornerShape(16.dp))
      .clickable { onClick() }
  ) {
    Box(modifier = Modifier.fillMaxSize()) {
      // 1. Top-Right Red Price Pill Badge
      Surface(
        shape = RoundedCornerShape(topEnd = 14.dp, bottomStart = 10.dp),
        color = NandhiRed,
        modifier = Modifier.align(Alignment.TopEnd)
      ) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
        ) {
          Text(
            text = "From",
            style = MaterialTheme.typography.labelSmall.copy(
              fontSize = 8.5.sp,
              fontWeight = FontWeight.Medium,
              color = Color(0xFFFFD1D4)
            )
          )
          Text(
            text = "₹${category.startingPrice}",
            style = MaterialTheme.typography.labelMedium.copy(
              fontSize = 12.sp,
              fontWeight = FontWeight.Black,
              color = Color.White
            )
          )
        }
      }

      // 2. Center Illustration + Bottom Title
      Column(
        modifier = Modifier
          .fillMaxSize()
          .padding(horizontal = 6.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
      ) {
        Spacer(modifier = Modifier.height(2.dp))

        // 3D Automotive Illustration
        CategoryArtwork(
          iconName = category.iconName,
          modifier = Modifier
            .weight(1f)
            .fillMaxWidth()
            .padding(horizontal = 4.dp)
        )

        // Bold White Label at bottom
        Text(
          text = category.name,
          style = MaterialTheme.typography.labelMedium.copy(
            fontWeight = FontWeight.ExtraBold,
            fontSize = 11.5.sp,
            color = Color.White,
            letterSpacing = 0.1.sp,
            textAlign = TextAlign.Center
          ),
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier
            .fillMaxWidth()
            .padding(top = 2.dp, bottom = 2.dp)
        )
      }
    }
  }
}

// Card showing a workshop's summary, category tag, price range, rating, and actions.
@Composable
fun ServiceProviderCard(
  title: String,
  categoryTag: String,
  priceRange: String,
  modifier: Modifier = Modifier,
  rating: Double = 4.8,
  reviewCount: Int = 120,
  locality: String? = null,
  distanceKm: Double? = null,
  isVerified: Boolean = true,
  isOpenNow: Boolean = true,
  activeOfferText: String? = null,
  servicesPreview: List<String> = emptyList(),
  logoBase64: String? = null,
  isDoorstepAvailable: Boolean? = null,
  primaryActionLabel: String = "Book Slot",
  secondaryActionLabel: String? = "Services",
  onPrimaryAction: () -> Unit = {},
  onSecondaryAction: (() -> Unit)? = null,
  onClick: () -> Unit = {},
  testTag: String = "service_provider_card"
) {
  Card(
    shape = RoundedCornerShape(16.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)),
    modifier = modifier
      .fillMaxWidth()
      .clickable { onClick() }
      .testTag(testTag)
  ) {
    Column(modifier = Modifier.padding(14.dp)) {
      // 1. Logo + Title + Verified badge + Category Tag
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
      ) {
        Row(
          modifier = Modifier.weight(1f).padding(end = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          WorkshopLogoBadge(
            logoBase64 = logoBase64,
            workshopName = title,
            size = 40.dp,
            shape = RoundedCornerShape(8.dp)
          )

          Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(
                  fontWeight = FontWeight.Bold,
                  fontSize = 15.sp
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
              if (isVerified) {
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                  imageVector = Icons.Default.CheckCircle,
                  contentDescription = "Verified Provider",
                  tint = Color(0xFF2563EB),
                  modifier = Modifier.size(15.dp)
                )
              }
            }

            if (!locality.isNullOrBlank()) {
              Spacer(modifier = Modifier.height(2.dp))
              Text(
                text = if (distanceKm != null) "$locality • $distanceKm km" else locality,
                style = MaterialTheme.typography.bodySmall.copy(color = AutomotiveGray, fontSize = 11.5.sp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
            }
          }
        }

        // Category Tag Pill
        Surface(
          shape = RoundedCornerShape(8.dp),
          color = NandhiRedSoft,
          border = BorderStroke(0.5.dp, NandhiRed.copy(alpha = 0.3f))
        ) {
          Text(
            text = categoryTag,
            style = MaterialTheme.typography.labelSmall.copy(
              fontWeight = FontWeight.Bold,
              fontSize = 11.sp,
              color = NandhiRed
            ),
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
          )
        }
      }

      if (isDoorstepAvailable != null) {
        Spacer(modifier = Modifier.height(6.dp))
        DoorstepStatusBadge(isAvailable = isDoorstepAvailable)
      }

      Spacer(modifier = Modifier.height(10.dp))

      // 2. Rating & Price Range Section
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        RatingStarRow(rating = rating, reviewCount = reviewCount)

        // Price Range Highlight
        Row(verticalAlignment = Alignment.CenterVertically) {
          Surface(
            shape = RoundedCornerShape(6.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
            modifier = Modifier.padding(end = 6.dp)
          ) {
            Text(
              text = if (isOpenNow) "OPEN" else "CLOSED",
              style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Bold,
                fontSize = 9.5.sp,
                color = if (isOpenNow) StatusGreen else NandhiRed
              ),
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            )
          }
          Column(horizontalAlignment = Alignment.End) {
            Text(
              text = "Price Range",
              style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 9.5.sp,
                color = AutomotiveGray,
                fontWeight = FontWeight.Medium
              )
            )
            Text(
              text = priceRange,
              style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.ExtraBold,
                fontSize = 13.sp,
                color = NandhiRed
              )
            )
          }
        }
      }

      // Optional Services preview tags
      if (servicesPreview.isNotEmpty()) {
        Spacer(modifier = Modifier.height(8.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          servicesPreview.take(3).forEach { svc ->
            Surface(
              shape = RoundedCornerShape(6.dp),
              color = MaterialTheme.colorScheme.surfaceVariant
            ) {
              Text(
                text = svc,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.5.dp),
                maxLines = 1,
                softWrap = false
              )
            }
          }
        }
      }

      // Optional active offer
      if (!activeOfferText.isNullOrBlank()) {
        Spacer(modifier = Modifier.height(8.dp))
        Surface(
          shape = RoundedCornerShape(6.dp),
          color = NandhiRedSoft
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
          ) {
            Icon(Icons.Default.LocalOffer, contentDescription = null, tint = NandhiRed, modifier = Modifier.size(12.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text(
              text = activeOfferText,
              style = MaterialTheme.typography.labelSmall.copy(
                color = NandhiRed,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp
              ),
              maxLines = 1,
              softWrap = false
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(12.dp))

      // 3. Action Row
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        if (onSecondaryAction != null && secondaryActionLabel != null) {
          OutlinedButton(
            onClick = onSecondaryAction,
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.outlinedButtonColors(
              containerColor = MaterialTheme.colorScheme.surface,
              contentColor = NandhiRed
            ),
            border = BorderStroke(1.dp, NandhiRed.copy(alpha = 0.5f)),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
            modifier = Modifier.weight(1f)
          ) {
            Text(
              text = secondaryActionLabel,
              fontSize = 12.sp,
              fontWeight = FontWeight.Bold,
              color = NandhiRed,
              maxLines = 1,
              softWrap = false
            )
          }
        }

        Button(
          onClick = onPrimaryAction,
          colors = ButtonDefaults.buttonColors(
            containerColor = NandhiRed,
            contentColor = Color.White
          ),
          shape = RoundedCornerShape(10.dp),
          contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
          modifier = if (onSecondaryAction != null) Modifier.weight(1f) else Modifier.fillMaxWidth()
        ) {
          Text(
            text = primaryActionLabel,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            maxLines = 1,
            softWrap = false
          )
        }
      }
    }
  }
}

// Compact single-row search bar with centered icons and optional filter controls.
@Composable
fun NandhiSingleRowSearchBar(
  query: String,
  onQueryChange: (String) -> Unit,
  placeholderText: String = "Search 3D alignment, tyres, foam wash, brake service...",
  onFilterClick: (() -> Unit)? = null,
  modifier: Modifier = Modifier
) {
  Surface(
    shape = RoundedCornerShape(14.dp),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
    shadowElevation = 1.dp,
    modifier = modifier
      .fillMaxWidth()
      .height(48.dp)
  ) {
    Row(
      modifier = Modifier
        .fillMaxSize()
        .padding(horizontal = 14.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      Icon(
        imageVector = Icons.Default.Search,
        contentDescription = "Search",
        tint = NandhiRed,
        modifier = Modifier.size(20.dp)
      )

      Spacer(modifier = Modifier.width(10.dp))

      Box(
        modifier = Modifier.weight(1f),
        contentAlignment = Alignment.CenterStart
      ) {
        if (query.isEmpty()) {
          Text(
            text = placeholderText,
            style = MaterialTheme.typography.bodyMedium.copy(
              color = AutomotiveGray,
              fontSize = 13.sp
            ),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
          )
        }
        BasicTextField(
          value = query,
          onValueChange = onQueryChange,
          singleLine = true,
          textStyle = MaterialTheme.typography.bodyMedium.copy(
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Medium
          ),
          cursorBrush = SolidColor(NandhiRed),
          modifier = Modifier.fillMaxWidth()
        )
      }

      if (query.isNotEmpty()) {
        IconButton(
          onClick = { onQueryChange("") },
          modifier = Modifier.size(36.dp)
        ) {
          Icon(
            imageVector = Icons.Default.Clear,
            contentDescription = "Clear",
            tint = AutomotiveGray,
            modifier = Modifier.size(18.dp)
          )
        }
      } else if (onFilterClick != null) {
        IconButton(
          onClick = onFilterClick,
          modifier = Modifier.size(36.dp)
        ) {
          Icon(
            imageVector = Icons.Default.Tune,
            contentDescription = "Filters",
            tint = AutomotiveGray,
            modifier = Modifier.size(18.dp)
          )
        }
      }
    }
  }
}

// Sign in with Google button.
@Composable
fun NandhiGoogleSignInButton(
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  text: String = "Sign in with Google"
) {
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = Color.White,
    border = BorderStroke(1.dp, Color(0xFFDADCE0)),
    shadowElevation = 1.dp,
    modifier = modifier
      .fillMaxWidth()
      .height(50.dp)
      .clip(RoundedCornerShape(12.dp))
      .clickable { onClick() }
      .testTag("google_signin_button")
  ) {
    Row(
      modifier = Modifier
        .fillMaxSize()
        .padding(horizontal = 16.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.Center
    ) {
      Icon(
        painter = painterResource(id = R.drawable.ic_google_g),
        contentDescription = "Google",
        tint = Color.Unspecified,
        modifier = Modifier.size(20.dp)
      )
      Spacer(modifier = Modifier.width(12.dp))
      Text(
        text = text,
        style = MaterialTheme.typography.titleMedium.copy(
          fontSize = 14.5.sp,
          fontWeight = FontWeight.SemiBold,
          color = Color(0xFF1F1F1F)
        )
      )
    }
  }
}

// Sign in with Apple button.
@Composable
fun NandhiAppleSignInButton(
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  text: String = "Continue with Apple"
) {
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = Color.Black,
    border = BorderStroke(1.dp, Color(0xFF333333)),
    shadowElevation = 1.dp,
    modifier = modifier
      .fillMaxWidth()
      .height(50.dp)
      .clip(RoundedCornerShape(12.dp))
      .clickable { onClick() }
      .testTag("apple_signin_button")
  ) {
    Row(
      modifier = Modifier
        .fillMaxSize()
        .padding(horizontal = 16.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.Center
    ) {
      Icon(
        painter = painterResource(id = R.drawable.ic_apple_logo),
        contentDescription = "Apple",
        tint = Color.White,
        modifier = Modifier.size(20.dp)
      )
      Spacer(modifier = Modifier.width(12.dp))
      Text(
        text = text,
        style = MaterialTheme.typography.titleMedium.copy(
          fontSize = 14.5.sp,
          fontWeight = FontWeight.SemiBold,
          color = Color.White
        )
      )
    }
  }
}

// Bottom navigation bar for workshop partners.
@Composable
fun WorkshopPartnerFooterBar(
  currentScreen: com.example.ui.viewmodel.Screen,
  onNavigate: (com.example.ui.viewmodel.Screen) -> Unit,
  modifier: Modifier = Modifier
) {
  Surface(
    modifier = modifier.fillMaxWidth(),
    color = Color(0xFF141518),
    shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
    border = BorderStroke(1.dp, Color(0xFF25272F)),
    tonalElevation = 6.dp,
    shadowElevation = 8.dp
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .navigationBarsPadding()
        .padding(horizontal = 4.dp, vertical = 8.dp),
      horizontalArrangement = Arrangement.SpaceEvenly,
      verticalAlignment = Alignment.CenterVertically
    ) {
      WorkshopFooterItem(
        icon = Icons.Default.ListAlt,
        label = "Jobs",
        isSelected = currentScreen == com.example.ui.viewmodel.Screen.PartnerBookings,
        testTag = "workshop_footer_job_cards",
        onClick = { onNavigate(com.example.ui.viewmodel.Screen.PartnerBookings) },
        modifier = Modifier.weight(1f)
      )

      WorkshopFooterItem(
        icon = Icons.Default.Sell,
        label = "Services",
        isSelected = currentScreen == com.example.ui.viewmodel.Screen.PartnerServices,
        testTag = "workshop_footer_my_services",
        onClick = { onNavigate(com.example.ui.viewmodel.Screen.PartnerServices) },
        modifier = Modifier.weight(1f)
      )

      WorkshopFooterItem(
        icon = Icons.Default.LocalOffer,
        label = "Offers",
        isSelected = currentScreen == com.example.ui.viewmodel.Screen.PartnerOffers,
        testTag = "workshop_footer_my_offers",
        onClick = { onNavigate(com.example.ui.viewmodel.Screen.PartnerOffers) },
        modifier = Modifier.weight(1f)
      )

      WorkshopFooterItem(
        icon = Icons.Default.AccountBalance,
        label = "Payouts",
        isSelected = currentScreen == com.example.ui.viewmodel.Screen.PartnerSettlement,
        testTag = "workshop_footer_payouts",
        onClick = { onNavigate(com.example.ui.viewmodel.Screen.PartnerSettlement) },
        modifier = Modifier.weight(1f)
      )

      WorkshopFooterItem(
        icon = Icons.Default.Tune,
        label = "CRM/ERP",
        badgeText = "PRO",
        isSelected = currentScreen == com.example.ui.viewmodel.Screen.PartnerBusinessSuite,
        testTag = "workshop_footer_crm_erp",
        onClick = { onNavigate(com.example.ui.viewmodel.Screen.PartnerBusinessSuite) },
        modifier = Modifier.weight(1f)
      )
    }
  }
}

@Composable
private fun WorkshopFooterItem(
  icon: ImageVector,
  label: String,
  isSelected: Boolean,
  testTag: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  badgeText: String? = null
) {
  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
    modifier = modifier
      .clip(RoundedCornerShape(10.dp))
      .clickable { onClick() }
      .padding(vertical = 4.dp, horizontal = 2.dp)
      .testTag(testTag)
  ) {
    Box(
      modifier = Modifier.height(36.dp).widthIn(min = 44.dp),
      contentAlignment = Alignment.Center
    ) {
      Box(
        modifier = Modifier
          .size(34.dp)
          .clip(CircleShape)
          .background(if (isSelected) NandhiRed else Color(0xFF22242B))
          .border(
            width = 1.dp,
            color = if (isSelected) NandhiRed else Color(0xFF333742),
            shape = CircleShape
          ),
        contentAlignment = Alignment.Center
      ) {
        Icon(
          imageVector = icon,
          contentDescription = label,
          tint = if (isSelected) Color.White else NandhiRed,
          modifier = Modifier.size(18.dp)
        )
      }
      if (!badgeText.isNullOrBlank()) {
        Surface(
          shape = RoundedCornerShape(5.dp),
          color = Color(0xFFF59E0B),
          border = BorderStroke(1.dp, Color(0xFF14161B)),
          modifier = Modifier
            .align(Alignment.TopEnd)
            .offset(x = 2.dp, y = (-2).dp)
            .testTag("workshop_footer_pro_badge")
        ) {
          Text(
            text = badgeText,
            fontSize = 7.sp,
            lineHeight = 8.5.sp,
            fontWeight = FontWeight.Black,
            color = Color(0xFF111827),
            letterSpacing = 0.3.sp,
            modifier = Modifier.padding(horizontal = 3.dp, vertical = 1.dp)
          )
        }
      }
    }
    Spacer(modifier = Modifier.height(3.dp))
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall.copy(
        fontSize = 9.5.sp,
        fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
        textAlign = TextAlign.Center
      ),
      color = if (isSelected) Color.White else Color(0xFFD1D5DB),
      maxLines = 1,
      softWrap = false,
      overflow = TextOverflow.Ellipsis
    )
  }
}

// Decodes a base64 image string into a Compose ImageBitmap, returning null on failure.
fun decodeBase64ToImageBitmap(base64Str: String?): androidx.compose.ui.graphics.ImageBitmap? {
  if (base64Str.isNullOrBlank()) return null
  return try {
    val cleanBase64 = if (base64Str.contains(",")) base64Str.substringAfter(",") else base64Str
    val bytes = Base64.decode(cleanBase64, Base64.DEFAULT)
    val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    bitmap?.asImageBitmap()
  } catch (e: Exception) {
    null
  }
}

// Renders a workshop's custom logo or an initial badge fallback.
@Composable
fun WorkshopLogoBadge(
  logoBase64: String?,
  workshopName: String,
  modifier: Modifier = Modifier,
  size: Dp = 38.dp,
  shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(8.dp)
) {
  val imageBitmap = remember(logoBase64) { decodeBase64ToImageBitmap(logoBase64) }
  if (imageBitmap != null) {
    Image(
      bitmap = imageBitmap,
      contentDescription = "$workshopName Logo",
      contentScale = ContentScale.Crop,
      modifier = modifier
        .size(size)
        .clip(shape)
        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f), shape)
    )
  } else {
    Surface(
      shape = shape,
      color = NandhiRed.copy(alpha = 0.12f),
      border = BorderStroke(1.dp, NandhiRed.copy(alpha = 0.35f)),
      modifier = modifier.size(size)
    ) {
      Box(contentAlignment = Alignment.Center) {
        Text(
          text = workshopName.take(1).uppercase(),
          fontWeight = FontWeight.ExtraBold,
          color = NandhiRed,
          fontSize = (size.value * 0.45).sp
        )
      }
    }
  }
}

// Indicates whether doorstep pickup and drop is supported.
@Composable
fun DoorstepStatusBadge(
  isAvailable: Boolean,
  modifier: Modifier = Modifier
) {
  Surface(
    shape = RoundedCornerShape(6.dp),
    color = if (isAvailable) StatusGreenBg else Color(0xFFFEF3C7),
    border = BorderStroke(1.dp, if (isAvailable) StatusGreen.copy(alpha = 0.4f) else Color(0xFFF59E0B).copy(alpha = 0.4f)),
    modifier = modifier
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
      Icon(
        imageVector = if (isAvailable) Icons.Default.DirectionsCar else Icons.Default.Storefront,
        contentDescription = null,
        tint = if (isAvailable) StatusGreen else Color(0xFFD97706),
        modifier = Modifier.size(12.dp)
      )
      Text(
        text = if (isAvailable) "Doorstep Available" else "Direct Visit Only",
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        color = if (isAvailable) StatusGreen else Color(0xFFB45309)
      )
    }
  }
}

// Indian HSRP registration plate badge with IND strip and monospace text.
@Composable
fun HsrpNumberPlate(
  regNumber: String,
  modifier: Modifier = Modifier
) {
  val clean = if (regNumber.isBlank()) "TN 38 AB 1234" else regNumber
  Surface(
    shape = RoundedCornerShape(6.dp),
    color = Color(0xFFF8FAFC),
    border = BorderStroke(1.2.dp, Color(0xFF1E293B)),
    shadowElevation = 2.dp,
    modifier = modifier.height(30.dp)
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.padding(horizontal = 2.dp)
    ) {
      // Blue IND Strip
      Surface(
        shape = RoundedCornerShape(topStart = 4.dp, bottomStart = 4.dp),
        color = Color(0xFF0A3A82),
        modifier = Modifier
          .fillMaxHeight()
          .padding(vertical = 2.dp)
          .padding(start = 2.dp, end = 4.dp)
      ) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.Center,
          modifier = Modifier.padding(horizontal = 4.dp)
        ) {
          Box(
            modifier = Modifier
              .size(5.dp)
              .clip(CircleShape)
              .background(Color(0xFFE2E8F0))
          )
          Spacer(modifier = Modifier.height(1.dp))
          Text(
            text = "IND",
            fontSize = 7.sp,
            fontWeight = FontWeight.Black,
            color = Color.White,
            letterSpacing = 0.5.sp
          )
        }
      }

      // Stamped Registration Text
      Text(
        text = clean.uppercase(),
        style = MaterialTheme.typography.labelMedium.copy(
          fontWeight = FontWeight.Black,
          fontSize = 13.sp,
          letterSpacing = 1.2.sp,
          color = Color(0xFF0F172A),
          fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
        ),
        modifier = Modifier.padding(horizontal = 6.dp)
      )
    }
  }
}



