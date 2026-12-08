package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.ApprovalRequestType
import com.example.data.model.ApprovalStatus
import com.example.data.model.Booking
import com.example.data.model.BookingStatus
import com.example.data.model.FuelType
import com.example.data.model.Product
import com.example.data.model.ProductCategory
import com.example.data.model.ProductStatus
import com.example.data.model.Vehicle
import com.example.data.model.VehicleType
import com.example.data.model.WorkshopOffer
import com.example.data.model.WorkshopService
import com.example.data.repository.NandhiRepository
import com.example.util.JobCardPdfGenerator
import com.example.util.ProductExcelHelper
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NandhiUserBatchTenTest {

  private lateinit var context: Context

  @Before
  fun setup() {
    context = ApplicationProvider.getApplicationContext()
  }

  @Test
  fun testProductExcelTemplateAndXlsxRoundTrip() {
    val sampleOut = ByteArrayOutputStream()
    ProductExcelHelper.writeSampleTemplateXlsx(sampleOut)
    val sampleBytes = sampleOut.toByteArray()
    assertTrue("Sample xlsx should start with ZIP header PK", sampleBytes.size > 100 && sampleBytes[0] == 0x50.toByte() && sampleBytes[1] == 0x4B.toByte())

    val categories = listOf(
      ProductCategory(id = "cat_oil", name = "Engine Oil", slug = "engine-oil", sortOrder = 1, isActive = true),
      ProductCategory(id = "cat_spares", name = "Spares & Filters", slug = "spares-filters", sortOrder = 2, isActive = true)
    )
    val sampleParse = ProductExcelHelper.parseProductsFromStream(
      inputStream = ByteArrayInputStream(sampleBytes),
      existingCategories = categories,
      existingProducts = emptyList()
    )
    assertEquals(ProductExcelHelper.SAMPLE_ROWS.size, sampleParse.products.size)
    assertTrue(sampleParse.errors.isEmpty())
    assertEquals("NAN-OIL-001", sampleParse.products[0].productCode)
    assertEquals("cat_oil", sampleParse.products[0].categoryId)

    // Round-trip export existing products + update matching SKU
    val existing = sampleParse.products.first().copy(id = "prod_existing_1", thumbnailUrl = "https://example.com/oil.jpg")
    val exportOut = ByteArrayOutputStream()
    ProductExcelHelper.writeProductsXlsx(exportOut, listOf(existing), categories)
    val reimport = ProductExcelHelper.parseProductsFromStream(
      inputStream = ByteArrayInputStream(exportOut.toByteArray()),
      existingCategories = categories,
      existingProducts = listOf(existing)
    )
    assertEquals(1, reimport.products.size)
    assertEquals("prod_existing_1", reimport.products[0].id)
    assertEquals("https://example.com/oil.jpg", reimport.products[0].thumbnailUrl)
    assertEquals(existing.price, reimport.products[0].price, 0.01)
  }

  @Test
  fun testProductCsvImportSkipsInvalidRows() {
    val csv = """
      productCode,name,price,stockQty,gstRate,status
      NAN-FIL-900,Bosch Oil Filter,399,15,18,ACTIVE
      NAN-BAD-001,,250,5,18,ACTIVE
      NAN-BAD-002,Zero Price Item,0,5,18,ACTIVE
    """.trimIndent()
    val res = ProductExcelHelper.parseProductsFromStream(
      inputStream = ByteArrayInputStream(csv.toByteArray(Charsets.UTF_8)),
      existingCategories = emptyList(),
      existingProducts = emptyList()
    )
    assertEquals(1, res.products.size)
    assertEquals("NAN-FIL-900", res.products[0].productCode)
    assertEquals(399.0, res.products[0].price, 0.01)
    assertEquals(ProductStatus.ACTIVE, res.products[0].status)
    assertEquals(2, res.errors.size)
  }

  @Test
  fun testWorkshopLocationAndFacilitiesPersist() {
    val ws = NandhiRepository.workshops.value.first()
    NandhiRepository.updateWorkshopLocation(
      workshopId = ws.id,
      latitude = 13.0827,
      longitude = 80.2707,
      city = "Chennai",
      pincode = "600001",
      locality = "Anna Salai"
    )
    val updatedWs = NandhiRepository.workshops.value.first { it.id == ws.id }
    assertEquals(13.0827, updatedWs.latitude, 0.0001)
    assertEquals(80.2707, updatedWs.longitude, 0.0001)
    assertEquals("Chennai", updatedWs.city)
    assertEquals("600001", updatedWs.pincode)
    assertEquals("Anna Salai", updatedWs.locality)

    // Check prefs override survived
    val prefs = context.getSharedPreferences("nandhi_profile_sync_prefs", Context.MODE_PRIVATE)
    NandhiRepository.initializeFirestore(context)
    NandhiRepository.updateWorkshopLocation(
      workshopId = ws.id,
      latitude = 11.0168,
      longitude = 76.9558,
      city = "Coimbatore",
      pincode = "641002",
      locality = "RS Puram"
    )
    assertEquals("Coimbatore", prefs.getString("ws_loc_${ws.id}_city", ""))

    val facilities = listOf("AC Customer Lounge", "3D Alignment Bay", "EV Charging Point")
    NandhiRepository.updateWorkshopFacilities(ws.id, facilities)
    val afterFac = NandhiRepository.workshops.value.first { it.id == ws.id }
    assertEquals(facilities, afterFac.amenities)
    assertEquals(facilities.joinToString("|||"), prefs.getString("ws_amenities_${ws.id}", ""))
  }

  @Test
  fun testOfferEditRequiresAdminApprovalAndPromotesServiceFirstOnApproval() {
    val ws = NandhiRepository.workshops.value.first()
    val targetService = ws.services.last()
    val suffix = System.currentTimeMillis().toString()
    val editedOffer = WorkshopOffer(
      id = "offer_test_$suffix",
      workshopId = ws.id,
      title = "Monsoon Super Tuneup",
      description = "Limited time discount",
      applicableServiceName = targetService.name,
      originalPrice = targetService.standardPrice,
      offerPrice = (targetService.standardPrice * 0.7).toInt().coerceAtLeast(100),
      discountPercent = 30,
      startDate = "Today",
      endDate = "30 Days",
      terms = "Valid on weekdays",
      status = ApprovalStatus.APPROVED, // Should be forced back to PENDING until Admin approves!
      isActive = true
    )

    NandhiRepository.submitOfferEdit(ws.id, editedOffer)

    val wsWhilePending = NandhiRepository.workshops.value.first { it.id == ws.id }
    val submittedOffer = wsWhilePending.offers.firstOrNull { it.id == editedOffer.id }
    assertNotNull(submittedOffer)
    assertEquals("Edited offer must wait in PENDING until Admin approves", ApprovalStatus.PENDING, submittedOffer!!.status)

    val pendingReq = NandhiRepository.approvalRequests.value.firstOrNull {
      it.entityId == editedOffer.id && it.requestType == ApprovalRequestType.OFFER_CHANGE
    }
    assertNotNull("OFFER_CHANGE approval request must be created", pendingReq)

    // Admin approves
    NandhiRepository.approveApprovalRequest(pendingReq!!.id)

    val wsAfterApproval = NandhiRepository.workshops.value.first { it.id == ws.id }
    val liveOffer = wsAfterApproval.offers.firstOrNull { it.id == editedOffer.id }
    assertNotNull(liveOffer)
    assertEquals(ApprovalStatus.APPROVED, liveOffer!!.status)
    assertTrue(wsAfterApproval.activeOfferText?.contains("30% OFF") == true || wsAfterApproval.offers.first().id == editedOffer.id)

    // Offered service should now be promoted to index 0 (first service) in wsAfterApproval.services!
    val firstService = wsAfterApproval.services.first()
    assertEquals("Approved offered service must be pushed to index 0", targetService.name, firstService.name)
    assertEquals(editedOffer.offerPrice, firstService.offerPrice)
  }

  @Test
  fun testReceiveGateRequiresSavedJobCardAndPdfGeneratesValidPdf() {
    val suffix = System.currentTimeMillis().toString()
    val ws = NandhiRepository.workshops.value.first()
    val vehicle = Vehicle(
      id = "v_gate_$suffix",
      make = "Hyundai",
      model = "Creta",
      year = 2023,
      type = VehicleType.SUV,
      fuelType = FuelType.PETROL,
      regNumber = "TN 38 AB 9999",
      odometerKm = 18500
    )
    val service = WorkshopService(
      id = "svc_gate_$suffix",
      categoryId = "cat_align",
      name = "3D Wheel Alignment",
      description = "Precision alignment",
      standardPrice = 1200,
      offerPrice = 999,
      durationMinutes = 45
    )
    val created = NandhiRepository.createBooking(
      workshop = ws,
      vehicle = vehicle,
      selectedServices = listOf(service),
      scheduledDate = "Tomorrow",
      timeSlot = "10:00 AM - 11:00 AM",
      isPickupRequired = false,
      pickupAddress = "",
      customerNotes = "Checking alignment",
      discountAmount = 0,
      paymentMethod = "Pay at Workshop"
    )
    val booking = NandhiRepository.advanceBookingStatus(created.id)!!
    assertEquals(BookingStatus.ACCEPTED, booking.status)

    // Without saving job card, strict receive gate must block ACCEPTED -> VEHICLE_RECEIVED
    val blocked = NandhiRepository.advanceBookingStatus(booking.id, requireJobCardSaved = true)
    assertNotNull(blocked)
    assertEquals("Receive should be blocked at ACCEPTED before Job Card is checked and saved", BookingStatus.ACCEPTED, blocked!!.status)
    assertEquals(BookingStatus.ACCEPTED, NandhiRepository.bookings.value.first { it.id == booking.id }.status)
    assertFalse(NandhiRepository.isJobCardCompletedAndSaved(booking.id))

    // Complete, check & save Job Card properly
    val savedJc = NandhiRepository.saveAndVerifyJobCardForBooking(
      bookingId = booking.id,
      odometerKm = 18520,
      fuelLevel = "3/4",
      vinNumber = "MALC381CLNM099999",
      engineNumber = "G4FLN782999",
      serviceAdvisorName = "Karthik",
      technicianName = "Mani",
      spareWheelPresent = true,
      toolkitPresent = true,
      floorMatsPresent = true,
      musicSystemPresent = true,
      scratchesReport = "Checked OK",
      customerComplaints = "Slight steering pull left"
    )
    assertNotNull(savedJc)
    assertTrue(NandhiRepository.isJobCardCompletedAndSaved(booking.id))

    // Now advancing ACCEPTED -> VEHICLE_RECEIVED must succeed
    val advanced = NandhiRepository.advanceBookingStatus(booking.id, requireJobCardSaved = true)
    assertNotNull(advanced)
    assertEquals(BookingStatus.VEHICLE_RECEIVED, advanced!!.status)

    // Verify Job Card PDF Letterhead Generation
    val pdfFile = JobCardPdfGenerator.generateJobCardPdfFile(
      context = context,
      booking = advanced,
      workshop = ws,
      jobCard = savedJc,
      payload = JobCardPdfGenerator.buildPayload(advanced, savedJc)
    )
    assertTrue("Generated Job Card PDF must exist", pdfFile.exists())
    val pdfBytes = pdfFile.readBytes()
    assertTrue("Generated PDF must be non-empty", pdfBytes.size > 500)
    val header = String(pdfBytes.take(5).toByteArray(), Charsets.US_ASCII)
    assertEquals("%PDF-", header)
  }

  @Test
  fun testWorkshopCancelWithRemarksAndFourSecondRevert() {
    val suffix = System.currentTimeMillis().toString()
    val ws = NandhiRepository.workshops.value.first()
    val vehicle = Vehicle(
      id = "v_rev_$suffix",
      make = "Maruti",
      model = "Swift",
      year = 2022,
      type = VehicleType.CAR,
      fuelType = FuelType.PETROL,
      regNumber = "TN 38 CD 4321",
      odometerKm = 12000
    )
    val service = WorkshopService(
      id = "svc_rev_$suffix",
      categoryId = "cat_wash",
      name = "Foam Wash",
      description = "Full wash",
      standardPrice = 600,
      offerPrice = null,
      durationMinutes = 30
    )
    val created = NandhiRepository.createBooking(
      workshop = ws,
      vehicle = vehicle,
      selectedServices = listOf(service),
      scheduledDate = "Today",
      timeSlot = "02:00 PM - 03:00 PM",
      isPickupRequired = false,
      pickupAddress = "",
      customerNotes = "",
      discountAmount = 0,
      paymentMethod = "Pay at Workshop"
    )
    val booking = NandhiRepository.advanceBookingStatus(created.id)!!
    assertEquals(BookingStatus.ACCEPTED, booking.status)

    NandhiRepository.cancelBooking(
      bookingId = booking.id,
      reason = "Bay hydraulic lift maintenance",
      enableWorkshopRevertWindow = true
    )

    val afterCancel = NandhiRepository.bookings.value.first { it.id == booking.id }
    assertEquals(BookingStatus.CANCELLED, afterCancel.status)
    assertTrue(afterCancel.customerNotes.contains("Bay hydraulic lift maintenance"))
    val rec = NandhiRepository.recentCancellation.value
    assertNotNull(rec)
    assertEquals(booking.id, rec!!.bookingId)
    assertEquals(BookingStatus.ACCEPTED, rec.previousStatus)

    // Revert within 4 seconds
    val reverted = NandhiRepository.revertRecentCancellation(booking.id)
    assertNotNull(reverted)
    assertEquals(BookingStatus.ACCEPTED, reverted!!.status)
    assertNull(NandhiRepository.recentCancellation.value)
  }
}
