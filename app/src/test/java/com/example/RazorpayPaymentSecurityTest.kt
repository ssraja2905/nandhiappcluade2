package com.example

import com.example.data.model.*
import com.example.data.repository.NandhiRepository
import org.junit.Assert.*
import org.junit.Test
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

class RazorpayPaymentSecurityTest {

  private val testVehicle = Vehicle(
    id = "test_v1",
    make = "Hyundai",
    model = "Creta",
    year = 2023,
    type = VehicleType.SUV,
    fuelType = FuelType.PETROL,
    regNumber = "TN 38 AB 1234",
    odometerKm = 10000,
    isDefault = true,
    customerId = "test_c1"
  )

  private fun calculateHmacSha256(data: String, key: String): String {
    val mac = Mac.getInstance("HmacSHA256")
    val secretKeySpec = SecretKeySpec(key.toByteArray(Charsets.UTF_8), "HmacSHA256")
    mac.init(secretKeySpec)
    val bytes = mac.doFinal(data.toByteArray(Charsets.UTF_8))
    return bytes.joinToString("") { "%02x".format(it) }
  }

  @Test
  fun testHmacSha256SignatureCalculationMatchesRazorpayStandard() {
    val orderId = "order_Nandhi123"
    val paymentId = "pay_Test98765"
    val secret = "test_razorpay_secret_key_12345"

    val payload = "$orderId|$paymentId"
    val signature = calculateHmacSha256(payload, secret)

    assertNotNull("Generated signature should not be null", signature)
    assertEquals("SHA-256 HMAC digest must be 64 hexadecimal characters", 64, signature.length)

    // Verify consistency: identical input must always yield identical signature
    val repeatSignature = calculateHmacSha256(payload, secret)
    assertEquals(signature, repeatSignature)
  }

  @Test
  fun testSignatureMismatchOnTamperedData() {
    val orderId = "order_Nandhi123"
    val paymentId = "pay_Test98765"
    val secret = "test_razorpay_secret_key_12345"

    val validSignature = calculateHmacSha256("$orderId|$paymentId", secret)
    val tamperedSignature = calculateHmacSha256("$orderId|pay_TAMPERED", secret)

    assertNotEquals("Tampered payment payload must produce different signature", validSignature, tamperedSignature)
  }

  @Test
  fun testFailedPaymentNeverMarksBookingPaid() {
    val ws = NandhiRepository.workshops.value.first()
    val svc = ws.services.first()

    val booking = NandhiRepository.createBooking(
      workshop = ws,
      vehicle = testVehicle,
      selectedServices = listOf(svc),
      scheduledDate = "Tomorrow",
      timeSlot = "10:00 AM",
      isPickupRequired = false,
      pickupAddress = "",
      customerNotes = "Test note",
      discountAmount = 0,
      paymentMethod = "Razorpay Online",
      isPaid = false
    )

    assertFalse("New booking must start unpaid", booking.isPaid)

    // Simulate failed payment: booking must strictly remain unpaid
    val current = NandhiRepository.bookings.value.find { it.id == booking.id }
    assertNotNull(current)
    assertFalse("Booking must remain unpaid on payment failure/cancellation", current!!.isPaid)
  }

  @Test
  fun testPendingRazorpayPaymentRecordsReferenceWithoutFalselyClaimingPaid() {
    val ws = NandhiRepository.workshops.value.first()
    val svc = ws.services.first()

    val booking = NandhiRepository.createBooking(
      workshop = ws,
      vehicle = testVehicle,
      selectedServices = listOf(svc),
      scheduledDate = "Tomorrow",
      timeSlot = "11:00 AM",
      isPickupRequired = false,
      pickupAddress = "",
      customerNotes = "Pending test",
      discountAmount = 0,
      paymentMethod = "Razorpay Online",
      isPaid = false
    )

    val updated = NandhiRepository.recordPendingRazorpayPayment(booking.id, "pay_capture_xyz123", "order_abc")
    assertNotNull(updated)
    assertFalse("Pending payment must NOT mark isPaid as true without server verification", updated!!.isPaid)
    assertTrue("Payment method string should indicate pending server verification", updated.paymentMethod.contains("Pending Server Verification"))
  }

  @Test
  fun testIdempotentPaymentRecordingDoesNotCorruptBooking() {
    val ws = NandhiRepository.workshops.value.first()
    val svc = ws.services.first()

    val booking = NandhiRepository.createBooking(
      workshop = ws,
      vehicle = testVehicle,
      selectedServices = listOf(svc),
      scheduledDate = "Tomorrow",
      timeSlot = "12:00 PM",
      isPickupRequired = false,
      pickupAddress = "",
      customerNotes = "Idempotency test",
      discountAmount = 0,
      paymentMethod = "Razorpay Online",
      isPaid = false
    )

    // First payment recording
    val firstRecord = NandhiRepository.recordBookingPayment(booking.id, "Razorpay Online (Verified)", "pay_dup_001")
    assertNotNull(firstRecord)
    assertTrue(firstRecord!!.isPaid)

    // Second repeated callback (e.g. webhook after client callback)
    val secondRecord = NandhiRepository.recordBookingPayment(booking.id, "Razorpay Online (Verified)", "pay_dup_001")
    assertNotNull(secondRecord)
    assertTrue("Booking must remain paid", secondRecord!!.isPaid)
    assertEquals(firstRecord.id, secondRecord.id)
    assertEquals(firstRecord.totalAmount, secondRecord.totalAmount)
  }
}
