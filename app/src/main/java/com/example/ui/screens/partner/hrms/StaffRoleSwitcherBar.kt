package com.example.ui.screens.partner.hrms

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.EmployeeRole
import com.example.data.model.WorkshopEmployee
import com.example.ui.theme.*

/**
 * Role & Staff Switcher Bar (RBAC & Technician Workbench Mode)
 */
@Composable
fun StaffRoleSwitcherBar(
  currentRole: EmployeeRole,
  currentEmployeeId: String?,
  employees: List<WorkshopEmployee>,
  onRoleSelected: (EmployeeRole, String?) -> Unit,
  modifier: Modifier = Modifier
) {
  val currentEmployee = employees.find { it.id == currentEmployeeId }
    ?: employees.firstOrNull { it.role == currentRole }

  val isTechnician = currentRole == EmployeeRole.TECHNICIAN ||
    currentRole == EmployeeRole.MASTER_TECHNICIAN ||
    currentRole == EmployeeRole.AC_ELECTRICAL_SPECIALIST ||
    currentRole == EmployeeRole.ALIGNMENT_TECHNICIAN

  Card(
    shape = RoundedCornerShape(12.dp),
    colors = CardDefaults.cardColors(
      containerColor = if (isTechnician) Color(0xFF1E293B) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
    ),
    modifier = modifier
      .fillMaxWidth()
      .padding(horizontal = 14.dp, vertical = 6.dp)
      .testTag("staff_role_switcher_bar")
  ) {
    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.weight(1f)
        ) {
          Icon(
            imageVector = when (currentRole) {
              EmployeeRole.OWNER -> Icons.Default.AdminPanelSettings
              EmployeeRole.MANAGER, EmployeeRole.FLOOR_SUPERVISOR -> Icons.Default.SupervisorAccount
              EmployeeRole.SERVICE_ADVISOR -> Icons.Default.SupportAgent
              EmployeeRole.TECHNICIAN, EmployeeRole.MASTER_TECHNICIAN,
              EmployeeRole.AC_ELECTRICAL_SPECIALIST, EmployeeRole.ALIGNMENT_TECHNICIAN -> Icons.Default.Build
              EmployeeRole.INVENTORY_MANAGER -> Icons.Default.Inventory2
              EmployeeRole.ACCOUNTANT -> Icons.Default.AccountBalanceWallet
              EmployeeRole.HELPER, EmployeeRole.DETAILER_WASHER -> Icons.Default.CleaningServices
            },
            contentDescription = null,
            tint = if (isTechnician) Color(0xFF38BDF8) else NandhiRed,
            modifier = Modifier.size(18.dp)
          )
          Spacer(modifier = Modifier.width(8.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Persona: ${currentEmployee?.name ?: currentRole.displayName}",
              fontSize = 12.sp,
              fontWeight = FontWeight.Bold,
              color = if (isTechnician) Color.White else MaterialTheme.colorScheme.onSurface,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
            Text(
              text = if (isTechnician) "Technician Mode • Assigned Jobs & Parts" else "${currentRole.displayName} • Full Access",
              fontSize = 10.5.sp,
              color = if (isTechnician) Color(0xFF7DD3FC) else AutomotiveGray,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
          }
        }

        Surface(
          shape = RoundedCornerShape(6.dp),
          color = when (currentRole) {
            EmployeeRole.OWNER, EmployeeRole.MANAGER, EmployeeRole.FLOOR_SUPERVISOR -> StatusGreenBg
            EmployeeRole.TECHNICIAN, EmployeeRole.MASTER_TECHNICIAN,
            EmployeeRole.AC_ELECTRICAL_SPECIALIST, EmployeeRole.ALIGNMENT_TECHNICIAN -> Color(0xFF0369A1)
            EmployeeRole.SERVICE_ADVISOR -> StatusBlueBg
            else -> StatusOrangeBg
          }
        ) {
          Text(
            text = currentRole.displayName.uppercase(),
            fontSize = 10.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
            softWrap = false,
            color = when (currentRole) {
              EmployeeRole.OWNER, EmployeeRole.MANAGER, EmployeeRole.FLOOR_SUPERVISOR -> StatusGreen
              EmployeeRole.TECHNICIAN, EmployeeRole.MASTER_TECHNICIAN,
              EmployeeRole.AC_ELECTRICAL_SPECIALIST, EmployeeRole.ALIGNMENT_TECHNICIAN -> Color.White
              EmployeeRole.SERVICE_ADVISOR -> StatusBlue
              else -> StatusOrange
            },
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
          )
        }
      }

      Spacer(modifier = Modifier.height(8.dp))

      // Quick Role Switcher Chips
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        val selectableRoles = listOf(
          EmployeeRole.OWNER to "👑 Owner",
          EmployeeRole.MANAGER to "👔 Manager",
          EmployeeRole.SERVICE_ADVISOR to "📋 Advisor",
          EmployeeRole.TECHNICIAN to "🔧 Technician",
          EmployeeRole.INVENTORY_MANAGER to "📦 Inventory",
          EmployeeRole.ACCOUNTANT to "💼 Accountant",
          EmployeeRole.HELPER to "🧹 Helper"
        )

        selectableRoles.forEach { (role, label) ->
          val isSelected = if (role == EmployeeRole.TECHNICIAN) isTechnician else currentRole == role
          FilterChip(
            selected = isSelected,
            onClick = {
              val targetEmp = if (role == EmployeeRole.TECHNICIAN) {
                employees.firstOrNull {
                  it.isActive && (it.role == EmployeeRole.TECHNICIAN || it.role == EmployeeRole.MASTER_TECHNICIAN)
                } ?: employees.firstOrNull {
                  it.role == EmployeeRole.TECHNICIAN || it.role == EmployeeRole.MASTER_TECHNICIAN
                }
              } else {
                employees.firstOrNull { it.role == role && it.isActive }
                  ?: employees.firstOrNull { it.role == role }
              }
              onRoleSelected(role, targetEmp?.id)
            },
            label = {
              Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                maxLines = 1,
                softWrap = false
              )
            },
            colors = FilterChipDefaults.filterChipColors(
              selectedContainerColor = if (role == EmployeeRole.TECHNICIAN) Color(0xFF0284C7) else NandhiRed,
              selectedLabelColor = Color.White,
              containerColor = if (isTechnician) Color(0xFF334155) else MaterialTheme.colorScheme.surface,
              labelColor = if (isTechnician) Color.White else MaterialTheme.colorScheme.onSurface
            ),
            modifier = Modifier.testTag("switch_role_${role.name}")
          )
        }
      }
    }
  }
}
