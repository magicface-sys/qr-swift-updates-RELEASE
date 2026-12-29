package com.example.ui.product

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.CenterFocusStrong
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.SubcomposeAsyncImage
import java.io.File
import com.example.R
import com.example.domain.product.LocalScanExtraction
import com.example.domain.product.MatchConfidence
import com.example.domain.product.ProductMatch
import com.example.domain.product.ProductSearchMode
import com.example.domain.product.VisualIdentificationSummary
import com.example.ui.components.AndroidIntentHelper
import com.example.ui.components.IosSegmentedControl
import com.example.ui.components.Premium3DButton
import com.example.ui.components.Premium3DButtonStyle
import com.example.ui.components.Premium3DCard
import com.example.ui.components.Premium3DIconButton
import com.example.ui.components.Premium3DInput
import com.example.ui.components.Premium3DSectionHeader
import com.example.ui.components.StatusPillBadge
import com.example.ui.components.atmosphericBackdrop
import com.example.ui.theme.FeatureSkyStart
import com.example.ui.theme.HeroGradientEnd
import com.example.ui.theme.HeroGradientMid
import com.example.ui.theme.HeroGradientStart
import com.example.ui.theme.LightTextPrimary
import com.example.ui.theme.PureWhite
import com.example.ui.theme.QrSwiftMono
import com.example.ui.theme.QrSwiftTokens
import com.example.ui.theme.RecentTileEnd
import com.example.ui.theme.RecentTileStart

