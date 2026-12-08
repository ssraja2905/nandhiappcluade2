package com.example

import com.example.data.model.*
import com.example.data.repository.NandhiRepository
import com.example.util.LocationUtils
import org.junit.Assert.*
import org.junit.Test

class WorkshopSyncAndFixesTest {

  @Test
  fun testReleaseTopBaysUpdatesEffectiveOccupancyJobCardsAndHrmsEmployee() {
    val wsId = "ws_1"
    val suffix = System.currentTimeMillis().toString()
    val tech1 = WorkshopEmployee(
      id = "emp_bay_test_1_$suffix",
      workshopId = wsId,
      name = "Ramesh BayTest $suffix",
      phone = "9876500001",
      email = "ramesh.bay1.$suffix@nandhi.in",
      monthlySalary = 18000,
      commissionPercent = 5.0,
      role = EmployeeRole.MASTER_TECHNICIAN,
      status = EmployeeWorkStatus.IN_BAY,
      currentBay = "Bay 1"
    )
    val tech2 = WorkshopEmployee(
      id = "emp_bay_test_2_$suffix",
      workshopId = wsId,
      name = "Suresh BayTest $suffix",
      phone = "9876500002",
      email = "suresh.bay2.$suffix@nandhi.in",
      monthlySalary = 16000,
      commissionPercent = 5.0,
      role = EmployeeRole.TECHNICIAN,
      status = EmployeeWorkStatus.IN_BAY,
      currentBay = "Bay 2"
    )
    NandhiRepository.addEmployee(tech1)
    NandhiRepository.addEmployee(tech2)

    val jc1 = JobCard(
      id = "jc_bay1_$suffix",
      jobCardNumber = "JC-BAY1-$suffix",
      workshopId = wsId,
      customerName = "Bay1 Cust",
      customerPhone = "9000011111",
      vehicleRegNumber = "TN 38 B1 1001",
      vehicleMakeModel = "Hyundai Creta",
      odometerKm = 25000,
      fuelLevel = "1/2",
      assignedBay = "Bay 1",
      bayId = "bay_1",
      assignedTechnician = tech1.name,
      technicianId = tech1.id,
      stage = JobCardStage.IN_PROGRESS,
      customerComplaints = "Alignment",
      estimatedDeliveryTime = "4 PM",
      createdAt = "Today",
      totalEstimatedCost = 1200
    )
    val jc2 = JobCard(
      id = "jc_bay2_$suffix",
      jobCardNumber = "JC-BAY2-$suffix",
      workshopId = wsId,
      customerName = "Bay2 Cust",
      customerPhone = "9000022222",
      vehicleRegNumber = "TN 38 B2 2002",
      vehicleMakeModel = "Maruti Swift",
      odometerKm = 18000,
      fuelLevel = "3/4",
      assignedBay = "Bay 2",
      bayId = "bay_2",
      assignedTechnician = tech2.name,
      technicianId = tech2.id,
      stage = JobCardStage.INSPECTION,
      customerComplaints = "Brake Service",
      estimatedDeliveryTime = "5 PM",
      createdAt = "Today",
      totalEstimatedCost = 1500
    )
    NandhiRepository.createJobCard(jc1)
    NandhiRepository.createJobCard(jc2)

    NandhiRepository.updateBayAllocation("bay_1", true, jc1.jobCardNumber, jc1.vehicleRegNumber, tech1.name, "In Service")
    NandhiRepository.updateBayAllocation("bay_2", true, jc2.jobCardNumber, jc2.vehicleRegNumber, tech2.name, "In Inspection")

    val beforeCount = NandhiRepository.workshopBays.value
      .filter { it.workshopId == wsId }
      .count { it.isEffectivelyOccupied(NandhiRepository.jobCards.value) }
    assertTrue("Bay 1 and Bay 2 should be counted occupied", beforeCount >= 2)

    // Release Bay 1
    NandhiRepository.updateBayAllocation("bay_1", false, null, null, null, "Ready for allocation")
    val bay1After = NandhiRepository.workshopBays.value.first { it.id == "bay_1" }
    val jc1After = NandhiRepository.jobCards.value.first { it.id == jc1.id }
    val emp1After = NandhiRepository.workshopEmployees.value.first { it.id == tech1.id }

    assertFalse("Bay 1 must be marked released", bay1After.isOccupied)
    assertFalse("Bay 1 must no longer be effectively occupied by detached active job card", bay1After.isEffectivelyOccupied(NandhiRepository.jobCards.value))
    assertEquals("Unassigned", jc1After.assignedBay)
    assertEquals(EmployeeWorkStatus.ON_DUTY, emp1After.status)
    assertNull(emp1After.currentBay)

    val midCount = NandhiRepository.workshopBays.value
      .filter { it.workshopId == wsId }
      .count { it.isEffectivelyOccupied(NandhiRepository.jobCards.value) }
    assertEquals(beforeCount - 1, midCount)

    // Release Bay 2
    NandhiRepository.updateBayAllocation("bay_2", false, null, null, null, "Ready for allocation")
    val bay2After = NandhiRepository.workshopBays.value.first { it.id == "bay_2" }
    val jc2After = NandhiRepository.jobCards.value.first { it.id == jc2.id }
    val emp2After = NandhiRepository.workshopEmployees.value.first { it.id == tech2.id }

    assertFalse("Bay 2 must be marked released", bay2After.isOccupied)
    assertFalse(bay2After.isEffectivelyOccupied(NandhiRepository.jobCards.value))
    assertEquals("Unassigned", jc2After.assignedBay)
    assertEquals(EmployeeWorkStatus.ON_DUTY, emp2After.status)
    assertNull(emp2After.currentBay)

    val afterCount = NandhiRepository.workshopBays.value
      .filter { it.workshopId == wsId }
      .count { it.isEffectivelyOccupied(NandhiRepository.jobCards.value) }
    assertEquals(beforeCount - 2, afterCount)

    // Cleanup test records
    NandhiRepository.deleteJobCard(jc1.id)
    NandhiRepository.deleteJobCard(jc2.id)
  }

