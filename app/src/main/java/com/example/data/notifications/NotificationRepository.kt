package com.example.data.notifications

import com.example.data.local.UserPreferencesRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

interface NotificationStore {
    fun observeNotifications(): Flow<List<AppNotification>>
    fun observeUnreadCount(): Flow<Int>
    fun observePreferences(): Flow<NotificationPreferences>
    suspend fun recordNotification(
        title: String,
        message: String,
        type: NotificationType,
        navigationTarget: NotificationTarget = NotificationTarget.NONE,
        dedupeKey: String = "",
        dedupeWindowMs: Long = DEFAULT_DEDUPE_WINDOW_MS,
        isSensitive: Boolean = false,
        timestampMs: Long = System.currentTimeMillis()
    ): AppNotification?

    suspend fun markAsRead(id: Long)
    suspend fun markAllAsRead()
    suspend fun dismissNotification(id: Long)
    suspend fun clearAllNotifications()
    suspend fun setMasterEnabled(enabled: Boolean)
    suspend fun setCategoryEnabled(category: NotificationCategory, enabled: Boolean)
    suspend fun setStatusBarEnabled(enabled: Boolean)
    suspend fun setSoundEnabled(enabled: Boolean)
    suspend fun setVibrationEnabled(enabled: Boolean)
    suspend fun setLockScreenPrivacy(privacy: NotificationLockScreenPrivacy)
    suspend fun resetPreferences()
    suspend fun currentPreferences(): NotificationPreferences

    companion object {
        const val DEFAULT_DEDUPE_WINDOW_MS = 60_000L
    }
}

class NotificationRepository(
    private val notificationDao: NotificationDao,
    private val preferencesRepository: UserPreferencesRepository,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : NotificationStore {

    override fun observeNotifications(): Flow<List<AppNotification>> =
        notificationDao.observeAll().map { entities ->
            entities.map { it.toDomain() }
        }

    override fun observeUnreadCount(): Flow<Int> =
        notificationDao.observeUnreadCount()

    override fun observePreferences(): Flow<NotificationPreferences> =
        preferencesRepository.notificationPreferences

    override suspend fun currentPreferences(): NotificationPreferences = withContext(ioDispatcher) {
        runCatching { preferencesRepository.notificationPreferences.first() }
            .getOrDefault(NotificationPreferences())
    }

    override suspend fun recordNotification(
        title: String,
        message: String,
        type: NotificationType,
        navigationTarget: NotificationTarget,
        dedupeKey: String,
        dedupeWindowMs: Long,
        isSensitive: Boolean,
        timestampMs: Long
    ): AppNotification? = withContext(ioDispatcher) {
        val prefs = currentPreferences()
        if (!prefs.isCategoryEnabled(type.category)) {
            return@withContext null
        }

        val cleanTitle = title.trim().take(120)
        val cleanMessage = message.trim().take(320)
        if (cleanTitle.isBlank() || cleanMessage.isBlank()) {
            return@withContext null
        }

        val entity = NotificationEntity(
            dedupeKey = dedupeKey.trim().take(120),
            title = cleanTitle,
            message = cleanMessage,
            category = type.category.name,
            type = type.name,
            timestampMs = timestampMs,
            isRead = false,
            navigationTarget = navigationTarget.name,
            isSensitive = isSensitive
        )
        val insertedId = notificationDao.insertWithDedupeAndLimit(
            entity = entity,
            dedupeWindowMs = dedupeWindowMs,
            maxCount = NotificationDao.MAX_STORED_NOTIFICATIONS
        ) ?: return@withContext null

        entity.copy(id = insertedId).toDomain()
    }

    override suspend fun markAsRead(id: Long) = withContext(ioDispatcher) {
        notificationDao.markAsRead(id)
    }

    override suspend fun markAllAsRead() = withContext(ioDispatcher) {
        notificationDao.markAllAsRead()
    }

    override suspend fun dismissNotification(id: Long) = withContext(ioDispatcher) {
        notificationDao.deleteById(id)
    }

    override suspend fun clearAllNotifications() = withContext(ioDispatcher) {
        notificationDao.clearAll()
    }

    override suspend fun setMasterEnabled(enabled: Boolean) = withContext(ioDispatcher) {
        preferencesRepository.setNotificationsMasterEnabled(enabled)
    }

    override suspend fun setCategoryEnabled(category: NotificationCategory, enabled: Boolean) =
        withContext(ioDispatcher) {
            preferencesRepository.setNotificationCategoryEnabled(category, enabled)
        }

    override suspend fun setStatusBarEnabled(enabled: Boolean) = withContext(ioDispatcher) {
        preferencesRepository.setNotificationsStatusBarEnabled(enabled)
    }

    override suspend fun setSoundEnabled(enabled: Boolean) = withContext(ioDispatcher) {
        preferencesRepository.setNotificationsSoundEnabled(enabled)
    }

    override suspend fun setVibrationEnabled(enabled: Boolean) = withContext(ioDispatcher) {
        preferencesRepository.setNotificationsVibrationEnabled(enabled)
    }

    override suspend fun setLockScreenPrivacy(privacy: NotificationLockScreenPrivacy) =
        withContext(ioDispatcher) {
            preferencesRepository.setNotificationLockScreenPrivacy(privacy)
        }

    override suspend fun resetPreferences() = withContext(ioDispatcher) {
        preferencesRepository.resetNotificationPreferences()
    }

    suspend fun getLastSeenVersionCode(): Int? = withContext(ioDispatcher) {
        preferencesRepository.getLastSeenVersionCodeSnapshot()
    }

    suspend fun setLastSeenVersionCode(versionCode: Int) = withContext(ioDispatcher) {
        preferencesRepository.setLastSeenVersionCode(versionCode)
    }
}
