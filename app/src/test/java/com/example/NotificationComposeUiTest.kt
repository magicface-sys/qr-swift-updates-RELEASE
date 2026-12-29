package com.example

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.UserPreferencesRepository
import com.example.data.notifications.AppNotification
import com.example.data.notifications.NotificationCategory
import com.example.data.notifications.NotificationLockScreenPrivacy
import com.example.data.notifications.NotificationPreferences
import com.example.data.notifications.NotificationRepository
import com.example.data.notifications.NotificationTarget
import com.example.data.notifications.NotificationType
import com.example.data.notifications.SystemNotificationDispatcher
import com.example.ui.notifications.NotificationCenterSheet
import com.example.ui.notifications.NotificationSettingsScreen
import com.example.ui.notifications.NotificationViewModel
import com.example.ui.theme.QrSwiftTheme
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private class NoOpSystemNotificationDispatcher : SystemNotificationDispatcher {
    override fun hasSystemPermission(): Boolean = false
    override fun areOsNotificationsEnabled(): Boolean = false
    override fun ensureChannelsCreated() = Unit
    override fun dispatch(notification: AppNotification, preferences: NotificationPreferences): Boolean = false
    override fun cancelNotification(id: Long) = Unit
    override fun cancelAll() = Unit
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NotificationComposeUiTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun `home bell badge shows unread count caps at 9 plus and opens notification center and settings`() {
        val app = ApplicationProvider.getApplicationContext<QrSwiftApplication>()
        val repo = app.container.notificationRepository

        runBlocking {
            repo.resetPreferences()
            repo.clearAllNotifications()
            for (i in 1..11) {
                repo.recordNotification(
                    title = "Alert $i",
                    message = "Sample activity notification $i",
                    type = if (i == 1) NotificationType.SECURITY_ALERT else NotificationType.QR_CREATE,
                    navigationTarget = NotificationTarget.HISTORY,
                    dedupeKey = "ui_test_$i",
                    timestampMs = 1_700_000_000_000L + i
                )
            }
        }

        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithTag("home_notifications_badge").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("9+").assertIsDisplayed()

        // Open Notification Center from Home Bell
        composeRule.onNodeWithTag("home_notifications_button").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithTag("notification_center_sheet").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("notification_center_sheet").assertIsDisplayed()

        // Filter by Security category -> shows only Security alert
        composeRule.onNodeWithTag("notification_filter_SECURITY").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Alert 1").assertIsDisplayed()

        // Switch back to All and Mark all read
        composeRule.onNodeWithTag("notification_filter_all").performClick()
        composeRule.onNodeWithTag("notification_mark_all_read_button").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            runBlocking { repo.observeUnreadCount().first() == 0 }
        }

        // Clear all with confirmation dialog -> shows empty state
        composeRule.onNodeWithTag("notification_clear_all_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("notification_clear_confirm_button").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithTag("notification_empty_state").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("notification_empty_state").assertIsDisplayed()

        // Navigate to Notification Settings via gear icon inside Notification Center
        composeRule.onNodeWithTag("notification_center_settings_button").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithTag("notification_master_switch").fetchSemanticsNodes().isNotEmpty()
        }

        // Toggle Master Switch off -> category switches become disabled
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("notification_master_switch")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        composeRule.waitForIdle()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            runBlocking { !repo.currentPreferences().masterEnabled }
        }
        composeRule.waitForIdle()
        // The saved preference changes before the screen redraws, so wait for the switch to actually turn off.
        composeRule.waitUntil(timeoutMillis = 10_000L) {
            composeRule.onAllNodes(
                androidx.compose.ui.test.hasTestTag("notification_category_SECURITY_switch") and
                    androidx.compose.ui.test.isNotEnabled()
            ).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("notification_category_SECURITY_switch").assertIsNotEnabled()
        assertFalse(runBlocking { repo.currentPreferences().masterEnabled })

        // Reset preferences via confirmation dialog
        composeRule.onNodeWithTag("notification_settings_reset_prefs_button")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("notification_settings_reset_confirm_button").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            runBlocking { repo.currentPreferences().masterEnabled }
        }
        assertTrue(runBlocking { repo.currentPreferences().masterEnabled })

        // Back out cleanly
        composeRule.onNodeWithTag("notification_settings_back_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_notifications_button").assertIsDisplayed()
    }

    @Test
    fun `light mode notification center dismisses single item and settings update delivery and privacy`() {
        val app = ApplicationProvider.getApplicationContext<QrSwiftApplication>()
        val repo = app.container.notificationRepository

        var firstId = -1L
        runBlocking {
            app.container.userPreferencesRepository.saveThemeCustomization(
                com.example.ui.theme.ThemeCustomization(themeMode = ThemeMode.LIGHT)
            )
            repo.resetPreferences()
            repo.clearAllNotifications()
            val first = repo.recordNotification(
                title = "ZIP Ready",
                message = "Saved 20 QR codes",
                type = NotificationType.IMPORT_EXPORT,
                navigationTarget = NotificationTarget.IMPORT_EXPORT,
                dedupeKey = "light_zip_1",
                timestampMs = 1_700_000_000_100L
            )
            firstId = first!!.id
            repo.recordNotification(
                title = "Backup Saved",
                message = "Website checkpoint stored",
                type = NotificationType.BACKUP_RESTORE,
                navigationTarget = NotificationTarget.WEBSITE_STUDIO,
                dedupeKey = "light_backup_2",
                timestampMs = 1_700_000_000_200L
            )
        }

        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithTag("home_notifications_badge").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("2").assertIsDisplayed()

        // Open Notification Center and dismiss one notification individually
        composeRule.onNodeWithTag("home_notifications_button").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithTag("notification_dismiss_$firstId").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("notification_dismiss_$firstId").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            runBlocking { repo.observeNotifications().first().size == 1 }
        }
        composeRule.onNodeWithText("Backup Saved").assertIsDisplayed()

        // Open Notification Settings and update vibration + lock-screen privacy
        composeRule.onNodeWithTag("notification_center_settings_button").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithTag("notification_vibration_switch").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("notification_vibration_switch")
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithTag("notification_privacy_HIDE_COMPLETELY")
            .performScrollTo()
            .performClick()

        composeRule.waitUntil(timeoutMillis = 5_000L) {
            runBlocking {
                val prefs = repo.currentPreferences()
                !prefs.vibrationEnabled &&
                    prefs.lockScreenPrivacy == NotificationLockScreenPrivacy.HIDE_COMPLETELY
            }
        }
    }
}
