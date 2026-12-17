package com.example.data.notifications

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "notifications",
    indices = [
        Index(value = ["timestampMs"]),
        Index(value = ["dedupeKey"])
    ]
)
data class NotificationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val dedupeKey: String = "",
    val title: String,
    val message: String,
    val category: String,
    val type: String,
    val timestampMs: Long,
    val isRead: Boolean = false,
    val navigationTarget: String = NotificationTarget.NONE.name,
    val isSensitive: Boolean = false
) {
    fun toDomain(): AppNotification = AppNotification(
        id = id,
        title = title,
        message = message,
        category = NotificationCategory.fromNameOrDefault(category),
        type = NotificationType.fromNameOrDefault(type),
        timestampMs = timestampMs,
        isRead = isRead,
        navigationTarget = NotificationTarget.fromNameOrNull(navigationTarget) ?: NotificationTarget.NONE,
        isSensitive = isSensitive
    )
}
