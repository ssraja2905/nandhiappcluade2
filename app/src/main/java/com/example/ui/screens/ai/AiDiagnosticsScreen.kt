package com.example.ui.screens.ai

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ai.VehicleDiagnosticReport
import com.example.ui.theme.*
import com.example.ui.viewmodel.AiDiagnosticUiState
import com.example.ui.viewmodel.NandhiViewModel
import com.example.ui.viewmodel.Screen
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiDiagnosticsScreen(
  viewModel: NandhiViewModel,
  modifier: Modifier = Modifier
) {
  BackHandler {
    viewModel.navigateBack()
  }

  var selectedTab by remember { mutableIntStateOf(0) }
  val tabs = listOf("Diagnostic Scan", "Live AI Mechanic")

  val vehicle by viewModel.selectedVehicle.collectAsState()
  val diagnosticState by viewModel.aiDiagnosticState.collectAsState()
  val chatMessages by viewModel.chatMessages.collectAsState()
  val isAiThinking by viewModel.isAiThinking.collectAsState()

  Scaffold(
    topBar = {
      TopAppBar(
        title = {
          Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Text(
                "Nandhi AI Diagnostics",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
              )
              Spacer(modifier = Modifier.width(6.dp))
              Surface(
                shape = RoundedCornerShape(6.dp),
                color = NandhiRed.copy(alpha = 0.15f),
                border = BorderStroke(0.8.dp, NandhiRed)
              ) {
                Text(
                  "Gemini 3.8",
                  style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = NandhiRed
                  ),
                  modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                )
              }
            }
            Text(
              text = vehicle?.let { "${it.make} ${it.model} • ${it.regNumber}" } ?: "Vehicle Diagnostic Assistant",
              style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp, color = AutomotiveGray)
            )
          }
        },
        navigationIcon = {
          IconButton(
            onClick = { viewModel.navigateBack() },
            modifier = Modifier.testTag("ai_screen_back_button")
          ) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
          }
        },
        actions = {
          IconButton(
            onClick = { viewModel.clearAiDiagnosis() },
            modifier = Modifier.testTag("ai_screen_reset_button")
          ) {
            Icon(Icons.Default.Refresh, contentDescription = "Reset Diagnosis")
          }
        },
        colors = TopAppBarDefaults.topAppBarColors(
          containerColor = MaterialTheme.colorScheme.surface
        )
      )
    }
  ) { padding ->
    Column(
      modifier = modifier
        .fillMaxSize()
        .padding(padding)
        .background(MaterialTheme.colorScheme.background)
    ) {
      TabRow(
        selectedTabIndex = selectedTab,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = NandhiRed
      ) {
        tabs.forEachIndexed { index, title ->
          Tab(
            selected = selectedTab == index,
            onClick = { selectedTab = index },
            text = {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                  if (index == 0) Icons.Default.Troubleshoot else Icons.Default.Chat,
                  contentDescription = null,
                  modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(title, fontWeight = if (selectedTab == index) FontWeight.Bold else FontWeight.Normal)
              }
            },
            modifier = Modifier.testTag("ai_tab_$index")
          )
        }
      }

      when (selectedTab) {
        0 -> DiagnosticScanTab(viewModel = viewModel, state = diagnosticState)
        1 -> LiveAiChatTab(viewModel = viewModel, messages = chatMessages, isThinking = isAiThinking)
      }
    }
  }
}

