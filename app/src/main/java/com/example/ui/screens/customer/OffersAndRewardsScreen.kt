package com.example.ui.screens.customer

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ApprovalStatus
import com.example.ui.theme.*
import com.example.ui.viewmodel.NandhiViewModel
import com.example.ui.viewmodel.Screen

@Composable
fun OffersAndRewardsScreen(
  viewModel: NandhiViewModel,
  modifier: Modifier = Modifier
) {
  BackHandler {
    viewModel.navigateTo(Screen.CustomerHome)
  }

  val coupons by viewModel.coupons.collectAsState()
  val scratchCards by viewModel.scratchCards.collectAsState()
  val wallet by viewModel.wallet.collectAsState()
  val visibleWorkshops by viewModel.customerVisibleWorkshops.collectAsState()
  val approvedWorkshopOffers = remember(visibleWorkshops) {
    visibleWorkshops.flatMap { ws ->
      ws.offers.filter { it.status == ApprovalStatus.APPROVED && it.isActive }.map { ws to it }
    }
  }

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
          IconButton(onClick = { viewModel.navigateTo(Screen.CustomerHome) }) {
            Icon(Icons.Default.ArrowBack, contentDescription = "Back")
          }
          Text(
            "Offers, Coupons & Rewards",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontSize = 18.sp),
            modifier = Modifier.weight(1f)
          )
        }
      }
    }
  ) { innerPadding ->
    LazyColumn(
      modifier = modifier
        .fillMaxSize()
        .padding(innerPadding)
        .background(MaterialTheme.colorScheme.background),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
      // 1. Nandhi Wallet & Coins Card
      item {
        Card(
          shape = RoundedCornerShape(16.dp),
          colors = CardDefaults.cardColors(containerColor = AutomotiveBlack),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(modifier = Modifier.padding(18.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Column {
                Text("NANDHI WALLET BALANCE", fontSize = 11.sp, color = Color(0xFFD1D5DB), fontWeight = FontWeight.Bold)
                Text("₹${String.format(java.util.Locale.ENGLISH, "%.2f", wallet.balance)}", fontWeight = FontWeight.ExtraBold, fontSize = 28.sp, color = Color.White)
              }
              Box(
                modifier = Modifier
                  .size(48.dp)
                  .clip(CircleShape)
                  .background(NandhiRed),
                contentAlignment = Alignment.Center
              ) {
                Icon(Icons.Default.AccountBalanceWallet, contentDescription = null, tint = Color.White)
              }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
              "Usable directly on checkout for all services at verified partner workshops.",
              fontSize = 11.5.sp,
              color = Color(0xFF9CA3AF)
            )
          }
        }
      }

      // 1b. Workshop Pushed Offers (Admin Approved & Live)
      if (approvedWorkshopOffers.isNotEmpty()) {
        item {
          Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("Workshop Exclusive Offers", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text("Promotions published by verified partner workshops", fontSize = 12.sp, color = AutomotiveGray)
          }
        }

        items(approvedWorkshopOffers) { (ws, offer) ->
          Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = androidx.compose.foundation.BorderStroke(1.dp, NandhiRed.copy(alpha = 0.35f)),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier
              .fillMaxWidth()
              .clickable { viewModel.openWorkshop(ws) }
              .testTag("rewards_workshop_offer_${offer.id}")
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween
            ) {
              Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Surface(shape = RoundedCornerShape(6.dp), color = NandhiRedSoft) {
                  Text(
                    "${offer.discountPercent}% OFF • ${ws.name}",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold, color = NandhiRed),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                  )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(offer.title, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text(offer.applicableServiceName, fontSize = 12.sp, color = AutomotiveGray)
                if (offer.terms.isNotBlank()) {
                  Text(offer.terms, fontSize = 11.sp, color = AutomotiveGray)
                }
                Spacer(modifier = Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  Text("₹${offer.originalPrice}", fontSize = 11.5.sp, color = AutomotiveGray, textDecoration = TextDecoration.LineThrough)
                  Text("₹${offer.offerPrice}", fontSize = 14.5.sp, fontWeight = FontWeight.ExtraBold, color = NandhiRed)
                }
              }

              Button(
                onClick = { viewModel.openWorkshop(ws) },
                colors = ButtonDefaults.buttonColors(containerColor = NandhiRed, contentColor = Color.White),
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
              ) {
                Text("Book Now", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, softWrap = false)
              }
            }
          }
        }
      }

      // 2. Interactive Scratch Cards
      item {
        Column {
          Text("Mystery Scratch & Win Cards", fontWeight = FontWeight.Bold, fontSize = 16.sp)
          Text("Tap card to scratch and reveal rewards", fontSize = 12.sp, color = AutomotiveGray)
          Spacer(modifier = Modifier.height(10.dp))

          if (scratchCards.isEmpty()) {
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = MaterialTheme.colorScheme.surfaceVariant,
              modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
            ) {
              Column(
                modifier = Modifier.fillMaxWidth().padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
              ) {
                Icon(Icons.Default.CardGiftcard, contentDescription = null, tint = AutomotiveGray, modifier = Modifier.size(40.dp))
                Spacer(modifier = Modifier.height(8.dp))
                Text("No rewards unlocked yet", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Spacer(modifier = Modifier.height(4.dp))
                Text("Complete service appointments to earn mystery rewards and wallet cashbacks.", fontSize = 12.sp, color = AutomotiveGray)
              }
            }
          } else {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
              items(scratchCards) { card ->
                Card(
                  shape = RoundedCornerShape(14.dp),
                  colors = CardDefaults.cardColors(
                    containerColor = if (card.isScratched) Color(0xFFFEF3C7) else NandhiRed
                  ),
                  modifier = Modifier
                    .width(170.dp)
                    .height(115.dp)
                    .clickable { viewModel.scratchCard(card.id) }
                    .testTag("scratch_card_${card.id}")
                ) {
                  Box(
                    modifier = Modifier
                      .fillMaxSize()
                      .padding(12.dp),
                    contentAlignment = Alignment.Center
                  ) {
                    if (card.isScratched) {
                      Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Default.Celebration, contentDescription = null, tint = StatusOrange, modifier = Modifier.size(24.dp))
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(card.rewardText, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF92400E), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        Text("UNLOCKED!", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = StatusGreen)
                      }
                    } else {
                      Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Default.CardGiftcard, contentDescription = null, tint = Color.White, modifier = Modifier.size(28.dp))
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(card.title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        Text("TAP TO SCRATCH", color = Color(0xFFFFD1D4), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                      }
                    }
                  }
                }
              }
            }
          }
        }
      }

      // 3. Active Promo Coupons
      item {
        Column {
          Text("Marketplace Promo Coupons", fontWeight = FontWeight.Bold, fontSize = 16.sp)
          Text("Apply at checkout for instant discounts", fontSize = 12.sp, color = AutomotiveGray)
        }
      }

      items(coupons) { c ->
        Card(
          shape = RoundedCornerShape(14.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Surface(
                shape = RoundedCornerShape(6.dp),
                color = NandhiRedSoft
              ) {
                Text(
                  c.code,
                  style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold, color = NandhiRed),
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
              }
              Spacer(modifier = Modifier.height(6.dp))
              Text(c.title, fontWeight = FontWeight.Bold, fontSize = 14.sp)
              Text(c.description, fontSize = 12.sp, color = AutomotiveGray)
              Spacer(modifier = Modifier.height(4.dp))
              Text("${c.expiryDate} • Min spend ₹${c.minSpend}", fontSize = 10.5.sp, color = AutomotiveGray)
            }

            Button(
              onClick = {
                viewModel.navigateTo(Screen.WorkshopExplore)
              },
              colors = ButtonDefaults.buttonColors(
                containerColor = NandhiRed,
                contentColor = Color.White
              ),
              shape = RoundedCornerShape(8.dp),
              contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
            ) {
              Text("Use Code", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, softWrap = false)
            }
          }
        }
      }

      // 4. Referral Card
      item {
        Card(
          shape = RoundedCornerShape(16.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(Icons.Default.GroupAdd, contentDescription = null, tint = NandhiRed)
              Spacer(modifier = Modifier.width(8.dp))
              Text("Refer Friends & Earn ₹200", fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
            Text(
              "Share your invite code 'NANDHI250'. When your friend completes their first service booking, both of you receive ₹200 Nandhi Wallet credits!",
              fontSize = 12.sp,
              color = AutomotiveGray
            )
            Surface(
              shape = RoundedCornerShape(8.dp),
              color = MaterialTheme.colorScheme.surface,
              modifier = Modifier.fillMaxWidth()
            ) {
              Row(
                modifier = Modifier.padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Text("Your Code: NANDHI250", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text("SHARE", fontWeight = FontWeight.Bold, color = NandhiRed, fontSize = 12.sp)
              }
            }
          }
        }
      }
    }
  }
}
