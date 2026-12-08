package com.example.ui.screens.customer

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextDecoration
import com.example.data.model.ApprovalStatus
import com.example.data.model.Review
import com.example.data.model.Workshop
import com.example.data.model.WorkshopService
import com.example.ui.components.DoorstepStatusBadge
import com.example.ui.components.PriceDisplay
import com.example.ui.components.RatingStarRow
import com.example.ui.components.WorkshopLogoBadge
import com.example.ui.components.swipeToSwitchTab
import com.example.ui.theme.*
import com.example.ui.viewmodel.NandhiViewModel
import com.example.ui.viewmodel.Screen
import com.example.util.GoogleDirectionsHelper

@Composable
fun WorkshopDetailScreen(
  viewModel: NandhiViewModel,
  modifier: Modifier = Modifier
) {
  BackHandler {
    viewModel.navigateBack()
  }

  val selectedWs = viewModel.selectedWorkshop.collectAsState().value ?: return
  val visibleWorkshops by viewModel.customerVisibleWorkshops.collectAsState()
  val allWorkshops by viewModel.workshops.collectAsState()
  val workshop = visibleWorkshops.find { it.id == selectedWs.id }
    ?: allWorkshops.find { it.id == selectedWs.id }
    ?: selectedWs
  val draftServices by viewModel.draftServices.collectAsState()
  val allReviews by viewModel.reviews.collectAsState()
  val workshopReviews = remember(workshop.id, allReviews) {
    allReviews.filter { it.workshopId == workshop.id }
  }
  val userLat by viewModel.userLatitude.collectAsState()
  val userLon by viewModel.userLongitude.collectAsState()

  var selectedTab by remember { mutableStateOf(0) }
  val context = LocalContext.current

  val subtotal = draftServices.sumOf { it.effectivePrice }

  Scaffold(
    topBar = {
      Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 8.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          IconButton(onClick = { viewModel.navigateBack() }) {
            Icon(Icons.Default.ArrowBack, contentDescription = "Back")
          }
          Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            WorkshopLogoBadge(
              logoBase64 = workshop.logoBase64,
              workshopName = workshop.name,
              size = 28.dp,
              shape = RoundedCornerShape(6.dp)
            )
            Text(
              workshop.name,
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontSize = 15.sp),
              maxLines = 1,
              modifier = Modifier.weight(1f)
            )
          }
          IconButton(
            onClick = {
              GoogleDirectionsHelper.openGoogleMapsDirections(context, userLat, userLon, workshop)
            },
            modifier = Modifier.testTag("workshop_detail_google_maps_btn")
          ) {
            Icon(Icons.Default.Directions, contentDescription = "Open in Google Maps", tint = NandhiRed)
          }
          IconButton(onClick = {
            val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${workshop.phone}"))
            context.startActivity(intent)
          }) {
            Icon(Icons.Default.Phone, contentDescription = "Call", tint = NandhiRed)
          }
        }
      }
    },
    bottomBar = {
      // Sticky Checkout Bar
      Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 8.dp,
        shadowElevation = 8.dp,
        modifier = Modifier.fillMaxWidth()
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(16.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween
        ) {
          Column {
            Text(
              text = if (draftServices.isEmpty()) "Select service below" else "${draftServices.size} Service(s) Selected",
              style = MaterialTheme.typography.labelSmall.copy(color = AutomotiveGray)
            )
            Text(
              text = "Total: ₹$subtotal",
              style = MaterialTheme.typography.titleLarge.copy(
                fontWeight = FontWeight.ExtraBold,
                color = if (subtotal > 0) NandhiRed else MaterialTheme.colorScheme.onSurface
              )
            )
          }

          Button(
            onClick = { viewModel.startBookingFlow(workshop) },
            enabled = draftServices.isNotEmpty(),
            colors = ButtonDefaults.buttonColors(
              containerColor = NandhiRed,
              contentColor = Color.White
            ),
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            modifier = Modifier.testTag("proceed_to_book_button")
          ) {
            Text("Proceed to Book", fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, softWrap = false)
            Spacer(modifier = Modifier.width(6.dp))
            Icon(Icons.Default.ArrowForward, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
          }
        }
      }
    }
  ) { innerPadding ->
    val approvedOffers = remember(workshop.offers) {
      workshop.offers.filter { it.status == ApprovalStatus.APPROVED && it.isActive }
    }
    LazyColumn(
      modifier = modifier
        .fillMaxSize()
        .padding(innerPadding)
        .background(MaterialTheme.colorScheme.background)
        .swipeToSwitchTab(
          onSwipeLeftToNext = { if (selectedTab < 2) selectedTab += 1 },
          onSwipeRightToPrevious = { if (selectedTab > 0) selectedTab -= 1 }
        ),
      contentPadding = PaddingValues(bottom = 20.dp)
    ) {
      // Workshop Header & Info
      item {
        Surface(
          color = MaterialTheme.colorScheme.surface,
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(modifier = Modifier.padding(16.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(12.dp),
              verticalAlignment = Alignment.Top
            ) {
              WorkshopLogoBadge(
                logoBase64 = workshop.logoBase64,
                workshopName = workshop.name,
                size = 54.dp,
                shape = RoundedCornerShape(10.dp)
              )

              Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Text(
                    text = workshop.name,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold, fontSize = 20.sp)
                  )
                  if (workshop.isVerified) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                      Icons.Default.CheckCircle,
                      contentDescription = "Verified Centre",
                      tint = Color(0xFF2563EB),
                      modifier = Modifier.size(18.dp)
                    )
                  }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                  text = workshop.address,
                  style = MaterialTheme.typography.bodyMedium.copy(color = AutomotiveGray, fontSize = 13.sp)
                )
                Spacer(modifier = Modifier.height(6.dp))
                DoorstepStatusBadge(isAvailable = workshop.isDoorstepAvailable)
              }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Surface(
              shape = RoundedCornerShape(8.dp),
              color = MaterialTheme.colorScheme.surfaceVariant,
              modifier = Modifier.clickable {
                GoogleDirectionsHelper.openGoogleMapsDirections(context, userLat, userLon, workshop)
              }
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
              ) {
                Icon(Icons.Default.Directions, contentDescription = null, tint = NandhiRed, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                  text = "View on Google Maps • ${workshop.distanceKm} km away",
                  fontSize = 11.5.sp,
                  fontWeight = FontWeight.SemiBold,
                  color = NandhiRed
                )
              }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Rating & Operating Hours
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              RatingStarRow(rating = workshop.rating, reviewCount = workshop.reviewCount, fontSize = 14)
              Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Schedule, contentDescription = null, tint = AutomotiveGray, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(workshop.openingHours, fontSize = 12.sp, color = AutomotiveGray)
              }
            }

            // Amenities row
            Spacer(modifier = Modifier.height(12.dp))
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
              workshop.amenities.take(3).forEach { amenity ->
                Surface(
                  shape = RoundedCornerShape(8.dp),
                  color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                  Text(
                    amenity,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium, fontSize = 11.sp),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                  )
                }
              }
            }
          }
        }
      }

      // Tab Row: Services, Reviews, About
      item {
        TabRow(
          selectedTabIndex = selectedTab,
          containerColor = MaterialTheme.colorScheme.surface,
          contentColor = NandhiRed
        ) {
          Tab(
            selected = selectedTab == 0,
            onClick = { selectedTab = 0 },
            selectedContentColor = NandhiRed,
            unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            text = { Text("Services (${workshop.services.size})", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
          )
          Tab(
            selected = selectedTab == 1,
            onClick = { selectedTab = 1 },
            selectedContentColor = NandhiRed,
            unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            text = { Text("Reviews (${workshopReviews.size})", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
          )
          Tab(
            selected = selectedTab == 2,
            onClick = { selectedTab = 2 },
            selectedContentColor = NandhiRed,
            unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            text = { Text("About & Info", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
          )
        }
      }

      // Content for Selected Tab
      when (selectedTab) {
        0 -> {
          // WORKSHOP PUSHED OFFERS SPOTLIGHT (Shown First Above Services)
          if (approvedOffers.isNotEmpty()) {
            item {
              Column(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
              ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Icon(Icons.Default.LocalOffer, contentDescription = null, tint = NandhiRed, modifier = Modifier.size(16.dp))
                  Spacer(modifier = Modifier.width(6.dp))
                  Text(
                    "Workshop Special Offers (${approvedOffers.size})",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold, color = NandhiRed)
                  )
                }
                approvedOffers.forEach { offer ->
                  val matchedService = workshop.services.firstOrNull {
                    it.name.equals(offer.applicableServiceName, ignoreCase = true) ||
                      it.name.contains(offer.applicableServiceName, ignoreCase = true)
                  } ?: workshop.services.firstOrNull()
                  Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = NandhiRedSoft.copy(alpha = 0.75f)),
                    border = androidx.compose.foundation.BorderStroke(1.2.dp, NandhiRed),
                    modifier = Modifier
                      .fillMaxWidth()
                      .testTag("workshop_approved_offer_${offer.id}")
                  ) {
                    Row(
                      modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                      Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Surface(shape = RoundedCornerShape(6.dp), color = NandhiRed) {
                          Text(
                            "SPECIAL OFFER • ${offer.discountPercent}% OFF",
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                          )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(offer.title, fontWeight = FontWeight.Bold, fontSize = 14.5.sp)
                        Text(offer.applicableServiceName, fontSize = 12.sp, color = AutomotiveGray)
                        if (offer.terms.isNotBlank()) {
                          Text(offer.terms, fontSize = 11.sp, color = AutomotiveGray, maxLines = 2)
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                          Text(
                            "₹${offer.originalPrice}",
                            fontSize = 12.sp,
                            color = AutomotiveGray,
                            textDecoration = TextDecoration.LineThrough
                          )
                          Text(
                            "₹${offer.offerPrice}",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = NandhiRed
                          )
                        }
                      }
                      if (matchedService != null) {
                        Button(
                          onClick = { viewModel.startBookingWithService(workshop, matchedService) },
                          colors = ButtonDefaults.buttonColors(containerColor = NandhiRed, contentColor = Color.White),
                          shape = RoundedCornerShape(10.dp),
                          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                          modifier = Modifier.testTag("book_workshop_offer_${offer.id}")
                        ) {
                          Text("Book Offer", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1, softWrap = false)
                        }
                      }
                    }
                  }
                }
              }
            }
          } else if (!workshop.activeOfferText.isNullOrBlank()) {
            item {
              Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = NandhiRedSoft.copy(alpha = 0.75f)),
                border = androidx.compose.foundation.BorderStroke(1.dp, NandhiRed),
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 16.dp, vertical = 8.dp)
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth().padding(14.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween
                ) {
                  Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.LocalOffer, contentDescription = null, tint = NandhiRed, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(workshop.activeOfferText!!, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = NandhiRed)
                  }
                  workshop.services.firstOrNull()?.let { firstSvc ->
                    Button(
                      onClick = { viewModel.startBookingWithService(workshop, firstSvc) },
                      colors = ButtonDefaults.buttonColors(containerColor = NandhiRed, contentColor = Color.White),
                      shape = RoundedCornerShape(8.dp),
                      contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                      Text("Book", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
                    }
                  }
                }
              }
            }
          }

          // SERVICES LIST
          items(workshop.services) { service ->
            val isSelected = draftServices.contains(service)
            val hasDiscount = service.offerPrice != null && service.offerPrice < service.standardPrice
            val discountPct = if (hasDiscount && service.standardPrice > 0) {
              (((service.standardPrice - service.offerPrice!!).toDouble() / service.standardPrice.toDouble()) * 100.0).toInt().coerceAtLeast(1)
            } else 0
            Card(
              shape = RoundedCornerShape(14.dp),
              colors = CardDefaults.cardColors(
                containerColor = if (isSelected) NandhiRedSoft.copy(alpha = 0.6f) else MaterialTheme.colorScheme.surface
              ),
              border = if (isSelected) androidx.compose.foundation.BorderStroke(1.5.dp, NandhiRed)
              else if (hasDiscount) androidx.compose.foundation.BorderStroke(1.dp, NandhiRed.copy(alpha = 0.45f))
              else null,
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .clickable { viewModel.toggleDraftService(service) }
                .testTag("service_card_${service.id}")
            ) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  if (hasDiscount) {
                    Surface(
                      shape = RoundedCornerShape(6.dp),
                      color = NandhiRed,
                      modifier = Modifier.padding(bottom = 4.dp)
                    ) {
                      Text(
                        "FEATURED OFFER • $discountPct% OFF",
                        color = Color.White,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                      )
                    }
                  }
                  Text(
                    text = service.name,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontSize = 15.sp)
                  )
                  Spacer(modifier = Modifier.height(2.dp))
                  Text(
                    text = service.description,
                    style = MaterialTheme.typography.bodySmall.copy(color = AutomotiveGray, fontSize = 12.sp)
                  )
                  Spacer(modifier = Modifier.height(6.dp))
                  Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Timer, contentDescription = null, tint = AutomotiveGray, modifier = Modifier.size(13.dp))
                    Spacer(modifier = Modifier.width(3.dp))
                    Text("~${service.durationMinutes} mins", fontSize = 11.sp, color = AutomotiveGray)
                    Spacer(modifier = Modifier.width(12.dp))
                    PriceDisplay(standardPrice = service.standardPrice, offerPrice = service.offerPrice, textSize = 16)
                  }
                }

                // Add / Remove Button
                IconButton(
                  onClick = { viewModel.toggleDraftService(service) },
                  modifier = Modifier
                    .clip(CircleShape)
                    .background(if (isSelected) NandhiRed else MaterialTheme.colorScheme.surfaceVariant)
                ) {
                  Icon(
                    imageVector = if (isSelected) Icons.Default.Check else Icons.Default.Add,
                    contentDescription = if (isSelected) "Remove" else "Add",
                    tint = if (isSelected) Color.White else AutomotiveBlack,
                    modifier = Modifier.size(20.dp)
                  )
                }
              }
            }
          }
        }
        1 -> {
          // REVIEWS TAB
          if (workshopReviews.isEmpty()) {
            item {
              Box(modifier = Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
                Text("No written reviews yet for this workshop.", color = AutomotiveGray)
              }
            }
          } else {
            items(workshopReviews) { rev ->
              Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 16.dp, vertical = 6.dp)
              ) {
                Column(modifier = Modifier.padding(14.dp)) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    Text(rev.customerName, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    RatingStarRow(rating = rev.overallRating)
                  }
                  Text(rev.date, fontSize = 11.sp, color = AutomotiveGray)
                  Spacer(modifier = Modifier.height(8.dp))
                  Text(rev.comment, style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp))
                }
              }
            }
          }
        }
        2 -> {
          // ABOUT & INFO TAB
          item {
            Card(
              shape = RoundedCornerShape(14.dp),
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
              modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
            ) {
              Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Workshop Credentials & Facilities", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text("Operating Hours: ${workshop.openingHours}", fontSize = 13.sp)
                Text("GST Registration: ${workshop.gstNumber}", fontSize = 13.sp)
                Text("Facility Lead: ${workshop.ownerName}", fontSize = 13.sp)
                Text("Direct Contact: ${workshop.phone}", fontSize = 13.sp)
                HorizontalDivider()
                Text("Verified Facilities on Site:", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                workshop.amenities.forEach { a ->
                  Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Check, contentDescription = null, tint = StatusGreen, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(a, fontSize = 12.5.sp)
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
