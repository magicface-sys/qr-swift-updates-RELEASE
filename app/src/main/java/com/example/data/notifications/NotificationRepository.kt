package com.example.data.notifications

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.local.UserPreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Single place every part of the app uses to raise a notification.
 *
 * [notify] respects the user's Notification Settings, stores the item for the bell inbox and,
 * when allowed, also shows a regular Android status-bar notification.
 */
class NotificationRepository(
    private val context: Context,
    private val dao: NotificationDao,
    private val preferences: UserPreferencesRepository,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
) {

    companion object {
        private const val MAX_STORED = 100
        private const val MAX_TITLE = 80
        private const val MAX_MESSAGE = 240
    }

    val notifications: Flow<List<AppNotificationEntity>> = dao.observeAll(MAX_STORED)
    val unreadCount: Flow<Int> = dao.observeUnreadCount()
    val settings: Flow<NotificationSettings> = preferences.notificationSettings

    /** Fire-and-forget; safe to call from any thread, never throws. */
    fun notify(category: NotificationCategory, title: String, message: String, actionUrl: String? = null) {
        scope.launch { runCatching { post(category, title, message, actionUrl) } }
    }

    suspend fun isCategoryEnabledNow(category: NotificationCategory): Boolean =
        preferences.notificationSettings.first().isCategoryEnabled(category)

    suspend fun post(
        category: NotificationCategory,
        title: String,
        message: String,
        actionUrl: String? = null
    ): Boolean {
        val current = preferences.notificationSettings.first()
        if (!current.isCategoryEnabled(category)) return false

        val cleanTitle = title.trim().take(MAX_TITLE)
        val cleanMessage = message.trim().take(MAX_MESSAGE)
        if (cleanTitle.isEmpty()) return false

        val id = dao.insert(
            AppNotificationEntity(
                category = category.name,
                title = cleanTitle,
                message = cleanMessage,
                actionUrl = actionUrl?.takeIf { it.startsWith("https://") }
            )
        )
        dao.trimTo(MAX_STORED)

        if (current.showSystemNotifications) {
            showSystemNotification(id, category, cleanTitle, cleanMessage, actionUrl)
        }
        return true
    }

    /** Posts a one-time welcome message so the bell is never an empty mystery on first launch. */
    suspend fun seedWelcomeIfNeeded() {
        if (preferences.hasSeededWelcomeNotification()) return
        preferences.markWelcomeNotificationSeeded()
        post(
            NotificationCategory.TIPS_UPDATES,
            "Welcome to QR Swift",
            "This is your notification center. Scan alerts, exports and account updates will appear here. " +
                "Tap the settings icon to choose what you want to hear about."
        )
    }

    suspend fun markRead(id: Long) = dao.markRead(id)
    suspend fun markAllRead() = dao.markAllRead()
    suspend fun delete(id: Long) = dao.deleteById(id)
    suspend fun clearAll() = dao.clearAll()

    fun canShowSystemNotifications(): Boolean = hasPostPermission(context)

    @SuppressLint("MissingPermission") // guarded by hasPostPermission() below
    private fun showSystemNotification(
        id: Long,
        category: NotificationCategory,
        title: String,
        message: String,
        actionUrl: String?
    ) {
        if (!hasPostPermission(context)) return
        ensureChannels(context)

        val tapIntent = if (actionUrl != null && actionUrl.startsWith("https://")) {
            Intent(Intent.ACTION_VIEW, Uri.parse(actionUrl)).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
        } else {
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
        }
        val openApp = PendingIntent.getActivity(
            context,
            id.toInt(),
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, category.channelId)
            .setSmallIcon(R.drawable.ic_stat_notification)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setContentIntent(openApp)
            .setAutoCancel(true)
            .setPriority(
                if (category == NotificationCategory.SECURITY || category == NotificationCategory.APP_UPDATES) {
                    NotificationCompat.PRIORITY_HIGH
                }
                else {
                    NotificationCompat.PRIORITY_DEFAULT
                }
            )
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(id.toInt(), notification)
        }
    }
}

/** True when the app may show status-bar notifications (always true below Android 13). */
fun hasPostPermission(context: Context): Boolean {
    val runtimeOk = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED
    return runtimeOk && NotificationManagerCompat.from(context).areNotificationsEnabled()
}

fun ensureChannels(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
    val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
    NotificationCategory.entries.forEach { category ->
        val importance = if (category == NotificationCategory.SECURITY) {
            NotificationManager.IMPORTANCE_HIGH
        } else {
            NotificationManager.IMPORTANCE_DEFAULT
        }
        val channel = NotificationChannel(category.channelId, category.label, importance).apply {
            description = category.description
        }
        manager.createNotificationChannel(channel)
    }
}
