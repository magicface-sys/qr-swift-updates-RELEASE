package com.example.ui.generator

import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.HistoryRepository
import com.example.data.local.HistorySource
import com.example.data.notifications.NotificationEventHandler
import com.example.domain.qr.QrCodeEngine
import com.example.domain.qr.QrContentClassifier
import com.example.domain.qr.QrContentType
import com.example.domain.qr.QrErrorCorrection
import com.example.domain.qr.QrExportManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class GeneratorMode(val label: String) {
    TEXT("Text to QR"),
    URL("URL to QR")
}

data class GeneratorUiState(
    val mode: GeneratorMode = GeneratorMode.TEXT,
    val inputText: String = "",
    val errorCorrection: QrErrorCorrection = QrErrorCorrection.MEDIUM,
    val qrBitmap: Bitmap? = null,
    val contentType: QrContentType = QrContentType.TEXT,
    val utf8ByteCount: Int = 0,
    val maxUtf8Bytes: Int = QrContentClassifier.MAX_QR_UTF8_BYTES,
    val isGenerating: Boolean = false,
    val isExporting: Boolean = false,
    val urlHintWarning: String? = null,
    val errorMessage: String? = null,
    val snackbarMessage: String? = null,
    val pendingShareUri: Uri? = null
)

class GeneratorViewModel(
    private val qrEngine: QrCodeEngine,
    private val exportManager: QrExportManager,
    private val historyRepository: HistoryRepository,
    private val notificationEventHandler: NotificationEventHandler? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(GeneratorUiState())
    val uiState: StateFlow<GeneratorUiState> = _uiState.asStateFlow()

    private var generateJob: Job? = null

    fun setMode(mode: GeneratorMode) {
        _uiState.update { state ->
            state.copy(
                mode = mode,
                urlHintWarning = computeUrlHint(mode, state.inputText)
            )
        }
    }

    fun onInputChanged(newText: String) {
        val bytes = QrContentClassifier.utf8ByteLength(newText)
        val classification = QrContentClassifier.classify(newText)
        val mode = _uiState.value.mode

        _uiState.update { state ->
            state.copy(
                inputText = newText,
                utf8ByteCount = bytes,
                contentType = classification.type,
                urlHintWarning = computeUrlHint(mode, newText),
                errorMessage = if (bytes > QrContentClassifier.MAX_QR_UTF8_BYTES) {
                    "Content exceeds the ${QrContentClassifier.MAX_QR_UTF8_BYTES}-byte QR limit ($bytes bytes)."
                } else {
                    null
                }
            )
        }
        scheduleQrGeneration(newText, _uiState.value.errorCorrection)
    }

    fun insertUrlToken(token: String) {
        val current = _uiState.value.inputText
        val updated = when {
            token == "https://" && !current.startsWith("http://", ignoreCase = true) &&
                !current.startsWith("https://", ignoreCase = true) -> "https://$current"
            else -> "$current$token"
        }
        onInputChanged(updated)
    }

    fun onErrorCorrectionChanged(level: QrErrorCorrection) {
        _uiState.update { it.copy(errorCorrection = level) }
        val text = _uiState.value.inputText
        if (text.isNotEmpty()) {
            scheduleQrGeneration(text, level, debounceMs = 0L)
        }
    }

    fun clearInput() {
        generateJob?.cancel()
        _uiState.update {
            it.copy(
                inputText = "",
                qrBitmap = null,
                utf8ByteCount = 0,
                contentType = QrContentType.TEXT,
                urlHintWarning = null,
                isGenerating = false,
                errorMessage = null
            )
        }
    }

    fun loadExternalContent(content: String) {
        val classification = QrContentClassifier.classify(content)
        val targetMode = if (classification.type == QrContentType.URL) GeneratorMode.URL else GeneratorMode.TEXT
        _uiState.update { it.copy(mode = targetMode) }
        onInputChanged(content)
    }

    private fun computeUrlHint(mode: GeneratorMode, text: String): String? {
        if (mode != GeneratorMode.URL || text.isBlank()) return null
        val trimmed = text.trim()
        val lower = trimmed.lowercase()
        return when {
            trimmed.contains(" ") || trimmed.contains("\n") ->
                "Tip: URLs should not contain spaces or line breaks."
            !lower.startsWith("https://") && !lower.startsWith("http://") ->
                "Tip: Add https:// so phones recognize this as a web link."
            else -> null
        }
    }

    private fun scheduleQrGeneration(
        text: String,
        errorCorrection: QrErrorCorrection,
        debounceMs: Long = 160L
    ) {
        generateJob?.cancel()

        if (text.isEmpty()) {
            _uiState.update { it.copy(qrBitmap = null, isGenerating = false, errorMessage = null) }
            return
        }

        val bytes = QrContentClassifier.utf8ByteLength(text)
        if (bytes > QrContentClassifier.MAX_QR_UTF8_BYTES) {
            _uiState.update {
                it.copy(
                    qrBitmap = null,
                    isGenerating = false,
                    errorMessage = "Content is $bytes UTF-8 bytes (max ${QrContentClassifier.MAX_QR_UTF8_BYTES} bytes)."
                )
            }
            return
        }

        generateJob = viewModelScope.launch {
            if (debounceMs > 0L) delay(debounceMs)
            _uiState.update { it.copy(isGenerating = true, errorMessage = null) }

            val result = withContext(Dispatchers.Default) {
                qrEngine.generateQrBitmap(
                    content = text,
                    sizePx = 768,
                    errorCorrection = errorCorrection,
                    marginModules = 2
                )
            }

            result.onSuccess { bitmap ->
                _uiState.update {
                    it.copy(
                        qrBitmap = bitmap,
                        isGenerating = false,
                        errorMessage = null
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        qrBitmap = null,
                        isGenerating = false,
                        errorMessage = err.message ?: "Unable to generate QR code."
                    )
                }
            }
        }
    }

    fun savePngToGallery() {
        val current = _uiState.value
        val text = current.inputText
        if (text.isEmpty() || current.isExporting) return

        viewModelScope.launch {
            _uiState.update { it.copy(isExporting = true) }
            val highResBitmap = withContext(Dispatchers.Default) {
                qrEngine.generateQrBitmap(
                    content = text,
                    sizePx = 1024,
                    errorCorrection = current.errorCorrection,
                    marginModules = 2
                )
            }.getOrNull()

            if (highResBitmap == null) {
                _uiState.update {
                    it.copy(isExporting = false, snackbarMessage = "Could not render QR image.")
                }
                return@launch
            }

            val saveResult = try {
                exportManager.saveSinglePngToGallery(highResBitmap, text)
            } finally {
                if (!highResBitmap.isRecycled) highResBitmap.recycle()
            }

            saveResult.onSuccess { path ->
                runCatching {
                    historyRepository.saveEntry(content = text, source = HistorySource.GENERATED)
                }
                notificationEventHandler?.onQrCreatedOrSaved(current.mode.label, savedToGallery = true)
                _uiState.update {
                    it.copy(
                        isExporting = false,
                        snackbarMessage = "Saved PNG to $path"
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isExporting = false,
                        snackbarMessage = err.message ?: "Failed to save QR image."
                    )
                }
            }
        }
    }

    fun prepareSharePng() {
        val current = _uiState.value
        val text = current.inputText
        if (text.isEmpty() || current.isExporting) return

        viewModelScope.launch {
            _uiState.update { it.copy(isExporting = true) }
            val highResBitmap = withContext(Dispatchers.Default) {
                qrEngine.generateQrBitmap(
                    content = text,
                    sizePx = 1024,
                    errorCorrection = current.errorCorrection,
                    marginModules = 2
                )
            }.getOrNull()

            if (highResBitmap == null) {
                _uiState.update {
                    it.copy(isExporting = false, snackbarMessage = "Could not render QR image.")
                }
                return@launch
            }

            val uriResult = try {
                exportManager.createShareablePngUri(highResBitmap, text)
            } finally {
                if (!highResBitmap.isRecycled) highResBitmap.recycle()
            }

            uriResult.onSuccess { uri ->
                runCatching {
                    historyRepository.saveEntry(content = text, source = HistorySource.GENERATED)
                }
                _uiState.update {
                    it.copy(
                        isExporting = false,
                        pendingShareUri = uri
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isExporting = false,
                        snackbarMessage = err.message ?: "Failed to prepare share image."
                    )
                }
            }
        }
    }

    fun saveCurrentToHistory() {
        val current = _uiState.value
        val text = current.inputText
        if (text.isEmpty()) return
        viewModelScope.launch {
            runCatching {
                historyRepository.saveEntry(content = text, source = HistorySource.GENERATED)
            }.onSuccess {
                notificationEventHandler?.onQrCreatedOrSaved(current.mode.label, savedToGallery = false)
                _uiState.update { it.copy(snackbarMessage = "Saved to local history") }
            }
        }
    }

    fun consumeShareUri() {
        _uiState.update { it.copy(pendingShareUri = null) }
    }

    fun consumeSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    class Factory(
        private val qrEngine: QrCodeEngine,
        private val exportManager: QrExportManager,
        private val historyRepository: HistoryRepository,
        private val notificationEventHandler: NotificationEventHandler? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return GeneratorViewModel(
                qrEngine = qrEngine,
                exportManager = exportManager,
                historyRepository = historyRepository,
                notificationEventHandler = notificationEventHandler
            ) as T
        }
    }
}
