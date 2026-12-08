package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.BookingStatus
import com.example.data.model.Vehicle
import com.example.data.model.Workshop
import com.example.data.model.WorkshopService
import com.example.ui.theme.*
import java.text.NumberFormat
import java.util.Locale

// Shared UI components built on NandhiApp theme tokens.

fun formatCurrencyINR(amount: Int): String {
  val format = NumberFormat.getCurrencyInstance(Locale("en", "IN"))
  format.maximumFractionDigits = 0
  return format.format(amount)
}

// Buttons

@Composable
fun NandhiPrimaryButton(
  text: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  isLoading: Boolean = false,
  icon: ImageVector? = null,
  testTag: String = "primary_button"
) {
  Button(
    onClick = onClick,
    enabled = enabled && !isLoading,
    colors = ButtonDefaults.buttonColors(
      containerColor = PrimaryBlue,
      contentColor = Color.White,
      disabledContainerColor = CanvasCoolGrey200,
      disabledContentColor = TextTertiary
    ),
    shape = RoundedCornerShape(NandhiRadius.m),
    contentPadding = PaddingValues(horizontal = NandhiSpacing.l, vertical = NandhiSpacing.m),
    modifier = modifier
      .defaultMinSize(minHeight = NandhiTouchTarget.min)
      .testTag(testTag)
  ) {
    if (isLoading) {
      CircularProgressIndicator(
        color = Color.White,
        strokeWidth = 2.dp,
        modifier = Modifier.size(NandhiIconSize.s)
      )
      Spacer(modifier = Modifier.width(NandhiSpacing.s))
    } else if (icon != null) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        modifier = Modifier.size(NandhiIconSize.s)
      )
      Spacer(modifier = Modifier.width(NandhiSpacing.s))
    }
    Text(
      text = text,
      style = MaterialTheme.typography.labelLarge,
      fontWeight = FontWeight.Bold,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis
    )
  }
}

@Composable
fun NandhiSecondaryButton(
  text: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  icon: ImageVector? = null,
  testTag: String = "secondary_button"
) {
  OutlinedButton(
    onClick = onClick,
    enabled = enabled,
    colors = ButtonDefaults.outlinedButtonColors(
      containerColor = MaterialTheme.colorScheme.surface,
      contentColor = PrimaryBlue,
      disabledContentColor = TextTertiary
    ),
    border = BorderStroke(1.dp, if (enabled) PrimaryBlue else CanvasCoolGrey200),
    shape = RoundedCornerShape(NandhiRadius.m),
    contentPadding = PaddingValues(horizontal = NandhiSpacing.l, vertical = NandhiSpacing.m),
    modifier = modifier
      .defaultMinSize(minHeight = NandhiTouchTarget.min)
      .testTag(testTag)
  ) {
    if (icon != null) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = if (enabled) PrimaryBlue else TextTertiary,
        modifier = Modifier.size(NandhiIconSize.s)
      )
      Spacer(modifier = Modifier.width(NandhiSpacing.s))
    }
    Text(
      text = text,
      style = MaterialTheme.typography.labelLarge,
      fontWeight = FontWeight.SemiBold,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis
    )
  }
}

@Composable
fun NandhiTextButton(
  text: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  icon: ImageVector? = null,
  color: Color = PrimaryBlue,
  testTag: String = "text_button"
) {
  TextButton(
    onClick = onClick,
    enabled = enabled,
    colors = ButtonDefaults.textButtonColors(
      contentColor = color,
      disabledContentColor = TextTertiary
    ),
    contentPadding = PaddingValues(horizontal = NandhiSpacing.m, vertical = NandhiSpacing.s),
    modifier = modifier
      .defaultMinSize(minHeight = NandhiTouchTarget.min)
      .testTag(testTag)
  ) {
    if (icon != null) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        modifier = Modifier.size(NandhiIconSize.s)
      )
      Spacer(modifier = Modifier.width(NandhiSpacing.xs))
    }
    Text(
      text = text,
      style = MaterialTheme.typography.labelMedium,
      fontWeight = FontWeight.SemiBold
    )
  }
}

@Composable
fun NandhiDestructiveButton(
  text: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  isLoading: Boolean = false,
  icon: ImageVector? = Icons.Default.Delete,
  testTag: String = "destructive_button"
) {
  Button(
    onClick = onClick,
    enabled = enabled && !isLoading,
    colors = ButtonDefaults.buttonColors(
      containerColor = ErrorRed,
      contentColor = Color.White,
      disabledContainerColor = CanvasCoolGrey200,
      disabledContentColor = TextTertiary
    ),
    shape = RoundedCornerShape(NandhiRadius.m),
    contentPadding = PaddingValues(horizontal = NandhiSpacing.l, vertical = NandhiSpacing.m),
    modifier = modifier
      .defaultMinSize(minHeight = NandhiTouchTarget.min)
      .testTag(testTag)
  ) {
    if (isLoading) {
      CircularProgressIndicator(
        color = Color.White,
        strokeWidth = 2.dp,
        modifier = Modifier.size(NandhiIconSize.s)
      )
      Spacer(modifier = Modifier.width(NandhiSpacing.s))
    } else if (icon != null) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        modifier = Modifier.size(NandhiIconSize.s)
      )
      Spacer(modifier = Modifier.width(NandhiSpacing.s))
    }
    Text(
      text = text,
      style = MaterialTheme.typography.labelLarge,
      fontWeight = FontWeight.Bold
    )
  }
}

