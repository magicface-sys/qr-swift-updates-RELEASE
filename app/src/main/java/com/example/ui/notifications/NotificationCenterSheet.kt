package com.example.ui.notifications

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.notifications.AppNotification
import com.example.data.notifications.NotificationCategory
import com.example.data.notifications.NotificationTarget
import com.example.ui.components.Premium3DCard
import com.example.ui.components.StatusPillBadge
import com.example.ui.theme.QrSwiftTokens
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationCenterSheet(
    uiState: NotificationUiState,
    onSelectCategory: (NotificationCategory?) -> Unit,
    onMarkAsRead: (Long) -> Unit,
    onMarkAllAsRead: () -> Unit,
    onDismissItem: (Long) -> Unit,
    onClearAll: () -> Unit,
    onOpenSettings: () -> Unit,
    onNavigateTarget: (NotificationTarget) -> Unit,
    onDismissSheet: () -> Unit
) {
    val colors = QrSwiftTokens.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showClearConfirm by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismissSheet,
        sheetState = sheetState,
        containerColor = colors.primarySurface,
        contentColor = colors.textPrimary,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        modifier = Modifier.testTag("notification_center_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            // Top Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = stringResource(R.string.notifications_center_title),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = colors.textPrimary
                    )
                    if (uiState.unreadCount > 0) {
                        StatusPillBadge(
                            text = "${uiState.unreadCount} unread",
                            containerColor = colors.destructiveSoft,
                            contentColor = colors.destructiveOnSoft,
                            borderColor = colors.destructive.copy(alpha = 0.35f)
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = {
                            onDismissSheet()
                            onOpenSettings()
                        },
                        modifier = Modifier.testTag("notification_center_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = stringResource(R.string.notifications_open_settings_desc),
                            tint = colors.textSecondary
                        )
                    }
                    IconButton(
                        onClick = onDismissSheet,
                        modifier = Modifier.testTag("notification_center_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = stringResource(R.string.action_close),
                            tint = colors.textSecondary
                        )
                    }
                }
            }

            // Category Filter Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(top = 6.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                NotificationFilterChip(
                    label = "All (${uiState.notifications.size})",
                    selected = uiState.selectedCategory == null,
                    onClick = { onSelectCategory(null) },
                    testTag = "notification_filter_all"
                )
                NotificationCategory.entries.forEach { category ->
                    val count = uiState.notifications.count { it.category == category }
                    NotificationFilterChip(
                        label = if (count > 0) "${shortCategoryTitle(category)} ($count)" else shortCategoryTitle(category),
                        selected = uiState.selectedCategory == category,
                        onClick = { onSelectCategory(category) },
                        testTag = "notification_filter_${category.name}"
                    )
                }
            }

            // Bulk Action Row
            AnimatedVisibility(
                visible = uiState.notifications.isNotEmpty(),
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onMarkAllAsRead,
                        enabled = uiState.unreadCount > 0,
                        modifier = Modifier.testTag("notification_mark_all_read_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DoneAll,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(text = stringResource(R.string.notifications_mark_all_read))
                    }

                    TextButton(
                        onClick = { showClearConfirm = true },
                        modifier = Modifier.testTag("notification_clear_all_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = null,
                            tint = colors.destructive,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.notifications_clear_all),
                            color = colors.destructive
                        )
                    }
                }
            }

            if (!uiState.preferences.masterEnabled) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.secondarySurface,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Notifications are currently paused in settings.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = {
                                onDismissSheet()
                                onOpenSettings()
                            }
                        ) {
                            Text("Enable")
                        }
                    }
                }
            }

            // Main Body States
            when {
                uiState.isLoading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp)
                            .testTag("notification_loading_indicator"),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = colors.accent)
                    }
                }

                uiState.errorMessage != null -> {
                    Premium3DCard(
                        containerColor = colors.destructiveSoft,
                        borderColor = colors.destructive.copy(alpha = 0.4f),
                        testTag = "notification_error_banner"
                    ) {
                        Text(
                            text = "Could not load notifications",
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.destructiveOnSoft
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = uiState.errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.destructiveOnSoft
                        )
                    }
                }

                uiState.filteredNotifications.isEmpty() -> {
                    NotificationEmptyState(
                        isFiltered = uiState.selectedCategory != null,
                        onClearFilter = { onSelectCategory(null) }
                    )
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 160.dp, max = 430.dp)
                            .testTag("notification_list"),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 8.dp)
                    ) {
                        items(
                            items = uiState.filteredNotifications,
                            key = { it.id }
                        ) { notification ->
                            NotificationItemCard(
                                notification = notification,
                                onClick = {
                                    if (!notification.isRead) {
                                        onMarkAsRead(notification.id)
                                    }
                                    if (notification.navigationTarget != NotificationTarget.NONE) {
                                        onDismissSheet()
                                        onNavigateTarget(notification.navigationTarget)
                                    }
                                },
                                onDismiss = { onDismissItem(notification.id) }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            containerColor = colors.elevatedSurface,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textSecondary,
            title = { Text(stringResource(R.string.notifications_clear_confirm_title)) },
            text = { Text(stringResource(R.string.notifications_clear_confirm_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearConfirm = false
                        onClearAll()
                    },
                    modifier = Modifier.testTag("notification_clear_confirm_button")
                ) {
                    Text(
                        text = stringResource(R.string.notifications_clear_all),
                        color = colors.destructive,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showClearConfirm = false },
                    modifier = Modifier.testTag("notification_clear_cancel_button")
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun NotificationFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val colors = QrSwiftTokens.colors
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1
            )
        },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = colors.accentSoft,
            selectedLabelColor = colors.accentOnSoft,
            containerColor = colors.elevatedSurface,
            labelColor = colors.textSecondary
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = colors.border,
            selectedBorderColor = colors.accent.copy(alpha = 0.55f)
        ),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag(testTag)
    )
}

