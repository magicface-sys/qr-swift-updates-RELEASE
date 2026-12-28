package com.example.ui.transfer

import android.app.Activity
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.auth.AuthUser
import com.example.data.sheets.GoogleSheetsAuthHelper
import com.example.data.sheets.SheetsAuthOutcome
import com.example.domain.qr.ExportDataFormat
import com.example.ui.components.AndroidIntentHelper
import com.example.ui.components.IosSegmentedControl
import com.example.ui.components.Premium3DButton
import com.example.ui.components.Premium3DButtonStyle
import com.example.ui.components.Premium3DCard
import com.example.ui.components.Premium3DIconButton
import com.example.ui.components.StatusPillBadge
import com.example.ui.components.atmosphericBackdrop
import com.example.ui.theme.QrSwiftTokens
import com.example.ui.theme.ThemeCustomization
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class TransferTab(val label: String) {
    IMPORT("Import"),
    EXPORT("Export"),
    GOOGLE_SHEETS("Google Sheets")
}

@Composable
fun ImportExportScreen(
    viewModel: ImportExportViewModel,
    authUser: AuthUser?,
    themeCustomization: ThemeCustomization,
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit,
    initialTab: TransferTab = TransferTab.IMPORT,
    googleSheetsEnabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    val colors = QrSwiftTokens.colors
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var activeTab by remember { mutableStateOf(initialTab) }
    var pendingSaveFormat by remember { mutableStateOf(ExportDataFormat.CSV) }

    LaunchedEffect(initialTab) {
        activeTab = initialTab
    }

    // Remote kill switch: hide the Google Sheets tab and never render it when disabled
    val visibleTabs = if (googleSheetsEnabled) {
        TransferTab.entries
    } else {
        TransferTab.entries.filter { it != TransferTab.GOOGLE_SHEETS }
    }
    val effectiveTab = if (!googleSheetsEnabled && activeTab == TransferTab.GOOGLE_SHEETS) {
        TransferTab.IMPORT
    } else {
        activeTab
    }

    BackHandler(onBack = onBack)

    // Interactive Google Sheets OAuth consent resolution launcher (Play Services AuthorizationClient)
    val sheetsConsentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { activityResult ->
        val signedInUser = authUser
        if (signedInUser == null) {
            viewModel.reportSheetsError("Please sign in before sending data to Google Sheets.")
            return@rememberLauncherForActivityResult
        }
        if (activityResult.resultCode != Activity.RESULT_OK) {
            viewModel.reportSheetsError("Google Sheets authorization was cancelled.")
            return@rememberLauncherForActivityResult
        }
        GoogleSheetsAuthHelper.extractAccessTokenFromIntent(context, activityResult.data)
            .onSuccess { accessToken ->
                viewModel.syncToGoogleSheets(
                    accessToken = accessToken,
                    user = signedInUser,
                    themeCustomization = themeCustomization,
                    onSynced = onShowMessage
                )
            }
            .onFailure { err ->
                viewModel.reportSheetsError(
                    err.localizedMessage ?: "Google Sheets authorization did not return access."
                )
            }
    }

    // Zero-permission SAF OpenDocument picker for CSV, Excel (.xlsx), and TXT
    val importFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val fileName = resolveDisplayName(context, uri)
            val stream = runCatching { context.contentResolver.openInputStream(uri) }.getOrNull()
            if (stream != null) {
                viewModel.previewImportFromStream(stream, fileName)
            } else {
                onShowMessage("Unable to open the selected file.")
            }
        }
    }

    // SAF CreateDocument launcher for saving exported CSV, Excel, PDF, or PNG ZIP
    val saveDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { uri: Uri? ->
        if (uri != null) {
            val out = runCatching { context.contentResolver.openOutputStream(uri) }.getOrNull()
            if (out != null) {
                viewModel.exportToStream(pendingSaveFormat, out) { message ->
                    onShowMessage(message)
                }
            } else {
                onShowMessage("Unable to create export file.")
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .atmosphericBackdrop(colors)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp)
            .testTag("import_export_screen"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 680.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Premium3DIconButton(
                    icon = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = stringResource(R.string.action_close),
                    onClick = onBack,
                    containerColor = colors.elevatedSurface,
                    testTag = "transfer_back_button"
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = stringResource(R.string.transfer_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.textPrimary
                    )
                    Text(
                        text = "${maxOf(uiState.totalHistoryCount, uiState.savedHistory.size)} local QR record(s)",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
                Spacer(modifier = Modifier.size(44.dp))
            }

            IosSegmentedControl(
                items = visibleTabs,
                selectedItem = effectiveTab,
                itemLabel = { it.label },
                onItemSelected = { activeTab = it },
                itemTestTagPrefix = "transfer_tab"
            )

            if (uiState.isImporting || uiState.isExporting || uiState.isSyncingSheets) {
                LinearProgressIndicator(
                    color = colors.accent,
                    trackColor = colors.secondarySurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(CircleShape)
                )
            }

            if (!uiState.errorMessage.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.destructiveSoft,
                    border = BorderStroke(1.dp, colors.destructive.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = uiState.errorMessage.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.destructiveOnSoft,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            } else if (!uiState.statusMessage.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.successSoft,
                    border = BorderStroke(1.dp, colors.success.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = uiState.statusMessage.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.successOnSoft,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            when (effectiveTab) {
                TransferTab.IMPORT -> {
                    Premium3DCard(
                        cornerRadius = 20.dp,
                        elevation = 6.dp,
                        contentPadding = PaddingValues(18.dp),
                        testTag = "transfer_import_card"
                    ) {
                        Text(
                            text = "Import QR Data",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Import CSV (.csv), Excel (.xlsx), or plain text (.txt) files while preserving Unicode, Hindi, Urdu, and multiline QR content.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                        Spacer(modifier = Modifier.height(14.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Skip duplicate QR records",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = "Prevents importing entries already in your history.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                            }
                            Switch(
                                checked = uiState.skipDuplicates,
                                onCheckedChange = viewModel::setSkipDuplicates,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = colors.primaryButtonText,
                                    checkedTrackColor = colors.accent
                                ),
                                modifier = Modifier.testTag("transfer_skip_duplicates_switch")
                            )
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Premium3DButton(
                            text = "Select CSV, Excel (.xlsx) or TXT File",
                            onClick = {
                                importFileLauncher.launch(
                                    arrayOf(
                                        "text/csv",
                                        "text/comma-separated-values",
                                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                        "text/plain",
                                        "*/*"
                                    )
                                )
                            },
                            style = Premium3DButtonStyle.PRIMARY,
                            icon = Icons.Outlined.UploadFile,
                            enabled = !uiState.isImporting,
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "transfer_pick_import_file_button"
                        )
                    }

                    val pending = uiState.pendingImport
                    if (pending != null) {
                        Premium3DCard(
                            cornerRadius = 20.dp,
                            elevation = 6.dp,
                            contentPadding = PaddingValues(18.dp),
                            testTag = "transfer_import_preview_card"
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Import Preview",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.textPrimary
                                )
                                StatusPillBadge(
                                    text = "${pending.detectedFormat} • ${pending.records.size}",
                                    containerColor = colors.accentSoft,
                                    contentColor = colors.accentOnSoft
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            if (pending.skippedDuplicates > 0 || pending.skippedInvalid > 0) {
                                Text(
                                    text = "Skipped ${pending.skippedDuplicates} duplicate(s), ${pending.skippedInvalid} oversized/invalid row(s).",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                            }

                            pending.records.take(5).forEachIndexed { idx, rec ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${idx + 1}.",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.accent,
                                        modifier = Modifier.width(24.dp)
                                    )
                                    Text(
                                        text = rec.content.replace("\n", " "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                            if (pending.records.size > 5) {
                                Text(
                                    text = "+ ${pending.records.size - 5} more records ready to import",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textMuted,
                                    modifier = Modifier.padding(top = 4.dp)
                                )
                            }

                            Spacer(modifier = Modifier.height(14.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Premium3DButton(
                                    text = stringResource(R.string.action_cancel),
                                    onClick = viewModel::clearPendingImport,
                                    style = Premium3DButtonStyle.SECONDARY,
                                    modifier = Modifier.weight(1f)
                                )
                                Premium3DButton(
                                    text = "Save to History",
                                    onClick = {
                                        viewModel.commitPendingImportToHistory()
                                        onShowMessage("Imported QR records into history.")
                                    },
                                    style = Premium3DButtonStyle.PRIMARY,
                                    icon = Icons.Outlined.CheckCircle,
                                    modifier = Modifier.weight(1.3f),
                                    testTag = "transfer_commit_import_button"
                                )
                            }
                        }
                    }
                }

                TransferTab.EXPORT -> {
                    Premium3DCard(
                        cornerRadius = 20.dp,
                        elevation = 6.dp,
                        contentPadding = PaddingValues(18.dp),
                        testTag = "transfer_export_card"
                    ) {
                        Text(
                            text = "Export Saved QR Records",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        val totalCount = maxOf(uiState.totalHistoryCount, uiState.savedHistory.size)
                        Text(
                            text = if (totalCount == 0) {
                                "Generate, scan, or import QR codes first to export them into CSV, Excel, PDF, or PNG images."
                            } else {
                                "Ready to export $totalCount saved QR record(s) with full UTF-8 data accuracy."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )

                        Spacer(modifier = Modifier.height(14.dp))

                        ExportDataFormat.entries.forEachIndexed { idx, format ->
                            ExportFormatRow(
                                format = format,
                                icon = iconForExportFormat(format),
                                enabled = totalCount > 0 && !uiState.isExporting,
                                onSaveClick = {
                                    pendingSaveFormat = format
                                    val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                                    saveDocumentLauncher.launch("QRSwift_${stamp}.${format.extension}")
                                },
                                onShareClick = {
                                    viewModel.prepareShareExport(format) { uri, mime, title ->
                                        AndroidIntentHelper.shareFileUri(context, uri, mime, title)
                                    }
                                }
                            )
                            if (idx < ExportDataFormat.entries.lastIndex) {
                                HorizontalDivider(
                                    color = colors.border,
                                    modifier = Modifier.padding(vertical = 10.dp)
                                )
                            }
                        }
                    }
                }

                TransferTab.GOOGLE_SHEETS -> {
                    GoogleSheetsTransferSection(
                        uiState = uiState,
                        authUser = authUser,
                        onToggleAccountSummary = viewModel::setIncludeAccountSummary,
                        onToggleQrRecords = viewModel::setIncludeQrRecords,
                        onTargetSpreadsheetChanged = viewModel::onTargetSpreadsheetInputChanged,
                        onNewSpreadsheetTitleChanged = viewModel::onNewSpreadsheetTitleChanged,
                        onUseSavedSpreadsheet = viewModel::useSavedSpreadsheetTarget,
                        onClearTargetSpreadsheet = viewModel::clearTargetSpreadsheet,
                        onSendToGoogleSheets = {
                            val signedInUser = authUser
                            if (signedInUser == null) {
                                viewModel.reportSheetsError("Please sign in before sending data to Google Sheets.")
                                return@GoogleSheetsTransferSection
                            }
                            val validationError = viewModel.validateSheetsSelectionBeforeAuth()
                            if (validationError != null) {
                                viewModel.reportSheetsError(validationError)
                                return@GoogleSheetsTransferSection
                            }
                            coroutineScope.launch {
                                viewModel.setSheetsSyncInProgress(true)
                                when (val outcome = GoogleSheetsAuthHelper.requestSheetsAuthorization(context)) {
                                    is SheetsAuthOutcome.Authorized -> {
                                        viewModel.syncToGoogleSheets(
                                            accessToken = outcome.accessToken,
                                            user = signedInUser,
                                            themeCustomization = themeCustomization,
                                            onSynced = onShowMessage
                                        )
                                    }
                                    is SheetsAuthOutcome.NeedsResolution -> {
                                        val req = IntentSenderRequest.Builder(
                                            outcome.pendingIntent.intentSender
                                        ).build()
                                        sheetsConsentLauncher.launch(req)
                                    }
                                    is SheetsAuthOutcome.Error -> {
                                        viewModel.reportSheetsError(outcome.message)
                                    }
                                }
                            }
                        },
                        onOpenSpreadsheetUrl = { url ->
                            val opened = AndroidIntentHelper.openVerifiedHttpUrl(context, url)
                            if (!opened) {
                                onShowMessage("Unable to open Google Sheets link on this device.")
                            }
                        }
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.secondarySurface,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Shield,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(19.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "All imports and exports process locally on your device. BigBee Picker never uploads your personal QR history to the cloud without consent.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun ExportFormatRow(
    format: ExportDataFormat,
    icon: ImageVector,
    enabled: Boolean,
    onSaveClick: () -> Unit,
    onShareClick: () -> Unit
) {
    val colors = QrSwiftTokens.colors
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = colors.accentSoft,
                modifier = Modifier.size(42.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = format.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textPrimary
                )
                Text(
                    text = format.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Premium3DButton(
                text = "Save File",
                onClick = onSaveClick,
                style = Premium3DButtonStyle.PRIMARY,
                icon = Icons.Outlined.Download,
                enabled = enabled,
                modifier = Modifier.weight(1f),
                testTag = "transfer_save_${format.name.lowercase()}"
            )
            Premium3DButton(
                text = "Share",
                onClick = onShareClick,
                style = Premium3DButtonStyle.SECONDARY,
                icon = Icons.Outlined.Share,
                enabled = enabled,
                modifier = Modifier.weight(1f),
                testTag = "transfer_share_${format.name.lowercase()}"
            )
        }
    }
}

private fun iconForExportFormat(format: ExportDataFormat): ImageVector = when (format) {
    ExportDataFormat.CSV -> Icons.Outlined.Description
    ExportDataFormat.EXCEL -> Icons.Outlined.TableChart
    ExportDataFormat.PDF -> Icons.Outlined.PictureAsPdf
    ExportDataFormat.PNG_IMAGES -> Icons.Outlined.FolderZip
}

private fun resolveDisplayName(context: android.content.Context, uri: Uri): String {
    return runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                cursor.getString(0)
            } else null
        }
    }.getOrNull() ?: uri.lastPathSegment.orEmpty()
}
