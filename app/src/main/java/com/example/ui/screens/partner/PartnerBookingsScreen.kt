package com.example.ui.screens.partner

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Booking
import com.example.data.model.BookingStatus
import com.example.data.model.JobCard
import com.example.data.model.JobCardStage
import com.example.ui.components.StatusBadge
import com.example.ui.theme.*
import com.example.ui.viewmodel.NandhiViewModel
import com.example.ui.viewmodel.Screen

@Composable
fun PartnerBookingsScreen(
  viewModel: NandhiViewModel,
  modifier: Modifier = Modifier
) {
  BackHandler {
    viewModel.navigateTo(Screen.PartnerDashboard)
  }

  val workshop by viewModel.partnerWorkshop.collectAsState()
  val allBookings by viewModel.bookings.collectAsState()
  val allJobCards by viewModel.jobCards.collectAsState()
  val allEstimates by viewModel.estimates.collectAsState()
  val verifiedJobCardIds by viewModel.verifiedJobCardBookingIds.collectAsState()
  val context = LocalContext.current
  val partnerWorkshopId = workshop?.id ?: "ws_1"
  val partnerBookings = remember(partnerWorkshopId, allBookings) {
    allBookings.filter { it.workshopId == partnerWorkshopId }
  }
  val partnerJobCards = remember(partnerWorkshopId, allJobCards) {
    allJobCards.filter { it.workshopId == partnerWorkshopId }
  }
  val unlinkedErpJobCards = remember(partnerJobCards, partnerBookings) {
    partnerJobCards.filter { jc ->
      partnerBookings.none { b ->
        jc.bookingId == b.id ||
          b.jobCardId == jc.id ||
          (jc.vehicleRegNumber.isNotBlank() && b.vehicle.regNumber.equals(jc.vehicleRegNumber, ignoreCase = true))
      }
    }
  }

  var selectedFilter by remember { mutableStateOf("ALL") }
  var cancellingBooking by remember { mutableStateOf<Booking?>(null) }
  var cancelRemarksInput by remember { mutableStateOf("") }
  var selectedJobCardDetailId by remember { mutableStateOf<String?>(null) }

  val filtered = when (selectedFilter) {
    "PENDING" -> partnerBookings.filter { it.status == BookingStatus.REQUESTED }
    "ACTIVE" -> partnerBookings.filter {
      it.status == BookingStatus.ACCEPTED ||
      it.status == BookingStatus.VEHICLE_RECEIVED ||
      it.status == BookingStatus.SERVICE_STARTED
    }
    "COMPLETED" -> partnerBookings.filter {
      it.status == BookingStatus.SERVICE_COMPLETED ||
      it.status == BookingStatus.READY_FOR_PICKUP ||
      it.status == BookingStatus.DELIVERED
    }
    else -> partnerBookings
  }

  val filteredErpJobCards = when (selectedFilter) {
    "PENDING" -> unlinkedErpJobCards.filter {
      it.stage == JobCardStage.DRAFT ||
        it.stage == JobCardStage.CHECK_IN ||
        it.stage == JobCardStage.INSPECTION ||
        it.stage == JobCardStage.ESTIMATE_PREPARED ||
        it.stage == JobCardStage.AWAITING_CUSTOMER_APPROVAL
    }
    "ACTIVE" -> unlinkedErpJobCards.filter {
      it.stage != JobCardStage.CLOSED &&
        it.stage != JobCardStage.DELIVERED &&
        it.stage != JobCardStage.CANCELLED &&
        it.stage != JobCardStage.REJECTED
    }
    "COMPLETED" -> unlinkedErpJobCards.filter {
      it.stage == JobCardStage.READY_FOR_DELIVERY ||
        it.stage == JobCardStage.DELIVERED ||
        it.stage == JobCardStage.CLOSED
    }
    else -> unlinkedErpJobCards
  }

  val totalAllCount = partnerBookings.size + unlinkedErpJobCards.size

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
            IconButton(onClick = { viewModel.navigateTo(Screen.PartnerDashboard) }) {
              Icon(Icons.Default.ArrowBack, contentDescription = "Back")
            }
            Text(
              "Workshop Job Cards & Bookings",
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontSize = 18.sp),
              modifier = Modifier.weight(1f)
            )
          }

          Row(
            modifier = Modifier
              .fillMaxWidth()
              .horizontalScroll(rememberScrollState())
              .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            FilterChip(
              selected = selectedFilter == "ALL",
              onClick = { selectedFilter = "ALL" },
              label = { Text("All ($totalAllCount)", maxLines = 1, softWrap = false) }
            )
            FilterChip(
              selected = selectedFilter == "PENDING",
              onClick = { selectedFilter = "PENDING" },
              label = { Text("Pending", maxLines = 1, softWrap = false) }
            )
            FilterChip(
              selected = selectedFilter == "ACTIVE",
              onClick = { selectedFilter = "ACTIVE" },
              label = { Text("In Bay", maxLines = 1, softWrap = false) }
            )
            FilterChip(
              selected = selectedFilter == "COMPLETED",
              onClick = { selectedFilter = "COMPLETED" },
              label = { Text("Done", maxLines = 1, softWrap = false) }
            )
          }
        }
      }
    }
  ) { innerPadding ->
    if (filtered.isEmpty() && filteredErpJobCards.isEmpty()) {
      Box(
        modifier = modifier.fillMaxSize().padding(innerPadding),
        contentAlignment = Alignment.Center
      ) {
        Text("No jobs or active job cards under this filter.", color = AutomotiveGray)
      }
    } else {
      LazyColumn(
        modifier = modifier
          .fillMaxSize()
          .padding(innerPadding)
          .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        if (filteredErpJobCards.isNotEmpty()) {
          item {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Default.Assignment, contentDescription = null, tint = NandhiRed, modifier = Modifier.size(16.dp))
                Text(
                  "Live ERP Floor Job Cards (${filteredErpJobCards.size})",
                  fontWeight = FontWeight.ExtraBold,
                  fontSize = 13.5.sp,
                  color = NandhiRed
                )
              }
              Text("Synced with CRM/ERP", fontSize = 11.sp, color = AutomotiveGray)
            }
          }

          items(filteredErpJobCards, key = { "erp_jc_${it.id}" }) { jc ->
            val estTotal = (jc.partsUsed.sumOf { it.totalPrice } + jc.laborItems.sumOf { it.charge })
              .takeIf { it > 0 } ?: jc.totalEstimatedCost
            val nextStage = when (jc.stage) {
              JobCardStage.DRAFT -> JobCardStage.CHECK_IN
              JobCardStage.CHECK_IN -> JobCardStage.INSPECTION
              JobCardStage.INSPECTION -> JobCardStage.ESTIMATE_PREPARED
              JobCardStage.ESTIMATE_PREPARED -> JobCardStage.AWAITING_CUSTOMER_APPROVAL
              JobCardStage.AWAITING_CUSTOMER_APPROVAL -> JobCardStage.APPROVED
              JobCardStage.APPROVED, JobCardStage.APPROVED_ESTIMATE -> JobCardStage.IN_PROGRESS
              JobCardStage.IN_PROGRESS, JobCardStage.SPARES_FITTED -> JobCardStage.QUALITY_CHECK
              JobCardStage.QUALITY_CHECK -> JobCardStage.READY_FOR_DELIVERY
              JobCardStage.READY_FOR_DELIVERY -> JobCardStage.DELIVERED
              JobCardStage.DELIVERED -> JobCardStage.CLOSED
              else -> null
            }

            Card(
              shape = RoundedCornerShape(14.dp),
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
              elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
              modifier = Modifier
                .fillMaxWidth()
                .clickable { selectedJobCardDetailId = jc.id }
                .testTag("partner_erp_jc_card_${jc.id}")
            ) {
              Column(modifier = Modifier.padding(14.dp)) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(jc.jobCardNumber, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                    Surface(shape = RoundedCornerShape(4.dp), color = StatusBlueBg) {
                      Text(
                        text = "ERP ${jc.source.displayName.uppercase()}",
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = StatusBlue,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                      )
                    }
                  }
                  Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = when (jc.stage) {
                      JobCardStage.CLOSED, JobCardStage.DELIVERED -> StatusGreenBg
                      JobCardStage.CANCELLED, JobCardStage.REJECTED -> Color(0xFFFEE2E2)
                      else -> StatusOrangeBg
                    }
                  ) {
                    Text(
                      text = jc.stage.displayName,
                      fontSize = 11.sp,
                      fontWeight = FontWeight.Bold,
                      color = when (jc.stage) {
                        JobCardStage.CLOSED, JobCardStage.DELIVERED -> StatusGreen
                        JobCardStage.CANCELLED, JobCardStage.REJECTED -> NandhiRed
                        else -> StatusOrange
                      },
                      modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                  }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Text("Customer: ${jc.customerName} • ${jc.customerPhone}", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Text("Vehicle: ${jc.vehicleMakeModel} (${jc.vehicleRegNumber})", fontSize = 12.sp, color = AutomotiveGray)
                if (jc.customerComplaints.isNotBlank()) {
                  Text("Work / Complaints: ${jc.customerComplaints}", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }

                Spacer(modifier = Modifier.height(4.dp))
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  Text(
                    "Bay: ${jc.assignedBay.ifBlank { "Unassigned" }} • Tech: ${jc.assignedTechnician.ifBlank { "Unassigned" }}",
                    fontSize = 11.5.sp,
                    color = StatusBlue,
                    fontWeight = FontWeight.SemiBold
                  )
                  Text("₹$estTotal", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = StatusBlue)
                }

                Text(
                  "Spares: ${jc.partsUsed.size} • Labour: ${jc.laborItems.size} • Created: ${jc.createdAt}",
                  fontSize = 11.sp,
                  color = AutomotiveGray
                )

                Spacer(modifier = Modifier.height(10.dp))
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                  OutlinedButton(
                    onClick = { selectedJobCardDetailId = jc.id },
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = NandhiRed),
                    border = androidx.compose.foundation.BorderStroke(1.dp, NandhiRed.copy(alpha = 0.5f)),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier.weight(1f).testTag("open_erp_jc_detail_${jc.id}")
                  ) {
                    Icon(Icons.Default.Assignment, contentDescription = null, tint = NandhiRed, modifier = Modifier.size(13.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Open Job Card", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = NandhiRed, maxLines = 1, softWrap = false)
                  }
                  if (nextStage != null) {
                    Button(
                      onClick = { viewModel.updateJobCardStage(jc.id, nextStage) },
                      shape = RoundedCornerShape(8.dp),
                      colors = ButtonDefaults.buttonColors(containerColor = NandhiRed),
                      contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                      modifier = Modifier.weight(1f).testTag("advance_erp_jc_${jc.id}")
                    ) {
                      Text("Next: ${nextStage.displayName}", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, softWrap = false)
                    }
                  }
                }
              }
            }
          }

          if (filtered.isNotEmpty()) {
            item {
              Text(
                "Workshop Bookings (${filtered.size})",
                fontWeight = FontWeight.ExtraBold,
                fontSize = 13.5.sp,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(top = 6.dp)
              )
            }
          }
        }

        items(filtered) { b ->
          Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier
              .fillMaxWidth()
              .clickable { viewModel.openBookingDetails(b) }
              .testTag("partner_job_card_${b.id}")
          ) {
            Column(modifier = Modifier.padding(14.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Text(b.bookingNumber, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                StatusBadge(status = b.status)
              }
              val linkedJobCard = allJobCards.find { it.bookingId == b.id || it.vehicleRegNumber == b.vehicle.regNumber }
              val linkedEstimate = linkedJobCard?.let { jc -> allEstimates.find { it.jobCardId == jc.id } }

              Spacer(modifier = Modifier.height(6.dp))
              Text("Customer: ${b.customerName} • ${b.customerPhone}", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
              Text("Vehicle: ${b.vehicle.make} ${b.vehicle.model} (${b.vehicle.regNumber})", fontSize = 12.sp, color = AutomotiveGray)
              Text("Services: ${b.services.joinToString { it.name }}", fontSize = 12.sp, fontWeight = FontWeight.Medium)

              if (linkedJobCard != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  Surface(shape = RoundedCornerShape(4.dp), color = StatusOrangeBg) {
                    Text(
                      text = "JC: ${linkedJobCard.stage.displayName}",
                      fontSize = 11.sp,
                      fontWeight = FontWeight.Bold,
                      color = StatusOrange,
                      modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                  }
                  if (linkedEstimate != null) {
                    Surface(shape = RoundedCornerShape(4.dp), color = StatusBlueBg) {
                      Text(
                        text = "Estimate: ${linkedEstimate.status.displayName}",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = StatusBlue,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                      )
                    }
                  }
                }
              }

              val techDisplay = linkedJobCard?.assignedTechnician?.ifBlank { null } ?: b.technicianName
              if (!techDisplay.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(3.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Icon(Icons.Default.Engineering, contentDescription = null, tint = StatusBlue, modifier = Modifier.size(13.dp))
                  Spacer(modifier = Modifier.width(4.dp))
                  Text("Technician: $techDisplay", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = StatusBlue)
                }
              }

              Spacer(modifier = Modifier.height(8.dp))
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
              ) {
                if (linkedJobCard == null) {
                  Button(
                    onClick = {
                      val created = viewModel.createJobCardFromBooking(b)
                      selectedJobCardDetailId = created.id
                    },
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = NandhiRed),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier.weight(1f).testTag("partner_create_job_card_${b.id}")
                  ) {
                    Icon(Icons.Default.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("+ Create Job Card", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, softWrap = false)
                  }
                } else {
                  OutlinedButton(
                    onClick = { selectedJobCardDetailId = linkedJobCard.id },
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = NandhiRed),
                    border = androidx.compose.foundation.BorderStroke(1.dp, NandhiRed.copy(alpha = 0.5f)),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier.weight(1f).testTag("partner_view_job_card_${b.id}")
                  ) {
                    Icon(Icons.Default.Assignment, contentDescription = null, tint = NandhiRed, modifier = Modifier.size(13.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Job Card (${linkedJobCard.jobCardNumber})", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = NandhiRed, maxLines = 1, softWrap = false)
                  }
                }

                Button(
                  onClick = {
                    val statusUpdateMsg = """
🚗 *${b.workshopName.uppercase()}*
📋 *SERVICE UPDATE: BOOKING #${b.bookingNumber}*
=================================
*Vehicle:* ${b.vehicle.make} ${b.vehicle.model} (${b.vehicle.regNumber})
*Current Stage:* ${b.status.display}
${if (!b.technicianName.isNullOrBlank()) "🔧 *Technician:* ${b.technicianName}\n" else ""}*Total Amount:* ₹${b.totalAmount}
*Services:*
${b.services.joinToString("\n") { "• ${it.name} - ₹${it.effectivePrice}" }}

_Official NandhiApp Job Card PDF attached. Track live or contact ${b.workshopPhone}._
                    """.trimIndent()
                    com.example.util.JobCardPdfGenerator.shareJobCardPdfViaWhatsApp(
                      context = context,
                      booking = b,
                      workshop = workshop,
                      jobCard = linkedJobCard,
                      payload = com.example.util.JobCardPdfGenerator.buildPayload(b, linkedJobCard),
                      whatsappMessageText = statusUpdateMsg
                    )
                  },
                  colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF25D366),
                    contentColor = Color.White
                  ),
                  shape = RoundedCornerShape(8.dp),
                  contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                  modifier = Modifier.weight(1f).testTag("partner_send_wa_${b.id}")
                ) {
                  Icon(Icons.Default.PictureAsPdf, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
                  Spacer(modifier = Modifier.width(4.dp))
                  Text("PDF + WA", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                }
              }

              Spacer(modifier = Modifier.height(10.dp))
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Text("Slot: ${b.scheduledDate} (${b.scheduledTimeSlot})", fontSize = 11.sp, color = AutomotiveGray)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  if (b.isPaid) {
                    Surface(shape = RoundedCornerShape(6.dp), color = StatusGreenBg) {
                      Text(
                        text = "PAID",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = StatusGreen,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                      )
                    }
                  }
                  Text("₹${b.totalAmount}", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = StatusBlue)
                }
              }

              if (com.example.util.InvoicePdfGenerator.isInvoiceReady(b)) {
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                  shape = RoundedCornerShape(10.dp),
                  color = StatusGreenBg.copy(alpha = 0.7f),
                  modifier = Modifier.fillMaxWidth().testTag("partner_invoice_ready_strip_${b.id}")
                ) {
                  Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                  ) {
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                      Icon(Icons.Default.Verified, contentDescription = null, tint = StatusGreen, modifier = Modifier.size(15.dp))
                      Text(
                        text = "Service & Payment Completed • Invoice PDF Ready",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = StatusGreen
                      )
                    }
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                      OutlinedButton(
                        onClick = {
                          val inv = com.example.util.InvoicePdfGenerator.buildInvoiceForBooking(b, workshop, linkedJobCard)
                          viewModel.openBookingDetails(b)
                          viewModel.openInvoiceDialog(inv)
                        },
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = AutomotiveBlack),
                        border = androidx.compose.foundation.BorderStroke(1.dp, AutomotiveBlack.copy(alpha = 0.35f)),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = 40.dp).testTag("partner_view_invoice_${b.id}")
                      ) {
                        Icon(Icons.Default.Receipt, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Tax Invoice", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                      }

                      Button(
                        onClick = {
                          com.example.util.InvoicePdfGenerator.shareBookingInvoicePdfViaWhatsApp(
                            context = context,
                            booking = b,
                            workshop = workshop,
                            jobCard = linkedJobCard
                          )
                        },
                        colors = ButtonDefaults.buttonColors(
                          containerColor = Color(0xFF25D366),
                          contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier.weight(1.25f).defaultMinSize(minHeight = 40.dp).testTag("partner_send_invoice_wa_${b.id}")
                      ) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Invoice PDF + WA", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                      }
                    }
                  }
                }
              }

              if (b.status == BookingStatus.READY_FOR_PICKUP && !b.isPaid) {
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                  shape = RoundedCornerShape(8.dp),
                  color = Color(0xFFFEF3C7),
                  modifier = Modifier.fillMaxWidth().testTag("partner_delivery_locked_badge_${b.id}")
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    Icon(Icons.Default.Lock, contentDescription = null, tint = Color(0xFFD97706), modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                      "Payment Pending — Delivery Locked until customer pays ₹${b.totalAmount}",
                      fontSize = 11.sp,
                      fontWeight = FontWeight.Bold,
                      color = Color(0xFF92400E)
                    )
                  }
                }
              }

              // Status Toggle Actions (PREVIOUS STATUS & ADVANCE STATUS)
              val canRevert = (b.status != BookingStatus.REQUESTED && b.status != BookingStatus.CANCELLED)
              val canAdvance = (b.status != BookingStatus.DELIVERED && b.status != BookingStatus.CANCELLED)

              val nextLabel = when (b.status) {
                BookingStatus.REQUESTED -> "Accept"
                BookingStatus.ACCEPTED -> "Receive"
                BookingStatus.VEHICLE_RECEIVED -> "Start"
                BookingStatus.SERVICE_STARTED -> "Complete"
                BookingStatus.SERVICE_COMPLETED -> "Ready"
                BookingStatus.READY_FOR_PICKUP -> if (b.isPaid) "Deliver" else "Awaiting Pay"
                else -> ""
              }

              val prevTarget = when (b.status) {
                BookingStatus.ACCEPTED -> "Requested"
                BookingStatus.VEHICLE_RECEIVED -> "Accepted"
                BookingStatus.SERVICE_STARTED -> "Received"
                BookingStatus.SERVICE_COMPLETED -> "Started"
                BookingStatus.READY_FOR_PICKUP -> "Completed"
                BookingStatus.DELIVERED -> "Ready"
                else -> null
              }

              if (canRevert || canAdvance) {
                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = AutomotiveBorder.copy(alpha = 0.5f))
                Spacer(modifier = Modifier.height(8.dp))

                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  // Toggle to Previous
                  if (canRevert && prevTarget != null) {
                    OutlinedButton(
                      onClick = { viewModel.revertBookingStatusById(b.id) },
                      colors = ButtonDefaults.outlinedButtonColors(contentColor = NandhiRed),
                      border = androidx.compose.foundation.BorderStroke(1.dp, NandhiRed.copy(alpha = 0.6f)),
                      shape = RoundedCornerShape(8.dp),
                      contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                      modifier = Modifier.testTag("partner_revert_status_${b.id}")
                    ) {
                      Icon(Icons.Default.ArrowBack, contentDescription = null, tint = NandhiRed, modifier = Modifier.size(12.dp))
                      Spacer(modifier = Modifier.width(4.dp))
                      Text("Prev: $prevTarget", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = NandhiRed, maxLines = 1, softWrap = false)
                    }
                  } else {
                    Spacer(modifier = Modifier.width(4.dp))
                  }

                  // Advance Status
                  if (canAdvance && nextLabel.isNotBlank()) {
                    val receiveGateLocked = b.status == BookingStatus.ACCEPTED &&
                      !viewModel.isJobCardCompletedAndSaved(b.id)
                    Button(
                      onClick = {
                        if (b.status == BookingStatus.REQUESTED) {
                          viewModel.openBookingDetails(b)
                        } else if (receiveGateLocked) {
                          viewModel.requestOpenJobCardForBooking(b.id)
                          viewModel.openBookingDetails(b)
                        } else {
                          viewModel.openBookingDetails(b)
                          viewModel.tryAdvanceBookingFromWorkshop(b.id, b.serviceAdvisor, b.technicianName)
                        }
                      },
                      enabled = !(b.status == BookingStatus.READY_FOR_PICKUP && !b.isPaid),
                      colors = ButtonDefaults.buttonColors(
                        containerColor = if (receiveGateLocked) StatusOrange else StatusGreen,
                        contentColor = Color.White
                      ),
                      shape = RoundedCornerShape(8.dp),
                      contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                      modifier = Modifier.testTag("partner_advance_status_${b.id}")
                    ) {
                      Text(
                        if (receiveGateLocked) "Job Card -> Receive" else "Next: $nextLabel",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        softWrap = false
                      )
                      Spacer(modifier = Modifier.width(4.dp))
                      Icon(Icons.Default.ArrowForward, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
                    }
                  }
                }
                if (b.status != BookingStatus.DELIVERED && b.status != BookingStatus.CANCELLED) {
                  Spacer(modifier = Modifier.height(6.dp))
                  OutlinedButton(
                    onClick = {
                      cancelRemarksInput = ""
                      cancellingBooking = b
                    },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = NandhiRed),
                    border = androidx.compose.foundation.BorderStroke(1.dp, NandhiRed.copy(alpha = 0.4f)),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier.fillMaxWidth().testTag("partner_cancel_booking_${b.id}")
                  ) {
                    Icon(Icons.Default.Close, contentDescription = null, tint = NandhiRed, modifier = Modifier.size(13.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Cancel Booking", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = NandhiRed)
                  }
                }
              }
            }
          }
        }
      }
    }
  }

  cancellingBooking?.let { b ->
    AlertDialog(
      onDismissRequest = { cancellingBooking = null },
      title = {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Default.WarningAmber, contentDescription = null, tint = NandhiRed)
          Spacer(modifier = Modifier.width(8.dp))
          Text("Cancel Booking #${b.bookingNumber}?", fontWeight = FontWeight.Bold)
        }
      },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.imePadding()) {
          Text(
            "Enter cancellation remarks for ${b.customerName}. You can revert within 4 seconds after confirming.",
            fontSize = 12.5.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
          OutlinedTextField(
            value = cancelRemarksInput,
            onValueChange = { cancelRemarksInput = it },
            label = { Text("Cancellation Remarks *") },
            placeholder = { Text("e.g., Customer rescheduled / Bay unavailable") },
            minLines = 2,
            modifier = Modifier.fillMaxWidth().testTag("partner_cancel_remarks_input")
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            viewModel.cancelBookingWithRemarks(b.id, cancelRemarksInput.trim())
            cancellingBooking = null
          },
          enabled = cancelRemarksInput.isNotBlank(),
          colors = ButtonDefaults.buttonColors(containerColor = NandhiRed),
          modifier = Modifier.testTag("partner_confirm_cancel_btn")
        ) {
          Text("Confirm Cancel", color = Color.White, fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = { cancellingBooking = null }) { Text("Keep Booking") }
      }
    )
  }

  selectedJobCardDetailId?.let { jcId ->
    JobCardDetailDialog(
      jobCardId = jcId,
      viewModel = viewModel,
      onDismiss = { selectedJobCardDetailId = null }
    )
  }
}