@Composable
private fun DiagnosticScanTab(
  viewModel: NandhiViewModel,
  state: AiDiagnosticUiState
) {
  val context = LocalContext.current
  var symptomText by remember { mutableStateOf("") }
  var selectedImageBitmap by remember { mutableStateOf<Bitmap?>(null) }
  var selectedImageName by remember { mutableStateOf<String?>(null) }

  val photoPickerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.GetContent()
  ) { uri: Uri? ->
    if (uri != null) {
      try {
        val inputStream = context.contentResolver.openInputStream(uri)
        val bitmap = BitmapFactory.decodeStream(inputStream)
        selectedImageBitmap = bitmap
        selectedImageName = "Photo selected (${bitmap.width}x${bitmap.height})"
      } catch (e: Exception) {
        selectedImageName = "Failed to load image"
      }
    }
  }

  val quickSymptomPresets = listOf(
    "Check Engine light is blinking with engine stutter",
    "High-pitched screeching sound when applying brakes",
    "AC blowing warm air in hot weather",
    "Vibration in steering wheel above 80 km/h",
    "Car pulls strongly to left when driving straight",
    "White smoke from exhaust during morning startup",
    "Hard or spongy brake pedal feel",
    "Grinding gear sound when shifting to reverse"
  )

  LazyColumn(
    modifier = Modifier
      .fillMaxSize()
      .padding(horizontal = 16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
    contentPadding = PaddingValues(vertical = 16.dp)
  ) {
    // 1. Vehicle Telemetry Context Banner
    item {
      Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        shadowElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
      ) {
        Row(
          modifier = Modifier.padding(14.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Box(
            modifier = Modifier
              .size(42.dp)
              .clip(CircleShape)
              .background(Brush.linearGradient(listOf(NandhiRed, Color(0xFF800005)))),
            contentAlignment = Alignment.Center
          ) {
            Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
          }
          Spacer(modifier = Modifier.width(12.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              "Multimodal AI Vehicle Scanner",
              style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
            )
            Text(
              "Powered by Gemini 3.8 Flash structured automotive inference engine",
              style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp, color = AutomotiveGray)
            )
          }
        }
      }
    }

    // 2. Quick Symptom Selector
    item {
      Column {
        Text(
          "Quick Symptom Presets",
          style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
        )
        Spacer(modifier = Modifier.height(6.dp))
        LazyRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          contentPadding = PaddingValues(vertical = 4.dp)
        ) {
          items(quickSymptomPresets) { preset ->
            SuggestionChip(
              onClick = { symptomText = preset },
              label = { Text(preset, fontSize = 12.sp, maxLines = 1) },
              icon = { Icon(Icons.Default.FlashOn, contentDescription = null, tint = NandhiRed, modifier = Modifier.size(14.dp)) },
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            )
          }
        }
      }
    }

    // 3. User Input & Photo Attachment Card
    item {
      Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
          Text(
            "Describe What's Happening",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
          )

          OutlinedTextField(
            value = symptomText,
            onValueChange = { symptomText = it },
            placeholder = { Text("Describe strange noises, smells, dashboard warning lamps, or handling issues...") },
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(min = 100.dp)
              .testTag("ai_symptom_input"),
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
              focusedBorderColor = NandhiRed,
              unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
            )
          )

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            OutlinedButton(
              onClick = { photoPickerLauncher.launch("image/*") },
              shape = RoundedCornerShape(10.dp),
              contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
              modifier = Modifier.testTag("ai_attach_photo_button")
            ) {
              Icon(Icons.Default.AddAPhoto, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text(selectedImageName ?: "Attach Warning Lamp / Part Photo", fontSize = 12.sp)
            }

            if (selectedImageBitmap != null) {
              TextButton(
                onClick = {
                  selectedImageBitmap = null
                  selectedImageName = null
                }
              ) {
                Text("Remove", color = NandhiRed, fontSize = 11.5.sp)
              }
            }
          }

          Button(
            onClick = {
              viewModel.runVehicleDiagnostic(symptomText, selectedImageBitmap)
            },
            enabled = (symptomText.isNotBlank() || selectedImageBitmap != null) && state !is AiDiagnosticUiState.Loading,
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = NandhiRed),
            modifier = Modifier
              .fillMaxWidth()
              .height(48.dp)
              .testTag("ai_run_diagnostic_button")
          ) {
            if (state is AiDiagnosticUiState.Loading) {
              CircularProgressIndicator(color = Color.White, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
              Spacer(modifier = Modifier.width(10.dp))
              Text("Gemini AI Analyzing Symptoms...", fontWeight = FontWeight.Bold)
            } else {
              Icon(Icons.Default.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(8.dp))
              Text("Run AI Diagnostic & Cost Estimate", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
          }
        }
      }
    }

    // 4. Results Section
    item {
      when (state) {
        is AiDiagnosticUiState.Idle -> {
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .padding(vertical = 20.dp),
            contentAlignment = Alignment.Center
          ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
              Icon(
                Icons.Default.Security,
                contentDescription = null,
                tint = AutomotiveGray.copy(alpha = 0.5f),
                modifier = Modifier.size(48.dp)
              )
              Spacer(modifier = Modifier.height(8.dp))
              Text(
                "Select a preset or describe symptoms above\nto generate an instant Gemini AI technical report.",
                style = MaterialTheme.typography.bodyMedium.copy(color = AutomotiveGray, textAlign = TextAlign.Center)
              )
            }
          }
        }

        is AiDiagnosticUiState.Loading -> {
          Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.fillMaxWidth()
          ) {
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
              horizontalAlignment = Alignment.CenterHorizontally
            ) {
              CircularProgressIndicator(color = NandhiRed, modifier = Modifier.size(36.dp))
              Spacer(modifier = Modifier.height(14.dp))
              Text("Analyzing with Gemini 3.8 Flash...", fontWeight = FontWeight.Bold)
              Spacer(modifier = Modifier.height(4.dp))
              Text(
                "Checking fault codes, failure modes, and Indian spare part pricing catalog",
                style = MaterialTheme.typography.bodySmall.copy(color = AutomotiveGray, textAlign = TextAlign.Center)
              )
            }
          }
        }

        is AiDiagnosticUiState.Error -> {
          Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color(0xFFFEF2F2),
            border = BorderStroke(1.dp, Color(0xFFFECACA)),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("ai_error_card")
          ) {
            Column(modifier = Modifier.padding(16.dp)) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = NandhiRed)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Diagnostic Error", fontWeight = FontWeight.Bold, color = NandhiRed)
              }
              Spacer(modifier = Modifier.height(6.dp))
              Text(state.message, style = MaterialTheme.typography.bodyMedium.copy(color = Color(0xFF991B1B)))
              Spacer(modifier = Modifier.height(10.dp))
              Button(
                onClick = { viewModel.runVehicleDiagnostic(symptomText, selectedImageBitmap) },
                colors = ButtonDefaults.buttonColors(containerColor = NandhiRed),
                shape = RoundedCornerShape(8.dp)
              ) {
                Text("Retry Analysis")
              }
            }
          }
        }

        is AiDiagnosticUiState.Success -> {
          DiagnosticResultCard(
            report = state.report,
            onBookService = {
              viewModel.setSearchQuery(state.report.recommendedServiceCategory)
              viewModel.navigateTo(Screen.WorkshopExplore)
            }
          )
        }
      }
    }
  }
}

