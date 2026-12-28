package com.example.data.updates

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.BuildConfig
import com.example.QrSwiftApplication
import com.example.data.notifications.NotificationCategory
import com.example.data.notifications.NotificationTarget
import com.example.data.notifications.NotificationType
import java.util.concurrent.TimeUnit

/** Runs about once a day: if GitHub has a newer official release, adds an "update available" notification. */
class UpdateCheckWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as? QrSwiftApplication)?.container ?: return Result.success()
        val prefs = container.userPreferencesRepository
        val notifications = container.notificationRepository

        val outcome = UpdateChecker().fetchLatestRelease()
        val release = outcome.getOrElse {
            // Network trouble: try again soon a few times, then wait for the next daily run.
            return if (runAttemptCount < 3) Result.retry() else Result.success()
        } ?: return Result.success()

        if (!VersionComparator.isNewer(release.version, BuildConfig.VERSION_NAME)) return Result.success()
        if (prefs.getLastNotifiedReleaseVersion() == release.version) return Result.success()

        val highlight = release.notes.lineSequence()
            .map { it.trim().trimStart('#', '-', '*', ' ') }
            .firstOrNull { it.isNotEmpty() }
            ?: "A new official update is out. Tap to see what's new."

        val saved = notifications.recordNotification(
            title = "BigBee Picker ${release.version} is available",
            message = highlight,
            type = NotificationType.TIPS_APP_UPDATE,
            navigationTarget = NotificationTarget.NOTIFICATION_SETTINGS,
            dedupeKey = "release_update_${release.version}",
            dedupeWindowMs = 30L * 24L * 60L * 60L * 1000L
        )
        val currentPrefs = notifications.currentPreferences()
        if (saved != null) {
            container.androidNotificationManager.dispatch(saved, currentPrefs)
            prefs.setLastNotifiedReleaseVersion(release.version)
        } else if (!currentPrefs.isCategoryEnabled(NotificationCategory.TIPS_UPDATES)) {
            // Remember the version even when the user muted this category, so enabling it later
            // does not suddenly announce an old release.
            prefs.setLastNotifiedReleaseVersion(release.version)
        }
        return Result.success()
    }
}

object UpdateScheduler {
    private const val UNIQUE_NAME = "qr_swift_update_check"

    /**
     * Schedules (or cancels) the daily release check. Safe to call repeatedly.
     * Never throws: a missing or uninitialised WorkManager (for example in unit tests) must not crash the app.
     */
    fun sync(context: Context, enabled: Boolean) {
        runCatching {
            val workManager = WorkManager.getInstance(context)
            if (!enabled) {
                workManager.cancelUniqueWork(UNIQUE_NAME)
                return@runCatching
            }
            val request = PeriodicWorkRequestBuilder<UpdateCheckWorker>(24, TimeUnit.HOURS)
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .setRequiresBatteryNotLow(true)
                        .build()
                )
                .build()
            workManager.enqueueUniquePeriodicWork(UNIQUE_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
