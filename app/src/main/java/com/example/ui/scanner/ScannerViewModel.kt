package com.example.ui.scanner

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.HistoryRepository
import com.example.data.local.HistorySource
import com.example.data.notifications.NotificationCategory
import com.example.data.notifications.NotificationRepository
import com.example.domain.qr.LinkRiskLevel
import com.example.domain.qr.LinkSafetyAnalyzer
import com.example.domain.qr.QrCodeEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ScannedResultModal(
    val content: String,
    val source: HistorySource,
    val scannedAtMillis: Long = System.currentTimeMillis()
)

data class ScannerUiState(
    val isFlashEnabled: Boolean = false,
    val hasFlashUnit: Boolean = false,
    val isDecodingGallery: Boolean = false,
    val activeResult: ScannedResultModal? = null,
    val lastDetectedContent: String? = null,
    val duplicateSuppressedNotice: Boolean = false,
    val snackbarMessage: String? = null
)

class ScannerViewModel(
    private val qrEngine: QrCodeEngine,
    private val historyRepository: HistoryRepository,
    private val notificationRepository: NotificationRepository? = null
) : ViewModel() {

    companion object {
        /** Prevents duplicate history inserts when camera lingers on the same QR code. */
        private const val DUPLICATE_COOLDOWN_MS = 3500L
        private const val MAX_GALLERY_DECODE_DIM = 1600
    }

    private val _uiState = MutableStateFlow(ScannerUiState())
    val uiState: StateFlow<ScannerUiState> = _uiState.asStateFlow()

    @Volatile
    private var lastScannedText: String? = null

    @Volatile
    private var lastScannedTimestamp: Long = 0L

    fun onFlashUnitAvailabilityChanged(available: Boolean) {
        _uiState.update { state ->
            state.copy(
                hasFlashUnit = available,
                isFlashEnabled = if (available) state.isFlashEnabled else false
            )
        }
    }

    fun toggleFlash() {
        _uiState.update { state ->
            if (!state.hasFlashUnit) state else state.copy(isFlashEnabled = !state.isFlashEnabled)
        }
    }

    fun setFlashOff() {
        _uiState.update { it.copy(isFlashEnabled = false) }
    }

    /**
     * Handles real-time camera detection with duplicate scan prevention.
     * Ignores frames while a result sheet is open or when identical content was scanned within cooldown.
     */
    fun onCameraQrDetected(rawText: String, nowMillis: Long = System.currentTimeMillis()) {
        val current = _uiState.value
        if (current.activeResult != null) return

        val isDuplicateWithinCooldown =
            lastScannedText == rawText && (nowMillis - lastScannedTimestamp) < DUPLICATE_COOLDOWN_MS

        if (isDuplicateWithinCooldown) {
            if (!current.duplicateSuppressedNotice) {
                _uiState.update { it.copy(duplicateSuppressedNotice = true) }
            }
            return
        }

        lastScannedText = rawText
        lastScannedTimestamp = nowMillis

        _uiState.update {
            it.copy(
                activeResult = ScannedResultModal(
                    content = rawText,
                    source = HistorySource.SCANNED_CAMERA,
                    scannedAtMillis = nowMillis
                ),
                lastDetectedContent = rawText,
                duplicateSuppressedNotice = false
            )
        }

        viewModelScope.launch {
            runCatching {
                historyRepository.saveEntry(
                    content = rawText,
                    source = HistorySource.SCANNED_CAMERA,
                    timestamp = nowMillis
                )
            }
        }
        notifyIfRiskyLink(rawText)
    }

    /** Raises a Security alert when a freshly scanned link looks risky. Never touches the network. */
    private fun notifyIfRiskyLink(content: String) {
        val repo = notificationRepository ?: return
        val trimmed = content.trim()
        if (!trimmed.startsWith("http://", ignoreCase = true) &&
            !trimmed.startsWith("https://", ignoreCase = true)
        ) return
        val report = runCatching { LinkSafetyAnalyzer.analyze(trimmed) }.getOrNull() ?: return
        if (report.level == LinkRiskLevel.LOW) return
        val host = report.host ?: "a link"
        val reason = report.reasons.firstOrNull()?.message.orEmpty()
        repo.notify(
            NotificationCategory.SECURITY,
            if (report.level == LinkRiskLevel.HIGH) "High-risk link scanned" else "Suspicious link scanned",
            "$host: $reason Review it carefully before opening."
        )
    }

    fun reopenLastDetected() {
        val last = _uiState.value.lastDetectedContent ?: return
        _uiState.update {
            it.copy(
                activeResult = ScannedResultModal(
                    content = last,
                    source = HistorySource.SCANNED_CAMERA
                ),
                duplicateSuppressedNotice = false
            )
        }
    }

    fun dismissResult() {
        _uiState.update { it.copy(activeResult = null) }
    }

    /**
     * Decodes a QR code from a zero-permission Photo Picker URI safely off the main thread,
     * downsampling large images to avoid OOM and closing all streams/bitmaps properly.
     */
    fun decodeGalleryImage(context: Context, uri: Uri) {
        if (_uiState.value.isDecodingGallery) return

        viewModelScope.launch {
            _uiState.update { it.copy(isDecodingGallery = true) }

            val decodeResult = withContext(Dispatchers.IO) {
                val bitmap = loadSampledBitmap(context, uri, MAX_GALLERY_DECODE_DIM)
                    ?: return@withContext Result.failure<String>(
                        IllegalArgumentException("Unable to read the selected image.")
                    )
                try {
                    qrEngine.decodeFromBitmap(bitmap)
                } finally {
                    if (!bitmap.isRecycled) bitmap.recycle()
                }
            }

            decodeResult.onSuccess { decodedText ->
                val now = System.currentTimeMillis()
                lastScannedText = decodedText
                lastScannedTimestamp = now

                _uiState.update {
                    it.copy(
                        isDecodingGallery = false,
                        activeResult = ScannedResultModal(
                            content = decodedText,
                            source = HistorySource.SCANNED_GALLERY,
                            scannedAtMillis = now
                        ),
                        lastDetectedContent = decodedText,
                        duplicateSuppressedNotice = false
                    )
                }

                runCatching {
                    historyRepository.saveEntry(
                        content = decodedText,
                        source = HistorySource.SCANNED_GALLERY,
                        timestamp = now
                    )
                }
                notifyIfRiskyLink(decodedText)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isDecodingGallery = false,
                        snackbarMessage = err.message ?: "No QR code detected in the selected image."
                    )
                }
            }
        }
    }

    fun consumeSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    private fun loadSampledBitmap(context: Context, uri: Uri, maxDim: Int): Bitmap? {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        } ?: return null

        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sampleSize = 1
        while (bounds.outWidth / sampleSize > maxDim || bounds.outHeight / sampleSize > maxDim) {
            sampleSize *= 2
        }

        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOptions)
        }
    }

    class Factory(
        private val qrEngine: QrCodeEngine,
        private val historyRepository: HistoryRepository,
        private val notificationRepository: NotificationRepository? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ScannerViewModel(qrEngine, historyRepository, notificationRepository) as T
        }
    }
}
