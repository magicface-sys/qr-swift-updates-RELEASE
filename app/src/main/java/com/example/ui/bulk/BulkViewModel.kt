package com.example.ui.bulk

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.LruCache
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.UserPreferencesRepository
import com.example.data.notifications.NotificationEventHandler
import com.example.domain.qr.BulkEntry
import com.example.domain.qr.BulkEntryError
import com.example.domain.qr.BulkInputParser
import com.example.domain.qr.ExportProgress
import com.example.domain.qr.QrCodeEngine
import com.example.domain.qr.QrErrorCorrection
import com.example.domain.qr.QrExportManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class BulkTab {
    INPUT,
    RESULTS
}

data class PendingShareArtifact(
    val uri: Uri,
    val mimeType: String,
    val title: String
)

data class BulkUiState(
    val activeTab: BulkTab = BulkTab.INPUT,
    val rawInput: String = "",
    val skipDuplicates: Boolean = true,
    val importedFileName: String? = null,
    val entries: List<BulkEntry> = emptyList(),
    val duplicateCount: Int = 0,
    val errors: List<BulkEntryError> = emptyList(),
    val isProcessing: Boolean = false,
    val progress: ExportProgress? = null,
    val selectedPreviewEntry: BulkEntry? = null,
    val selectedPreviewBitmap: Bitmap? = null,
    val isLoadingPreview: Boolean = false,
    val snackbarMessage: String? = null,
    val pendingShare: PendingShareArtifact? = null
)

