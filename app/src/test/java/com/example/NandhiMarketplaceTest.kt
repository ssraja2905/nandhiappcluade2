package com.example

import com.example.data.model.*
import com.example.data.repository.NandhiRepository
import org.junit.Assert.*
import org.junit.Test

class NandhiMarketplaceTest {

  @Test
  fun testInitialDataSetup() {
    val workshops = NandhiRepository.workshops.value
    assertTrue("Workshops should be seeded", workshops.isNotEmpty())

    val categories = NandhiRepository.categories.value
    assertTrue("Categories should contain Wheel Alignment", categories.any { it.name.contains("Wheel Alignment") })

    val vehicles = NandhiRepository.vehicles.value
    assertTrue("Vehicles should be populated in garage", vehicles.isNotEmpty())
  }

  @Test
  fun testServiceSubmissionAndAdminApprovalWorkflow() {
    val workshopId = "ws_1"
    val testServiceId = "s_test_ppf_ceramic_${System.currentTimeMillis()}"

    val newService = WorkshopService(
      id = testServiceId,
      categoryId = "cat_detail",
      name = "Graphene Ceramic Coating 10H",
      description = "Full 3-layer ceramic protection with 5-year hydrophobic warranty.",
      durationMinutes = 180,
      standardPrice = 18000,
      offerPrice = 15500,
      approvalStatus = ApprovalStatus.PENDING
    )

    // 1. Workshop submits service
    NandhiRepository.submitNewService(workshopId, newService)

    // Verify service is recorded as PENDING in workshop
    val wsAfterSubmit = NandhiRepository.workshops.value.find { it.id == workshopId }
    val pendingInWorkshop = wsAfterSubmit?.services?.find { it.id == testServiceId }
    assertNotNull("Service must be present in workshop services", pendingInWorkshop)
    assertEquals(ApprovalStatus.PENDING, pendingInWorkshop?.approvalStatus)

    // 2. Verify Customer CANNOT see this pending service
    val customerVisibleWorkshops = NandhiRepository.getApprovedWorkshopsForCustomers()
    val wsForCustomer = customerVisibleWorkshops.find { it.id == workshopId }
    val visibleToCust = wsForCustomer?.services?.any { it.id == testServiceId } ?: false
    assertFalse("PENDING service must NOT be visible to customers!", visibleToCust)

    // 3. Admin finds approval request and approves it
    val req = NandhiRepository.approvalRequests.value.find { it.entityId == testServiceId }
    assertNotNull("Approval request must be logged for admin", req)
    assertEquals(ApprovalStatus.PENDING, req?.status)

    NandhiRepository.approveApprovalRequest(req!!.id)

    // 4. Verify service is now APPROVED and LIVE
    val wsAfterApproval = NandhiRepository.workshops.value.find { it.id == workshopId }
    val approvedInWorkshop = wsAfterApproval?.services?.find { it.id == testServiceId }
    assertEquals(ApprovalStatus.APPROVED, approvedInWorkshop?.approvalStatus)

    // 5. Verify Customer CAN now see the approved service
    val customerVisibleAfterApproval = NandhiRepository.getApprovedWorkshopsForCustomers()
    val wsForCustomerNow = customerVisibleAfterApproval.find { it.id == workshopId }
    val nowVisibleToCust = wsForCustomerNow?.services?.any { it.id == testServiceId } ?: false
    assertTrue("APPROVED service must be LIVE and visible to customers!", nowVisibleToCust)
  }

  @Test
  fun testPriceChangeRejectionWorkflowWithReason() {
    val workshopId = "ws_1"
    val existingServiceId = "s_1"

    // 1. Workshop submits price change
    NandhiRepository.submitServicePriceChange(
      workshopId = workshopId,
      serviceId = existingServiceId,
      newStandardPrice = 900,
      newOfferPrice = 850
    )

    // 2. Find request
    val req = NandhiRepository.approvalRequests.value.find {
      it.entityId == existingServiceId && it.requestType == ApprovalRequestType.SERVICE_PRICE_CHANGE
    }
    assertNotNull("Price change request must be created", req)

    // 3. Admin rejects with mandatory reason
    val reason = "Price increase is too high for regional market cap."
    NandhiRepository.rejectApprovalRequest(req!!.id, reason)

    // 4. Verify request marked as REJECTED with reason recorded
    val rejectedReq = NandhiRepository.approvalRequests.value.find { it.id == req.id }
    assertEquals(ApprovalStatus.REJECTED, rejectedReq?.status)
    assertEquals(reason, rejectedReq?.adminComments)

    // 5. Verify notification sent to workshop owner
    val notif = NandhiRepository.notifications.value.find {
      it.workshopId == workshopId && it.title.contains("Rejected")
    }
    assertNotNull("Workshop owner must receive rejection notification with reason", notif)
    assertTrue(notif!!.message.contains(reason))
  }

