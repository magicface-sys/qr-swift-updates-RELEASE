package com.example.ui.bulk

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.domain.qr.BulkEntry
import com.example.domain.qr.BulkEntryError
import com.example.QrSwiftApplication
import com.example.data.ads.findHostActivity
import com.example.ui.components.AndroidIntentHelper
import com.example.ui.components.GroupedSurfaceCard
import com.example.ui.components.IosSegmentedControl
import com.example.ui.components.Premium3DCard
import com.example.ui.components.Premium3DIconButton
import com.example.ui.components.Premium3DQRPreviewCard
import com.example.ui.components.StatusPillBadge
import com.example.ui.components.SwiftEmptyState
import com.example.ui.components.SwiftPrimaryButton
import com.example.ui.components.SwiftTonalButton
import com.example.ui.components.SwiftTopHeader
import com.example.ui.components.atmosphericBackdrop
import com.example.ui.components.swiftTextFieldColors
import com.example.ui.theme.QrPureWhite
import com.example.ui.theme.QrSwiftMono
import com.example.ui.theme.QrSwiftTokens
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun BulkScreen(
    viewModel: BulkViewModel,
    onOpenSettings: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = QrSwiftTokens.colors
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var showErrorsDialog by remember { mutableStateOf(false) }

    // Bulk generation is unlocked by watching a rewarded video. If no ad is available the action
    // simply runs, so a missing ad never blocks the user.
    val adsManager = remember(context) {
        (context.applicationContext as? QrSwiftApplication)?.container?.adsManager
    }
    val hostActivity = remember(context) { context.findHostActivity() }
    val withRewardedAd: (() -> Unit) -> Unit = { action ->
        if (adsManager == null || hostActivity == null) {
            action()
        } else {
            adsManager.runWithRewardedAd(
                activity = hostActivity,
                onProceed = action,
                onNotCompleted = { onShowMessage("Watch the full video to generate bulk QR codes.") }
            )
        }
    }

    val txtImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) withRewardedAd { viewModel.importFromUri(context, uri, isCsv = false) }
    }

    val csvImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) withRewardedAd { viewModel.importFromUri(context, uri, isCsv = true) }
    }

    val saveZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) viewModel.exportBulkZipToSaf(context, uri)
    }

    val savePdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) viewModel.exportBulkPdfToSaf(context, uri)
    }

    LaunchedEffect(uiState.snackbarMessage) {
        val msg = uiState.snackbarMessage
        if (msg != null) {
            onShowMessage(msg)
            viewModel.consumeSnackbar()
        }
    }

    LaunchedEffect(uiState.pendingShare) {
        val artifact = uiState.pendingShare
        if (artifact != null) {
            AndroidIntentHelper.shareFileUri(
                context = context,
                uri = artifact.uri,
                mimeType = artifact.mimeType,
                chooserTitle = artifact.title
            )
            viewModel.consumePendingShare()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .atmosphericBackdrop(colors)
    ) {
        SwiftTopHeader(
            title = stringResource(R.string.bulk_title),
            subtitle = stringResource(R.string.bulk_subtitle),
            onOpenSettings = onOpenSettings,
            trailingContent = if (uiState.rawInput.isNotEmpty() || uiState.entries.isNotEmpty()) {
                {
                    IconButton(
                        onClick = viewModel::clearAll,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("bulk_clear_all_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteSweep,
                            contentDescription = stringResource(R.string.action_clear),
                            tint = colors.destructive
                        )
                    }
                }
            } else null
        )
        HorizontalDivider(color = colors.border.copy(alpha = 0.45f))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = 20.dp, vertical = 14.dp)
                .widthIn(max = 680.dp)
                .align(Alignment.CenterHorizontally)
        ) {
            IosSegmentedControl(
                items = BulkTab.entries,
                selectedItem = uiState.activeTab,
                itemLabel = { tab ->
                    when (tab) {
                        BulkTab.INPUT -> "Input & Import"
                        BulkTab.RESULTS -> "Generated (${uiState.entries.size})"
                    }
                },
                onItemSelected = viewModel::selectTab,
                itemTestTagPrefix = "bulk_tab"
            )

            Spacer(modifier = Modifier.height(14.dp))

            AnimatedVisibility(visible = uiState.isProcessing && uiState.progress != null) {
                val progress = uiState.progress
                if (progress != null) {
                    GroupedSurfaceCard(
                        contentPadding = PaddingValues(14.dp),
                        modifier = Modifier
                            .padding(bottom = 12.dp)
                            .testTag("bulk_progress_card")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = progress.message,
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.textPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = viewModel::cancelActiveOperation,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("bulk_cancel_button")
                            ) {
                                Text(
                                    text = stringResource(R.string.action_cancel),
                                    color = colors.destructive,
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        val fraction = if (progress.total > 0) {
                            (progress.completed.toFloat() / progress.total.toFloat()).coerceIn(0f, 1f)
                        } else 0f
                        LinearProgressIndicator(
                            progress = { fraction },
                            color = colors.accent,
                            trackColor = colors.secondaryBackground,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(100.dp))
                        )
                    }
                }
            }

            if (uiState.activeTab == BulkTab.INPUT) {
                BulkInputPanel(
                    uiState = uiState,
                    onRawInputChanged = viewModel::onRawInputChanged,
                    onToggleSkipDuplicates = viewModel::setSkipDuplicates,
                    onImportTxt = { txtImportLauncher.launch(arrayOf("text/plain", "text/*")) },
                    onImportCsv = {
                        csvImportLauncher.launch(
                            arrayOf("text/csv", "text/comma-separated-values", "application/csv", "text/*")
                        )
                    },
                    onGenerate = {
                        if (uiState.rawInput.isBlank()) {
                            viewModel.generateFromManualInput() // shows the "enter some text" hint, no ad
                        } else {
                            withRewardedAd { viewModel.generateFromManualInput() }
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
            } else {
                BulkResultsPanel(
                    uiState = uiState,
                    loadThumbnail = viewModel::getOrCreateThumbnail,
                    onEntryClicked = viewModel::openEntryPreview,
                    onSaveIndividualPng = viewModel::saveIndividualPng,
                    onShowErrors = { showErrorsDialog = true },
                    onSaveZip = {
                        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                        saveZipLauncher.launch("QRSwift_Bulk_${uiState.entries.size}_$stamp.zip")
                    },
                    onShareZip = viewModel::shareBulkZip,
                    onSavePdf = {
                        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                        savePdfLauncher.launch("QRSwift_Bulk_${uiState.entries.size}_$stamp.pdf")
                    },
                    onSharePdf = viewModel::shareBulkPdf,
                    onGoToInput = { viewModel.selectTab(BulkTab.INPUT) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }

    val previewEntry = uiState.selectedPreviewEntry
    if (previewEntry != null) {
        BulkEntryPreviewSheet(
            entry = previewEntry,
            bitmap = uiState.selectedPreviewBitmap,
            isLoading = uiState.isLoadingPreview,
            onDismiss = viewModel::dismissEntryPreview,
            onSavePng = { viewModel.saveIndividualPng(previewEntry) },
            onSharePng = { viewModel.shareIndividualPng(previewEntry) },
            onCopyText = {
                if (AndroidIntentHelper.copyTextToClipboard(context, "QR Swift", previewEntry.content)) {
                    onShowMessage(context.getString(R.string.generator_copied))
                }
            }
        )
    }

    if (showErrorsDialog && uiState.errors.isNotEmpty()) {
        BulkErrorReportSheet(
            errors = uiState.errors,
            onDismiss = { showErrorsDialog = false }
        )
    }
}

@Composable
private fun BulkInputPanel(
    uiState: BulkUiState,
    onRawInputChanged: (String) -> Unit,
    onToggleSkipDuplicates: (Boolean) -> Unit,
    onImportTxt: () -> Unit,
    onImportCsv: () -> Unit,
    onGenerate: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = QrSwiftTokens.colors
    val lineCount = remember(uiState.rawInput) {
        if (uiState.rawInput.isBlank()) 0
        else uiState.rawInput.lineSequence().count { it.isNotBlank() }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        GroupedSurfaceCard(contentPadding = PaddingValues(16.dp)) {
            Text(
                text = "Import TXT or CSV File",
                style = MaterialTheme.typography.titleSmall,
                color = colors.textPrimary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Import up to 2,000 entries per batch (UTF-8 TXT or RFC 4180 CSV).",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SwiftTonalButton(
                    text = stringResource(R.string.bulk_import_txt),
                    icon = Icons.Outlined.Description,
                    enabled = !uiState.isProcessing,
                    onClick = onImportTxt,
                    testTag = "bulk_import_txt_button",
                    modifier = Modifier.weight(1f)
                )
                SwiftTonalButton(
                    text = stringResource(R.string.bulk_import_csv),
                    icon = Icons.Outlined.TableChart,
                    enabled = !uiState.isProcessing,
                    onClick = onImportCsv,
                    testTag = "bulk_import_csv_button",
                    modifier = Modifier.weight(1f)
                )
            }
            if (uiState.importedFileName != null) {
                Spacer(modifier = Modifier.height(10.dp))
                StatusPillBadge(
                    text = "Loaded: ${uiState.importedFileName}",
                    containerColor = colors.successSoft,
                    contentColor = colors.successOnSoft
                )
            }
        }

        GroupedSurfaceCard(contentPadding = PaddingValues(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Line-by-Line Entries",
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textPrimary
                )
                Text(
                    text = "$lineCount lines",
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = QrSwiftMono),
                    color = colors.accent
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = uiState.rawInput,
                onValueChange = onRawInputChanged,
                placeholder = {
                    Text(
                        text = stringResource(R.string.bulk_input_placeholder),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.placeholder
                    )
                },
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    fontFamily = QrSwiftMono,
                    color = colors.textPrimary
                ),
                minLines = 6,
                maxLines = 12,
                shape = RoundedCornerShape(13.dp),
                colors = swiftTextFieldColors(),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 160.dp)
                    .testTag("bulk_multiline_input")
            )

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.bulk_skip_duplicates),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textPrimary
                    )
                    Text(
                        text = "Automatically deduplicate identical entries",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
                Switch(
                    checked = uiState.skipDuplicates,
                    onCheckedChange = onToggleSkipDuplicates,
                    modifier = Modifier.testTag("bulk_skip_duplicates_switch")
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            SwiftPrimaryButton(
                text = stringResource(R.string.bulk_generate_action),
                icon = Icons.Outlined.PlayArrow,
                enabled = uiState.rawInput.isNotBlank() && !uiState.isProcessing,
                onClick = onGenerate,
                testTag = "bulk_generate_button",
                modifier = Modifier.fillMaxWidth()
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
    }
}

@Composable
private fun BulkResultsPanel(
    uiState: BulkUiState,
    loadThumbnail: suspend (String) -> Bitmap?,
    onEntryClicked: (BulkEntry) -> Unit,
    onSaveIndividualPng: (BulkEntry) -> Unit,
    onShowErrors: () -> Unit,
    onSaveZip: () -> Unit,
    onShareZip: () -> Unit,
    onSavePdf: () -> Unit,
    onSharePdf: () -> Unit,
    onGoToInput: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = QrSwiftTokens.colors

    if (uiState.entries.isEmpty()) {
        Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            SwiftEmptyState(
                icon = Icons.Outlined.GridView,
                title = "No Batch Generated",
                body = stringResource(R.string.bulk_empty_results),
                action = {
                    SwiftPrimaryButton(
                        text = "Add Entries",
                        onClick = onGoToInput,
                        testTag = "bulk_empty_add_button"
                    )
                }
            )
        }
        return
    }

    LazyColumn(
        modifier = modifier
            .fillMaxWidth()
            .testTag("bulk_results_list"),
        contentPadding = PaddingValues(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "bulk_summary_badges") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusPillBadge(
                    text = "${uiState.entries.size} Valid",
                    containerColor = colors.successSoft,
                    contentColor = colors.successOnSoft
                )
                if (uiState.duplicateCount > 0) {
                    StatusPillBadge(
                        text = "${uiState.duplicateCount} Duplicates",
                        containerColor = colors.accentSoft,
                        contentColor = colors.accentOnSoft
                    )
                }
                if (uiState.errors.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(100.dp),
                        color = colors.destructiveSoft,
                        border = BorderStroke(1.dp, colors.destructive.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .clip(RoundedCornerShape(100.dp))
                            .clickable(onClick = onShowErrors)
                            .testTag("bulk_errors_badge")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ErrorOutline,
                                contentDescription = null,
                                tint = colors.destructive,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "${uiState.errors.size} Errors",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.destructiveOnSoft
                            )
                        }
                    }
                }
            }
        }

        item(key = "bulk_export_actions") {
            GroupedSurfaceCard(contentPadding = PaddingValues(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SwiftPrimaryButton(
                        text = stringResource(R.string.bulk_export_zip),
                        icon = Icons.Outlined.FolderZip,
                        enabled = !uiState.isProcessing,
                        onClick = onSaveZip,
                        testTag = "bulk_export_zip_button",
                        modifier = Modifier.weight(1f)
                    )
                    SwiftPrimaryButton(
                        text = stringResource(R.string.bulk_export_pdf),
                        icon = Icons.Outlined.PictureAsPdf,
                        enabled = !uiState.isProcessing,
                        onClick = onSavePdf,
                        testTag = "bulk_export_pdf_button",
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SwiftTonalButton(
                        text = "Share ZIP",
                        icon = Icons.Outlined.Archive,
                        enabled = !uiState.isProcessing,
                        onClick = onShareZip,
                        testTag = "bulk_share_zip_button",
                        modifier = Modifier.weight(1f)
                    )
                    SwiftTonalButton(
                        text = "Share PDF",
                        icon = Icons.Outlined.Share,
                        enabled = !uiState.isProcessing,
                        onClick = onSharePdf,
                        testTag = "bulk_share_pdf_button",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        items(
            items = uiState.entries,
            key = { "${it.index}_${it.content.hashCode()}" }
        ) { entry ->
            BulkEntryRow(
                entry = entry,
                loadThumbnail = loadThumbnail,
                onClick = { onEntryClicked(entry) },
                onQuickSavePng = { onSaveIndividualPng(entry) }
            )
        }
    }
}

@Composable
private fun BulkEntryRow(
    entry: BulkEntry,
    loadThumbnail: suspend (String) -> Bitmap?,
    onClick: () -> Unit,
    onQuickSavePng: () -> Unit
) {
    val colors = QrSwiftTokens.colors
    val thumbBitmap by produceState<Bitmap?>(initialValue = null, key1 = entry.content) {
        value = loadThumbnail(entry.content)
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = colors.elevatedSurface,
        border = BorderStroke(1.dp, colors.border),
        shadowElevation = if (colors.isDark) 0.dp else 1.5.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("bulk_entry_row_${entry.index}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = QrPureWhite,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.size(54.dp)
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(4.dp)) {
                    val bmp = thumbBitmap
                    if (bmp != null && !bmp.isRecycled) {
                        val imageBitmap = remember(bmp) { bmp.asImageBitmap() }
                        Image(
                            bitmap = imageBitmap,
                            contentDescription = "QR thumbnail #${entry.index}",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            color = colors.accent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "#${entry.index}",
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = QrSwiftMono),
                        color = colors.accent
                    )
                    Text(
                        text = entry.contentType.displayLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textMuted
                    )
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = entry.label,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconButton(
                onClick = onQuickSavePng,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("bulk_save_item_${entry.index}")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Download,
                    contentDescription = "Save PNG #${entry.index}",
                    tint = colors.accent
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BulkEntryPreviewSheet(
    entry: BulkEntry,
    bitmap: Bitmap?,
    isLoading: Boolean,
    onDismiss: () -> Unit,
    onSavePng: () -> Unit,
    onSharePng: () -> Unit,
    onCopyText: () -> Unit
) {
    val colors = QrSwiftTokens.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.canvasBackground,
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 18.dp)
                .testTag("bulk_preview_sheet"),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Bulk QR Preview #${entry.index}",
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.textPrimary
                    )
                    Text(
                        text = entry.contentType.displayLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
                Premium3DIconButton(
                    icon = Icons.Outlined.Close,
                    contentDescription = stringResource(R.string.action_close),
                    onClick = onDismiss,
                    tint = colors.textSecondary
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Flat sharp QR inside elevated white quiet zone pedestal
            Premium3DQRPreviewCard(
                bitmap = if (bitmap != null && !bitmap.isRecycled) bitmap else null,
                isGenerating = isLoading || bitmap == null || bitmap.isRecycled,
                errorMessage = null,
                emptyHint = "",
                previewSize = 232.dp,
                imageTestTag = "bulk_preview_qr_image"
            )

            Spacer(modifier = Modifier.height(16.dp))

            Premium3DCard(
                cornerRadius = 16.dp,
                elevation = 3.dp,
                contentPadding = PaddingValues(14.dp),
                modifier = Modifier.heightIn(max = 128.dp)
            ) {
                Box(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    SelectionContainer {
                        Text(
                            text = entry.content,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textPrimary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SwiftPrimaryButton(
                    text = stringResource(R.string.action_save_png),
                    icon = Icons.Outlined.Download,
                    onClick = onSavePng,
                    modifier = Modifier.weight(1f)
                )
                SwiftTonalButton(
                    text = stringResource(R.string.action_share),
                    icon = Icons.Outlined.Share,
                    onClick = onSharePng,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            SwiftTonalButton(
                text = stringResource(R.string.action_copy),
                icon = Icons.Outlined.ContentCopy,
                onClick = onCopyText,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BulkErrorReportSheet(
    errors: List<BulkEntryError>,
    onDismiss: () -> Unit
) {
    val colors = QrSwiftTokens.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.canvasBackground,
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Validation Errors (${errors.size})",
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.destructive,
                    modifier = Modifier.weight(1f)
                )
                Premium3DIconButton(
                    icon = Icons.Outlined.Close,
                    contentDescription = stringResource(R.string.action_close),
                    onClick = onDismiss,
                    tint = colors.textSecondary
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(errors) { error ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = colors.destructiveSoft,
                        border = BorderStroke(1.dp, colors.destructive.copy(alpha = 0.3f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = "Line ${error.lineNumber}: ${error.reason}",
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.destructiveOnSoft
                            )
                            if (error.preview.isNotBlank()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = error.preview,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = QrSwiftMono),
                                    color = colors.textSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
