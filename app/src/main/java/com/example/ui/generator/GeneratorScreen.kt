package com.example.ui.generator

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.OpenInFull
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.domain.qr.QrTemplates
import com.example.domain.qr.QrErrorCorrection
import com.example.ui.components.AndroidIntentHelper
import com.example.ui.components.IosSegmentedControl
import com.example.ui.components.Premium3DButton
import com.example.ui.components.Premium3DButtonStyle
import com.example.ui.components.Premium3DCard
import com.example.ui.components.Premium3DIconButton
import com.example.ui.components.Premium3DInput
import com.example.ui.components.Premium3DQRPreviewCard
import com.example.ui.components.StatusPillBadge
import com.example.ui.components.SwiftTopHeader
import com.example.ui.components.atmosphericBackdrop
import com.example.ui.theme.QrSwiftMono
import com.example.ui.theme.QrSwiftTokens

@Composable
fun GeneratorScreen(
    viewModel: GeneratorViewModel,
    onOpenSettings: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = QrSwiftTokens.colors
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showFullResultSheet by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.snackbarMessage) {
        val msg = uiState.snackbarMessage
        if (msg != null) {
            onShowMessage(msg)
            viewModel.consumeSnackbar()
        }
    }

    LaunchedEffect(uiState.pendingShareUri) {
        val uri = uiState.pendingShareUri
        if (uri != null) {
            AndroidIntentHelper.shareFileUri(
                context = context,
                uri = uri,
                mimeType = "image/png",
                chooserTitle = "Share QR Code Image"
            )
            viewModel.consumeShareUri()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .atmosphericBackdrop(colors)
    ) {
        SwiftTopHeader(
            title = stringResource(R.string.generator_title),
            subtitle = stringResource(R.string.generator_subtitle),
            onOpenSettings = onOpenSettings
        )
        HorizontalDivider(color = colors.border.copy(alpha = 0.45f))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp)
                .widthIn(max = 640.dp)
                .align(Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Text-to-QR / URL-to-QR mode selector
            IosSegmentedControl(
                items = GeneratorMode.entries,
                selectedItem = uiState.mode,
                itemLabel = { it.label },
                onItemSelected = viewModel::setMode,
                itemTestTagPrefix = "generator_mode"
            )

            // Elevated 3D Input Card (multiline long text + Hindi/Urdu/Unicode + URLs)
            Premium3DCard(
                cornerRadius = 18.dp,
                elevation = 4.dp,
                contentPadding = PaddingValues(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(
                            if (uiState.mode == GeneratorMode.URL) {
                                R.string.generator_url_label
                            } else {
                                R.string.generator_input_label
                            }
                        ),
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.textPrimary
                    )

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(
                            onClick = {
                                val clip = AndroidIntentHelper.readTextFromClipboard(context)
                                if (!clip.isNullOrEmpty()) {
                                    viewModel.onInputChanged(clip)
                                } else {
                                    onShowMessage("Clipboard is empty")
                                }
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("generator_paste_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ContentPaste,
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.action_paste),
                                color = colors.accent,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }

                        if (uiState.inputText.isNotEmpty()) {
                            IconButton(
                                onClick = { viewModel.clearInput() },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("generator_clear_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = stringResource(R.string.action_clear),
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                Premium3DInput(
                    value = uiState.inputText,
                    onValueChange = viewModel::onInputChanged,
                    placeholder = stringResource(
                        if (uiState.mode == GeneratorMode.URL) {
                            R.string.generator_url_placeholder
                        } else {
                            R.string.generator_input_placeholder
                        }
                    ),
                    textStyle = if (uiState.mode == GeneratorMode.URL) {
                        MaterialTheme.typography.bodyLarge.copy(fontFamily = QrSwiftMono)
                    } else {
                        MaterialTheme.typography.bodyLarge
                    },
                    minLines = if (uiState.mode == GeneratorMode.URL) 1 else 2,
                    maxLines = if (uiState.mode == GeneratorMode.URL) 3 else 6,
                    keyboardOptions = if (uiState.mode == GeneratorMode.URL) {
                        KeyboardOptions(
                            keyboardType = KeyboardType.Uri,
                            imeAction = ImeAction.Done
                        )
                    } else {
                        KeyboardOptions(keyboardType = KeyboardType.Text)
                    },
                    isError = uiState.errorMessage != null,
                    testTag = "generator_text_input",
                    modifier = Modifier.heightIn(min = if (uiState.mode == GeneratorMode.URL) 52.dp else 84.dp)
                )

                if (uiState.mode == GeneratorMode.TEXT) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = stringResource(R.string.generator_templates_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.textSecondary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        QrTemplates.Kind.entries.forEach { kind ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = colors.secondarySurface,
                                border = BorderStroke(1.dp, colors.border),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { viewModel.onInputChanged(kind.skeleton) }
                                    .testTag("template_chip_${kind.name}")
                            ) {
                                Text(
                                    text = kind.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.textPrimary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                }

                if (uiState.mode == GeneratorMode.URL) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("https://", "www.", ".com", ".org", ".io").forEach { token ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = colors.secondarySurface,
                                border = BorderStroke(1.dp, colors.border),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { viewModel.insertUrlToken(token) }
                                    .testTag("url_chip_$token")
                            ) {
                                Text(
                                    text = token,
                                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = QrSwiftMono),
                                    color = colors.textPrimary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                    if (uiState.urlHintWarning != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = uiState.urlHintWarning.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                QuickQrTypes(onUse = viewModel::onInputChanged)

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "${stringResource(R.string.generator_ec_label)} (${uiState.errorCorrection.description})",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                    Text(
                        text = "${uiState.utf8ByteCount} / ${uiState.maxUtf8Bytes} B",
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = QrSwiftMono),
                        color = if (uiState.utf8ByteCount > uiState.maxUtf8Bytes) {
                            colors.destructive
                        } else {
                            colors.textMuted
                        }
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
                IosSegmentedControl(
                    items = QrErrorCorrection.entries,
                    selectedItem = uiState.errorCorrection,
                    itemLabel = { it.label },
                    onItemSelected = viewModel::onErrorCorrectionChanged,
                    itemTestTagPrefix = "ec_level"
                )
            }

            // Elevated 3D QR Showcase Card (QR image itself strictly flat, pure white quiet zone, sharp & scannable)
            Premium3DCard(
                cornerRadius = 22.dp,
                elevation = 7.dp,
                contentPadding = PaddingValues(18.dp),
                testTag = "generator_preview_card"
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    StatusPillBadge(
                        text = if (uiState.inputText.isEmpty()) "Live Preview" else uiState.contentType.displayLabel,
                        containerColor = colors.accentSoft,
                        contentColor = colors.accentOnSoft
                    )
                    if (uiState.qrBitmap != null) {
                        TextButton(
                            onClick = { showFullResultSheet = true },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("generator_full_preview_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.OpenInFull,
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = stringResource(R.string.action_enlarge),
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.accent
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Premium3DQRPreviewCard(
                    bitmap = uiState.qrBitmap,
                    isGenerating = uiState.isGenerating,
                    errorMessage = uiState.errorMessage,
                    emptyHint = stringResource(R.string.generator_empty_preview),
                    previewSize = 220.dp,
                    onQrClick = if (uiState.qrBitmap != null) {
                        { showFullResultSheet = true }
                    } else null
                )

                Spacer(modifier = Modifier.height(18.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Premium3DButton(
                        text = stringResource(R.string.action_save_png),
                        icon = Icons.Outlined.Download,
                        style = Premium3DButtonStyle.PRIMARY,
                        enabled = uiState.qrBitmap != null && !uiState.isExporting,
                        onClick = { viewModel.savePngToGallery() },
                        testTag = "generator_save_png_button",
                        modifier = Modifier.weight(1f)
                    )
                    Premium3DButton(
                        text = stringResource(R.string.action_share),
                        icon = Icons.Outlined.Share,
                        style = Premium3DButtonStyle.SECONDARY,
                        enabled = uiState.qrBitmap != null && !uiState.isExporting,
                        onClick = { viewModel.prepareSharePng() },
                        testTag = "generator_share_button",
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Premium3DButton(
                        text = stringResource(R.string.action_copy),
                        icon = Icons.Outlined.ContentCopy,
                        style = Premium3DButtonStyle.SECONDARY,
                        enabled = uiState.inputText.isNotEmpty(),
                        onClick = {
                            if (AndroidIntentHelper.copyTextToClipboard(context, "QR Content", uiState.inputText)) {
                                onShowMessage(context.getString(R.string.generator_copied))
                            }
                        },
                        testTag = "generator_copy_button",
                        modifier = Modifier.weight(1f)
                    )
                    Premium3DButton(
                        text = "Save History",
                        icon = Icons.Outlined.BookmarkAdd,
                        style = Premium3DButtonStyle.SECONDARY,
                        enabled = uiState.qrBitmap != null,
                        onClick = { viewModel.saveCurrentToHistory() },
                        testTag = "generator_save_history_button",
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
        }
    }

    // Elevated Generated QR Result Modal Sheet
    val bitmapForSheet = uiState.qrBitmap
    if (showFullResultSheet && bitmapForSheet != null) {
        GeneratedQrResultSheet(
            bitmap = bitmapForSheet,
            content = uiState.inputText,
            contentTypeLabel = uiState.contentType.displayLabel,
            onDismiss = { showFullResultSheet = false },
            onSavePng = { viewModel.savePngToGallery() },
            onSharePng = { viewModel.prepareSharePng() },
            onCopyContent = {
                if (AndroidIntentHelper.copyTextToClipboard(context, "QR Content", uiState.inputText)) {
                    onShowMessage(context.getString(R.string.generator_copied))
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GeneratedQrResultSheet(
    bitmap: Bitmap,
    content: String,
    contentTypeLabel: String,
    onDismiss: () -> Unit,
    onSavePng: () -> Unit,
    onSharePng: () -> Unit,
    onCopyContent: () -> Unit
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
                .testTag("generated_qr_result_sheet"),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Generated QR Result",
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.textPrimary
                    )
                    Text(
                        text = contentTypeLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
                Premium3DIconButton(
                    icon = Icons.Outlined.Close,
                    contentDescription = stringResource(R.string.action_close),
                    onClick = onDismiss,
                    tint = colors.textSecondary,
                    testTag = "generated_qr_result_close_button"
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Sharp, completely flat QR code inside elevated white quiet zone pedestal
            Premium3DQRPreviewCard(
                bitmap = bitmap,
                isGenerating = false,
                errorMessage = null,
                emptyHint = "",
                previewSize = 256.dp,
                imageTestTag = "generated_result_qr_image"
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Original generated QR data with native text selection
            Premium3DCard(
                cornerRadius = 16.dp,
                elevation = 3.dp,
                contentPadding = PaddingValues(14.dp),
                modifier = Modifier.heightIn(max = 128.dp)
            ) {
                Box(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    SelectionContainer {
                        Text(
                            text = content,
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
                Premium3DButton(
                    text = stringResource(R.string.action_save_png),
                    icon = Icons.Outlined.Download,
                    style = Premium3DButtonStyle.PRIMARY,
                    onClick = onSavePng,
                    modifier = Modifier.weight(1f)
                )
                Premium3DButton(
                    text = stringResource(R.string.action_share),
                    icon = Icons.Outlined.Share,
                    style = Premium3DButtonStyle.SECONDARY,
                    onClick = onSharePng,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Premium3DButton(
                text = stringResource(R.string.action_copy),
                icon = Icons.Outlined.ContentCopy,
                style = Premium3DButtonStyle.SECONDARY,
                onClick = onCopyContent,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