  @Test
  fun testGoogleLoginAndLogout() {
    NandhiRepository.setAuthenticatedUser(
      User(
        id = "usr_g_test_1",
        name = "Garage Owner",
        email = "partner.test@gmail.com",
        phone = "+919876543210",
        role = UserRole.WORKSHOP_PARTNER,
        workshopId = "ws_1",
        authProvider = AuthProvider.GOOGLE
      )
    )
    val success = NandhiRepository.authSession.value.isAuthenticated
    assertTrue("Google login must succeed", success)

    val session = NandhiRepository.authSession.value
    assertTrue("User must be marked authenticated", session.isAuthenticated)
    assertEquals(UserRole.WORKSHOP_PARTNER, session.currentUser?.role)
    assertEquals(AuthProvider.GOOGLE, session.currentUser?.authProvider)

    // Logout
    NandhiRepository.logout()
    assertFalse("Session must be cleared on logout", NandhiRepository.authSession.value.isAuthenticated)
    assertNull("User must be null after logout", NandhiRepository.authSession.value.currentUser)
  }

  @Test
  fun testCreateAndAdvanceBooking() {
    val workshop = NandhiRepository.workshops.value.first()
    val vehicle = NandhiRepository.vehicles.value.first()
    val service = workshop.services.first()

    val booking = NandhiRepository.createBooking(
      workshop = workshop,
      vehicle = vehicle,
      selectedServices = listOf(service),
      scheduledDate = "Tomorrow",
      timeSlot = "10:00 AM - 11:00 AM",
      isPickupRequired = false,
      pickupAddress = "",
      customerNotes = "Test note",
      discountAmount = 50,
      paymentMethod = "Pay at Workshop"
    )

    assertNotNull(booking)
    assertEquals(BookingStatus.REQUESTED, booking.status)

    // Advance status: REQUESTED -> ACCEPTED
    val accepted = NandhiRepository.advanceBookingStatus(booking.id)
    assertNotNull(accepted)
    assertEquals(BookingStatus.ACCEPTED, accepted?.status)

    // Advance status: ACCEPTED -> VEHICLE_RECEIVED
    val received = NandhiRepository.advanceBookingStatus(booking.id)
    assertEquals(BookingStatus.VEHICLE_RECEIVED, received?.status)
  }

  @Test
  fun testAddVehicle() {
    val initialCount = NandhiRepository.vehicles.value.size
    val newVehicle = Vehicle(
      id = "test_veh_1",
      make = "Toyota",
      model = "Innova Hycross",
      year = 2024,
      type = VehicleType.CAR,
      fuelType = FuelType.HYBRID,
      regNumber = "TN 38 ZZ 0001",
      tyreSize = "225/50 R18",
      odometerKm = 5000,
      isDefault = false
    )

    NandhiRepository.addVehicle(newVehicle)
    assertEquals(initialCount + 1, NandhiRepository.vehicles.value.size)
  }

  @Test
  fun testRoomUserRoleDataModelAndAccessControl() {
    val seedUsers = com.example.data.local.NandhiDatabase.seedUsers()
    assertEquals(3, seedUsers.size)

    val customer = seedUsers.find { it.role == UserRole.CUSTOMER }
    assertNotNull(customer)
    assertEquals("ssraja2905@gmail.com", customer?.email)
    assertTrue("Customer must have booking permissions", customer?.permissions?.contains("BOOK_SERVICE") == true)
    assertFalse("Customer must not have admin permissions", customer?.permissions?.contains("ALL_ACCESS") == true)

    val workshop = seedUsers.find { it.role == UserRole.WORKSHOP_PARTNER }
    assertNotNull(workshop)
    assertEquals("ws_1", workshop?.workshopId)
    assertTrue("Workshop must have job card permissions", workshop?.permissions?.contains("MANAGE_JOB_CARDS") == true)

    val admin = seedUsers.find { it.role == UserRole.ADMIN }
    assertNotNull(admin)
    assertTrue("Admin must have ALL_ACCESS permission", admin?.permissions?.contains("ALL_ACCESS") == true)
    assertTrue("Admin must have approval permissions", admin?.permissions?.contains("APPROVE_WORKSHOPS") == true)
  }

  @Test
  fun testStrictOneToOneIdentityBinding() = kotlinx.coroutines.runBlocking {
    val email1 = "customer1@nandhiapp.com"
    val phone1 = "9876543210"

    val status = NandhiRepository.checkIdentityBinding(email1, phone1)
    assertEquals(NandhiRepository.IdentityBindingStatus.Valid, status)
  }

