package com.example.ui.screens.partner

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.EmployeeRole
import com.example.ui.components.swipeToSwitchTab
import com.example.ui.theme.*
import com.example.ui.viewmodel.NandhiViewModel
import com.example.ui.viewmodel.Screen
import com.example.ui.viewmodel.ShopViewModel

@Composable
fun PartnerOperationsSuiteScreen(
  viewModel: NandhiViewModel,
  shopViewModel: ShopViewModel,
  initialTab: Int = 0,
  modifier: Modifier = Modifier
) {
  BackHandler {
    viewModel.navigateTo(Screen.PartnerDashboard)
  }

  val workshop by viewModel.partnerWorkshop.collectAsState()
  val isProAuthorized = workshop?.isProEnabled == true && workshop?.isActive == true
  var selectedSuiteTab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 3)) } // 0: CRM Pro, 1: ERP, 2: HRMS, 3: My Shop

  val currentRole by viewModel.activeStaffRole.collectAsState()
  val isTechnician = currentRole == EmployeeRole.TECHNICIAN ||
    currentRole == EmployeeRole.MASTER_TECHNICIAN ||
    currentRole == EmployeeRole.AC_ELECTRICAL_SPECIALIST ||
    currentRole == EmployeeRole.ALIGNMENT_TECHNICIAN

  LaunchedEffect(isTechnician) {
    if (isTechnician) {
      selectedSuiteTab = 1
    }
  }

  Scaffold(
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    topBar = {
      Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 3.dp,
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.weight(1f)
            ) {
              IconButton(
                onClick = { viewModel.navigateTo(Screen.PartnerDashboard) },
                modifier = Modifier.testTag("operations_back_btn")
              ) {
                Icon(
                  imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                  contentDescription = "Back to Dashboard"
                )
              }
              Spacer(modifier = Modifier.width(4.dp))
              Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Text(
                    text = workshop?.name ?: "Workshop Partner",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                  )
                  Spacer(modifier = Modifier.width(6.dp))
                  Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = StatusGreenBg
                  ) {
                    Row(
                      modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                      verticalAlignment = Alignment.CenterVertically
                    ) {
                      Box(
                        modifier = Modifier
                          .size(6.dp)
                          .clip(CircleShape)
                          .background(StatusGreen)
                      )
                      Spacer(modifier = Modifier.width(4.dp))
                      Text(
                        if (!isProAuthorized) "PRO LOCKED" else if (isTechnician) "TECH MODE" else "PRO LIVE",
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (isProAuthorized) StatusGreen else Color(0xFFD97706),
                        maxLines = 1,
                        softWrap = false
                      )
                    }
                  }
                }
                Text(
                  if (!isProAuthorized) {
                    "CRM/ERP PRO SUITE • ADMIN PRO UPGRADE REQUIRED"
                  } else if (isTechnician) {
                    "TECHNICIAN WORKBENCH • ASSIGNED JOBS & PARTS"
                  } else {
                    "OPERATIONS SUITE • CRM PRO • ERP • HRMS • MY SHOP"
                  },
                  fontSize = 10.sp,
                  fontWeight = FontWeight.ExtraBold,
                  color = AutomotiveGray,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
                )
              }
            }

            val isDark = viewModel.isDarkMode.collectAsState().value
            IconButton(
              onClick = { viewModel.toggleTheme() },
              modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(if (isDark) Color(0xFF26282E) else Color(0xFFE2E8F0))
            ) {
              Icon(
                imageVector = if (isDark) Icons.Default.LightMode else Icons.Default.DarkMode,
                contentDescription = "Toggle Theme",
                tint = if (isDark) Color(0xFFFFD54F) else Color(0xFF1E293B),
                modifier = Modifier.size(18.dp)
              )
            }
          }

          if (isProAuthorized) {
            if (isTechnician) {
              TabRow(
                selectedTabIndex = 0,
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = NandhiRed,
                modifier = Modifier.fillMaxWidth()
              ) {
                Tab(
                  selected = true,
                  onClick = { selectedSuiteTab = 1 },
                  icon = { Icon(Icons.Default.Build, contentDescription = null, modifier = Modifier.size(18.dp)) },
                  text = { Text("Technician Workbench", fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, softWrap = false) },
                  modifier = Modifier.testTag("tab_tech_workbench")
                )
              }
            } else {
              TabRow(
                selectedTabIndex = selectedSuiteTab,
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = NandhiRed,
                modifier = Modifier.fillMaxWidth()
              ) {
                Tab(
                  selected = selectedSuiteTab == 0,
                  onClick = { selectedSuiteTab = 0 },
                  icon = { Icon(Icons.Default.WorkspacePremium, contentDescription = null, modifier = Modifier.size(18.dp)) },
                  text = { Text("CRM Pro", fontWeight = FontWeight.Bold, fontSize = 11.5.sp, maxLines = 1, softWrap = false) },
                  modifier = Modifier.testTag("tab_crm_hub")
                )
                Tab(
                  selected = selectedSuiteTab == 1,
                  onClick = { selectedSuiteTab = 1 },
                  icon = { Icon(Icons.Default.PrecisionManufacturing, contentDescription = null, modifier = Modifier.size(18.dp)) },
                  text = { Text("ERP Floor", fontWeight = FontWeight.Bold, fontSize = 11.5.sp, maxLines = 1, softWrap = false) },
                  modifier = Modifier.testTag("tab_erp_floor")
                )
                Tab(
                  selected = selectedSuiteTab == 2,
                  onClick = { selectedSuiteTab = 2 },
                  icon = { Icon(Icons.Default.Badge, contentDescription = null, modifier = Modifier.size(18.dp)) },
                  text = { Text("HRMS", fontWeight = FontWeight.Bold, fontSize = 11.5.sp, maxLines = 1, softWrap = false) },
                  modifier = Modifier.testTag("tab_hrms_staff")
                )
                Tab(
                  selected = selectedSuiteTab == 3,
                  onClick = { selectedSuiteTab = 3 },
                  icon = { Icon(Icons.Default.Storefront, contentDescription = null, modifier = Modifier.size(18.dp)) },
                  text = { Text("My Shop", fontWeight = FontWeight.Bold, fontSize = 11.5.sp, maxLines = 1, softWrap = false) },
                  modifier = Modifier.testTag("tab_pro_my_shop")
                )
              }
            }
          }
        }
      }
    }
  ) { innerPadding ->
    if (!isProAuthorized) {
      Box(
        modifier = modifier
          .fillMaxSize()
          .padding(innerPadding)
          .background(MaterialTheme.colorScheme.background)
          .verticalScroll(rememberScrollState())
          .padding(24.dp)
          .testTag("workshop_pro_locked_state"),
        contentAlignment = Alignment.Center
      ) {
        Card(
          shape = RoundedCornerShape(20.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(1.dp, Color(0xFFD97706).copy(alpha = 0.5f)),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
          ) {
            Box(
              modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(Color(0xFFFEF3C7)),
              contentAlignment = Alignment.Center
            ) {
              Icon(
                imageVector = Icons.Default.WorkspacePremium,
                contentDescription = "PRO Version Required",
                tint = Color(0xFFD97706),
                modifier = Modifier.size(32.dp)
              )
            }
            Text(
              text = "Nandhi PRO Version Required",
              style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
              textAlign = TextAlign.Center
            )
            Text(
              text = if (workshop?.isActive == false) {
                "Your workshop account is inactive. Contact Platform Admin to reactivate your account and unlock PRO features."
              } else {
                "CRM Pro, ERP Floor, HRMS & My Shop are exclusive to PRO Version Workshop Partners. Ask Platform Admin to enable 'PRO Version Access' for '${workshop?.name ?: "your workshop"}' inside Admin → Workshops."
              },
              style = MaterialTheme.typography.bodyMedium,
              color = AutomotiveGray,
              textAlign = TextAlign.Center
            )
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = MaterialTheme.colorScheme.surfaceVariant,
              modifier = Modifier.fillMaxWidth()
            ) {
              Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("PRO Suite Includes:", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Text("• CRM Pro: Customers, Inquiry Leads, Service Reminders & Feedback", fontSize = 11.5.sp, color = AutomotiveGray)
                Text("• ERP Floor: Live Bays, Job Cards, Inventory POs & P/L", fontSize = 11.5.sp, color = AutomotiveGray)
                Text("• HRMS: Staff Profiles, Attendance & Leave Approvals", fontSize = 11.5.sp, color = AutomotiveGray)
                Text("• My Shop: Sell spare parts & accessories directly in Customer Shop", fontSize = 11.5.sp, color = AutomotiveGray)
              }
            }
            Button(
              onClick = { viewModel.navigateTo(Screen.PartnerDashboard) },
              modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
              Text("Back to Workshop Dashboard", fontWeight = FontWeight.Bold)
            }
          }
        }
      }
      return@Scaffold
    }

    Box(
      modifier = modifier
        .fillMaxSize()
        .padding(innerPadding)
        .background(MaterialTheme.colorScheme.background)
        .swipeToSwitchTab(
          enabled = !isTechnician,
          onSwipeLeftToNext = {
            if (selectedSuiteTab < 3) selectedSuiteTab += 1
          },
          onSwipeRightToPrevious = {
            if (selectedSuiteTab > 0) selectedSuiteTab -= 1
          }
        )
    ) {
      if (isTechnician) {
        PartnerErpSection(viewModel = viewModel)
      } else {
        when (selectedSuiteTab) {
          0 -> PartnerCrmSection(viewModel = viewModel)
          1 -> PartnerErpSection(viewModel = viewModel)
          2 -> PartnerHrmsSection(viewModel = viewModel)
          3 -> PartnerShopContent(viewModel = viewModel, shopViewModel = shopViewModel)
        }
      }
    }
  }
}
