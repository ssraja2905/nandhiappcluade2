package com.example.ui.screens.customer

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Workshop
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.ui.viewmodel.NandhiViewModel
import com.example.util.GoogleDirectionsHelper
import com.example.util.LocationUtils

@Composable
fun WorkshopExploreScreen(
  viewModel: NandhiViewModel,
  modifier: Modifier = Modifier
) {
  val context = LocalContext.current
  BackHandler {
    viewModel.navigateBack()
  }

  val workshops by viewModel.customerVisibleWorkshops.collectAsState()
  val currentLocation by viewModel.currentLocation.collectAsState()
  val userLatitude by viewModel.userLatitude.collectAsState()
  val userLongitude by viewModel.userLongitude.collectAsState()
  val isUsingGpsLocation by viewModel.isUsingGpsLocation.collectAsState()
  val categories by viewModel.categories.collectAsState()
  val selectedCategoryId by viewModel.selectedCategoryId.collectAsState()
  val searchQuery by viewModel.searchQuery.collectAsState()
  val sortBy by viewModel.sortBy.collectAsState()
  val openNowOnly by viewModel.openNowOnly.collectAsState()
  val isMapView by viewModel.isMapView.collectAsState()

  var previewWorkshopOnMap by remember { mutableStateOf<Workshop?>(null) }

  Scaffold(
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    topBar = {
      Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(modifier = Modifier.statusBarsPadding()) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 8.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            IconButton(onClick = { viewModel.navigateBack() }) {
              Icon(Icons.Default.ArrowBack, contentDescription = "Back")
            }
            Text(
              "Find Automotive Care",
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontSize = 18.sp),
              modifier = Modifier.weight(1f)
            )
            // List / Map view toggle
            IconButton(
              onClick = { viewModel.toggleMapView() },
              modifier = Modifier.testTag("toggle_map_view_button")
            ) {
              Icon(
                imageVector = if (isMapView) Icons.Default.List else Icons.Default.Map,
                contentDescription = "Toggle View",
                tint = NandhiRed
              )
            }
          }

          // Single-row compact Search field
          Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
            NandhiSingleRowSearchBar(
              query = searchQuery,
              onQueryChange = { viewModel.setSearchQuery(it) },
              placeholderText = "Filter by workshop, tyre brand, alignment...",
              modifier = Modifier.testTag("explore_search_field")
            )
          }

          // Address & Location Hub Autocomplete Chips
          val addressSuggestions = remember(searchQuery) {
            if (searchQuery.isNotBlank() && searchQuery.length >= 2) {
              LocationUtils.searchAddressSuggestions(searchQuery)
            } else {
              emptyList()
            }
          }
          if (addressSuggestions.isNotEmpty()) {
            LazyRow(
              contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
              horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
              items(addressSuggestions) { suggestion ->
                SuggestionChip(
                  onClick = {
                    val hubName = suggestion.split(",").firstOrNull()?.trim() ?: suggestion
                    viewModel.setSearchQuery(hubName)
                  },
                  label = { Text(suggestion, fontSize = 11.sp, maxLines = 1) },
                  icon = {
                    Icon(
                      imageVector = Icons.Default.Place,
                      contentDescription = null,
                      tint = NandhiRed,
                      modifier = Modifier.size(14.dp)
                    )
                  }
                )
              }
            }
          }

          // Category Chips horizontal list
          LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            item {
              FilterChip(
                selected = selectedCategoryId == null,
                onClick = { viewModel.selectCategory(null) },
                label = { Text("All Services") }
              )
            }
            items(categories) { cat ->
              FilterChip(
                selected = selectedCategoryId == cat.id,
                onClick = { viewModel.selectCategory(cat.id) },
                leadingIcon = {
                  CategoryIcon(iconName = cat.iconName, modifier = Modifier.size(16.dp))
                },
                label = { Text(cat.name, fontSize = 12.sp) },
                modifier = Modifier.testTag("filter_chip_${cat.id}")
              )
            }
          }

          // Quick Filter Pills (Sort & Open Now)
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .horizontalScroll(rememberScrollState())
              .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            FilterChip(
              selected = sortBy == "DISTANCE",
              onClick = { viewModel.setSortBy("DISTANCE") },
              label = { Text("Nearest", fontSize = 11.5.sp, maxLines = 1, softWrap = false) }
            )
            FilterChip(
              selected = sortBy == "RATING",
              onClick = { viewModel.setSortBy("RATING") },
              label = { Text("Top Rated", fontSize = 11.5.sp, maxLines = 1, softWrap = false) }
            )
            FilterChip(
              selected = sortBy == "PRICE_LOW",
              onClick = { viewModel.setSortBy("PRICE_LOW") },
              label = { Text("Price: Low", fontSize = 11.5.sp, maxLines = 1, softWrap = false) }
            )
            FilterChip(
              selected = openNowOnly,
              onClick = { viewModel.toggleOpenNow() },
              label = { Text("Open Now", fontSize = 11.5.sp, maxLines = 1, softWrap = false) }
            )
          }

          HorizontalDivider(modifier = Modifier.padding(top = 4.dp))
        }
      }
    }
  ) { innerPadding ->
    Box(
      modifier = modifier
        .fillMaxSize()
        .padding(innerPadding)
    ) {
      if (isMapView) {
        NearbyServiceMapSection(
          workshops = workshops,
          currentLocation = currentLocation,
          userLatitude = userLatitude,
          userLongitude = userLongitude,
          isUsingGpsLocation = isUsingGpsLocation,
          selectedWorkshop = previewWorkshopOnMap,
          onSelectWorkshop = { previewWorkshopOnMap = it },
          onOpenWorkshop = { viewModel.openWorkshop(it) },
          onBookWorkshop = { viewModel.startBookingFlow(it) },
          onUserCoordinatesUpdated = { lat, lon -> viewModel.updateUserCoordinates(lat, lon) },
          modifier = Modifier.fillMaxSize()
        )
      } else {
        // LIST VIEW
        if (workshops.isEmpty()) {
          Box(
            modifier = Modifier
              .fillMaxSize()
              .padding(32.dp),
            contentAlignment = Alignment.Center
          ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
              Icon(Icons.Default.SearchOff, contentDescription = null, tint = AutomotiveGray, modifier = Modifier.size(56.dp))
              Spacer(modifier = Modifier.height(12.dp))
              Text("No partner workshops found in this locality", fontWeight = FontWeight.Bold, fontSize = 16.sp)
              Text("Try relaxing filters or search another area near $currentLocation.", style = MaterialTheme.typography.bodySmall, color = AutomotiveGray)
            }
          }
        } else {
          LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
          ) {
            items(workshops) { ws ->
              WorkshopListItem(
                workshop = ws,
                userLatitude = userLatitude,
                userLongitude = userLongitude,
                onClick = { viewModel.openWorkshop(ws) },
                onBookNow = { viewModel.startBookingFlow(ws) }
              )
            }
          }
        }
      }
    }
  }
}

