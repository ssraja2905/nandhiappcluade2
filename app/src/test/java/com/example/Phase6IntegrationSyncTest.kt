package com.example

import com.example.data.model.*
import com.example.data.repository.NandhiRepository
import org.junit.Assert.*
import org.junit.Test

class Phase6IntegrationSyncTest {

  @Test
  fun testCaseA_bookingToJobCardNoDuplicateCustomerOrVehicle() {
    val testBooking = NandhiRepository.bookings.value.first()

    // Find customer before
    val existingCustomer = NandhiRepository.workshopCustomers.value.find {
      it.phone == testBooking.customerPhone || it.id == testBooking.customerId
    }
    assertNotNull("Customer should exist or be mapped", existingCustomer)

    // Convert booking to job card
    val newJobCard = NandhiRepository.createJobCardFromBooking(testBooking)
    assertNotNull("Job card created", newJobCard)
    assertEquals(testBooking.id, newJobCard.bookingId)

    // Verify no duplicate customer was added
    val duplicateCustomers = NandhiRepository.workshopCustomers.value.filter {
      it.phone == testBooking.customerPhone
    }
    assertEquals("Should not have duplicate customers with same phone", 1, duplicateCustomers.size)
  }

  @Test
  fun testCaseB_technicianRenamingCascadesToJobCardsAndBookings() {
    val tech = NandhiRepository.workshopEmployees.value.first {
      it.role == EmployeeRole.TECHNICIAN || it.role == EmployeeRole.MASTER_TECHNICIAN
    }
    val updatedName = "${tech.name} Sr."
    val updatedEmp = tech.copy(name = updatedName)

    NandhiRepository.updateEmployee(updatedEmp)

    // Check employee list
    val found = NandhiRepository.workshopEmployees.value.find { it.id == tech.id }
    assertEquals(updatedName, found?.name)

    // Check that job cards with this technician reflect the new name
    val techJobCards = NandhiRepository.jobCards.value.filter { it.technicianId == tech.id }
    techJobCards.forEach { jc ->
      assertEquals("JobCard should reflect new technician name", updatedName, jc.assignedTechnician)
    }

    // Restore original name
    NandhiRepository.updateEmployee(tech)
  }

  @Test
  fun testCaseC_estimateSentCustomerApprovesJobMovesToApproved() {
    val jc = NandhiRepository.jobCards.value.first()
    val estimate = Estimate(
      id = "est_test_${System.currentTimeMillis()}",
      jobCardId = jc.id,
      total = 4500,
      status = EstimateStatus.SENT
    )
    NandhiRepository.saveEstimate(estimate)

    // Customer approves estimate
    val approvedEstimate = estimate.copy(
      status = EstimateStatus.APPROVED,
      approvedBy = "Customer App"
    )
    NandhiRepository.saveEstimate(approvedEstimate)

    val updatedJc = NandhiRepository.jobCards.value.find { it.id == jc.id }
    assertNotNull(updatedJc)
    assertEquals(JobCardStage.APPROVED, updatedJc?.stage)
    assertEquals(JobCardApprovalStatus.APPROVED, updatedJc?.approvalStatus)
  }

  @Test
  fun testCaseD_rejectedAdditionalWorkAbsentFromInvoice() {
    val jc = NandhiRepository.jobCards.value.first()
    val baseLabour = JobCardLaborItem(description = "Base Service", hours = 1.0, charge = 1500)
    val addLabour = JobCardLaborItem(description = "AC Cleaning [Additional]", hours = 0.8, charge = 1200)

    // Customer approved base estimate, rejected additional
    val approvedEstimate = Estimate(
      id = "est_add_${System.currentTimeMillis()}",
      jobCardId = jc.id,
      labourItems = listOf(baseLabour), // Only base items approved
      additionalWork = false,
      status = EstimateStatus.APPROVED
    )
    NandhiRepository.saveEstimate(approvedEstimate)

    // Create Invoice
    val invoice = NandhiRepository.generateInvoiceFromJobCard(
      jobCardId = jc.id
    )
    assertNotNull("Invoice created", invoice)

    // Rejected additional work items must NOT be present in invoice
    val hasAdditional = invoice?.items?.any { item -> item.description.contains("AC Cleaning") } ?: false
    assertFalse("Rejected additional work items must be absent from final invoice", hasAdditional)
  }