@Composable
private fun DiagnosticResultCard(
  report: VehicleDiagnosticReport,
  onBookService: () -> Unit
) {
  val severityColor = when (report.severity) {
    "CRITICAL" -> NandhiRed
    "HIGH" -> StatusOrange
    "MEDIUM" -> Color(0xFFD97706)
    else -> StatusGreen
  }

  val severityBg = when (report.severity) {
    "CRITICAL" -> StatusRedBg
    "HIGH" -> StatusOrangeBg
    "MEDIUM" -> Color(0xFFFEF3C7)
    else -> StatusGreenBg
  }

  Card(
    shape = RoundedCornerShape(20.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
    border = BorderStroke(1.2.dp, severityColor.copy(alpha = 0.4f)),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("ai_result_card")
  ) {
    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
      // Header: Primary Diagnosis & Severity
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            "PRIMARY DIAGNOSIS",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, color = AutomotiveGray, letterSpacing = 1.sp)
          )
          Spacer(modifier = Modifier.height(2.dp))
          Text(
            report.primaryIssue,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold)
          )
        }

        Surface(
          shape = RoundedCornerShape(8.dp),
          color = severityBg,
          border = BorderStroke(1.dp, severityColor)
        ) {
          Text(
            text = "${report.severity} RISK",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, color = severityColor),
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
          )
        }
      }

      // Safe to drive indicator
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (report.safeToDrive) StatusGreenBg else StatusRedBg,
        border = BorderStroke(0.8.dp, if (report.safeToDrive) StatusGreen else NandhiRed),
        modifier = Modifier.fillMaxWidth()
      ) {
        Row(
          modifier = Modifier.padding(12.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Icon(
            if (report.safeToDrive) Icons.Default.CheckCircle else Icons.Default.WarningAmber,
            contentDescription = null,
            tint = if (report.safeToDrive) StatusGreen else NandhiRed,
            modifier = Modifier.size(20.dp)
          )
          Spacer(modifier = Modifier.width(10.dp))
          Column {
            Text(
              if (report.safeToDrive) "Safe for Short Trip to Workshop" else "Warning: Do Not Drive! Towing Recommended",
              fontWeight = FontWeight.Bold,
              fontSize = 12.5.sp,
              color = if (report.safeToDrive) StatusGreen else NandhiRed
            )
            Text(
              report.immediateActionAdvice,
              fontSize = 11.5.sp,
              color = AutomotiveBlack
            )
          }
        }
      }

      // Probable Root Causes
      if (report.rootCauses.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text("Probable Root Causes", fontWeight = FontWeight.Bold, fontSize = 13.sp)
          report.rootCauses.forEach { cause ->
            Row(verticalAlignment = Alignment.Top) {
              Text("• ", color = NandhiRed, fontWeight = FontWeight.Bold)
              Text(cause, style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.5.sp))
            }
          }
        }
      }

      // Estimated Cost & Service Category Box
      Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(14.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Column {
            Text(
              "ESTIMATED REPAIR COST",
              style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, color = AutomotiveGray)
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
              "₹${report.estimatedCostMin} - ₹${report.estimatedCostMax}",
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold, color = NandhiRed)
            )
            Text("Includes labor + standard spares", fontSize = 10.5.sp, color = AutomotiveGray)
          }

          Column(horizontalAlignment = Alignment.End) {
            Text(
              "RECOMMENDED SERVICE",
              style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, color = AutomotiveGray)
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
              report.recommendedServiceCategory,
              style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold, textAlign = TextAlign.End)
            )
          }
        }
      }

      // Technician Inspection Points
      if (report.technicianNotes.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text("Workshop Inspection Checklist", fontWeight = FontWeight.Bold, fontSize = 13.sp)
          report.technicianNotes.forEach { note ->
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(Icons.Default.Done, contentDescription = null, tint = StatusBlue, modifier = Modifier.size(14.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text(note, style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp))
            }
          }
        }
      }

      // 1-Tap CTA to Book
      Button(
        onClick = onBookService,
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(containerColor = NandhiRed),
        modifier = Modifier
          .fillMaxWidth()
          .height(48.dp)
          .testTag("ai_book_matching_service_button")
      ) {
        Icon(Icons.Default.Storefront, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text("Find Verified Garages for ${report.recommendedServiceCategory}", fontWeight = FontWeight.Bold)
      }
    }
  }
}

