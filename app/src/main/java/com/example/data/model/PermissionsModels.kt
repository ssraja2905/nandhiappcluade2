package com.example.data.model

// Role-based module permissions for workshop staff.
enum class AppModule(val displayName: String) {
  CUSTOMERS("Customers & 360 CRM"),
  JOB_CARDS("Job Cards & Work Orders"),
  ESTIMATES("Estimates & Quotations"),
  INVOICES("Invoices & Billing"),
  PAYMENTS("Payments & Collections"),
  INVENTORY("Spares & Inventory"),
  PURCHASES("Purchases & GRN"),
  EXPENSES("Workshop Expenses"),
  REPORTS("Reports & Analytics"),
  HR("HRMS & Staff Directory")
}

data class RolePermissions(
  val canView: Boolean,
  val canEdit: Boolean
)

object WorkshopRolePermissionManager {

  fun getPermissions(role: EmployeeRole): Map<AppModule, RolePermissions> = when (role) {
    EmployeeRole.OWNER, EmployeeRole.MANAGER, EmployeeRole.FLOOR_SUPERVISOR -> {
      AppModule.values().associateWith { RolePermissions(canView = true, canEdit = true) }
    }

    EmployeeRole.SERVICE_ADVISOR -> {
      mapOf(
        AppModule.CUSTOMERS to RolePermissions(canView = true, canEdit = true),
        AppModule.JOB_CARDS to RolePermissions(canView = true, canEdit = true),
        AppModule.ESTIMATES to RolePermissions(canView = true, canEdit = true),
        AppModule.INVOICES to RolePermissions(canView = true, canEdit = true),
        AppModule.PAYMENTS to RolePermissions(canView = true, canEdit = true),
        AppModule.INVENTORY to RolePermissions(canView = true, canEdit = false), // View stock to check part availability
        AppModule.PURCHASES to RolePermissions(canView = false, canEdit = false),
        AppModule.EXPENSES to RolePermissions(canView = false, canEdit = false),
        AppModule.REPORTS to RolePermissions(canView = false, canEdit = false),
        AppModule.HR to RolePermissions(canView = false, canEdit = false)
      )
    }

    EmployeeRole.TECHNICIAN, EmployeeRole.MASTER_TECHNICIAN, EmployeeRole.AC_ELECTRICAL_SPECIALIST, EmployeeRole.ALIGNMENT_TECHNICIAN -> {
      mapOf(
        AppModule.CUSTOMERS to RolePermissions(canView = false, canEdit = false),
        AppModule.JOB_CARDS to RolePermissions(canView = true, canEdit = true), // Only their assigned jobs
        AppModule.ESTIMATES to RolePermissions(canView = false, canEdit = false),
        AppModule.INVOICES to RolePermissions(canView = false, canEdit = false),
        AppModule.PAYMENTS to RolePermissions(canView = false, canEdit = false),
        AppModule.INVENTORY to RolePermissions(canView = true, canEdit = false), // Can view catalog to request parts
        AppModule.PURCHASES to RolePermissions(canView = false, canEdit = false),
        AppModule.EXPENSES to RolePermissions(canView = false, canEdit = false),
        AppModule.REPORTS to RolePermissions(canView = false, canEdit = false),
        AppModule.HR to RolePermissions(canView = false, canEdit = false) // Personal attendance only
      )
    }

    EmployeeRole.INVENTORY_MANAGER -> {
      mapOf(
        AppModule.CUSTOMERS to RolePermissions(canView = false, canEdit = false),
        AppModule.JOB_CARDS to RolePermissions(canView = true, canEdit = false),
        AppModule.ESTIMATES to RolePermissions(canView = false, canEdit = false),
        AppModule.INVOICES to RolePermissions(canView = false, canEdit = false),
        AppModule.PAYMENTS to RolePermissions(canView = false, canEdit = false),
        AppModule.INVENTORY to RolePermissions(canView = true, canEdit = true),
        AppModule.PURCHASES to RolePermissions(canView = true, canEdit = true),
        AppModule.EXPENSES to RolePermissions(canView = false, canEdit = false),
        AppModule.REPORTS to RolePermissions(canView = true, canEdit = false), // Stock reports only
        AppModule.HR to RolePermissions(canView = false, canEdit = false)
      )
    }

    EmployeeRole.ACCOUNTANT -> {
      mapOf(
        AppModule.CUSTOMERS to RolePermissions(canView = true, canEdit = false),
        AppModule.JOB_CARDS to RolePermissions(canView = true, canEdit = false),
        AppModule.ESTIMATES to RolePermissions(canView = true, canEdit = false),
        AppModule.INVOICES to RolePermissions(canView = true, canEdit = true),
        AppModule.PAYMENTS to RolePermissions(canView = true, canEdit = true),
        AppModule.INVENTORY to RolePermissions(canView = true, canEdit = false),
        AppModule.PURCHASES to RolePermissions(canView = true, canEdit = true),
        AppModule.EXPENSES to RolePermissions(canView = true, canEdit = true),
        AppModule.REPORTS to RolePermissions(canView = true, canEdit = false),
        AppModule.HR to RolePermissions(canView = true, canEdit = false)
      )
    }

    EmployeeRole.HELPER, EmployeeRole.DETAILER_WASHER -> {
      mapOf(
        AppModule.CUSTOMERS to RolePermissions(canView = false, canEdit = false),
        AppModule.JOB_CARDS to RolePermissions(canView = true, canEdit = false),
        AppModule.ESTIMATES to RolePermissions(canView = false, canEdit = false),
        AppModule.INVOICES to RolePermissions(canView = false, canEdit = false),
        AppModule.PAYMENTS to RolePermissions(canView = false, canEdit = false),
        AppModule.INVENTORY to RolePermissions(canView = false, canEdit = false),
        AppModule.PURCHASES to RolePermissions(canView = false, canEdit = false),
        AppModule.EXPENSES to RolePermissions(canView = false, canEdit = false),
        AppModule.REPORTS to RolePermissions(canView = false, canEdit = false),
        AppModule.HR to RolePermissions(canView = false, canEdit = false)
      )
    }
  }

  fun canViewModule(role: EmployeeRole, module: AppModule): Boolean =
    getPermissions(role)[module]?.canView ?: false

  fun canEditModule(role: EmployeeRole, module: AppModule): Boolean =
    getPermissions(role)[module]?.canEdit ?: false

  // Restricted to owners and managers.
  fun canViewSalary(role: EmployeeRole): Boolean =
    role == EmployeeRole.OWNER || role == EmployeeRole.MANAGER || role == EmployeeRole.FLOOR_SUPERVISOR

  fun canViewFinancialReports(role: EmployeeRole): Boolean =
    role == EmployeeRole.OWNER || role == EmployeeRole.MANAGER

  fun canIssueRefunds(role: EmployeeRole): Boolean =
    role == EmployeeRole.OWNER || role == EmployeeRole.MANAGER

  fun canAdjustStock(role: EmployeeRole): Boolean =
    role == EmployeeRole.OWNER || role == EmployeeRole.MANAGER

  fun canChangeRoles(role: EmployeeRole): Boolean =
    role == EmployeeRole.OWNER || role == EmployeeRole.MANAGER

  fun canDeactivateOrReassignStaff(role: EmployeeRole): Boolean =
    role == EmployeeRole.OWNER || role == EmployeeRole.MANAGER

  fun canApproveLeaves(role: EmployeeRole): Boolean =
    role == EmployeeRole.OWNER || role == EmployeeRole.MANAGER || role == EmployeeRole.FLOOR_SUPERVISOR
}
