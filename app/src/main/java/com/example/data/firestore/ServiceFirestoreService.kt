package com.example.data.firestore

import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

// Firestore operations for workshop services and platform service categories.
class ServiceFirestoreService(
  private val db: FirebaseFirestore,
  private val auth: FirebaseAuth = Firebase.auth
) {

  private fun requireUserId(): String =
    auth.currentUser?.uid
      ?: throw IllegalStateException("User must be signed in with Google before modifying services.")

  // Workshop services (/workshops/{workshopId}/services)

  suspend fun createWorkshopService(
    workshopId: String,
    service: WorkshopServiceDocument,
    serviceId: String? = null
  ): Result<WorkshopServiceDocument> {
    var path = FirestoreCollections.workshopServicesPath(workshopId)
    return try {
      requireUserId()
      FirestoreSchemaValidator.requireValidId(workshopId, "Workshop ID")
      val normalized = service.copy(
        workshopId = workshopId,
        effectivePrice = service.offerPrice ?: service.standardPrice
      )
      FirestoreSchemaValidator.validateWorkshopService(normalized)

      val collectionRef = db.collection(FirestoreCollections.WORKSHOPS)
        .document(workshopId)
        .collection(FirestoreCollections.WORKSHOP_SERVICES)

      val docRef = if (!serviceId.isNullOrBlank()) {
        FirestoreSchemaValidator.requireValidId(serviceId, "Service ID")
        collectionRef.document(serviceId)
      } else {
        collectionRef.document()
      }
      path = docRef.path
      docRef.set(normalized.toCreateMap(workshopId)).await()
      Result.success(normalized.copy(documentId = docRef.id))
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, path, auth)
      Result.failure(e)
    }
  }

  suspend fun getWorkshopService(
    workshopId: String,
    serviceId: String
  ): Result<WorkshopServiceDocument?> {
    val path = FirestoreCollections.workshopServicePath(workshopId, serviceId)
    return try {
      FirestoreSchemaValidator.requireValidId(workshopId, "Workshop ID")
      FirestoreSchemaValidator.requireValidId(serviceId, "Service ID")
      val snapshot = db.collection(FirestoreCollections.WORKSHOPS)
        .document(workshopId)
        .collection(FirestoreCollections.WORKSHOP_SERVICES)
        .document(serviceId)
        .get()
        .await()
      Result.success(snapshot.toWorkshopServiceDocumentOrNull(fallbackWorkshopId = workshopId))
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.GET, path, auth)
      Result.failure(e)
    }
  }

  suspend fun listWorkshopServices(
    workshopId: String,
    includeDeleted: Boolean = false
  ): Result<List<WorkshopServiceDocument>> {
    val path = FirestoreCollections.workshopServicesPath(workshopId)
    return try {
      FirestoreSchemaValidator.requireValidId(workshopId, "Workshop ID")
      var query: Query = db.collection(FirestoreCollections.WORKSHOPS)
        .document(workshopId)
        .collection(FirestoreCollections.WORKSHOP_SERVICES)
      if (!includeDeleted) {
        query = query.whereEqualTo("isDeleted", false)
      }
      val snapshot = query.get().await()
      Result.success(
        snapshot.documents.mapNotNull { it.toWorkshopServiceDocumentOrNull(fallbackWorkshopId = workshopId) }
      )
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.LIST, path, auth)
      Result.failure(e)
    }
  }

  fun observeWorkshopServices(
    workshopId: String,
    includeDeleted: Boolean = false
  ): Flow<List<WorkshopServiceDocument>> = flow {
    FirestoreSchemaValidator.requireValidId(workshopId, "Workshop ID")
    val path = FirestoreCollections.workshopServicesPath(workshopId)
    var query: Query = db.collection(FirestoreCollections.WORKSHOPS)
      .document(workshopId)
      .collection(FirestoreCollections.WORKSHOP_SERVICES)
    if (!includeDeleted) {
      query = query.whereEqualTo("isDeleted", false)
    }
    emitAll(
      query.snapshots()
        .map { snapshot ->
          snapshot.documents.mapNotNull { it.toWorkshopServiceDocumentOrNull(fallbackWorkshopId = workshopId) }
        }
        .catch { error ->
          val firestoreError = unwrapFirestoreException(error)
          if (firestoreError == null && error is CancellationException) throw error
          val exceptionToLog = firestoreError ?: (error as? Exception)
          if (exceptionToLog != null) {
            handleFirestoreError(exceptionToLog, OperationType.LIST, path, auth)
          }
          throw error
        }
    )
  }

  suspend fun updateWorkshopService(
    workshopId: String,
    serviceId: String,
    request: WorkshopServiceUpdateRequest
  ): Result<Unit> {
    val path = FirestoreCollections.workshopServicePath(workshopId, serviceId)
    return try {
      requireUserId()
      FirestoreSchemaValidator.requireValidId(workshopId, "Workshop ID")
      FirestoreSchemaValidator.requireValidId(serviceId, "Service ID")
      val updates = request.toUpdateMap()
      db.collection(FirestoreCollections.WORKSHOPS)
        .document(workshopId)
        .collection(FirestoreCollections.WORKSHOP_SERVICES)
        .document(serviceId)
        .update(updates)
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path, auth)
      Result.failure(e)
    }
  }

  suspend fun softDeleteWorkshopService(
    workshopId: String,
    serviceId: String
  ): Result<Unit> = updateWorkshopService(
    workshopId = workshopId,
    serviceId = serviceId,
    request = WorkshopServiceUpdateRequest(isDeleted = true, isAvailable = false)
  )

  suspend fun deleteWorkshopService(
    workshopId: String,
    serviceId: String
  ): Result<Unit> {
    val path = FirestoreCollections.workshopServicePath(workshopId, serviceId)
    return try {
      requireUserId()
      FirestoreSchemaValidator.requireValidId(workshopId, "Workshop ID")
      FirestoreSchemaValidator.requireValidId(serviceId, "Service ID")
      db.collection(FirestoreCollections.WORKSHOPS)
        .document(workshopId)
        .collection(FirestoreCollections.WORKSHOP_SERVICES)
        .document(serviceId)
        .delete()
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, path, auth)
      Result.failure(e)
    }
  }

  // Platform service categories (/services)

  suspend fun createPlatformService(
    service: PlatformServiceDocument,
    serviceId: String? = null
  ): Result<PlatformServiceDocument> {
    var path = FirestoreCollections.SERVICES
    return try {
      requireUserId()
      FirestoreSchemaValidator.validatePlatformService(service)
      val docRef = if (!serviceId.isNullOrBlank()) {
        FirestoreSchemaValidator.requireValidId(serviceId, "Platform Service ID")
        db.collection(FirestoreCollections.SERVICES).document(serviceId)
      } else {
        db.collection(FirestoreCollections.SERVICES).document()
      }
      path = docRef.path
      docRef.set(service.toCreateMap()).await()
      Result.success(service.copy(documentId = docRef.id))
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, path, auth)
      Result.failure(e)
    }
  }

  suspend fun getPlatformService(serviceId: String): Result<PlatformServiceDocument?> {
    val path = FirestoreCollections.platformServicePath(serviceId)
    return try {
      FirestoreSchemaValidator.requireValidId(serviceId, "Platform Service ID")
      val snapshot = db.collection(FirestoreCollections.SERVICES).document(serviceId).get().await()
      Result.success(snapshot.toPlatformServiceDocumentOrNull())
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.GET, path, auth)
      Result.failure(e)
    }
  }

  suspend fun listPlatformServices(onlyActive: Boolean = true): Result<List<PlatformServiceDocument>> {
    val path = FirestoreCollections.SERVICES
    return try {
      var query: Query = db.collection(FirestoreCollections.SERVICES)
      if (onlyActive) {
        query = query.whereEqualTo("isActive", true)
      }
      val snapshot = query.get().await()
      val items = snapshot.documents
        .mapNotNull { it.toPlatformServiceDocumentOrNull() }
        .sortedBy { it.sortOrder }
      Result.success(items)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.LIST, path, auth)
      Result.failure(e)
    }
  }

  fun observePlatformServices(onlyActive: Boolean = true): Flow<List<PlatformServiceDocument>> = flow {
    val path = FirestoreCollections.SERVICES
    var query: Query = db.collection(FirestoreCollections.SERVICES)
    if (onlyActive) {
      query = query.whereEqualTo("isActive", true)
    }
    emitAll(
      query.snapshots()
        .map { snapshot ->
          snapshot.documents
            .mapNotNull { it.toPlatformServiceDocumentOrNull() }
            .sortedBy { it.sortOrder }
        }
        .catch { error ->
          val firestoreError = unwrapFirestoreException(error)
          if (firestoreError == null && error is CancellationException) throw error
          val exceptionToLog = firestoreError ?: (error as? Exception)
          if (exceptionToLog != null) {
            handleFirestoreError(exceptionToLog, OperationType.LIST, path, auth)
          }
          throw error
        }
    )
  }

  suspend fun updatePlatformService(
    serviceId: String,
    request: PlatformServiceUpdateRequest
  ): Result<Unit> {
    val path = FirestoreCollections.platformServicePath(serviceId)
    return try {
      requireUserId()
      FirestoreSchemaValidator.requireValidId(serviceId, "Platform Service ID")
      val updates = request.toUpdateMap()
      db.collection(FirestoreCollections.SERVICES)
        .document(serviceId)
        .update(updates)
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path, auth)
      Result.failure(e)
    }
  }

  suspend fun deletePlatformService(serviceId: String): Result<Unit> {
    val path = FirestoreCollections.platformServicePath(serviceId)
    return try {
      requireUserId()
      FirestoreSchemaValidator.requireValidId(serviceId, "Platform Service ID")
      db.collection(FirestoreCollections.SERVICES)
        .document(serviceId)
        .delete()
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, path, auth)
      Result.failure(e)
    }
  }
}
