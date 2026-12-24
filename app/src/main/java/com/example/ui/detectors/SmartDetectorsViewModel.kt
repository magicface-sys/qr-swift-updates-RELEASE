package com.example.ui.detectors

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.sku.BinItemKind
import com.example.data.sku.SkuCategory
import com.example.data.sku.SkuItemView
import com.example.data.sku.SkuLookupRepository
import com.example.data.sku.SkuLookupResult
import com.example.domain.product.MlKitProductAnalyzer
import com.example.domain.sku.DetectorMode
import com.example.domain.sku.ExtractedCandidates
import com.example.domain.sku.OcrCandidateExtractor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Fields of the add/edit item form. */
data class ItemEditorState(
    val sku: String = "",
    val name: String = "",
    val group: String = "",
    val brand: String = "",
    val eans: String = "",
    val mrp: String = "",
    val category: String = SkuCategory.FRUIT_VEG,
    val skuLocked: Boolean = false,
    val error: String? = null
)

data class DetectorsUiState(
    val mode: DetectorMode = DetectorMode.FRUIT_VEG,
    val query: String = "",
    val isBusy: Boolean = false,
    val busyLabel: String? = null,
    val result: SkuLookupResult? = null,
    /** The product shown in the detail sheet. */
    val selected: SkuItemView? = null,
    /** What the last photo or share contained, so the user can tap another candidate. */
    val detected: ExtractedCandidates? = null,
    val routeReason: String? = null,
    /** The bin the user is currently working in; scanned items can be put into it with one tap. */
    val activeBin: String? = null,
    val editor: ItemEditorState? = null,
    val message: String? = null
)