// Text fields

@Composable
fun NandhiTextField(
  value: String,
  onValueChange: (String) -> Unit,
  label: String,
  modifier: Modifier = Modifier,
  placeholder: String = "",
  errorMessage: String? = null,
  leadingIcon: ImageVector? = null,
  trailingIcon: @Composable (() -> Unit)? = null,
  singleLine: Boolean = true,
  visualTransformation: VisualTransformation = VisualTransformation.None,
  keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
  keyboardActions: KeyboardActions = KeyboardActions.Default,
  prefix: @Composable (() -> Unit)? = null,
  enabled: Boolean = true,
  testTag: String = "nandhi_text_field"
) {
  val isError = !errorMessage.isNullOrBlank()

  Column(modifier = modifier.fillMaxWidth()) {
    OutlinedTextField(
      value = value,
      onValueChange = onValueChange,
      label = { Text(label, style = MaterialTheme.typography.bodyMedium) },
      placeholder = if (placeholder.isNotBlank()) {
        { Text(placeholder, color = TextTertiary, style = MaterialTheme.typography.bodyMedium) }
      } else null,
      leadingIcon = if (leadingIcon != null) {
        {
          Icon(
            imageVector = leadingIcon,
            contentDescription = null,
            tint = if (isError) ErrorRed else PrimaryBlue,
            modifier = Modifier.size(NandhiIconSize.m)
          )
        }
      } else null,
      trailingIcon = trailingIcon,
      prefix = prefix,
      isError = isError,
      enabled = enabled,
      singleLine = singleLine,
      visualTransformation = visualTransformation,
      keyboardOptions = keyboardOptions,
      keyboardActions = keyboardActions,
      shape = RoundedCornerShape(NandhiRadius.m),
      colors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = PrimaryBlue,
        unfocusedBorderColor = CanvasCoolGrey200,
        errorBorderColor = ErrorRed,
        focusedContainerColor = MaterialTheme.colorScheme.surface,
        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
        errorContainerColor = MaterialTheme.colorScheme.surface
      ),
      modifier = Modifier
        .fillMaxWidth()
        .testTag(testTag)
    )

    AnimatedVisibility(visible = isError) {
      Row(
        modifier = Modifier.padding(start = NandhiSpacing.s, top = NandhiSpacing.xs),
        verticalAlignment = Alignment.CenterVertically
      ) {
        Icon(
          imageVector = Icons.Default.ErrorOutline,
          contentDescription = null,
          tint = ErrorRed,
          modifier = Modifier.size(NandhiIconSize.xs)
        )
        Spacer(modifier = Modifier.width(NandhiSpacing.xs))
        Text(
          text = errorMessage ?: "",
          color = ErrorRed,
          style = MaterialTheme.typography.bodySmall,
          fontSize = 11.5.sp
        )
      }
    }
  }
}

// Search bar

@Composable
fun NandhiSearchBar(
  query: String,
  onQueryChange: (String) -> Unit,
  modifier: Modifier = Modifier,
  placeholder: String = "Search workshops, tyres, denting, services...",
  onFilterClick: (() -> Unit)? = null,
  testTag: String = "nandhi_search_bar"
) {
  Surface(
    shape = RoundedCornerShape(NandhiRadius.l),
    color = CanvasCoolGrey100,
    border = BorderStroke(1.dp, CanvasCoolGrey200),
    modifier = modifier
      .fillMaxWidth()
      .height(52.dp)
      .testTag(testTag)
  ) {
    Row(
      modifier = Modifier
        .fillMaxSize()
        .padding(horizontal = NandhiSpacing.m),
      verticalAlignment = Alignment.CenterVertically
    ) {
      Icon(
        imageVector = Icons.Default.Search,
        contentDescription = "Search",
        tint = TextSecondary,
        modifier = Modifier.size(NandhiIconSize.m)
      )
      Spacer(modifier = Modifier.width(NandhiSpacing.m))

      TextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = {
          Text(
            placeholder,
            style = MaterialTheme.typography.bodyMedium,
            color = TextTertiary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        },
        colors = TextFieldDefaults.colors(
          focusedContainerColor = Color.Transparent,
          unfocusedContainerColor = Color.Transparent,
          focusedIndicatorColor = Color.Transparent,
          unfocusedIndicatorColor = Color.Transparent
        ),
        singleLine = true,
        modifier = Modifier
          .weight(1f)
          .testTag("${testTag}_input")
      )

      if (query.isNotEmpty()) {
        IconButton(
          onClick = { onQueryChange("") },
          modifier = Modifier.size(NandhiTouchTarget.min)
        ) {
          Icon(
            imageVector = Icons.Default.Close,
            contentDescription = "Clear search",
            tint = TextSecondary,
            modifier = Modifier.size(NandhiIconSize.s)
          )
        }
      }

      if (onFilterClick != null) {
        Box(
          modifier = Modifier
            .height(28.dp)
            .width(1.dp)
            .background(CanvasCoolGrey200)
        )
        IconButton(
          onClick = onFilterClick,
          modifier = Modifier.size(NandhiTouchTarget.min)
        ) {
          Icon(
            imageVector = Icons.Default.Tune,
            contentDescription = "Filters",
            tint = PrimaryBlue,
            modifier = Modifier.size(NandhiIconSize.m)
          )
        }
      }
    }
  }
}