  @Test
  fun testEditBayTechnicianSyncsToJobCardAndHrmsEmployee() {
    val wsId = "ws_1"
    val suffix = System.currentTimeMillis().toString()
    val techA = WorkshopEmployee(
      id = "emp_edit_a_$suffix",
      workshopId = wsId,
      name = "Tech Alpha $suffix",
      phone = "9876511111",
      email = "alpha.$suffix@nandhi.in",
      monthlySalary = 17000,
      commissionPercent = 4.0,
      role = EmployeeRole.TECHNICIAN,
      status = EmployeeWorkStatus.ON_DUTY
    )
    val techB = WorkshopEmployee(
      id = "emp_edit_b_$suffix",
      workshopId = wsId,
      name = "Tech Beta $suffix",
      phone = "9876522222",
      email = "beta.$suffix@nandhi.in",
      monthlySalary = 17000,
      commissionPercent = 4.0,
      role = EmployeeRole.TECHNICIAN,
      status = EmployeeWorkStatus.ON_DUTY
    )
    NandhiRepository.addEmployee(techA)
    NandhiRepository.addEmployee(techB)

    val testBayId = "bay_sync_test_$suffix"
    val testBay = WorkshopBay(
      id = testBayId,
      workshopId = wsId,
      bayNumber = 88,
      name = "Bay 88 - Sync Test",
      isOccupied = true,
      currentJobCardNumber = "JC-SYNC-$suffix",
      currentVehicleReg = "TN 38 SY 8888",
      assignedTechnicianName = techA.name,
      statusNote = "Busy"
    )
    NandhiRepository.addWorkshopBay(testBay)

    val jc = JobCard(
      id = "jc_sync_$suffix",
      jobCardNumber = "JC-SYNC-$suffix",
      workshopId = wsId,
      customerName = "Sync Customer",
      customerPhone = "9000088888",
      vehicleRegNumber = "TN 38 SY 8888",
      vehicleMakeModel = "Tata Nexon",
      odometerKm = 14000,
      fuelLevel = "1/2",
      assignedBay = testBay.name,
      bayId = testBayId,
      assignedTechnician = techA.name,
      technicianId = techA.id,
      stage = JobCardStage.IN_PROGRESS,
      customerComplaints = "AC check",
      estimatedDeliveryTime = "6 PM",
      createdAt = "Today",
      totalEstimatedCost = 2000
    )
    NandhiRepository.createJobCard(jc)

    // Edit bay from Tech A to Tech B
    NandhiRepository.updateWorkshopBay(testBay.copy(assignedTechnicianName = techB.name))

    val jcAfter = NandhiRepository.jobCards.value.first { it.id == jc.id }
    val empAAfter = NandhiRepository.workshopEmployees.value.first { it.id == techA.id }
    val empBAfter = NandhiRepository.workshopEmployees.value.first { it.id == techB.id }

    assertEquals("Active JobCard must sync new bay technician", techB.name, jcAfter.assignedTechnician)
    assertEquals("Previous technician must return to ON_DUTY", EmployeeWorkStatus.ON_DUTY, empAAfter.status)
    assertEquals("Assigned technician must move to IN_BAY", EmployeeWorkStatus.IN_BAY, empBAfter.status)
    assertEquals(testBay.name, empBAfter.currentBay)

    // Cleanup
    NandhiRepository.deleteWorkshopBay(testBayId)
    NandhiRepository.deleteJobCard(jc.id)
  }

