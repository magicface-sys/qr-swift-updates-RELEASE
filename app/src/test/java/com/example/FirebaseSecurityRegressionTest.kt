package com.example

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.example.data.firebase.AppCheckProviderMode
import com.example.data.firebase.OperationType
import com.example.data.firebase.configureAppCheck
import com.example.data.firebase.handleFirestoreError
import com.example.data.firebase.maskEmailForLogs
import com.example.data.firebase.maskUserIdForLogs
import com.example.data.firebase.redactSensitiveLogText
import com.google.firebase.FirebaseApp
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FirebaseSecurityRegressionTest {

    private fun locateRepoFile(vararg candidates: String): File? =
        candidates.map(::File).firstOrNull { it.exists() }

    @Test
    fun `legacy conflicting firebase-applet-config json is removed and google-services targets official project`() {
        val staleRootConfig = locateRepoFile("firebase-applet-config.json", "../firebase-applet-config.json")
        assertTrue(
            "Stale legacy firebase-applet-config.json must not exist in repository root.",
            staleRootConfig == null
        )

        val googleServicesFile = locateRepoFile("google-services.json", "app/google-services.json")
        assertNotNull("app/google-services.json must be preserved", googleServicesFile)

        val raw = googleServicesFile!!.readText()
        assertFalse("google-services.json must not contain client_secret", raw.contains("client_secret"))
        assertFalse("google-services.json must not reference legacy conflicting project", raw.contains("project-63197da1"))

        val json = JSONObject(raw)
        val projectId = json.getJSONObject("project_info").getString("project_id")
        assertEquals("gen-lang-client-0163749146", projectId)

        val clients = json.getJSONArray("client")
        assertTrue(clients.length() >= 1)
        // google-services.json can list several apps; pick the one for this applicationId
        // instead of assuming it is the first entry.
        val expectedPackage = "com.aistudio.qrswift.kxvpqm"
        val primaryClient = (0 until clients.length())
            .map { clients.getJSONObject(it) }
            .firstOrNull {
                it.optJSONObject("client_info")
                    ?.optJSONObject("android_client_info")
                    ?.optString("package_name") == expectedPackage
            }
        assertNotNull("google-services.json must contain a client for $expectedPackage", primaryClient)
        primaryClient!!

        // Verify both Android (type 1) and Web (type 3 -> default_web_client_id) OAuth clients exist
        val oauthClients = primaryClient.getJSONArray("oauth_client")
        val clientTypes = (0 until oauthClients.length()).map {
            oauthClients.getJSONObject(it).getInt("client_type")
        }
        assertTrue("Android OAuth client (type 1) must be configured", 1 in clientTypes)
        assertTrue("Web OAuth client (type 3) for Credential Manager must be configured", 3 in clientTypes)
    }

    @Test
    fun `app resources bind official firestore database id without hardcoded secrets`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbId = context.getString(R.string.firestore_database_id)
        assertEquals("ai-studio-android-qrswift-3672524c-41ed-4122-aa12-83d4dca48cba", dbId)

        val webClientIdRes = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
        assertTrue("default_web_client_id should resolve from google-services plugin", webClientIdRes != 0)
        assertTrue(context.getString(webClientIdRes).endsWith(".apps.googleusercontent.com"))
    }

    @Test
    fun `configureAppCheck persists debug token synchronously in debug and installs Play Integrity in release`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }
        val testDebugToken = "test-debug-token-regression-value"
        val launchIntent = Intent().apply {
            putExtra("FIREBASE_APPCHECK_DEBUG_TOKEN", testDebugToken)
        }

        val debugMode = configureAppCheck(context, launchIntent, isDebugBuild = true)
        assertEquals(AppCheckProviderMode.DEBUG, debugMode)

        val persistenceKey = FirebaseApp.getInstance().persistenceKey
        val prefs = context.getSharedPreferences(
            "com.google.firebase.appcheck.debug.store.$persistenceKey",
            Context.MODE_PRIVATE
        )
        assertEquals(testDebugToken, prefs.getString("com.google.firebase.appcheck.debug.DEBUG_SECRET", null))

        val releaseMode = configureAppCheck(context, null, isDebugBuild = false)
        assertEquals(AppCheckProviderMode.PLAY_INTEGRITY, releaseMode)
    }

    @Test
    fun `firestore error handler masks pii and redacts credential strings cleanly`() {
        assertEquals("m***@qrswift.app", maskEmailForLogs("munesh@qrswift.app"))
        assertEquals("uid_***89", maskUserIdForLogs("uid_123456789"))

        val fakeApiKeySample = "AIza" + "FakeKeyForRegexValidationTest987654321"
        val sanitized = redactSensitiveLogText(
            "HTTP 403 key=$fakeApiKeySample Authorization=Bearer secret_tok_abc123"
        )
        assertFalse(sanitized.contains(fakeApiKeySample))
        assertFalse(sanitized.contains("secret_tok_abc123"))
        assertTrue(sanitized.contains("[REDACTED]"))

        val errorJson = handleFirestoreError(
            IllegalStateException("Request denied with $fakeApiKeySample"),
            OperationType.WRITE,
            "users/alice_123/websites/site_1"
        )
        assertFalse(errorJson.contains(fakeApiKeySample))
        val parsed = JSONObject(errorJson)
        assertEquals("write", parsed.getString("operationType"))
    }

    @Test
    fun `auth viewmodel handles google sign in cancellation failure and sign out cleanly`() {
        val app = ApplicationProvider.getApplicationContext<QrSwiftApplication>()
        val activity = org.robolectric.Robolectric.buildActivity(android.app.Activity::class.java).setup().get()
        val prefs = app.container.userPreferencesRepository

        val cancelRepo = object : com.example.data.auth.AuthRepository {
            private val flow = kotlinx.coroutines.flow.MutableStateFlow<com.example.data.auth.AuthUser?>(null)
            override val currentUser: com.example.data.auth.AuthUser? get() = flow.value
            override fun observeAuthUser() = flow
            override suspend fun attemptSilentSignIn(context: Context) = Result.success<com.example.data.auth.AuthUser?>(null)
            override suspend fun signInWithGoogle(activity: android.app.Activity): Result<com.example.data.auth.AuthUser> =
                Result.failure(com.example.data.auth.AuthCancelledException("User dismissed picker"))
            override suspend fun signOut(context: Context) = Result.success(Unit)
            override suspend fun deleteAccount(context: Context) = Result.success(Unit)
            override suspend fun loadOrCreateUserProfile(
                user: com.example.data.auth.AuthUser,
                fallbackTheme: com.example.ui.theme.ThemeCustomization
            ) = Result.failure<com.example.data.auth.UserAccountProfile>(IllegalStateException("unused"))
            override suspend fun saveThemePreferences(userId: String, theme: com.example.ui.theme.ThemeCustomization) = Result.success(Unit)
            override suspend fun updateDisplayName(userId: String, displayName: String) = Result.success(Unit)
        }

        val cancelVm = com.example.ui.auth.AuthViewModel(cancelRepo, prefs)
        val mainLooper = org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
        mainLooper.idle()

        cancelVm.signInWithGoogle(activity)
        val deadline = System.currentTimeMillis() + 2_000L
        while (cancelVm.uiState.value.statusMessage == null && System.currentTimeMillis() < deadline) {
            mainLooper.idle()
            Thread.sleep(20)
        }
        assertFalse(cancelVm.uiState.value.isLoading)
        assertFalse(cancelVm.uiState.value.isSignedIn)
        assertEquals(null, cancelVm.uiState.value.errorMessage)
        assertTrue(cancelVm.uiState.value.statusMessage?.contains("cancelled", ignoreCase = true) == true)

        // Verify unexpected configuration failure surfaces clean error without crashing
        val errorRepo = object : com.example.data.auth.AuthRepository {
            private val flow = kotlinx.coroutines.flow.MutableStateFlow<com.example.data.auth.AuthUser?>(null)
            override val currentUser: com.example.data.auth.AuthUser? get() = flow.value
            override fun observeAuthUser() = flow
            override suspend fun attemptSilentSignIn(context: Context) = Result.success<com.example.data.auth.AuthUser?>(null)
            override suspend fun signInWithGoogle(activity: android.app.Activity): Result<com.example.data.auth.AuthUser> =
                Result.failure(IllegalStateException("Play Services configuration error"))
            override suspend fun signOut(context: Context) = Result.success(Unit)
            override suspend fun deleteAccount(context: Context) = Result.success(Unit)
            override suspend fun loadOrCreateUserProfile(
                user: com.example.data.auth.AuthUser,
                fallbackTheme: com.example.ui.theme.ThemeCustomization
            ) = Result.failure<com.example.data.auth.UserAccountProfile>(IllegalStateException("unused"))
            override suspend fun saveThemePreferences(userId: String, theme: com.example.ui.theme.ThemeCustomization) = Result.success(Unit)
            override suspend fun updateDisplayName(userId: String, displayName: String) = Result.success(Unit)
        }

        val errorVm = com.example.ui.auth.AuthViewModel(errorRepo, prefs)
        mainLooper.idle()
        errorVm.signInWithGoogle(activity)
        val errDeadline = System.currentTimeMillis() + 2_000L
        while (errorVm.uiState.value.errorMessage == null && System.currentTimeMillis() < errDeadline) {
            mainLooper.idle()
            Thread.sleep(20)
        }
        assertFalse(errorVm.uiState.value.isLoading)
        assertFalse(errorVm.uiState.value.isSignedIn)
        assertTrue(errorVm.uiState.value.errorMessage?.contains("configuration error", ignoreCase = true) == true)
    }
}