// Dropdown selector

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> NandhiDropdown(
  label: String,
  options: List<T>,
  selectedOption: T,
  onOptionSelected: (T) -> Unit,
  optionToString: (T) -> String = { it.toString() },
  modifier: Modifier = Modifier
) {
  var expanded by remember { mutableStateOf(false) }

  ExposedDropdownMenuBox(
    expanded = expanded,
    onExpandedChange = { expanded = it },
    modifier = modifier.fillMaxWidth()
  ) {
    OutlinedTextField(
      value = optionToString(selectedOption),
      onValueChange = {},
      readOnly = true,
      label = { Text(label, style = MaterialTheme.typography.bodyMedium) },
      trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
      shape = RoundedCornerShape(NandhiRadius.m),
      colors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = PrimaryBlue,
        unfocusedBorderColor = CanvasCoolGrey200
      ),
      modifier = Modifier
        .menuAnchor()
        .fillMaxWidth()
    )

    ExposedDropdownMenu(
      expanded = expanded,
      onDismissRequest = { expanded = false }
    ) {
      options.forEach { opt ->
        DropdownMenuItem(
          text = { Text(optionToString(opt), style = MaterialTheme.typography.bodyMedium) },
          onClick = {
            onOptionSelected(opt)
            expanded = false
          }
        )
      }
    }
  }
}

// Filter chips

@Composable
fun NandhiFilterChip(
  label: String,
  isSelected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  icon: ImageVector? = null,
  testTag: String = "filter_chip"
) {
  Surface(
    shape = RoundedCornerShape(NandhiRadius.full),
    color = if (isSelected) PrimaryBlue else MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, if (isSelected) PrimaryBlue else CanvasCoolGrey200),
    modifier = modifier
      .defaultMinSize(minHeight = 36.dp)
      .clip(RoundedCornerShape(NandhiRadius.full))
      .clickable(onClick = onClick)
      .testTag(testTag)
  ) {
    Row(
      modifier = Modifier.padding(horizontal = NandhiSpacing.m, vertical = NandhiSpacing.xs),
      verticalAlignment = Alignment.CenterVertically
    ) {
      if (icon != null) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = if (isSelected) Color.White else TextSecondary,
          modifier = Modifier.size(NandhiIconSize.xs)
        )
        Spacer(modifier = Modifier.width(NandhiSpacing.xs))
      }
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
        color = if (isSelected) Color.White else TextPrimary
      )
    }
  }
}

@Composable
fun NandhiFilterChipRow(
  modifier: Modifier = Modifier,
  content: @Composable RowScope.() -> Unit
) {
  Row(
    modifier = modifier
      .fillMaxWidth()
      .horizontalScroll(rememberScrollState()),
    horizontalArrangement = Arrangement.spacedBy(NandhiSpacing.s),
    verticalAlignment = Alignment.CenterVertically,
    content = content
  )
}

// Service card

@Composable
fun NandhiServiceCard(
  service: WorkshopService,
  isSelected: Boolean,
  onToggleSelect: () -> Unit,
  modifier: Modifier = Modifier
) {
  Card(
    shape = RoundedCornerShape(NandhiRadius.l),
    colors = CardDefaults.cardColors(
      containerColor = if (isSelected) PrimaryBlueSoft else MaterialTheme.colorScheme.surface
    ),
    border = BorderStroke(
      width = if (isSelected) 1.5.dp else 1.dp,
      color = if (isSelected) PrimaryBlue else CanvasCoolGrey200
    ),
    elevation = CardDefaults.cardElevation(defaultElevation = if (isSelected) 2.dp else 0.dp),
    modifier = modifier
      .fillMaxWidth()
      .testTag("service_card_${service.id}")
  ) {
    Column(modifier = Modifier.padding(NandhiSpacing.l)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = service.name,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = TextPrimary
          )
          Spacer(modifier = Modifier.height(NandhiSpacing.xxs))
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = Icons.Default.Schedule,
              contentDescription = null,
              tint = TextSecondary,
              modifier = Modifier.size(NandhiIconSize.xs)
            )
            Spacer(modifier = Modifier.width(NandhiSpacing.xs))
            Text(
              text = "${service.durationMinutes} mins",
              style = MaterialTheme.typography.labelSmall,
              color = TextSecondary
            )
          }
        }

        IconButton(
          onClick = onToggleSelect,
          modifier = Modifier
            .size(NandhiTouchTarget.min)
            .testTag("select_service_${service.id}")
        ) {
          Icon(
            imageVector = if (isSelected) Icons.Default.CheckCircle else Icons.Outlined.AddCircleOutline,
            contentDescription = if (isSelected) "Selected" else "Add service",
            tint = if (isSelected) PrimaryBlue else TextTertiary,
            modifier = Modifier.size(NandhiIconSize.l)
          )
        }
      }

      if (service.description.isNotBlank()) {
        Spacer(modifier = Modifier.height(NandhiSpacing.s))
        Text(
          text = service.description,
          style = MaterialTheme.typography.bodySmall,
          color = TextSecondary,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis
        )
      }

      Spacer(modifier = Modifier.height(NandhiSpacing.m))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Row(verticalAlignment = Alignment.Bottom) {
          Text(
            text = formatCurrencyINR(service.effectivePrice),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = TextPrimary
          )
          if (service.offerPrice != null && service.offerPrice < service.standardPrice) {
            Spacer(modifier = Modifier.width(NandhiSpacing.s))
            Text(
              text = formatCurrencyINR(service.standardPrice),
              style = MaterialTheme.typography.bodySmall,
              textDecoration = TextDecoration.LineThrough,
              color = TextTertiary
            )
          }
        }

        if (service.discountPercent > 0) {
          Surface(
            shape = RoundedCornerShape(NandhiRadius.s),
            color = AccentOrangeSoft
          ) {
            Text(
              text = "${service.discountPercent}% OFF",
              color = AccentOrange,
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.Bold,
              modifier = Modifier.padding(horizontal = NandhiSpacing.s, vertical = NandhiSpacing.xxs)
            )
          }
        }
      }
    }
  }
}

