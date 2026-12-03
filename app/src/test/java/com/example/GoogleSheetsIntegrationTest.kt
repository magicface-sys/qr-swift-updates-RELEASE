package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.data.auth.AuthUser
import com.example.data.local.HistoryEntity
import com.example.data.sheets.GoogleSheetsGateway
import com.example.data.sheets.GoogleSheetsRepository
import com.example.data.sheets.SheetsExportRequest
import com.example.data.sheets.SheetsSyncResult
import com.example.ui.theme.AccentScheme
import com.example.ui.theme.InterfaceStyle
import com.example.ui.theme.QrSwiftTheme
import com.example.ui.theme.ThemeCustomization
import com.example.ui.theme.ThemeMode
import com.example.ui.transfer.ImportExportViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

class FakeGoogleSheetsGateway(
    private val shouldFailWith: String? = null
) : GoogleSheetsGateway {

    var lastAccessToken: String? = null
        private set
    var lastRequest: SheetsExportRequest? = null
        private set
    var syncCalls: Int = 0
        private set

    override suspend fun syncUserDataToSheets(
        accessToken: String,
        request: SheetsExportRequest
    ): Result<SheetsSyncResult> {
        syncCalls++
        lastAccessToken = accessToken
        lastRequest = request
        if (shouldFailWith != null) {
            return Result.failure(IllegalStateException(shouldFailWith))
        }
        val isNew = request.existingSpreadsheetIdOrUrl.isBlank()
        val id = if (isNew) {
            "1AbCdEfGhIjKlMnOpQrStUvWxYz0123456789"
        } else {
            GoogleSheetsRepository.extractValidSpreadsheetId(request.existingSpreadsheetIdOrUrl)
                ?: "1AbCdEfGhIjKlMnOpQrStUvWxYz0123456789"
        }
        val rows = (if (request.includeAccountSummary) 9 else 0) +
            (if (request.includeQrRecords) request.qrRecords.size + 1 else 0)
        return Result.success(
            SheetsSyncResult(
                spreadsheetId = id,
                spreadsheetUrl = "https://docs.google.com/spreadsheets/d/$id/edit",
                rowsWritten = rows,
                createdNewSheet = isNew,
                sanitizedFormulaCells = 1
            )
        )
    }
}

class GoogleSheetsSecurityAndPayloadUnitTest {

    @Test
    fun `extractValidSpreadsheetId accepts valid Google Sheets URLs and raw IDs and rejects malicious input`() {
        val validId = "1BxiMVs0XRA5nFMdKvBdBZjgmUUqptlbs74OgvE2upms"
        assertEquals(validId, GoogleSheetsRepository.extractValidSpreadsheetId(validId))
        assertEquals(
            validId,
            GoogleSheetsRepository.extractValidSpreadsheetId(
                "https://docs.google.com/spreadsheets/d/$validId/edit#gid=0"
            )
        )
        assertEquals(
            validId,
            GoogleSheetsRepository.extractValidSpreadsheetId(
                "https://docs.google.com/spreadsheets/d/$validId?usp=sharing"
            )
        )

        // Reject SSRF, HTTP downgrade, path traversal, and short/invalid inputs
        assertNull(GoogleSheetsRepository.extractValidSpreadsheetId(""))
        assertNull(GoogleSheetsRepository.extractValidSpreadsheetId("short_id"))
        assertNull(GoogleSheetsRepository.extractValidSpreadsheetId("../other-endpoint/12345678901234567890"))
        assertNull(GoogleSheetsRepository.extractValidSpreadsheetId("http://docs.google.com/spreadsheets/d/$validId/edit"))
        assertNull(GoogleSheetsRepository.extractValidSpreadsheetId("https://evil.example/spreadsheets/d/$validId/edit"))
        assertNull(GoogleSheetsRepository.extractValidSpreadsheetId("$validId/values:clear"))
    }