@Composable
private fun LiveAiChatTab(
  viewModel: NandhiViewModel,
  messages: List<com.example.ai.AiChatMessage>,
  isThinking: Boolean
) {
  var chatInput by remember { mutableStateOf("") }
  val listState = rememberLazyListState()
  val scope = rememberCoroutineScope()

  LaunchedEffect(messages.size) {
    if (messages.isNotEmpty()) {
      listState.animateScrollToItem(messages.size - 1)
    }
  }

  val suggestedQuestions = listOf(
    "How often should engine oil be changed?",
    "Why does my car AC smell damp?",
    "How to tell if brake pads need replacement?",
    "What tyre pressure should I maintain in summer?",
    "Check Engine light solid vs flashing difference?"
  )

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background)
  ) {
    LazyColumn(
      state = listState,
      modifier = Modifier
        .weight(1f)
        .padding(horizontal = 16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
      contentPadding = PaddingValues(vertical = 12.dp)
    ) {
      items(messages, key = { it.id }) { msg ->
        val isUser = msg.sender == "user"
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
        ) {
          if (!isUser) {
            Box(
              modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(NandhiRed, Color(0xFF800005)))),
              contentAlignment = Alignment.Center
            ) {
              Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
            }
            Spacer(modifier = Modifier.width(8.dp))
          }

          Surface(
            shape = RoundedCornerShape(
              topStart = 16.dp,
              topEnd = 16.dp,
              bottomStart = if (isUser) 16.dp else 4.dp,
              bottomEnd = if (isUser) 4.dp else 16.dp
            ),
            color = if (isUser) NandhiRed else MaterialTheme.colorScheme.surface,
            border = if (!isUser) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)) else null,
            shadowElevation = 1.dp,
            modifier = Modifier.widthIn(max = 290.dp)
          ) {
            Column(modifier = Modifier.padding(12.dp)) {
              if (msg.text.isEmpty() && msg.isStreaming) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = NandhiRed)
                  Spacer(modifier = Modifier.width(8.dp))
                  Text("Gemini is typing...", fontSize = 12.sp, color = AutomotiveGray)
                }
              } else {
                Text(
                  text = msg.text,
                  style = MaterialTheme.typography.bodyMedium.copy(
                    color = if (isUser) Color.White else MaterialTheme.colorScheme.onSurface,
                    fontSize = 13.sp,
                    lineHeight = 18.sp
                  )
                )
                if (msg.isStreaming) {
                  Spacer(modifier = Modifier.height(4.dp))
                  Text("• streaming live", fontSize = 10.sp, color = NandhiRed)
                }
              }
            }
          }
        }
      }
    }

    // Suggested Prompts Carousel
    LazyRow(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 12.dp, vertical = 6.dp),
      horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
      items(suggestedQuestions) { q ->
        SuggestionChip(
          onClick = {
            viewModel.sendAiChatMessage(q)
          },
          label = { Text(q, fontSize = 11.5.sp) },
          border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
        )
      }
    }

    // Input Bar
    Surface(
      color = MaterialTheme.colorScheme.surface,
      tonalElevation = 3.dp,
      modifier = Modifier.fillMaxWidth()
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        OutlinedTextField(
          value = chatInput,
          onValueChange = { chatInput = it },
          placeholder = { Text("Ask Gemini about maintenance, repairs, or sounds...") },
          modifier = Modifier
            .weight(1f)
            .testTag("ai_chat_input"),
          shape = RoundedCornerShape(24.dp),
          maxLines = 3,
          colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = NandhiRed,
            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
          )
        )

        Spacer(modifier = Modifier.width(8.dp))

        IconButton(
          onClick = {
            if (chatInput.isNotBlank()) {
              viewModel.sendAiChatMessage(chatInput)
              chatInput = ""
            }
          },
          enabled = chatInput.isNotBlank() && !isThinking,
          modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(if (chatInput.isNotBlank() && !isThinking) NandhiRed else AutomotiveGray.copy(alpha = 0.3f))
            .testTag("ai_send_chat_button")
        ) {
          Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send", tint = Color.White, modifier = Modifier.size(18.dp))
        }
      }
    }
  }
}