// Workshop card

@Composable
fun NandhiWorkshopCard(
  workshop: Workshop,
  onClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  Card(
    shape = RoundedCornerShape(NandhiRadius.l),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, CanvasCoolGrey200),
    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    modifier = modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(NandhiRadius.l))
      .clickable(onClick = onClick)
      .testTag("workshop_card_${workshop.id}")
  ) {
    Column(modifier = Modifier.padding(NandhiSpacing.l)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Row(
          modifier = Modifier.weight(1f),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Text(
            text = workshop.name,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
          if (workshop.isVerified) {
            Spacer(modifier = Modifier.width(NandhiSpacing.xs))
            NandhiVerifiedBadge(showText = false)
          }
        }
        NandhiRatingBadge(rating = workshop.rating, reviewCount = workshop.reviewCount)
      }

      Spacer(modifier = Modifier.height(NandhiSpacing.xs))
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
      ) {
        Icon(
          imageVector = Icons.Default.Place,
          contentDescription = null,
          tint = TextSecondary,
          modifier = Modifier.size(NandhiIconSize.xs)
        )
        Spacer(modifier = Modifier.width(NandhiSpacing.xxs))
        Text(
          text = "${workshop.locality} • ${String.format(Locale.US, "%.1f", workshop.distanceKm)} km away",
          style = MaterialTheme.typography.bodySmall,
          color = TextSecondary
        )
      }

      Spacer(modifier = Modifier.height(NandhiSpacing.m))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Column {
          Text(
            text = "Starts from",
            style = MaterialTheme.typography.labelSmall,
            color = TextTertiary
          )
          Text(
            text = formatCurrencyINR(workshop.startingPrice),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = PrimaryBlue
          )
        }

        if (workshop.isDoorstepAvailable) {
          Surface(
            shape = RoundedCornerShape(NandhiRadius.s),
            color = PrimaryBlueSoft
          ) {
            Row(
              modifier = Modifier.padding(horizontal = NandhiSpacing.s, vertical = NandhiSpacing.xxs),
              verticalAlignment = Alignment.CenterVertically
            ) {
              Icon(
                imageVector = Icons.Default.ElectricCar,
                contentDescription = null,
                tint = PrimaryBlue,
                modifier = Modifier.size(NandhiIconSize.xs)
              )
              Spacer(modifier = Modifier.width(NandhiSpacing.xs))
              Text(
                text = "Doorstep Available",
                style = MaterialTheme.typography.labelSmall,
                color = PrimaryBlue,
                fontWeight = FontWeight.SemiBold
              )
            }
          }
        }
      }
    }
  }
}

// Vehicle card