  @Test
  fun testWorkshopCustomerEditCascadesAcrossCrmErpAndBookings() {
    val wsId = "ws_1"
    val suffix = System.currentTimeMillis().toString()
    val oldPhone = "98880${suffix.takeLast(5)}"
    val newPhone = "99990${suffix.takeLast(5)}"

    val customer = WorkshopCustomer(
      id = "wc_cascade_$suffix",
      workshopId = wsId,
      name = "Vikram Old $suffix",
      phone = oldPhone,
      email = "vikram.old.$suffix@example.com",
      address = "Madurai",
      vehicles = listOf("Creta • TN 58 AA 1111"),
      totalVisits = 1,
      totalSpend = 2500,
      loyaltyTier = LoyaltyTier.SILVER,
      lastVisitDate = "Today",
      nextDueService = "In 3 Months"
    )
    NandhiRepository.addWorkshopCustomer(customer)

    val rem = ServiceReminderLead(
      id = "srl_cascade_$suffix",
      workshopId = wsId,
      customerId = customer.id,
      customerName = customer.name,
      customerPhone = oldPhone,
      vehicleName = "Creta",
      serviceType = "Periodic Service",
      dueDate = "Tomorrow",
      status = ReminderLeadStatus.DUE
    )
    NandhiRepository.addServiceReminderLead(rem)

    val inq = CustomerInquiryLead(
      id = "inq_cascade_$suffix",
      workshopId = wsId,
      customerName = customer.name,
      customerPhone = oldPhone,
      vehicleDescription = "Creta",
      serviceRequested = "Wheel Alignment",
      estimatedQuote = 900,
      leadSource = "Call",
      stage = LeadStage.NEW_INQUIRY,
      createdAt = "Today"
    )
    NandhiRepository.addCustomerInquiry(inq)

    val jc = JobCard(
      id = "jc_cascade_$suffix",
      jobCardNumber = "JC-CAS-$suffix",
      workshopId = wsId,
      customerId = customer.id,
      customerName = customer.name,
      customerPhone = oldPhone,
      vehicleRegNumber = "TN 58 AA 1111",
      vehicleMakeModel = "Creta",
      odometerKm = 22000,
      fuelLevel = "1/2",
      assignedBay = "Unassigned",
      assignedTechnician = "Unassigned",
      stage = JobCardStage.CHECK_IN,
      customerComplaints = "Vibration",
      estimatedDeliveryTime = "4 PM",
      createdAt = "Today",
      totalEstimatedCost = 1000
    )
    NandhiRepository.createJobCard(jc)

    val fb = CustomerFeedbackRecord(
      id = "fb_cascade_$suffix",
      workshopId = wsId,
      customerId = customer.id,
      customerName = customer.name,
      rating = 5,
      serviceTaken = "Wheel Alignment",
      feedbackText = "Great service",
      status = "Published",
      date = "Today"
    )
    NandhiRepository.addCustomerFeedback(fb)

    val newName = "Vikram New $suffix"
    NandhiRepository.updateWorkshopCustomer(customer.copy(name = newName, phone = newPhone))

    val remAfter = NandhiRepository.serviceReminderLeads.value.first { it.id == rem.id }
    val inqAfter = NandhiRepository.customerInquiries.value.first { it.id == inq.id }
    val jcAfter = NandhiRepository.jobCards.value.first { it.id == jc.id }
    val fbAfter = NandhiRepository.customerFeedbacks.value.first { it.id == fb.id }

    assertEquals(newName, remAfter.customerName)
    assertEquals(newPhone, remAfter.customerPhone)
    assertEquals(newName, inqAfter.customerName)
    assertEquals(newPhone, inqAfter.customerPhone)
    assertEquals(newName, jcAfter.customerName)
    assertEquals(newPhone, jcAfter.customerPhone)
    assertEquals(newName, fbAfter.customerName)

    // Cleanup
    NandhiRepository.deleteServiceReminderLead(rem.id)
    NandhiRepository.deleteCustomerInquiry(inq.id)
    NandhiRepository.deleteJobCard(jc.id)
    NandhiRepository.deleteWorkshopCustomer(customer.id)
  }

