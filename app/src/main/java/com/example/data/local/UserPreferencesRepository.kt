package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.notifications.NotificationCategory
import com.example.data.notifications.NotificationLockScreenPrivacy
import com.example.data.notifications.NotificationPreferences
import com.example.ui.theme.AccentScheme
import com.example.ui.theme.AppFontStyle
import com.example.ui.theme.BG_DIM_DEFAULT
import com.example.ui.theme.TEXT_SCALE_DEFAULT
import com.example.ui.theme.clampTextScale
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
        val FONT_STYLE = stringPreferencesKey("font_style")
        val TEXT_SCALE_PERCENT = intPreferencesKey("text_scale_percent")
        val BACKGROUND_IMAGE_VERSION = longPreferencesKey("background_image_version")
        val BACKGROUND_DIM_PERCENT = intPreferencesKey("background_dim_percent")
        val SKIP_BULK_DUPLICATES = booleanPreferencesKey("skip_bulk_duplicates")
        val VISUAL_SEARCH_UPLOAD_CONSENT = booleanPreferencesKey("visual_search_upload_consent")
        val INSTALLATION_DEVICE_ID = stringPreferencesKey("installation_device_id")
        val INSIGHTS_SHARING_ENABLED = booleanPreferencesKey("insights_sharing_enabled")
        val LEARNING_CONTRIBUTE_ENABLED = booleanPreferencesKey("learning_contribute_enabled")
        val PRODUCT_REFRESH_MODE = stringPreferencesKey("product_refresh_mode")
        val BIN_RULES = stringPreferencesKey("bin_rules")
        val SCAN_MODE = stringPreferencesKey("scan_mode")
        val PICKING_CONFIG = stringPreferencesKey("picking_config_json")
        val DETECTOR_DEFAULT_FOCUS = stringPreferencesKey("detector_default_focus")
        val CONTAINER_PREFIXES = stringPreferencesKey("container_prefixes")
        val DETECTOR_TILE_ORDER = stringPreferencesKey("detector_tile_order")
        val BIGBASKET_CATALOG_V1_LOADED = booleanPreferencesKey("bigbasket_catalog_v1_loaded")
        val LEARNING_LAST_PULL_MS = longPreferencesKey("learning_last_pull_ms")
        val OPTIONAL_DIAGNOSTICS_ENABLED = booleanPreferencesKey("optional_diagnostics_enabled")
        val SECURITY_MONITORING_ENABLED = booleanPreferencesKey("security_monitoring_enabled")
        val LAST_ENCRYPTED_BACKUP_TIME = stringPreferencesKey("last_encrypted_backup_time")
        val LAST_SPREADSHEET_ID = stringPreferencesKey("last_spreadsheet_id")
        val LAST_SPREADSHEET_URL = stringPreferencesKey("last_spreadsheet_url")

        val NOTIF_MASTER_ENABLED = booleanPreferencesKey("notif_master_enabled")
        val NOTIF_CAT_SECURITY = booleanPreferencesKey("notif_cat_security")
        val NOTIF_CAT_SCAN_CREATE = booleanPreferencesKey("notif_cat_scan_create")
        val NOTIF_CAT_BACKUP_SYNC = booleanPreferencesKey("notif_cat_backup_sync")
        val NOTIF_CAT_ACCOUNT = booleanPreferencesKey("notif_cat_account")
        val NOTIF_CAT_TIPS_UPDATES = booleanPreferencesKey("notif_cat_tips_updates")
        val NOTIF_STATUS_BAR_ENABLED = booleanPreferencesKey("notif_status_bar_enabled")
        val NOTIF_SOUND_ENABLED = booleanPreferencesKey("notif_sound_enabled")
        val NOTIF_VIBRATION_ENABLED = booleanPreferencesKey("notif_vibration_enabled")
        val NOTIF_LOCK_SCREEN_PRIVACY = stringPreferencesKey("notif_lock_screen_privacy")
        val NOTIF_LAST_SEEN_VERSION_CODE = intPreferencesKey("notif_last_seen_version_code")
        val NOTIF_LAST_NOTIFIED_RELEASE_VERSION = stringPreferencesKey("notif_last_notified_release_version")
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
            interfaceStyle = InterfaceStyle.fromNameOrDefault(prefs[Keys.INTERFACE_STYLE]),
            fontStyle = AppFontStyle.fromNameOrDefault(prefs[Keys.FONT_STYLE]),
            textScalePercent = clampTextScale(prefs[Keys.TEXT_SCALE_PERCENT] ?: TEXT_SCALE_DEFAULT),
            backgroundImageVersion = prefs[Keys.BACKGROUND_IMAGE_VERSION] ?: 0L,
            backgroundDimPercent = (prefs[Keys.BACKGROUND_DIM_PERCENT] ?: BG_DIM_DEFAULT).coerceIn(0, 80)
        )
    }

    /** What the Scan screen reads. Default: barcodes only. */
    val scanMode: Flow<com.example.domain.qr.ScanMode> = context.qrSwiftDataStore.data.map { prefs ->
        com.example.domain.qr.ScanMode.fromName(prefs[Keys.SCAN_MODE])
    }

    suspend fun setScanMode(mode: com.example.domain.qr.ScanMode) {
        context.qrSwiftDataStore.edit { it[Keys.SCAN_MODE] = mode.name }
    }

    /** The person's own bin layout as text (one rule per line); null means the app's default layout. */
    val binRules: Flow<String?> = context.qrSwiftDataStore.data.map { prefs -> prefs[Keys.BIN_RULES] }

    suspend fun setBinRules(text: String?) {
        context.qrSwiftDataStore.edit { if (text.isNullOrBlank()) it.remove(Keys.BIN_RULES) else it[Keys.BIN_RULES] = text }
    }

    val skipBulkDuplicates: Flow<Boolean> = context.qrSwiftDataStore.data.map { prefs ->
        prefs[Keys.SKIP_BULK_DUPLICATES] ?: true
    }

    /** How long saved products are trusted before Product Finder asks the online catalogs again. */
    val productRefreshMode: Flow<com.example.data.product.ProductRefreshMode> = context.qrSwiftDataStore.data.map { prefs ->
        com.example.data.product.ProductRefreshMode.fromName(prefs[Keys.PRODUCT_REFRESH_MODE])
    }

    suspend fun setProductRefreshMode(mode: com.example.data.product.ProductRefreshMode) {
        context.qrSwiftDataStore.edit { prefs -> prefs[Keys.PRODUCT_REFRESH_MODE] = mode.name }
    }

    val visualSearchUploadConsent: Flow<Boolean> = context.qrSwiftDataStore.data.map { prefs ->
        prefs[Keys.VISUAL_SEARCH_UPLOAD_CONSENT] ?: false
    }

    /** Opt-in: share name, e-mail, device name and usage logs with the app admin. Off by default. */
    val insightsSharingEnabled: Flow<Boolean> = context.qrSwiftDataStore.data.map { prefs ->
        prefs[Keys.INSIGHTS_SHARING_ENABLED] ?: false
    }

    /** Opt-in: offer "this text meant that product" links (text only) to the admin review queue. Off by default. */
    val learningContributeEnabled: Flow<Boolean> = context.qrSwiftDataStore.data.map { prefs ->
        prefs[Keys.LEARNING_CONTRIBUTE_ENABLED] ?: false
    }

    /** Picking Acc. types, ID formats and the person's own ID lists. */
    val pickingConfig: Flow<com.example.domain.qr.PickingConfig> = context.qrSwiftDataStore.data.map { prefs ->
        com.example.domain.qr.PickingConfig.fromJson(prefs[Keys.PICKING_CONFIG])
    }

    suspend fun setPickingConfig(config: com.example.domain.qr.PickingConfig) {
        context.qrSwiftDataStore.edit { it[Keys.PICKING_CONFIG] = config.toJson() }
    }

    suspend fun resetPickingConfig() {
        context.qrSwiftDataStore.edit { it.remove(Keys.PICKING_CONFIG) }
    }

    /** What Smart Detectors looks for when it opens. ALL (the long-standing behaviour) unless the person changes it. */
    val detectorDefaultFocus: Flow<com.example.domain.sku.DetectionFocus> = context.qrSwiftDataStore.data.map { prefs ->
        com.example.domain.sku.DetectionFocus.entries.firstOrNull { it.name == prefs[Keys.DETECTOR_DEFAULT_FOCUS] }
            ?: com.example.domain.sku.DetectionFocus.ALL
    }

    suspend fun setDetectorDefaultFocus(focus: com.example.domain.sku.DetectionFocus) {
        context.qrSwiftDataStore.edit { it[Keys.DETECTOR_DEFAULT_FOCUS] = focus.name }
    }

    /** Container ID prefixes the person added (for example BNO1-PO). Stored on this phone only. */
    val containerPrefixes: Flow<List<String>> = context.qrSwiftDataStore.data.map { prefs ->
        prefs[Keys.CONTAINER_PREFIXES].orEmpty().split('\n').map { it.trim() }.filter { it.isNotEmpty() }
    }

    /** Returns false when [raw] is not a usable prefix. */
    suspend fun addContainerPrefix(raw: String): Boolean {
        val prefix = com.example.domain.container.ContainerIdParser.normalizePrefix(raw) ?: return false
        context.qrSwiftDataStore.edit { prefs ->
            val now = prefs[Keys.CONTAINER_PREFIXES].orEmpty().split('\n').filter { it.isNotBlank() }
            if (prefix !in now && now.size < com.example.domain.container.ContainerIdParser.MAX_CUSTOM_PREFIXES) {
                prefs[Keys.CONTAINER_PREFIXES] = (now + prefix).joinToString("\n")
            }
        }
        return true
    }

    suspend fun removeContainerPrefix(prefix: String) {
        context.qrSwiftDataStore.edit { prefs ->
            prefs[Keys.CONTAINER_PREFIXES] = prefs[Keys.CONTAINER_PREFIXES].orEmpty().split('\n')
                .filter { it.isNotBlank() && it != prefix }.joinToString("\n")
        }
    }

    val detectorTileOrder: kotlinx.coroutines.flow.Flow<String> =
        context.qrSwiftDataStore.data.map { it[Keys.DETECTOR_TILE_ORDER].orEmpty() }

    suspend fun setDetectorTileOrder(value: String) {
        context.qrSwiftDataStore.edit { it[Keys.DETECTOR_TILE_ORDER] = value }
    }

    suspend fun bigBasketCatalogLoaded(): Boolean =
        context.qrSwiftDataStore.data.first()[Keys.BIGBASKET_CATALOG_V1_LOADED] ?: false

    suspend fun markBigBasketCatalogLoaded() {
        context.qrSwiftDataStore.edit { it[Keys.BIGBASKET_CATALOG_V1_LOADED] = true }
    }

    suspend fun learningLastPullMs(): Long =
        context.qrSwiftDataStore.data.first()[Keys.LEARNING_LAST_PULL_MS] ?: 0L

    suspend fun setLearningLastPullMs(value: Long) {
        context.qrSwiftDataStore.edit { it[Keys.LEARNING_LAST_PULL_MS] = value }
    }

    suspend fun setInsightsSharingEnabled(enabled: Boolean) {
        context.qrSwiftDataStore.edit { it[Keys.INSIGHTS_SHARING_ENABLED] = enabled }
    }

    suspend fun setLearningContributeEnabled(enabled: Boolean) {
        context.qrSwiftDataStore.edit { it[Keys.LEARNING_CONTRIBUTE_ENABLED] = enabled }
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

    val notificationPreferences: Flow<NotificationPreferences> = context.qrSwiftDataStore.data.map { prefs ->
        NotificationPreferences(
            masterEnabled = prefs[Keys.NOTIF_MASTER_ENABLED] ?: true,
            securityEnabled = prefs[Keys.NOTIF_CAT_SECURITY] ?: true,
            scanCreateEnabled = prefs[Keys.NOTIF_CAT_SCAN_CREATE] ?: true,
            backupImportSyncEnabled = prefs[Keys.NOTIF_CAT_BACKUP_SYNC] ?: true,
            accountActivityEnabled = prefs[Keys.NOTIF_CAT_ACCOUNT] ?: true,
            tipsUpdatesEnabled = prefs[Keys.NOTIF_CAT_TIPS_UPDATES] ?: true,
            statusBarEnabled = prefs[Keys.NOTIF_STATUS_BAR_ENABLED] ?: true,
            soundEnabled = prefs[Keys.NOTIF_SOUND_ENABLED] ?: true,
            vibrationEnabled = prefs[Keys.NOTIF_VIBRATION_ENABLED] ?: true,
            lockScreenPrivacy = NotificationLockScreenPrivacy.fromNameOrDefault(
                prefs[Keys.NOTIF_LOCK_SCREEN_PRIVACY]
            )
        )
    }

    val lastSeenVersionCode: Flow<Int?> = context.qrSwiftDataStore.data.map { prefs ->
        prefs[Keys.NOTIF_LAST_SEEN_VERSION_CODE]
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
            prefs[Keys.FONT_STYLE] = customization.fontStyle.name
            prefs[Keys.TEXT_SCALE_PERCENT] = clampTextScale(customization.textScalePercent)
            prefs[Keys.BACKGROUND_IMAGE_VERSION] = customization.backgroundImageVersion
            prefs[Keys.BACKGROUND_DIM_PERCENT] = customization.backgroundDimPercent.coerceIn(0, 80)
        }
    }

    suspend fun resetCustomThemeToDefaults() {
        context.qrSwiftDataStore.edit { prefs ->
            prefs[Keys.ACCENT_SCHEME] = AccentScheme.SOLAR_AMBER.name
            prefs[Keys.INTERFACE_STYLE] = InterfaceStyle.BALANCED_3D.name
            prefs[Keys.FONT_STYLE] = AppFontStyle.DEFAULT.name
            prefs[Keys.TEXT_SCALE_PERCENT] = TEXT_SCALE_DEFAULT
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

    suspend fun setNotificationsMasterEnabled(enabled: Boolean) {
        context.qrSwiftDataStore.edit { prefs ->
            prefs[Keys.NOTIF_MASTER_ENABLED] = enabled
        }
    }

    suspend fun setNotificationCategoryEnabled(category: NotificationCategory, enabled: Boolean) {
        context.qrSwiftDataStore.edit { prefs ->
            val key = when (category) {
                NotificationCategory.SECURITY -> Keys.NOTIF_CAT_SECURITY
                NotificationCategory.SCAN_CREATE -> Keys.NOTIF_CAT_SCAN_CREATE
                NotificationCategory.BACKUP_IMPORT_SYNC -> Keys.NOTIF_CAT_BACKUP_SYNC
                NotificationCategory.ACCOUNT -> Keys.NOTIF_CAT_ACCOUNT
                NotificationCategory.TIPS_UPDATES -> Keys.NOTIF_CAT_TIPS_UPDATES
            }
            prefs[key] = enabled
        }
    }

    suspend fun setNotificationsStatusBarEnabled(enabled: Boolean) {
        context.qrSwiftDataStore.edit { prefs ->
            prefs[Keys.NOTIF_STATUS_BAR_ENABLED] = enabled
        }
    }

    suspend fun setNotificationsSoundEnabled(enabled: Boolean) {
        context.qrSwiftDataStore.edit { prefs ->
            prefs[Keys.NOTIF_SOUND_ENABLED] = enabled
        }
    }

    suspend fun setNotificationsVibrationEnabled(enabled: Boolean) {
        context.qrSwiftDataStore.edit { prefs ->
            prefs[Keys.NOTIF_VIBRATION_ENABLED] = enabled
        }
    }

    suspend fun setNotificationLockScreenPrivacy(privacy: NotificationLockScreenPrivacy) {
        context.qrSwiftDataStore.edit { prefs ->
            prefs[Keys.NOTIF_LOCK_SCREEN_PRIVACY] = privacy.name
        }
    }

    suspend fun getLastSeenVersionCodeSnapshot(): Int? {
        return runCatching {
            context.qrSwiftDataStore.data.first()[Keys.NOTIF_LAST_SEEN_VERSION_CODE]
        }.getOrNull()
    }

    suspend fun setLastSeenVersionCode(versionCode: Int) {
        context.qrSwiftDataStore.edit { prefs ->
            prefs[Keys.NOTIF_LAST_SEEN_VERSION_CODE] = versionCode
        }
    }

    suspend fun getLastNotifiedReleaseVersion(): String? {
        return runCatching {
            context.qrSwiftDataStore.data.first()[Keys.NOTIF_LAST_NOTIFIED_RELEASE_VERSION]
        }.getOrNull()
    }

    suspend fun setLastNotifiedReleaseVersion(version: String) {
        context.qrSwiftDataStore.edit { prefs ->
            prefs[Keys.NOTIF_LAST_NOTIFIED_RELEASE_VERSION] = version
        }
    }

    suspend fun resetNotificationPreferences() {
        context.qrSwiftDataStore.edit { prefs ->
            prefs.remove(Keys.NOTIF_MASTER_ENABLED)
            prefs.remove(Keys.NOTIF_CAT_SECURITY)
            prefs.remove(Keys.NOTIF_CAT_SCAN_CREATE)
            prefs.remove(Keys.NOTIF_CAT_BACKUP_SYNC)
            prefs.remove(Keys.NOTIF_CAT_ACCOUNT)
            prefs.remove(Keys.NOTIF_CAT_TIPS_UPDATES)
            prefs.remove(Keys.NOTIF_STATUS_BAR_ENABLED)
            prefs.remove(Keys.NOTIF_SOUND_ENABLED)
            prefs.remove(Keys.NOTIF_VIBRATION_ENABLED)
            prefs.remove(Keys.NOTIF_LOCK_SCREEN_PRIVACY)
        }
    }

    suspend fun clearAllLocalPreferences() {
        context.qrSwiftDataStore.edit { prefs ->
            prefs.clear()
        }
    }
}
