package com.example.data.repository

import com.example.base.FirestoreEmulatorTestBase
import com.example.data.model.*
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test
import java.util.UUID

class NandhiCloudSyncRuleTest : FirestoreEmulatorTestBase() {

  private fun uidSuffix(): String = UUID.randomUUID().toString().replace("-", "").take(8)

  private fun sampleWorkshop(wsId: String, ownerUid: String): Workshop = Workshop(
    id = wsId,
    name = "Nandhi Cloud Care $wsId",
    ownerName = "Raja Partner",
    phone = "9876543210",
    email = "owner.$wsId@nandhiapp.co.in",
    address = "100 Avinashi Road",
    locality = "Peelamedu",
    city = "Coimbatore",
    latitude = 11.0168,
    longitude = 76.9558,
    distanceKm = 2.4,
    rating = 4.9,
    reviewCount = 42,
    startingPrice = 499,
    categories = listOf("General Service", "AC & Electrical"),
    services = emptyList(),
    isOpen = true,
    approvalStatus = ApprovalStatus.PENDING,
    ownerUserId = ownerUid,
    availableTimeSlots = listOf("09:30 AM - 10:30 AM", "11:30 AM - 12:30 PM", "02:30 PM - 03:30 PM"),
    disabledTimeSlots = emptyList()
  )

  private suspend fun createWorkshopAsOwner(wsId: String, ownerUid: String): Workshop {
    val ws = sampleWorkshop(wsId, ownerUid)
    withTimeout(DEFAULT_TIMEOUT_MS) {
      firestore.collection("workshops").document(wsId)
        .set(ws.toFirestoreMap())
        .await()
    }
    return ws
  }

  @Test
  fun customerGarageVehicles_carBikeSuv_persistsViaRepositoryAndEnforcesCrossUserAndUnauthIsolation(): Unit = runBlocking {
    val aliceUid = signInTestUser(ALICE_EMAIL)
    val suffix = uidSuffix()
    val carId = "veh_car_$suffix"
    val bikeId = "veh_bike_$suffix"
    val suvId = "veh_suv_$suffix"

    val car = Vehicle(
      id = carId,
      userId = aliceUid,
      customerId = aliceUid,
      make = "Maruti Suzuki",
      model = "Baleno",
      year = 2022,
      type = VehicleType.CAR,
      fuelType = FuelType.PETROL,
      regNumber = "TN 38 CM $suffix",
      odometerKm = 18500,
      isDefault = true
    )
    val bike = Vehicle(
      id = bikeId,
      userId = aliceUid,
      customerId = aliceUid,
      make = "Royal Enfield",
      model = "Hunter 350",
      year = 2023,
      type = VehicleType.BIKE,
      fuelType = FuelType.PETROL,
      regNumber = "TN 38 BK $suffix",
      odometerKm = 7400,
      isDefault = false
    )
    val suv = Vehicle(
      id = suvId,
      userId = aliceUid,
      customerId = aliceUid,
      make = "Mahindra",
      model = "XUV700",
      year = 2024,
      type = VehicleType.SUV,
      fuelType = FuelType.DIESEL,
      regNumber = "TN 38 SV $suffix",
      odometerKm = 12300,
      isDefault = false
    )

    // Exercise real NandhiRepository.addVehicle + updateVehicle
    NandhiRepository.addVehicle(car)
    NandhiRepository.addVehicle(bike)
    NandhiRepository.updateVehicle(suv)

    // Wait for async repository persistDoc writes to land in Firestore emulator
    val aliceDocs = withTimeout(FLOW_TIMEOUT_MS) {
      firestore.collection("vehicles")
        .whereEqualTo("userId", aliceUid)
        .snapshots()
        .first { snap ->
          val ids = snap.documents.map { it.id }.toSet()
          ids.contains(carId) && ids.contains(bikeId) && ids.contains(suvId)
        }
    }
    val parsedVehicles = aliceDocs.documents.mapNotNull { it.toVehicleOrNull() }
    assertTrue(parsedVehicles.any { it.id == carId && it.type == VehicleType.CAR })
    assertTrue(parsedVehicles.any { it.id == bikeId && it.type == VehicleType.BIKE })
    assertTrue(parsedVehicles.any { it.id == suvId && it.type == VehicleType.SUV })

    // Cross-user isolation: Bob cannot read or query Alice's vehicles
    signInTestUser(BOB_EMAIL)
    assertThrowsFirestoreDenied {
      withTimeout(DEFAULT_TIMEOUT_MS) {
        firestore.collection("vehicles").document(carId).get().await()
      }
    }
    assertThrowsFirestoreDenied {
      withTimeout(DEFAULT_TIMEOUT_MS) {
        firestore.collection("vehicles").whereEqualTo("userId", aliceUid).get().await()
      }
    }
    assertThrowsFirestoreDenied {
      withTimeout(FLOW_TIMEOUT_MS) {
        firestore.collection("vehicles").whereEqualTo("userId", aliceUid).snapshots().first()
      }
    }

    // Unauthenticated negative test: flow listener fails with PERMISSION_DENIED
    auth.signOut()
    assertThrowsFirestoreDenied {
      withTimeout(FLOW_TIMEOUT_MS) {
        firestore.collection("vehicles").snapshots().first()
      }
    }

    // Cleanup for Alice
    signInTestUser(ALICE_EMAIL)
    withTimeout(DEFAULT_TIMEOUT_MS) {
      firestore.collection("vehicles").document(carId).delete().await()
      firestore.collection("vehicles").document(bikeId).delete().await()
      firestore.collection("vehicles").document(suvId).delete().await()
    }
    Unit
  }