    @Test
    fun `payload builders include necessary user data and sanitize formula injection while preserving unicode`() {
        val user = AuthUser(
            uid = "uid_sheets_01",
            displayName = "=HYPERLINK(\"https://evil.test\",\"Munesh\")",
            email = "munesh@example.com"
        )
        val theme = ThemeCustomization(
            themeMode = ThemeMode.DARK,
            accentScheme = AccentScheme.EMERALD_CYAN,
            interfaceStyle = InterfaceStyle.HIGH_CONTRAST
        )
        val records = listOf(
            HistoryEntity(
                id = 1L,
                content = "=CMD|' /C calc'!A0",
                contentType = "TEXT",
                source = "SCANNED_CAMERA",
                createdAt = 1730000001000L,
                title = "+InjectedTitle",
                isFavorite = true,
                barcodeFormat = "QR_CODE"
            ),
            HistoryEntity(
                id = 2L,
                content = "नमस्ते • خوش آمدید 🚀 https://qrswift.app",
                contentType = "URL",
                source = "GENERATED",
                createdAt = 1730000002000L,
                title = "Multilingual Link",
                isFavorite = false,
                barcodeFormat = "QR_CODE"
            )
        )
        val request = SheetsExportRequest(
            user = user,
            themeCustomization = theme,
            qrRecords = records
        )

        val (accountRows, accountSanitized) = GoogleSheetsRepository.buildAccountSummaryRows(request)
        assertEquals(9, accountRows.size)
        assertTrue("Dangerous displayName formula must be sanitized", accountSanitized >= 1)
        assertTrue(accountRows[1][1].startsWith("'="))
        assertEquals("munesh@example.com", accountRows[2][1])
        assertEquals("DARK", accountRows[4][1])
        assertEquals(AccentScheme.EMERALD_CYAN.displayName, accountRows[5][1])
        assertEquals("2", accountRows[7][1])

        val (qrRows, qrSanitized) = GoogleSheetsRepository.buildQrRecordRows(records, includeHeader = true)
        assertEquals(3, qrRows.size)
        assertEquals(2, qrSanitized)
        assertTrue(qrRows[1][0].startsWith("'+"))
        assertTrue(qrRows[1][1].startsWith("'="))
        assertEquals("Yes", qrRows[1][5])
        assertEquals("नमस्ते • خوش آمدید 🚀 https://qrswift.app", qrRows[2][1])
        assertEquals("No", qrRows[2][5])
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GoogleSheetsViewModelAndUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `viewModel validates categories and target spreadsheet and saves last synced sheet`() {
        val app = ApplicationProvider.getApplicationContext<QrSwiftApplication>()
        val fakeGateway = FakeGoogleSheetsGateway()
        val vm = ImportExportViewModel(
            historyRepository = app.container.historyRepository,
            transferManager = app.container.qrDataTransferManager,
            userPreferencesRepository = app.container.userPreferencesRepository,
            googleSheetsGateway = fakeGateway
        )
        val mainLooper = Shadows.shadowOf(android.os.Looper.getMainLooper())
        mainLooper.idle()

        val user = AuthUser(uid = "uid_1", displayName = "Munesh", email = "munesh@example.com")

        // Reject when both toggles are off
        vm.setIncludeAccountSummary(false)
        vm.setIncludeQrRecords(false)
        assertNotNull(vm.validateSheetsSelectionBeforeAuth())

        // Re-enable Account Summary and test invalid spreadsheet target rejection
        vm.setIncludeAccountSummary(true)
        vm.onTargetSpreadsheetInputChanged("https://evil.example/not-a-sheet")
        assertNotNull(vm.validateSheetsSelectionBeforeAuth())

        // Clear target -> valid new sheet creation
        vm.clearTargetSpreadsheet()
        vm.onNewSpreadsheetTitleChanged("My QR Backup")
        assertNull(vm.validateSheetsSelectionBeforeAuth())

        var callbackMessage: String? = null
        vm.syncToGoogleSheets(
            accessToken = "ephemeral-test-token",
            user = user,
            themeCustomization = ThemeCustomization(),
            onSynced = { callbackMessage = it }
        )

        val deadline = System.currentTimeMillis() + 3_000L
        while (callbackMessage == null && System.currentTimeMillis() < deadline) {
            mainLooper.idle()
            Thread.sleep(25)
        }
        mainLooper.idle()

        assertEquals(1, fakeGateway.syncCalls)
        assertEquals("My QR Backup", fakeGateway.lastRequest?.newSpreadsheetTitle)
        assertNotNull(callbackMessage)
        assertNotNull(vm.uiState.value.lastSheetsSyncResult)
        assertEquals(
            "1AbCdEfGhIjKlMnOpQrStUvWxYz0123456789",
            vm.uiState.value.lastSheetsSyncResult?.spreadsheetId
        )
    }

    @Test
    fun `signed in user can open Google Sheets from Profile shortcut and Import Export tab`() {
        val app = ApplicationProvider.getApplicationContext<QrSwiftApplication>()
        val signedIn = AuthUser(
            uid = "uid_sheets_ui",
            displayName = "Munesh Sheets",
            email = "munesh@qrswift.app"
        )
        val fakeAuth = FakeAuthRepository(initialUser = signedIn)
        val fakeGateway = FakeGoogleSheetsGateway()
        val container = QrSwiftContainer(
            application = app,
            authRepositoryOverride = fakeAuth,
            googleSheetsGatewayOverride = fakeGateway
        )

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

        // 1. Open Profile -> tap "Send Data to Google Sheets" shortcut -> opens Google Sheets tab directly
        composeRule.onNodeWithTag("home_account_button")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("profile_shortcut_google_sheets")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("transfer_google_sheets_card").assertIsDisplayed()
        composeRule.onNodeWithTag("sheets_toggle_account_summary").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("sheets_toggle_qr_records").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("sheets_send_button").performScrollTo().assertIsDisplayed()

        // 2. Back to Home, open Import & Export, switch to tab 2 (Google Sheets)
        composeRule.onNodeWithTag("transfer_back_button")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_import_export_card")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("transfer_tab_2").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("transfer_google_sheets_card").assertIsDisplayed()
    }
}