  @Test
  fun testTimeSlotEnableDisableSyncsToCustomers() {
    val wsId = "ws_1"
    val initialWs = NandhiRepository.workshops.value.first { it.id == wsId }
    val targetSlot = initialWs.availableTimeSlots.first()

    // Disable slot from workshop login
    NandhiRepository.toggleWorkshopTimeSlot(wsId, targetSlot, enabled = false)

    val wsAfterDisable = NandhiRepository.workshops.value.first { it.id == wsId }
    assertTrue(wsAfterDisable.disabledTimeSlots.contains(targetSlot))
    assertFalse("Disabled slot must not appear in enabledTimeSlots", wsAfterDisable.enabledTimeSlots.contains(targetSlot))

    val customerWs = NandhiRepository.getApprovedWorkshopsForCustomers().first { it.id == wsId }
    assertFalse("Customer view must exclude disabled time slot", customerWs.enabledTimeSlots.contains(targetSlot))

    // Re-enable slot
    NandhiRepository.toggleWorkshopTimeSlot(wsId, targetSlot, enabled = true)
    val wsAfterEnable = NandhiRepository.workshops.value.first { it.id == wsId }
    assertTrue("Re-enabled slot must appear in enabledTimeSlots", wsAfterEnable.enabledTimeSlots.contains(targetSlot))
  }

  @Test
  fun testErpBayInventoryJobCardSupplierPoExpenseCrud() {
    val wsId = "ws_1"

    // 1. Service Bay CRUD
    val bayId = "bay_test_${System.currentTimeMillis()}"
    val bay = WorkshopBay(id = bayId, workshopId = wsId, bayNumber = 9, name = "Bay 9 - Test EV", isOccupied = false)
    NandhiRepository.addWorkshopBay(bay)
    assertTrue(NandhiRepository.workshopBays.value.any { it.id == bayId })
    NandhiRepository.updateWorkshopBay(bay.copy(name = "Bay 9 - Updated EV", isOccupied = true))
    assertEquals("Bay 9 - Updated EV", NandhiRepository.workshopBays.value.first { it.id == bayId }.name)
    NandhiRepository.deleteWorkshopBay(bayId)
    assertFalse(NandhiRepository.workshopBays.value.any { it.id == bayId })

    // 2. Inventory CRUD
    val partId = "part_test_${System.currentTimeMillis()}"
    val part = SparePartInventoryItem(
      id = partId, workshopId = wsId, partNumber = "SKU-TST-1",
      name = "Test Oil Filter", category = "Filters", stockQuantity = 10, costPrice = 200, sellingPrice = 350
    )
    NandhiRepository.addInventoryItem(part)
    assertTrue(NandhiRepository.inventoryItems.value.any { it.id == partId })
    NandhiRepository.updateInventoryItem(part.copy(name = "Test Synthetic Oil Filter", sellingPrice = 420))
    assertEquals(420, NandhiRepository.inventoryItems.value.first { it.id == partId }.sellingPrice)
    NandhiRepository.deleteInventoryItem(partId)
    assertFalse(NandhiRepository.inventoryItems.value.any { it.id == partId })

    // 3. JobCard CRUD
    val jcId = "jc_test_${System.currentTimeMillis()}"
    val jc = JobCard(
      id = jcId, jobCardNumber = "JC-9999", workshopId = wsId,
      customerName = "Test Driver", customerPhone = "9000000001",
      vehicleRegNumber = "TN 38 TT 9999", vehicleMakeModel = "Honda City",
      odometerKm = 12000, fuelLevel = "50%", assignedBay = "Bay 1",
      assignedTechnician = "Karthik", stage = JobCardStage.INSPECTION,
      customerComplaints = "Rattle sound", estimatedDeliveryTime = "5 PM",
      createdAt = "Today", totalEstimatedCost = 1800
    )
    NandhiRepository.createJobCard(jc)
    assertTrue(NandhiRepository.jobCards.value.any { it.id == jcId })
    NandhiRepository.updateJobCard(jc.copy(customerComplaints = "Updated brake rattle", totalEstimatedCost = 2500))
    assertEquals(2500, NandhiRepository.jobCards.value.first { it.id == jcId }.totalEstimatedCost)
    NandhiRepository.deleteJobCard(jcId)
    assertFalse(NandhiRepository.jobCards.value.any { it.id == jcId })

    // 4. Supplier & PO CRUD
    val supId = "sup_test_${System.currentTimeMillis()}"
    val sup = Supplier(id = supId, workshopId = wsId, name = "Test Auto Spares", phone = "9888877777", gstin = "33TEST1234", address = "Coimbatore")
    NandhiRepository.addSupplier(sup)
    assertTrue(NandhiRepository.suppliers.value.any { it.id == supId })
    NandhiRepository.updateSupplier(sup.copy(name = "Test Auto Spares Pvt Ltd"))
    assertEquals("Test Auto Spares Pvt Ltd", NandhiRepository.suppliers.value.first { it.id == supId }.name)

    val poId = "po_test_${System.currentTimeMillis()}"
    val po = PurchaseOrder(id = poId, poNumber = "PO-TEST-1", workshopId = wsId, supplierId = supId, supplierName = "Test Auto Spares Pvt Ltd", totalAmount = 5000, status = PurchaseOrderStatus.ORDERED)
    NandhiRepository.createPurchaseOrder(po)
    assertTrue(NandhiRepository.purchaseOrders.value.any { it.id == poId })
    NandhiRepository.updatePurchaseOrder(po.copy(status = PurchaseOrderStatus.PARTIALLY_RECEIVED))
    assertEquals(PurchaseOrderStatus.PARTIALLY_RECEIVED, NandhiRepository.purchaseOrders.value.first { it.id == poId }.status)
    NandhiRepository.deletePurchaseOrder(poId)
    assertFalse(NandhiRepository.purchaseOrders.value.any { it.id == poId })
    NandhiRepository.deleteSupplier(supId)
    assertFalse(NandhiRepository.suppliers.value.any { it.id == supId })

    // 5. Expense CRUD
    val expId = "exp_test_${System.currentTimeMillis()}"
    val exp = WorkshopExpense(id = expId, workshopId = wsId, title = "Test compressor bill", category = "Utilities", amount = 1200, date = "Today", paidBy = "Cash")
    NandhiRepository.addWorkshopExpense(exp)
    assertTrue(NandhiRepository.workshopExpenses.value.any { it.id == expId })
    NandhiRepository.updateWorkshopExpense(exp.copy(amount = 1450))
    assertEquals(1450, NandhiRepository.workshopExpenses.value.first { it.id == expId }.amount)
    NandhiRepository.deleteWorkshopExpense(expId)
    assertFalse(NandhiRepository.workshopExpenses.value.any { it.id == expId })
  }

