package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.qr.LinkRiskLevel
import com.example.domain.qr.LinkSafetyAnalyzer
import com.example.domain.qr.QrContentClassifier
import com.example.ui.theme.QrSwiftMono
import com.example.ui.theme.QrSwiftTokens
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberDark

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QrResultSheet(
    content: String,
    sourceLabel: String,
    timestampLabel: String? = null,
    onDismiss: () -> Unit,
    onLoadInGenerator: ((String) -> Unit)? = null,
    onFeedbackMessage: (String) -> Unit
) {
    val colors = QrSwiftTokens.colors
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val classification = remember(content) { QrContentClassifier.classify(content) }
    val utf8Bytes = remember(content) { QrContentClassifier.utf8ByteLength(content) }
    val linkSafety = remember(content, classification.normalizedUrl) {
        classification.normalizedUrl?.let { LinkSafetyAnalyzer.analyze(it) }
    }

    var isAllHighlighted by remember(content) { mutableStateOf(false) }
    var showOpenLinkConfirmation by remember(content) { mutableStateOf(false) }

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
                .testTag("qr_result_sheet")
        ) {
            // Header row with tactile 3D close button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.result_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.textPrimary
                    )
                    Text(
                        text = listOfNotNull(sourceLabel, timestampLabel).joinToString("  •  "),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
                Premium3DIconButton(
                    icon = Icons.Outlined.Close,
                    contentDescription = stringResource(R.string.action_close),
                    onClick = onDismiss,
                    tint = colors.textSecondary,
                    testTag = "result_close_button"
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Type & metrics badges
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusPillBadge(
                    text = classification.type.displayLabel,
                    containerColor = colors.accentSoft,
                    contentColor = colors.accentOnSoft
                )
                StatusPillBadge(
                    text = "${content.length} chars  •  $utf8Bytes B",
                    containerColor = colors.elevatedSurface,
                    contentColor = colors.textSecondary,
                    borderColor = colors.border
                )
            }

            // Security warning banner for suspicious URI schemes
            if (classification.isSuspiciousScheme) {
                Spacer(modifier = Modifier.height(12.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.destructiveSoft,
                    border = BorderStroke(1.dp, colors.destructive.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("unsafe_scheme_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.WarningAmber,
                            contentDescription = null,
                            tint = colors.destructive,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = stringResource(R.string.result_unsafe_scheme_warning),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.destructiveOnSoft
                        )
                    }
                }
            }

            // Offline link-safety check (no network): warns about shorteners, look-alike hosts, etc.
            if (linkSafety != null && !linkSafety.isClean) {
                val isHigh = linkSafety.level == LinkRiskLevel.HIGH
                Spacer(modifier = Modifier.height(12.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isHigh) colors.destructiveSoft else colors.accentSoft,
                    border = BorderStroke(
                        1.dp,
                        (if (isHigh) colors.destructive else colors.accent).copy(alpha = 0.4f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("link_safety_banner")
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.WarningAmber,
                                contentDescription = null,
                                tint = if (isHigh) colors.destructive else colors.accent,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = stringResource(
                                    if (isHigh) R.string.link_safety_title_high
                                    else R.string.link_safety_title_medium
                                ),
                                style = MaterialTheme.typography.labelLarge,
                                color = if (isHigh) colors.destructiveOnSoft else colors.accentOnSoft
                            )
                        }
                        linkSafety.reasons.forEach { reason ->
                            Text(
                                text = "•  ${reason.message}",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isHigh) colors.destructiveOnSoft else colors.accentOnSoft,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Selection toolbar hint + Select All button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.result_selection_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                TextButton(
                    onClick = {
                        isAllHighlighted = !isAllHighlighted
                        if (isAllHighlighted) {
                            onFeedbackMessage("All text selected — tap Copy or Share")
                        }
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("result_select_all_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.SelectAll,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (isAllHighlighted) "Selected" else stringResource(R.string.action_select_all),
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.accent
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Elevated 3D Result Card with native Jetpack Compose SelectionContainer
            // Preserves exact original formatting, line breaks, Hindi, Urdu, Unicode, and emojis.
            Premium3DCard(
                cornerRadius = 18.dp,
                elevation = 5.dp,
                borderColor = if (isAllHighlighted) colors.accent else colors.border,
                contentPadding = PaddingValues(0.dp),
                modifier = Modifier.heightIn(min = 116.dp, max = 280.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp)
                ) {
                    val highlightColor = colors.accent.copy(alpha = 0.22f)
                    val displayString = remember(content, isAllHighlighted, highlightColor) {
                        buildAnnotatedString {
                            if (isAllHighlighted) {
                                withStyle(SpanStyle(background = highlightColor)) {
                                    append(content)
                                }
                            } else {
                                append(content)
                            }
                        }
                    }

                    SelectionContainer(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("result_selectable_text")
                    ) {
                        Text(
                            text = displayString,
                            style = if (classification.isSafeOpenableUrl) {
                                MaterialTheme.typography.bodyLarge.copy(fontFamily = QrSwiftMono)
                            } else {
                                MaterialTheme.typography.bodyLarge
                            },
                            color = colors.textPrimary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Primary actions: Copy + Share
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Premium3DButton(
                    text = stringResource(R.string.action_copy),
                    icon = Icons.Outlined.ContentCopy,
                    style = Premium3DButtonStyle.PRIMARY,
                    onClick = {
                        if (AndroidIntentHelper.copyTextToClipboard(context, "BigBee Picker", content)) {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onFeedbackMessage(context.getString(R.string.generator_copied))
                        }
                    },
                    testTag = "result_copy_button",
                    modifier = Modifier.weight(1f)
                )
                Premium3DButton(
                    text = stringResource(R.string.action_share),
                    icon = Icons.Outlined.Share,
                    style = Premium3DButtonStyle.SECONDARY,
                    onClick = { AndroidIntentHelper.sharePlainText(context, content) },
                    testTag = "result_share_button",
                    modifier = Modifier.weight(1f)
                )
            }

            // Secondary actions: Explicit Open Link (safe URLs only) & Load in Generator
            if (classification.isSafeOpenableUrl || onLoadInGenerator != null) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (classification.isSafeOpenableUrl) {
                        Premium3DButton(
                            text = stringResource(R.string.action_open_link),
                            icon = Icons.Outlined.OpenInBrowser,
                            style = Premium3DButtonStyle.SECONDARY,
                            onClick = { showOpenLinkConfirmation = true },
                            testTag = "result_open_link_button",
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (onLoadInGenerator != null) {
                        Premium3DButton(
                            text = stringResource(R.string.action_generate_qr),
                            icon = Icons.Outlined.QrCode2,
                            style = Premium3DButtonStyle.SECONDARY,
                            onClick = {
                                onLoadInGenerator(content)
                                onDismiss()
                            },
                            testTag = "result_regenerate_button",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }

    if (showOpenLinkConfirmation && classification.normalizedUrl != null) {
        AlertDialog(
            onDismissRequest = { showOpenLinkConfirmation = false },
            containerColor = colors.elevatedSurface,
            icon = {
                Icon(
                    imageVector = Icons.Outlined.OpenInBrowser,
                    contentDescription = null,
                    tint = if (colors.isDark) WarningAmberDark else WarningAmber
                )
            },
            title = {
                Text(
                    text = stringResource(R.string.result_open_link_confirm_title),
                    color = colors.textPrimary
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(R.string.result_open_link_confirm_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary
                    )
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = colors.secondarySurface,
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = classification.normalizedUrl,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = QrSwiftMono),
                            color = colors.textPrimary,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showOpenLinkConfirmation = false
                        val opened = AndroidIntentHelper.openVerifiedHttpUrl(
                            context,
                            classification.normalizedUrl
                        )
                        if (!opened) {
                            onFeedbackMessage("No browser found to open this link.")
                        }
                    },
                    modifier = Modifier.testTag("confirm_open_link_button")
                ) {
                    Text(
                        text = stringResource(R.string.action_open_link),
                        color = colors.accent
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showOpenLinkConfirmation = false }) {
                    Text(
                        text = stringResource(R.string.action_cancel),
                        color = colors.textSecondary
                    )
                }
            }
        )
    }
}
