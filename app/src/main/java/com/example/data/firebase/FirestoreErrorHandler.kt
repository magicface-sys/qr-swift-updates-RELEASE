package com.example.data.firebase

import android.util.Log
import com.example.BuildConfig
import com.google.firebase.auth.FirebaseAuth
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

private val SENSITIVE_CREDENTIAL_PATTERN = Regex("(AIza[0-9A-Za-z\\-_]{20,}|Bearer\\s+\\S+|ya29\\.[0-9A-Za-z\\-_]+)")

fun redactSensitiveLogText(raw: String): String =
    raw.replace(SENSITIVE_CREDENTIAL_PATTERN, "[REDACTED]")

fun maskEmailForLogs(email: String?): String? {
    val clean = email?.trim()?.takeIf { it.contains("@") } ?: return null
    val local = clean.substringBefore('@')
    val domain = clean.substringAfter('@')
    val visiblePrefix = local.take(1)
    return "$visiblePrefix***@$domain"
}

fun maskUserIdForLogs(uid: String?): String? {
    val clean = uid?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    return if (clean.length <= 6) "***" else "${clean.take(4)}***${clean.takeLast(2)}"
}

fun handleFirestoreError(
    exception: Throwable,
    operationType: OperationType,
    path: String?
): String {
    val causes = generateSequence(exception) { it.cause }
    val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
        ?: causes.firstOrNull { it !is CancellationException }
        ?: exception

    val currentUser = runCatching { FirebaseAuth.getInstance().currentUser }.getOrNull()
    val includeRawDiagnostics = BuildConfig.DEBUG

    val providerInfoList = currentUser?.providerData?.map { provider ->
        JSONObject().apply {
            put("providerId", provider.providerId)
            put("email", if (includeRawDiagnostics) provider.email else maskEmailForLogs(provider.email))
        }
    } ?: emptyList()

    val authInfoJson = JSONObject().apply {
        put("userId", if (includeRawDiagnostics) currentUser?.uid else maskUserIdForLogs(currentUser?.uid))
        put("email", if (includeRawDiagnostics) currentUser?.email else maskEmailForLogs(currentUser?.email))
        put("emailVerified", currentUser?.isEmailVerified)
        put("tenantId", currentUser?.tenantId)
        put("providerInfo", JSONArray(providerInfoList))
    }

    val safeErrorMessage = redactSensitiveLogText(rootError.message ?: rootError::class.java.simpleName)
    val safePath = if (includeRawDiagnostics) {
        path
    } else {
        path?.replace(Regex("/users/[^/]+"), "/users/[UID]")
    }

    val errorInfoJson = JSONObject().apply {
        put("error", safeErrorMessage)
        put("operationType", operationType.value)
        put("path", safePath)
        put("authInfo", authInfoJson)
    }

    val jsonString = errorInfoJson.toString()
    Log.e("FirestoreError", "Firestore Error: $jsonString")
    return jsonString
}