@Composable
fun NandhiVehicleCard(
  vehicle: Vehicle,
  isDefault: Boolean,
  modifier: Modifier = Modifier,
  onSelect: (() -> Unit)? = null,
  onEdit: (() -> Unit)? = null,
  onDelete: (() -> Unit)? = null
) {
  Card(
    shape = RoundedCornerShape(NandhiRadius.l),
    colors = CardDefaults.cardColors(
      containerColor = if (isDefault) PrimaryBlueSoft else MaterialTheme.colorScheme.surface
    ),
    border = BorderStroke(
      width = if (isDefault) 1.5.dp else 1.dp,
      color = if (isDefault) PrimaryBlue else CanvasCoolGrey200
    ),
    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    modifier = modifier
      .fillMaxWidth()
      .testTag("vehicle_card_${vehicle.id}")
  ) {
    Column(modifier = Modifier.padding(NandhiSpacing.l)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Box(
            modifier = Modifier
              .size(40.dp)
              .clip(CircleShape)
              .background(if (isDefault) PrimaryBlue else CanvasCoolGrey100),
            contentAlignment = Alignment.Center
          ) {
            Icon(
              imageVector = Icons.Default.DirectionsCar,
              contentDescription = null,
              tint = if (isDefault) Color.White else TextSecondary,
              modifier = Modifier.size(NandhiIconSize.m)
            )
          }
          Spacer(modifier = Modifier.width(NandhiSpacing.m))
          Column {
            Text(
              text = "${vehicle.make} ${vehicle.model}",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              color = TextPrimary
            )
            Text(
              text = "${vehicle.year} • ${vehicle.fuelType}",
              style = MaterialTheme.typography.bodySmall,
              color = TextSecondary
            )
          }
        }

        if (isDefault) {
          Surface(
            shape = RoundedCornerShape(NandhiRadius.s),
            color = PrimaryBlue
          ) {
            Text(
              text = "DEFAULT",
              color = Color.White,
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.Bold,
              modifier = Modifier.padding(horizontal = NandhiSpacing.s, vertical = NandhiSpacing.xxs)
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(NandhiSpacing.m))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Surface(
          shape = RoundedCornerShape(NandhiRadius.xs),
          color = CanvasWhite,
          border = BorderStroke(1.dp, TextPrimary)
        ) {
          Text(
            text = vehicle.regNumber.uppercase(),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Black,
            letterSpacing = 1.sp,
            modifier = Modifier.padding(horizontal = NandhiSpacing.s, vertical = NandhiSpacing.xxs)
          )
        }

        Row {
          if (onEdit != null) {
            IconButton(
              onClick = onEdit,
              modifier = Modifier.size(NandhiTouchTarget.min)
            ) {
              Icon(
                imageVector = Icons.Default.Edit,
                contentDescription = "Edit vehicle",
                tint = TextSecondary,
                modifier = Modifier.size(NandhiIconSize.s)
              )
            }
          }
          if (onDelete != null) {
            IconButton(
              onClick = onDelete,
              modifier = Modifier.size(NandhiTouchTarget.min)
            ) {
              Icon(
                imageVector = Icons.Default.DeleteOutline,
                contentDescription = "Delete vehicle",
                tint = ErrorRed,
                modifier = Modifier.size(NandhiIconSize.s)
              )
            }
          }
        }
      }
    }
  }
}

// Booking card

@Composable
fun NandhiBookingCard(
  bookingNumber: String,
  workshopName: String,
  vehicleModel: String,
  scheduledTime: String,
  totalAmount: Int,
  status: BookingStatus,
  onClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  Card(
    shape = RoundedCornerShape(NandhiRadius.l),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, CanvasCoolGrey200),
    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    modifier = modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(NandhiRadius.l))
      .clickable(onClick = onClick)
      .testTag("booking_card_$bookingNumber")
  ) {
    Column(modifier = Modifier.padding(NandhiSpacing.l)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text(
          text = "#$bookingNumber",
          style = MaterialTheme.typography.labelLarge,
          color = TextSecondary
        )
        NandhiStatusBadge(status = status)
      }

      Spacer(modifier = Modifier.height(NandhiSpacing.s))
      Text(
        text = workshopName,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = TextPrimary
      )
      Spacer(modifier = Modifier.height(NandhiSpacing.xxs))
      Text(
        text = "$vehicleModel • $scheduledTime",
        style = MaterialTheme.typography.bodySmall,
        color = TextSecondary
      )

      Spacer(modifier = Modifier.height(NandhiSpacing.m))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Column {
          Text(
            text = "Total Amount",
            style = MaterialTheme.typography.labelSmall,
            color = TextTertiary
          )
          Text(
            text = formatCurrencyINR(totalAmount),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = TextPrimary
          )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
          Text(
            text = "View Details",
            style = MaterialTheme.typography.labelMedium,
            color = PrimaryBlue,
            fontWeight = FontWeight.Bold
          )
          Spacer(modifier = Modifier.width(NandhiSpacing.xs))
          Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = PrimaryBlue,
            modifier = Modifier.size(NandhiIconSize.s)
          )
        }
      }
    }
  }
}

// Offer card

@Composable
fun NandhiOfferCard(
  code: String,
  title: String,
  description: String,
  discountPercent: Int,
  maxDiscount: Int,
  expiryDate: String,
  onApply: (() -> Unit)? = null,
  modifier: Modifier = Modifier
) {
  Card(
    shape = RoundedCornerShape(NandhiRadius.l),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, AccentOrange.copy(alpha = 0.35f)),
    modifier = modifier.fillMaxWidth()
  ) {
    Column(modifier = Modifier.padding(NandhiSpacing.l)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Surface(
          shape = RoundedCornerShape(NandhiRadius.s),
          color = AccentOrangeSoft
        ) {
          Text(
            text = "$discountPercent% OFF",
            color = AccentOrange,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.padding(horizontal = NandhiSpacing.m, vertical = NandhiSpacing.xs)
          )
        }

        Surface(
          shape = RoundedCornerShape(NandhiRadius.s),
          color = CanvasCoolGrey100,
          border = BorderStroke(1.dp, CanvasCoolGrey300)
        ) {
          Text(
            text = code,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Black,
            letterSpacing = 1.sp,
            color = TextPrimary,
            modifier = Modifier.padding(horizontal = NandhiSpacing.m, vertical = NandhiSpacing.xs)
          )
        }
      }

      Spacer(modifier = Modifier.height(NandhiSpacing.m))
      Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = TextPrimary
      )
      Spacer(modifier = Modifier.height(NandhiSpacing.xxs))
      Text(
        text = "$description (Up to ${formatCurrencyINR(maxDiscount)})",
        style = MaterialTheme.typography.bodySmall,
        color = TextSecondary
      )

      Spacer(modifier = Modifier.height(NandhiSpacing.m))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text(
          text = "Valid till $expiryDate",
          style = MaterialTheme.typography.labelSmall,
          color = TextTertiary
        )

        if (onApply != null) {
          NandhiTextButton(
            text = "Apply Code",
            onClick = onApply,
            color = AccentOrange
          )
        }
      }
    }
  }
}

