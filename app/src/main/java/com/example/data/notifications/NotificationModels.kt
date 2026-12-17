package com.example.data.notifications

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** Groups of in-app notifications. Each group can be switched on/off in Notification Settings. */
enum class NotificationCategory(
    val label: String,
    val description: String,
    val channelId: String
) {
    SECURITY(
        label = "Security alerts",
        description = "Risky links found while scanning and blocked or sanitized imports.",
        channelId = "qr_swift_security"
    ),
    ACTIVITY(
        label = "Scan & create activity",
        description = "Bulk QR batches that finished generating or exporting.",
        channelId = "qr_swift_activity"
    ),
    DATA_SYNC(
        label = "Backup, import & sync",
        description = "Import, export and Google Sheets sync results.",
        channelId = "qr_swift_data"
    ),
    ACCOUNT(
        label = "Account",
        description = "Sign-in, sign-out and profile updates.",
        channelId = "qr_swift_account"
    ),
    APP_UPDATES(
        label = "New app versions",
        description = "Tells you when a new official QR Swift release is published. " +
            "Checks GitHub about once a day and sends no personal data.",
        channelId = "qr_swift_updates"
    ),
    TIPS_UPDATES(
        label = "Tips & news",
        description = "Welcome tips and short guides to QR Swift features.",
        channelId = "qr_swift_tips"
    );

    companion object {
        fun fromNameOrDefault(name: String?): NotificationCategory =
            entries.firstOrNull { it.name == name } ?: TIPS_UPDATES
    }
}

@Entity(
    tableName = "app_notifications",
    indices = [Index(value = ["createdAt"])]
)
data class AppNotificationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val category: String,
    val title: String,
    val message: String,
    val createdAt: Long = System.currentTimeMillis(),
    val isRead: Boolean = false,
    /** Optional https link opened when the notification is tapped (for example a release page). */
    val actionUrl: String? = null
)

/** User choices for the notification system. Everything defaults to on, except nothing is forced. */
data class NotificationSettings(
    /** Master switch: when off, nothing is recorded in the bell inbox or shown in the status bar. */
    val enabled: Boolean = true,
    /** Also show a normal Android status-bar notification (needs the system permission on Android 13+). */
    val showSystemNotifications: Boolean = false,
    val enabledCategories: Set<NotificationCategory> = NotificationCategory.entries.toSet()
) {
    fun isCategoryEnabled(category: NotificationCategory): Boolean =
        enabled && category in enabledCategories
}
