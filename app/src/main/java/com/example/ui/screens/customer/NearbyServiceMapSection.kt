package com.example.ui.screens.customer

import android.Manifest
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.Workshop
import com.example.ui.components.DoorstepStatusBadge
import com.example.ui.components.RatingStarRow
import com.example.ui.components.WorkshopLogoBadge
import com.example.ui.theme.*
import com.example.util.GoogleDirectionsHelper
import com.example.util.LocationUtils
import com.example.util.UpiAppUtils
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.BitmapDescriptor
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.JointType
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.LatLngBounds
import com.google.android.gms.maps.model.RoundCap
import com.google.maps.android.compose.Circle
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.MarkerInfoWindow
import com.google.maps.android.compose.MarkerState
import com.google.maps.android.compose.Polyline
import com.google.maps.android.compose.rememberCameraPositionState
import kotlinx.coroutines.launch

@Composable
fun NearbyServiceMapSection(
  workshops: List<Workshop>,
  currentLocation: String,
  userLatitude: Double?,
  userLongitude: Double?,
  isUsingGpsLocation: Boolean,
  selectedWorkshop: Workshop?,
  onSelectWorkshop: (Workshop?) -> Unit,
  onOpenWorkshop: (Workshop) -> Unit,
  onBookWorkshop: (Workshop) -> Unit,
  onUserCoordinatesUpdated: (Double, Double) -> Unit,
  modifier: Modifier = Modifier
) {
  val context = LocalContext.current
  val coroutineScope = rememberCoroutineScope()

  var hasLocationPermission by remember {
    mutableStateOf(LocationUtils.hasLocationPermission(context))
  }
  var isLocatingGps by remember { mutableStateOf(false) }
  var permissionDeniedBanner by remember { mutableStateOf(false) }
  var showKeyHintBanner by remember { mutableStateOf(!UpiAppUtils.hasValidMapsApiKey()) }
  var hasRequestedInitialPermission by remember { mutableStateOf(false) }

  fun refreshCurrentGps(centerCameraAfter: (() -> Unit)? = null) {
    isLocatingGps = true
    LocationUtils.fetchCurrentDeviceLocation(
      context = context,
      onUnavailable = {
        isLocatingGps = false
      },
      onResult = { lat, lon ->
        isLocatingGps = false
        permissionDeniedBanner = false
        onUserCoordinatesUpdated(lat, lon)
        centerCameraAfter?.invoke()
      }
    )
  }

  var showLocationRationale by remember { mutableStateOf(false) }

  val locationPermissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestMultiplePermissions()
  ) { permissions ->
    val granted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
      permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
    hasLocationPermission = granted
    if (granted) {
      permissionDeniedBanner = false
      refreshCurrentGps()
    } else {
      permissionDeniedBanner = true
    }
  }

  // On entering Map View: use GPS if already permitted, otherwise request foreground location once
  LaunchedEffect(Unit) {
    hasLocationPermission = LocationUtils.hasLocationPermission(context)
    if (hasLocationPermission) {
      refreshCurrentGps()
    } else if (!hasRequestedInitialPermission) {
      hasRequestedInitialPermission = true
      // Explain why location is needed before the system permission prompt appears.
      showLocationRationale = true
    }
  }

  if (showLocationRationale) {
    AlertDialog(
      onDismissRequest = {
        showLocationRationale = false
        permissionDeniedBanner = true
      },
      title = { Text("Use your location?") },
      text = {
        Text(
          "NandhiApp uses your location only while the app is open, to show nearby workshops and the distance to them. " +
            "You can also pick your city manually and keep using the app without sharing your location."
        )
      },
      confirmButton = {
        TextButton(onClick = {
          showLocationRationale = false
          locationPermissionLauncher.launch(
            arrayOf(
              Manifest.permission.ACCESS_COARSE_LOCATION,
              Manifest.permission.ACCESS_FINE_LOCATION
            )
          )
        }) { Text("Continue") }
      },
      dismissButton = {
        TextButton(onClick = {
          showLocationRationale = false
          permissionDeniedBanner = true
        }) { Text("Not now") }
      }
    )
  }

  val fallbackCity = remember(currentLocation) {
    LocationUtils.findTamilNaduCity(currentLocation) ?: LocationUtils.tamilNaduCities[1]
  }
  val userLatLng = remember(userLatitude, userLongitude, fallbackCity) {
    if (userLatitude != null && userLongitude != null && userLatitude != 0.0 && userLongitude != 0.0) {
      LatLng(userLatitude, userLongitude)
    } else {
      LatLng(fallbackCity.latitude, fallbackCity.longitude)
    }
  }

  // Always compute exact real-time distance from the user's current coordinates and sort nearest first
  val nearbyWorkshopsWithDistance = remember(workshops, userLatLng) {
    workshops.map { ws ->
      val wsCity = LocationUtils.findTamilNaduCity(ws.city)
      val wsLat = if (ws.latitude != 0.0) ws.latitude else (wsCity?.latitude ?: userLatLng.latitude)
      val wsLon = if (ws.longitude != 0.0) ws.longitude else (wsCity?.longitude ?: userLatLng.longitude)
      val liveDistKm = LocationUtils.calculateDistanceKm(
        userLatLng.latitude,
        userLatLng.longitude,
        wsLat,
        wsLon
      )
      ws.copy(latitude = wsLat, longitude = wsLon, distanceKm = liveDistKm)
    }.sortedBy { it.distanceKm }
  }

  val playServicesAvailable = remember(context) {
    UpiAppUtils.isPlayServicesAvailable(context)
  }

  var activeDrivingRoute by remember {
    mutableStateOf<GoogleDirectionsHelper.DrivingRouteResult?>(null)
  }
  LaunchedEffect(selectedWorkshop?.id, userLatLng.latitude, userLatLng.longitude) {
    val sel = selectedWorkshop
    if (sel == null) {
      activeDrivingRoute = null
      return@LaunchedEffect
    }
    val matched = nearbyWorkshopsWithDistance.find { it.id == sel.id } ?: sel
    activeDrivingRoute = GoogleDirectionsHelper.fetchDrivingRoute(
      originLat = userLatLng.latitude,
      originLon = userLatLng.longitude,
      destLat = matched.latitude,
      destLon = matched.longitude
    )
  }

  Box(
    modifier = modifier
      .fillMaxSize()
      .testTag("nearby_service_map_container")
  ) {
    if (playServicesAvailable) {
      val cameraPositionState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(userLatLng, 12.5f)
      }

      // Smoothly move camera when live GPS arrives and no specific workshop is already selected
      LaunchedEffect(userLatitude, userLongitude) {
        if (userLatitude != null && userLongitude != null && selectedWorkshop == null) {
          cameraPositionState.animate(
            CameraUpdateFactory.newLatLngZoom(LatLng(userLatitude, userLongitude), 12.8f)
          )
        }
      }

      // Smoothly focus camera when a workshop is selected
      LaunchedEffect(selectedWorkshop?.id) {
        val sel = selectedWorkshop ?: return@LaunchedEffect
        val matched = nearbyWorkshopsWithDistance.find { it.id == sel.id } ?: sel
        if (matched.latitude != 0.0 && matched.longitude != 0.0) {
          cameraPositionState.animate(
            CameraUpdateFactory.newLatLngZoom(LatLng(matched.latitude, matched.longitude), 14.2f)
          )
        }
      }

      val pinPrimaryColor = MaterialTheme.colorScheme.primary.toArgb()
      val pinSelectedColor = SecondaryNavy.toArgb()
      val pinAccentColor = NandhiRed.toArgb()
      val pinOpenColor = SuccessGreen.toArgb()
      val pinClosedColor = ErrorRed.toArgb()

      GoogleMap(
        modifier = Modifier
          .fillMaxSize()
          .testTag("explore_google_map"),
        cameraPositionState = cameraPositionState,
        properties = MapProperties(
          isMyLocationEnabled = hasLocationPermission
        ),
        uiSettings = MapUiSettings(
          zoomControlsEnabled = false,
          compassEnabled = true,
          myLocationButtonEnabled = false,
          mapToolbarEnabled = false
        ),
        onMapClick = {
          if (selectedWorkshop != null) {
            onSelectWorkshop(null)
          }
        }
      ) {
        // Subtle distance radius around the user's current position
        Circle(
          center = userLatLng,
          radius = 1200.0,
          fillColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
          strokeColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
          strokeWidth = 2f
        )

        // When runtime location permission is not granted yet, show a reference marker for selected city center
        if (!hasLocationPermission) {
          val refState = remember(userLatLng) { MarkerState(position = userLatLng) }
          LaunchedEffect(userLatLng) {
            refState.position = userLatLng
          }
          Marker(
            state = refState,
            title = "Selected Area: ${currentLocation.substringBefore(",")}",
            snippet = "Grant GPS permission to show your exact location",
            icon = safeDefaultMarker(BitmapDescriptorFactory.HUE_AZURE)
          )
        }

        // Clickable Pins for each nearby service center
        nearbyWorkshopsWithDistance.forEach { ws ->
          val pos = LatLng(ws.latitude, ws.longitude)
          val isSelected = selectedWorkshop?.id == ws.id
          val markerState = remember(ws.id) { MarkerState(position = pos) }
          LaunchedEffect(pos) {
            markerState.position = pos
          }
          LaunchedEffect(isSelected) {
            if (isSelected) {
              try {
                markerState.showInfoWindow()
              } catch (_: Throwable) {
              }
            }
          }

          val distLabel = LocationUtils.formatDistance(ws.distanceKm)
          val shortDist = LocationUtils.formatShortDistance(ws.distanceKm)
          val pinIcon = remember(ws.id, ws.name, shortDist, isSelected, ws.isOpen) {
            createServiceCenterPinDescriptor(
              context = context,
              shopName = ws.name,
              distanceBadge = shortDist,
              isSelected = isSelected,
              isOpen = ws.isOpen,
              selectedBg = pinSelectedColor,
              unselectedAccent = pinAccentColor,
              primaryColor = pinPrimaryColor,
              openColor = pinOpenColor,
              closedColor = pinClosedColor
            )
          }

          MarkerInfoWindow(
            state = markerState,
            title = ws.name,
            snippet = "$distLabel • ★ ${ws.rating}",
            icon = pinIcon ?: safeDefaultMarker(
              if (isSelected) BitmapDescriptorFactory.HUE_AZURE else BitmapDescriptorFactory.HUE_RED
            ),
            anchor = Offset(0.5f, 1.0f),
            onClick = {
              onSelectWorkshop(ws)
              // Returning false keeps the default Google Maps behavior of opening the InfoWindow
              false
            },
            onInfoWindowClick = {
              onOpenWorkshop(ws)
            }
          ) {
            WorkshopPinInfoWindow(
              workshop = ws,
              distanceLabel = distLabel
            )
          }
        }

        // Live driving route polyline from customer GPS/reference location to selected workshop
        val route = activeDrivingRoute
        if (route != null && route.points.size >= 2) {
          Polyline(
            points = route.points,
            color = Color(0xFF1D4ED8),
            width = 12f,
            jointType = JointType.ROUND,
            startCap = RoundCap(),
            endCap = RoundCap()
          )
        }
      }

      // Top overlay: live location badge + Fit All + permission/key hints
      Column(
        modifier = Modifier
          .align(Alignment.TopStart)
          .fillMaxWidth()
          .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
            tonalElevation = 4.dp,
            shadowElevation = 4.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
              .weight(1f, fill = false)
              .heightIn(min = 40.dp)
              .clickable {
                if (hasLocationPermission) {
                  refreshCurrentGps {
                    coroutineScope.launch {
                      cameraPositionState.animate(
                        CameraUpdateFactory.newLatLngZoom(userLatLng, 13f)
                      )
                    }
                  }
                } else {
                  locationPermissionLauncher.launch(
                    arrayOf(
                      Manifest.permission.ACCESS_COARSE_LOCATION,
                      Manifest.permission.ACCESS_FINE_LOCATION
                    )
                  )
                }
              }
              .testTag("map_location_status_pill")
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              Box(
                modifier = Modifier
                  .size(10.dp)
                  .clip(CircleShape)
                  .background(
                    if (isUsingGpsLocation && hasLocationPermission) SuccessGreen
                    else MaterialTheme.colorScheme.primary
                  )
              )
              Text(
                text = when {
                  isLocatingGps -> "Locating GPS..."
                  isUsingGpsLocation && hasLocationPermission ->
                    "GPS • ${nearbyWorkshopsWithDistance.size} centers nearby"
                  else ->
                    "${currentLocation.substringBefore(",")} • ${nearbyWorkshopsWithDistance.size} centers"
                },
                style = MaterialTheme.typography.labelMedium.copy(
                  fontWeight = FontWeight.SemiBold,
                  color = MaterialTheme.colorScheme.onSurface
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
            }
          }

          Spacer(modifier = Modifier.width(8.dp))

          // Fit all service centers + user location in view
          if (nearbyWorkshopsWithDistance.isNotEmpty()) {
            FilledTonalButton(
              onClick = {
                coroutineScope.launch {
                  try {
                    val builder = LatLngBounds.Builder()
                    builder.include(userLatLng)
                    nearbyWorkshopsWithDistance.forEach { ws ->
                      builder.include(LatLng(ws.latitude, ws.longitude))
                    }
                    cameraPositionState.animate(
                      CameraUpdateFactory.newLatLngBounds(builder.build(), 120)
                    )
                  } catch (_: Throwable) {
                    cameraPositionState.animate(
                      CameraUpdateFactory.newLatLngZoom(userLatLng, 11.5f)
                    )
                  }
                }
              },
              shape = RoundedCornerShape(24.dp),
              contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
              modifier = Modifier
                .defaultMinSize(minHeight = 48.dp)
                .testTag("map_fit_all_button")
            ) {
              Icon(
                imageVector = Icons.Default.ZoomOutMap,
                contentDescription = stringResource(R.string.fit_all_service_centers),
                modifier = Modifier.size(16.dp)
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                text = "Fit All",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                maxLines = 1,
                softWrap = false
              )
            }
          }
        }

        if (permissionDeniedBanner && !hasLocationPermission) {
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.secondaryContainer,
            tonalElevation = 3.dp,
            shadowElevation = 3.dp,
            modifier = Modifier
              .fillMaxWidth()
              .testTag("map_gps_permission_banner")
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween
            ) {
              Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
              ) {
                Icon(
                  imageVector = Icons.Default.LocationSearching,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(18.dp)
                )
                Text(
                  text = stringResource(R.string.enable_gps_prompt),
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSecondaryContainer
                )
              }
              TextButton(
                onClick = {
                  locationPermissionLauncher.launch(
                    arrayOf(
                      Manifest.permission.ACCESS_COARSE_LOCATION,
                      Manifest.permission.ACCESS_FINE_LOCATION
                    )
                  )
                },
                modifier = Modifier
                  .defaultMinSize(minHeight = 48.dp)
                  .testTag("map_grant_gps_button")
              ) {
                Text(
                  text = stringResource(R.string.use_my_gps),
                  fontWeight = FontWeight.Bold
                )
              }
            }
          }
        }

        if (showKeyHintBanner) {
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
          ) {
            Row(
              modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween
            ) {
              Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
              ) {
                Icon(
                  imageVector = Icons.Default.Info,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(16.dp)
                )
                Text(
                  text = stringResource(R.string.maps_key_hint),
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant
                )
              }
              IconButton(
                onClick = { showKeyHintBanner = false },
                modifier = Modifier.size(48.dp)
              ) {
                Icon(
                  imageVector = Icons.Default.Close,
                  contentDescription = "Dismiss hint",
                  modifier = Modifier.size(16.dp)
                )
              }
            }
          }
        }
      }

      // Floating Right Controls: Center on My Current Location + Zoom In/Out (48dp accessible touch targets)
      Column(
        modifier = Modifier
          .align(Alignment.CenterEnd)
          .padding(end = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
      ) {
        FloatingActionButton(
          onClick = {
            if (hasLocationPermission) {
              refreshCurrentGps {
                coroutineScope.launch {
                  cameraPositionState.animate(
                    CameraUpdateFactory.newLatLngZoom(userLatLng, 13.8f)
                  )
                }
              }
              coroutineScope.launch {
                cameraPositionState.animate(
                  CameraUpdateFactory.newLatLngZoom(userLatLng, 13.8f)
                )
              }
            } else {
              locationPermissionLauncher.launch(
                arrayOf(
                  Manifest.permission.ACCESS_COARSE_LOCATION,
                  Manifest.permission.ACCESS_FINE_LOCATION
                )
              )
            }
          },
          containerColor = MaterialTheme.colorScheme.surface,
          contentColor = if (isUsingGpsLocation && hasLocationPermission) MaterialTheme.colorScheme.primary else NandhiRed,
          shape = CircleShape,
          modifier = Modifier
            .size(48.dp)
            .testTag("map_my_location_button")
        ) {
          if (isLocatingGps) {
            CircularProgressIndicator(
              modifier = Modifier.size(20.dp),
              strokeWidth = 2.dp
            )
          } else {
            Icon(
              imageVector = if (hasLocationPermission) Icons.Default.MyLocation else Icons.Default.LocationSearching,
              contentDescription = stringResource(R.string.center_on_my_location)
            )
          }
        }

        Surface(
          shape = RoundedCornerShape(24.dp),
          color = MaterialTheme.colorScheme.surface,
          tonalElevation = 4.dp,
          shadowElevation = 4.dp
        ) {
          Column {
            IconButton(
              onClick = {
                coroutineScope.launch {
                  cameraPositionState.animate(CameraUpdateFactory.zoomIn())
                }
              },
              modifier = Modifier
                .size(48.dp)
                .testTag("map_zoom_in_button")
            ) {
              Icon(Icons.Default.Add, contentDescription = "Zoom in")
            }
            HorizontalDivider(modifier = Modifier.width(32.dp).align(Alignment.CenterHorizontally))
            IconButton(
              onClick = {
                coroutineScope.launch {
                  cameraPositionState.animate(CameraUpdateFactory.zoomOut())
                }
              },
              modifier = Modifier
                .size(48.dp)
                .testTag("map_zoom_out_button")
            ) {
              Icon(Icons.Default.Remove, contentDescription = "Zoom out")
            }
          }
        }
      }
    } else {
      // Graceful non-GMS fallback when Google Play Services is unavailable
      Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        modifier = Modifier.fillMaxSize()
      ) {
        Column(
          modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.Center
        ) {
          Icon(
            imageVector = Icons.Default.Map,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(48.dp)
          )
          Spacer(modifier = Modifier.height(10.dp))
          Text(
            text = "Google Play Services required for interactive map",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
          )
          Spacer(modifier = Modifier.height(4.dp))
          Text(
            text = "Use the nearby service center cards below to view distance, get directions, or book a slot.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }
      }
    }

    // Bottom Overlay: Nearby Service Center Quick Strip + Selected Pin Detail Card
    Column(
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .fillMaxWidth(),
      verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      if (nearbyWorkshopsWithDistance.isNotEmpty()) {
        LazyRow(
          contentPadding = PaddingValues(horizontal = 12.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = if (selectedWorkshop == null) 14.dp else 0.dp)
            .testTag("map_nearby_chips_row")
        ) {
          items(nearbyWorkshopsWithDistance, key = { it.id }) { ws ->
            val isSelected = selectedWorkshop?.id == ws.id
            Surface(
              shape = RoundedCornerShape(14.dp),
              color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
              contentColor = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
              border = BorderStroke(
                width = 1.dp,
                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
              ),
              shadowElevation = 4.dp,
              modifier = Modifier
                .defaultMinSize(minHeight = 48.dp)
                .clickable { onSelectWorkshop(ws) }
                .testTag("map_nearby_chip_${ws.id}")
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
              ) {
                Icon(
                  imageVector = Icons.Default.BuildCircle,
                  contentDescription = null,
                  tint = if (isSelected) MaterialTheme.colorScheme.onPrimary else NandhiRed,
                  modifier = Modifier.size(18.dp)
                )
                Column {
                  Text(
                    text = ws.name,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                  )
                  Text(
                    text = "${LocationUtils.formatDistance(ws.distanceKm)} • ★ ${ws.rating}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isSelected) {
                      MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.9f)
                    } else {
                      MaterialTheme.colorScheme.onSurfaceVariant
                    }
                  )
                }
              }
            }
          }
        }
      }

      val activeSelected = selectedWorkshop?.let { sel ->
        nearbyWorkshopsWithDistance.find { it.id == sel.id } ?: sel
      }
      if (activeSelected != null) {
        MapSelectedWorkshopCard(
          workshop = activeSelected,
          routeInfo = activeDrivingRoute,
          onDismiss = { onSelectWorkshop(null) },
          onOpenWorkshop = { onOpenWorkshop(activeSelected) },
          onBookWorkshop = { onBookWorkshop(activeSelected) },
          onDirections = {
            GoogleDirectionsHelper.openGoogleMapsDirections(
              context = context,
              originLat = userLatLng.latitude,
              originLon = userLatLng.longitude,
              workshop = activeSelected
            )
          }
        )
      }
    }
  }
}