// Price row

@Composable
fun NandhiPriceRow(
  label: String,
  amount: Int,
  modifier: Modifier = Modifier,
  isTotal: Boolean = false,
  isDiscount: Boolean = false
) {
  Row(
    modifier = modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically
  ) {
    Text(
      text = label,
      style = if (isTotal) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
      fontWeight = if (isTotal) FontWeight.Bold else FontWeight.Normal,
      color = if (isTotal) TextPrimary else TextSecondary
    )
    Text(
      text = if (isDiscount) "- ${formatCurrencyINR(amount)}" else formatCurrencyINR(amount),
      style = if (isTotal) MaterialTheme.typography.titleLarge else MaterialTheme.typography.bodyMedium,
      fontWeight = if (isTotal) FontWeight.ExtraBold else FontWeight.SemiBold,
      color = when {
        isDiscount -> SuccessGreen
        isTotal -> PrimaryBlue
        else -> TextPrimary
      }
    )
  }
}

// Status badge

@Composable
fun NandhiStatusBadge(
  status: BookingStatus,
  modifier: Modifier = Modifier
) {
  val (bgColor, textColor, label) = when (status) {
    BookingStatus.REQUESTED -> Triple(WarningAmberBg, WarningAmberDark, "Requested")
    BookingStatus.ACCEPTED -> Triple(PrimaryBlueSoft, PrimaryBlueDark, "Accepted")
    BookingStatus.VEHICLE_RECEIVED -> Triple(PrimaryBlueSoft, PrimaryBlue, "Vehicle Received")
    BookingStatus.SERVICE_STARTED -> Triple(PrimaryBlueSoft, PrimaryBlue, "Service In Progress")
    BookingStatus.SERVICE_COMPLETED -> Triple(SuccessGreenBg, SuccessGreenDark, "Service Completed")
    BookingStatus.READY_FOR_PICKUP -> Triple(SuccessGreenBg, SuccessGreenDark, "Ready for Pickup")
    BookingStatus.DELIVERED -> Triple(SuccessGreenBg, SuccessGreenDark, "Delivered")
    BookingStatus.CANCELLED -> Triple(ErrorRedBg, ErrorRedDark, "Cancelled")
  }

  Surface(
    shape = RoundedCornerShape(NandhiRadius.full),
    color = bgColor,
    modifier = modifier
  ) {
    Row(
      modifier = Modifier.padding(horizontal = NandhiSpacing.s, vertical = NandhiSpacing.xxs),
      verticalAlignment = Alignment.CenterVertically
    ) {
      Box(
        modifier = Modifier
          .size(6.dp)
          .clip(CircleShape)
          .background(textColor)
      )
      Spacer(modifier = Modifier.width(NandhiSpacing.xs))
      Text(
        text = label,
        color = textColor,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold
      )
    }
  }
}

@Composable
fun NandhiCustomBadge(
  text: String,
  backgroundColor: Color = PrimaryBlueSoft,
  contentColor: Color = PrimaryBlueDark,
  modifier: Modifier = Modifier
) {
  Surface(
    shape = RoundedCornerShape(NandhiRadius.full),
    color = backgroundColor,
    modifier = modifier
  ) {
    Text(
      text = text,
      color = contentColor,
      style = MaterialTheme.typography.labelSmall,
      fontWeight = FontWeight.Bold,
      modifier = Modifier.padding(horizontal = NandhiSpacing.s, vertical = NandhiSpacing.xxs)
    )
  }
}

// Rating indicators

@Composable
fun NandhiRatingBadge(
  rating: Double,
  reviewCount: Int? = null,
  modifier: Modifier = Modifier
) {
  Surface(
    shape = RoundedCornerShape(NandhiRadius.s),
    color = WarningAmberBg,
    modifier = modifier
  ) {
    Row(
      modifier = Modifier.padding(horizontal = NandhiSpacing.s, vertical = NandhiSpacing.xxs),
      verticalAlignment = Alignment.CenterVertically
    ) {
      Icon(
        imageVector = Icons.Default.Star,
        contentDescription = null,
        tint = RatingGold,
        modifier = Modifier.size(NandhiIconSize.xs)
      )
      Spacer(modifier = Modifier.width(NandhiSpacing.xxs))
      Text(
        text = String.format(Locale.US, "%.1f", rating),
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        color = WarningAmberDark
      )
      if (reviewCount != null) {
        Text(
          text = " ($reviewCount)",
          style = MaterialTheme.typography.labelSmall,
          color = TextSecondary
        )
      }
    }
  }
}