@Composable
fun WorkshopListItem(
  workshop: Workshop,
  userLatitude: Double? = null,
  userLongitude: Double? = null,
  onClick: () -> Unit,
  onBookNow: () -> Unit
) {
  val context = LocalContext.current
  val minPrice = workshop.services.minOfOrNull { it.effectivePrice } ?: 499
  val maxPrice = workshop.services.maxOfOrNull { it.effectivePrice } ?: 2999
  val priceRangeStr = "₹$minPrice - ₹$maxPrice"
  val categoryTag = if (workshop.services.any { it.name.contains("3D", ignoreCase = true) }) "Wheel & Alignment"
    else if (workshop.services.any { it.name.contains("Oil", ignoreCase = true) }) "Full Service & Spares"
    else "Multi-brand Garage"

  com.example.ui.components.ServiceProviderCard(
    title = workshop.name,
    categoryTag = categoryTag,
    priceRange = priceRangeStr,
    rating = workshop.rating,
    reviewCount = workshop.reviewCount,
    locality = "${workshop.address}, ${workshop.locality}",
    distanceKm = workshop.distanceKm,
    isVerified = workshop.isVerified,
    isOpenNow = workshop.isOpen,
    activeOfferText = workshop.activeOfferText,
    servicesPreview = workshop.services.take(3).map { "${it.name} • ₹${it.effectivePrice}" },
    logoBase64 = workshop.logoBase64,
    isDoorstepAvailable = workshop.isDoorstepAvailable,
    primaryActionLabel = "Book Slot",
    secondaryActionLabel = "Maps",
    onPrimaryAction = onBookNow,
    onSecondaryAction = {
      GoogleDirectionsHelper.openGoogleMapsDirections(context, userLatitude, userLongitude, workshop)
    },
    onClick = onClick,
    testTag = "explore_workshop_item_${workshop.id}"
  )
}