  @Test
  fun bookingsAndPaymentTamper_customerCanBookAndEditSlotButCannotSelfMarkPaid_workshopStaffCanUpdateStatus(): Unit = runBlocking {
    val suffix = uidSuffix()
    val wsId = "ws_bk_$suffix"
    val ownerUid = signInTestUser(OWNER_EMAIL)
    createWorkshopAsOwner(wsId, ownerUid)

    // Customer creates booking using mapper matching NandhiRepository.createBooking
    val aliceUid = signInTestUser(ALICE_EMAIL)
    val bookingId = "bk_$suffix"
    val testVehicle = Vehicle(
      id = "v_$suffix",
      userId = aliceUid,
      customerId = aliceUid,
      make = "Hyundai",
      model = "Creta",
      year = 2023,
      type = VehicleType.SUV,
      fuelType = FuelType.PETROL,
      regNumber = "TN 38 AA 9090"
    )
    val testService = WorkshopService(
      id = "svc_$suffix",
      categoryId = "cat_1",
      name = "Periodic Service",
      description = "Synthetic oil & filter change",
      durationMinutes = 90,
      standardPrice = 3499
    )
    val booking = Booking(
      id = bookingId,
      bookingNumber = "NBK-$suffix",
      customerId = aliceUid,
      customerName = "Alice",
      customerPhone = "9876500001",
      workshopId = wsId,
      workshopName = "Nandhi Cloud Care",
      workshopPhone = "9876543210",
      workshopLocality = "Peelamedu",
      vehicle = testVehicle,
      services = listOf(testService),
      scheduledDate = "15 Nov 2026",
      scheduledTimeSlot = "09:30 AM - 10:30 AM",
      subtotal = 3499,
      totalAmount = 3499,
      isPaid = false,
      status = BookingStatus.REQUESTED,
      timeline = listOf(
        BookingTimelineItem(
          status = BookingStatus.REQUESTED,
          title = "Booking Requested",
          time = "10:00 AM",
          note = "Awaiting workshop confirmation",
          isCompleted = true
        )
      ),
      createdAt = "13 Nov 2026"
    )
    withTimeout(DEFAULT_TIMEOUT_MS) {
      firestore.collection("bookings").document(bookingId)
        .set(booking.toFirestoreMap())
        .await()
    }

    // Customer updates scheduled time slot
    val slotUpdated = booking.copy(scheduledTimeSlot = "11:30 AM - 12:30 PM")
    withTimeout(DEFAULT_TIMEOUT_MS) {
      firestore.collection("bookings").document(bookingId)
        .set(slotUpdated.toFirestoreMap())
        .await()
    }

    // Customer attempting to self-mark isPaid = true MUST fail
    val tampered = slotUpdated.copy(isPaid = true)
    assertThrowsFirestoreDenied {
      withTimeout(DEFAULT_TIMEOUT_MS) {
        firestore.collection("bookings").document(bookingId)
          .set(tampered.toFirestoreMap())
          .await()
      }
    }

    // Other customer Bob cannot read Alice's booking
    signInTestUser(BOB_EMAIL)
    assertThrowsFirestoreDenied {
      withTimeout(DEFAULT_TIMEOUT_MS) {
        firestore.collection("bookings").document(bookingId).get().await()
      }
    }

    // Workshop owner reads bookings scoped to workshopId and updates status & payment
    signInTestUser(OWNER_EMAIL)
    val wsBookings = withTimeout(DEFAULT_TIMEOUT_MS) {
      firestore.collection("bookings").whereEqualTo("workshopId", wsId).get().await()
    }
    val fetched = wsBookings.documents.firstOrNull { it.id == bookingId }?.toBookingOrNull()
    assertNotNull(fetched)
    assertEquals("11:30 AM - 12:30 PM", fetched?.scheduledTimeSlot)

    val completedAndPaid = fetched!!.copy(
      status = BookingStatus.READY_FOR_PICKUP,
      isPaid = true
    )
    withTimeout(DEFAULT_TIMEOUT_MS) {
      firestore.collection("bookings").document(bookingId)
        .set(completedAndPaid.toFirestoreMap())
        .await()
    }
    Unit
  }