@Composable
fun NandhiRatingStars(
  rating: Int,
  maxRating: Int = 5,
  onRatingChange: ((Int) -> Unit)? = null,
  modifier: Modifier = Modifier,
  starSize: Dp = NandhiIconSize.m
) {
  Row(
    modifier = modifier,
    horizontalArrangement = Arrangement.spacedBy(NandhiSpacing.xs)
  ) {
    for (i in 1..maxRating) {
      val isFilled = i <= rating
      Icon(
        imageVector = if (isFilled) Icons.Default.Star else Icons.Outlined.StarOutline,
        contentDescription = "Star $i",
        tint = if (isFilled) RatingGold else CanvasCoolGrey300,
        modifier = Modifier
          .size(starSize)
          .clickable(enabled = onRatingChange != null) { onRatingChange?.invoke(i) }
      )
    }
  }
}

// Verified badge

@Composable
fun NandhiVerifiedBadge(
  modifier: Modifier = Modifier,
  showText: Boolean = true
) {
  Row(
    modifier = modifier,
    verticalAlignment = Alignment.CenterVertically
  ) {
    Icon(
      imageVector = Icons.Default.Verified,
      contentDescription = "Verified Workshop",
      tint = PrimaryBlue,
      modifier = Modifier.size(NandhiIconSize.s)
    )
    if (showText) {
      Spacer(modifier = Modifier.width(NandhiSpacing.xs))
      Text(
        text = "Verified Partner",
        style = MaterialTheme.typography.labelSmall,
        color = PrimaryBlue,
        fontWeight = FontWeight.SemiBold
      )
    }
  }
}

// Top app bar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NandhiStandardTopBar(
  title: String,
  onBackClick: () -> Unit,
  modifier: Modifier = Modifier,
  subtitle: String? = null,
  actions: @Composable RowScope.() -> Unit = {}
) {
  Surface(
    color = MaterialTheme.colorScheme.surface,
    tonalElevation = 2.dp,
    modifier = modifier.fillMaxWidth()
  ) {
    TopAppBar(
      title = {
        Column {
          Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
          if (!subtitle.isNullOrBlank()) {
            Text(
              text = subtitle,
              style = MaterialTheme.typography.bodySmall,
              color = TextSecondary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
          }
        }
      },
      navigationIcon = {
        IconButton(
          onClick = onBackClick,
          modifier = Modifier
            .size(NandhiTouchTarget.min)
            .testTag("top_bar_back_button")
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = "Go back",
            tint = TextPrimary
          )
        }
      },
      actions = actions,
      colors = TopAppBarDefaults.topAppBarColors(
        containerColor = MaterialTheme.colorScheme.surface
      )
    )
  }
}

// Tabs

@Composable
fun NandhiTabRow(
  selectedTabIndex: Int,
  tabs: List<String>,
  onTabSelected: (Int) -> Unit,
  modifier: Modifier = Modifier
) {
  Surface(
    shape = RoundedCornerShape(NandhiRadius.l),
    color = CanvasCoolGrey100,
    modifier = modifier.fillMaxWidth()
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(NandhiSpacing.xxs)
    ) {
      tabs.forEachIndexed { index, tabTitle ->
        val isSelected = selectedTabIndex == index
        Box(
          modifier = Modifier
            .weight(1f)
            .defaultMinSize(minHeight = 36.dp)
            .clip(RoundedCornerShape(NandhiRadius.m))
            .background(if (isSelected) MaterialTheme.colorScheme.surface else Color.Transparent)
            .clickable { onTabSelected(index) }
            .padding(vertical = NandhiSpacing.s),
          contentAlignment = Alignment.Center
        ) {
          Text(
            text = tabTitle,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
            color = if (isSelected) TextPrimary else TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
      }
    }
  }
}

// Dialogs and confirmations

@Composable
fun NandhiConfirmDialog(
  title: String,
  message: String,
  confirmButtonText: String = "Confirm",
  dismissButtonText: String = "Cancel",
  isDestructive: Boolean = false,
  onConfirm: () -> Unit,
  onDismiss: () -> Unit
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Text(
        text = title,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold
      )
    },
    text = {
      Text(
        text = message,
        style = MaterialTheme.typography.bodyMedium,
        color = TextSecondary
      )
    },
    confirmButton = {
      if (isDestructive) {
        NandhiDestructiveButton(
          text = confirmButtonText,
          onClick = onConfirm
        )
      } else {
        NandhiPrimaryButton(
          text = confirmButtonText,
          onClick = onConfirm
        )
      }
    },
    dismissButton = {
      NandhiTextButton(
        text = dismissButtonText,
        onClick = onDismiss
      )
    },
    shape = RoundedCornerShape(NandhiRadius.xl)
  )
}

// Skeleton loader

@Composable
fun NandhiSkeletonLine(
  modifier: Modifier = Modifier,
  height: Dp = 16.dp,
  widthFraction: Float = 1f
) {
  Box(
    modifier = modifier
      .fillMaxWidth(widthFraction)
      .height(height)
      .clip(RoundedCornerShape(NandhiRadius.s))
      .background(CanvasCoolGrey200)
  )
}

@Composable
fun NandhiSkeletonCard(
  modifier: Modifier = Modifier
) {
  Card(
    shape = RoundedCornerShape(NandhiRadius.l),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, CanvasCoolGrey200),
    modifier = modifier.fillMaxWidth()
  ) {
    Column(modifier = Modifier.padding(NandhiSpacing.l)) {
      NandhiSkeletonLine(height = 20.dp, widthFraction = 0.6f)
      Spacer(modifier = Modifier.height(NandhiSpacing.s))
      NandhiSkeletonLine(height = 14.dp, widthFraction = 0.85f)
      Spacer(modifier = Modifier.height(NandhiSpacing.s))
      NandhiSkeletonLine(height = 14.dp, widthFraction = 0.4f)
    }
  }
}

