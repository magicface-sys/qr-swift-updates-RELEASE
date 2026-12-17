package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.notifications.NotificationCategory
import com.example.data.notifications.NotificationSettings
import com.example.ui.theme.AccentScheme
import com.example.ui.theme.InterfaceStyle
import com.example.ui.theme.ThemeCustomization
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.UUID

private val Context.qrSwiftDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "qr_swift_preferences"
)

class UserPreferencesRepository(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ACCENT_SCHEME = stringPreferencesKey("accent_scheme")
        val INTERFACE_STYLE = stringPreferencesKey("interface_style")
        val SKIP_BULK_DUPLICATES = booleanPreferencesKey("skip_bulk_duplicates")
        val VISUAL_SEARCH_UPLOAD_CONSENT = booleanPreferencesKey("visual_search_upload_consent")
        val INSTALLATION_DEVICE_ID = stringPreferencesKey("installation_device_id")
        val OPTIONAL_DIAGNOSTICS_ENABLED = booleanPreferencesKey("optional_diagnostics_enabled")
        val SECURITY_MONITORING_ENABLED = booleanPreferencesKey("security_monitoring_enabled")
        val LAST_ENCRYPTED_BACKUP_TIME = stringPreferencesKey("last_encrypted_backup_time")
        val LAST_SPREADSHEET_ID = stringPreferencesKey("last_spreadsheet_id")
        val LAST_SPREADSHEET_URL = stringPreferencesKey("last_spreadsheet_url")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val NOTIFICATIONS_SYSTEM_ENABLED = booleanPreferencesKey("notifications_system_enabled")
        val LAST_NOTIFIED_RELEASE = stringPreferencesKey("last_notified_release_version")
        val NOTIFICATIONS_WELCOME_SEEDED = booleanPreferencesKey("notifications_welcome_seeded")

        fun categoryKey(category: NotificationCategory) =
            booleanPreferencesKey("notif_category_${category.name.lowercase()}")
    }

    val themeMode: Flow<ThemeMode> = context.qrSwiftDataStore.data.map { prefs ->
        ThemeMode.fromNameOrDefault(prefs[Keys.THEME_MODE])
    }

    val accentScheme: Flow<AccentScheme> = context.qrSwiftDataStore.data.map { prefs ->
        AccentScheme.fromNameOrDefault(prefs[Keys.ACCENT_SCHEME])
    }

    val interfaceStyle: Flow<InterfaceStyle> = context.qrSwiftDataStore.data.map { prefs ->
        InterfaceStyle.fromNameOrDefault(prefs[Keys.INTERFACE_STYLE])
    }

    val themeCustomization: Flow<ThemeCustomization> = context.qrSwiftDataStore.data.map { prefs ->
        ThemeCustomization(
            themeMode = ThemeMode.fromNameOrDefault(prefs[Keys.THEME_MODE]),
            accentScheme = AccentScheme.fromNameOrDefault(prefs[Keys.ACCENT_SCHEME]),
            interfaceStyle = InterfaceStyle.fromNameOrDefault(prefs[Keys.INTERFACE_STYLE])
        )
    }

    val skipBulkDuplicates: Flow<Boolean> = context.qrSwiftDataStore.data.map { prefs ->
        prefs[Keys.SKIP_BULK_DUPLICATES] ?: true
    }

    val visualSearchUploadConsent: Flow<Boolean> = context.qrSwiftDataStore.data.map { prefs ->
        prefs[Keys.VISUAL_SEARCH_UPLOAD_CONSENT] ?: false
    }

    val optionalDiagnosticsEnabled: Flow<Boolean> = context.qrSwiftDataStore.data.map { prefs ->
        prefs[Keys.OPTIONAL_DIAGNOSTICS_ENABLED] ?: false
    }

    val securityMonitoringEnabled: Flow<Boolean> = context.qrSwiftDataStore.data.map { prefs ->
        prefs[Keys.SECURITY_MONITORING_ENABLED] ?: true
    }

    val lastEncryptedBackupTimestamp: Flow<Long?> = context.qrSwiftDataStore.data.map { prefs ->
        prefs[Keys.LAST_ENCRYPTED_BACKUP_TIME]?.toLongOrNull()
    }

    val lastSpreadsheetId: Flow<String?> = context.qrSwiftDataStore.data.map { prefs ->
        prefs[Keys.LAST_SPREADSHEET_ID]
    }

    val lastSpreadsheetUrl: Flow<String?> = context.qrSwiftDataStore.data.map { prefs ->
        prefs[Keys.LAST_SPREADSHEET_URL]
    }

    val notificationSettings: Flow<NotificationSettings> = context.qrSwiftDataStore.data.map { prefs ->
        NotificationSettings(
            enabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: true,
            showSystemNotifications = prefs[Keys.NOTIFICATIONS_SYSTEM_ENABLED] ?: false,
            enabledCategories = NotificationCategory.entries
                .filter { prefs[Keys.categoryKey(it)] ?: true }
                .toSet()
        )
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        context.qrSwiftDataStore.edit { prefs -> prefs[Keys.NOTIFICATIONS_ENABLED] = enabled }
    }

    suspend fun setSystemNotificationsEnabled(enabled: Boolean) {
        context.qrSwiftDataStore.edit { prefs -> prefs[Keys.NOTIFICATIONS_SYSTEM_ENABLED] = enabled }
    }

    suspend fun setNotificationCategoryEnabled(category: NotificationCategory, enabled: Boolean) {
        context.qrSwiftDataStore.edit { prefs -> prefs[Keys.categoryKey(category)] = enabled }
    }

    suspend fun getLastNotifiedReleaseVersion(): String? =
        runCatching { context.qrSwiftDataStore.data.first()[Keys.LAST_NOTIFIED_RELEASE] }.getOrNull()

    suspend fun setLastNotifiedReleaseVersion(version: String) {
        context.qrSwiftDataStore.edit { prefs -> prefs[Keys.LAST_NOTIFIED_RELEASE] = version }
    }

    suspend fun hasSeededWelcomeNotification(): Boolean =
        runCatching { context.qrSwiftDataStore.data.first()[Keys.NOTIFICATIONS_WELCOME_SEEDED] }
            .getOrNull() ?: false

    suspend fun markWelcomeNotificationSeeded() {
        context.qrSwiftDataStore.edit { prefs -> prefs[Keys.NOTIFICATIONS_WELCOME_SEEDED] = true }
    }

    /**
     * Privacy-preserving installation-specific device identifier (random UUID).
     * Never accesses IMEI, hardware serial numbers, contacts, or SMS.
     */
    suspend fun getOrCreateInstallationDeviceId(): String {
        val existing = runCatching {
            context.qrSwiftDataStore.data.first()[Keys.INSTALLATION_DEVICE_ID]
        }.getOrNull()
        if (!existing.isNullOrBlank()) return existing
        val created = "dev_${UUID.randomUUID().toString().replace("-", "").take(20)}"
        runCatching {
            context.qrSwiftDataStore.edit { prefs ->
                prefs[Keys.INSTALLATION_DEVICE_ID] = created
            }
        }
        return created
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.qrSwiftDataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = mode.name
        }
    }

    suspend fun setAccentScheme(scheme: AccentScheme) {
        context.qrSwiftDataStore.edit { prefs ->
            prefs[Keys.ACCENT_SCHEME] = scheme.name
        }
    }

    suspend fun setInterfaceStyle(style: InterfaceStyle) {
        context.qrSwiftDataStore.edit { prefs ->
            prefs[Keys.INTERFACE_STYLE] = style.name
        }
    }

    suspend fun saveThemeCustomization(customization: ThemeCustomization) {
        context.qrSwiftDataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = customization.themeMode.name
            prefs[Keys.ACCENT_SCHEME] = customization.accentScheme.name
            prefs[Keys.INTERFACE_STYLE] = customization.interfaceStyle.name
        }
    }

    suspend fun resetCustomThemeToDefaults() {
        context.qrSwiftDataStore.edit { prefs ->
            prefs[Keys.ACCENT_SCHEME] = AccentScheme.ELECTRIC_INDIGO.name
            prefs[Keys.INTERFACE_STYLE] = InterfaceStyle.BALANCED_3D.name
        }
    }

    suspend fun setSkipBulkDuplicates(skip: Boolean) {
        context.qrSwiftDataStore.edit { prefs ->
            prefs[Keys.SKIP_BULK_DUPLICATES] = skip
        }
    }

    suspend fun setVisualSearchUploadConsent(granted: Boolean) {
        context.qrSwiftDataStore.edit { prefs ->
            prefs[Keys.VISUAL_SEARCH_UPLOAD_CONSENT] = granted
        }
    }

    suspend fun setOptionalDiagnosticsEnabled(enabled: Boolean) {
        context.qrSwiftDataStore.edit { prefs ->
            prefs[Keys.OPTIONAL_DIAGNOSTICS_ENABLED] = enabled
        }
    }

    suspend fun setSecurityMonitoringEnabled(enabled: Boolean) {
        context.qrSwiftDataStore.edit { prefs ->
            prefs[Keys.SECURITY_MONITORING_ENABLED] = enabled
        }
    }

    suspend fun recordLastEncryptedBackup(timestampMs: Long) {
        context.qrSwiftDataStore.edit { prefs ->
            prefs[Keys.LAST_ENCRYPTED_BACKUP_TIME] = timestampMs.toString()
        }
    }

    suspend fun saveLastSpreadsheetTarget(spreadsheetId: String, spreadsheetUrl: String) {
        context.qrSwiftDataStore.edit { prefs ->
            prefs[Keys.LAST_SPREADSHEET_ID] = spreadsheetId
            prefs[Keys.LAST_SPREADSHEET_URL] = spreadsheetUrl
        }
    }

    suspend fun clearAllLocalPreferences() {
        context.qrSwiftDataStore.edit { prefs ->
            prefs.clear()
        }
    }
}
