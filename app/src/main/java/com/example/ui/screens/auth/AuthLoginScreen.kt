package com.example.ui.screens.auth

import android.app.Activity
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.R
import com.example.data.model.UserRole
import com.example.ui.components.NandhiAppleSignInButton
import com.example.ui.components.NandhiGoogleSignInButton
import com.example.ui.theme.*
import com.example.ui.viewmodel.NandhiViewModel
import com.example.util.ValidationUtils

@Composable
fun AuthLoginScreen(
  viewModel: NandhiViewModel,
  modifier: Modifier = Modifier
) {
  val context = LocalContext.current
  val activity = context as? Activity

  // Login Mode: "Phone OTP (SMS)" vs "Email Login"
  var authMode by remember { mutableStateOf("Phone OTP (SMS)") }
  var isSignUp by remember { mutableStateOf(false) }
  var selectedRole by remember { mutableStateOf(UserRole.CUSTOMER) }
  // Admin sign-in is not advertised publicly: long-press "Select Access Role" to reveal it in release builds.
  var adminChipUnlocked by remember { mutableStateOf(BuildConfig.DEBUG) }

  // Phone OTP States
  var phoneInput by remember { mutableStateOf("") }
  var enteredOtp by remember { mutableStateOf("") }
  val phoneAuthCodeSent by viewModel.phoneAuthCodeSent.collectAsState()
  val phoneCountdownSeconds by viewModel.phoneCountdownSeconds.collectAsState()
  val phoneStatusMsg by viewModel.phoneAuthStatusMessage.collectAsState()

  // 1-to-1 Identity Binding States
  val pendingGoogleUser by viewModel.pendingGoogleUser.collectAsState()
  val requirePhoneOtpBinding by viewModel.requirePhoneOtpBinding.collectAsState()
  val pendingPhoneForGoogleLinking by viewModel.pendingPhoneForGoogleLinking.collectAsState()
  val requireGoogleLinking by viewModel.requireGoogleLinking.collectAsState()

  LaunchedEffect(requirePhoneOtpBinding) {
    if (requirePhoneOtpBinding) {
      authMode = "Phone OTP (SMS)"
    }
  }

  // Email / Password inputs
  var fullName by remember { mutableStateOf("") }
  var emailInput by remember { mutableStateOf("") }
  var passwordInput by remember { mutableStateOf("") }
  var passwordVisible by remember { mutableStateOf(false) }
  var phoneContact by remember { mutableStateOf("") }

  // Workshop-specific Sign Up inputs
  var workshopName by remember { mutableStateOf("") }
  var ownerName by remember { mutableStateOf("") }

  var errorMessage by remember { mutableStateOf<String?>(null) }
  var showForgotPasswordDialog by remember { mutableStateOf(false) }

  val authLoading by viewModel.authLoading.collectAsState()
  val authError by viewModel.authError.collectAsState()
  val pendingWorkshopRegistration by viewModel.pendingWorkshopRegistration.collectAsState()
  val clipboardManager = LocalClipboardManager.current

  val focusManager = LocalFocusManager.current
  val scrollState = rememberScrollState()

  Box(
    modifier = modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background)
      .pointerInput(Unit) {
        detectTapGestures(onTap = { focusManager.clearFocus() })
      }
  ) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .imePadding()
        .verticalScroll(scrollState)
        .statusBarsPadding()
        .navigationBarsPadding()
        .padding(horizontal = 24.dp, vertical = 16.dp),
      horizontalAlignment = Alignment.CenterHorizontally
    ) {
      // Top Row with Theme Toggle
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically
      ) {
        val isDark = viewModel.isDarkMode.collectAsState().value
        IconButton(
          onClick = { viewModel.toggleTheme() },
          modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(if (isDark) Color(0xFF26282E) else Color(0xFFE2E8F0))
            .testTag("auth_theme_toggle_button")
        ) {
          Icon(
            imageVector = if (isDark) Icons.Default.LightMode else Icons.Default.DarkMode,
            contentDescription = if (isDark) "Switch to Bright Mode" else "Switch to Dark Mode",
            tint = if (isDark) Color(0xFFFFD54F) else Color(0xFF1E293B),
            modifier = Modifier.size(18.dp)
          )
        }
      }

      Spacer(modifier = Modifier.height(4.dp))

      // Brand logo
      Image(
        painter = painterResource(id = R.drawable.nandhi_logo),
        contentDescription = "Official NandhiApp Logo",
        modifier = Modifier
          .size(104.dp)
          .testTag("auth_brand_logo")
      )

      Spacer(modifier = Modifier.height(10.dp))

      // App Title & Taglines
      val isDark = viewModel.isDarkMode.collectAsState().value
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
          text = "Nandhi",
          style = MaterialTheme.typography.headlineMedium.copy(
            fontWeight = FontWeight.Black,
            fontSize = 30.sp,
            letterSpacing = 0.5.sp,
            color = if (isDark) Color(0xFFF8FAFC) else Color(0xFF0F172A)
          )
        )
        Text(
          text = "App",
          style = MaterialTheme.typography.headlineMedium.copy(
            fontWeight = FontWeight.Black,
            fontSize = 30.sp,
            letterSpacing = 0.5.sp,
            color = NandhiRed
          )
        )
      }

      Spacer(modifier = Modifier.height(3.dp))

      Text(
        text = "EVERYTHING AUTOMOTIVE • ONE APP",
        style = MaterialTheme.typography.labelSmall.copy(
          fontWeight = FontWeight.ExtraBold,
          fontSize = 10.sp,
          letterSpacing = 1.2.sp,
          color = if (isDark) Color(0xFFCBD5E1) else AutomotiveGray
        )
      )

      Text(
        text = "DRIVE • CONNECT • GROW",
        style = MaterialTheme.typography.labelSmall.copy(
          fontWeight = FontWeight.Bold,
          fontSize = 9.5.sp,
          letterSpacing = 1.6.sp,
          color = NandhiRed
        ),
        modifier = Modifier.padding(top = 2.dp)
      )

      Spacer(modifier = Modifier.height(18.dp))

      // Auth mode tabs (Phone OTP vs Email)
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth()
      ) {
        Row(modifier = Modifier.padding(4.dp)) {
          Box(
            modifier = Modifier
              .weight(1f)
              .clip(RoundedCornerShape(10.dp))
              .background(if (authMode == "Phone OTP (SMS)") NandhiRed else Color.Transparent)
              .clickable {
                authMode = "Phone OTP (SMS)"
                errorMessage = null
                viewModel.clearAuthError()
              }
              .padding(vertical = 10.dp)
              .testTag("tab_phone_otp"),
            contentAlignment = Alignment.Center
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(
                Icons.Default.PhoneIphone,
                contentDescription = null,
                tint = if (authMode == "Phone OTP (SMS)") Color.White else AutomotiveGray,
                modifier = Modifier.size(15.dp)
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                "Phone OTP (SMS)",
                fontWeight = FontWeight.Bold,
                color = if (authMode == "Phone OTP (SMS)") Color.White else AutomotiveGray,
                fontSize = 12.5.sp
              )
            }
          }

          Box(
            modifier = Modifier
              .weight(1f)
              .clip(RoundedCornerShape(10.dp))
              .background(if (authMode == "Email Login") NandhiRed else Color.Transparent)
              .clickable {
                authMode = "Email Login"
                errorMessage = null
                viewModel.clearAuthError()
              }
              .padding(vertical = 10.dp)
              .testTag("tab_email_login"),
            contentAlignment = Alignment.Center
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(
                Icons.Default.Email,
                contentDescription = null,
                tint = if (authMode == "Email Login") Color.White else AutomotiveGray,
                modifier = Modifier.size(15.dp)
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                "Email Login",
                fontWeight = FontWeight.Bold,
                color = if (authMode == "Email Login") Color.White else AutomotiveGray,
                fontSize = 12.5.sp
              )
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(14.dp))

      // Role selector
      Column(modifier = Modifier.fillMaxWidth()) {
        Text(
          "Select Access Role",
          style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, color = AutomotiveGray),
          modifier = Modifier.pointerInput(Unit) {
            detectTapGestures(onLongPress = { adminChipUnlocked = true })
          }
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          FilterChip(
            selected = selectedRole == UserRole.CUSTOMER,
            onClick = {
              selectedRole = UserRole.CUSTOMER
              errorMessage = null
            },
            label = { Text("Customer", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) },
            leadingIcon = { Icon(Icons.Default.Person, contentDescription = null, modifier = Modifier.size(15.dp)) },
            modifier = Modifier.testTag("role_chip_customer")
          )
          FilterChip(
            selected = selectedRole == UserRole.WORKSHOP_PARTNER,
            onClick = {
              selectedRole = UserRole.WORKSHOP_PARTNER
              errorMessage = null
            },
            label = { Text("Workshop Partner", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) },
            leadingIcon = { Icon(Icons.Default.Build, contentDescription = null, modifier = Modifier.size(15.dp)) },
            modifier = Modifier.testTag("role_chip_workshop")
          )
          if (adminChipUnlocked) FilterChip(
            selected = selectedRole == UserRole.ADMIN,
            onClick = {
              selectedRole = UserRole.ADMIN
              authMode = "Email Login"
              isSignUp = false
              errorMessage = null
            },
            label = { Text("Admin", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) },
            leadingIcon = { Icon(Icons.Default.AdminPanelSettings, contentDescription = null, modifier = Modifier.size(15.dp)) },
            modifier = Modifier.testTag("role_chip_admin")
          )
        }
      }

      if (selectedRole == UserRole.ADMIN) {
        Spacer(modifier = Modifier.height(10.dp))
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = Color(0xFFF3E8FF),
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = Color(0xFF7E22CE), modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              "Restricted Admin Access: Sign in with authorized NandhiApp Admin credentials. Public account creation is disabled.",
              fontSize = 11.sp,
              color = Color(0xFF581C87),
              fontWeight = FontWeight.SemiBold
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(14.dp))

      // Error banner
      val activeError = errorMessage ?: authError
      if (activeError != null) {
        Surface(
          shape = RoundedCornerShape(8.dp),
          color = Color(0xFFFEE2E2),
          modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
        ) {
          Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = NandhiRed, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(activeError, style = MaterialTheme.typography.bodySmall.copy(color = NandhiRed, fontWeight = FontWeight.SemiBold))
          }
        }
      }

      // 1-to-1 Identity Binding Banners
      if (requirePhoneOtpBinding && pendingGoogleUser != null) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = Color(0xFFEFF6FF),
          border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF93C5FD)),
          modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp)
        ) {
          Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = Color(0xFF2563EB), modifier = Modifier.size(20.dp))
              Spacer(modifier = Modifier.width(8.dp))
              Text("Step 2: Link Verified Mobile Number", fontWeight = FontWeight.Bold, color = Color(0xFF1E40AF), fontSize = 13.5.sp)
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
              "Google Account: ${pendingGoogleUser!!.email}\nUnder security rules, each account must be linked to a unique mobile phone. Please enter your mobile number below to receive your OTP verification SMS.",
              fontSize = 12.sp,
              color = Color(0xFF1E3A8A),
              lineHeight = 16.sp
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
              TextButton(
                onClick = { viewModel.cancelBindingFlow() },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
              ) {
                Text("Cancel / Switch Account", fontSize = 12.sp, color = NandhiRed, fontWeight = FontWeight.Bold)
              }
            }
          }
        }
      }

      if (requireGoogleLinking && !pendingPhoneForGoogleLinking.isNullOrBlank()) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = Color(0xFFEFF6FF),
          border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF93C5FD)),
          modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp)
        ) {
          Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = Color(0xFF2563EB), modifier = Modifier.size(20.dp))
              Spacer(modifier = Modifier.width(8.dp))
              Text("Step 2: Connect Google Account", fontWeight = FontWeight.Bold, color = Color(0xFF1E40AF), fontSize = 13.5.sp)
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
              "Mobile Number Verified: $pendingPhoneForGoogleLinking\nPlease tap 'Sign In with Google' below to connect your Google email address. Each mobile number can only be linked to one email address.",
              fontSize = 12.sp,
              color = Color(0xFF1E3A8A),
              lineHeight = 16.sp
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
              TextButton(
                onClick = { viewModel.cancelBindingFlow() },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
              ) {
                Text("Cancel", fontSize = 12.sp, color = NandhiRed, fontWeight = FontWeight.Bold)
              }
            }
          }
        }
      }

      // Active authentication form
      if (authMode == "Phone OTP (SMS)" && selectedRole != UserRole.ADMIN) {
        // Phone OTP flow
        if (!phoneAuthCodeSent) {
          // Live Google Firebase Phone Auth status indicator
          Surface(
            shape = RoundedCornerShape(8.dp),
            color = Color(0xFFDCFCE7),
            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically
            ) {
              Icon(
                Icons.Default.CheckCircle,
                contentDescription = null,
                tint = Color(0xFF16A34A),
                modifier = Modifier.size(16.dp)
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                "Firebase Phone Auth: Google SMS Verification Active",
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = Color(0xFF166534)
              )
            }
          }

          // Mobile number input
          OutlinedTextField(
            value = phoneInput,
            onValueChange = {
              if (it.length <= 10 && it.all { ch -> ch.isDigit() }) {
                phoneInput = it
                errorMessage = null
              }
            },
            label = { Text("10-Digit Mobile Number") },
            placeholder = { Text("9876543210") },
            prefix = { Text("+91 ", fontWeight = FontWeight.Bold, color = NandhiRed) },
            leadingIcon = { Icon(Icons.Default.Phone, contentDescription = null, tint = NandhiRed) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().testTag("phone_number_input")
          )

          Spacer(modifier = Modifier.height(14.dp))

          Button(
            onClick = {
              focusManager.clearFocus()
              val phoneVal = ValidationUtils.validateIndianMobile(phoneInput)
              if (!phoneVal.isValid) {
                errorMessage = phoneVal.errorMessage
                return@Button
              }
              if (activity != null) {
                viewModel.sendPhoneOtp(activity, phoneInput)
              } else {
                errorMessage = "Network connection failure. Please check your internet connection."
              }
            },
            enabled = !authLoading && phoneInput.length == 10,
            colors = ButtonDefaults.buttonColors(containerColor = NandhiRed, contentColor = Color.White),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
              .fillMaxWidth()
              .height(50.dp)
              .testTag("send_otp_button")
          ) {
            if (authLoading) {
              CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
              Spacer(modifier = Modifier.width(10.dp))
              Text(phoneStatusMsg ?: "Sending Verification SMS...", fontWeight = FontWeight.Bold, color = Color.White)
            } else {
              Text("Send OTP via SMS", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 15.sp)
            }
          }
        } else {
          // OTP verification input
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.fillMaxWidth()
          ) {
            Column(modifier = Modifier.padding(14.dp)) {
              Text(
                "We have dispatched an official 6-digit verification code via SMS to: +91$phoneInput",
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                lineHeight = 18.sp
              )
              Spacer(modifier = Modifier.height(8.dp))
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                TextButton(
                  onClick = {
                    viewModel.resetPhoneAuth()
                    enteredOtp = ""
                  },
                  contentPadding = PaddingValues(0.dp)
                ) {
                  Text("Change", color = NandhiRed, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }

                if (phoneCountdownSeconds > 0) {
                  Text(
                    "Resend code in ${phoneCountdownSeconds}s",
                    fontSize = 12.5.sp,
                    color = AutomotiveGray,
                    fontWeight = FontWeight.Medium
                  )
                } else {
                  TextButton(
                    onClick = {
                      if (activity != null) {
                        viewModel.resendPhoneOtp(activity, phoneInput)
                      }
                    },
                    contentPadding = PaddingValues(0.dp)
                  ) {
                    Text("Resend OTP", color = NandhiRed, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                  }
                }
              }
            }
          }

          Spacer(modifier = Modifier.height(12.dp))

          OutlinedTextField(
            value = enteredOtp,
            onValueChange = {
              if (it.length <= 6 && it.all { ch -> ch.isDigit() }) {
                enteredOtp = it
                errorMessage = null
              }
            },
            label = { Text("6-Digit Verification Code") },
            placeholder = { Text("Enter 6-digit code") },
            leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null, tint = StatusGreen) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().testTag("otp_code_input")
          )

          Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = Arrangement.Start
          ) {
            Text(
              "Didn't receive SMS? Verify phone network or wait for resend timer.",
              fontSize = 11.sp,
              color = AutomotiveGray
            )
          }

          Spacer(modifier = Modifier.height(14.dp))

          Button(
            onClick = {
              focusManager.clearFocus()
              if (enteredOtp.length != 6) {
                errorMessage = "Please enter the valid 6-digit OTP received via SMS."
                return@Button
              }
              val name = if (selectedRole == UserRole.WORKSHOP_PARTNER) "Workshop Partner" else "Customer"
              viewModel.verifyPhoneOtp(
                enteredOtp = enteredOtp,
                name = name,
                role = selectedRole,
                workshopName = if (selectedRole == UserRole.WORKSHOP_PARTNER) "Nandhi Auto Care Hub" else null
              )
            },
            enabled = !authLoading && enteredOtp.length == 6,
            colors = ButtonDefaults.buttonColors(containerColor = NandhiRed, contentColor = Color.White),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
              .fillMaxWidth()
              .height(50.dp)
              .testTag("verify_otp_button")
          ) {
            if (authLoading) {
              CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
              Spacer(modifier = Modifier.width(10.dp))
              Text(phoneStatusMsg ?: "Verifying...", fontWeight = FontWeight.Bold, color = Color.White)
            } else {
              Text(
                if (isSignUp) "Verify & Create Account" else "Verify & Sign In",
                fontWeight = FontWeight.Bold,
                color = Color.White,
                fontSize = 15.sp
              )
            }
          }
        }
      } else {
        // Email and password flow
        // Sign Up is hidden for Admin accounts.
        if (selectedRole != UserRole.ADMIN) {
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.fillMaxWidth()
          ) {
            Row(modifier = Modifier.padding(3.dp)) {
              Box(
                modifier = Modifier
                  .weight(1f)
                  .clip(RoundedCornerShape(8.dp))
                  .background(if (!isSignUp) NandhiRed else Color.Transparent)
                  .clickable {
                    isSignUp = false
                    errorMessage = null
                  }
                  .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
              ) {
                Text(
                  "Sign In",
                  fontWeight = FontWeight.Bold,
                  color = if (!isSignUp) Color.White else AutomotiveGray,
                  fontSize = 13.sp
                )
              }
              Box(
                modifier = Modifier
                  .weight(1f)
                  .clip(RoundedCornerShape(8.dp))
                  .background(if (isSignUp) NandhiRed else Color.Transparent)
                  .clickable {
                    isSignUp = true
                    errorMessage = null
                  }
                  .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
              ) {
                Text(
                  "Sign Up",
                  fontWeight = FontWeight.Bold,
                  color = if (isSignUp) Color.White else AutomotiveGray,
                  fontSize = 13.sp
                )
              }
            }
          }
          Spacer(modifier = Modifier.height(14.dp))
        }

        if (isSignUp && selectedRole != UserRole.ADMIN) {
          // Sign Up Form
          if (selectedRole == UserRole.WORKSHOP_PARTNER) {
            OutlinedTextField(
              value = workshopName,
              onValueChange = { workshopName = it; errorMessage = null },
              label = { Text("Workshop / Garage Name") },
              placeholder = { Text("e.g. Apex 3D Wheel Alignment Centre") },
              leadingIcon = { Icon(Icons.Default.HomeRepairService, contentDescription = null, tint = StatusBlue) },
              singleLine = true,
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.fillMaxWidth().testTag("signup_workshop_name")
            )
            Spacer(modifier = Modifier.height(10.dp))
          }

          OutlinedTextField(
            value = fullName,
            onValueChange = { fullName = it; errorMessage = null },
            label = { Text("Full Name") },
            placeholder = { Text("e.g. Raja Prasanna") },
            leadingIcon = { Icon(Icons.Default.Person, contentDescription = null, tint = NandhiRed) },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().testTag("signup_full_name")
          )

          Spacer(modifier = Modifier.height(10.dp))

          OutlinedTextField(
            value = emailInput,
            onValueChange = { emailInput = it; errorMessage = null },
            label = { Text("Email Address") },
            placeholder = { Text("Enter your email") },
            leadingIcon = { Icon(Icons.Default.Email, contentDescription = null, tint = AutomotiveGray) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().testTag("signup_email")
          )

          Spacer(modifier = Modifier.height(10.dp))

          OutlinedTextField(
            value = phoneContact,
            onValueChange = {
              if (it.length <= 10 && it.all { ch -> ch.isDigit() }) {
                phoneContact = it
                errorMessage = null
              }
            },
            label = { Text("Mobile Contact (10 Digits)") },
            placeholder = { Text("9876543210") },
            prefix = { Text("+91 ", fontWeight = FontWeight.Bold, color = NandhiRed) },
            leadingIcon = { Icon(Icons.Default.Phone, contentDescription = null, tint = AutomotiveGray) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Next),
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().testTag("signup_phone")
          )

          Spacer(modifier = Modifier.height(10.dp))

          OutlinedTextField(
            value = passwordInput,
            onValueChange = { passwordInput = it; errorMessage = null },
            label = { Text("Password") },
            leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null, tint = AutomotiveGray) },
            trailingIcon = {
              IconButton(onClick = { passwordVisible = !passwordVisible }) {
                Icon(
                  imageVector = if (passwordVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                  contentDescription = "Toggle password visibility"
                )
              }
            },
            visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().testTag("signup_password")
          )

          Spacer(modifier = Modifier.height(14.dp))

          Button(
            onClick = {
              focusManager.clearFocus()
              if (fullName.trim().isBlank()) {
                errorMessage = "Please enter your full name."
                return@Button
              }
              if (emailInput.trim().isBlank()) {
                errorMessage = "Please enter your email address."
                return@Button
              }
              val emailVal = ValidationUtils.validateEmail(emailInput.trim())
              if (!emailVal.isValid) {
                errorMessage = "Invalid email or mobile format."
                return@Button
              }
              if (passwordInput.isBlank()) {
                errorMessage = "Please enter your password."
                return@Button
              }
              if (passwordInput.length < 6) {
                errorMessage = "Password should be at least 6 characters."
                return@Button
              }

              val phone = phoneContact.trim()
              viewModel.registerWithEmail(
                name = fullName.trim(),
                email = emailInput.trim(),
                pass = passwordInput,
                phone = phone,
                role = selectedRole,
                workshopName = if (selectedRole == UserRole.WORKSHOP_PARTNER) workshopName.trim().ifBlank { "Nandhi Automotive Care" } else null
              ) {}
            },
            enabled = !authLoading,
            colors = ButtonDefaults.buttonColors(containerColor = NandhiRed, contentColor = Color.White),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("email_signup_button")
          ) {
            if (authLoading) {
              CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
              Spacer(modifier = Modifier.width(10.dp))
              Text("Creating Account...", fontWeight = FontWeight.Bold, color = Color.White)
            } else {
              Text(
                if (selectedRole == UserRole.WORKSHOP_PARTNER) "Register Workshop & Verify" else "Verify & Create Account",
                fontWeight = FontWeight.Bold,
                color = Color.White,
                fontSize = 15.sp
              )
            }
          }
        } else {
          // Sign In Form
          OutlinedTextField(
            value = emailInput,
            onValueChange = { emailInput = it; errorMessage = null },
            label = { Text("Email Address") },
            placeholder = { Text("e.g. user@gmail.com") },
            leadingIcon = { Icon(Icons.Default.Email, contentDescription = null, tint = NandhiRed) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().testTag("email_signin_input")
          )

          Spacer(modifier = Modifier.height(10.dp))

          OutlinedTextField(
            value = passwordInput,
            onValueChange = { passwordInput = it; errorMessage = null },
            label = { Text("Password") },
            leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null, tint = AutomotiveGray) },
            trailingIcon = {
              IconButton(onClick = { passwordVisible = !passwordVisible }) {
                Icon(
                  imageVector = if (passwordVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                  contentDescription = "Toggle password visibility"
                )
              }
            },
            visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().testTag("email_password_input")
          )

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
          ) {
            TextButton(onClick = { showForgotPasswordDialog = true }) {
              Text("Forgot Password?", fontSize = 12.sp, color = AutomotiveGray)
            }
          }

          Spacer(modifier = Modifier.height(10.dp))

          Button(
            onClick = {
              focusManager.clearFocus()
              if (emailInput.trim().isBlank()) {
                errorMessage = "Please enter your email address."
                return@Button
              }
              val emailVal = ValidationUtils.validateEmail(emailInput.trim())
              if (!emailVal.isValid) {
                errorMessage = "Invalid email or mobile format."
                return@Button
              }
              if (passwordInput.isBlank()) {
                errorMessage = "Please enter your password."
                return@Button
              }

              viewModel.signInWithEmail(emailInput.trim(), passwordInput, selectedRole) {}
            },
            enabled = !authLoading,
            colors = ButtonDefaults.buttonColors(containerColor = NandhiRed, contentColor = Color.White),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("email_signin_button")
          ) {
            if (authLoading) {
              CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
              Spacer(modifier = Modifier.width(10.dp))
              Text("Signing In...", fontWeight = FontWeight.Bold, color = Color.White)
            } else {
              Text("Sign In to NandhiApp", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 15.sp)
            }
          }
        }
      }

      if (selectedRole != UserRole.ADMIN) {
        Spacer(modifier = Modifier.height(18.dp))

        // Divider
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically
        ) {
          HorizontalDivider(modifier = Modifier.weight(1f))
          Text("  OR CONTINUE WITH  ", fontSize = 11.sp, color = AutomotiveGray, fontWeight = FontWeight.Bold)
          HorizontalDivider(modifier = Modifier.weight(1f))
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Google sign-in button
        NandhiGoogleSignInButton(
          onClick = {
            if (activity != null) {
              viewModel.signInWithGoogle(activity, selectedRole)
            } else {
              errorMessage = "Unable to start Google Sign-In"
            }
          },
          text = if (isSignUp) "Sign Up with Google" else "Sign In with Google",
          modifier = Modifier.testTag("google_signin_button")
        )

        Spacer(modifier = Modifier.height(10.dp))

        // Apple sign-in button
        NandhiAppleSignInButton(
          onClick = {
            if (activity != null) {
              viewModel.signInWithApple(activity, selectedRole)
            } else {
              errorMessage = "Unable to start Sign in with Apple"
            }
          },
          text = if (isSignUp) "Sign Up with Apple" else "Continue with Apple",
          modifier = Modifier.testTag("apple_signin_button")
        )
      }

      Spacer(modifier = Modifier.height(20.dp))

      Spacer(modifier = Modifier.height(16.dp))

      // Support & Operator Footer
      Text(
        text = "Operated by Kenvira • Support: 77080 44044 • www.nandhiapp.co.in",
        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, color = AutomotiveGray),
        textAlign = TextAlign.Center
      )

      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
        TextButton(onClick = {
          runCatching {
            context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://www.nandhiapp.co.in/privacy")))
          }
        }) { Text("Privacy Policy", fontSize = 12.sp) }
        TextButton(onClick = {
          runCatching {
            context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://www.nandhiapp.co.in/delete-account")))
          }
        }) { Text("Delete Account", fontSize = 12.sp) }
      }
    }
  }



  // Forgot password dialog
  if (showForgotPasswordDialog) {
    var resetEmail by remember { mutableStateOf("") }
    var resetSent by remember { mutableStateOf(false) }
    var resetFeedbackMessage by remember { mutableStateOf<String?>(null) }
    var isSendingReset by remember { mutableStateOf(false) }

    AlertDialog(
      onDismissRequest = { showForgotPasswordDialog = false },
      confirmButton = {
        Button(
          onClick = {
            if (resetSent) {
              showForgotPasswordDialog = false
            } else if (resetEmail.isNotBlank()) {
              isSendingReset = true
              viewModel.sendPasswordReset(resetEmail) { success, msg ->
                isSendingReset = false
                resetFeedbackMessage = msg
                if (success) {
                  resetSent = true
                }
              }
            }
          },
          enabled = !isSendingReset,
          colors = ButtonDefaults.buttonColors(containerColor = NandhiRed)
        ) {
          if (isSendingReset) {
            CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
          } else {
            Text(if (resetSent) "Done" else "Send Reset Link")
          }
        }
      },
      dismissButton = {
        TextButton(onClick = { showForgotPasswordDialog = false }) { Text("Close") }
      },
      title = { Text("Account Recovery", fontWeight = FontWeight.Bold) },
      text = {
        Column(
          modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding(),
          verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          if (resetSent) {
            Text(
              resetFeedbackMessage ?: "A secure password reset link has been dispatched to $resetEmail.",
              fontSize = 13.sp,
              color = StatusGreen
            )
          } else {
            if (resetFeedbackMessage != null) {
              Text(resetFeedbackMessage!!, fontSize = 12.sp, color = NandhiRed)
            }
            Text("Enter your registered email address to receive a secure Firebase password reset link:", fontSize = 13.sp)
            OutlinedTextField(
              value = resetEmail,
              onValueChange = { resetEmail = it },
              label = { Text("Email Address") },
              singleLine = true,
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
              modifier = Modifier.fillMaxWidth()
            )
          }
        }
      }
    )
  }

  if (pendingWorkshopRegistration != null) {
    val reg = pendingWorkshopRegistration!!
    var copiedRef by remember(reg.referenceNumber) { mutableStateOf(false) }

    AlertDialog(
      onDismissRequest = { viewModel.clearPendingWorkshopRegistration() },
      icon = {
        Icon(
          Icons.Default.MarkEmailRead,
          contentDescription = "Verification submitted",
          tint = StatusGreen,
          modifier = Modifier.size(34.dp)
        )
      },
      title = {
        Text(
          "Workshop Verification Submitted",
          fontWeight = FontWeight.Bold,
          textAlign = TextAlign.Center
        )
      },
      text = {
        Column(
          modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          Surface(
            color = StatusOrangeBg,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth()
          ) {
            Column(
              modifier = Modifier.padding(12.dp),
              horizontalAlignment = Alignment.CenterHorizontally
            ) {
              Text(
                "VERIFICATION REFERENCE NUMBER",
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = StatusOrange
              )
              Spacer(modifier = Modifier.height(4.dp))
              Text(
                reg.referenceNumber,
                fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold,
                color = NandhiRed,
                modifier = Modifier.testTag("workshop_verification_ref_text")
              )
              Spacer(modifier = Modifier.height(6.dp))
              TextButton(
                onClick = {
                  clipboardManager.setText(AnnotatedString(reg.referenceNumber))
                  copiedRef = true
                },
                modifier = Modifier.testTag("copy_verification_ref_button")
              ) {
                Icon(
                  if (copiedRef) Icons.Default.Check else Icons.Default.ContentCopy,
                  contentDescription = "Copy reference number",
                  modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (copiedRef) "Reference Copied" else "Copy Reference Number", fontSize = 12.sp)
              }
            }
          }
          Text("Workshop: ${reg.workshopName}", fontWeight = FontWeight.Bold, fontSize = 13.sp)
          Text("Owner: ${reg.ownerName} • ${reg.phone}", fontSize = 12.sp, color = AutomotiveGray)
          Text(
            "A confirmation email has been sent to ${reg.email} confirming that your workshop account is under Admin background verification.",
            fontSize = 12.5.sp,
            lineHeight = 18.sp
          )
          Text(
            "Once Admin verifies your workshop's authenticity and approves the application, your account will be created on Firebase & Firestore and published live online.",
            fontSize = 12.sp,
            color = AutomotiveGray,
            lineHeight = 17.sp
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            viewModel.clearPendingWorkshopRegistration()
            isSignUp = false
          },
          colors = ButtonDefaults.buttonColors(containerColor = NandhiRed)
        ) {
          Text("Done", color = Color.White, fontWeight = FontWeight.Bold)
        }
      }
    )
  }
}