class BulkViewModel(
    private val qrEngine: QrCodeEngine,
    private val exportManager: QrExportManager,
    private val preferencesRepository: UserPreferencesRepository,
    private val notificationEventHandler: NotificationEventHandler? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(BulkUiState())
    val uiState: StateFlow<BulkUiState> = _uiState.asStateFlow()

    /**
     * Bounded LruCache of compact 160px thumbnails so scrolling 500+ entries stays smooth
     * without holding hundreds of full-size bitmaps in RAM.
     */
    private val thumbnailCache = object : LruCache<String, Bitmap>(32) {
        override fun sizeOf(key: String, value: Bitmap): Int = 1
    }

    private var activeOperationJob: Job? = null
    private var previewJob: Job? = null

    init {
        viewModelScope.launch {
            preferencesRepository.skipBulkDuplicates.collect { skip ->
                _uiState.update { it.copy(skipDuplicates = skip) }
            }
        }
    }

    fun selectTab(tab: BulkTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun onRawInputChanged(text: String) {
        _uiState.update { it.copy(rawInput = text, importedFileName = null) }
    }

    fun setSkipDuplicates(skip: Boolean) {
        _uiState.update { it.copy(skipDuplicates = skip) }
        viewModelScope.launch {
            preferencesRepository.setSkipBulkDuplicates(skip)
        }
    }

    fun clearAll() {
        cancelActiveOperation()
        thumbnailCache.evictAll()
        _uiState.update {
            it.copy(
                rawInput = "",
                importedFileName = null,
                entries = emptyList(),
                duplicateCount = 0,
                errors = emptyList(),
                progress = null,
                selectedPreviewEntry = null,
                selectedPreviewBitmap = null,
                activeTab = BulkTab.INPUT
            )
        }
    }

    fun cancelActiveOperation() {
        val job = activeOperationJob
        if (job != null && job.isActive) {
            job.cancel()
            activeOperationJob = null
            _uiState.update {
                it.copy(
                    isProcessing = false,
                    progress = null,
                    snackbarMessage = "Operation cancelled"
                )
            }
        }
    }

    /**
     * Validates and generates a batch from line-by-line manual text input.
     */
    fun generateFromManualInput() {
        val input = _uiState.value.rawInput
        if (input.isBlank()) {
            _uiState.update { it.copy(snackbarMessage = "Enter at least one line or import a file.") }
            return
        }
        runBatchPreparation(sourceLabel = "Manual lines") { skipDuplicates ->
            BulkInputParser.parseLines(input, skipDuplicates = skipDuplicates)
        }
    }

    /**
     * Imports and validates a .txt or .csv file securely using bounded UTF-8 reading.
     */
    fun importFromUri(context: Context, uri: Uri, isCsv: Boolean) {
        if (_uiState.value.isProcessing) return

        activeOperationJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isProcessing = true,
                    progress = ExportProgress(0, 1, if (isCsv) "Reading CSV file…" else "Reading TXT file…")
                )
            }

            try {
                val readResult = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        BulkInputParser.readBoundedUtf8(stream)
                    } ?: Result.failure(IllegalArgumentException("Unable to open selected file."))
                }

                val fileText = readResult.getOrElse { err ->
                    _uiState.update {
                        it.copy(
                            isProcessing = false,
                            progress = null,
                            snackbarMessage = err.message ?: "File import failed."
                        )
                    }
                    return@launch
                }

                val displayFileName = uri.lastPathSegment?.substringAfterLast('/') ?: if (isCsv) "import.csv" else "import.txt"
                _uiState.update {
                    it.copy(
                        rawInput = fileText.take(250_000),
                        importedFileName = displayFileName
                    )
                }

                executeBatchValidation(
                    parseAction = { skip ->
                        if (isCsv) {
                            BulkInputParser.parseCsv(fileText, skipDuplicates = skip)
                        } else {
                            BulkInputParser.parseLines(fileText, skipDuplicates = skip)
                        }
                    },
                    sourceLabel = displayFileName
                )
            } catch (_: CancellationException) {
                _uiState.update { it.copy(isProcessing = false, progress = null) }
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        progress = null,
                        snackbarMessage = t.message ?: "Import failed."
                    )
                }
            }
        }
    }

    private fun runBatchPreparation(
        sourceLabel: String,
        parseAction: (Boolean) -> com.example.domain.qr.BulkParseResult
    ) {
        if (_uiState.value.isProcessing) return
        activeOperationJob = viewModelScope.launch {
            try {
                executeBatchValidation(parseAction, sourceLabel)
            } catch (_: CancellationException) {
                _uiState.update { it.copy(isProcessing = false, progress = null) }
            }
        }
    }

    private suspend fun executeBatchValidation(
        parseAction: (Boolean) -> com.example.domain.qr.BulkParseResult,
        sourceLabel: String
    ) {
        val skipDuplicates = _uiState.value.skipDuplicates
        thumbnailCache.evictAll()

        _uiState.update {
            it.copy(
                isProcessing = true,
                progress = ExportProgress(0, 1, "Parsing $sourceLabel…")
            )
        }

        val parsed = withContext(Dispatchers.Default) {
            parseAction(skipDuplicates)
        }

        if (parsed.entries.isEmpty()) {
            _uiState.update {
                it.copy(
                    isProcessing = false,
                    progress = null,
                    entries = emptyList(),
                    duplicateCount = parsed.duplicateCount,
                    errors = parsed.errors,
                    snackbarMessage = if (parsed.errors.isNotEmpty()) {
                        "No valid entries found (${parsed.errors.size} errors)."
                    } else {
                        "No non-empty entries found."
                    }
                )
            }
            return
        }

        // Validate QR encodability in memory-safe batches of 25 with progress updates & cancellation
        val validEntries = mutableListOf<BulkEntry>()
        val runtimeErrors = parsed.errors.toMutableList()
        val total = parsed.entries.size
        var processed = 0

        withContext(Dispatchers.Default) {
            parsed.entries.chunked(25).forEach { batch ->
                for (entry in batch) {
                    currentCoroutineContext().ensureActive()
                    val check = qrEngine.generateQrBitmap(
                        content = entry.content,
                        sizePx = 160,
                        errorCorrection = QrErrorCorrection.MEDIUM,
                        marginModules = 1
                    )
                    val bmp = check.getOrNull()
                    if (bmp != null) {
                        val reindexed = entry.copy(index = validEntries.size + 1)
                        validEntries.add(reindexed)
                        // Seed thumbnail cache for first 24 visible items, recycle the rest immediately
                        if (validEntries.size <= 24) {
                            thumbnailCache.put(reindexed.content, bmp)
                        } else if (!bmp.isRecycled) {
                            bmp.recycle()
                        }
                    } else {
                        runtimeErrors.add(
                            BulkEntryError(
                                lineNumber = entry.index,
                                preview = entry.label,
                                reason = check.exceptionOrNull()?.message ?: "QR encoding error"
                            )
                        )
                    }
                    processed++
                }
                _uiState.update {
                    it.copy(
                        progress = ExportProgress(
                            completed = processed,
                            total = total,
                            message = "Generated $processed / $total QR codes"
                        )
                    )
                }
            }
        }

        if (validEntries.isNotEmpty()) {
            notificationEventHandler?.onBulkQrGenerated(validEntries.size)
        }

        _uiState.update {
            it.copy(
                isProcessing = false,
                progress = null,
                entries = validEntries,
                duplicateCount = parsed.duplicateCount,
                errors = runtimeErrors,
                activeTab = BulkTab.RESULTS,
                snackbarMessage = "Ready: ${validEntries.size} QR codes" +
                    if (parsed.duplicateCount > 0) " (${parsed.duplicateCount} duplicates detected)" else ""
            )
        }
    }

    /**
     * Loads or generates a compact 160px thumbnail for visible rows in LazyColumn using bounded LruCache.
     */
    suspend fun getOrCreateThumbnail(content: String): Bitmap? {
        thumbnailCache.get(content)?.let { cached ->
            if (!cached.isRecycled) return cached
        }
        return withContext(Dispatchers.Default) {
            qrEngine.generateQrBitmap(
                content = content,
                sizePx = 160,
                errorCorrection = QrErrorCorrection.MEDIUM,
                marginModules = 1
            ).getOrNull()?.also { bmp ->
                thumbnailCache.put(content, bmp)
            }
        }
    }

    fun openEntryPreview(entry: BulkEntry) {
        previewJob?.cancel()
        _uiState.update {
            it.copy(
                selectedPreviewEntry = entry,
                selectedPreviewBitmap = null,
                isLoadingPreview = true
            )
        }
        previewJob = viewModelScope.launch {
            val bmp = withContext(Dispatchers.Default) {
                qrEngine.generateQrBitmap(
                    content = entry.content,
                    sizePx = 640,
                    errorCorrection = QrErrorCorrection.MEDIUM,
                    marginModules = 2
                ).getOrNull()
            }
            _uiState.update {
                it.copy(
                    selectedPreviewBitmap = bmp,
                    isLoadingPreview = false
                )
            }
        }
    }

    fun dismissEntryPreview() {
        previewJob?.cancel()
        _uiState.update {
            it.copy(
                selectedPreviewEntry = null,
                selectedPreviewBitmap = null,
                isLoadingPreview = false
            )
        }
    }

    fun saveIndividualPng(entry: BulkEntry) {
        viewModelScope.launch {
            val bmp = withContext(Dispatchers.Default) {
                qrEngine.generateQrBitmap(
                    content = entry.content,
                    sizePx = 1024,
                    errorCorrection = QrErrorCorrection.MEDIUM,
                    marginModules = 2
                ).getOrNull()
            }
            if (bmp == null) {
                _uiState.update { it.copy(snackbarMessage = "Unable to generate PNG for item #${entry.index}") }
                return@launch
            }
            val result = try {
                exportManager.saveSinglePngToGallery(bmp, "bulk_${entry.index}_${entry.label}")
            } finally {
                if (!bmp.isRecycled) bmp.recycle()
            }
            result.onSuccess { path ->
                notificationEventHandler?.onImageExported(1)
                _uiState.update { it.copy(snackbarMessage = "Saved #${entry.index} to $path") }
            }.onFailure { err ->
                _uiState.update { it.copy(snackbarMessage = err.message ?: "Failed to save PNG") }
            }
        }
    }

    fun shareIndividualPng(entry: BulkEntry) {
        viewModelScope.launch {
            val bmp = withContext(Dispatchers.Default) {
                qrEngine.generateQrBitmap(
                    content = entry.content,
                    sizePx = 1024,
                    errorCorrection = QrErrorCorrection.MEDIUM,
                    marginModules = 2
                ).getOrNull()
            } ?: return@launch

            val result = try {
                exportManager.createShareablePngUri(bmp, "bulk_${entry.index}_${entry.label}")
            } finally {
                if (!bmp.isRecycled) bmp.recycle()
            }

            result.onSuccess { uri ->
                _uiState.update {
                    it.copy(
                        pendingShare = PendingShareArtifact(
                            uri = uri,
                            mimeType = "image/png",
                            title = "Share QR #${entry.index}"
                        )
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(snackbarMessage = err.message ?: "Share failed") }
            }
        }
    }

    fun exportBulkZipToSaf(context: Context, destinationUri: Uri) {
        val entries = _uiState.value.entries
        if (entries.isEmpty() || _uiState.value.isProcessing) return

        activeOperationJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isProcessing = true,
                    progress = ExportProgress(0, entries.size, "Starting ZIP export…")
                )
            }
            try {
                val result = withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(destinationUri)?.use { out ->
                        exportManager.exportBulkZipToStream(
                            entries = entries,
                            outputStream = out,
                            onProgress = { progress ->
                                _uiState.update { it.copy(progress = progress) }
                            }
                        )
                    } ?: Result.failure(IllegalStateException("Could not open destination file."))
                }

                result.onSuccess { summary ->
                    notificationEventHandler?.onZipSaved(summary.exportedCount)
                    _uiState.update {
                        it.copy(
                            isProcessing = false,
                            progress = null,
                            snackbarMessage = "Saved ZIP with ${summary.exportedCount} QR PNGs"
                        )
                    }
                }.onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isProcessing = false,
                            progress = null,
                            snackbarMessage = err.message ?: "ZIP export failed"
                        )
                    }
                }
            } catch (_: CancellationException) {
                _uiState.update { it.copy(isProcessing = false, progress = null) }
            }
        }
    }

    fun shareBulkZip() {
        val entries = _uiState.value.entries
        if (entries.isEmpty() || _uiState.value.isProcessing) return

        activeOperationJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isProcessing = true,
                    progress = ExportProgress(0, entries.size, "Preparing ZIP archive…")
                )
            }
            try {
                val result = exportManager.exportBulkZipToCache(
                    entries = entries,
                    onProgress = { progress ->
                        _uiState.update { it.copy(progress = progress) }
                    }
                )
                result.onSuccess { summary ->
                    notificationEventHandler?.onZipSaved(summary.exportedCount)
                    _uiState.update {
                        it.copy(
                            isProcessing = false,
                            progress = null,
                            pendingShare = summary.shareUri?.let { uri ->
                                PendingShareArtifact(uri, "application/zip", "Share Bulk QR ZIP")
                            },
                            snackbarMessage = "Packed ${summary.exportedCount} QR codes into ZIP"
                        )
                    }
                }.onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isProcessing = false,
                            progress = null,
                            snackbarMessage = err.message ?: "ZIP export failed"
                        )
                    }
                }
            } catch (_: CancellationException) {
                _uiState.update { it.copy(isProcessing = false, progress = null) }
            }
        }
    }

    fun exportBulkPdfToSaf(context: Context, destinationUri: Uri) {
        val entries = _uiState.value.entries
        if (entries.isEmpty() || _uiState.value.isProcessing) return

        activeOperationJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isProcessing = true,
                    progress = ExportProgress(0, entries.size, "Starting PDF export…")
                )
            }
            try {
                val result = withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(destinationUri)?.use { out ->
                        exportManager.exportBulkPdfToStream(
                            entries = entries,
                            outputStream = out,
                            onProgress = { progress ->
                                _uiState.update { it.copy(progress = progress) }
                            }
                        )
                    } ?: Result.failure(IllegalStateException("Could not open destination PDF."))
                }

                result.onSuccess { summary ->
                    notificationEventHandler?.onPdfExported(summary.exportedCount)
                    _uiState.update {
                        it.copy(
                            isProcessing = false,
                            progress = null,
                            snackbarMessage = "Saved PDF sheet with ${summary.exportedCount} QR codes"
                        )
                    }
                }.onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isProcessing = false,
                            progress = null,
                            snackbarMessage = err.message ?: "PDF export failed"
                        )
                    }
                }
            } catch (_: CancellationException) {
                _uiState.update { it.copy(isProcessing = false, progress = null) }
            }
        }
    }

    fun shareBulkPdf() {
        val entries = _uiState.value.entries
        if (entries.isEmpty() || _uiState.value.isProcessing) return

        activeOperationJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isProcessing = true,
                    progress = ExportProgress(0, entries.size, "Rendering PDF sheets…")
                )
            }
            try {
                val result = exportManager.exportBulkPdfToCache(
                    entries = entries,
                    onProgress = { progress ->
                        _uiState.update { it.copy(progress = progress) }
                    }
                )
                result.onSuccess { summary ->
                    notificationEventHandler?.onPdfExported(summary.exportedCount)
                    _uiState.update {
                        it.copy(
                            isProcessing = false,
                            progress = null,
                            pendingShare = summary.shareUri?.let { uri ->
                                PendingShareArtifact(uri, "application/pdf", "Share Bulk QR PDF")
                            },
                            snackbarMessage = "Rendered ${summary.exportedCount} QR codes to PDF"
                        )
                    }
                }.onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isProcessing = false,
                            progress = null,
                            snackbarMessage = err.message ?: "PDF export failed"
                        )
                    }
                }
            } catch (_: CancellationException) {
                _uiState.update { it.copy(isProcessing = false, progress = null) }
            }
        }
    }

    fun consumePendingShare() {
        _uiState.update { it.copy(pendingShare = null) }
    }

    fun consumeSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    override fun onCleared() {
        super.onCleared()
        cancelActiveOperation()
        previewJob?.cancel()
        thumbnailCache.evictAll()
    }

    class Factory(
        private val qrEngine: QrCodeEngine,
        private val exportManager: QrExportManager,
        private val preferencesRepository: UserPreferencesRepository,
        private val notificationEventHandler: NotificationEventHandler? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return BulkViewModel(
                qrEngine = qrEngine,
                exportManager = exportManager,
                preferencesRepository = preferencesRepository,
                notificationEventHandler = notificationEventHandler
            ) as T
        }
    }
}
