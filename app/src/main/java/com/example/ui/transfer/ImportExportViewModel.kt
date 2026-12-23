package com.example.ui.transfer

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.auth.AuthUser
import com.example.data.local.HistoryEntity
import com.example.data.local.HistoryRepository
import com.example.data.local.HistorySource
import com.example.data.local.UserPreferencesRepository
import com.example.data.notifications.NotificationEventHandler
import com.example.data.sheets.GoogleSheetsGateway
import com.example.data.sheets.GoogleSheetsRepository
import com.example.data.sheets.SheetsExportRequest
import com.example.data.sheets.SheetsSyncResult
import com.example.domain.qr.DataExportArtifact
import com.example.domain.qr.DataImportResult
import com.example.domain.qr.ExportDataFormat
import com.example.domain.qr.QrDataTransferManager
import com.example.ui.theme.ThemeCustomization
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.InputStream
import java.io.OutputStream

data class ImportExportUiState(
    val savedHistory: List<HistoryEntity> = emptyList(),
    val totalHistoryCount: Int = 0,
    val pendingImport: DataImportResult? = null,
    val isImporting: Boolean = false,
    val isExporting: Boolean = false,
    val skipDuplicates: Boolean = true,
    val lastExportArtifact: DataExportArtifact? = null,
    val includeAccountSummary: Boolean = true,
    val includeQrRecords: Boolean = true,
    val targetSpreadsheetInput: String = "",
    val newSpreadsheetTitle: String = "",
    val isSyncingSheets: Boolean = false,
    val lastSheetsSyncResult: SheetsSyncResult? = null,
    val savedSpreadsheetId: String? = null,
    val savedSpreadsheetUrl: String? = null,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

class ImportExportViewModel(
    private val historyRepository: HistoryRepository,
    private val transferManager: QrDataTransferManager,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val googleSheetsGateway: GoogleSheetsGateway,
    private val notificationEventHandler: NotificationEventHandler? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(ImportExportUiState())
    val uiState: StateFlow<ImportExportUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            historyRepository.observeHistory().collect { items ->
                _uiState.update {
                    it.copy(
                        savedHistory = items,
                        totalHistoryCount = maxOf(it.totalHistoryCount, items.size)
                    )
                }
            }
        }
        viewModelScope.launch {
            historyRepository.observeCount().collect { count ->
                _uiState.update { it.copy(totalHistoryCount = count) }
            }
        }
        viewModelScope.launch {
            combine(
                userPreferencesRepository.lastSpreadsheetId,
                userPreferencesRepository.lastSpreadsheetUrl
            ) { id, url -> id to url }.collect { (id, url) ->
                _uiState.update {
                    it.copy(
                        savedSpreadsheetId = id,
                        savedSpreadsheetUrl = url
                    )
                }
            }
        }
    }

    fun setSkipDuplicates(skip: Boolean) {
        _uiState.update { it.copy(skipDuplicates = skip) }
    }

    fun setIncludeAccountSummary(include: Boolean) {
        _uiState.update { it.copy(includeAccountSummary = include, errorMessage = null) }
    }

    fun setIncludeQrRecords(include: Boolean) {
        _uiState.update { it.copy(includeQrRecords = include, errorMessage = null) }
    }

    fun onTargetSpreadsheetInputChanged(value: String) {
        _uiState.update { it.copy(targetSpreadsheetInput = value.take(240), errorMessage = null) }
    }

    fun onNewSpreadsheetTitleChanged(value: String) {
        _uiState.update { it.copy(newSpreadsheetTitle = value.take(100), errorMessage = null) }
    }

    fun useSavedSpreadsheetTarget() {
        val saved = _uiState.value.savedSpreadsheetUrl ?: _uiState.value.savedSpreadsheetId ?: return
        _uiState.update { it.copy(targetSpreadsheetInput = saved, errorMessage = null) }
    }

    fun clearTargetSpreadsheet() {
        _uiState.update { it.copy(targetSpreadsheetInput = "", errorMessage = null) }
    }

    fun setSheetsSyncInProgress(inProgress: Boolean) {
        _uiState.update {
            it.copy(
                isSyncingSheets = inProgress,
                errorMessage = if (inProgress) null else it.errorMessage
            )
        }
    }

    fun reportSheetsError(message: String) {
        _uiState.update {
            it.copy(
                isSyncingSheets = false,
                errorMessage = message
            )
        }
    }

    fun clearFeedback() {
        _uiState.update { it.copy(statusMessage = null, errorMessage = null) }
    }

    fun clearPendingImport() {
        _uiState.update { it.copy(pendingImport = null) }
    }

    fun validateSheetsSelectionBeforeAuth(): String? {
        val state = _uiState.value
        if (!state.includeAccountSummary && !state.includeQrRecords) {
            return "Select at least one data category (Account Summary or Saved QR Records) to send."
        }
        val target = state.targetSpreadsheetInput.trim()
        if (target.isNotEmpty() && GoogleSheetsRepository.extractValidSpreadsheetId(target) == null) {
            return "Enter a valid Google Sheets link (docs.google.com/spreadsheets/d/...) or Spreadsheet ID, or clear the field to create a new sheet."
        }
        return null
    }

    fun syncToGoogleSheets(
        accessToken: String,
        user: AuthUser,
        themeCustomization: ThemeCustomization,
        onSynced: (String) -> Unit
    ) {
        val state = _uiState.value
        val validationError = validateSheetsSelectionBeforeAuth()
        if (validationError != null) {
            _uiState.update { it.copy(isSyncingSheets = false, errorMessage = validationError) }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSyncingSheets = true, errorMessage = null, statusMessage = null) }
            val allRecords = if (state.includeQrRecords) {
                historyRepository.getAllForExport()
            } else {
                emptyList()
            }
            val request = SheetsExportRequest(
                user = user,
                themeCustomization = themeCustomization,
                qrRecords = allRecords,
                includeAccountSummary = state.includeAccountSummary,
                includeQrRecords = state.includeQrRecords,
                existingSpreadsheetIdOrUrl = state.targetSpreadsheetInput.trim(),
                newSpreadsheetTitle = state.newSpreadsheetTitle.trim()
            )
            val result = googleSheetsGateway.syncUserDataToSheets(
                accessToken = accessToken,
                request = request
            )
            result.onSuccess { syncResult ->
                userPreferencesRepository.saveLastSpreadsheetTarget(
                    spreadsheetId = syncResult.spreadsheetId,
                    spreadsheetUrl = syncResult.spreadsheetUrl
                )
                notificationEventHandler?.onGoogleSheetsSyncCompleted(
                    rowsWritten = syncResult.rowsWritten,
                    createdNewSheet = syncResult.createdNewSheet
                )
                val actionLabel = if (syncResult.createdNewSheet) "Created Google Sheet" else "Updated Google Sheet"
                val message = "$actionLabel and sent ${syncResult.rowsWritten} row(s)."
                _uiState.update {
                    it.copy(
                        isSyncingSheets = false,
                        lastSheetsSyncResult = syncResult,
                        statusMessage = message
                    )
                }
                onSynced(message)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isSyncingSheets = false,
                        errorMessage = err.localizedMessage ?: "Failed to send data to Google Sheets."
                    )
                }
            }
        }
    }

    fun previewImportFromStream(inputStream: InputStream, fileNameHint: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isImporting = true, errorMessage = null, statusMessage = null) }
            val result = inputStream.use { stream ->
                transferManager.importFromStream(
                    inputStream = stream,
                    fileNameHint = fileNameHint,
                    skipDuplicates = _uiState.value.skipDuplicates
                )
            }
            result.onSuccess { imported ->
                if (imported.records.isEmpty()) {
                    _uiState.update {
                        it.copy(
                            isImporting = false,
                            pendingImport = null,
                            errorMessage = "No valid QR records found in that ${imported.detectedFormat} file."
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            isImporting = false,
                            pendingImport = imported,
                            statusMessage = "Loaded ${imported.records.size} records from ${imported.detectedFormat}. Review and tap Save to History."
                        )
                    }
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isImporting = false,
                        errorMessage = err.localizedMessage ?: "Failed to parse the selected file."
                    )
                }
            }
        }
    }

    fun commitPendingImportToHistory() {
        val pending = _uiState.value.pendingImport ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isImporting = true, errorMessage = null) }
            val existingSet = if (_uiState.value.skipDuplicates) {
                historyRepository.getAllContents()
            } else {
                emptySet()
            }
            var savedCount = 0
            pending.records.forEach { record ->
                if (!_uiState.value.skipDuplicates || record.content !in existingSet) {
                    val source = HistorySource.entries.firstOrNull { it.name == record.source }
                        ?: HistorySource.GENERATED
                    historyRepository.saveEntry(
                        content = record.content,
                        source = source,
                        timestamp = record.timestamp
                    )
                    savedCount++
                }
            }
            if (savedCount > 0) {
                notificationEventHandler?.onCsvOrExcelImported(
                    formatLabel = pending.detectedFormat,
                    importedCount = savedCount
                )
            }
            _uiState.update {
                it.copy(
                    isImporting = false,
                    pendingImport = null,
                    statusMessage = "Imported $savedCount QR record(s) into local history."
                )
            }
        }
    }

    fun exportToStream(
        format: ExportDataFormat,
        outputStream: OutputStream,
        onFinished: (String) -> Unit
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isExporting = true, errorMessage = null) }
            val items = try {
                historyRepository.getAllForExport()
            } catch (e: kotlinx.coroutines.CancellationException) {
                runCatching { outputStream.close() }
                throw e
            } catch (e: Throwable) {
                runCatching { outputStream.close() }
                _uiState.update {
                    it.copy(
                        isExporting = false,
                        errorMessage = e.localizedMessage ?: "Failed to load QR records for export."
                    )
                }
                return@launch
            }
            if (items.isEmpty()) {
                runCatching { outputStream.close() }
                _uiState.update {
                    it.copy(
                        isExporting = false,
                        errorMessage = "No QR records available to export yet."
                    )
                }
                return@launch
            }
            val result = outputStream.use { out ->
                when (format) {
                    ExportDataFormat.CSV -> transferManager.exportCsvToStream(items, out)
                    ExportDataFormat.EXCEL -> transferManager.exportXlsxToStream(items, out)
                    ExportDataFormat.PDF -> transferManager.exportPdfToStream(items, out)
                    ExportDataFormat.PNG_IMAGES -> transferManager.exportPngBundleToStream(items, out)
                }
            }
            result.onSuccess { artifact ->
                when (format) {
                    ExportDataFormat.PDF -> notificationEventHandler?.onPdfExported(artifact.recordCount)
                    ExportDataFormat.PNG_IMAGES -> notificationEventHandler?.onImageExported(artifact.recordCount)
                    ExportDataFormat.CSV,
                    ExportDataFormat.EXCEL -> notificationEventHandler?.onStructuredDataExported(
                        formatLabel = format.displayName,
                        recordCount = artifact.recordCount
                    )
                }
                val msg = "Exported ${artifact.recordCount} QR record(s) as ${format.displayName}."
                _uiState.update {
                    it.copy(
                        isExporting = false,
                        lastExportArtifact = artifact,
                        statusMessage = msg
                    )
                }
                onFinished(msg)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isExporting = false,
                        errorMessage = err.localizedMessage ?: "Export failed."
                    )
                }
            }
        }
    }

    fun prepareShareExport(
        format: ExportDataFormat,
        onReadyToShare: (Uri, String, String) -> Unit
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isExporting = true, errorMessage = null) }
            val items = try {
                historyRepository.getAllForExport()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Throwable) {
                _uiState.update {
                    it.copy(
                        isExporting = false,
                        errorMessage = e.localizedMessage ?: "Failed to load QR records to share."
                    )
                }
                return@launch
            }
            if (items.isEmpty()) {
                _uiState.update {
                    it.copy(
                        isExporting = false,
                        errorMessage = "No QR records available to share yet."
                    )
                }
                return@launch
            }
            val result = transferManager.createShareableExport(items, format)
            result.onSuccess { artifact ->
                _uiState.update {
                    it.copy(
                        isExporting = false,
                        lastExportArtifact = artifact,
                        statusMessage = "Ready to share ${artifact.fileName}"
                    )
                }
                val uri = artifact.shareUri
                if (uri != null) {
                    onReadyToShare(uri, artifact.mimeType, "Share ${format.displayName}")
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isExporting = false,
                        errorMessage = err.localizedMessage ?: "Unable to prepare export."
                    )
                }
            }
        }
    }

    class Factory(
        private val historyRepository: HistoryRepository,
        private val transferManager: QrDataTransferManager,
        private val userPreferencesRepository: UserPreferencesRepository,
        private val googleSheetsGateway: GoogleSheetsGateway,
        private val notificationEventHandler: NotificationEventHandler? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ImportExportViewModel(
                historyRepository = historyRepository,
                transferManager = transferManager,
                userPreferencesRepository = userPreferencesRepository,
                googleSheetsGateway = googleSheetsGateway,
                notificationEventHandler = notificationEventHandler
            ) as T
        }
    }
}
