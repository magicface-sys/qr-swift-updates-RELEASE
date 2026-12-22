package com.example

import android.app.Activity
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.auth.AuthRepository
import com.example.data.auth.AuthUser
import com.example.data.auth.PendingFeatureIntent
import com.example.data.auth.UserAccountProfile
import com.example.domain.qr.QrDataTransferManager
import com.example.domain.qr.TransferQrRecord
import com.example.ui.auth.AuthViewModel
import com.example.ui.theme.AccentScheme
import com.example.ui.theme.InterfaceStyle
import com.example.ui.theme.QrSwiftTheme
import com.example.ui.theme.ThemeCustomization
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Deterministic in-memory AuthRepository for fast Robolectric CUJ & access-control testing.
 */
class FakeAuthRepository(
    initialUser: AuthUser? = null,
    private val silentRestoreUser: AuthUser? = null,
    initialProfileTheme: ThemeCustomization = ThemeCustomization()
) : AuthRepository {

    private val userFlow = MutableStateFlow(initialUser)
    var savedThemeInCloud: ThemeCustomization = initialProfileTheme
        private set
    var profileDeletedInCloud: Boolean = false
        private set
    var signOutCalls: Int = 0
        private set
    var deleteAccountCalls: Int = 0
        private set

    override val currentUser: AuthUser?
        get() = userFlow.value

    override fun observeAuthUser(): Flow<AuthUser?> = userFlow.asStateFlow()

    override suspend fun attemptSilentSignIn(context: Context): Result<AuthUser?> {
        if (userFlow.value == null && silentRestoreUser != null) {
            userFlow.value = silentRestoreUser
        }
        return Result.success(userFlow.value)
    }

    override suspend fun signInWithGoogle(activity: Activity): Result<AuthUser> {
        val user = AuthUser(
            uid = "google_uid_200",
            displayName = "Munesh Pro",
            email = "munesh@qrswift.app"
        )
        userFlow.value = user
        return Result.success(user)
    }

    fun simulateSignIn(user: AuthUser) {
        userFlow.value = user
    }

    override suspend fun signOut(context: Context): Result<Unit> {
        signOutCalls++
        userFlow.value = null
        return Result.success(Unit)
    }

    override suspend fun deleteAccount(context: Context): Result<Unit> {
        deleteAccountCalls++
        profileDeletedInCloud = true
        userFlow.value = null
        return Result.success(Unit)
    }

    override suspend fun loadOrCreateUserProfile(
        user: AuthUser,
        fallbackTheme: ThemeCustomization
    ): Result<UserAccountProfile> {
        return Result.success(
            UserAccountProfile(
                id = user.uid,
                userId = user.uid,
                displayName = user.displayName,
                email = user.email,
                photoUrl = user.photoUrl,
                themeMode = savedThemeInCloud.themeMode.name,
                accentScheme = savedThemeInCloud.accentScheme.name,
                interfaceStyle = savedThemeInCloud.interfaceStyle.name
            )
        )
    }

    override suspend fun saveThemePreferences(
        userId: String,
        theme: ThemeCustomization
    ): Result<Unit> {
        savedThemeInCloud = theme
        return Result.success(Unit)
    }

    override suspend fun updateDisplayName(userId: String, displayName: String): Result<Unit> {
        userFlow.value = userFlow.value?.copy(displayName = displayName)
        return Result.success(Unit)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class QrDataTransferAccuracyTest {

    @Test
    fun `csv encode and decode preserves multilingual unicode quotes commas and multiline content`() {
        val original = listOf(
            TransferQrRecord(
                content = "https://example.com/item?id=1&ref=qr",
                contentType = "URL",
                source = "GENERATED",
                timestamp = 1730000001000L
            ),
            TransferQrRecord(
                content = "Line 1, \"Quoted\", नमस्ते\nLine 2: خوش آمدید 🚀",
                contentType = "TEXT",
                source = "SCANNED_CAMERA",
                timestamp = 1730000002000L
            )
        )

        val csvBytes = QrDataTransferManager.encodeCsvBytes(original)
        val decoded = QrDataTransferManager.decodeCsv(csvBytes.toString(Charsets.UTF_8))

        assertEquals("CSV", decoded.detectedFormat)
        assertEquals(2, decoded.records.size)
        assertEquals(original[0].content, decoded.records[0].content)
        assertEquals(original[1].content, decoded.records[1].content)
        assertEquals("SCANNED_CAMERA", decoded.records[1].source)
        assertEquals(1730000002000L, decoded.records[1].timestamp)
    }

    @Test
    fun `csv export neutralizes formula injection and re-imports original text`() {
        val payload = "=HYPERLINK(\"http://evil.example\",\"click\")"
        val csv = QrDataTransferManager.encodeCsvBytes(
            listOf(TransferQrRecord(payload, "TEXT", "SCANNED_CAMERA", 1730000003000L))
        ).toString(Charsets.UTF_8)

        // The raw cell must not start with a formula character once opened in a spreadsheet.
        val dataLine = csv.removePrefix("\uFEFF").split("\r\n")[1]
        assertTrue(dataLine.startsWith("\"'=") || dataLine.startsWith("'="))

        val decoded = QrDataTransferManager.decodeCsv(csv)
        assertEquals(payload, decoded.records.single().content)
    }

    @Test
    fun `excel xlsx encode and decode round trip preserves unicode and special xml characters`() {
        val original = listOf(
            TransferQrRecord(
                content = "https://qrswift.app/docs?a=1&b=2",
                contentType = "URL",
                source = "GENERATED",
                timestamp = 1730000010000L
            ),
            TransferQrRecord(
                content = "SKU <A&B> \"Pro\" — नमस्ते • خوش آمدید",
                contentType = "TEXT",
                source = "SCANNED_GALLERY",
                timestamp = 1730000020000L
            )
        )

        val xlsxBytes = QrDataTransferManager.encodeXlsxBytes(original)
        // Verify valid ZIP magic header (PK\x03\x04)
        assertEquals(0x50.toByte(), xlsxBytes[0])
        assertEquals(0x4B.toByte(), xlsxBytes[1])

        val decoded = QrDataTransferManager.decodeXlsxBytes(xlsxBytes).getOrThrow()
        assertEquals("Excel (.xlsx)", decoded.detectedFormat)
        assertEquals(2, decoded.records.size)
        assertEquals(original[0].content, decoded.records[0].content)
        assertEquals(original[1].content, decoded.records[1].content)
        assertEquals("SCANNED_GALLERY", decoded.records[1].source)
        assertEquals(1730000020000L, decoded.records[1].timestamp)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AuthAccessControlComposeUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `guest user is blocked from all four restricted features and auto resumes intended feature after login`() {
        val app = ApplicationProvider.getApplicationContext<QrSwiftApplication>()
        val fakeAuth = FakeAuthRepository(initialUser = null)
        val container = QrSwiftContainer(app, authRepositoryOverride = fakeAuth)

        composeRule.setContent {
            QrSwiftTheme {
                QrSwiftApp(
                    container = container,
                    themeCustomization = ThemeCustomization(),
                    skipBulkDuplicates = true
                )
            }
        }
        composeRule.waitForIdle()

        // 1. Guest tapping Product Finder -> Auth Gate
        composeRule.onNodeWithTag("home_product_finder_button")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("auth_gate_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("auth_continue_guest_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        // 2. Guest tapping Import & Export -> Auth Gate
        composeRule.onNodeWithTag("home_import_export_card")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("auth_gate_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("auth_continue_guest_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        // 3. Guest tapping Customize Themes -> Auth Gate
        composeRule.onNodeWithTag("home_customize_themes_card")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("auth_gate_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("auth_continue_guest_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        // 3b. Guest tapping Generate Container -> allowed in Guest Mode (must NOT hit Auth Gate)
        composeRule.onNodeWithTag("home_generate_container_card")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        assertTrue(
            "Guest must be allowed to open Generate Container without AuthGate",
            composeRule.onAllNodesWithTag("auth_gate_screen").fetchSemanticsNodes().isEmpty()
        )
        composeRule.onNodeWithTag("container_back").performClick()
        composeRule.waitForIdle()

        // 4. Guest tapping Bulk QR -> Auth Gate, then signing in auto-opens Bulk QR!
        composeRule.onNodeWithTag("nav_bulk").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("auth_gate_screen").assertIsDisplayed()

        // Simulate successful Google Sign-In
        fakeAuth.simulateSignIn(
            AuthUser(uid = "uid_auto_resume", displayName = "Munesh", email = "munesh@example.com")
        )
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithTag("bulk_multiline_input").fetchSemanticsNodes().isNotEmpty()
        }

        // Verify Bulk QR works once authenticated
        composeRule.onNodeWithTag("bulk_multiline_input")
            .performScrollTo()
            .performTextInput("https://example.com/1\nनमस्ते\nخوش آمدید")
        composeRule.onNodeWithTag("bulk_generate_button")
            .performScrollTo()
            .performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithTag("bulk_export_zip_button").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("bulk_results_list")
            .performScrollToNode(hasTestTag("bulk_entry_row_1"))
        composeRule.onNodeWithTag("bulk_entry_row_1").assertIsDisplayed()
    }

    @Test
    fun `authenticated user accesses import export customize themes profile logout and delete account`() {
        val app = ApplicationProvider.getApplicationContext<QrSwiftApplication>()
        val signedIn = AuthUser(
            uid = "uid_full_test",
            displayName = "Munesh Dev",
            email = "muviz@hotmail.com"
        )
        val fakeAuth = FakeAuthRepository(initialUser = signedIn)
        val container = QrSwiftContainer(app, authRepositoryOverride = fakeAuth)

        composeRule.setContent {
            QrSwiftTheme {
                QrSwiftApp(
                    container = container,
                    themeCustomization = ThemeCustomization(),
                    skipBulkDuplicates = true
                )
            }
        }
        composeRule.waitForIdle()

        // Open Import & Export Screen
        composeRule.onNodeWithTag("home_import_export_card")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("import_export_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("transfer_tab_1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("transfer_export_card").assertIsDisplayed()
        composeRule.onNodeWithTag("transfer_back_button").performClick()
        composeRule.waitForIdle()

        // Open Customize Themes Screen & pick Emerald Cyan (syncs to cloud)
        composeRule.onNodeWithTag("home_customize_themes_card")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("theme_customization_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("theme_accent_emerald_cyan")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        val syncDeadline = System.currentTimeMillis() + 3_000L
        val mainLooper = org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
        while (fakeAuth.savedThemeInCloud.accentScheme != AccentScheme.EMERALD_CYAN &&
            System.currentTimeMillis() < syncDeadline
        ) {
            mainLooper.idle()
            composeRule.waitForIdle()
            Thread.sleep(25)
        }
        assertEquals(
            "Expected cloud theme EMERALD_CYAN (user=${fakeAuth.currentUser}, saved=${fakeAuth.savedThemeInCloud})",
            AccentScheme.EMERALD_CYAN,
            fakeAuth.savedThemeInCloud.accentScheme
        )
        composeRule.onNodeWithTag("theme_studio_back_button")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()

        // Open Profile Screen & Sign Out -> re-locks restricted features
        composeRule.onNodeWithTag("home_account_button")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("user_profile_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("profile_display_name").assertIsDisplayed()
        composeRule.onNodeWithTag("profile_sign_out_button")
            .performScrollTo()
            .performClick()
        val signOutDeadline = System.currentTimeMillis() + 3_000L
        while ((fakeAuth.signOutCalls < 1 || fakeAuth.currentUser != null) &&
            System.currentTimeMillis() < signOutDeadline
        ) {
            mainLooper.idle()
            composeRule.waitForIdle()
            Thread.sleep(25)
        }

        assertEquals(1, fakeAuth.signOutCalls)
        assertNull(fakeAuth.currentUser)

        // Confirm restricted feature is locked again after logout. The UI observes the signed-out
        // state asynchronously, so retry the navigation until the gate appears instead of asserting
        // immediately (this assertion was flaky on slow CI runners).
        val gateDeadline = System.currentTimeMillis() + 10_000L
        while (composeRule.onAllNodesWithTag("auth_gate_screen").fetchSemanticsNodes().isEmpty() &&
            System.currentTimeMillis() < gateDeadline
        ) {
            mainLooper.idle()
            composeRule.waitForIdle()
            if (composeRule.onAllNodesWithTag("nav_bulk").fetchSemanticsNodes().isNotEmpty()) {
                composeRule.onNodeWithTag("nav_bulk").performClick()
            }
            composeRule.waitForIdle()
            Thread.sleep(50)
        }
        composeRule.onNodeWithTag("auth_gate_screen").assertIsDisplayed()
    }

    @Test
    fun `session restoration and account deletion work end to end in AuthViewModel`() {
        val app = ApplicationProvider.getApplicationContext<QrSwiftApplication>()
        val restoredUser = AuthUser(
            uid = "uid_restored",
            displayName = "Returning User",
            email = "returning@example.com"
        )
        val cloudTheme = ThemeCustomization(
            themeMode = ThemeMode.LIGHT,
            accentScheme = AccentScheme.ROYAL_AMETHYST,
            interfaceStyle = InterfaceStyle.HIGH_CONTRAST
        )
        val fakeAuth = FakeAuthRepository(
            initialUser = null,
            silentRestoreUser = restoredUser,
            initialProfileTheme = cloudTheme
        )
        val prefs = app.container.userPreferencesRepository
        val vm = AuthViewModel(fakeAuth, prefs)
        val mainLooper = org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
        mainLooper.idle()

        // Initially guest: restricted feature blocked
        assertFalse(vm.requestFeatureAccess(PendingFeatureIntent.OpenImportExport))
        assertTrue(vm.uiState.value.showAuthGate)

        // Silent session restore unlocks features
        vm.attemptSilentSignInOnce(app)
        mainLooper.idle()
        assertTrue(vm.uiState.value.isSignedIn)
        assertTrue(vm.requestFeatureAccess(PendingFeatureIntent.OpenImportExport))

        // Delete account removes cloud profile and clears auth session
        var deletedCallbackFired = false
        vm.deleteAccount(app) { deletedCallbackFired = true }
        val deadline = System.currentTimeMillis() + 3_000L
        while (!deletedCallbackFired && System.currentTimeMillis() < deadline) {
            mainLooper.idle()
            Thread.sleep(25)
        }
        mainLooper.idle()

        assertTrue(deletedCallbackFired)
        assertTrue(fakeAuth.profileDeletedInCloud)
        assertEquals(1, fakeAuth.deleteAccountCalls)
        assertFalse(vm.uiState.value.isSignedIn)
    }
}
