package com.example.ui.screens.customer

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.example.data.model.Booking
import com.example.data.model.BookingStatus
import com.example.ui.components.StatusBadge
import com.example.ui.theme.*
import com.example.ui.viewmodel.NandhiViewModel
import com.example.ui.viewmodel.Screen

@Composable
fun CustomerBookingsListScreen(
  viewModel: NandhiViewModel,
  modifier: Modifier = Modifier
) {
  BackHandler {
    viewModel.navigateTo(Screen.CustomerHome)
  }

  val bookings by viewModel.bookings.collectAsState()
  var tabIndex by remember { mutableStateOf(0) }

  val activeList = bookings.filter { it.status != BookingStatus.DELIVERED && it.status != BookingStatus.CANCELLED }
  val historyList = bookings.filter { it.status == BookingStatus.DELIVERED || it.status == BookingStatus.CANCELLED }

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
            IconButton(onClick = { viewModel.navigateTo(Screen.CustomerHome) }) {
              Icon(Icons.Default.ArrowBack, contentDescription = "Back")
            }
            Text(
              "My Service Appointments",
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontSize = 18.sp)
            )
          }

          TabRow(
            selectedTabIndex = tabIndex,
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = NandhiRed
          ) {
            Tab(
              selected = tabIndex == 0,
              onClick = { tabIndex = 0 },
              text = { Text("Active (${activeList.size})", fontWeight = FontWeight.Bold) }
            )
            Tab(
              selected = tabIndex == 1,
              onClick = { tabIndex = 1 },
              text = { Text("Past History (${historyList.size})", fontWeight = FontWeight.Bold) }
            )
          }
        }
      }
    }
  ) { innerPadding ->
    val currentDisplayList = if (tabIndex == 0) activeList else historyList

    if (currentDisplayList.isEmpty()) {
      Box(
        modifier = modifier
          .fillMaxSize()
          .padding(innerPadding),
        contentAlignment = Alignment.Center
      ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          Icon(Icons.Default.EventNote, contentDescription = null, tint = AutomotiveGray, modifier = Modifier.size(56.dp))
          Spacer(modifier = Modifier.height(10.dp))
          Text(if (tabIndex == 0) "No active service bookings" else "No past service records", fontWeight = FontWeight.Bold)
          Spacer(modifier = Modifier.height(6.dp))
          Button(
            onClick = { viewModel.navigateTo(Screen.WorkshopExplore) },
            colors = ButtonDefaults.buttonColors(
              containerColor = NandhiRed,
              contentColor = Color.White
            ),
            shape = RoundedCornerShape(10.dp),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
          ) {
            Text("Book a Service", color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
          }
        }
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
        items(currentDisplayList) { b ->
          BookingCardItem(
            booking = b,
            viewModel = viewModel,
            onClick = { viewModel.openBookingDetails(b) },
            onViewInvoice = {
              b.invoice?.let { inv -> viewModel.openInvoiceDialog(inv) }
            }
          )
        }
      }
    }
  }
}

@Composable
private fun BookingCardItem(
  booking: Booking,
  viewModel: NandhiViewModel,
  onClick: () -> Unit,
  onViewInvoice: () -> Unit
) {
  Card(
    shape = RoundedCornerShape(14.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    modifier = Modifier
      .fillMaxWidth()
      .clickable { onClick() }
      .testTag("booking_item_${booking.id}")
  ) {
    Column(modifier = Modifier.padding(14.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text(booking.bookingNumber, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        StatusBadge(status = booking.status)
      }

      Spacer(modifier = Modifier.height(10.dp))
      val ws = viewModel.workshops.collectAsState().value.find { it.id == booking.workshopId }
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        com.example.ui.components.WorkshopLogoBadge(
          logoBase64 = ws?.logoBase64,
          workshopName = booking.workshopName,
          size = 28.dp,
          shape = RoundedCornerShape(6.dp)
        )
        Text(booking.workshopName, fontWeight = FontWeight.Bold, fontSize = 15.sp)
      }
      Spacer(modifier = Modifier.height(2.dp))
      Text("${booking.vehicle.make} ${booking.vehicle.model} • ${booking.services.joinToString { it.name }}", fontSize = 12.sp, color = AutomotiveGray)

      Spacer(modifier = Modifier.height(10.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Column {
          Text("Schedule", fontSize = 10.sp, color = AutomotiveGray)
          Text("${booking.scheduledDate}, ${booking.scheduledTimeSlot.substringBefore(" -")}", fontWeight = FontWeight.SemiBold, fontSize = 11.5.sp)
        }
        Column(horizontalAlignment = Alignment.End) {
          Text("Amount", fontSize = 10.sp, color = AutomotiveGray)
          Text("₹${booking.totalAmount}", fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, color = NandhiRed)
        }
      }

      if (booking.invoice != null) {
        Spacer(modifier = Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
          OutlinedButton(
            onClick = onViewInvoice,
            shape = RoundedCornerShape(8.dp),
            colors = ButtonDefaults.outlinedButtonColors(
              containerColor = MaterialTheme.colorScheme.surface,
              contentColor = MaterialTheme.colorScheme.onSurface
            ),
            border = androidx.compose.foundation.BorderStroke(1.dp, AutomotiveBorder),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
          ) {
            Icon(Icons.Default.Receipt, contentDescription = null, modifier = Modifier.size(12.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Tax Invoice", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
          }
        }
      }
    }
  }
}