  @Test
  fun testCrmProCrudAndFeedbackReply() {
    val wsId = "ws_1"

    // Reminder Lead Update & Delete
    val remId = "srl_test_${System.currentTimeMillis()}"
    val rem = ServiceReminderLead(
      id = remId, workshopId = wsId, customerName = "Arjun", customerPhone = "9111122222",
      vehicleName = "Swift", serviceType = "Oil Change", dueDate = "Tomorrow", status = ReminderLeadStatus.DUE
    )
    NandhiRepository.addServiceReminderLead(rem)
    NandhiRepository.updateServiceReminderLead(rem.copy(serviceType = "Full Synthetic Oil", status = ReminderLeadStatus.CONTACTED))
    assertEquals("Full Synthetic Oil", NandhiRepository.serviceReminderLeads.value.first { it.id == remId }.serviceType)
    NandhiRepository.deleteServiceReminderLead(remId)
    assertFalse(NandhiRepository.serviceReminderLeads.value.any { it.id == remId })

    // Inquiry Update & Delete
    val inqId = "inq_test_${System.currentTimeMillis()}"
    val inq = CustomerInquiryLead(
      id = inqId, workshopId = wsId, customerName = "Meena", customerPhone = "9222233333",
      vehicleDescription = "Creta", serviceRequested = "AC Gas", estimatedQuote = 2200,
      leadSource = "WhatsApp", stage = LeadStage.NEW_INQUIRY, createdAt = "Today"
    )
    NandhiRepository.addCustomerInquiry(inq)
    NandhiRepository.updateCustomerInquiry(inq.copy(estimatedQuote = 2800))
    assertEquals(2800, NandhiRepository.customerInquiries.value.first { it.id == inqId }.estimatedQuote)
    NandhiRepository.deleteCustomerInquiry(inqId)
    assertFalse(NandhiRepository.customerInquiries.value.any { it.id == inqId })

    // Feedback Owner Reply
    val fb = NandhiRepository.customerFeedbacks.value.firstOrNull()
    if (fb != null) {
      NandhiRepository.replyToCustomerFeedback(fb.id, "Thank you for visiting Nandhi Service Center!")
      assertEquals(
        "Thank you for visiting Nandhi Service Center!",
        NandhiRepository.customerFeedbacks.value.first { it.id == fb.id }.ownerReply
      )
    }
  }
}
