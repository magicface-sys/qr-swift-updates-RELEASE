package com.switz.admin.data

import android.app.Activity
import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.switz.admin.domain.AdminUser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

class SetupException(message: String) : Exception(message)

class SignInCancelledException : Exception("Sign-in cancelled.")

class AdminAuthRepository(private val appContext: Context) {

    private val auth: FirebaseAuth
        get() = FirebaseAuth.getInstance()

    fun currentUser(): AdminUser? =
        runCatching { auth.currentUser?.toAdminUser() }.getOrNull()

    suspend fun signIn(activity: Activity): Result<AdminUser> {
        val clientId = resolveWebClientId(activity)
            ?: return Result.failure(
                SetupException(
                    "Firebase is not configured. Add google-services.json for " +
                        "com.aistudio.switzadmin to admin-app/app/ and rebuild (see README)."
                )
            )
        val credentialManager = CredentialManager.create(activity)
        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(false)
            .setServerClientId(clientId)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()

        return try {
            val response = credentialManager.getCredential(activity, request)
            val cred = response.credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val idToken = GoogleIdTokenCredential.createFrom(cred.data).idToken
                val authResult = auth
                    .signInWithCredential(GoogleAuthProvider.getCredential(idToken, null))
                    .await()
                val user = authResult.user?.toAdminUser()
                    ?: return Result.failure(IllegalStateException("Sign-in completed without a user."))
                Result.success(user)
            } else {
                Result.failure(IllegalStateException("Unexpected credential type returned by Google."))
            }
        } catch (e: GetCredentialCancellationException) {
            Result.failure(SignInCancelledException())
        } catch (e: NoCredentialException) {
            Result.failure(
                IllegalStateException("No Google account found on this device. Add one in Android settings and try again.")
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** Always a fresh token (forceRefresh = true). */
    suspend fun getFreshIdToken(): Result<String> {
        return try {
            val user = auth.currentUser
                ?: return Result.failure(IllegalStateException("Not signed in."))
            val token = user.getIdToken(true).await().token
            if (token.isNullOrBlank()) {
                Result.failure(IllegalStateException("Could not get an ID token."))
            } else {
                Result.success(token)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun signOut(context: Context): Result<Unit> = withContext(NonCancellable) {
        try {
            runCatching {
                CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
            }
            auth.signOut()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun resolveWebClientId(context: Context): String? {
        val id = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
        if (id == 0) return null
        return runCatching { context.getString(id) }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    private fun FirebaseUser.toAdminUser(): AdminUser =
        AdminUser(uid = uid, email = email, displayName = displayName)
}
