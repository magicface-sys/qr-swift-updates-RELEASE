package com.example.ui.product

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.UserPreferencesRepository
import com.example.data.notifications.NotificationEventHandler
import com.example.data.product.ProductFinderRepository
import com.example.data.product.ProductLookupOutcome
import com.example.data.product.ProductMatchMapper
import com.example.data.product.UserProductInput
import com.example.domain.product.GoogleLensAvailability
import com.example.domain.product.GoogleLensLauncher
import com.example.domain.product.LocalScanExtraction
import com.example.domain.product.MlKitProductAnalyzer
import com.example.domain.product.ProductMatch
import com.example.domain.product.ProductSearchMode
import com.example.domain.product.VisualIdentificationSummary
import com.example.domain.product.barcode.BarcodeCheck
import com.example.domain.product.barcode.BarcodeValidator
import com.example.domain.product.barcode.ScanDeduplicator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val TAG = "ProductFinderVM"

enum class PendingConsentAction {
    VISUAL_SEARCH_ONLINE,
    HANDOFF_GOOGLE_LENS
}

sealed interface ProductSearchUiState {
    data object Idle : ProductSearchUiState
    data class Loading(val stageMessage: String) : ProductSearchUiState
    data class Success(
        val summary: VisualIdentificationSummary?,
        val matches: List<ProductMatch>,
        val sourceNote: String?,
        /** True when the answer came from this phone (works offline). */
        val fromCache: Boolean = false,
        /** When the saved copy was last updated, if it is a saved copy. */
        val cachedAt: Long? = null,
        val stale: Boolean = false
    ) : ProductSearchUiState
    data class Error(val message: String) : ProductSearchUiState
    /** A valid barcode that none of the free databases has. The person can add it themselves. */
    data class NotFound(val barcode: String, val formatLabel: String) : ProductSearchUiState
}

data class ProductFinderUiState(
    val activeMode: ProductSearchMode = ProductSearchMode.SCAN_TO_SELECT,
    val isCameraOpen: Boolean = false,
    val barcodeInput: String = "",
    val productNameInput: String = "",
    val capturedBitmap: Bitmap? = null,
    val capturedSourceLabel: String? = null,
    val isRunningLocalMlKit: Boolean = false,
    val localExtraction: LocalScanExtraction = LocalScanExtraction(),
    val editableDetectedQuery: String = "",
    val editableDetectedCode: String = "",
    val searchState: ProductSearchUiState = ProductSearchUiState.Idle,
    val selectedMatch: ProductMatch? = null,
    val hasUploadConsent: Boolean = false,
    val pendingConsentAction: PendingConsentAction? = null,
    val lensAvailability: GoogleLensAvailability = GoogleLensAvailability.UNAVAILABLE,
    /** Barcode being added by hand; non-null while the "Add product" form is open. */
    val manualEntryBarcode: String? = null,
    val isSavingManualEntry: Boolean = false,
    val snackbarMessage: String? = null,
    val refreshMode: com.example.data.product.ProductRefreshMode = com.example.data.product.ProductRefreshMode.PERMANENT,
    val recentProducts: List<com.example.data.product.SavedProductItem> = emptyList(),
    val savedProducts: List<com.example.data.product.SavedProductItem> = emptyList()
)

