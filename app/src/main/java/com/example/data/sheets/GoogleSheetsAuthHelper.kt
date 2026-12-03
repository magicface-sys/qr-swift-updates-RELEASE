package com.example.data.sheets

import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Task
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Acquires short-lived OAuth 2.0 access tokens for Google Sheets via Google Play Services
 * AuthorizationClient using the single least-privilege scope approved by the user.
 * Tokens are kept strictly in memory and never logged or written to local storage.
 */
object GoogleSheetsAuthHelper {

    const val SCOPE_SPREADSHEETS = "https://www.googleapis.com/auth/spreadsheets"

    suspend fun requestSheetsAuthorization(context: Context): SheetsAuthOutcome {
        return try {
            val request = AuthorizationRequest.builder()
                .setRequestedScopes(listOf(Scope(SCOPE_SPREADSHEETS)))
                .build()

            val result = Identity.getAuthorizationClient(context)
                .authorize(request)
                .awaitTask()

            when {
                result.hasResolution() && result.pendingIntent != null -> {
                    SheetsAuthOutcome.NeedsResolution(result.pendingIntent!!)
                }
                !result.accessToken.isNullOrBlank() -> {
                    SheetsAuthOutcome.Authorized(result.accessToken!!)
                }
                else -> {
                    SheetsAuthOutcome.Error(
                        "Google Sheets permission was not granted. Please try authorizing again."
                    )
                }
            }
        } catch (e: ApiException) {
            SheetsAuthOutcome.Error(
                "Unable to authorize Google Sheets (code ${e.statusCode}). Ensure Google Play services is available and try again."
            )
        } catch (e: Exception) {
            SheetsAuthOutcome.Error(
                e.localizedMessage ?: "Failed to request Google Sheets authorization."
            )
        }
    }

    fun extractAccessTokenFromIntent(context: Context, data: Intent?): Result<String> {
        if (data == null) {
            return Result.failure(IllegalStateException("Google Sheets authorization was cancelled."))
        }
        return runCatching {
            val authResult = Identity.getAuthorizationClient(context)
                .getAuthorizationResultFromIntent(data)
            val token = authResult.accessToken
            if (token.isNullOrBlank()) {
                throw IllegalStateException("Google Sheets access token was not returned.")
            }
            token
        }
    }

    private suspend fun <T> Task<T>.awaitTask(): T = suspendCancellableCoroutine { cont ->
        addOnSuccessListener { value ->
            if (cont.isActive) cont.resume(value)
        }
        addOnFailureListener { exception ->
            if (cont.isActive) cont.resumeWithException(exception)
        }
        addOnCanceledListener {
            if (cont.isActive) cont.cancel()
        }
    }
}
