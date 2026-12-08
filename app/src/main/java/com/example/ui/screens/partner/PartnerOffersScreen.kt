package com.example.ui.screens.partner

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ApprovalStatus
import com.example.data.model.WorkshopOffer
import com.example.ui.theme.*
import com.example.ui.viewmodel.NandhiViewModel
import com.example.ui.viewmodel.Screen

@Composable
fun PartnerOffersScreen(
  viewModel: NandhiViewModel,
  modifier: Modifier = Modifier
) {
  BackHandler {
    viewModel.navigateTo(Screen.PartnerDashboard)
  }

  val workshop by viewModel.partnerWorkshop.collectAsState()
  val offers = workshop?.offers ?: emptyList()

  var showCreateOfferDialog by remember { mutableStateOf(false) }
  var editingOffer by remember { mutableStateOf<WorkshopOffer?>(null) }

  Scaffold(
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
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
            .padding(horizontal = 8.dp, vertical = 2.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          IconButton(onClick = { viewModel.navigateTo(Screen.PartnerDashboard) }) {
            Icon(Icons.Default.ArrowBack, contentDescription = "Back")
          }
          Text(
            "Offers & Promotions",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontSize = 18.sp),
            modifier = Modifier.weight(1f)
          )
          IconButton(
            onClick = { showCreateOfferDialog = true },
            modifier = Modifier.testTag("create_offer_button")
          ) {
            Icon(Icons.Default.Add, contentDescription = "Add Offer", tint = NandhiRed)
          }
        }
      }
    },
    floatingActionButton = {
      ExtendedFloatingActionButton(
        onClick = { showCreateOfferDialog = true },
        icon = { Icon(Icons.Default.LocalOffer, contentDescription = null) },
        text = { Text("New Offer") },
        containerColor = NandhiRed,
        contentColor = Color.White
      )
    }
  ) { innerPadding ->
    LazyColumn(
      modifier = modifier
        .fillMaxSize()
        .padding(innerPadding)
        .background(MaterialTheme.colorScheme.background),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
      item {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = MaterialTheme.colorScheme.surfaceVariant,
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Info, contentDescription = null, tint = NandhiRed, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(10.dp))
            Text(
              "Promotional offers require Admin verification before becoming publicly visible to customers on NandhiApp.",
              style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp)
            )
          }
        }
      }

      if (offers.isEmpty()) {
        item {
          Box(modifier = Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
              Icon(Icons.Default.LocalOffer, contentDescription = null, tint = AutomotiveGray, modifier = Modifier.size(48.dp))
              Spacer(modifier = Modifier.height(10.dp))
              Text("No promotional offers created yet.", color = AutomotiveGray)
            }
          }
        }
      } else {
        items(offers) { offer ->
          Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier.fillMaxWidth().testTag("partner_offer_card_${offer.id}")
          ) {
            Column(modifier = Modifier.padding(16.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Text(offer.title, fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.weight(1f))
                Surface(
                  shape = RoundedCornerShape(6.dp),
                  color = when (offer.status) {
                    ApprovalStatus.APPROVED -> StatusGreenBg
                    ApprovalStatus.PENDING -> StatusOrangeBg
                    ApprovalStatus.REJECTED -> Color(0xFFFEE2E2)
                  }
                ) {
                  Text(
                    text = when (offer.status) {
                      ApprovalStatus.APPROVED -> "LIVE ✓"
                      ApprovalStatus.PENDING -> "PENDING ⏳"
                      ApprovalStatus.REJECTED -> "REJECTED ✕"
                    },
                    style = MaterialTheme.typography.labelSmall.copy(
                      fontWeight = FontWeight.Bold,
                      color = when (offer.status) {
                        ApprovalStatus.APPROVED -> StatusGreen
                        ApprovalStatus.PENDING -> StatusOrange
                        ApprovalStatus.REJECTED -> NandhiRed
                      }
                    ),
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                  )
                }
              }

              Spacer(modifier = Modifier.height(6.dp))
              Text(offer.description, fontSize = 12.sp, color = AutomotiveGray)
              Spacer(modifier = Modifier.height(8.dp))

              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
              ) {
                Text("Applies to: ${offer.applicableServiceName}", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                Text(
                  "₹${offer.offerPrice} (${offer.discountPercent}% OFF)",
                  fontWeight = FontWeight.Bold,
                  fontSize = 13.sp,
                  color = NandhiRed
                )
              }

              Spacer(modifier = Modifier.height(4.dp))
              Text("Validity: ${offer.startDate} to ${offer.endDate}", fontSize = 11.sp, color = AutomotiveGray)

              if (offer.status == ApprovalStatus.REJECTED && !offer.rejectionReason.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                  shape = RoundedCornerShape(6.dp),
                  color = Color(0xFFFEF2F2),
                  modifier = Modifier.fillMaxWidth()
                ) {
                  Text(
                    "Admin Rejection Reason: ${offer.rejectionReason}",
                    style = MaterialTheme.typography.labelSmall.copy(color = NandhiRed, fontWeight = FontWeight.SemiBold),
                    modifier = Modifier.padding(8.dp)
                  )
                }
              }

              Spacer(modifier = Modifier.height(10.dp))
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Text(
                  if (offer.status == ApprovalStatus.APPROVED) "Visible to Customers • Edits need Admin approval" else "Awaiting Admin verification",
                  fontSize = 10.5.sp,
                  color = AutomotiveGray,
                  modifier = Modifier.weight(1f)
                )
                OutlinedButton(
                  onClick = { editingOffer = offer },
                  shape = RoundedCornerShape(8.dp),
                  contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                  modifier = Modifier.testTag("edit_offer_button_${offer.id}")
                ) {
                  Icon(Icons.Default.Edit, contentDescription = null, tint = NandhiRed, modifier = Modifier.size(14.dp))
                  Spacer(modifier = Modifier.width(4.dp))
                  Text("Edit Offer", color = NandhiRed, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                }
              }
            }
          }
        }
      }
    }
  }

  // Create or Edit Offer Dialog (every edit submits OFFER_CHANGE for Admin approval)
  if (showCreateOfferDialog || editingOffer != null) {
    val activeEdit = editingOffer
    val isEditMode = activeEdit != null
    var title by remember(activeEdit?.id ?: "new") { mutableStateOf(activeEdit?.title ?: "") }
    var desc by remember(activeEdit?.id ?: "new") { mutableStateOf(activeEdit?.description ?: "") }
    var serviceName by remember(activeEdit?.id ?: "new") {
      mutableStateOf(activeEdit?.applicableServiceName ?: workshop?.services?.firstOrNull()?.name ?: "Wheel Alignment")
    }
    var originalPriceText by remember(activeEdit?.id ?: "new") {
      mutableStateOf((activeEdit?.originalPrice ?: 800).toString())
    }
    var offerPriceText by remember(activeEdit?.id ?: "new") {
      mutableStateOf((activeEdit?.offerPrice ?: 599).toString())
    }
    var terms by remember(activeEdit?.id ?: "new") {
      mutableStateOf(activeEdit?.terms ?: "Valid for online bookings this month.")
    }

    AlertDialog(
      onDismissRequest = {
        showCreateOfferDialog = false
        editingOffer = null
      },
      confirmButton = {
        Button(
          onClick = {
            if (title.isNotBlank()) {
              val orig = originalPriceText.toIntOrNull() ?: 800
              val off = offerPriceText.toIntOrNull() ?: 599
              val pct = if (orig > 0) ((orig - off) * 100 / orig).coerceAtLeast(0) else 10

              if (isEditMode && activeEdit != null) {
                val revised = activeEdit.copy(
                  title = title.trim(),
                  description = desc.trim(),
                  applicableServiceName = serviceName.trim(),
                  originalPrice = orig,
                  offerPrice = off,
                  discountPercent = pct,
                  terms = terms.trim(),
                  status = ApprovalStatus.PENDING,
                  rejectionReason = null
                )
                viewModel.submitOfferEdit(revised)
              } else {
                val newOffer = WorkshopOffer(
                  id = "off_${System.currentTimeMillis()}",
                  workshopId = workshop?.id ?: "ws_1",
                  title = title.trim(),
                  description = desc.trim(),
                  applicableServiceName = serviceName.trim(),
                  originalPrice = orig,
                  offerPrice = off,
                  discountPercent = pct,
                  startDate = "Today",
                  endDate = "In 30 Days",
                  terms = terms.trim(),
                  status = ApprovalStatus.PENDING,
                  isActive = true
                )
                viewModel.submitNewOffer(newOffer)
              }
              showCreateOfferDialog = false
              editingOffer = null
            }
          },
          enabled = title.isNotBlank(),
          colors = ButtonDefaults.buttonColors(containerColor = NandhiRed),
          modifier = Modifier.testTag("submit_new_offer_button")
        ) {
          Text(if (isEditMode) "Submit Edit for Approval" else "Submit for Approval")
        }
      },
      dismissButton = {
        TextButton(onClick = {
          showCreateOfferDialog = false
          editingOffer = null
        }) { Text("Cancel") }
      },
      title = {
        Text(
          if (isEditMode) "Edit Promotional Offer" else "Create Promotional Offer",
          fontWeight = FontWeight.Bold
        )
      },
      text = {
        Column(
          modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding(),
          verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          if (isEditMode) {
            Surface(shape = RoundedCornerShape(8.dp), color = StatusOrangeBg, modifier = Modifier.fillMaxWidth()) {
              Text(
                "Note: Edited offers remain pending until approved by Admin before going live in customer view.",
                fontSize = 11.sp,
                color = StatusOrange,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(8.dp)
              )
            }
          }
          OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            label = { Text("Offer Title (e.g. Festival Care Combo)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("input_offer_title")
          )

          OutlinedTextField(
            value = desc,
            onValueChange = { desc = it },
            label = { Text("Description & Highlights") },
            minLines = 2,
            modifier = Modifier.fillMaxWidth()
          )

          OutlinedTextField(
            value = serviceName,
            onValueChange = { serviceName = it },
            label = { Text("Applicable Service") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
          )

          Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
              value = originalPriceText,
              onValueChange = { originalPriceText = it },
              label = { Text("Regular Price (₹)") },
              singleLine = true,
              modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
              value = offerPriceText,
              onValueChange = { offerPriceText = it },
              label = { Text("Offer Price (₹)") },
              singleLine = true,
              modifier = Modifier.weight(1f)
            )
          }

          OutlinedTextField(
            value = terms,
            onValueChange = { terms = it },
            label = { Text("Terms & Conditions") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
          )
        }
      }
    )
  }
}
