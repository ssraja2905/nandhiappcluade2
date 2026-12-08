package com.example.data.firestore

import com.example.data.model.ApprovalStatus
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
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

// Firestore operations for /workshops/{workshopId}.
class WorkshopFirestoreService(
  private val db: FirebaseFirestore,
  private val auth: FirebaseAuth = Firebase.auth
) {

  private fun requireUserId(): String =
    auth.currentUser?.uid
      ?: throw IllegalStateException("User must be signed in with Google before modifying workshops.")

  suspend fun createWorkshop(
    workshop: WorkshopDocument,
    workshopId: String? = null
  ): Result<WorkshopDocument> {
    var path = FirestoreCollections.WORKSHOPS
    return try {
      val uid = requireUserId()
      val ownerUid = workshop.ownerUserId.ifBlank { uid }
      val normalized = workshop.copy(ownerUserId = ownerUid)
      FirestoreSchemaValidator.validateWorkshop(normalized)

      val docRef = if (!workshopId.isNullOrBlank()) {
        FirestoreSchemaValidator.requireValidId(workshopId, "Workshop ID")
        db.collection(FirestoreCollections.WORKSHOPS).document(workshopId)
      } else {
        db.collection(FirestoreCollections.WORKSHOPS).document()
      }
      path = docRef.path
      docRef.set(normalized.toCreateMap(resolvedOwnerUid = ownerUid)).await()
      Result.success(normalized.copy(documentId = docRef.id))
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, path, auth)
      Result.failure(e)
    }
  }

  suspend fun getWorkshop(workshopId: String): Result<WorkshopDocument?> {
    val path = FirestoreCollections.workshopPath(workshopId)
    return try {
      FirestoreSchemaValidator.requireValidId(workshopId, "Workshop ID")
      val snapshot = db.collection(FirestoreCollections.WORKSHOPS).document(workshopId).get().await()
      Result.success(snapshot.toWorkshopDocumentOrNull())
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.GET, path, auth)
      Result.failure(e)
    }
  }

  suspend fun listWorkshops(
    city: String? = null,
    onlyOpen: Boolean = false,
    onlyApproved: Boolean = true,
    limit: Long = 50L
  ): Result<List<WorkshopDocument>> {
    val path = FirestoreCollections.WORKSHOPS
    return try {
      var query: Query = db.collection(FirestoreCollections.WORKSHOPS)
      if (onlyApproved) {
        query = query.whereEqualTo("approvalStatus", ApprovalStatus.APPROVED.name)
      }
      if (!city.isNullOrBlank()) {
        query = query.whereEqualTo("city", city.trim())
      }
      if (onlyOpen) {
        query = query.whereEqualTo("isOpen", true)
      }
      val snapshot = query.limit(limit.coerceIn(1L, 200L)).get().await()
      Result.success(snapshot.documents.mapNotNull { it.toWorkshopDocumentOrNull() })
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.LIST, path, auth)
      Result.failure(e)
    }
  }

  fun observeWorkshops(
    city: String? = null,
    onlyApproved: Boolean = true
  ): Flow<List<WorkshopDocument>> = flow {
    val path = FirestoreCollections.WORKSHOPS
    var query: Query = db.collection(FirestoreCollections.WORKSHOPS)
    if (onlyApproved) {
      query = query.whereEqualTo("approvalStatus", ApprovalStatus.APPROVED.name)
    }
    if (!city.isNullOrBlank()) {
      query = query.whereEqualTo("city", city.trim())
    }
    emitAll(
      query.snapshots()
        .map { snapshot -> snapshot.documents.mapNotNull { it.toWorkshopDocumentOrNull() } }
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

  fun observeWorkshop(workshopId: String): Flow<WorkshopDocument?> = flow {
    FirestoreSchemaValidator.requireValidId(workshopId, "Workshop ID")
    val path = FirestoreCollections.workshopPath(workshopId)
    emitAll(
      db.collection(FirestoreCollections.WORKSHOPS)
        .document(workshopId)
        .snapshots()
        .map { snapshot -> snapshot.toWorkshopDocumentOrNull() }
        .catch { error ->
          val firestoreError = unwrapFirestoreException(error)
          if (firestoreError == null && error is CancellationException) throw error
          val exceptionToLog = firestoreError ?: (error as? Exception)
          if (exceptionToLog != null) {
            handleFirestoreError(exceptionToLog, OperationType.GET, path, auth)
          }
          throw error
        }
    )
  }

  fun observeWorkshopsByOwner(ownerUserId: String): Flow<List<WorkshopDocument>> = flow {
    val activeUid = requireUserId()
    FirestoreSchemaValidator.requireValidId(ownerUserId, "Owner User ID")
    val path = FirestoreCollections.WORKSHOPS
    emitAll(
      db.collection(FirestoreCollections.WORKSHOPS)
        .whereEqualTo("ownerUserId", ownerUserId)
        .snapshots()
        .map { snapshot -> snapshot.documents.mapNotNull { it.toWorkshopDocumentOrNull() } }
        .catch { error ->
          val firestoreError = unwrapFirestoreException(error)
          if (firestoreError == null && error is CancellationException) throw error
          val exceptionToLog = firestoreError ?: (error as? Exception)
          if (exceptionToLog != null && auth.currentUser?.uid == activeUid) {
            handleFirestoreError(exceptionToLog, OperationType.LIST, path, auth)
          }
          throw error
        }
    )
  }

  suspend fun updateWorkshop(workshopId: String, request: WorkshopUpdateRequest): Result<Unit> {
    val path = FirestoreCollections.workshopPath(workshopId)
    return try {
      requireUserId()
      FirestoreSchemaValidator.requireValidId(workshopId, "Workshop ID")
      val updates = request.toUpdateMap()
      db.collection(FirestoreCollections.WORKSHOPS)
        .document(workshopId)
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

  suspend fun updateWorkshopAvailability(
    workshopId: String,
    isOpen: Boolean,
    disabledTimeSlots: List<String>,
    holidayDates: List<String>? = null
  ): Result<Unit> = updateWorkshop(
    workshopId = workshopId,
    request = WorkshopUpdateRequest(
      isOpen = isOpen,
      disabledTimeSlots = disabledTimeSlots,
      holidayDates = holidayDates
    )
  )

  // Admin-only update for workshop approval and verification badges.
  suspend fun updateWorkshopApproval(
    workshopId: String,
    approvalStatus: ApprovalStatus,
    isVerified: Boolean
  ): Result<Unit> {
    val path = FirestoreCollections.workshopPath(workshopId)
    return try {
      requireUserId()
      FirestoreSchemaValidator.requireValidId(workshopId, "Workshop ID")
      db.collection(FirestoreCollections.WORKSHOPS)
        .document(workshopId)
        .update(
          mapOf(
            "approvalStatus" to approvalStatus.name,
            "isVerified" to isVerified,
            "updatedAt" to FieldValue.serverTimestamp()
          )
        )
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path, auth)
      Result.failure(e)
    }
  }

  // Admin-only workshop deletion.
  suspend fun deleteWorkshop(workshopId: String): Result<Unit> {
    val path = FirestoreCollections.workshopPath(workshopId)
    return try {
      requireUserId()
      FirestoreSchemaValidator.requireValidId(workshopId, "Workshop ID")
      db.collection(FirestoreCollections.WORKSHOPS)
        .document(workshopId)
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