@Composable
private fun WorkshopPinInfoWindow(
  workshop: Workshop,
  distanceLabel: String
) {
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = MaterialTheme.colorScheme.surface,
    tonalElevation = 6.dp,
    shadowElevation = 6.dp,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
    modifier = Modifier.widthIn(min = 170.dp, max = 240.dp)
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        Box(
          modifier = Modifier
            .size(8.dp)
            .clip(CircleShape)
            .background(if (workshop.isOpen) SuccessGreen else ErrorRed)
        )
        Text(
          text = workshop.name,
          style = MaterialTheme.typography.labelLarge.copy(
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
          ),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }

      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
      ) {
        Icon(
          imageVector = Icons.Default.NearMe,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(13.dp)
        )
        Text(
          text = distanceLabel,
          style = MaterialTheme.typography.labelMedium.copy(
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary
          )
        )
      }

      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        Text(
          text = "★ ${workshop.rating}",
          style = MaterialTheme.typography.labelSmall.copy(
            fontWeight = FontWeight.Bold,
            color = WarningAmberDark
          )
        )
        Text(
          text = "• From ₹${workshop.startingPrice}",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }
    }
  }
}

@Composable
private fun MapSelectedWorkshopCard(
  workshop: Workshop,
  routeInfo: GoogleDirectionsHelper.DrivingRouteResult? = null,
  onDismiss: () -> Unit,
  onOpenWorkshop: () -> Unit,
  onBookWorkshop: () -> Unit,
  onDirections: () -> Unit
) {
  Surface(
    shape = RoundedCornerShape(18.dp),
    color = MaterialTheme.colorScheme.surface,
    tonalElevation = 6.dp,
    shadowElevation = 8.dp,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier
      .padding(start = 12.dp, end = 12.dp, bottom = 14.dp)
      .fillMaxWidth()
      .clickable { onOpenWorkshop() }
      .testTag("map_preview_card")
  ) {
    Column(modifier = Modifier.padding(14.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Row(
          modifier = Modifier.weight(1f),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          WorkshopLogoBadge(
            logoBase64 = workshop.logoBase64,
            workshopName = workshop.name,
            size = 42.dp,
            shape = RoundedCornerShape(10.dp)
          )
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = workshop.name,
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
              Icon(
                imageVector = Icons.Default.NearMe,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(13.dp)
              )
              Text(
                text = if (routeInfo != null) {
                  "${routeInfo.durationText.ifBlank { "Route ready" }} (${routeInfo.distanceText}) • ${workshop.locality}"
                } else {
                  "${LocationUtils.formatDistance(workshop.distanceKm)} • ${workshop.locality}"
                },
                style = MaterialTheme.typography.bodySmall.copy(
                  fontWeight = FontWeight.SemiBold,
                  color = MaterialTheme.colorScheme.primary
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
            }
          }
        }
        IconButton(
          onClick = onDismiss,
          modifier = Modifier.size(48.dp)
        ) {
          Icon(Icons.Default.Close, contentDescription = "Close workshop preview")
        }
      }

      Spacer(modifier = Modifier.height(6.dp))

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        RatingStarRow(rating = workshop.rating, reviewCount = workshop.reviewCount)
        DoorstepStatusBadge(isAvailable = workshop.isDoorstepAvailable)
      }

      Spacer(modifier = Modifier.height(10.dp))

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        OutlinedButton(
          onClick = onDirections,
          shape = RoundedCornerShape(10.dp),
          contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
          modifier = Modifier
            .defaultMinSize(minHeight = 48.dp)
            .testTag("map_preview_gmaps_btn")
        ) {
          Icon(
            imageVector = Icons.Default.Directions,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(16.dp)
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text(
            text = stringResource(R.string.directions_label),
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
          )
        }

        OutlinedButton(
          onClick = onOpenWorkshop,
          shape = RoundedCornerShape(10.dp),
          contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
          modifier = Modifier
            .defaultMinSize(minHeight = 48.dp)
            .testTag("map_preview_details_btn")
        ) {
          Text(
            text = stringResource(R.string.view_details_label),
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
          )
        }

        Button(
          onClick = onBookWorkshop,
          colors = ButtonDefaults.buttonColors(containerColor = NandhiRed),
          shape = RoundedCornerShape(10.dp),
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
          modifier = Modifier
            .weight(1f)
            .defaultMinSize(minHeight = 48.dp)
            .testTag("map_preview_book_btn")
        ) {
          Text(
            text = stringResource(R.string.book_slot_label),
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false
          )
        }
      }
    }
  }
}