  @Test
  fun workshopTimeSlots_ownerTogglesDisableAndEnableSyncedToCustomer_customerCannotMutate(): Unit = runBlocking {
    val suffix = uidSuffix()
    val wsId = "ws_slot_$suffix"
    val ownerUid = signInTestUser(OWNER_EMAIL)
    val baseWs = createWorkshopAsOwner(wsId, ownerUid)

    // Owner updates disabledTimeSlots & isOpen -> customer reads updated slots in realtime
    val disabledWs = baseWs.copy(
      disabledTimeSlots = listOf("09:30 AM - 10:30 AM"),
      isOpen = false
    )
    withTimeout(DEFAULT_TIMEOUT_MS) {
      firestore.collection("workshops").document(wsId).set(disabledWs.toFirestoreMap()).await()
    }

    signInTestUser(ALICE_EMAIL)
    val observedWs = withTimeout(DEFAULT_TIMEOUT_MS) {
      firestore.collection("workshops").document(wsId).get().await().toWorkshopOrNull()
    }
    assertNotNull(observedWs)
    assertEquals(listOf("09:30 AM - 10:30 AM"), observedWs?.disabledTimeSlots)
    assertFalse(observedWs?.isOpen ?: true)

    // Customer cannot mutate workshop slots
    assertThrowsFirestoreDenied {
      withTimeout(DEFAULT_TIMEOUT_MS) {
        firestore.collection("workshops").document(wsId)
          .update("disabledTimeSlots", emptyList<String>())
          .await()
      }
    }
  }