@Composable
fun ProductFinderScreen(
    viewModel: ProductFinderViewModel,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    onCreateQrForProduct: (String) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = QrSwiftTokens.colors
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        viewModel.refreshLensAvailability(context)
    }

    LaunchedEffect(uiState.snackbarMessage) {
        val msg = uiState.snackbarMessage
        if (msg != null) {
            onShowMessage(msg)
            viewModel.consumeSnackbar()
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.onGalleryPhotoSelected(context, uri)
        }
    }

    BackHandler {
        if (uiState.isCameraOpen) {
            viewModel.closeCameraCapture()
        } else {
            onBack()
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .atmosphericBackdrop(colors)
                .testTag("product_finder_screen")
        ) {
            // Top Header with Back + Title + Settings
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Premium3DIconButton(
                    icon = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = "Back",
                    onClick = onBack,
                    containerColor = colors.elevatedSurface,
                    testTag = "product_finder_back_button"
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.product_finder_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(R.string.product_finder_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Premium3DIconButton(
                    icon = Icons.Outlined.Settings,
                    contentDescription = stringResource(R.string.action_settings),
                    onClick = onOpenSettings,
                    containerColor = colors.elevatedSurface,
                    testTag = "settings_button"
                )
            }
            HorizontalDivider(color = colors.border.copy(alpha = 0.45f))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 16.dp)
                    .widthIn(max = 680.dp)
                    .align(Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Prominent Scan to Select Action Hero Card
                ScanToSelectActionBanner(
                    lensStatusLabel = uiState.lensAvailability.statusLabel,
                    onCameraScan = viewModel::openCameraCapture,
                    onGalleryScan = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    }
                )

                // 3-Way Product Search Mode Switcher
                IosSegmentedControl(
                    items = ProductSearchMode.entries,
                    selectedItem = uiState.activeMode,
                    itemLabel = { it.label },
                    onItemSelected = viewModel::selectMode,
                    itemTestTagPrefix = "product_mode"
                )

                when (uiState.activeMode) {
                    ProductSearchMode.SCAN_TO_SELECT -> {
                        ScanToSelectPanel(
                            uiState = uiState,
                            onRetakeCamera = viewModel::openCameraCapture,
                            onPickGallery = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            onClearImage = { viewModel.clearCapturedImage(context) },
                            onQueryChanged = viewModel::onEditableDetectedQueryChanged,
                            onCodeChanged = viewModel::onEditableDetectedCodeChanged,
                            onRunVisualSearch = viewModel::requestVisualSearchOnline,
                            onSearchLocalTextOnly = viewModel::searchUsingExtractedTextOrCodeOnly,
                            onOpenGoogleLens = { viewModel.requestGoogleLensHandoff(context) },
                            onRevokeConsent = viewModel::revokeUploadConsent
                        )
                    }

                    ProductSearchMode.BARCODE_SKU -> {
                        ManualBarcodeLookupPanel(
                            barcodeInput = uiState.barcodeInput,
                            isLoading = uiState.searchState is ProductSearchUiState.Loading,
                            onInputChanged = viewModel::onBarcodeInputChanged,
                            onSearch = viewModel::searchByManualBarcode,
                            onScanBarcodeCamera = viewModel::openCameraCapture
                        )
                    }

                    ProductSearchMode.PRODUCT_NAME -> {
                        ManualProductNamePanel(
                            queryInput = uiState.productNameInput,
                            isLoading = uiState.searchState is ProductSearchUiState.Loading,
                            onInputChanged = viewModel::onProductNameInputChanged,
                            onSearch = viewModel::searchByManualProductName
                        )
                    }
                }

                // Live Search State: Loading, Error, or Scan Results + Visually Similar Matches
                ProductSearchResultsSection(
                    searchState = uiState.searchState,
                    capturedBitmap = uiState.capturedBitmap,
                    onSelectMatch = viewModel::openMatchDetails,
                    onRefresh = viewModel::refreshCurrentSearch,
                    onAddManually = viewModel::openManualEntry,
                    onContribute = { barcode ->
                        val opened = AndroidIntentHelper.openVerifiedHttpUrl(
                            context, "https://world.openfoodfacts.org/product/$barcode"
                        )
                        if (!opened) onShowMessage("Could not open the Open Facts page.")
                    }
                )

                if (uiState.activeMode != ProductSearchMode.SCAN_TO_SELECT) {
                    SavedProductsPanel(
                        refreshMode = uiState.refreshMode,
                        recent = uiState.recentProducts,
                        saved = uiState.savedProducts,
                        onSetRefreshMode = viewModel::setRefreshMode,
                        onOpen = viewModel::openSavedProduct,
                        onDelete = viewModel::deleteSavedProduct,
                        onClear = viewModel::clearProductCache
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
            }
        }

        // Full-Screen CameraX Scan to Select Capture Overlay
        if (uiState.isCameraOpen) {
            ScanToSelectCameraOverlay(
                onImageCaptured = viewModel::onCameraImageCaptured,
                onGallerySelected = { uri -> viewModel.onGalleryPhotoSelected(context, uri) },
                onDismiss = viewModel::closeCameraCapture,
                onError = onShowMessage
            )
        }
    }

    // Explicit User Consent Dialog before uploading any photo to cloud Visual Search or Google Lens
    if (uiState.pendingConsentAction != null) {
        VisualSearchConsentDialog(
            isGoogleLensHandoff = uiState.pendingConsentAction == PendingConsentAction.HANDOFF_GOOGLE_LENS,
            onAllow = { rememberChoice -> viewModel.confirmUploadConsent(context, rememberChoice) },
            onUseTextOnly = viewModel::declineUploadAndUseLocalTextOnly,
            onDismiss = viewModel::dismissConsentDialog
        )
    }

    // Full Product Details Sheet when user selects any product match
    val selectedMatch = uiState.selectedMatch
    if (selectedMatch != null) {
        ProductDetailSheet(
            match = selectedMatch,
            fallbackBitmap = uiState.capturedBitmap,
            onDismiss = viewModel::dismissMatchDetails,
            onCreateQrForProduct = onCreateQrForProduct,
            onFeedbackMessage = onShowMessage
        )
    }

    uiState.manualEntryBarcode?.let { barcode ->
        ManualProductDialog(
            barcode = barcode,
            isSaving = uiState.isSavingManualEntry,
            onSave = viewModel::saveManualProduct,
            onDismiss = viewModel::dismissManualEntry
        )
    }
}

