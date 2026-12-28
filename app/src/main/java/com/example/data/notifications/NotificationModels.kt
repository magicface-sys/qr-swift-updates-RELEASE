package com.example.data.notifications

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

/**
 * Five user-controllable notification categories exposed in Notification Settings
 * and filterable in the Notification Center.
 */
enum class NotificationCategory(
    val title: String,
    val description: String,
    val channelId: String,
    val channelName: String
) {
    SECURITY(
        title = "Security",
        description = "Risky link warnings & account safety alerts",
        channelId = "qr_swift_security",
        channelName = "Security Alerts"
    ),
    SCAN_CREATE(
        title = "Scan & Create Activity",
        description = "QR scans, creations, bulk batches & product searches",
        channelId = "qr_swift_activity",
        channelName = "Scan & Create Activity"
    ),
    BACKUP_IMPORT_SYNC(
        title = "Backup, Import & Sync",
        description = "ZIP/PDF/PNG exports, CSV/Excel imports, backups & Sheets sync",
        channelId = "qr_swift_sync",
        channelName = "Backup, Import & Sync"
    ),
    ACCOUNT(
        title = "Account Activity",
        description = "Interactive Google sign-in, sign-out & account deletion notices",
        channelId = "qr_swift_account",
        channelName = "Account Activity"
    ),
    TIPS_UPDATES(
        title = "Tips & Updates",
        description = "New version highlights & productivity tips",
        channelId = "qr_swift_tips",
        channelName = "Tips & Updates"
    );

    val label: String
        get() = title

    companion object {
        fun fromNameOrDefault(raw: String?): NotificationCategory =
            entries.firstOrNull { it.name == raw } ?: TIPS_UPDATES
    }
}

/**
 * All 10 notification event types supported across BigBee Picker.
 */
enum class NotificationType(
    val label: String,
    val category: NotificationCategory
) {
    SECURITY_ALERT("Security Alert", NotificationCategory.SECURITY),
    QR_SCAN("QR Scan", NotificationCategory.SCAN_CREATE),
    QR_CREATE("QR Created", NotificationCategory.SCAN_CREATE),
    BULK_QR("Bulk QR", NotificationCategory.SCAN_CREATE),
    BACKUP_RESTORE("Backup & Restore", NotificationCategory.BACKUP_IMPORT_SYNC),
    IMPORT_EXPORT("Import & Export", NotificationCategory.BACKUP_IMPORT_SYNC),
    GOOGLE_SHEETS_SYNC("Google Sheets Sync", NotificationCategory.BACKUP_IMPORT_SYNC),
    ACCOUNT_ACTIVITY("Account Activity", NotificationCategory.ACCOUNT),
    PRODUCT_FINDER("Product Finder", NotificationCategory.SCAN_CREATE),
    TIPS_APP_UPDATE("Tips & Updates", NotificationCategory.TIPS_UPDATES);

    companion object {
        fun fromNameOrDefault(raw: String?): NotificationType =
            entries.firstOrNull { it.name == raw } ?: QR_SCAN
    }
}

/**
 * Deep-link destinations when the user taps a notification in the Notification Center
 * or in the Android system status bar.
 */
enum class NotificationTarget {
    NONE,
    HOME,
    SCANNER,
    GENERATOR,
    BULK_QR,
    HISTORY,
    IMPORT_EXPORT,
    GOOGLE_SHEETS,
    PRODUCT_FINDER,
    PROFILE,
    WEBSITE_STUDIO,
    NOTIFICATION_CENTER,
    NOTIFICATION_SETTINGS;

    companion object {
        fun fromNameOrNull(raw: String?): NotificationTarget? =
            entries.firstOrNull { it.name == raw }
    }
}

/**
 * Lock screen content visibility preference for system status-bar notifications.
 */
enum class NotificationLockScreenPrivacy(
    val title: String,
    val subtitle: String
) {
    SHOW_FULL(
        title = "Show full content",
        subtitle = "Display notification title and summary on lock screen"
    ),
    HIDE_SENSITIVE(
        title = "Hide sensitive content",
        subtitle = "Show generic app alert on lock screen when locked"
    ),
    HIDE_COMPLETELY(
        title = "Hide completely",
        subtitle = "Do not display BigBee Picker notifications on lock screen"
    );

    companion object {
        fun fromNameOrDefault(raw: String?): NotificationLockScreenPrivacy =
            entries.firstOrNull { it.name == raw } ?: HIDE_SENSITIVE
    }
}

/**
 * Persisted user notification preferences stored in DataStore.
 */
data class NotificationPreferences(
    val masterEnabled: Boolean = true,
    val securityEnabled: Boolean = true,
    val scanCreateEnabled: Boolean = true,
    val backupImportSyncEnabled: Boolean = true,
    val accountActivityEnabled: Boolean = true,
    val tipsUpdatesEnabled: Boolean = true,
    val statusBarEnabled: Boolean = true,
    val soundEnabled: Boolean = true,
    val vibrationEnabled: Boolean = true,
    val lockScreenPrivacy: NotificationLockScreenPrivacy = NotificationLockScreenPrivacy.HIDE_SENSITIVE
) {
    fun isCategoryEnabled(category: NotificationCategory): Boolean {
        if (!masterEnabled) return false
        return when (category) {
            NotificationCategory.SECURITY -> securityEnabled
            NotificationCategory.SCAN_CREATE -> scanCreateEnabled
            NotificationCategory.BACKUP_IMPORT_SYNC -> backupImportSyncEnabled
            NotificationCategory.ACCOUNT -> accountActivityEnabled
            NotificationCategory.TIPS_UPDATES -> tipsUpdatesEnabled
        }
    }
}

/**
 * Domain model rendered by the Notification Center UI and dispatched to AndroidNotificationManager.
 */
data class AppNotification(
    val id: Long,
    val title: String,
    val message: String,
    val category: NotificationCategory,
    val type: NotificationType,
    val timestampMs: Long,
    val isRead: Boolean,
    val navigationTarget: NotificationTarget,
    val isSensitive: Boolean = false
)

/**
 * Lightweight notification settings summary model used by NotificationSettingsSheet and unit tests.
 */
data class NotificationSettings(
    val enabled: Boolean = true,
    val showSystemNotifications: Boolean = false,
    val enabledCategories: Set<NotificationCategory> = NotificationCategory.entries.toSet()
) {
    fun isCategoryEnabled(category: NotificationCategory): Boolean =
        enabled && category in enabledCategories
}

fun hasPostPermission(context: Context): Boolean {
    val osEnabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        osEnabled && ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    } else {
        osEnabled
    }
}