  @Test
  fun workshopCrmErpHrms_fullCloudRoundtripAndImmutableAuditStockMovements(): Unit = runBlocking {
    val suffix = uidSuffix()
    val wsId = "ws_ops_$suffix"
    val ownerUid = signInTestUser(OWNER_EMAIL)
    createWorkshopAsOwner(wsId, ownerUid)

    // CRM entities
    val crmCust = WorkshopCustomer(
      id = "wc_$suffix",
      workshopId = wsId,
      name = "Suresh Babu",
      phone = "9876511122",
      email = "suresh@example.com",
      address = "RS Puram, Coimbatore",
      vehicles = listOf("TN 38 Q $suffix"),
      totalVisits = 3,
      totalSpend = 8400,
      loyaltyTier = LoyaltyTier.GOLD,
      lastVisitDate = "10 Oct 2026",
      nextDueService = "10 Apr 2027"
    )
    val remLead = ServiceReminderLead(
      id = "rl_$suffix",
      workshopId = wsId,
      customerName = crmCust.name,
      customerPhone = crmCust.phone,
      vehicleName = "Hyundai i20",
      serviceType = "Periodic Service",
      dueDate = "20 Nov 2026",
      status = ReminderLeadStatus.DUE,
      customerId = crmCust.id
    )
    val inquiry = CustomerInquiryLead(
      id = "inq_$suffix",
      workshopId = wsId,
      customerName = "Karthik",
      customerPhone = "9876522233",
      vehicleDescription = "Honda City 2021",
      serviceRequested = "AC Gas Refill",
      estimatedQuote = 1800,
      leadSource = "Phone",
      stage = LeadStage.QUOTATION_SENT,
      createdAt = "13 Nov 2026"
    )
    val feedback = CustomerFeedbackRecord(
      id = "fb_$suffix",
      workshopId = wsId,
      customerId = "cust_1",
      customerName = "Suresh",
      rating = 5,
      serviceTaken = "Periodic Service",
      feedbackText = "Quick delivery",
      status = "PUBLISHED",
      date = "13 Nov 2026"
    )

    // ERP entities
    val bay = WorkshopBay(
      id = "bay_$suffix",
      workshopId = wsId,
      bayNumber = 1,
      name = "Bay 1 Express",
      isOccupied = true
    )
    val part = SparePartInventoryItem(
      id = "part_$suffix",
      workshopId = wsId,
      partNumber = "SKU-$suffix",
      name = "Bosch Oil Filter",
      category = "Filters",
      stockQuantity = 12,
      minReorderThreshold = 4,
      sellingPrice = 450,
      costPrice = 300
    )
    val supplier = Supplier(
      id = "sup_$suffix",
      workshopId = wsId,
      name = "TVS Mobility Parts",
      phone = "9842200001"
    )
    val po = PurchaseOrder(
      id = "po_$suffix",
      poNumber = "PO-$suffix",
      workshopId = wsId,
      supplierId = supplier.id,
      supplierName = supplier.name,
      totalAmount = 6500,
      status = PurchaseOrderStatus.ORDERED
    )
    val expense = WorkshopExpense(
      id = "exp_$suffix",
      workshopId = wsId,
      title = "Air Compressor Belt",
      category = "Maintenance",
      amount = 1850,
      date = "13 Nov 2026",
      paidBy = "Owner"
    )
    val jobCard = JobCard(
      id = "jc_$suffix",
      jobCardNumber = "JC-$suffix",
      workshopId = wsId,
      customerName = "Suresh Babu",
      customerPhone = "9876511122",
      vehicleRegNumber = "TN 38 Q $suffix",
      vehicleMakeModel = "Hyundai i20",
      odometerKm = 42000,
      fuelLevel = "Half",
      assignedBay = "Bay 1 Express",
      assignedTechnician = "Manikandan Tech",
      stage = JobCardStage.IN_PROGRESS,
      customerComplaints = "Engine oil replacement",
      estimatedDeliveryTime = "06:00 PM",
      createdAt = "13 Nov 2026",
      totalEstimatedCost = 2499
    )
    val stockMoveId = "sm_${UUID.randomUUID()}"
    val stockMovement = StockMovement(
      id = stockMoveId,
      partId = part.id,
      type = StockMovementType.OPENING,
      qty = 12,
      reason = "Opening Stock",
      referenceNumber = "OPEN-$suffix",
      workshopId = wsId
    )
    val auditId = "aud_${UUID.randomUUID()}"
    val auditEvent = AuditEvent(
      id = auditId,
      who = "Owner",
      action = "CREATED",
      entityType = "JOB_CARD",
      entityId = jobCard.id,
      reason = "Created JobCard JC-$suffix",
      workshopId = wsId
    )

    // HRMS entities
    val emp = WorkshopEmployee(
      id = "emp_$suffix",
      workshopId = wsId,
      name = "Manikandan Tech",
      role = EmployeeRole.TECHNICIAN,
      phone = "9894011223",
      email = "mani.$suffix@nandhiapp.co.in",
      monthlySalary = 24000,
      commissionPercent = 5.0,
      status = EmployeeWorkStatus.ON_DUTY,
      isActive = true
    )
    val att = DailyAttendanceRecord(
      id = "att_$suffix",
      workshopId = wsId,
      employeeId = emp.id,
      employeeName = emp.name,
      role = emp.role.displayName,
      date = "13 Nov 2026",
      checkInTime = "09:05 AM",
      status = AttendanceStatus.PRESENT
    )
    val leave = LeaveApplication(
      id = "lv_$suffix",
      workshopId = wsId,
      employeeId = emp.id,
      employeeName = emp.name,
      leaveType = "Casual Leave",
      startDate = "18 Nov 2026",
      endDate = "19 Nov 2026",
      reason = "Personal",
      status = ApprovalStatus.PENDING
    )

    withTimeout(DEFAULT_TIMEOUT_MS) {
      firestore.collection("workshopCustomers").document(crmCust.id).set(crmCust.toFirestoreMap()).await()
      firestore.collection("serviceReminderLeads").document(remLead.id).set(remLead.toFirestoreMap()).await()
      firestore.collection("customerInquiries").document(inquiry.id).set(inquiry.toFirestoreMap()).await()
      firestore.collection("customerFeedbacks").document(feedback.id).set(feedback.toFirestoreMap()).await()

      firestore.collection("workshopBays").document(bay.id).set(bay.toFirestoreMap()).await()
      firestore.collection("inventoryItems").document(part.id).set(part.toFirestoreMap()).await()
      firestore.collection("suppliers").document(supplier.id).set(supplier.toFirestoreMap()).await()
      firestore.collection("purchaseOrders").document(po.id).set(po.toFirestoreMap()).await()
      firestore.collection("workshopExpenses").document(expense.id).set(expense.toFirestoreMap()).await()
      firestore.collection("jobCards").document(jobCard.id).set(jobCard.toFirestoreMap()).await()
      firestore.collection("stockMovements").document(stockMoveId).set(stockMovement.toFirestoreMap()).await()
      firestore.collection("auditEvents").document(auditId).set(auditEvent.toFirestoreMap()).await()

      firestore.collection("workshopEmployees").document(emp.id).set(emp.toFirestoreMap()).await()
      firestore.collection("dailyAttendance").document(att.id).set(att.toFirestoreMap()).await()
      firestore.collection("leaveApplications").document(leave.id).set(leave.toFirestoreMap()).await()
    }

    // Verify lossless mapper readback via workshopId query
    withTimeout(DEFAULT_TIMEOUT_MS) {
      val readCust = firestore.collection("workshopCustomers").whereEqualTo("workshopId", wsId).get().await()
        .documents.firstOrNull { it.id == crmCust.id }?.toWorkshopCustomerOrNull()
      assertEquals(crmCust.name, readCust?.name)

      val readBay = firestore.collection("workshopBays").whereEqualTo("workshopId", wsId).get().await()
        .documents.firstOrNull { it.id == bay.id }?.toWorkshopBayOrNull()
      assertEquals(bay.name, readBay?.name)

      val readJc = firestore.collection("jobCards").whereEqualTo("workshopId", wsId).get().await()
        .documents.firstOrNull { it.id == jobCard.id }?.toJobCardOrNull()
      assertEquals(JobCardStage.IN_PROGRESS, readJc?.stage)

      val readEmp = firestore.collection("workshopEmployees").whereEqualTo("workshopId", wsId).get().await()
        .documents.firstOrNull { it.id == emp.id }?.toWorkshopEmployeeOrNull()
      assertEquals(EmployeeRole.TECHNICIAN, readEmp?.role)

      val readLeave = firestore.collection("leaveApplications").whereEqualTo("workshopId", wsId).get().await()
        .documents.firstOrNull { it.id == leave.id }?.toLeaveApplicationOrNull()
      assertEquals(ApprovalStatus.PENDING, readLeave?.status)
    }

    // Immutable stockMovements & auditEvents cannot be modified or deleted even by owner
    assertThrowsFirestoreDenied {
      withTimeout(DEFAULT_TIMEOUT_MS) {
        firestore.collection("stockMovements").document(stockMoveId).update("qty", 99).await()
      }
    }
    assertThrowsFirestoreDenied {
      withTimeout(DEFAULT_TIMEOUT_MS) {
        firestore.collection("stockMovements").document(stockMoveId).delete().await()
      }
    }
    assertThrowsFirestoreDenied {
      withTimeout(DEFAULT_TIMEOUT_MS) {
        firestore.collection("auditEvents").document(auditId).update("action", "TAMPERED").await()
      }
    }
    assertThrowsFirestoreDenied {
      withTimeout(DEFAULT_TIMEOUT_MS) {
        firestore.collection("auditEvents").document(auditId).delete().await()
      }
    }

    // Customer (Alice) cannot read CRM, ERP, or HRMS docs
    signInTestUser(ALICE_EMAIL)
    assertThrowsFirestoreDenied {
      withTimeout(DEFAULT_TIMEOUT_MS) {
        firestore.collection("workshopCustomers").document(crmCust.id).get().await()
      }
    }
    assertThrowsFirestoreDenied {
      withTimeout(DEFAULT_TIMEOUT_MS) {
        firestore.collection("workshopExpenses").document(expense.id).get().await()
      }
    }
    assertThrowsFirestoreDenied {
      withTimeout(DEFAULT_TIMEOUT_MS) {
        firestore.collection("workshopEmployees").document(emp.id).get().await()
      }
    }
    assertThrowsFirestoreDenied {
      withTimeout(DEFAULT_TIMEOUT_MS) {
        firestore.collection("dailyAttendance").document(att.id).get().await()
      }
    }

    // Unauthenticated negative flow assertions
    auth.signOut()
    assertThrowsFirestoreDenied {
      withTimeout(FLOW_TIMEOUT_MS) {
        firestore.collection("jobCards").snapshots().first()
      }
    }
    assertThrowsFirestoreDenied {
      withTimeout(FLOW_TIMEOUT_MS) {
        firestore.collection("workshopEmployees").snapshots().first()
      }
    }
  }

  private companion object {
    const val ALICE_EMAIL = "alice.rule@test.com"
    const val BOB_EMAIL = "bob.rule@test.com"
    const val OWNER_EMAIL = "owner.rule@test.com"
    const val DEFAULT_TIMEOUT_MS = 5000L
    const val FLOW_TIMEOUT_MS = 4000L
  }
}