class ProductFinderViewModel(
    private val repository: ProductFinderRepository,
    private val mlKitAnalyzer: MlKitProductAnalyzer,
    private val preferencesRepository: UserPreferencesRepository,
    private val notificationEventHandler: NotificationEventHandler? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(ProductFinderUiState())
    val uiState: StateFlow<ProductFinderUiState> = _uiState.asStateFlow()

    private var activeSearchJob: Job? = null
    private val scanDeduplicator = ScanDeduplicator()

    /** What to run again when the person taps Refresh. */
    private sealed interface LastSearch {
        data class Barcode(val code: String) : LastSearch
        data class Name(val query: String, val code: String?) : LastSearch
    }
    private var lastSearch: LastSearch? = null

    init {
        viewModelScope.launch {
            preferencesRepository.productRefreshMode.collect { mode ->
                _uiState.update { it.copy(refreshMode = mode) }
            }
        }
        val memory = repository.memory
        if (memory != null) {
            viewModelScope.launch {
                memory.observeSaved().collect { rows ->
                    _uiState.update { it.copy(savedProducts = rows.map(::savedItem)) }
                }
            }
            viewModelScope.launch {
                memory.observeRecent().collect { rows ->
                    _uiState.update { it.copy(recentProducts = rows.map(::savedItem)) }
                }
            }
        }
        viewModelScope.launch {
            preferencesRepository.visualSearchUploadConsent.collect { granted ->
                _uiState.update { it.copy(hasUploadConsent = granted) }
            }
        }
    }

    fun refreshLensAvailability(context: Context) {
        val availability = GoogleLensLauncher.checkAvailability(context)
        _uiState.update { it.copy(lensAvailability = availability) }
    }

    fun selectMode(mode: ProductSearchMode) {
        _uiState.update { it.copy(activeMode = mode) }
    }

    fun openCameraCapture() {
        _uiState.update {
            it.copy(
                activeMode = ProductSearchMode.SCAN_TO_SELECT,
                isCameraOpen = true
            )
        }
    }

    fun closeCameraCapture() {
        _uiState.update { it.copy(isCameraOpen = false) }
    }

    fun onBarcodeInputChanged(value: String) {
        _uiState.update { it.copy(barcodeInput = value) }
    }

    fun onProductNameInputChanged(value: String) {
        _uiState.update { it.copy(productNameInput = value) }
    }

    fun onEditableDetectedQueryChanged(value: String) {
        _uiState.update { it.copy(editableDetectedQuery = value) }
    }

    fun onEditableDetectedCodeChanged(value: String) {
        _uiState.update { it.copy(editableDetectedCode = value) }
    }

    /**
     * Handles an in-memory photo captured by CameraX ImageCapture.
     * Runs strictly on-device ML Kit OCR & Barcode detection immediately with zero cloud upload.
     */
    fun onCameraImageCaptured(bitmap: Bitmap) {
        _uiState.update {
            it.copy(
                isCameraOpen = false,
                activeMode = ProductSearchMode.SCAN_TO_SELECT,
                capturedBitmap = bitmap,
                capturedSourceLabel = "Camera Capture",
                isRunningLocalMlKit = true,
                localExtraction = LocalScanExtraction(),
                editableDetectedQuery = "",
                editableDetectedCode = "",
                searchState = ProductSearchUiState.Idle
            )
        }
        runOnDeviceMlKitExtraction(bitmap)
    }

    /**
     * Handles an existing product photo selected via the zero-permission Android Photo Picker.
     */
    fun onGalleryPhotoSelected(context: Context, uri: Uri) {
        activeSearchJob?.cancel()
        _uiState.update {
            it.copy(
                isCameraOpen = false,
                activeMode = ProductSearchMode.SCAN_TO_SELECT,
                isRunningLocalMlKit = true,
                capturedSourceLabel = "Gallery Photo",
                localExtraction = LocalScanExtraction(),
                searchState = ProductSearchUiState.Idle
            )
        }

        viewModelScope.launch {
            val bitmap = mlKitAnalyzer.decodeGalleryBitmap(context, uri)
            if (bitmap == null) {
                _uiState.update {
                    it.copy(
                        isRunningLocalMlKit = false,
                        snackbarMessage = "Could not load the selected photo. Please try another image."
                    )
                }
                return@launch
            }
            _uiState.update { it.copy(capturedBitmap = bitmap) }
            runOnDeviceMlKitExtraction(bitmap)
        }
    }

    private fun runOnDeviceMlKitExtraction(bitmap: Bitmap) {
        viewModelScope.launch {
            val extraction = mlKitAnalyzer.analyzeBitmap(bitmap)
            _uiState.update { state ->
                state.copy(
                    isRunningLocalMlKit = false,
                    localExtraction = extraction,
                    editableDetectedQuery = extraction.inferredProductName,
                    editableDetectedCode = extraction.extractedCodeHint.orEmpty(),
                    snackbarMessage = when {
                        extraction.primaryBarcode != null ->
                            "Detected ${extraction.primaryBarcode.formatLabel}: ${extraction.primaryBarcode.rawValue}"
                        extraction.textBlocks.isNotEmpty() ->
                            "Detected ${extraction.textBlocks.size} text regions on-device. Edit or search below."
                        else ->
                            "Photo ready. Allow Visual Search to identify packaging visually."
                    }
                )
            }
        }
    }

    /**
     * Requests visual product search using the captured/gallery photo.
     * Enforces explicit user consent before uploading any photo to cloud visual recognition.
     */
    fun requestVisualSearchOnline() {
        val state = _uiState.value
        val bitmap = state.capturedBitmap
        if (bitmap == null) {
            _uiState.update { it.copy(snackbarMessage = "Capture or select a product photo first.") }
            return
        }
        if (!state.hasUploadConsent) {
            _uiState.update { it.copy(pendingConsentAction = PendingConsentAction.VISUAL_SEARCH_ONLINE) }
            return
        }
        executeVisualSearch(bitmap)
    }

    /**
     * Requests opening the captured/gallery image in external Google Lens (if installed).
     * Also enforces explicit user consent before sharing the ephemeral photo.
     */
    fun requestGoogleLensHandoff(context: Context) {
        val state = _uiState.value
        val bitmap = state.capturedBitmap
        if (bitmap == null) {
            _uiState.update { it.copy(snackbarMessage = "Capture or select a product photo first.") }
            return
        }
        if (!state.lensAvailability.isAvailable) {
            _uiState.update {
                it.copy(snackbarMessage = "Google Lens is not installed. Use built-in Visual Search below.")
            }
            return
        }
        if (!state.hasUploadConsent) {
            _uiState.update { it.copy(pendingConsentAction = PendingConsentAction.HANDOFF_GOOGLE_LENS) }
            return
        }
        executeGoogleLensHandoff(context, bitmap)
    }

    fun confirmUploadConsent(context: Context, rememberChoice: Boolean) {
        val action = _uiState.value.pendingConsentAction
        val bitmap = _uiState.value.capturedBitmap
        _uiState.update {
            it.copy(
                pendingConsentAction = null,
                hasUploadConsent = true
            )
        }
        if (rememberChoice) {
            viewModelScope.launch {
                preferencesRepository.setVisualSearchUploadConsent(true)
            }
        }
        if (bitmap != null) {
            when (action) {
                PendingConsentAction.VISUAL_SEARCH_ONLINE -> executeVisualSearch(bitmap)
                PendingConsentAction.HANDOFF_GOOGLE_LENS -> executeGoogleLensHandoff(context, bitmap)
                null -> Unit
            }
        }
    }

    fun declineUploadAndUseLocalTextOnly() {
        _uiState.update { it.copy(pendingConsentAction = null) }
        searchUsingExtractedTextOrCodeOnly()
    }

    fun dismissConsentDialog() {
        _uiState.update { it.copy(pendingConsentAction = null) }
    }

    fun revokeUploadConsent() {
        viewModelScope.launch {
            preferencesRepository.setVisualSearchUploadConsent(false)
            _uiState.update {
                it.copy(
                    hasUploadConsent = false,
                    snackbarMessage = "Visual search upload consent reset."
                )
            }
        }
    }

    /**
     * Searches online using ONLY the user-editable text or extracted barcode/EAN/SKU
     * without uploading the captured/gallery photo.
     */
    fun searchUsingExtractedTextOrCodeOnly() {
        val state = _uiState.value
        val code = state.editableDetectedCode.trim()
        val query = state.editableDetectedQuery.trim()
        when {
            query.isNotEmpty() -> runProductNameSearch(query, code.ifEmpty { null })
            code.isNotEmpty() -> runBarcodeLookup(code)
            else -> _uiState.update {
                it.copy(
                    snackbarMessage = "Enter or correct a product name/code, or allow Visual Search to analyze the image."
                )
            }
        }
    }

    /**
     * Way 1: Manual Barcode / EAN / UPC / GTIN / SKU Search.
     */
    fun searchByManualBarcode() {
        val code = _uiState.value.barcodeInput.trim()
        if (code.isEmpty()) {
            _uiState.update { it.copy(snackbarMessage = "Enter a barcode, EAN, UPC, GTIN, or SKU.") }
            return
        }
        runBarcodeLookup(code)
    }

    /**
     * Way 2: Manual Product Name Search.
     */
    fun searchByManualProductName() {
        val query = _uiState.value.productNameInput.trim()
        if (query.isEmpty()) {
            _uiState.update { it.copy(snackbarMessage = "Enter a product name, brand, or model.") }
            return
        }
        runProductNameSearch(query, extractedCode = null)
    }

    private fun savedItem(row: com.example.data.product.CachedProductEntity) = com.example.data.product.SavedProductItem(
        key = "m${row.id}",
        name = row.productName,
        brand = row.brand,
        code = row.ean ?: row.sku,
        imageModel = row.localImagePath ?: row.imageUrl,
        source = row.source,
        savedAt = row.lastUpdatedAt,
        memoryId = row.id
    )

    fun setRefreshMode(mode: com.example.data.product.ProductRefreshMode) {
        viewModelScope.launch { preferencesRepository.setProductRefreshMode(mode) }
    }

    /** Manual Refresh: asks the online catalogs again for the search on screen. A failed request keeps the saved copy. */
    fun refreshCurrentSearch() {
        when (val last = lastSearch) {
            is LastSearch.Barcode -> runBarcodeLookup(last.code, forceRefresh = true)
            is LastSearch.Name -> runProductNameSearch(last.query, last.code, forceRefresh = true)
            null -> _uiState.update { it.copy(snackbarMessage = "Search for a product first, then refresh it.") }
        }
    }

    /** Opens a saved product again straight from the phone. */
    fun openSavedProduct(item: com.example.data.product.SavedProductItem) {
        val query = item.name
        _uiState.update { it.copy(activeMode = ProductSearchMode.PRODUCT_NAME, productNameInput = query) }
        runProductNameSearch(query, item.code, forceRefresh = false)
    }

    fun deleteSavedProduct(item: com.example.data.product.SavedProductItem) {
        val id = item.memoryId ?: return
        viewModelScope.launch { repository.memory?.delete(id) }
    }

    /** Clear Product Cache: removes saved search results and downloaded images; products you typed in stay. */
    fun clearProductCache() {
        viewModelScope.launch {
            repository.memory?.clearCache()
            _uiState.update { it.copy(snackbarMessage = "Saved products cleared. Products you added yourself were kept.") }
        }
    }

    private fun runBarcodeLookup(code: String, forceRefresh: Boolean = false) {
        lastSearch = LastSearch.Barcode(code)
        // Ignore the same barcode arriving twice in a row (double tap, repeated detection).
        val key = (BarcodeValidator.check(code) as? BarcodeCheck.Valid)?.canonical ?: code.trim()
        val busy = _uiState.value.searchState is ProductSearchUiState.Loading
        if (!forceRefresh && !scanDeduplicator.accept(key, System.currentTimeMillis()) && busy) return

        activeSearchJob?.cancel()
        activeSearchJob = viewModelScope.launch {
            _uiState.update {
                it.copy(searchState = ProductSearchUiState.Loading("Looking up barcode ${code.trim()}…"))
            }
            try {
                val next: ProductSearchUiState = when (val outcome = repository.lookupBarcode(code, forceRefresh = forceRefresh)) {
                    is ProductLookupOutcome.Found -> {
                        notificationEventHandler?.onProductFinderCompleted(
                            matchCount = 1,
                            searchModeLabel = "Barcode lookup"
                        )
                        val result = ProductMatchMapper.toSearchResult(outcome)
                        ProductSearchUiState.Success(
                            summary = result.summary,
                            matches = result.matches,
                            sourceNote = result.sourceNote,
                            fromCache = outcome.fromCache,
                            cachedAt = outcome.product.lastFetchedAt,
                            stale = outcome.stale
                        )
                    }
                    is ProductLookupOutcome.NotFound ->
                        ProductSearchUiState.NotFound(outcome.barcode, outcome.symbology.label)
                    is ProductLookupOutcome.InvalidBarcode -> ProductSearchUiState.Error(outcome.reason)
                    is ProductLookupOutcome.Unavailable -> ProductSearchUiState.Error(outcome.message)
                }
                _uiState.update { it.copy(searchState = next) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Barcode lookup failed", e)
                _uiState.update {
                    it.copy(
                        searchState = ProductSearchUiState.Error(
                            e.localizedMessage ?: "Barcode lookup failed. Check your connection and try again."
                        )
                    )
                }
            }
        }
    }

    fun openManualEntry(barcode: String) {
        _uiState.update { it.copy(manualEntryBarcode = barcode) }
    }

    fun dismissManualEntry() {
        _uiState.update { it.copy(manualEntryBarcode = null, isSavingManualEntry = false) }
    }

    /** Saves a hand-typed product on this phone (Room) and shows it like any other result. */
    fun saveManualProduct(input: UserProductInput) {
        val barcode = _uiState.value.manualEntryBarcode ?: return
        if (_uiState.value.isSavingManualEntry) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSavingManualEntry = true) }
            repository.saveManualProduct(barcode, input)
                .onSuccess { product ->
                    val found = ProductLookupOutcome.Found(product, emptyList(), fromCache = true)
                    val result = ProductMatchMapper.toSearchResult(found)
                    _uiState.update {
                        it.copy(
                            manualEntryBarcode = null,
                            isSavingManualEntry = false,
                            searchState = ProductSearchUiState.Success(
                                summary = result.summary,
                                matches = result.matches,
                                sourceNote = result.sourceNote
                            ),
                            snackbarMessage = "Saved on this phone."
                        )
                    }
                }
                .onFailure { e ->
                    _uiState.update {
                        it.copy(
                            isSavingManualEntry = false,
                            snackbarMessage = e.message ?: "Could not save the product."
                        )
                    }
                }
        }
    }

    private fun runProductNameSearch(query: String, extractedCode: String?, forceRefresh: Boolean = false) {
        lastSearch = LastSearch.Name(query, extractedCode)
        activeSearchJob?.cancel()
        activeSearchJob = viewModelScope.launch {
            _uiState.update {
                it.copy(searchState = ProductSearchUiState.Loading("Searching for \"$query\"…"))
            }
            try {
                val result = repository.searchByProductName(query, extractedCode, forceRefresh)
                if (result.matches.isNotEmpty()) {
                    notificationEventHandler?.onProductFinderCompleted(
                        matchCount = result.matches.size,
                        searchModeLabel = "Product search"
                    )
                }
                _uiState.update {
                    it.copy(
                        searchState = ProductSearchUiState.Success(
                            summary = result.summary,
                            matches = result.matches,
                            sourceNote = result.sourceNote,
                            fromCache = result.fromCache,
                            cachedAt = result.cachedAt,
                            stale = result.stale
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Product name search failed", e)
                _uiState.update {
                    it.copy(
                        searchState = ProductSearchUiState.Error(
                            e.localizedMessage ?: "Product search failed. Check your connection and try again."
                        )
                    )
                }
            }
        }
    }

    private fun executeVisualSearch(bitmap: Bitmap) {
        val state = _uiState.value
        val editedQuery = state.editableDetectedQuery.trim().takeIf { it.isNotEmpty() }
        val editedCode = state.editableDetectedCode.trim().takeIf { it.isNotEmpty() }
        val extraction = if (editedCode != null && editedCode != state.localExtraction.extractedCodeHint) {
            state.localExtraction.copy(extractedCodeHint = editedCode)
        } else {
            state.localExtraction
        }

        activeSearchJob?.cancel()
        activeSearchJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    searchState = ProductSearchUiState.Loading(
                        "Analyzing product packaging, brand & matching online catalogs…"
                    )
                )
            }
            try {
                val result = repository.analyzeProductImage(
                    bitmap = bitmap,
                    localExtraction = extraction,
                    userEditedQuery = editedQuery
                )
                if (result.matches.isNotEmpty()) {
                    notificationEventHandler?.onProductFinderCompleted(
                        matchCount = result.matches.size,
                        searchModeLabel = "Visual search"
                    )
                }
                _uiState.update { current ->
                    val updatedQuery = current.editableDetectedQuery.ifBlank {
                        result.summary?.recommendedQuery.orEmpty()
                    }
                    val updatedCode = current.editableDetectedCode.ifBlank {
                        result.summary?.extractedCode.orEmpty()
                    }
                    current.copy(
                        editableDetectedQuery = updatedQuery,
                        editableDetectedCode = updatedCode,
                        searchState = ProductSearchUiState.Success(
                            summary = result.summary,
                            matches = result.matches,
                            sourceNote = result.sourceNote
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Visual product search failed", e)
                _uiState.update {
                    it.copy(
                        searchState = ProductSearchUiState.Error(
                            e.localizedMessage ?: "Visual product search failed. Please try again."
                        )
                    )
                }
            }
        }
    }

    private fun executeGoogleLensHandoff(context: Context, bitmap: Bitmap) {
        viewModelScope.launch {
            val launched = GoogleLensLauncher.launchWithImage(context, bitmap)
            if (!launched) {
                _uiState.update {
                    it.copy(
                        snackbarMessage = "Google Lens could not open this image. Using built-in Visual Search instead."
                    )
                }
                executeVisualSearch(bitmap)
            }
        }
    }

    fun clearCapturedImage(context: Context) {
        activeSearchJob?.cancel()
        GoogleLensLauncher.cleanupTempFiles(context)
        _uiState.update {
            it.copy(
                capturedBitmap = null,
                capturedSourceLabel = null,
                isRunningLocalMlKit = false,
                localExtraction = LocalScanExtraction(),
                editableDetectedQuery = "",
                editableDetectedCode = "",
                searchState = ProductSearchUiState.Idle,
                selectedMatch = null
            )
        }
    }

    fun openMatchDetails(match: ProductMatch) {
        _uiState.update { it.copy(selectedMatch = match) }
    }

    fun dismissMatchDetails() {
        _uiState.update { it.copy(selectedMatch = null) }
    }

    fun consumeSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    override fun onCleared() {
        super.onCleared()
        activeSearchJob?.cancel()
    }

    class Factory(
        private val repository: ProductFinderRepository,
        private val mlKitAnalyzer: MlKitProductAnalyzer,
        private val preferencesRepository: UserPreferencesRepository,
        private val notificationEventHandler: NotificationEventHandler? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ProductFinderViewModel(
                repository = repository,
                mlKitAnalyzer = mlKitAnalyzer,
                preferencesRepository = preferencesRepository,
                notificationEventHandler = notificationEventHandler
            ) as T
        }
    }
}