class SmartDetectorsViewModel(
    private val repository: SkuLookupRepository,
    private val analyzer: MlKitProductAnalyzer
) : ViewModel() {

    private val _state = MutableStateFlow(DetectorsUiState())
    val state: StateFlow<DetectorsUiState> = _state.asStateFlow()

    private var job: Job? = null

    fun setMode(mode: DetectorMode) = _state.update {
        if (it.mode == mode) it else it.copy(mode = mode, result = null, selected = null, detected = null, routeReason = null)
    }

    fun onQueryChange(text: String) = _state.update { it.copy(query = text.take(SkuLookupRepository.MAX_QUERY)) }

    fun search() = runLookup(_state.value.query, clearDetected = true)

    /** Tap on a detected code or name chip. */
    fun searchFor(text: String) {
        _state.update { it.copy(query = text) }
        runLookup(text, clearDetected = false)
    }

    /** Text or a link shared into the app from another app. */
    fun onSharedText(shared: String) {
        val q = OcrCandidateExtractor.queryFromSharedText(shared)
        if (q.isBlank()) {
            _state.update { it.copy(message = "Nothing to look up in the shared text.") }
            return
        }
        _state.update { it.copy(query = q, routeReason = "Shared into QR Swift") }
        runLookup(q, clearDetected = true)
    }

    /** A photo, a screenshot or a camera picture. Everything is read on the phone. */
    fun analyzeImage(context: Context, uri: Uri) {
        job?.cancel()
        val mode = _state.value.mode
        job = viewModelScope.launch {
            _state.update { it.copy(isBusy = true, busyLabel = "Reading the image...", result = null, selected = null) }
            try {
                val bitmap = analyzer.decodeGalleryBitmap(context, uri, maxDimension = 2400)
                if (bitmap == null) {
                    _state.update { it.copy(isBusy = false, busyLabel = null, message = "Could not read this image.") }
                    return@launch
                }
                val extraction = try {
                    analyzer.analyzeBitmap(bitmap)
                } finally {
                    if (!bitmap.isRecycled) bitmap.recycle()
                }
                val found = OcrCandidateExtractor.extract(
                    text = extraction.combinedOcrText,
                    scannedBarcodes = extraction.barcodes.filter { it.isProductCode }.map { it.rawValue }
                )
                val route = OcrCandidateExtractor.route(mode, found)
                if (route == null) {
                    _state.update {
                        it.copy(
                            isBusy = false, busyLabel = null, detected = found, routeReason = null,
                            message = "No SKU, barcode, bin or product name found. Try a closer, sharper photo."
                        )
                    }
                    return@launch
                }
                _state.update {
                    it.copy(
                        query = route.query, detected = found, routeReason = route.reason,
                        busyLabel = "Looking up ${route.query}..."
                    )
                }
                val result = repository.lookup(route.query, mode)
                applyResult(result)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(isBusy = false, busyLabel = null, message = "Could not read this image.") }
            }
        }
    }

    private fun runLookup(raw: String, clearDetected: Boolean) {
        job?.cancel()
        val mode = _state.value.mode
        job = viewModelScope.launch {
            _state.update {
                it.copy(
                    isBusy = true, busyLabel = "Searching...", result = null, selected = null,
                    detected = if (clearDetected) null else it.detected,
                    routeReason = if (clearDetected && it.routeReason != "Shared into QR Swift") null else it.routeReason
                )
            }
            try {
                applyResult(repository.lookup(raw, mode))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(isBusy = false, busyLabel = null, message = "Lookup failed. Please try again.") }
            }
        }
    }

    private fun applyResult(result: SkuLookupResult) = _state.update {
        it.copy(
            isBusy = false,
            busyLabel = null,
            result = result,
            selected = (result as? SkuLookupResult.Found)?.item,
            activeBin = (result as? SkuLookupResult.BinContents)?.binCode ?: it.activeBin
        )
    }

    fun selectItem(item: SkuItemView) = _state.update { it.copy(selected = item) }
    fun dismissSelected() = _state.update { it.copy(selected = null) }
    fun clearActiveBin() = _state.update { it.copy(activeBin = null) }
    fun consumeMessage() = _state.update { it.copy(message = null) }

    // ---- bins ----

    fun putSelectedInBin(binCode: String) {
        val item = _state.value.selected ?: return
        val code = binCode.trim().uppercase().replace(Regex("\\s*-\\s*"), "-")
        if (!SkuLookupRepository.BIN_CODE.matches(code)) {
            _state.update { it.copy(message = "Bin codes look like Z-16-A-15.") }
            return
        }
        viewModelScope.launch {
            repository.assignToBin(code, item.keyKind, item.key, item.name)
            _state.update { it.copy(selected = it.selected?.let { s -> s.copy(bins = (s.bins + code).distinct()) },
                activeBin = code, message = "Saved to bin $code.") }
            refreshBinIfShown(code)
        }
    }

    fun putContainersInBin(binCode: String, containerIds: List<String>) {
        if (containerIds.isEmpty()) return
        viewModelScope.launch {
            containerIds.forEach { repository.assignToBin(binCode, BinItemKind.CONTAINER, it, null) }
            _state.update { it.copy(activeBin = binCode, message = "${containerIds.size} containers saved to bin $binCode.") }
            refreshBinIfShown(binCode)
        }
    }

    fun removeFromBin(binCode: String, kind: String, key: String) {
        viewModelScope.launch {
            repository.removeFromBin(binCode, kind, key)
            refreshBinIfShown(binCode)
        }
    }

    private suspend fun refreshBinIfShown(binCode: String) {
        val shown = (_state.value.result as? SkuLookupResult.BinContents)?.binCode
        if (shown == binCode) applyResult(repository.lookupBin(binCode))
    }

    // ---- add / edit ----

    fun openEditor(prefillQuery: String? = null) {
        val q = prefillQuery?.trim().orEmpty()
        val digits = q.all { it.isDigit() } && q.length >= 4
        val mode = _state.value.mode
        _state.update {
            it.copy(
                editor = ItemEditorState(
                    sku = if (digits) q else "",
                    name = if (digits) "" else q,
                    category = if (mode == DetectorMode.FMCG) SkuCategory.FMCG else SkuCategory.FRUIT_VEG
                )
            )
        }
    }

    fun editSelected() {
        val s = _state.value.selected ?: return
        if (s.keyKind != BinItemKind.SKU) {
            _state.update { it.copy(message = "Only SKU items can be edited here. EAN products are edited in Product Finder.") }
            return
        }
        _state.update {
            it.copy(
                selected = null,
                editor = ItemEditorState(
                    sku = s.key, name = s.name, group = s.stackingGroup.orEmpty(), brand = s.brand.orEmpty(),
                    eans = s.relatedEans.joinToString(", "), mrp = s.mrp.orEmpty(),
                    category = s.category ?: SkuCategory.FRUIT_VEG, skuLocked = true
                )
            )
        }
    }

    fun updateEditor(transform: (ItemEditorState) -> ItemEditorState) =
        _state.update { s -> s.editor?.let { s.copy(editor = transform(it).copy(error = null)) } ?: s }

    fun dismissEditor() = _state.update { it.copy(editor = null) }

    fun saveEditor() {
        val e = _state.value.editor ?: return
        viewModelScope.launch {
            val eans = e.eans.split(',', ';', '\n', ' ').map { it.trim() }.filter { it.isNotEmpty() }
            val error = repository.saveItem(
                sku = e.sku, name = e.name, category = e.category, stackingGroup = e.group,
                brand = e.brand, relatedEans = eans, mrp = e.mrp
            )
            if (error != null) {
                _state.update { it.copy(editor = e.copy(error = error)) }
            } else {
                _state.update { it.copy(editor = null, message = "Saved. It now works offline.") }
                runLookup(e.sku.trim(), clearDetected = false)
            }
        }
    }

    class Factory(
        private val repository: SkuLookupRepository,
        private val analyzer: MlKitProductAnalyzer
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = SmartDetectorsViewModel(repository, analyzer) as T
    }
}
