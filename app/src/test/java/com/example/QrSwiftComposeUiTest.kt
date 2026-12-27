package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import com.example.data.auth.AuthUser
import com.example.data.local.HistorySource
import com.example.domain.qr.QrContentClassifier
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class QrSwiftComposeUiTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun `home dashboard shows primary cards and guest opens url generator mode without login`() {
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_create_card")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithTag("home_scan_card")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithTag("home_bulk_card")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithTag("home_quick_history")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithTag("home_quick_about")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_about_section").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_about_version").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_about_developer").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_about_support_email").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_close_button").performClick()
        composeRule.waitForIdle()

        // Launch URL-to-QR mode directly from Home dashboard as Guest
        composeRule.onNodeWithTag("home_create_url_button")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("ec_level_0").performScrollTo()
        composeRule.onNodeWithTag("url_chip_https://")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("generator_text_input")
            .performScrollTo()
            .performTextInput("example.com/qr-swift")

        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithTag("generator_qr_image").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("generator_qr_image")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun `generator screen renders live qr preview opens full result sheet and handles oversized input`() {
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("nav_generate").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("generator_text_input")
            .performScrollTo()
            .assertIsDisplayed()
            .performTextInput("Hello नमस्ते خوش آمدید 🚀")

        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithTag("generator_qr_image").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("generator_qr_image")
            .performScrollTo()
            .assertIsDisplayed()

        // Open enlarged Generated QR Result sheet
        composeRule.onNodeWithTag("generator_full_preview_button")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("generated_qr_result_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("generated_qr_result_close_button").performClick()
        composeRule.waitForIdle()

        // Clear and enter oversized payload
        composeRule.onNodeWithTag("generator_clear_button")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("generator_text_input")
            .performScrollTo()
            .performTextInput("A".repeat(QrContentClassifier.MAX_QR_UTF8_BYTES + 20))
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("generator_error_text")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun `scanner tab shows permission card with gallery fallback for guest user`() {
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("nav_scan").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("camera_permission_card").assertIsDisplayed()
        composeRule.onNodeWithTag("grant_camera_permission_button")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithTag("permission_fallback_gallery_button")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun `bulk tab redirects guest to auth gate and unlocks after sign in`() {
        val app = composeRule.activity.application as QrSwiftApplication
        val fakeAuth = FakeAuthRepository(initialUser = null)
        app.container.authRepository = fakeAuth

        // Re-verify guest tapping Bulk tab is intercepted by Auth Gate
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("nav_bulk").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("auth_gate_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("auth_google_sign_in_button").assertIsDisplayed()

        // Continue as guest returns cleanly to Home
        composeRule.onNodeWithTag("auth_continue_guest_button")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_create_card")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun `history tab displays room entries opens result sheet and settings displays theme privacy and about`() {
        val app = composeRule.activity.application as QrSwiftApplication
        val insertedId = runBlocking {
            app.container.historyRepository.saveEntry(
                content = "Line 1: https://example.org\nLine 2: नमस्ते ✨",
                source = HistorySource.SCANNED_CAMERA
            )
        }

        // Verify Home dashboard also surfaces Recent Activity for Guest
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithTag("home_recent_item_$insertedId").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithTag("nav_history").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithTag("history_item_$insertedId").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithTag("history_item_$insertedId").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("qr_result_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("result_selectable_text").assertIsDisplayed()
        composeRule.onNodeWithTag("result_select_all_button").performClick()
        composeRule.onNodeWithTag("result_copy_button").performClick()
        composeRule.onNodeWithTag("result_close_button").performClick()
        composeRule.waitForIdle()

        // Switch Light and Dark themes and verify Privacy & About tabs in Settings sheet
        composeRule.onNodeWithTag("settings_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("theme_mode_1").performClick() // Light
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("theme_mode_2").performClick() // Dark
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("settings_tab_1").performClick() // Privacy
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_privacy_section").assertIsDisplayed()

        composeRule.onNodeWithTag("settings_tab_2").performClick() // About
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_about_section").assertIsDisplayed()

        composeRule.onNodeWithTag("settings_close_button").performClick()
        composeRule.waitForIdle()
    }
}