  @Test
  fun testHrmsAttendanceAndLeaveApprovalSyncEmployeeStatusAndBalance() {
    val wsId = "ws_1"
    val suffix = System.currentTimeMillis().toString()
    val emp = WorkshopEmployee(
      id = "emp_hrms_$suffix",
      workshopId = wsId,
      name = "Aravind Leave $suffix",
      phone = "9876544444",
      email = "aravind.$suffix@nandhi.in",
      monthlySalary = 16500,
      commissionPercent = 4.0,
      role = EmployeeRole.TECHNICIAN,
      status = EmployeeWorkStatus.ON_DUTY,
      leaveBalance = 12
    )
    NandhiRepository.addEmployee(emp)

    val leaveApp = LeaveApplication(
      id = "leave_test_$suffix",
      workshopId = wsId,
      employeeId = emp.id,
      employeeName = emp.name,
      leaveType = "Casual Leave",
      startDate = "Tomorrow",
      endDate = "Tomorrow",
      reason = "Family function",
      status = ApprovalStatus.PENDING,
      leaveBalanceRemaining = emp.leaveBalance
    )
    NandhiRepository.submitLeaveApplication(leaveApp)

    NandhiRepository.reviewLeaveApplication(
      applicationId = leaveApp.id,
      status = ApprovalStatus.APPROVED,
      reviewedBy = "Workshop Owner",
      reviewReason = "Approved"
    )

    val empAfter = NandhiRepository.workshopEmployees.value.first { it.id == emp.id }
    val leaveAfter = NandhiRepository.leaveApplications.value.first { it.id == leaveApp.id }

    assertEquals(ApprovalStatus.APPROVED, leaveAfter.status)
    assertEquals(11, empAfter.leaveBalance)
    assertEquals(11, leaveAfter.leaveBalanceRemaining)
    assertEquals(EmployeeWorkStatus.ON_LEAVE, empAfter.status)

    // Mark present again and verify ON_DUTY sync
    NandhiRepository.markAttendance(employeeId = emp.id, status = AttendanceStatus.PRESENT)
    val empPresent = NandhiRepository.workshopEmployees.value.first { it.id == emp.id }
    assertEquals(EmployeeWorkStatus.ON_DUTY, empPresent.status)
  }

  @Test
  fun testTamilNaduLocationSyncUpdatesCoordinatesAndCustomerDistance() {
    val madurai = LocationUtils.findTamilNaduCity("Madurai")
    val chennai = LocationUtils.findTamilNaduCity("Chennai")
    assertNotNull("Madurai must be present in TN cities list", madurai)
    assertNotNull("Chennai must be present in TN cities list", chennai)
    assertTrue("TN cities catalog should contain all major districts", LocationUtils.tamilNaduCities.size >= 38)

    val originalWs = NandhiRepository.workshops.value.first { it.id == "ws_1" }
    val originalLoc = NandhiRepository.currentLocation.value

    // Set customer location to Chennai
    NandhiRepository.setLocation("Chennai, Tamil Nadu")

    // Update ws_1 workshop location to Madurai via Profile Update
    NandhiRepository.updateWorkshopProfile(
      workshopId = "ws_1",
      update = WorkshopProfileUpdate(
        name = originalWs.name,
        ownerName = originalWs.ownerName,
        phone = originalWs.phone,
        email = originalWs.email,
        address = "Bypass Road, Kalavasal",
        locality = "Kalavasal",
        city = "Madurai",
        state = "Tamil Nadu",
        pincode = "625016",
        latitude = madurai!!.latitude,
        longitude = madurai.longitude,
        openingHours = originalWs.openingHours,
        weeklyHolidays = originalWs.weeklyHolidays,
        about = originalWs.about,
        gstNumber = originalWs.gstNumber,
        amenities = originalWs.amenities,
        isDoorstepAvailable = originalWs.isDoorstepAvailable
      )
    )

    val updatedWs = NandhiRepository.workshops.value.first { it.id == "ws_1" }
    assertEquals("Madurai", updatedWs.city)
    assertEquals("Kalavasal", updatedWs.locality)
    assertEquals(madurai.latitude, updatedWs.latitude, 0.001)
    assertEquals(madurai.longitude, updatedWs.longitude, 0.001)
    assertTrue("Distance between Chennai and Madurai should be > 300 km", updatedWs.distanceKm > 300.0)

    // Customer moving to Madurai should see very small distance
    NandhiRepository.setLocation("Madurai, Tamil Nadu")
    val wsNearMadurai = NandhiRepository.getApprovedWorkshopsForCustomers().first { it.id == "ws_1" }
    assertTrue("Distance in Madurai should be < 20 km", wsNearMadurai.distanceKm < 20.0)

    // Restore original location & workshop coords cleanly
    NandhiRepository.updateWorkshopProfile(
      workshopId = "ws_1",
      update = WorkshopProfileUpdate(
        name = originalWs.name,
        ownerName = originalWs.ownerName,
        phone = originalWs.phone,
        email = originalWs.email,
        address = originalWs.address,
        locality = originalWs.locality,
        city = originalWs.city,
        state = originalWs.state,
        pincode = originalWs.pincode,
        latitude = originalWs.latitude,
        longitude = originalWs.longitude,
        openingHours = originalWs.openingHours,
        weeklyHolidays = originalWs.weeklyHolidays,
        about = originalWs.about,
        gstNumber = originalWs.gstNumber,
        amenities = originalWs.amenities,
        isDoorstepAvailable = originalWs.isDoorstepAvailable
      )
    )
    NandhiRepository.setLocation(originalLoc)
  }
}