// Empty state

@Composable
fun NandhiEmptyState(
  title: String,
  description: String,
  icon: ImageVector = Icons.Default.Inbox,
  actionButtonText: String? = null,
  onActionClick: (() -> Unit)? = null,
  modifier: Modifier = Modifier
) {
  Card(
    shape = RoundedCornerShape(NandhiRadius.xl),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, CanvasCoolGrey200),
    modifier = modifier.fillMaxWidth()
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(NandhiSpacing.xxl),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center
    ) {
      Box(
        modifier = Modifier
          .size(64.dp)
          .clip(CircleShape)
          .background(PrimaryBlueSoft),
        contentAlignment = Alignment.Center
      ) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = PrimaryBlue,
          modifier = Modifier.size(NandhiIconSize.xl)
        )
      }
      Spacer(modifier = Modifier.height(NandhiSpacing.l))
      Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
        color = TextPrimary
      )
      Spacer(modifier = Modifier.height(NandhiSpacing.xs))
      Text(
        text = description,
        style = MaterialTheme.typography.bodySmall,
        textAlign = TextAlign.Center,
        color = TextSecondary
      )
      if (actionButtonText != null && onActionClick != null) {
        Spacer(modifier = Modifier.height(NandhiSpacing.l))
        NandhiPrimaryButton(
          text = actionButtonText,
          onClick = onActionClick
        )
      }
    }
  }
}

// Error state

@Composable
fun NandhiErrorState(
  message: String,
  onRetry: () -> Unit,
  modifier: Modifier = Modifier
) {
  Card(
    shape = RoundedCornerShape(NandhiRadius.xl),
    colors = CardDefaults.cardColors(containerColor = ErrorRedBg),
    border = BorderStroke(1.dp, ErrorRed.copy(alpha = 0.3f)),
    modifier = modifier.fillMaxWidth()
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(NandhiSpacing.xl),
      horizontalAlignment = Alignment.CenterHorizontally
    ) {
      Icon(
        imageVector = Icons.Default.WarningAmber,
        contentDescription = null,
        tint = ErrorRed,
        modifier = Modifier.size(NandhiIconSize.xl)
      )
      Spacer(modifier = Modifier.height(NandhiSpacing.m))
      Text(
        text = message,
        style = MaterialTheme.typography.bodyMedium,
        textAlign = TextAlign.Center,
        color = ErrorRedDark
      )
      Spacer(modifier = Modifier.height(NandhiSpacing.l))
      NandhiSecondaryButton(
        text = "Try Again",
        onClick = onRetry
      )
    }
  }
}

// Success banner

@Composable
fun NandhiSuccessBanner(
  title: String,
  message: String,
  modifier: Modifier = Modifier
) {
  Surface(
    shape = RoundedCornerShape(NandhiRadius.l),
    color = SuccessGreenBg,
    border = BorderStroke(1.dp, SuccessGreen.copy(alpha = 0.3f)),
    modifier = modifier.fillMaxWidth()
  ) {
    Row(
      modifier = Modifier.padding(NandhiSpacing.l),
      verticalAlignment = Alignment.CenterVertically
    ) {
      Box(
        modifier = Modifier
          .size(36.dp)
          .clip(CircleShape)
          .background(SuccessGreen),
        contentAlignment = Alignment.Center
      ) {
        Icon(
          imageVector = Icons.Default.Check,
          contentDescription = null,
          tint = Color.White,
          modifier = Modifier.size(NandhiIconSize.s)
        )
      }
      Spacer(modifier = Modifier.width(NandhiSpacing.m))
      Column {
        Text(
          text = title,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
          color = SuccessGreenDark
        )
        Text(
          text = message,
          style = MaterialTheme.typography.bodySmall,
          color = TextSecondary
        )
      }
    }
  }
}

// Image placeholder

@Composable
fun NandhiImagePlaceholder(
  categoryName: String,
  icon: ImageVector,
  modifier: Modifier = Modifier,
  aspectRatio: Float = 16f / 9f
) {
  Surface(
    shape = RoundedCornerShape(NandhiRadius.l),
    color = PrimaryBlueSoft,
    border = BorderStroke(1.dp, CanvasCoolGrey200),
    modifier = modifier
      .fillMaxWidth()
      .aspectRatio(aspectRatio)
  ) {
    Column(
      modifier = Modifier.fillMaxSize(),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center
    ) {
      Box(
        modifier = Modifier
          .size(48.dp)
          .clip(CircleShape)
          .background(Color.White),
        contentAlignment = Alignment.Center
      ) {
        Icon(
          imageVector = icon,
          contentDescription = categoryName,
          tint = PrimaryBlue,
          modifier = Modifier.size(NandhiIconSize.m)
        )
      }
      Spacer(modifier = Modifier.height(NandhiSpacing.s))
      Text(
        text = categoryName,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        color = SecondaryNavy
      )
      Text(
        text = "Licensed Photo Slot",
        style = MaterialTheme.typography.labelSmall,
        color = TextTertiary,
        fontSize = 9.sp
      )
    }
  }
}
