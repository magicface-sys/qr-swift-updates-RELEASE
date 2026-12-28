package com.example.data.notifications

import com.example.data.push.AdminPushPayload
import com.example.data.push.displayMessage
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Central, privacy-safe event dispatcher that maps app actions across BigBee Picker
 * into deduplicated Room-persisted Notification Center items and Android status-bar alerts.
 *
 * Security invariants:
 * - Never includes raw Wi-Fi passwords, OAuth tokens, raw dangerous URLs, user emails, or UIDs.
 * - Never triggers on failed operations.
 * - Never triggers on silent background startup sign-in.
 */
class NotificationEventHandler(
    private val store: NotificationStore,
    private val systemDispatcher: SystemNotificationDispatcher,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val externalScope: CoroutineScope? = null
) {
    private val scope: CoroutineScope = externalScope ?: CoroutineScope(SupervisorJob() + ioDispatcher)

    private fun dispatchAsync(
        title: String,
        message: String,
        type: NotificationType,
        navigationTarget: NotificationTarget,
        dedupeKey: String,
        dedupeWindowMs: Long = NotificationStore.DEFAULT_DEDUPE_WINDOW_MS,
        isSensitive: Boolean = false
    ) {
        scope.launch {
            val saved = store.recordNotification(
                title = title,
                message = message,
                type = type,
                navigationTarget = navigationTarget,
                dedupeKey = dedupeKey,
                dedupeWindowMs = dedupeWindowMs,
                isSensitive = isSensitive
            ) ?: return@launch

            val prefs = store.currentPreferences()
            systemDispatcher.dispatch(saved, prefs)
        }
    }

    fun onRiskyUrlDetected(schemeLabel: String) {
        val safeScheme = sanitizeSchemeLabel(schemeLabel)
        dispatchAsync(
            title = "Potentially unsafe QR link blocked",
            message = "Auto-launch was blocked for a $safeScheme QR payload to protect your device.",
            type = NotificationType.SECURITY_ALERT,
            navigationTarget = NotificationTarget.HISTORY,
            dedupeKey = "security_risky_scheme_$safeScheme",
            dedupeWindowMs = 30_000L,
            isSensitive = true
        )
    }

    fun onQrScanCompleted(contentTypeLabel: String, sourceLabel: String) {
        val safeType = sanitizeShortLabel(contentTypeLabel, fallback = "QR code")
        val safeSource = sanitizeShortLabel(sourceLabel, fallback = "Camera")
        dispatchAsync(
            title = "QR scan saved",
            message = "Decoded a $safeType entry via $safeSource and saved it to your local history.",
            type = NotificationType.QR_SCAN,
            navigationTarget = NotificationTarget.HISTORY,
            dedupeKey = "qr_scan_${safeType}_$safeSource",
            dedupeWindowMs = 15_000L
        )
    }

    fun onQrCreatedOrSaved(modeLabel: String, savedToGallery: Boolean) {
        val safeMode = sanitizeShortLabel(modeLabel, fallback = "QR")
        val title = if (savedToGallery) "QR image saved to Gallery" else "QR code saved"
        val message = if (savedToGallery) {
            "Your $safeMode QR code PNG was exported cleanly to your device gallery."
        } else {
            "Saved a new $safeMode QR creation to your offline history."
        }
        dispatchAsync(
            title = title,
            message = message,
            type = NotificationType.QR_CREATE,
            navigationTarget = if (savedToGallery) NotificationTarget.GENERATOR else NotificationTarget.HISTORY,
            dedupeKey = "qr_create_${savedToGallery}_$safeMode",
            dedupeWindowMs = 20_000L
        )
    }

    fun onBulkQrGenerated(itemCount: Int) {
        if (itemCount <= 0) return
        dispatchAsync(
            title = "Bulk QR batch ready",
            message = "Generated $itemCount QR code(s) ready for PNG, ZIP, or PDF export.",
            type = NotificationType.BULK_QR,
            navigationTarget = NotificationTarget.BULK_QR,
            dedupeKey = "bulk_generated_$itemCount",
            dedupeWindowMs = 20_000L
        )
    }

    fun onZipSaved(itemCount: Int) {
        if (itemCount <= 0) return
        dispatchAsync(
            title = "ZIP archive saved",
            message = "Packaged $itemCount QR image(s) into a portable ZIP archive.",
            type = NotificationType.IMPORT_EXPORT,
            navigationTarget = NotificationTarget.HISTORY,
            dedupeKey = "export_zip_$itemCount",
            dedupeWindowMs = 20_000L
        )
    }

    fun onPdfExported(itemCount: Int) {
        if (itemCount <= 0) return
        dispatchAsync(
            title = "PDF sheet exported",
            message = "Created a printable PDF sheet containing $itemCount QR code(s).",
            type = NotificationType.IMPORT_EXPORT,
            navigationTarget = NotificationTarget.IMPORT_EXPORT,
            dedupeKey = "export_pdf_$itemCount",
            dedupeWindowMs = 20_000L
        )
    }

    fun onImageExported(itemCount: Int) {
        val count = itemCount.coerceAtLeast(1)
        dispatchAsync(
            title = "PNG image export complete",
            message = "Saved $count high-resolution QR PNG file(s).",
            type = NotificationType.IMPORT_EXPORT,
            navigationTarget = NotificationTarget.IMPORT_EXPORT,
            dedupeKey = "export_png_$count",
            dedupeWindowMs = 20_000L
        )
    }

    fun onStructuredDataExported(formatLabel: String, recordCount: Int) {
        if (recordCount <= 0) return
        val safeFormat = sanitizeShortLabel(formatLabel, fallback = "File")
        dispatchAsync(
            title = "$safeFormat export complete",
            message = "Exported $recordCount QR record(s) cleanly in $safeFormat format.",
            type = NotificationType.IMPORT_EXPORT,
            navigationTarget = NotificationTarget.IMPORT_EXPORT,
            dedupeKey = "export_data_${safeFormat}_$recordCount",
            dedupeWindowMs = 20_000L
        )
    }

    fun onCsvOrExcelImported(formatLabel: String, importedCount: Int) {
        if (importedCount <= 0) return
        val safeFormat = sanitizeShortLabel(formatLabel, fallback = "Spreadsheet")
        dispatchAsync(
            title = "Data import completed",
            message = "Imported $importedCount QR record(s) from your $safeFormat file into history.",
            type = NotificationType.IMPORT_EXPORT,
            navigationTarget = NotificationTarget.HISTORY,
            dedupeKey = "import_${safeFormat}_$importedCount",
            dedupeWindowMs = 20_000L
        )
    }

    fun onBackupCompleted(summaryLabel: String) {
        val safeLabel = sanitizeShortLabel(summaryLabel, fallback = "QR backup")
        dispatchAsync(
            title = "Backup completed",
            message = "$safeLabel saved safely.",
            type = NotificationType.BACKUP_RESTORE,
            navigationTarget = NotificationTarget.IMPORT_EXPORT,
            dedupeKey = "backup_completed_$safeLabel",
            dedupeWindowMs = 30_000L
        )
    }

    fun onRestoreCompleted(summaryLabel: String) {
        val safeLabel = sanitizeShortLabel(summaryLabel, fallback = "Saved snapshot")
        dispatchAsync(
            title = "Restore completed",
            message = "$safeLabel was restored successfully.",
            type = NotificationType.BACKUP_RESTORE,
            navigationTarget = NotificationTarget.IMPORT_EXPORT,
            dedupeKey = "restore_completed_$safeLabel",
            dedupeWindowMs = 30_000L
        )
    }

    fun onGoogleSheetsSyncCompleted(rowsWritten: Int, createdNewSheet: Boolean) {
        val count = rowsWritten.coerceAtLeast(1)
        val verb = if (createdNewSheet) "Created Google Sheet" else "Updated Google Sheet"
        dispatchAsync(
            title = "Google Sheets sync complete",
            message = "$verb and synced $count row(s) safely.",
            type = NotificationType.GOOGLE_SHEETS_SYNC,
            navigationTarget = NotificationTarget.GOOGLE_SHEETS,
            dedupeKey = "sheets_sync_${createdNewSheet}_$count",
            dedupeWindowMs = 30_000L
        )
    }

    /**
     * Only call for interactive user-initiated sign-in — NEVER on silent startup session restoration.
     */
    fun onInteractiveSignInCompleted() {
        dispatchAsync(
            title = "Signed in with Google",
            message = "Your BigBee Picker account features, themes, and settings sync are active.",
            type = NotificationType.ACCOUNT_ACTIVITY,
            navigationTarget = NotificationTarget.PROFILE,
            dedupeKey = "account_interactive_sign_in",
            dedupeWindowMs = 30_000L,
            isSensitive = true
        )
    }

    fun onSignedOut() {
        dispatchAsync(
            title = "Signed out of BigBee Picker",
            message = "You are now in offline guest mode. Local QR history stays safely on this device.",
            type = NotificationType.ACCOUNT_ACTIVITY,
            navigationTarget = NotificationTarget.PROFILE,
            dedupeKey = "account_signed_out",
            dedupeWindowMs = 30_000L,
            isSensitive = true
        )
    }

    fun onAccountDeleted() {
        dispatchAsync(
            title = "Cloud account deleted",
            message = "Your cloud profile and remote preferences were removed. Local device history remains intact.",
            type = NotificationType.ACCOUNT_ACTIVITY,
            navigationTarget = NotificationTarget.HOME,
            dedupeKey = "account_deleted",
            dedupeWindowMs = 30_000L,
            isSensitive = true
        )
    }

    fun onProductFinderCompleted(matchCount: Int, searchModeLabel: String) {
        if (matchCount <= 0) return
        val safeMode = sanitizeShortLabel(searchModeLabel, fallback = "Product search")
        dispatchAsync(
            title = "Product Finder results ready",
            message = "Found $matchCount product match(es) via $safeMode.",
            type = NotificationType.PRODUCT_FINDER,
            navigationTarget = NotificationTarget.PRODUCT_FINDER,
            dedupeKey = "product_finder_${safeMode}_$matchCount",
            dedupeWindowMs = 30_000L
        )
    }

    fun onAppVersionUpdated(versionName: String, versionCode: Int) {
        val safeVersion = sanitizeShortLabel(versionName, fallback = "Latest")
        dispatchAsync(
            title = "BigBee Picker $safeVersion is ready",
            message = "Explore the new Notification Center, customizable alert controls, and the new Generate Container tool.",
            type = NotificationType.TIPS_APP_UPDATE,
            navigationTarget = NotificationTarget.NOTIFICATION_SETTINGS,
            dedupeKey = "app_update_v$versionCode",
            dedupeWindowMs = 7L * 24L * 60L * 60L * 1000L
        )
    }

    /**
     * Records and shows a validated admin push (FCM). Suspends until stored and dispatched so a
     * short-lived messaging service can wait for it. Honors the Tips & Updates / master toggles
     * (the store returns null when the category is disabled).
     */
    suspend fun onAdminPush(payload: AdminPushPayload) {
        val saved = store.recordNotification(
            title = payload.title,
            message = payload.displayMessage(),
            type = NotificationType.TIPS_APP_UPDATE,
            navigationTarget = NotificationTarget.NONE,
            dedupeKey = "admin_push_${payload.kind.name}_${payload.title.hashCode()}_${payload.sentAt}",
            dedupeWindowMs = 24L * 60L * 60L * 1000L
        ) ?: return
        val prefs = store.currentPreferences()
        systemDispatcher.dispatch(saved, prefs)
    }

    private fun sanitizeSchemeLabel(raw: String): String {
        val alphaOnly = raw.lowercase()
            .substringBefore(':')
            .filter { it.isLetterOrDigit() || it == '-' }
            .take(18)
        return alphaOnly.ifBlank { "custom-scheme" }
    }

    private fun sanitizeShortLabel(raw: String, fallback: String): String {
        val cleaned = raw
            .replace(Regex("https?://\\S+", RegexOption.IGNORE_CASE), "")
            .replace(Regex("[\\r\\n\\t]+"), " ")
            .trim()
            .take(36)
        return cleaned.ifBlank { fallback }
    }
}
