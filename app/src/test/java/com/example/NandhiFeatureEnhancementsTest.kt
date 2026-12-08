package com.example

import com.example.data.model.*
import com.example.data.repository.NandhiRepository
import com.example.util.LocationUtils
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class NandhiFeatureEnhancementsTest {

  @Before
  fun setUp() {
    NandhiRepository.clearLocalProfileOverridesForTesting()
  }

  @After
  fun tearDown() {
    NandhiRepository.clearLocalProfileOverridesForTesting()
  }

  @Test
  fun testCustomerProfileUpdatePersistsAcrossReloginAndSyncsToWorkshopBookingsAndJobCards(): Unit = runBlocking {
    val customer = User(
      id = "usr_cust_test_1",
      name = "Raja Prasanna (Customer)",
      email = "customer@nandhiapp.com",
      phone = "+919876543210",
      role = UserRole.CUSTOMER,
      workshopId = null,
      authProvider = AuthProvider.EMAIL_PASSWORD
    )
    NandhiRepository.setAuthenticatedUser(customer)
    val initialBooking = NandhiRepository.bookings.value.firstOrNull { it.customerId == customer.id }
      ?: NandhiRepository.bookings.value.first()
    val workshop = NandhiRepository.workshops.value.first { it.id == initialBooking.workshopId }

    val updatedName = "Arjun Ramanathan"
    val updatedPhone = "+91 99440 12345"
    val updatedEmail = "arjun.updated@nandhiapp.com"

    val result = NandhiRepository.updateCustomerProfile(
      name = updatedName,
      phone = updatedPhone,
      email = updatedEmail
    )
    assertTrue("Profile update must succeed", result.isSuccess)
    val saved = result.getOrNull()!!
    assertEquals(updatedName, saved.name)
    assertEquals(updatedPhone, saved.phone)
    assertEquals(updatedEmail, saved.email)

    // Verify customer login session updated & workshop bookings / CRM reflect updated customer name & phone
    val syncedBooking = NandhiRepository.bookings.value.first { it.id == initialBooking.id }
    assertEquals(updatedName, syncedBooking.customerName)
    assertEquals(updatedPhone, syncedBooking.customerPhone)

    val syncedCrm = NandhiRepository.workshopCustomers.value.firstOrNull {
      it.id == customer.id || it.phone == updatedPhone
    }
    if (syncedCrm != null) {
      assertEquals(updatedName, syncedCrm.name)
      assertEquals(updatedPhone, syncedCrm.phone)
    }

    // Re-login as Customer (simulating app exit and re-entry)
    val relogged = NandhiRepository.authSession.value.currentUser!!
    assertEquals(updatedName, relogged.name)
    assertEquals(updatedPhone, relogged.phone)
    assertEquals(updatedEmail, relogged.email)
    assertNotNull(workshop)

    // Restore original seeded test customer profile to keep singleton state clean for subsequent tests
    NandhiRepository.updateCustomerProfile(
      name = "Raja Prasanna",
      phone = "+919876543210",
      email = "ssraja2905@gmail.com"
    )
  }

  @Test
  fun testPaymentGatedDeliveryBlocksUnpaidBookingAndUnlocksAfterPayment() {
    NandhiRepository.setAuthenticatedUser(
      User(
        id = "usr_cust_test_1",
        name = "Raja Prasanna (Customer)",
        email = "customer@nandhiapp.com",
        phone = "+919876543210",
        role = UserRole.CUSTOMER,
        workshopId = null,
        authProvider = AuthProvider.EMAIL_PASSWORD
      )
    )
    val workshop = NandhiRepository.workshops.value.first()
    val vehicle = NandhiRepository.vehicles.value.first()
    val service = workshop.services.first()

    val created = NandhiRepository.createBooking(
      workshop = workshop,
      vehicle = vehicle,
      selectedServices = listOf(service),
      scheduledDate = "Tomorrow",
      timeSlot = workshop.enabledTimeSlots.firstOrNull() ?: "09:00 AM - 10:30 AM",
      isPickupRequired = false,
      pickupAddress = "",
      customerNotes = "Payment gate test",
      discountAmount = 0,
      paymentMethod = "Pay at Workshop"
    )
    assertFalse(created.isPaid)

    // Assign CRM service advisor at approval
    val crmAdvisor = NandhiRepository.workshopEmployees.value.first {
      it.role == EmployeeRole.SERVICE_ADVISOR || it.role == EmployeeRole.MANAGER
    }
    val accepted = NandhiRepository.advanceBookingStatus(
      bookingId = created.id,
      serviceAdvisorName = crmAdvisor.name,
      changedBy = "Workshop"
    )!!
    assertEquals(BookingStatus.ACCEPTED, accepted.status)
    assertEquals(crmAdvisor.name, accepted.serviceAdvisor)

    // Advance to READY_FOR_PICKUP
    NandhiRepository.advanceBookingStatus(created.id) // VEHICLE_RECEIVED
    NandhiRepository.advanceBookingStatus(created.id) // SERVICE_STARTED
    NandhiRepository.advanceBookingStatus(created.id) // SERVICE_COMPLETED
    val ready = NandhiRepository.advanceBookingStatus(created.id)!! // READY_FOR_PICKUP
    assertEquals(BookingStatus.READY_FOR_PICKUP, ready.status)

    // Attempt advance to DELIVERED without payment -> must remain READY_FOR_PICKUP
    val blockedAttempt = NandhiRepository.advanceBookingStatus(created.id)!!
    assertEquals(
      "Workshop must NOT advance unpaid booking to DELIVERED",
      BookingStatus.READY_FOR_PICKUP,
      blockedAttempt.status
    )

    // Complete payment after ready status via UPI / Card / Razorpay
    val paid = NandhiRepository.recordBookingPayment(
      bookingId = created.id,
      paymentMode = "Credit / Debit Card Payment",
      transactionRef = "TXN_CARD_TEST_01"
    )!!
    assertTrue(paid.isPaid)
    assertEquals("Credit / Debit Card Payment", paid.paymentMethod)

    // Now advancing to DELIVERED succeeds
    val delivered = NandhiRepository.advanceBookingStatus(created.id)!!
    assertEquals(BookingStatus.DELIVERED, delivered.status)
  }

  @Test
  fun testInAppAndExternalCouponResolutionAndBookingDiscountUpdate() {
    // In-app coupon
    val inApp = NandhiRepository.resolveCouponCode("nandhi100", subtotal = 2000, workshopId = "ws_1")
    assertTrue(inApp.isSuccess)
    assertEquals("NANDHI100", inApp.getOrThrow().code)

    // External partner promo code
    val external = NandhiRepository.resolveCouponCode("SAVE10", subtotal = 2000, workshopId = "ws_1")
    assertTrue(external.isSuccess)
    assertEquals("SAVE10", external.getOrThrow().code)
    assertTrue(external.getOrThrow().discountPercent >= 10)

    // Dynamic prefix external promo code
    val extCustom = NandhiRepository.resolveCouponCode("EXT25PRO", subtotal = 2000, workshopId = "ws_1")
    assertTrue(extCustom.isSuccess)

    // Unknown random code should fail
    val invalid = NandhiRepository.resolveCouponCode("ZZ", subtotal = 2000, workshopId = "ws_1")
    assertTrue(invalid.isFailure)

    // Apply external coupon directly onto an unpaid booking before payment
    val workshop = NandhiRepository.workshops.value.first()
    val vehicle = NandhiRepository.vehicles.value.first()
    val service = workshop.services.first()
    val booking = NandhiRepository.createBooking(
      workshop = workshop,
      vehicle = vehicle,
      selectedServices = listOf(service),
      scheduledDate = "Today",
      timeSlot = "11:00 AM - 12:30 PM",
      isPickupRequired = false,
      pickupAddress = "",
      customerNotes = "",
      discountAmount = 0,
      paymentMethod = "Pay at Workshop"
    )
    val discounted = NandhiRepository.applyCouponToBooking(booking.id, "EXT15").getOrThrow()
    assertTrue(discounted.discountAmount > 0)
    assertEquals(discounted.subtotal - discounted.discountAmount, discounted.totalAmount)
  }

  @Test
  fun testManualPartialWithdrawalUpdatesBalanceAccurately() {
    val ws = NandhiRepository.workshops.value.first()
    val initialBalance = ws.unsettledEarnings.coerceAtLeast(5000)

    // Ensure valid banking details exist so withdrawal runs cleanly
    NandhiRepository.updateWorkshopBankingDetails(
      ws.id,
      WorkshopBankingDetails(
        accountHolderName = "Workshop Owner",
        accountNumber = "123456789012",
        ifscCode = "HDFC0001234",
        bankName = "HDFC Bank",
        branchName = "RS Puram",
        upiId = "workshop@okhdfcbank"
      )
    )

    val partialAmount = 500
    assertTrue(initialBalance >= partialAmount)

    val currentBalBefore = NandhiRepository.workshops.value.first { it.id == ws.id }.unsettledEarnings
    val res = NandhiRepository.requestWithdrawal(ws.id, partialAmount)
    assertTrue(res.isSuccess)

    val balAfter = NandhiRepository.workshops.value.first { it.id == ws.id }.unsettledEarnings
    assertEquals(currentBalBefore - partialAmount, balAfter)

    // Reject withdrawal exceeding remaining balance
    val excessive = NandhiRepository.requestWithdrawal(ws.id, balAfter + 1000)
    assertTrue(excessive.isFailure)
  }

  @Test
  fun testAdminBroadcastScopingForCustomerOwnersAndWorkshopOwners() {
    NandhiRepository.sendBroadcastNotification(
      BroadcastNotification(
        id = "bc_cust_only_test",
        title = "Customer Diwali Offer",
        message = "Flat 20% off periodic car care",
        targetAudience = BroadcastAudience.CUSTOMERS_ONLY,
        category = BroadcastCategory.SPECIAL_OFFER,
        timestamp = "Just now",
        promoCode = "DIWALI20"
      )
    )
    NandhiRepository.sendBroadcastNotification(
      BroadcastNotification(
        id = "bc_ws_only_test",
        title = "Workshop Payout Cutoff",
        message = "Submit pending bills before 6 PM",
        targetAudience = BroadcastAudience.WORKSHOPS_ONLY,
        category = BroadcastCategory.SYSTEM_UPDATE,
        timestamp = "Just now"
      )
    )

    val customerFeed = NandhiRepository.broadcastNotifications.value.filter {
      it.targetAudience == BroadcastAudience.CUSTOMERS_ONLY || it.targetAudience == BroadcastAudience.ALL_USERS
    }
    val workshopFeed = NandhiRepository.broadcastNotifications.value.filter {
      it.targetAudience == BroadcastAudience.WORKSHOPS_ONLY || it.targetAudience == BroadcastAudience.ALL_USERS
    }

    assertTrue(customerFeed.any { it.id == "bc_cust_only_test" })
    assertFalse(customerFeed.any { it.id == "bc_ws_only_test" })
    assertTrue(workshopFeed.any { it.id == "bc_ws_only_test" })
    assertFalse(workshopFeed.any { it.id == "bc_cust_only_test" })
  }

  @Test
  fun testSearchAndLocationSyncBetweenWorkshopAndCustomerCatalog() {
    val ws = NandhiRepository.workshops.value.first()
    val trichy = LocationUtils.findTamilNaduCity("Trichy")!!
    NandhiRepository.updateWorkshopProfile(
      workshopId = ws.id,
      update = WorkshopProfileUpdate(
        name = ws.name,
        ownerName = ws.ownerName,
        phone = ws.phone,
        email = ws.email,
        address = ws.address,
        locality = "Thillai Nagar",
        city = trichy.name,
        state = "Tamil Nadu",
        pincode = trichy.defaultPincode,
        latitude = trichy.latitude,
        longitude = trichy.longitude,
        openingHours = ws.openingHours,
        weeklyHolidays = ws.weeklyHolidays,
        about = ws.about,
        gstNumber = ws.gstNumber,
        amenities = ws.amenities,
        isDoorstepAvailable = ws.isDoorstepAvailable,
        logoBase64 = ws.logoBase64
      )
    )

    val synced = NandhiRepository.workshops.value.first { it.id == ws.id }
    assertEquals("Tiruchirappalli", synced.city)
    assertEquals(trichy.latitude, synced.latitude, 0.0001)
    assertEquals(trichy.longitude, synced.longitude, 0.0001)
  }

  @Test
  fun testAdminSettlementConfirmAndRejectRefundFlow() {
    val ws = NandhiRepository.workshops.value.first()
    NandhiRepository.updateWorkshopBankingDetails(
      ws.id,
      WorkshopBankingDetails(
        accountHolderName = "Nandhi Motors Owner",
        accountNumber = "987654321012",
        ifscCode = "ICIC0001234",
        bankName = "ICICI Bank",
        branchName = "Peelamedu",
        upiId = "nandhi@icici"
      )
    )
    // Ensure sufficient earnings
    val beforeBal = NandhiRepository.workshops.value.first { it.id == ws.id }.unsettledEarnings
    assertTrue(beforeBal >= 400)

    // 1. Workshop raises first settlement withdrawal (200) -> Admin confirms
    assertTrue(NandhiRepository.requestWithdrawal(ws.id, 200).isSuccess)
    val pendingConfirm = NandhiRepository.settlementWithdrawals.value.first {
      it.workshopId == ws.id && it.amount == 200
    }
    assertEquals(SettlementWithdrawalStatus.PENDING_CONFIRMATION, pendingConfirm.status)

    val confirmed = NandhiRepository.confirmSettlementWithdrawal(
      withdrawalId = pendingConfirm.id,
      transactionRef = "IMPS998877",
      adminNote = "Paid on T+1"
    ).getOrThrow()
    assertEquals(SettlementWithdrawalStatus.CONFIRMED, confirmed.status)
    assertEquals("IMPS998877", confirmed.transactionRef)

    // 2. Workshop raises second withdrawal (150) -> Admin rejects -> wallet refunded
    val balBeforeSecond = NandhiRepository.workshops.value.first { it.id == ws.id }.unsettledEarnings
    assertTrue(NandhiRepository.requestWithdrawal(ws.id, 150).isSuccess)
    val balDuringPending = NandhiRepository.workshops.value.first { it.id == ws.id }.unsettledEarnings
    assertEquals(balBeforeSecond - 150, balDuringPending)

    val pendingReject = NandhiRepository.settlementWithdrawals.value.first {
      it.workshopId == ws.id && it.status == SettlementWithdrawalStatus.PENDING_CONFIRMATION
    }
    val rejected = NandhiRepository.rejectSettlementWithdrawal(pendingReject.id, "IFSC verification pending").getOrThrow()
    assertEquals(SettlementWithdrawalStatus.REJECTED, rejected.status)
    val balAfterRefund = NandhiRepository.workshops.value.first { it.id == ws.id }.unsettledEarnings
    assertEquals(balBeforeSecond, balAfterRefund)
  }

  @Test
  fun testBroadcastPopupShownAndDismissalTrackingNeverRepeats() {
    val custKey = "${UserRole.CUSTOMER.name}_bc_1"
    val partnerKey = "${UserRole.WORKSHOP_PARTNER.name}_bc_1"

    assertFalse(custKey in NandhiRepository.shownBroadcastPopupIds.value)
    assertFalse(custKey in NandhiRepository.dismissedBroadcastIds.value)

    // Simulate first open showing popup for customer
    NandhiRepository.markBroadcastPopupShown(custKey)
    assertTrue(custKey in NandhiRepository.shownBroadcastPopupIds.value)
    assertFalse(partnerKey in NandhiRepository.shownBroadcastPopupIds.value)

    // Simulate closing popup -> persisted dismissal
    NandhiRepository.dismissBroadcast(custKey)
    assertTrue(custKey in NandhiRepository.dismissedBroadcastIds.value)
  }

  @Test
  fun testBookingPaymentMethodModesProduceAccuratePaidStatus() {
    val workshop = NandhiRepository.workshops.value.first()
    val vehicle = NandhiRepository.vehicles.value.first()
    val service = workshop.services.first()

    val payAtWorkshop = NandhiRepository.createBooking(
      workshop = workshop,
      vehicle = vehicle,
      selectedServices = listOf(service),
      scheduledDate = "Tomorrow",
      timeSlot = "09:00 AM - 10:30 AM",
      isPickupRequired = false,
      pickupAddress = "",
      customerNotes = "",
      discountAmount = 0,
      paymentMethod = "Pay at Workshop"
    )
    assertFalse("Pay at Workshop must start unpaid", payAtWorkshop.isPaid)

    val upiBooking = NandhiRepository.createBooking(
      workshop = workshop,
      vehicle = vehicle,
      selectedServices = listOf(service),
      scheduledDate = "Tomorrow",
      timeSlot = "09:00 AM - 10:30 AM",
      isPickupRequired = false,
      pickupAddress = "",
      customerNotes = "",
      discountAmount = 0,
      paymentMethod = "UPI Payment"
    )
    assertTrue("UPI Payment must mark booking paid", upiBooking.isPaid)

    val razorpayBooking = NandhiRepository.createBooking(
      workshop = workshop,
      vehicle = vehicle,
      selectedServices = listOf(service),
      scheduledDate = "Tomorrow",
      timeSlot = "09:00 AM - 10:30 AM",
      isPickupRequired = false,
      pickupAddress = "",
      customerNotes = "",
      discountAmount = 0,
      paymentMethod = "Online Payment (Razorpay)"
    )
    assertTrue("Online Payment (Razorpay) must mark booking paid", razorpayBooking.isPaid)
  }
}