@Composable
private fun NotificationItemCard(
    notification: AppNotification,
    onClick: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = QrSwiftTokens.colors
    val style = categoryVisualStyle(notification.category)
    val timestampLabel = remember(notification.timestampMs) {
        formatNotificationTime(notification.timestampMs)
    }

    val cardContainer = if (notification.isRead) {
        colors.secondarySurface
    } else {
        colors.elevatedSurface
    }
    val cardBorder = if (notification.isRead) {
        colors.border
    } else if (notification.category == NotificationCategory.SECURITY) {
        colors.destructive.copy(alpha = 0.55f)
    } else {
        colors.accent.copy(alpha = 0.5f)
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = cardContainer,
        border = BorderStroke(if (notification.isRead) 1.dp else 1.4.dp, cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("notification_item_${notification.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.Top
        ) {
            // Category Icon Pill
            Surface(
                shape = CircleShape,
                color = style.containerColor,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = style.icon,
                        contentDescription = notification.category.title,
                        tint = style.contentColor,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (!notification.isRead) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(
                                    if (notification.category == NotificationCategory.SECURITY) {
                                        colors.destructive
                                    } else {
                                        colors.accent
                                    }
                                )
                        )
                    }
                    Text(
                        text = notification.title,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = if (notification.isRead) FontWeight.Medium else FontWeight.Bold
                        ),
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }

                Text(
                    text = notification.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (notification.isRead) colors.textMuted else colors.textSecondary,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 2.dp)
                ) {
                    Text(
                        text = shortCategoryTitle(notification.category),
                        style = MaterialTheme.typography.labelSmall,
                        color = style.contentColor
                    )
                    Text(
                        text = "•",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textMuted
                    )
                    Text(
                        text = timestampLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textMuted
                    )
                }
            }

            IconButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("notification_dismiss_${notification.id}")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = stringResource(R.string.notifications_dismiss_item_desc),
                    tint = colors.textMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun NotificationEmptyState(
    isFiltered: Boolean,
    onClearFilter: () -> Unit
) {
    val colors = QrSwiftTokens.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 28.dp, horizontal = 16.dp)
            .testTag("notification_empty_state"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier.size(96.dp),
            contentAlignment = Alignment.Center
        ) {
            val haloColor = colors.accentSoft
            val ringColor = colors.accent.copy(alpha = 0.22f)
            Canvas(modifier = Modifier.matchParentSize()) {
                val center = Offset(size.width / 2f, size.height / 2f)
                drawCircle(color = haloColor, radius = size.minDimension * 0.44f, center = center)
                drawCircle(
                    color = ringColor,
                    radius = size.minDimension * 0.34f,
                    center = center
                )
            }
            Icon(
                imageVector = Icons.Outlined.NotificationsNone,
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(40.dp)
            )
        }

        Text(
            text = if (isFiltered) "No Alerts in This Category" else stringResource(R.string.notifications_empty_title),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = colors.textPrimary,
            textAlign = TextAlign.Center
        )
        Text(
            text = if (isFiltered) {
                "Switch back to All to inspect other BigBee Picker activity alerts."
            } else {
                stringResource(R.string.notifications_empty_body)
            },
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
            textAlign = TextAlign.Center
        )
        if (isFiltered) {
            TextButton(onClick = onClearFilter) {
                Text("Show All Notifications")
            }
        }
    }
}

private data class CategoryVisualStyle(
    val icon: ImageVector,
    val containerColor: Color,
    val contentColor: Color
)

@Composable
private fun categoryVisualStyle(category: NotificationCategory): CategoryVisualStyle {
    val colors = QrSwiftTokens.colors
    return when (category) {
        NotificationCategory.SECURITY -> CategoryVisualStyle(
            icon = Icons.Outlined.Security,
            containerColor = colors.destructiveSoft,
            contentColor = colors.destructiveOnSoft
        )
        NotificationCategory.SCAN_CREATE -> CategoryVisualStyle(
            icon = Icons.Outlined.QrCode2,
            containerColor = colors.accentSoft,
            contentColor = colors.accentOnSoft
        )
        NotificationCategory.BACKUP_IMPORT_SYNC -> CategoryVisualStyle(
            icon = Icons.Outlined.Backup,
            containerColor = colors.successSoft,
            contentColor = colors.successOnSoft
        )
        NotificationCategory.ACCOUNT -> CategoryVisualStyle(
            icon = Icons.Outlined.AccountCircle,
            containerColor = colors.accentSoft,
            contentColor = colors.accentOnSoft
        )
        NotificationCategory.TIPS_UPDATES -> CategoryVisualStyle(
            icon = Icons.Outlined.AutoAwesome,
            containerColor = colors.secondarySurface,
            contentColor = colors.secondaryAccent
        )
    }
}

private fun shortCategoryTitle(category: NotificationCategory): String = when (category) {
    NotificationCategory.SECURITY -> "Security"
    NotificationCategory.SCAN_CREATE -> "Scan & Create"
    NotificationCategory.BACKUP_IMPORT_SYNC -> "Backup & Sync"
    NotificationCategory.ACCOUNT -> "Account"
    NotificationCategory.TIPS_UPDATES -> "Tips & Updates"
}

private fun formatNotificationTime(timestampMs: Long): String {
    val delta = System.currentTimeMillis() - timestampMs
    return when {
        delta < 60_000L -> "Just now"
        delta < 3_600_000L -> "${(delta / 60_000L).coerceAtLeast(1)}m ago"
        delta < 86_400_000L -> "${(delta / 3_600_000L).coerceAtLeast(1)}h ago"
        else -> SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(timestampMs))
    }
}
