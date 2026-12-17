package com.example.ui.notifications

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.notifications.AppNotification
import com.example.data.notifications.NotificationCategory
import com.example.data.notifications.NotificationLockScreenPrivacy
import com.example.data.notifications.NotificationPreferences
import com.example.data.notifications.NotificationStore
import com.example.data.notifications.SystemNotificationDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class NotificationUiState(
    val isLoading: Boolean = true,
    val notifications: List<AppNotification> = emptyList(),
    val selectedCategory: NotificationCategory? = null,
    val unreadCount: Int = 0,
    val preferences: NotificationPreferences = NotificationPreferences(),
    val hasOsPermission: Boolean = true,
    val areOsNotificationsEnabled: Boolean = true,
    val statusMessage: String? = null,
    val errorMessage: String? = null
) {
    val filteredNotifications: List<AppNotification>
        get() = if (selectedCategory == null) {
            notifications
        } else {
            notifications.filter { it.category == selectedCategory }
        }

    val badgeLabel: String?
        get() = when {
            unreadCount <= 0 -> null
            unreadCount > 9 -> "9+"
            else -> unreadCount.toString()
        }
}

class NotificationViewModel(
    private val store: NotificationStore,
    private val systemDispatcher: SystemNotificationDispatcher
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        NotificationUiState(
            hasOsPermission = systemDispatcher.hasSystemPermission(),
            areOsNotificationsEnabled = systemDispatcher.areOsNotificationsEnabled()
        )
    )
    val uiState: StateFlow<NotificationUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                store.observeNotifications(),
                store.observeUnreadCount(),
                store.observePreferences()
            ) { items, unread, prefs ->
                Triple(items, unread, prefs)
            }
                .catch { err ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = err.localizedMessage ?: "Failed to load notifications."
                        )
                    }
                }
                .collect { (items, unread, prefs) ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            notifications = items,
                            unreadCount = unread,
                            preferences = prefs,
                            errorMessage = null
                        )
                    }
                }
        }
    }

    fun selectCategoryFilter(category: NotificationCategory?) {
        _uiState.update { it.copy(selectedCategory = category) }
    }

    fun markAsRead(id: Long) {
        viewModelScope.launch {
            runCatching {
                store.markAsRead(id)
                systemDispatcher.cancelNotification(id)
            }.onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.localizedMessage ?: "Could not update notification.") }
            }
        }
    }

    fun markAllAsRead() {
        viewModelScope.launch {
            runCatching {
                store.markAllAsRead()
                systemDispatcher.cancelAll()
            }.onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.localizedMessage ?: "Could not mark notifications read.") }
            }
        }
    }

    fun dismissNotification(id: Long) {
        viewModelScope.launch {
            runCatching {
                store.dismissNotification(id)
                systemDispatcher.cancelNotification(id)
            }.onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.localizedMessage ?: "Could not dismiss notification.") }
            }
        }
    }

    fun clearAllNotifications() {
        viewModelScope.launch {
            runCatching {
                store.clearAllNotifications()
                systemDispatcher.cancelAll()
            }.onSuccess {
                _uiState.update { it.copy(statusMessage = "Notification history cleared.") }
            }.onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.localizedMessage ?: "Could not clear notifications.") }
            }
        }
    }

    fun setMasterEnabled(enabled: Boolean) {
        viewModelScope.launch {
            store.setMasterEnabled(enabled)
            if (!enabled) {
                systemDispatcher.cancelAll()
            }
        }
    }

    fun setCategoryEnabled(category: NotificationCategory, enabled: Boolean) {
        viewModelScope.launch {
            store.setCategoryEnabled(category, enabled)
        }
    }

    fun setStatusBarEnabled(enabled: Boolean) {
        viewModelScope.launch {
            store.setStatusBarEnabled(enabled)
            if (!enabled) {
                systemDispatcher.cancelAll()
            }
        }
    }

    fun setSoundEnabled(enabled: Boolean) {
        viewModelScope.launch {
            store.setSoundEnabled(enabled)
        }
    }

    fun setVibrationEnabled(enabled: Boolean) {
        viewModelScope.launch {
            store.setVibrationEnabled(enabled)
        }
    }

    fun setLockScreenPrivacy(privacy: NotificationLockScreenPrivacy) {
        viewModelScope.launch {
            store.setLockScreenPrivacy(privacy)
        }
    }

    fun resetPreferences() {
        viewModelScope.launch {
            runCatching {
                store.resetPreferences()
            }.onSuccess {
                _uiState.update { it.copy(statusMessage = "Notification preferences reset to defaults.") }
            }.onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.localizedMessage ?: "Could not reset preferences.") }
            }
        }
    }

    fun refreshSystemPermissionState() {
        _uiState.update {
            it.copy(
                hasOsPermission = systemDispatcher.hasSystemPermission(),
                areOsNotificationsEnabled = systemDispatcher.areOsNotificationsEnabled()
            )
        }
    }

    fun reportPermissionDeniedNotice() {
        refreshSystemPermissionState()
        _uiState.update {
            it.copy(
                statusMessage = "System status-bar notifications are disabled. In-app Notification Center remains active."
            )
        }
    }

    fun clearMessages() {
        _uiState.update { it.copy(statusMessage = null, errorMessage = null) }
    }

    class Factory(
        private val store: NotificationStore,
        private val systemDispatcher: SystemNotificationDispatcher
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return NotificationViewModel(store, systemDispatcher) as T
        }
    }
}
