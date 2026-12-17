package com.example.ui.notifications

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.notifications.AppNotificationEntity
import com.example.data.notifications.NotificationCategory
import com.example.ui.components.Premium3DIconButton
import com.example.ui.theme.QrSwiftTokens
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationCenterSheet(
    notifications: List<AppNotificationEntity>,
    onMarkRead: (Long) -> Unit,
    onMarkAllRead: () -> Unit,
    onDelete: (Long) -> Unit,
    onClearAll: () -> Unit,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = QrSwiftTokens.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val unread = notifications.count { !it.isRead }
    val uriHandler = LocalUriHandler.current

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
                .testTag("notification_center_sheet")
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Notifications",
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.textPrimary
                    )
                    Text(
                        text = if (unread > 0) "$unread unread" else "You're all caught up",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
                Premium3DIconButton(
                    icon = Icons.Outlined.Settings,
                    contentDescription = "Notification settings",
                    onClick = onOpenSettings,
                    tint = colors.textSecondary,
                    testTag = "notification_settings_button"
                )
                Premium3DIconButton(
                    icon = Icons.Outlined.Close,
                    contentDescription = "Close",
                    onClick = onDismiss,
                    tint = colors.textSecondary,
                    testTag = "notification_close_button"
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (notifications.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ActionChip(
                        icon = Icons.Outlined.DoneAll,
                        label = "Mark all read",
                        enabled = unread > 0,
                        onClick = onMarkAllRead,
                        testTag = "notification_mark_all_read"
                    )
                    ActionChip(
                        icon = Icons.Outlined.DeleteSweep,
                        label = "Clear all",
                        enabled = true,
                        onClick = onClearAll,
                        testTag = "notification_clear_all"
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
            }

            if (notifications.isEmpty()) {
                EmptyState()
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 480.dp)
                        .testTag("notification_list"),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(notifications, key = { it.id }) { item ->
                        NotificationRow(
                            item = item,
                            onClick = {
                                if (!item.isRead) onMarkRead(item.id)
                                item.actionUrl
                                    ?.takeIf { it.startsWith("https://") }
                                    ?.let { runCatching { uriHandler.openUri(it) } }
                            },
                            onDelete = { onDelete(item.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ActionChip(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val colors = QrSwiftTokens.colors
    val contentColor = if (enabled) colors.accentOnSoft else colors.textMuted
    Surface(
        shape = RoundedCornerShape(100.dp),
        color = if (enabled) colors.accentSoft else colors.elevatedSurface,
        border = BorderStroke(1.dp, colors.border),
        modifier = Modifier
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = contentColor
            )
        }
    }
}

@Composable
private fun EmptyState() {
    val colors = QrSwiftTokens.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 36.dp)
            .testTag("notification_empty_state"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = Icons.Outlined.NotificationsNone,
            contentDescription = null,
            tint = colors.textMuted,
            modifier = Modifier.size(44.dp)
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "No notifications yet",
            style = MaterialTheme.typography.titleSmall,
            color = colors.textPrimary
        )
        Text(
            text = "Scan alerts, exports and account updates will show up here.",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )
    }
}

@Composable
private fun NotificationRow(
    item: AppNotificationEntity,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = QrSwiftTokens.colors
    val category = NotificationCategory.fromNameOrDefault(item.category)
    val (icon, tint, soft) = categoryStyle(category)

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (item.isRead) colors.elevatedSurface else colors.accentSoft.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, if (item.isRead) colors.border else colors.accent.copy(alpha = 0.3f)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("notification_item_${item.id}")
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.Top
        ) {
            Surface(shape = CircleShape, color = soft, modifier = Modifier.size(38.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = if (item.isRead) FontWeight.Medium else FontWeight.Bold
                        ),
                        color = colors.textPrimary,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (!item.isRead) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .background(colors.accent, CircleShape)
                        )
                    }
                }
                if (item.message.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = item.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
                if (item.actionUrl != null) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Tap to view release notes",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.accent
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "${category.label} • ${formatTime(item.createdAt)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted
                )
            }
            Premium3DIconButton(
                icon = Icons.Outlined.Close,
                contentDescription = "Dismiss notification",
                onClick = onDelete,
                tint = colors.textMuted,
                containerColor = Color.Transparent,
                modifier = Modifier.size(40.dp)
            )
        }
    }
}

private data class CategoryStyle(val icon: ImageVector, val tint: Color, val soft: Color)

@Composable
private fun categoryStyle(category: NotificationCategory): CategoryStyle {
    val colors = QrSwiftTokens.colors
    return when (category) {
        NotificationCategory.SECURITY -> CategoryStyle(Icons.Outlined.Shield, colors.destructive, colors.destructiveSoft)
        NotificationCategory.ACTIVITY -> CategoryStyle(Icons.Outlined.QrCode2, colors.accent, colors.accentSoft)
        NotificationCategory.DATA_SYNC -> CategoryStyle(Icons.Outlined.Sync, colors.success, colors.successSoft)
        NotificationCategory.ACCOUNT -> CategoryStyle(Icons.Outlined.Person, colors.accent, colors.accentSoft)
        NotificationCategory.APP_UPDATES -> CategoryStyle(Icons.Outlined.SystemUpdate, colors.success, colors.successSoft)
        NotificationCategory.TIPS_UPDATES -> CategoryStyle(Icons.Outlined.Lightbulb, colors.accent, colors.accentSoft)
    }
}

private fun formatTime(millis: Long): String =
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(millis))
