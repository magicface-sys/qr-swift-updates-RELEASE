package com.example.ui.history

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.HistoryEntity
import com.example.data.local.HistorySource
import com.example.domain.qr.QrContentType
import com.example.ui.components.IosSegmentedControl
import com.example.ui.components.Premium3DIconButton
import com.example.ui.components.Premium3DInput
import com.example.ui.components.QrResultSheet
import com.example.ui.components.SwiftEmptyState
import com.example.ui.components.SwiftTopHeader
import com.example.ui.components.atmosphericBackdrop
import com.example.ui.theme.PureWhite
import com.example.ui.theme.QrSwiftTokens
import com.example.ui.theme.RecentTileEnd
import com.example.ui.theme.RecentTileStart
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HistoryScreen(
    viewModel: HistoryViewModel,
    onOpenSettings: () -> Unit,
    onLoadInGenerator: (String) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = QrSwiftTokens.colors
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var showClearConfirm by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .atmosphericBackdrop(colors)
    ) {
        SwiftTopHeader(
            title = stringResource(R.string.history_title),
            subtitle = if (uiState.totalCount == 0) {
                stringResource(R.string.history_subtitle)
            } else {
                "${uiState.totalCount} saved locally"
            },
            onOpenSettings = onOpenSettings,
            trailingContent = if (uiState.totalCount > 0) {
                {
                    Premium3DIconButton(
                        icon = Icons.Outlined.DeleteSweep,
                        contentDescription = stringResource(R.string.history_clear_all),
                        tint = colors.destructive,
                        onClick = { showClearConfirm = true },
                        testTag = "history_clear_all_button"
                    )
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
            if (uiState.totalCount > 0) {
                Premium3DInput(
                    value = uiState.searchQuery,
                    onValueChange = viewModel::onSearchQueryChanged,
                    placeholder = stringResource(R.string.history_search_placeholder),
                    singleLine = true,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = null,
                            tint = colors.textSecondary
                        )
                    },
                    trailingIcon = if (uiState.searchQuery.isNotEmpty()) {
                        {
                            IconButton(
                                onClick = { viewModel.onSearchQueryChanged("") },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = stringResource(R.string.action_clear),
                                    tint = colors.textSecondary
                                )
                            }
                        }
                    } else null,
                    testTag = "history_search_input"
                )

                Spacer(modifier = Modifier.height(12.dp))

                androidx.compose.foundation.layout.Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HistoryFilter.entries.forEachIndexed { index, filter ->
                        val selected = filter == uiState.activeFilter
                        androidx.compose.material3.Surface(
                            onClick = { viewModel.onFilterSelected(filter) },
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(50),
                            color = if (selected) colors.primarySurface else androidx.compose.ui.graphics.Color(0xFF071A3B),
                            shadowElevation = if (selected) 3.dp else 6.dp,
                            modifier = Modifier.testTag("history_filter_$index")
                        ) {
                            Text(
                                text = filter.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) colors.textPrimary else androidx.compose.ui.graphics.Color.White,
                                modifier = Modifier.padding(horizontal = 22.dp, vertical = 12.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
            }

            if (uiState.items.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    SwiftEmptyState(
                        icon = Icons.Outlined.History,
                        title = if (uiState.totalCount == 0) {
                            stringResource(R.string.history_empty_title)
                        } else {
                            "No Matching Entries"
                        },
                        body = if (uiState.totalCount == 0) {
                            stringResource(R.string.history_empty_body)
                        } else {
                            "Try clearing your search or switching filters."
                        }
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .testTag("history_list"),
                    contentPadding = PaddingValues(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(
                        items = uiState.items,
                        key = { it.id }
                    ) { entry ->
                        HistoryItemCard(
                            entry = entry,
                            onClick = { viewModel.openEntry(entry) },
                            onDelete = {
                                viewModel.deleteEntry(entry.id)
                                onShowMessage("Entry deleted")
                            }
                        )
                    }
                }
            }
        }
    }

    val selected = uiState.selectedEntry
    if (selected != null) {
        val timeText = remember(selected.createdAt) {
            SimpleDateFormat("MMM d, yyyy • h:mm a", Locale.getDefault()).format(Date(selected.createdAt))
        }
        QrResultSheet(
            content = selected.content,
            sourceLabel = sourceDisplayLabel(selected.source),
            timestampLabel = timeText,
            onDismiss = viewModel::dismissEntry,
            onLoadInGenerator = onLoadInGenerator,
            onFeedbackMessage = onShowMessage
        )
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            containerColor = colors.elevatedSurface,
            title = {
                Text(
                    text = stringResource(R.string.history_clear_confirm_title),
                    color = colors.textPrimary
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.history_clear_confirm_body),
                    color = colors.textSecondary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearConfirm = false
                        viewModel.clearAllHistory()
                        onShowMessage("History cleared")
                    },
                    modifier = Modifier.testTag("confirm_clear_history_button")
                ) {
                    Text(
                        text = stringResource(R.string.history_clear_all),
                        color = colors.destructive
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text(
                        text = stringResource(R.string.action_cancel),
                        color = colors.textSecondary
                    )
                }
            }
        )
    }
}

/**
 * Lightweight elevated history row — intentionally avoids heavy shadows inside LazyColumn
 * to keep scrolling silky smooth on budget Android devices.
 */
@Composable
private fun HistoryItemCard(
    entry: HistoryEntity,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = QrSwiftTokens.colors
    val formattedDate = remember(entry.createdAt) {
        SimpleDateFormat("MMM d • h:mm a", Locale.getDefault()).format(Date(entry.createdAt))
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = colors.elevatedSurface,
        border = BorderStroke(1.dp, colors.border),
        shadowElevation = if (colors.isDark) 0.dp else 1.5.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .testTag("history_item_${entry.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(
                        Brush.verticalGradient(colors = listOf(RecentTileStart, RecentTileEnd))
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = typeIconFor(entry.contentType),
                    contentDescription = entry.contentType,
                    tint = PureWhite,
                    modifier = Modifier.size(21.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.content.replace("\n", " "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = sourceIconFor(entry.source),
                        contentDescription = null,
                        tint = colors.textMuted,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "${sourceDisplayLabel(entry.source)}  •  $formattedDate",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            IconButton(
                onClick = onDelete,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("history_delete_${entry.id}")
            ) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = stringResource(R.string.action_delete),
                    tint = colors.textSecondary
                )
            }
        }
    }
}

private fun typeIconFor(contentType: String): ImageVector = when (contentType) {
    QrContentType.URL.name -> Icons.Outlined.Language
    QrContentType.EMAIL.name -> Icons.Outlined.Email
    QrContentType.PHONE.name -> Icons.Outlined.Phone
    QrContentType.WIFI.name -> Icons.Outlined.Wifi
    else -> Icons.Outlined.TextFields
}

private fun sourceIconFor(source: String): ImageVector = when (source) {
    HistorySource.SCANNED_CAMERA.name -> Icons.Outlined.QrCodeScanner
    HistorySource.SCANNED_GALLERY.name -> Icons.Outlined.PhotoLibrary
    else -> Icons.Outlined.QrCode2
}

private fun sourceDisplayLabel(source: String): String = when (source) {
    HistorySource.SCANNED_CAMERA.name -> "Camera Scan"
    HistorySource.SCANNED_GALLERY.name -> "Gallery Scan"
    HistorySource.GENERATED.name -> "Generated"
    else -> "Saved"
}
