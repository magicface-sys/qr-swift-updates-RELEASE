package com.example.data.auth

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.ui.theme.ThemeCustomization
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

interface AuthRepository {
    val currentUser: AuthUser?
    fun observeAuthUser(): Flow<AuthUser?>
    suspend fun attemptSilentSignIn(context: Context): Result<AuthUser?>
    suspend fun signInWithGoogle(activity: Activity): Result<AuthUser>
    suspend fun signOut(context: Context): Result<Unit>
    suspend fun deleteAccount(context: Context): Result<Unit>
    suspend fun loadOrCreateUserProfile(
        user: AuthUser,
        fallbackTheme: ThemeCustomization
    ): Result<UserAccountProfile>
    suspend fun saveThemePreferences(
        userId: String,
        theme: ThemeCustomization
    ): Result<Unit>
    suspend fun updateDisplayName(
        userId: String,
        displayName: String
    ): Result<Unit>
}

class FirebaseAuthRepository(
    private val appContext: Context,
    private val authProvider: () -> FirebaseAuth = { Firebase.auth },
    private val firestoreProvider: () -> FirebaseFirestore = {
        FirebaseFirestore.getInstance(
            appContext.getString(R.string.firestore_database_id)
        )
    }
) : AuthRepository {

    companion object {
        private const val TAG = "Auth"
        private const val USERS_COLLECTION = "users"
        private const val MAX_DISPLAY_NAME_LEN = 80
        private const val DELETE_PAGE_SIZE = 500L
        private const val MAX_DELETE_PAGES = 200
    }

    private val auth: FirebaseAuth
        get() = authProvider()

    private val db: FirebaseFirestore
        get() = firestoreProvider()

    override val currentUser: AuthUser?
        get() = runCatching { auth.currentUser?.toAuthUser() }.getOrNull()

    override fun observeAuthUser(): Flow<AuthUser?> = callbackFlow {
        val firebaseAuth = runCatching { auth }.getOrNull()
        if (firebaseAuth == null) {
            trySend(null)
            awaitClose {}
            return@callbackFlow
        }
        val listener = FirebaseAuth.AuthStateListener { instance ->
            trySend(instance.currentUser?.toAuthUser())
        }
        firebaseAuth.addAuthStateListener(listener)
        trySend(firebaseAuth.currentUser?.toAuthUser())
        awaitClose { firebaseAuth.removeAuthStateListener(listener) }
    }

    /**
     * Non-blocking silent startup sign-in for previously authorized Google accounts.
     * Uses a single-option GetCredentialRequest (GetGoogleIdOption) per API 36 requirement.
     * Never forces sign-in; guests continue uninterrupted if no credential is available.
     */
    override suspend fun attemptSilentSignIn(context: Context): Result<AuthUser?> {
        val existing = currentUser
        if (existing != null) return Result.success(existing)

        val clientId = resolveWebClientId(context) ?: return Result.success(null)
        val credentialManager = CredentialManager.create(context)
        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(true)
            .setServerClientId(clientId)
            .setAutoSelectEnabled(true)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()

        return try {
            val response = credentialManager.getCredential(context, request)
            val cred = response.credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val idToken = GoogleIdTokenCredential.createFrom(cred.data).idToken
                val authResult = auth
                    .signInWithCredential(GoogleAuthProvider.getCredential(idToken, null))
                    .await()
                Result.success(authResult.user?.toAuthUser())
            } else {
                Result.success(null)
            }
        } catch (e: NoCredentialException) {
            Log.d(TAG, "No authorized Google credential for silent sign-in.")
            Result.success(null)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.d(TAG, "Silent auto sign-in unavailable (guest mode active): ${e.message}")
            Result.success(null)
        }
    }

    /**
     * Interactive Google Sign-In via Jetpack Credential Manager.
     * Uses a single-option GetCredentialRequest (GetSignInWithGoogleOption).
     */
    override suspend fun signInWithGoogle(activity: Activity): Result<AuthUser> {
        val clientId = resolveWebClientId(activity)
            ?: return Result.failure(
                IllegalStateException("Google Sign-In configuration missing: default_web_client_id not found.")
            )
        val credentialManager = CredentialManager.create(activity)
        val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(signInOption)
            .build()

        return try {
            val response = credentialManager.getCredential(activity, request)
            val cred = response.credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val idToken = GoogleIdTokenCredential.createFrom(cred.data).idToken
                val authResult = auth
                    .signInWithCredential(GoogleAuthProvider.getCredential(idToken, null))
                    .await()
                val signedIn = authResult.user?.toAuthUser()
                    ?: return Result.failure(IllegalStateException("Google sign-in completed without a user profile."))
                Result.success(signedIn)
            } else {
                Result.failure(IllegalStateException("Unexpected credential type returned by Google Sign-In."))
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w(TAG, "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
            Result.failure(AuthCancelledException("Sign-in cancelled."))
        } catch (e: NoCredentialException) {
            Log.w(TAG, "No Google account available on device: ${e.message}")
            Result.failure(IllegalStateException("No Google account found on this device. Add a Google account in Settings and try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Google Sign-In failed", e)
            Result.failure(e)
        }
    }

    override suspend fun signOut(context: Context): Result<Unit> = withContext(NonCancellable) {
        try {
            val credentialManager = CredentialManager.create(context)
            runCatching {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            }.onFailure { e ->
                Log.w(TAG, "Failed to clear credential state: ${e.message}")
            }
            auth.signOut()
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Sign-out failed", e)
            Result.failure(e)
        }
    }

    override suspend fun deleteAccount(context: Context): Result<Unit> = withContext(NonCancellable) {
        val firebaseUser = auth.currentUser
            ?: return@withContext Result.failure(IllegalStateException("No signed-in account found."))
        val uid = firebaseUser.uid
        val docPath = "$USERS_COLLECTION/$uid"

        return@withContext try {
            // Delete owned Firestore subcollections and profile document first while auth token is active
            runCatching {
                val userDoc = db.collection(USERS_COLLECTION).document(uid)
                val subcollections = listOf("devices", "securityEvents", "backups", "websites")
                for (sub in subcollections) {
                    runCatching {
                        // Page through the whole subcollection so nothing beyond the first 500 documents is left behind.
                        var pages = 0
                        while (pages < MAX_DELETE_PAGES) {
                            val snap = userDoc.collection(sub).limit(DELETE_PAGE_SIZE).get().await()
                            if (snap.isEmpty) break
                            snap.documents.forEach { doc -> doc.reference.delete().await() }
                            pages++
                        }
                    }.onFailure { err ->
                        if (err is CancellationException) throw err
                        handleFirestoreError(err, OperationType.DELETE, "$docPath/$sub")
                    }
                }
                runCatching {
                    userDoc.collection("securityState").document("recovery").delete().await()
                }.onFailure { err ->
                    handleFirestoreError(err, OperationType.DELETE, "$docPath/securityState/recovery")
                }
                userDoc.delete().await()
            }.onFailure { err ->
                handleFirestoreError(err, OperationType.DELETE, docPath)
            }

            // Remove anything shared with the admin dashboard (opt-in profile, usage logs, pending suggestions)
            runCatching {
                com.example.data.insights.FirestoreInsightSink.purgeFor(db, uid)
            }.onFailure { err ->
                if (err is CancellationException) throw err
                Log.w(TAG, "Could not remove shared insight data: ${err.message}")
            }

            // Delete Firebase Auth account
            firebaseUser.delete().await()

            // Clear cached Credential Manager state
            runCatching {
                CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
            }.onFailure { e ->
                Log.w(TAG, "Failed to clear credential state after deletion: ${e.message}")
            }
            Result.success(Unit)
        } catch (e: FirebaseAuthRecentLoginRequiredException) {
            Result.failure(RecentLoginRequiredException())
        } catch (e: Exception) {
            Log.e(TAG, "Delete account failed", e)
            Result.failure(e)
        }
    }

    override suspend fun loadOrCreateUserProfile(
        user: AuthUser,
        fallbackTheme: ThemeCustomization
    ): Result<UserAccountProfile> {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank() || uid != user.uid) {
            return Result.failure(IllegalStateException("User must be signed in before accessing account profile."))
        }
        val docPath = "$USERS_COLLECTION/$uid"

        return try {
            val docRef = db.collection(USERS_COLLECTION).document(uid)
            val snapshot = docRef.get().await()
            if (snapshot.exists()) {
                val existingProfile = snapshot.toObject(
                    UserAccountProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
                if (existingProfile != null) {
                    return Result.success(existingProfile)
                }
            }

            val safeName = sanitizeDisplayName(user.displayName)
            val payload = buildMap<String, Any> {
                put("userId", uid)
                put("displayName", safeName)
                user.email?.trim()?.takeIf { it.isNotEmpty() && it.length <= 160 }?.let {
                    put("email", it)
                }
                user.photoUrl?.trim()?.takeIf { it.startsWith("https://") && it.length <= 500 }?.let {
                    put("photoUrl", it)
                }
                put("themeMode", fallbackTheme.themeMode.name)
                put("accentScheme", fallbackTheme.accentScheme.name)
                put("interfaceStyle", fallbackTheme.interfaceStyle.name)
                put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }
            docRef.set(payload).await()

            Result.success(
                UserAccountProfile(
                    id = uid,
                    userId = uid,
                    displayName = safeName,
                    email = user.email,
                    photoUrl = user.photoUrl,
                    themeMode = fallbackTheme.themeMode.name,
                    accentScheme = fallbackTheme.accentScheme.name,
                    interfaceStyle = fallbackTheme.interfaceStyle.name
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun saveThemePreferences(
        userId: String,
        theme: ThemeCustomization
    ): Result<Unit> {
        val docPath = "$USERS_COLLECTION/$userId"
        return try {
            val uid = auth.currentUser?.uid
                ?: error("User must be signed in with Google before saving theme preferences.")
            check(uid == userId) { "Signed-in user changed; refusing cross-user write." }
            val docRef = db.collection(USERS_COLLECTION).document(uid)
            val snapshot = docRef.get().await()
            if (!snapshot.exists()) {
                val authUser = auth.currentUser?.toAuthUser()
                    ?: AuthUser(uid = uid, displayName = "BigBee Picker User")
                loadOrCreateUserProfile(authUser, theme).getOrThrow()
            } else {
                docRef.update(
                    mapOf(
                        "themeMode" to theme.themeMode.name,
                        "accentScheme" to theme.accentScheme.name,
                        "interfaceStyle" to theme.interfaceStyle.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun updateDisplayName(
        userId: String,
        displayName: String
    ): Result<Unit> {
        val docPath = "$USERS_COLLECTION/$userId"
        return try {
            val uid = auth.currentUser?.uid
                ?: error("User must be signed in with Google before updating profile.")
            check(uid == userId) { "Signed-in user changed; refusing cross-user write." }
            val safeName = sanitizeDisplayName(displayName)
            val docRef = db.collection(USERS_COLLECTION).document(uid)
            docRef.update(
                mapOf(
                    "displayName" to safeName,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    // Dynamic lookup avoids hard compile-time failure when app/google-services.json is absent (e.g. local/CI builds without secrets).
    @android.annotation.SuppressLint("DiscouragedApi")
    private fun resolveWebClientId(context: Context): String? = runCatching {
        val resId = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
        if (resId != 0) context.getString(resId) else null
    }.getOrNull()?.takeIf { it.isNotBlank() }

    private fun sanitizeDisplayName(raw: String): String {
        val trimmed = raw.trim().take(MAX_DISPLAY_NAME_LEN)
        return trimmed.ifEmpty { "BigBee Picker User" }
    }

    private fun FirebaseUser.toAuthUser(): AuthUser {
        val resolvedName = displayName?.trim()?.takeIf { it.isNotEmpty() }
            ?: email?.substringBefore('@')?.takeIf { it.isNotBlank() }
            ?: "BigBee Picker User"
        return AuthUser(
            uid = uid,
            displayName = resolvedName,
            email = email,
            photoUrl = photoUrl?.toString()
        )
    }
}
