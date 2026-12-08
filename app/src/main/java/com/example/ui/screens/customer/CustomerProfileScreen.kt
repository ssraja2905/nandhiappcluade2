package com.example.ui.screens.customer

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.UserRole
import com.example.ui.components.ChangePasswordDialog
import com.example.ui.components.NandhiLogoBadge
import com.example.ui.components.PushNotificationSettingsDialog
import com.example.ui.theme.*
import com.example.ui.viewmodel.NandhiViewModel
import com.example.ui.viewmodel.Screen

@Composable
fun CustomerProfileScreen(
  viewModel: NandhiViewModel,
  modifier: Modifier = Modifier
) {
  BackHandler {
    viewModel.navigateTo(Screen.CustomerHome)
  }

  val context = LocalContext.current

  val authSession by viewModel.authSession.collectAsState()
  val vehicles by viewModel.vehicles.collectAsState()
  val currentUser = authSession.currentUser

  var showEditProfileDialog by remember { mutableStateOf(false) }
  var showChangePasswordDialog by remember { mutableStateOf(false) }
  var showPushSettingsDialog by remember { mutableStateOf(false) }
  var showDeleteAccountDialog by remember { mutableStateOf(false) }
  var profileStatusMessage by remember { mutableStateOf<String?>(null) }
  val displayName = currentUser?.name?.ifBlank { "Customer" } ?: "Customer"
  val displayPhone = currentUser?.phone.orEmpty()
  val displayEmail = currentUser?.email.orEmpty()

  if (showEditProfileDialog) {
    var tempName by remember(showEditProfileDialog, displayName) { mutableStateOf(displayName) }
    var tempPhone by remember(showEditProfileDialog, displayPhone) { mutableStateOf(displayPhone) }
    var tempEmail by remember(showEditProfileDialog, displayEmail) { mutableStateOf(displayEmail) }
    var editError by remember { mutableStateOf<String?>(null) }
    var isSavingProfile by remember { mutableStateOf(false) }

    AlertDialog(
      onDismissRequest = { if (!isSavingProfile) showEditProfileDialog = false },
      confirmButton = {
        Button(
          onClick = {
            if (tempName.isBlank()) {
              editError = "Full name is required"
              return@Button
            }
            if (tempPhone.isBlank() || tempEmail.isBlank()) {
              editError = "Mobile number and email ID are required"
              return@Button
            }
            isSavingProfile = true
            editError = null
            viewModel.updateCustomerProfile(
              name = tempName.trim(),
              phone = tempPhone.trim(),
              email = tempEmail.trim()
            ) { result ->
              isSavingProfile = false
              if (result.isSuccess) {
                profileStatusMessage = "Profile saved & synced with workshops"
                showEditProfileDialog = false
              } else {
                editError = result.exceptionOrNull()?.message ?: "Failed to save profile"
              }
            }
          },
          enabled = !isSavingProfile,
          colors = ButtonDefaults.buttonColors(containerColor = NandhiRed),
          modifier = Modifier.testTag("save_profile_dialog_button")
        ) {
          Text(if (isSavingProfile) "Saving..." else "Save Changes")
        }
      },
      dismissButton = {
        TextButton(
          onClick = { showEditProfileDialog = false },
          enabled = !isSavingProfile
        ) {
          Text("Cancel")
        }
      },
      title = {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Default.Edit, contentDescription = null, tint = NandhiRed, modifier = Modifier.size(20.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text("Edit Profile Details", fontWeight = FontWeight.Bold)
        }
      },
      text = {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .imePadding(),
          verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          OutlinedTextField(
            value = tempName,
            onValueChange = { tempName = it; editError = null },
            label = { Text("Full Name") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("edit_profile_name_input")
          )
          OutlinedTextField(
            value = tempPhone,
            onValueChange = { tempPhone = it; editError = null },
            label = { Text("Mobile Number") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("edit_profile_phone_input")
          )
          OutlinedTextField(
            value = tempEmail,
            onValueChange = { tempEmail = it; editError = null },
            label = { Text("Email Address") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("edit_profile_email_input")
          )
          if (editError != null) {
            Text(editError!!, color = NandhiRed, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
          }
        }
      }
    )
  }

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
          IconButton(onClick = { viewModel.navigateTo(Screen.CustomerHome) }) {
            Icon(Icons.Default.ArrowBack, contentDescription = "Back")
          }
          Text(
            "Account & Profile",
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
      // 1. User Header
      item {
        Card(
          shape = RoundedCornerShape(16.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            Box(
              modifier = Modifier
                .size(54.dp)
                .clip(CircleShape)
                .background(AutomotiveBlack),
              contentAlignment = Alignment.Center
            ) {
              Text(
                displayName.split(" ").mapNotNull { it.firstOrNull()?.toString() }.take(2).joinToString("").ifEmpty { "NC" },
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp
              )
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(displayName, fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.testTag("customer_profile_name_text"))
              Text(displayPhone.ifBlank { "No phone number added" }, fontSize = 13.sp, color = AutomotiveGray, modifier = Modifier.testTag("customer_profile_phone_text"))
              if (displayEmail.isNotBlank()) {
                Text(displayEmail, fontSize = 12.sp, color = AutomotiveGray, modifier = Modifier.testTag("customer_profile_email_text"))
              }
              if (profileStatusMessage != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(profileStatusMessage!!, fontSize = 11.sp, color = StatusGreen, fontWeight = FontWeight.SemiBold)
              }
            }

            // High Contrast, Accessible Edit Profile Pencil Icon Button (48dp touch target)
            IconButton(
              onClick = { showEditProfileDialog = true },
              modifier = Modifier
                .size(48.dp)
                .testTag("edit_profile_icon_button")
            ) {
              Surface(
                shape = CircleShape,
                color = if (viewModel.isDarkMode.collectAsState().value) Color(0xFF26282E) else Color(0xFFF1F5F9),
                border = BorderStroke(1.5.dp, NandhiRed),
                modifier = Modifier.size(38.dp)
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(
                    imageVector = Icons.Default.Edit,
                    contentDescription = "Edit Profile",
                    tint = NandhiRed,
                    modifier = Modifier.size(20.dp)
                  )
                }
              }
            }
          }
        }
      }

      // 2. Account Security & Partner Onboarding
      item {
        Card(
          shape = RoundedCornerShape(16.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Text("Account & Security", fontWeight = FontWeight.Bold, fontSize = 14.sp)
              Surface(shape = RoundedCornerShape(6.dp), color = StatusGreenBg) {
                Text("VERIFIED CUSTOMER", color = StatusGreen, fontWeight = FontWeight.Bold, fontSize = 9.5.sp, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
              }
            }

            Text(
              "You are logged in as a Customer. To manage a workshop or review platform requests, please log in with your authorized Workshop Partner or Admin credentials.",
              fontSize = 11.5.sp,
              color = AutomotiveGray
            )

            val isBiometricEnabled by viewModel.isBiometricEnabled.collectAsState()

            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                  Icons.Default.Fingerprint,
                  contentDescription = null,
                  tint = NandhiRed,
                  modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                  Text("Biometric App Lock", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                  Text("Fingerprint / Face ID verification", fontSize = 11.sp, color = AutomotiveGray)
                }
              }
              Switch(
                checked = isBiometricEnabled,
                onCheckedChange = { enabled ->
                  if (enabled) {
                    val act = context as? com.example.MainActivity
                    act?.authenticateWithBiometrics(
                      title = "Enable Biometric Lock",
                      subtitle = "Confirm your fingerprint or face to lock NandhiApp",
                      onSuccess = {
                        viewModel.setBiometricEnabled(true)
                        act.showToast("Biometric app lock enabled")
                      },
                      onError = { err ->
                        act.showToast("Biometric verification failed: $err")
                      }
                    ) ?: viewModel.setBiometricEnabled(true)
                  } else {
                    viewModel.setBiometricEnabled(false)
                  }
                },
                modifier = Modifier.testTag("biometric_app_lock_switch")
              )
            }

            Spacer(modifier = Modifier.height(4.dp))

            OutlinedButton(
              onClick = { showChangePasswordDialog = true },
              shape = RoundedCornerShape(10.dp),
              modifier = Modifier.fillMaxWidth().testTag("customer_change_password_button")
            ) {
              Icon(Icons.Default.LockReset, contentDescription = null, tint = NandhiRed, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Change Login Password", fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, softWrap = false)
            }

            Button(
              onClick = { viewModel.logout() },
              colors = ButtonDefaults.buttonColors(
                containerColor = AutomotiveBlack,
                contentColor = Color.White
              ),
              shape = RoundedCornerShape(10.dp),
              modifier = Modifier.fillMaxWidth().testTag("customer_logout_button")
            ) {
              Icon(Icons.Default.Logout, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Log Out of Account", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color.White, maxLines = 1, softWrap = false)
            }
          }
        }
      }

      // 3. Navigation List
      item {
        Card(
          shape = RoundedCornerShape(16.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column {
            val vehicleCountLabel = "${vehicles.size} Registered vehicle${if (vehicles.size == 1) "" else "s"}"
            ProfileMenuItem(Icons.Default.DirectionsCar, "My Vehicle Garage", vehicleCountLabel) {
              viewModel.navigateTo(Screen.Garage)
            }
            HorizontalDivider()
            ProfileMenuItem(Icons.Default.ReceiptLong, "Service Bookings & Invoices", "Active & past history") {
              viewModel.navigateTo(Screen.BookingsList)
            }
            HorizontalDivider()
            ProfileMenuItem(Icons.Default.ShoppingBag, "My Shop Orders", "Track parts, GST invoices & returns") {
              viewModel.navigateTo(Screen.ShopOrders)
            }
            HorizontalDivider()
            ProfileMenuItem(Icons.Default.Storefront, "Nandhi Auto Store", "Browse spares, oils & accessories") {
              viewModel.navigateTo(Screen.ShopHome)
            }
            HorizontalDivider()
            ProfileMenuItem(Icons.Default.NotificationsActive, "Maintenance Reminders", "Oil, alignment & insurance alerts") {
              viewModel.navigateTo(Screen.MaintenanceReminders)
            }
            HorizontalDivider()
            ProfileMenuItem(Icons.Default.CardGiftcard, "Rewards & Scratch Cards", "Nandhi Wallet & coupons") {
              viewModel.navigateTo(Screen.OffersRewards)
            }
            HorizontalDivider()
            ProfileMenuItem(Icons.Default.Notifications, "Push Alerts & Live Tracking", "Updates, booking status & live widget") {
              showPushSettingsDialog = true
            }
          }
        }
      }

      // 4. Contact, Privacy & Account Compliance (Play Store & App Store Ready)
      item {
        Card(
          shape = RoundedCornerShape(16.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Official Contact, Privacy & Security", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text("Operating Organization: Kenvira", fontSize = 12.sp, color = AutomotiveGray)

            Row(
              modifier = Modifier
                .fillMaxWidth()
                .clickable {
                  val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:7708044044"))
                  runCatching { context.startActivity(intent) }
                }
                .padding(vertical = 4.dp),
              verticalAlignment = Alignment.CenterVertically
            ) {
              Icon(Icons.Default.Phone, contentDescription = null, tint = NandhiRed, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(10.dp))
              Column {
                Text("Phone Helpline", fontSize = 11.sp, color = AutomotiveGray)
                Text("77080 44044", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = NandhiRed)
              }
            }

            Row(
              modifier = Modifier
                .fillMaxWidth()
                .clickable {
                  val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.nandhiapp.co.in"))
                  runCatching { context.startActivity(intent) }
                }
                .padding(vertical = 4.dp),
              verticalAlignment = Alignment.CenterVertically
            ) {
              Icon(Icons.Default.Language, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(10.dp))
              Column {
                Text("Official Website (HTTPS)", fontSize = 11.sp, color = AutomotiveGray)
                Text("https://www.nandhiapp.co.in", fontWeight = FontWeight.Bold, fontSize = 13.sp)
              }
            }

            Row(
              modifier = Modifier
                .fillMaxWidth()
                .clickable {
                  val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.nandhiapp.co.in/privacy"))
                  runCatching { context.startActivity(intent) }
                }
                .padding(vertical = 4.dp)
                .testTag("privacy_policy_row"),
              verticalAlignment = Alignment.CenterVertically
            ) {
              Icon(Icons.Default.VerifiedUser, contentDescription = "Privacy Policy", tint = StatusGreen, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(10.dp))
              Column {
                Text("Privacy Policy & Data Safety", fontSize = 11.sp, color = AutomotiveGray)
                Text("View NandhiApp Privacy Policy", fontWeight = FontWeight.Bold, fontSize = 13.sp)
              }
            }

            Row(
              modifier = Modifier
                .fillMaxWidth()
                .clickable {
                  val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.nandhiapp.co.in/delete-account"))
                  runCatching { context.startActivity(intent) }
                }
                .padding(vertical = 4.dp),
              verticalAlignment = Alignment.CenterVertically
            ) {
              Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = StatusGreen, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(10.dp))
              Column {
                Text("Account & Data Deletion", fontSize = 11.sp, color = AutomotiveGray)
                Text("How to delete your account and data", fontWeight = FontWeight.Bold, fontSize = 13.sp)
              }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

            OutlinedButton(
              onClick = { showDeleteAccountDialog = true },
              colors = ButtonDefaults.outlinedButtonColors(contentColor = NandhiRed),
              modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("delete_account_button")
            ) {
              Icon(Icons.Default.DeleteForever, contentDescription = "Delete Account", modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(8.dp))
              Text("Delete My Account", fontWeight = FontWeight.Bold)
            }
          }
        }
      }

      // 5. App Version Footer
      item {
        Column(
          modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
          horizontalAlignment = Alignment.CenterHorizontally
        ) {
          val isDark = viewModel.isDarkMode.collectAsState().value
          NandhiLogoBadge(size = 36.dp, showText = true, isDarkBackground = isDark)
          Spacer(modifier = Modifier.height(4.dp))
          Text("Version 2.0.0 (Store-Ready Release)", fontSize = 11.sp, color = AutomotiveGray)
          Text("Built for Android & iOS • Powered by Kenvira", fontSize = 10.sp, color = AutomotiveGray)
        }
      }
    }

    if (showPushSettingsDialog) {
      PushNotificationSettingsDialog(onDismiss = { showPushSettingsDialog = false })
    }

    if (showChangePasswordDialog) {
      ChangePasswordDialog(
        onDismiss = { showChangePasswordDialog = false },
        onSubmit = { curPass, newPass, onDone ->
          viewModel.changePassword(curPass, newPass, onDone)
        }
      )
    }

    if (showDeleteAccountDialog) {
      AlertDialog(
        onDismissRequest = { showDeleteAccountDialog = false },
        title = { Text("Delete NandhiApp Account?", fontWeight = FontWeight.Bold) },
        text = {
          Text(
            "This permanently deletes your NandhiApp account and personal data (profile, garage, reminders, wallet and saved addresses). Past service and order records are kept without your personal details for tax and warranty purposes. This cannot be undone.",
            fontSize = 13.sp
          )
        },
        confirmButton = {
          Button(
            onClick = {
              showDeleteAccountDialog = false
              com.example.service.NandhiFirebaseMessagingService.clearLiveTrackingNotification(context)
              viewModel.deleteAccount { error ->
                if (error != null) profileStatusMessage = error
              }
            },
            colors = ButtonDefaults.buttonColors(containerColor = NandhiRed)
          ) {
            Text("Delete My Account")
          }
        },
        dismissButton = {
          TextButton(onClick = { showDeleteAccountDialog = false }) {
            Text("Cancel")
          }
        }
      )
    }
  }
}

@Composable
private fun ProfileMenuItem(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  title: String,
  subtitle: String,
  onClick: () -> Unit
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clickable { onClick() }
      .padding(16.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween
  ) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Icon(icon, contentDescription = null, tint = NandhiRed, modifier = Modifier.size(22.dp))
      Spacer(modifier = Modifier.width(14.dp))
      Column {
        Text(title, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        Text(subtitle, fontSize = 12.sp, color = AutomotiveGray)
      }
    }
    Icon(Icons.Default.ChevronRight, contentDescription = null, tint = AutomotiveGray)
  }
}