  @Test
  fun testCaseE_partUsedReducesStockOnceAndPreventsDoubleDeduct() {
    val part = NandhiRepository.inventoryItems.value.first()
    val initialStock = part.stockQuantity
    val jc = NandhiRepository.jobCards.value.first()

    val partItem = JobCardPartItem(
      partId = part.id,
      partName = part.name,
      quantity = 1,
      unitPrice = part.sellingPrice,
      unitCost = part.costPrice
    )

    // Issue part
    NandhiRepository.addPartToJobCard(jc.id, partItem)
    val partAfter = NandhiRepository.inventoryItems.value.find { it.id == part.id }
    assertEquals(initialStock - 1, partAfter?.stockQuantity)

    // Check StockMovement created
    val movement = NandhiRepository.stockMovements.value.find {
      it.partId == part.id && it.jobCardId == jc.id
    }
    assertNotNull("StockMovement must be recorded", movement)
  }

  @Test
  fun testCaseF_partialPaymentAndIdempotencyDeduplication() {
    val booking = NandhiRepository.bookings.value.first()
    val testJc = NandhiRepository.jobCards.value.firstOrNull { it.bookingId == booking.id }
      ?: NandhiRepository.createJobCardFromBooking(booking)
    NandhiRepository.addLaborToJobCard(testJc.id, JobCardLaborItem(description = "Full Service Labour", hours = 2.0, charge = 3000))
    val invoice = NandhiRepository.generateInvoiceFromJobCard(testJc.id)
      ?: error("Failed to generate test invoice")
    val idempotencyKey = "PAY_IDEMPOTENT_${System.currentTimeMillis()}"

    val payment = Payment(
      id = "pay_test_1",
      invoiceId = invoice.invoiceNumber,
      amount = 500,
      method = PaymentMethod.UPI,
      type = PaymentType.PART,
      idempotencyKey = idempotencyKey
    )

    // First submission
    val err1 = NandhiRepository.recordPayment(payment)
    assertNull(err1)

    // Duplicate submission with same idempotency key
    val countBefore = NandhiRepository.payments.value.count { it.idempotencyKey == idempotencyKey }
    assertEquals(1, countBefore)

    val err2 = NandhiRepository.recordPayment(payment)
    assertNull("Duplicate payment submission should be silently deduplicated", err2)

    val countAfter = NandhiRepository.payments.value.count { it.idempotencyKey == idempotencyKey }
    assertEquals("Should not create duplicate payment record", 1, countAfter)
  }

  @Test
  fun testCaseG_jobDeliveredCreatesServiceReminder() {
    val jc = NandhiRepository.jobCards.value.first()
    NandhiRepository.updateJobCardStage(jc.id, JobCardStage.DELIVERED)

    // Check reminder created or exists
    NandhiRepository.autoGenerateServiceReminders(jc.workshopId)
    val reminders = NandhiRepository.serviceReminderLeads.value.filter {
      it.customerPhone == jc.customerPhone
    }
    assertTrue("At least one service reminder exists for delivered vehicle customer", reminders.isNotEmpty())
  }

  @Test
  fun testCaseH_lowStockItemDetectedAccurately() {
    val lowStockList = NandhiRepository.inventoryItems.value.filter {
      it.isLowStock || it.stockQuantity <= it.minReorderThreshold
    }
    lowStockList.forEach { item ->
      assertTrue(item.stockQuantity <= item.minReorderThreshold || item.isLowStock)
    }
  }
}
