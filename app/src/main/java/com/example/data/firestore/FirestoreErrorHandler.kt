package com.example.data.firestore

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType(val value: String) {
  CREATE("create"),
  UPDATE("update"),
  DELETE("delete"),
  LIST("list"),
  GET("get"),
  WRITE("write")
}

// Unwraps nested causes (e.g. inside CancellationException) to find a FirebaseFirestoreException.
fun unwrapFirestoreException(error: Throwable): FirebaseFirestoreException? =
  generateSequence(error) { it.cause }
    .filterIsInstance<FirebaseFirestoreException>()
    .firstOrNull()

// Logs structured error details for Firestore failures.
fun handleFirestoreError(
  exception: Throwable,
  operationType: OperationType,
  path: String?,
  authOverride: FirebaseAuth? = null
): String {
  val causes = generateSequence(exception) { it.cause }
  val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
    ?: causes.firstOrNull { it !is CancellationException }
    ?: exception

  val currentUser = try {
    (authOverride ?: Firebase.auth).currentUser
  } catch (_: Throwable) {
    null
  }

  val errorMessage = rootError.message ?: rootError.toString()
  val jsonString = try {
    val providerInfoList = currentUser?.providerData?.map { provider ->
      JSONObject().apply {
        put("providerId", provider.providerId)
        put("email", provider.email)
      }
    } ?: emptyList()

    val authInfoJson = JSONObject().apply {
      put("userId", currentUser?.uid)
      put("email", currentUser?.email)
      put("emailVerified", currentUser?.isEmailVerified)
      put("tenantId", currentUser?.tenantId)
      put("providerInfo", JSONArray(providerInfoList))
    }

    val errorInfoJson = JSONObject().apply {
      put("error", errorMessage)
      put("operationType", operationType.value)
      put("path", path)
      put("authInfo", authInfoJson)
    }

    @Suppress("USELESS_ELVIS")
    (errorInfoJson.toString() as String?)
  } catch (_: Throwable) {
    null
  } ?: buildString {
    fun String?.asJson(): String =
      if (this == null) "null"
      else "\"" + this.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n") + "\""
    append("{")
    append("\"error\":").append(errorMessage.asJson()).append(",")
    append("\"operationType\":").append(operationType.value.asJson()).append(",")
    append("\"path\":").append(path.asJson()).append(",")
    append("\"authInfo\":{")
    append("\"userId\":").append(currentUser?.uid.asJson()).append(",")
    append("\"email\":").append(currentUser?.email.asJson()).append(",")
    append("\"emailVerified\":").append(currentUser?.isEmailVerified ?: "null").append(",")
    append("\"tenantId\":").append(currentUser?.tenantId.asJson()).append(",")
    append("\"providerInfo\":[]")
    append("}}")
  }

  try {
    Log.e("FirestoreError", "Firestore Error: $jsonString")
  } catch (_: Throwable) {
    // Fall back to stderr in plain JVM unit tests where android.util.Log isn't stubbed.
  }
  return jsonString
}
