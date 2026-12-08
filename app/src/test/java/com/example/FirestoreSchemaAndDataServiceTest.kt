package com.example

import com.example.data.firestore.FirestoreCollections
import com.example.data.firestore.FirestoreSchemaValidator
import com.example.data.firestore.OperationType
import com.example.data.firestore.PlatformServiceDocument
import com.example.data.firestore.PlatformServiceUpdateRequest
import com.example.data.firestore.UserDocument
import com.example.data.firestore.UserProfileUpdateRequest
import com.example.data.firestore.WorkshopDocument
import com.example.data.firestore.WorkshopServiceDocument
import com.example.data.firestore.WorkshopServiceUpdateRequest
import com.example.data.firestore.WorkshopUpdateRequest
import com.example.data.firestore.handleFirestoreError
import com.example.data.model.ApprovalStatus
import com.example.data.model.UserRole
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FirestoreSchemaAndDataServiceTest {

  @Test
  fun userDocument_toCreateMap_omitsNullsAndIncludesTimestamps() {
    val user = UserDocument(
      uid = "uid_123",
      name = "  Karthik Raja  ",
      email = "karthik@example.com",
      phone = "9876543210",
      role = UserRole.CUSTOMER.name,
      workshopId = null,
      profileImage = null
    )
    FirestoreSchemaValidator.validateUser(user)
    val payload = user.toCreateMap("uid_123")

    assertEquals("uid_123", payload["uid"])
    assertEquals("Karthik Raja", payload["name"])
    assertEquals("CUSTOMER", payload["role"])
    assertFalse("Optional null workshopId must be omitted", payload.containsKey("workshopId"))
    assertFalse("Optional null profileImage must be omitted", payload.containsKey("profileImage"))
    assertFalse("@DocumentId key must not be written into document fields", payload.containsKey("documentId"))
    assertNotNull(payload["createdAt"])
    assertNotNull(payload["updatedAt"])
  }

  @Test
  fun userProfileUpdateRequest_producesPartialMutableMapWithoutCreatedAtOrRole() {
    val req = UserProfileUpdateRequest(name = "Karthik R", phone = "9876500000")
    val updates = req.toUpdateMap()

    assertEquals("Karthik R", updates["name"])
    assertEquals("9876500000", updates["phone"])
    assertNotNull(updates["updatedAt"])
    assertFalse(updates.containsKey("createdAt"))
    assertFalse(updates.containsKey("role"))
    assertFalse(updates.containsKey("uid"))
  }

  @Test
  fun workshopDocument_validationAndPartialUpdate_enforceBounds() {
    val ws = WorkshopDocument(
      name = "Nandhi Precision Auto",
      ownerName = "Raja",
      ownerUserId = "owner_1",
      phone = "9842211223",
      city = "Coimbatore",
      latitude = 11.0168,
      longitude = 76.9558,
      rating = 4.9,
      reviewCount = 42,
      startingPrice = 499,
      approvalStatus = ApprovalStatus.PENDING.name
    )
    FirestoreSchemaValidator.validateWorkshop(ws)
    val createMap = ws.toCreateMap("owner_1")
    assertEquals("owner_1", createMap["ownerUserId"])
    assertEquals("PENDING", createMap["approvalStatus"])
    assertNotNull(createMap["createdAt"])
    assertNotNull(createMap["updatedAt"])

    val updateMap = WorkshopUpdateRequest(
      isOpen = false,
      disabledTimeSlots = listOf("09:30 AM - 10:30 AM")
    ).toUpdateMap()
    assertEquals(false, updateMap["isOpen"])
    assertEquals(listOf("09:30 AM - 10:30 AM"), updateMap["disabledTimeSlots"])
    assertFalse(updateMap.containsKey("createdAt"))
    assertFalse(updateMap.containsKey("ownerUserId"))
  }

  @Test(expected = IllegalArgumentException::class)
  fun workshopServiceValidation_rejectsOfferPriceGreaterThanStandardPrice() {
    val invalid = WorkshopServiceDocument(
      workshopId = "ws_1",
      categoryId = "cat_mech",
      name = "Full Synthetic Oil Change",
      durationMinutes = 45,
      standardPrice = 1500,
      offerPrice = 1800
    )
    FirestoreSchemaValidator.validateWorkshopService(invalid)
  }

  @Test
  fun workshopServiceAndPlatformService_createAndUpdatePayloads_matchRulesContract() {
    val svc = WorkshopServiceDocument(
      workshopId = "ws_1",
      categoryId = "cat_tyres",
      name = "3D Wheel Alignment",
      description = "Laser alignment & camber adjustment",
      durationMinutes = 45,
      standardPrice = 800,
      offerPrice = 650,
      approvalStatus = ApprovalStatus.APPROVED.name
    )
    FirestoreSchemaValidator.validateWorkshopService(svc)
    val svcCreate = svc.toCreateMap("ws_1")
    assertEquals("ws_1", svcCreate["workshopId"])
    assertEquals(650, svcCreate["effectivePrice"])
    assertEquals(
      "workshops/ws_1/services/svc_1",
      FirestoreCollections.workshopServicePath("ws_1", "svc_1")
    )

    val svcUpdate = WorkshopServiceUpdateRequest(
      standardPrice = 900,
      offerPrice = 700,
      isAvailable = true
    ).toUpdateMap()
    assertEquals(900, svcUpdate["standardPrice"])
    assertEquals(700, svcUpdate["offerPrice"])
    assertEquals(700, svcUpdate["effectivePrice"])
    assertFalse(svcUpdate.containsKey("createdAt"))

    val cat = PlatformServiceDocument(
      name = "Periodic Service",
      iconName = "build",
      description = "Comprehensive periodic vehicle maintenance",
      startingPrice = 1999,
      isPopular = true,
      sortOrder = 1
    )
    FirestoreSchemaValidator.validatePlatformService(cat)
    val catCreate = cat.toCreateMap()
    assertEquals("Periodic Service", catCreate["name"])
    assertEquals(1999, catCreate["startingPrice"])

    val catUpdate = PlatformServiceUpdateRequest(startingPrice = 1799, isPopular = false).toUpdateMap()
    assertEquals(1799, catUpdate["startingPrice"])
    assertEquals(false, catUpdate["isPopular"])
  }

  @Test(expected = IllegalArgumentException::class)
  fun validator_rejectsInvalidDocumentIds() {
    FirestoreSchemaValidator.requireValidId("../bad/id", "Workshop ID")
  }

  @Test
  fun handleFirestoreError_returnsStructuredJsonWithOperationAndPath() {
    val json = handleFirestoreError(
      exception = IllegalStateException("PERMISSION_DENIED: Missing or insufficient permissions"),
      operationType = OperationType.UPDATE,
      path = "workshops/ws_1/services/svc_1",
      authOverride = null
    )
    assertTrue(json.contains("\"operationType\":\"update\""))
    assertTrue(json.contains("\"path\":\"workshops\\/ws_1\\/services\\/svc_1\"") || json.contains("\"path\":\"workshops/ws_1/services/svc_1\""))
    assertTrue(json.contains("PERMISSION_DENIED"))
  }
}