private fun openDirectionsInMaps(context: Context, workshop: Workshop) {
  val hasCoords = workshop.latitude != 0.0 && workshop.longitude != 0.0
  val gmmUri = if (hasCoords) {
    Uri.parse(
      "geo:${workshop.latitude},${workshop.longitude}?q=${workshop.latitude},${workshop.longitude}(${Uri.encode(workshop.name)})"
    )
  } else {
    Uri.parse("geo:0,0?q=${Uri.encode("${workshop.name} ${workshop.address} ${workshop.locality} ${workshop.city}")}")
  }
  val mapIntent = Intent(Intent.ACTION_VIEW, gmmUri).apply {
    setPackage("com.google.android.apps.maps")
  }
  try {
    context.startActivity(mapIntent)
  } catch (_: Exception) {
    val webUrl = if (hasCoords) {
      "https://www.google.com/maps/search/?api=1&query=${workshop.latitude},${workshop.longitude}"
    } else {
      "https://www.google.com/maps/search/?api=1&query=${Uri.encode("${workshop.name} ${workshop.address} ${workshop.locality} ${workshop.city}")}"
    }
    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(webUrl)))
  }
}

private fun safeDefaultMarker(hue: Float): BitmapDescriptor? {
  return try {
    BitmapDescriptorFactory.defaultMarker(hue)
  } catch (_: Throwable) {
    null
  }
}

