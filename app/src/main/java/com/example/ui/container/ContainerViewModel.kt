package com.example.ui.container

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.domain.container.ContainerExporter
import com.example.domain.container.ContainerIdParser
import com.example.domain.container.ContainerParseResult
import com.example.domain.container.ContainerQrRenderer
import com.example.domain.container.ContainerQrStyle
import com.example.domain.container.ContainerTextRecognizer
import com.example.domain.qr.ExportProgress
import com.example.domain.qr.QrCodeEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ContainerUiState(
    val rawText: String = "",
    val parsed: ContainerParseResult = ContainerParseResult(emptyList(), emptyList(), 0, false),
    /** IDs the user removed from the detected list. */
    val excluded: Set<String> = emptySet(),
    val style: ContainerQrStyle = ContainerQrStyle(),
    val isScanning: Boolean = false,
    val scanProgress: String? = null,
    val isExporting: Boolean = false,
    val progress: ExportProgress? = null,
    val message: String? = null,
    val pendingShare: Uri? = null,
    /** True while the generated QR codes are shown as an in-app list (no download needed). */
    val showResults: Boolean = false
) {
    val ids: List<String> get() = parsed.ids.filterNot { it in excluded }
}

class ContainerViewModel(
    private val application: Application,
    qrEngine: QrCodeEngine
) : ViewModel() {

    private val renderer = ContainerQrRenderer(qrEngine)
    private val exporter = ContainerExporter(application, renderer)
    private val recognizer = ContainerTextRecognizer()

    private val _state = MutableStateFlow(ContainerUiState())
    val state: StateFlow<ContainerUiState> = _state.asStateFlow()

    private var job: Job? = null

    init {
        viewModelScope.launch { exporter.cleanupStale() }
    }

    fun onTextChanged(text: String) {
        _state.update { it.copy(rawText = text, parsed = ContainerIdParser.parse(text)) }
    }

    fun removeId(id: String) {
        _state.update { it.copy(excluded = it.excluded + id) }
    }

    fun openResults() {
        if (_state.value.ids.isEmpty()) {
            _state.update { it.copy(message = "Add at least one container ID first.") }
            return
        }
        _state.update { it.copy(showResults = true) }
    }

    fun closeResults() = _state.update { it.copy(showResults = false) }

    fun restoreRemoved() {
        _state.update { it.copy(excluded = emptySet()) }
    }

    fun clearAll() {
        job?.cancel()
        _state.update { ContainerUiState(style = it.style) }
    }

    fun updateStyle(transform: (ContainerQrStyle) -> ContainerQrStyle) {
        _state.update { it.copy(style = transform(it.style)) }
    }

    /** Reads one or more photos with on-device OCR and appends the recognised text. */
    fun scanImages(context: Context, uris: List<Uri>) {
        if (uris.isEmpty() || _state.value.isScanning) return
        job = viewModelScope.launch {
            _state.update { it.copy(isScanning = true) }
            var added = 0
            var failures = 0
            try {
                uris.forEachIndexed { index, uri ->
                    _state.update { it.copy(scanProgress = "Reading image ${index + 1} of ${uris.size}…") }
                    recognizer.recognize(context, uri)
                        .onSuccess { text ->
                            if (text.isNotBlank()) {
                                val merged = (_state.value.rawText.trimEnd() + "\n" + text).trim()
                                val before = _state.value.parsed.ids.size
                                onTextChanged(merged)
                                added += (_state.value.parsed.ids.size - before).coerceAtLeast(0)
                            }
                        }
                        .onFailure { failures++ }
                }
                val msg = when {
                    added > 0 -> "Found $added new container ID${if (added == 1) "" else "s"}. Please check them below."
                    failures == uris.size -> "Could not read the image. Try a sharper photo."
                    else -> "No new container IDs found in the image."
                }
                _state.update { it.copy(message = msg) }
            } catch (_: CancellationException) {
                // user cancelled
            } finally {
                _state.update { it.copy(isScanning = false, scanProgress = null) }
            }
        }
    }

    suspend fun renderPreview(id: String, style: ContainerQrStyle): Bitmap? = withContext(Dispatchers.Default) {
        renderer.render(id, style).getOrNull()
    }

    fun exportZipTo(context: Context, uri: Uri) = runExport("ZIP") { ids, style, progress ->
        withContext(Dispatchers.IO) {
            context.contentResolver.openOutputStream(uri)?.use { out -> exporter.writeZip(ids, style, out, progress) }
                ?: Result.failure(IllegalStateException("Could not open the destination file."))
        }.map { "Saved ZIP with ${it.exported} QR codes" }
    }

    fun exportPdfTo(context: Context, uri: Uri) = runExport("PDF") { ids, style, progress ->
        withContext(Dispatchers.IO) {
            context.contentResolver.openOutputStream(uri)?.use { out -> exporter.writePdf(ids, style, out, progress) }
                ?: Result.failure(IllegalStateException("Could not open the destination file."))
        }.map { "Saved PDF sheet with ${it.exported} QR codes" }
    }

    fun shareZip() = runExport("ZIP") { ids, style, progress ->
        exporter.zipToCache(ids, style, progress).map { result ->
            _state.update { it.copy(pendingShare = result.shareUri) }
            "Packed ${result.exported} QR codes"
        }
    }

    private fun runExport(
        label: String,
        block: suspend (List<String>, ContainerQrStyle, (ExportProgress) -> Unit) -> Result<String>
    ) {
        val snapshot = _state.value
        val ids = snapshot.ids
        if (ids.isEmpty() || snapshot.isExporting) {
            if (ids.isEmpty()) _state.update { it.copy(message = "Add at least one container ID first.") }
            return
        }
        job = viewModelScope.launch {
            _state.update { it.copy(isExporting = true, progress = ExportProgress(0, ids.size, "Starting $label export…")) }
            try {
                block(ids, snapshot.style) { p -> _state.update { it.copy(progress = p) } }
                    .onSuccess { msg -> _state.update { it.copy(message = msg) } }
                    .onFailure { e ->
                        val msg = if (e is CancellationException) "Export cancelled" else e.message ?: "$label export failed"
                        _state.update { it.copy(message = msg) }
                    }
            } catch (_: CancellationException) {
                _state.update { it.copy(message = "Export cancelled") }
            } finally {
                _state.update { it.copy(isExporting = false, progress = null) }
            }
        }
    }

    fun cancel() {
        job?.cancel()
    }

    fun consumeMessage() = _state.update { it.copy(message = null) }
    fun consumeShare() = _state.update { it.copy(pendingShare = null) }

    class Factory(
        private val application: Application,
        private val qrEngine: QrCodeEngine
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = ContainerViewModel(application, qrEngine) as T
    }
}
