package com.example.data.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

interface SystemNotificationDispatcher {
    fun hasSystemPermission(): Boolean
    fun areOsNotificationsEnabled(): Boolean
    fun ensureChannelsCreated()
    fun dispatch(notification: AppNotification, preferences: NotificationPreferences): Boolean
    fun cancelNotification(id: Long)
    fun cancelAll()
}

class AndroidNotificationManager(
    private val context: Context
) : SystemNotificationDispatcher {

    private val appContext = context.applicationContext
    private val notificationManagerCompat: NotificationManagerCompat by lazy {
        NotificationManagerCompat.from(appContext)
    }

    override fun hasSystemPermission(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    override fun areOsNotificationsEnabled(): Boolean {
        return runCatching { notificationManagerCompat.areNotificationsEnabled() }
            .getOrDefault(true)
    }

    override fun ensureChannelsCreated() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val systemManager = appContext.getSystemService(NotificationManager::class.java) ?: return
        val channels = NotificationCategory.entries.map { category ->
            val importance = when (category) {
                NotificationCategory.SECURITY -> NotificationManager.IMPORTANCE_HIGH
                NotificationCategory.SCAN_CREATE,
                NotificationCategory.BACKUP_IMPORT_SYNC,
                NotificationCategory.ACCOUNT -> NotificationManager.IMPORTANCE_DEFAULT
                NotificationCategory.TIPS_UPDATES -> NotificationManager.IMPORTANCE_LOW
            }
            NotificationChannel(category.channelId, category.channelName, importance).apply {
                description = category.description
                enableVibration(category != NotificationCategory.TIPS_UPDATES)
            }
        }
        systemManager.createNotificationChannels(channels)
    }

    override fun dispatch(
        notification: AppNotification,
        preferences: NotificationPreferences
    ): Boolean {
        if (!preferences.masterEnabled) return false
        if (!preferences.statusBarEnabled) return false
        if (!preferences.isCategoryEnabled(notification.category)) return false
        if (!hasSystemPermission() || !areOsNotificationsEnabled()) return false

        ensureChannelsCreated()

        val channelId = notification.category.channelId
        val launchIntent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_NOTIFICATION_TARGET, notification.navigationTarget.name)
            putExtra(EXTRA_NOTIFICATION_ID, notification.id)
        }
        val requestCode = (notification.id and 0x7FFFFFFFL).toInt()
        val pendingIntent = PendingIntent.getActivity(
            appContext,
            requestCode,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val visibility = when (preferences.lockScreenPrivacy) {
            NotificationLockScreenPrivacy.SHOW_FULL -> NotificationCompat.VISIBILITY_PUBLIC
            NotificationLockScreenPrivacy.HIDE_SENSITIVE -> NotificationCompat.VISIBILITY_PRIVATE
            NotificationLockScreenPrivacy.HIDE_COMPLETELY -> NotificationCompat.VISIBILITY_SECRET
        }

        val defaults = buildDefaultsMask(
            soundEnabled = preferences.soundEnabled,
            vibrationEnabled = preferences.vibrationEnabled
        )

        val builder = NotificationCompat.Builder(appContext, channelId)
            .setSmallIcon(R.drawable.ic_notification_qr)
            .setContentTitle(notification.title)
            .setContentText(notification.message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(notification.message))
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .setVisibility(visibility)
            .setWhen(notification.timestampMs)
            .setShowWhen(true)
            .setCategory(
                when (notification.category) {
                    NotificationCategory.SECURITY -> NotificationCompat.CATEGORY_ALARM
                    NotificationCategory.TIPS_UPDATES -> NotificationCompat.CATEGORY_RECOMMENDATION
                    else -> NotificationCompat.CATEGORY_STATUS
                }
            )
            .setPriority(
                when (notification.category) {
                    NotificationCategory.SECURITY -> NotificationCompat.PRIORITY_HIGH
                    NotificationCategory.TIPS_UPDATES -> NotificationCompat.PRIORITY_LOW
                    else -> NotificationCompat.PRIORITY_DEFAULT
                }
            )

        if (preferences.lockScreenPrivacy == NotificationLockScreenPrivacy.HIDE_SENSITIVE) {
            val publicVersion = NotificationCompat.Builder(appContext, channelId)
                .setSmallIcon(R.drawable.ic_notification_qr)
                .setContentTitle(appContext.getString(R.string.app_name))
                .setContentText(appContext.getString(R.string.notifications_lockscreen_redacted))
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .build()
            builder.setPublicVersion(publicVersion)
        }

        if (!preferences.soundEnabled && !preferences.vibrationEnabled) {
            builder.setSilent(true)
        } else {
            builder.setDefaults(defaults)
            if (!preferences.soundEnabled) {
                builder.setSound(null)
            }
            if (!preferences.vibrationEnabled) {
                builder.setVibrate(longArrayOf(0L))
            }
        }

        return try {
            notificationManagerCompat.notify(notificationIdFor(notification.id), builder.build())
            true
        } catch (_: SecurityException) {
            false
        }
    }

    override fun cancelNotification(id: Long) {
        runCatching { notificationManagerCompat.cancel(notificationIdFor(id)) }
    }

    override fun cancelAll() {
        runCatching { notificationManagerCompat.cancelAll() }
    }

    private fun notificationIdFor(id: Long): Int {
        val raw = (id % Int.MAX_VALUE).toInt()
        return if (raw <= 0) 1001 else raw + 1000
    }

    private fun buildDefaultsMask(soundEnabled: Boolean, vibrationEnabled: Boolean): Int {
        var mask = NotificationCompat.DEFAULT_LIGHTS
        if (soundEnabled) mask = mask or NotificationCompat.DEFAULT_SOUND
        if (vibrationEnabled) mask = mask or NotificationCompat.DEFAULT_VIBRATE
        return mask
    }

    companion object {
        const val EXTRA_NOTIFICATION_TARGET = "extra_qr_swift_notification_target"
        const val EXTRA_NOTIFICATION_ID = "extra_qr_swift_notification_id"
    }
}