/**
 * Generates a compact pin badge showing the service center's name and distance from the user.
 */
private fun createServiceCenterPinDescriptor(
  context: Context,
  shopName: String,
  distanceBadge: String,
  isSelected: Boolean,
  isOpen: Boolean,
  selectedBg: Int,
  unselectedAccent: Int,
  primaryColor: Int,
  openColor: Int,
  closedColor: Int
): BitmapDescriptor? {
  return try {
    val density = context.resources.displayMetrics.density.coerceAtLeast(1f)
    val shortName = if (shopName.length > 15) shopName.take(14).trimEnd() + "…" else shopName

    val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = if (isSelected) android.graphics.Color.WHITE else 0xFF0F172A.toInt()
      textSize = 11.5f * density
      typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val distPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = if (isSelected) 0xFFBFDBFE.toInt() else primaryColor
      textSize = 10.5f * density
      typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }

    val titleWidth = titlePaint.measureText(shortName)
    val distWidth = distPaint.measureText(distanceBadge)
    val dotSize = 7f * density
    val horizontalPad = 10f * density
    val dividerGap = 6f * density
    val badgeWidth = (horizontalPad * 2 + dotSize + 6f * density + titleWidth + dividerGap + distWidth)
      .toInt()
      .coerceAtLeast((88f * density).toInt())
    val badgeHeight = (30f * density).toInt()
    val pointerHeight = (9f * density).toInt()
    val totalHeight = badgeHeight + pointerHeight + (4f * density).toInt()

    val bitmap = Bitmap.createBitmap(badgeWidth, totalHeight, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)

    val cardRect = RectF(
      1.5f * density,
      1.5f * density,
      badgeWidth - 1.5f * density,
      badgeHeight.toFloat()
    )
    val cornerRadius = badgeHeight / 2f

    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = if (isSelected) selectedBg else android.graphics.Color.WHITE
      style = Paint.Style.FILL
    }
    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = if (isSelected) primaryColor else unselectedAccent
      style = Paint.Style.STROKE
      strokeWidth = (if (isSelected) 2.2f else 1.6f) * density
    }

    canvas.drawRoundRect(cardRect, cornerRadius, cornerRadius, bgPaint)
    canvas.drawRoundRect(cardRect, cornerRadius, cornerRadius, borderPaint)

    // Pointer triangle at bottom center
    val centerX = badgeWidth / 2f
    val pointerPath = Path().apply {
      moveTo(centerX - 6f * density, badgeHeight - 1f * density)
      lineTo(centerX, (badgeHeight + pointerHeight).toFloat())
      lineTo(centerX + 6f * density, badgeHeight - 1f * density)
      close()
    }
    val pointerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = if (isSelected) primaryColor else unselectedAccent
      style = Paint.Style.FILL
    }
    canvas.drawPath(pointerPath, pointerPaint)

    // Status dot
    val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = if (isOpen) openColor else closedColor
      style = Paint.Style.FILL
    }
    val cy = (badgeHeight + 1.5f * density) / 2f
    val dotCx = horizontalPad + dotSize / 2f
    canvas.drawCircle(dotCx, cy, dotSize / 2f, dotPaint)

    // Shop name text
    val textBaseline = cy - (titlePaint.descent() + titlePaint.ascent()) / 2f
    val titleX = dotCx + dotSize / 2f + 5f * density
    canvas.drawText(shortName, titleX, textBaseline, titlePaint)

    // Distance text
    val distX = titleX + titleWidth + dividerGap
    canvas.drawText(distanceBadge, distX, textBaseline, distPaint)

    BitmapDescriptorFactory.fromBitmap(bitmap)
  } catch (_: Throwable) {
    null
  }
}