@Composable
private fun ScanToSelectActionBanner(
    lensStatusLabel: String,
    onCameraScan: () -> Unit,
    onGalleryScan: () -> Unit
) {
    val colors = QrSwiftTokens.colors
    val shape = RoundedCornerShape(22.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(
                elevation = 12.dp,
                shape = shape,
                ambientColor = colors.amberGlow.copy(alpha = 0.34f),
                spotColor = colors.amberGlow.copy(alpha = 0.44f),
                clip = false
            )
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(HeroGradientStart, HeroGradientMid, HeroGradientEnd)
                )
            )
            .testTag("product_scan_to_select_banner")
    ) {
        Surface(
            color = Color.Transparent,
            shape = shape,
            border = BorderStroke(1.dp, colors.amberGlow.copy(alpha = 0.42f))
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = colors.amberAccent.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, colors.amberGlow.copy(alpha = 0.38f)),
                            modifier = Modifier.size(34.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Outlined.CenterFocusStrong,
                                    contentDescription = null,
                                    tint = colors.amberAccent,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                        Text(
                            text = stringResource(R.string.product_scan_to_select),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = PureWhite
                        )
                    }

                    StatusPillBadge(
                        text = lensStatusLabel,
                        containerColor = colors.success.copy(alpha = 0.22f),
                        contentColor = Color(0xFFB4F0C8),
                        borderColor = colors.success.copy(alpha = 0.48f)
                    )
                }

                Text(
                    text = stringResource(R.string.product_scan_to_select_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFD2DCE8)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(100.dp),
                        color = colors.amberAccent,
                        shadowElevation = 6.dp,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(100.dp))
                            .clickable(onClick = onCameraScan)
                            .testTag("scan_to_select_camera_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CameraAlt,
                                contentDescription = null,
                                tint = colors.obsidianDeep,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.product_camera_scan),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = colors.obsidianDeep,
                                maxLines = 1
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(100.dp),
                        color = Color.White.copy(alpha = 0.08f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f)),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(100.dp))
                            .clickable(onClick = onGalleryScan)
                            .testTag("scan_to_select_gallery_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.PhotoLibrary,
                                contentDescription = null,
                                tint = PureWhite,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.product_gallery_search),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                                color = PureWhite,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScanToSelectPanel(
    uiState: ProductFinderUiState,
    onRetakeCamera: () -> Unit,
    onPickGallery: () -> Unit,
    onClearImage: () -> Unit,
    onQueryChanged: (String) -> Unit,
    onCodeChanged: (String) -> Unit,
    onRunVisualSearch: () -> Unit,
    onSearchLocalTextOnly: () -> Unit,
    onOpenGoogleLens: () -> Unit,
    onRevokeConsent: () -> Unit
) {
    val colors = QrSwiftTokens.colors
    val bitmap = uiState.capturedBitmap

    if (bitmap == null) {
        Premium3DCard(
            cornerRadius = 20.dp,
            elevation = 5.dp,
            contentPadding = PaddingValues(18.dp),
            testTag = "scan_to_select_empty_card"
        ) {
            Text(
                text = "How Scan to Select Works",
                style = MaterialTheme.typography.titleSmall,
                color = colors.textPrimary
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "1. Point your camera at any product, label, or barcode—or pick a gallery photo.\n" +
                    "2. On-device ML Kit highlights visible text and EAN/UPC/GTIN barcodes immediately.\n" +
                    "3. Review or correct the product name, then run Visual Product Search with your consent.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
            Spacer(modifier = Modifier.height(10.dp))
            StatusPillBadge(
                text = stringResource(
                    if (uiState.lensAvailability.isAvailable) {
                        R.string.product_lens_available_note
                    } else {
                        R.string.product_lens_unavailable_note
                    }
                ),
                containerColor = colors.secondarySurface,
                contentColor = colors.textSecondary,
                borderColor = colors.border
            )
        }
        return
    }

    // Captured / Selected Image with Highlighted ML Kit OCR & Barcode Bounding Boxes
    Premium3DCard(
        cornerRadius = 20.dp,
        elevation = 6.dp,
        contentPadding = PaddingValues(14.dp),
        testTag = "captured_product_preview_card"
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            StatusPillBadge(
                text = uiState.capturedSourceLabel ?: "Captured Image",
                containerColor = colors.accentSoft,
                contentColor = colors.accentOnSoft
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(
                    onClick = onRetakeCamera,
                    modifier = Modifier.testTag("product_retake_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.product_retake_action),
                        color = colors.accent,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
                TextButton(
                    onClick = onClearImage,
                    modifier = Modifier.testTag("product_clear_image_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = null,
                        tint = colors.textSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    Text(
                        text = "Clear",
                        color = colors.textSecondary,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        HighlightedProductPreview(
            bitmap = bitmap,
            extraction = uiState.localExtraction,
            isAnalyzingLocal = uiState.isRunningLocalMlKit
        )

        // Detected Barcodes & Text Highlights
        if (uiState.localExtraction.barcodes.isNotEmpty()) {
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "Detected Barcodes (On-Device ML Kit)",
                style = MaterialTheme.typography.labelMedium,
                color = colors.success
            )
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                uiState.localExtraction.barcodes.forEach { barcode ->
                    StatusPillBadge(
                        text = "${barcode.formatLabel}: ${barcode.rawValue}",
                        containerColor = colors.successSoft,
                        contentColor = colors.successOnSoft,
                        borderColor = colors.success.copy(alpha = 0.35f)
                    )
                }
            }
        }

        if (uiState.localExtraction.textBlocks.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Highlighted Label Text (${uiState.localExtraction.textBlocks.size} regions)",
                style = MaterialTheme.typography.labelMedium,
                color = colors.accent
            )
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                uiState.localExtraction.textBlocks.take(6).forEach { block ->
                    val chipText = block.text.replace("\n", " ").take(28)
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = colors.secondarySurface,
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onQueryChanged(block.text.replace("\n", " ").take(80)) }
                    ) {
                        Text(
                            text = chipText,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textPrimary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Editable Product Name & Extracted Barcode/SKU before online search
        Text(
            text = "Review or Correct Before Searching",
            style = MaterialTheme.typography.titleSmall,
            color = colors.textPrimary
        )
        Spacer(modifier = Modifier.height(8.dp))

        Premium3DInput(
            value = uiState.editableDetectedQuery,
            onValueChange = onQueryChanged,
            placeholder = "Detected product name, brand, or model…",
            singleLine = true,
            testTag = "product_editable_query_input"
        )

        Spacer(modifier = Modifier.height(8.dp))

        Premium3DInput(
            value = uiState.editableDetectedCode,
            onValueChange = onCodeChanged,
            placeholder = "Extracted EAN / UPC / GTIN / SKU (optional)",
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = QrSwiftMono),
            testTag = "product_editable_code_input"
        )

        Spacer(modifier = Modifier.height(14.dp))

        val isSearching = uiState.searchState is ProductSearchUiState.Loading

        Premium3DButton(
            text = "Identify & Search Visually",
            icon = Icons.Outlined.AutoAwesome,
            style = Premium3DButtonStyle.PRIMARY,
            enabled = !isSearching && !uiState.isRunningLocalMlKit,
            onClick = onRunVisualSearch,
            testTag = "product_visual_search_button",
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Premium3DButton(
                text = "Text / Code Only",
                icon = Icons.Outlined.Search,
                style = Premium3DButtonStyle.SECONDARY,
                enabled = !isSearching &&
                    (uiState.editableDetectedQuery.isNotBlank() || uiState.editableDetectedCode.isNotBlank()),
                onClick = onSearchLocalTextOnly,
                testTag = "product_text_only_search_button",
                modifier = Modifier.weight(1f)
            )

            if (uiState.lensAvailability.isAvailable) {
                Premium3DButton(
                    text = "Google Lens",
                    icon = Icons.AutoMirrored.Outlined.OpenInNew,
                    style = Premium3DButtonStyle.SECONDARY,
                    enabled = !isSearching,
                    onClick = onOpenGoogleLens,
                    testTag = "product_open_google_lens_button",
                    modifier = Modifier.weight(1f)
                )
            } else {
                Premium3DButton(
                    text = "Another Photo",
                    icon = Icons.Outlined.PhotoLibrary,
                    style = Premium3DButtonStyle.SECONDARY,
                    enabled = !isSearching,
                    onClick = onPickGallery,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        if (uiState.hasUploadConsent) {
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Shield,
                        contentDescription = null,
                        tint = colors.textMuted,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "Visual search upload consent active",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textMuted
                    )
                }
                TextButton(onClick = onRevokeConsent) {
                    Text(
                        text = "Reset",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.accent
                    )
                }
            }
        }
    }
}

@Composable
private fun HighlightedProductPreview(
    bitmap: Bitmap,
    extraction: LocalScanExtraction,
    isAnalyzingLocal: Boolean
) {
    val colors = QrSwiftTokens.colors
    val aspect = remember(bitmap) {
        (bitmap.width.toFloat() / bitmap.height.coerceAtLeast(1).toFloat()).coerceIn(0.75f, 1.75f)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(aspect)
            .clip(RoundedCornerShape(16.dp))
            .background(colors.secondarySurface)
    ) {
        if (!bitmap.isRecycled) {
            val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }
            Image(
                bitmap = imageBitmap,
                contentDescription = "Captured product photo",
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.fillMaxSize()
            )
        }

        // Draw crisp glowing bounding boxes over detected ML Kit text blocks (cyan) & barcodes (emerald)
        Canvas(modifier = Modifier.fillMaxSize()) {
            val textStroke = Stroke(width = 2.dp.toPx())
            extraction.textBlocks.forEach { block ->
                val b = block.bounds ?: return@forEach
                val left = b.left * size.width
                val top = b.top * size.height
                val w = ((b.right - b.left) * size.width).coerceAtLeast(4f)
                val h = ((b.bottom - b.top) * size.height).coerceAtLeast(4f)
                drawRect(
                    color = colors.amberAccent.copy(alpha = 0.14f),
                    topLeft = Offset(left, top),
                    size = Size(w, h)
                )
                drawRect(
                    color = colors.amberAccent.copy(alpha = 0.9f),
                    topLeft = Offset(left, top),
                    size = Size(w, h),
                    style = textStroke
                )
            }

            val barcodeStroke = Stroke(width = 3.dp.toPx())
            extraction.barcodes.forEach { barcode ->
                val b = barcode.bounds ?: return@forEach
                val left = b.left * size.width
                val top = b.top * size.height
                val w = ((b.right - b.left) * size.width).coerceAtLeast(6f)
                val h = ((b.bottom - b.top) * size.height).coerceAtLeast(6f)
                drawRect(
                    color = colors.success.copy(alpha = 0.22f),
                    topLeft = Offset(left, top),
                    size = Size(w, h)
                )
                drawRect(
                    color = colors.success,
                    topLeft = Offset(left, top),
                    size = Size(w, h),
                    style = barcodeStroke
                )
            }
        }

        if (isAnalyzingLocal) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.45f)),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.elevatedSurface
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            color = colors.accent,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Detecting text & barcodes on-device…",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textPrimary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ManualBarcodeLookupPanel(
    barcodeInput: String,
    isLoading: Boolean,
    onInputChanged: (String) -> Unit,
    onSearch: () -> Unit,
    onScanBarcodeCamera: () -> Unit
) {
    val colors = QrSwiftTokens.colors

    Premium3DCard(
        cornerRadius = 20.dp,
        elevation = 5.dp,
        contentPadding = PaddingValues(16.dp),
        testTag = "product_barcode_panel"
    ) {
        Text(
            text = "Enter Barcode, EAN, UPC, GTIN, or SKU",
            style = MaterialTheme.typography.titleSmall,
            color = colors.textPrimary
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Look up any retail barcode number or manufacturer SKU directly.",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )
        Spacer(modifier = Modifier.height(10.dp))

        Premium3DInput(
            value = barcodeInput,
            onValueChange = onInputChanged,
            placeholder = stringResource(R.string.product_barcode_placeholder),
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = QrSwiftMono),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Text,
                imeAction = ImeAction.Search
            ),
            testTag = "product_barcode_input"
        )

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Premium3DButton(
                text = "Lookup Code",
                icon = Icons.Outlined.Search,
                style = Premium3DButtonStyle.PRIMARY,
                enabled = barcodeInput.isNotBlank() && !isLoading,
                onClick = onSearch,
                testTag = "product_barcode_search_button",
                modifier = Modifier.weight(1f)
            )
            Premium3DButton(
                text = "Scan Label",
                icon = Icons.Outlined.QrCodeScanner,
                style = Premium3DButtonStyle.SECONDARY,
                enabled = !isLoading,
                onClick = onScanBarcodeCamera,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun ManualProductNamePanel(
    queryInput: String,
    isLoading: Boolean,
    onInputChanged: (String) -> Unit,
    onSearch: () -> Unit
) {
    val colors = QrSwiftTokens.colors

    Premium3DCard(
        cornerRadius = 20.dp,
        elevation = 5.dp,
        contentPadding = PaddingValues(16.dp),
        testTag = "product_name_panel"
    ) {
        Text(
            text = "Search by Product Name or Model",
            style = MaterialTheme.typography.titleSmall,
            color = colors.textPrimary
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Search brands, product titles, model numbers, or packaging keywords.",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )
        Spacer(modifier = Modifier.height(10.dp))

        Premium3DInput(
            value = queryInput,
            onValueChange = onInputChanged,
            placeholder = stringResource(R.string.product_name_placeholder),
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Text,
                imeAction = ImeAction.Search
            ),
            testTag = "product_name_input"
        )

        Spacer(modifier = Modifier.height(12.dp))

        Premium3DButton(
            text = stringResource(R.string.product_search_action),
            icon = Icons.Outlined.Search,
            style = Premium3DButtonStyle.PRIMARY,
            enabled = queryInput.isNotBlank() && !isLoading,
            onClick = onSearch,
            testTag = "product_name_search_button",
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun ProductSearchResultsSection(
    searchState: ProductSearchUiState,
    capturedBitmap: Bitmap?,
    onSelectMatch: (ProductMatch) -> Unit,
    onRefresh: () -> Unit,
    onAddManually: (String) -> Unit,
    onContribute: (String) -> Unit
) {
    val colors = QrSwiftTokens.colors

    when (searchState) {
        ProductSearchUiState.Idle -> Unit

        is ProductSearchUiState.Loading -> {
            Premium3DCard(
                cornerRadius = 20.dp,
                elevation = 5.dp,
                contentPadding = PaddingValues(22.dp),
                testTag = "product_loading_card"
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    CircularProgressIndicator(
                        strokeWidth = 3.dp,
                        color = colors.accent,
                        modifier = Modifier.size(28.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Analyzing & Searching",
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.textPrimary
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = searchState.stageMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                }
            }
        }

        is ProductSearchUiState.Error -> {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = colors.destructiveSoft,
                border = BorderStroke(1.dp, colors.destructive.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("product_error_card")
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ErrorOutline,
                        contentDescription = null,
                        tint = colors.destructive,
                        modifier = Modifier.size(22.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Product Search Unavailable",
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.destructiveOnSoft
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = searchState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.destructiveOnSoft
                        )
                    }
                }
            }
        }

        is ProductSearchUiState.NotFound -> {
            Premium3DCard(
                cornerRadius = 20.dp,
                elevation = 5.dp,
                contentPadding = PaddingValues(20.dp),
                testTag = "product_not_found_card"
            ) {
                Text(
                    text = "Product Not Found",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "${searchState.formatLabel} ${searchState.barcode} is a valid barcode, but none of the " +
                        "free product databases (Open Food, Beauty, Products and Pet Food Facts) has it yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
                Spacer(modifier = Modifier.height(14.dp))
                Premium3DButton(
                    text = "Add product manually",
                    style = Premium3DButtonStyle.PRIMARY,
                    onClick = { onAddManually(searchState.barcode) },
                    testTag = "product_add_manual_button",
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                Premium3DButton(
                    text = "Add it to Open Facts",
                    style = Premium3DButtonStyle.SECONDARY,
                    onClick = { onContribute(searchState.barcode) },
                    testTag = "product_contribute_button",
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        is ProductSearchUiState.Success -> {
            val summary = searchState.summary
            if (summary != null) {
                DetectedProductSummaryCard(summary = summary, sourceNote = searchState.sourceNote)
            }

            if (searchState.matches.isNotEmpty()) {
                CacheStatusRow(
                    fromCache = searchState.fromCache,
                    cachedAt = searchState.cachedAt,
                    stale = searchState.stale,
                    onRefresh = onRefresh
                )
                Premium3DSectionHeader(
                    title = "Matching Products (${searchState.matches.size})"
                )
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.testTag("product_matches_list")
                ) {
                    searchState.matches.forEachIndexed { index, match ->
                        ProductMatchCard(
                            match = match,
                            fallbackBitmap = if (index == 0) capturedBitmap else null,
                            onClick = { onSelectMatch(match) },
                            testTag = "product_match_$index"
                        )
                    }
                }
            } else {
                Premium3DCard(
                    cornerRadius = 18.dp,
                    elevation = 4.dp,
                    contentPadding = PaddingValues(18.dp)
                ) {
                    Text(
                        text = "No matching products found",
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.textPrimary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Try editing the detected product name, entering the brand + model, or retaking the photo in brighter lighting.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun DetectedProductSummaryCard(
    summary: VisualIdentificationSummary,
    sourceNote: String?
) {
    val colors = QrSwiftTokens.colors

    Premium3DCard(
        cornerRadius = 20.dp,
        elevation = 6.dp,
        contentPadding = PaddingValues(16.dp),
        testTag = "product_summary_card"
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            StatusPillBadge(
                text = summary.confidenceLabel,
                containerColor = colors.successSoft,
                contentColor = colors.successOnSoft,
                icon = Icons.Outlined.Verified
            )
            if (!summary.extractedCode.isNullOrBlank()) {
                StatusPillBadge(
                    text = summary.extractedCode,
                    containerColor = colors.accentSoft,
                    contentColor = colors.accentOnSoft
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = summary.detectedName,
            style = MaterialTheme.typography.titleMedium,
            color = colors.textPrimary
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = listOfNotNull(
                summary.brand.takeIf { it.isNotBlank() },
                summary.model?.takeIf { it.isNotBlank() },
                summary.category?.takeIf { it.isNotBlank() }
            ).joinToString(" • "),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )
        if (!summary.packagingDetails.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = summary.packagingDetails,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textMuted
            )
        }
        if (!sourceNote.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = sourceNote,
                style = MaterialTheme.typography.labelSmall,
                color = colors.accent
            )
        }
    }
}

@Composable
private fun ProductMatchCard(
    match: ProductMatch,
    fallbackBitmap: Bitmap?,
    onClick: () -> Unit,
    testTag: String
) {
    val colors = QrSwiftTokens.colors
    val confColors = when (match.confidence) {
        MatchConfidence.VERIFIED_BARCODE, MatchConfidence.HIGH ->
            colors.successSoft to colors.successOnSoft
        MatchConfidence.MEDIUM ->
            colors.accentSoft to colors.accentOnSoft
        MatchConfidence.LOW ->
            colors.secondarySurface to colors.textSecondary
    }

    Premium3DCard(
        cornerRadius = 18.dp,
        elevation = 4.dp,
        contentPadding = PaddingValues(13.dp),
        onClick = onClick,
        testTag = testTag
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = colors.secondarySurface,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.size(64.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (!match.imageUrl.isNullOrBlank()) {
                        SubcomposeAsyncImage(
                            model = match.localImagePath?.let { File(it) }?.takeIf { it.exists() } ?: match.imageUrl,
                            contentDescription = match.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                            error = { ProductThumbFallback(fallbackBitmap, match.name) }
                        )
                    } else {
                        ProductThumbFallback(fallbackBitmap, match.name)
                    }
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(100.dp),
                        color = confColors.first
                    ) {
                        Text(
                            text = match.matchStatusLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = confColors.second,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                    if (!match.priceHint.isNullOrBlank()) {
                        Text(
                            text = match.priceHint,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.accent
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = match.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = buildString {
                        append(match.brand)
                        if (!match.code.isNullOrBlank()) append(" • ${match.code}")
                        append(" • ${match.sourceWebsiteName}")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (match.description.isNotBlank()) {
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = match.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textMuted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.width(6.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                contentDescription = "Open product details",
                tint = colors.textMuted,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun ProductThumbFallback(
    bitmap: Bitmap?,
    contentDescription: String
) {
    if (bitmap != null && !bitmap.isRecycled) {
        val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }
        Image(
            bitmap = imageBitmap,
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
    } else {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(RecentTileStart, RecentTileEnd))),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.ShoppingBag,
                contentDescription = contentDescription,
                tint = PureWhite,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

@Composable
private fun VisualSearchConsentDialog(
    isGoogleLensHandoff: Boolean,
    onAllow: (Boolean) -> Unit,
    onUseTextOnly: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = QrSwiftTokens.colors
    var rememberChoice by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.elevatedSurface,
        title = {
            Text(
                text = if (isGoogleLensHandoff) {
                    "Open Photo in Google Lens?"
                } else {
                    stringResource(R.string.product_consent_title)
                },
                color = colors.textPrimary
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.testTag("visual_search_consent_dialog")
            ) {
                Text(
                    text = if (isGoogleLensHandoff) {
                        "This temporarily shares a single compressed copy of the product photo with the Google Lens app installed on your device. BigBee removes the temporary handoff file automatically."
                    } else {
                        stringResource(R.string.product_consent_body)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { rememberChoice = !rememberChoice }
                ) {
                    Checkbox(
                        checked = rememberChoice,
                        onCheckedChange = { rememberChoice = it }
                    )
                    Text(
                        text = "Remember my consent (reset anytime)",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textPrimary
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onAllow(rememberChoice) },
                modifier = Modifier.testTag("consent_allow_button")
            ) {
                Text(
                    text = stringResource(R.string.product_consent_allow),
                    color = colors.accent
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onUseTextOnly,
                modifier = Modifier.testTag("consent_local_only_button")
            ) {
                Text(
                    text = stringResource(R.string.product_consent_local_only),
                    color = colors.textSecondary
                )
            }
        }
    )
}
