package com.example.ui.notifications

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.notifications.NotificationCategory
import com.example.data.notifications.NotificationSettings
import com.example.data.notifications.hasPostPermission
import com.example.ui.components.Premium3DCard
import com.example.ui.components.Premium3DIconButton
import com.example.ui.theme.QrSwiftTokens

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationSettingsSheet(
    settings: NotificationSettings,
    onEnabledChange: (Boolean) -> Unit,
    onSystemNotificationsChange: (Boolean) -> Unit,
    onCategoryChange: (NotificationCategory, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = QrSwiftTokens.colors
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var permissionHint by remember { mutableStateOf<String?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            permissionHint = null
            onSystemNotificationsChange(true)
        } else {
            permissionHint = "Android blocked the permission. Allow notifications for BigBee Picker in system settings to use this."
        }
    }

    val requestSystemNotifications: (Boolean) -> Unit = { wanted ->
        if (!wanted) {
            permissionHint = null
            onSystemNotificationsChange(false)
        } else if (hasPostPermission(context)) {
            permissionHint = null
            onSystemNotificationsChange(true)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            permissionHint = "Notifications are turned off for BigBee Picker in system settings."
        }
    }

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
                .testTag("notification_settings_sheet")
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Notification settings",
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.textPrimary
                    )
                    Text(
                        text = "Choose what shows up in your bell inbox",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
                Premium3DIconButton(
                    icon = Icons.Outlined.Close,
                    contentDescription = "Close",
                    onClick = onDismiss,
                    tint = colors.textSecondary,
                    testTag = "notification_settings_close"
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Premium3DCard(contentPadding = PaddingValues(16.dp), elevation = 4.dp) {
                    SwitchRow(
                        title = "Allow notifications",
                        subtitle = "Master switch. When off, nothing new is added to your bell inbox.",
                        checked = settings.enabled,
                        onCheckedChange = onEnabledChange,
                        testTag = "notification_master_switch"
                    )
                    HorizontalDivider(color = colors.border, modifier = Modifier.padding(vertical = 12.dp))
                    SwitchRow(
                        title = "Show in status bar",
                        subtitle = "Also pop up a normal Android notification, even when the app is closed.",
                        checked = settings.showSystemNotifications && hasPostPermission(context),
                        enabled = settings.enabled,
                        onCheckedChange = requestSystemNotifications,
                        testTag = "notification_system_switch"
                    )
                    permissionHint?.let { hint ->
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = hint,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.destructive
                        )
                        TextButton(onClick = { openAppNotificationSettings(context) }) {
                            Text("Open system settings")
                        }
                    }
                }

                Text(
                    text = "What to notify me about",
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textPrimary,
                    modifier = Modifier.padding(start = 4.dp)
                )

                Premium3DCard(contentPadding = PaddingValues(16.dp), elevation = 4.dp) {
                    NotificationCategory.entries.forEachIndexed { index, category ->
                        if (index > 0) {
                            HorizontalDivider(color = colors.border, modifier = Modifier.padding(vertical = 12.dp))
                        }
                        SwitchRow(
                            title = category.label,
                            subtitle = category.description,
                            checked = category in settings.enabledCategories,
                            enabled = settings.enabled,
                            onCheckedChange = { onCategoryChange(category, it) },
                            testTag = "notification_category_${category.name.lowercase()}"
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
    enabled: Boolean = true
) {
    val colors = QrSwiftTokens.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = if (enabled) colors.textPrimary else colors.textMuted
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = colors.primaryButtonText,
                checkedTrackColor = colors.accent
            ),
            modifier = Modifier.testTag(testTag)
        )
    }
}

private fun openAppNotificationSettings(context: Context) {
    val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    } else {
        Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            android.net.Uri.fromParts("package", context.packageName, null)
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }
    runCatching { context.startActivity(intent) }
}
