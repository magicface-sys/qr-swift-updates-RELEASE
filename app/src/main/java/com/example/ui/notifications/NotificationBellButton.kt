package com.example.ui.notifications

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.components.Premium3DIconButton
import com.example.ui.theme.PureWhite
import com.example.ui.theme.QrSwiftTokens

/** Bell icon with a red unread-count badge. Opens the notification center when tapped. */
@Composable
fun NotificationBellButton(
    unreadCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = QrSwiftTokens.colors
    val description = if (unreadCount > 0) {
        "Notifications, $unreadCount unread"
    } else {
        "Notifications"
    }

    Box(modifier = modifier, contentAlignment = Alignment.TopEnd) {
        Premium3DIconButton(
            icon = if (unreadCount > 0) Icons.Outlined.Notifications else Icons.Outlined.NotificationsNone,
            contentDescription = description,
            onClick = onClick,
            containerColor = colors.elevatedSurface,
            testTag = "notification_bell_button"
        )
        if (unreadCount > 0) {
            Surface(
                shape = CircleShape,
                color = colors.destructive,
                border = BorderStroke(1.5.dp, colors.canvasBackground),
                modifier = Modifier
                    .padding(top = 2.dp, end = 2.dp)
                    .offset(x = 2.dp)
                    .defaultMinSize(minWidth = 18.dp, minHeight = 18.dp)
                    .testTag("notification_bell_badge")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = if (unreadCount > 9) "9+" else unreadCount.toString(),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = PureWhite,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }
            }
        }
    }
}
