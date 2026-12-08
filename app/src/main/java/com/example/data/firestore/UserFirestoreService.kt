package com.example.data.firestore

import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

// Firestore operations for /users/{userId}. Sign-in is handled in the UI layer.
class UserFirestoreService(
  private val db: FirebaseFirestore,
  private val auth: FirebaseAuth = Firebase.auth
) {

  private fun requireUserId(): String =
    auth.currentUser?.uid
      ?: throw IllegalStateException("User must be signed in with Google before accessing user profiles.")

  suspend fun createUser(user: UserDocument, userId: String? = null): Result<UserDocument> {
    val targetUid = userId?.takeIf { it.isNotBlank() } ?: auth.currentUser?.uid.orEmpty()
    val path = FirestoreCollections.userPath(targetUid.ifBlank { "unauthenticated" })
    return try {
      val signedInUid = requireUserId()
      val effectiveUid = userId?.takeIf { it.isNotBlank() } ?: signedInUid
      FirestoreSchemaValidator.requireValidId(effectiveUid, "User ID")
      FirestoreSchemaValidator.validateUser(user)

      val docRef = db.collection(FirestoreCollections.USERS).document(effectiveUid)
      docRef.set(user.toCreateMap(effectiveUid)).await()
      Result.success(user.copy(documentId = effectiveUid, uid = effectiveUid))
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, path, auth)
      Result.failure(e)
    }
  }

  suspend fun getUser(userId: String): Result<UserDocument?> {
    val path = FirestoreCollections.userPath(userId)
    return try {
      requireUserId()
      FirestoreSchemaValidator.requireValidId(userId, "User ID")
      val snapshot = db.collection(FirestoreCollections.USERS).document(userId).get().await()
      Result.success(snapshot.toUserDocumentOrNull())
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.GET, path, auth)
      Result.failure(e)
    }
  }

  suspend fun getCurrentUserProfile(): Result<UserDocument?> {
    val uid = auth.currentUser?.uid
      ?: return Result.failure(IllegalStateException("User is not signed in."))
    return getUser(uid)
  }

  fun observeUser(userId: String): Flow<UserDocument?> = flow {
    val activeUid = requireUserId()
    FirestoreSchemaValidator.requireValidId(userId, "User ID")
    val path = FirestoreCollections.userPath(userId)
    emitAll(
      db.collection(FirestoreCollections.USERS)
        .document(userId)
        .snapshots()
        .map { snapshot -> snapshot.toUserDocumentOrNull() }
        .catch { error ->
          val firestoreError = unwrapFirestoreException(error)
          if (firestoreError == null && error is CancellationException) throw error
          val exceptionToLog = firestoreError ?: (error as? Exception)
          if (exceptionToLog != null && auth.currentUser?.uid == activeUid) {
            handleFirestoreError(exceptionToLog, OperationType.GET, path, auth)
          }
          throw error
        }
    )
  }

  // Admin-only user listing.
  suspend fun listUsers(limit: Long = 100L): Result<List<UserDocument>> {
    val path = FirestoreCollections.USERS
    return try {
      requireUserId()
      val safeLimit = limit.coerceIn(1L, 500L)
      val snapshot = db.collection(FirestoreCollections.USERS)
        .limit(safeLimit)
        .get()
        .await()
      Result.success(snapshot.documents.mapNotNull { it.toUserDocumentOrNull() })
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.LIST, path, auth)
      Result.failure(e)
    }
  }

  suspend fun updateUser(userId: String, request: UserProfileUpdateRequest): Result<Unit> {
    val path = FirestoreCollections.userPath(userId)
    return try {
      requireUserId()
      FirestoreSchemaValidator.requireValidId(userId, "User ID")
      val updates = request.toUpdateMap()
      db.collection(FirestoreCollections.USERS)
        .document(userId)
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

  // Admin-only profile deletion.
  suspend fun deleteUser(userId: String): Result<Unit> {
    val path = FirestoreCollections.userPath(userId)
    return try {
      requireUserId()
      FirestoreSchemaValidator.requireValidId(userId, "User ID")
      db.collection(FirestoreCollections.USERS)
        .document(userId)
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
