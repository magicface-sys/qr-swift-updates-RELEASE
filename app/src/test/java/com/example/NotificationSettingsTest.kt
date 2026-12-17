package com.example

import com.example.data.notifications.NotificationCategory
import com.example.data.notifications.NotificationSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationSettingsTest {

    @Test
    fun defaults_enableEveryCategory_butNotStatusBar() {
        val settings = NotificationSettings()
        assertTrue(settings.enabled)
        assertFalse(settings.showSystemNotifications)
        NotificationCategory.entries.forEach { assertTrue(settings.isCategoryEnabled(it)) }
    }

    @Test
    fun masterSwitchOff_disablesAllCategories() {
        val settings = NotificationSettings(enabled = false)
        NotificationCategory.entries.forEach { assertFalse(settings.isCategoryEnabled(it)) }
    }

    @Test
    fun disabledCategory_isSkipped_whileOthersStayOn() {
        val settings = NotificationSettings(
            enabledCategories = NotificationCategory.entries.toSet() - NotificationCategory.TIPS_UPDATES
        )
        assertFalse(settings.isCategoryEnabled(NotificationCategory.TIPS_UPDATES))
        assertTrue(settings.isCategoryEnabled(NotificationCategory.SECURITY))
    }

    @Test
    fun categoryLookup_fallsBackForUnknownNames() {
        assertEquals(NotificationCategory.SECURITY, NotificationCategory.fromNameOrDefault("SECURITY"))
        assertEquals(NotificationCategory.TIPS_UPDATES, NotificationCategory.fromNameOrDefault("nope"))
    }

    @Test
    fun channelIds_areUnique() {
        val ids = NotificationCategory.entries.map { it.channelId }
        assertEquals(ids.size, ids.toSet().size)
    }
}
