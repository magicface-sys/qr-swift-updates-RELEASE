package com.example.ui.notifications

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.data.notifications.NotificationCategory
import com.example.data.notifications.NotificationLockScreenPrivacy
import com.example.ui.components.Premium3DButton
import com.example.ui.components.Premium3DButtonStyle
import com.example.ui.components.Premium3DCard
import com.example.ui.components.atmosphericBackdrop
import com.example.ui.theme.QrSwiftTokens

@Composable
fun NotificationSettingsScreen(
    uiState: NotificationUiState,
    onBack: () -> Unit,
    onSetMasterEnabled: (Boolean) -> Unit,
    onSetCategoryEnabled: (NotificationCategory, Boolean) -> Unit,
    onSetStatusBarEnabled: (Boolean) -> Unit,
    onSetSoundEnabled: (Boolean) -> Unit,
    onSetVibrationEnabled: (Boolean) -> Unit,
    onSetLockScreenPrivacy: (NotificationLockScreenPrivacy) -> Unit,
    onClearHistory: () -> Unit,
    onResetPreferences: () -> Unit,
    onRefreshPermission: () -> Unit,
    onPermissionDenied: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = QrSwiftTokens.colors
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val prefs = uiState.preferences

    var showClearDialog by remember { mutableStateOf(false) }
    var showResetDialog by remember { mutableStateOf(false) }

    BackHandler(onBack = onBack)

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                onRefreshPermission()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        onRefreshPermission()
        if (!granted) {
            onPermissionDenied()
        }
    }

    val openSystemNotificationSettings: () -> Unit = {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            }
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", context.packageName, null)
            }
        }
        runCatching { context.startActivity(intent) }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .atmosphericBackdrop(colors)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Pinned Top App Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 680.dp)
                .padding(bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("notification_settings_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = stringResource(R.string.action_close),
                    tint = colors.textPrimary
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.notifications_settings_title),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = colors.textPrimary
                )
                Text(
                    text = stringResource(R.string.notifications_settings_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .widthIn(max = 680.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Android 13+ / OS Permission Status Banner (shown gracefully when permission denied or OS disabled)
            if (!uiState.hasOsPermission || !uiState.areOsNotificationsEnabled) {
                Premium3DCard(
                    containerColor = colors.accentSoft,
                    borderColor = colors.accent.copy(alpha = 0.4f),
                    contentPadding = PaddingValues(16.dp),
                    testTag = "notification_permission_banner"
                ) {
                    Row(
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.NotificationsOff,
                            contentDescription = null,
                            tint = colors.accentOnSoft,
                            modifier = Modifier.size(24.dp)
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.notifications_permission_banner_title),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = colors.accentOnSoft
                            )
                            Text(
                                text = stringResource(R.string.notifications_permission_banner_body),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.accentOnSoft
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(top = 4.dp)
                            ) {
                                if (!uiState.hasOsPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    Premium3DButton(
                                        text = stringResource(R.string.notifications_permission_allow),
                                        onClick = {
                                            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        },
                                        style = Premium3DButtonStyle.PRIMARY,
                                        modifier = Modifier.weight(1f),
                                        testTag = "notification_allow_permission_button"
                                    )
                                }
                                Premium3DButton(
                                    text = stringResource(R.string.notifications_permission_open_settings),
                                    onClick = openSystemNotificationSettings,
                                    style = Premium3DButtonStyle.SECONDARY,
                                    modifier = Modifier.weight(1f),
                                    testTag = "notification_system_settings_button"
                                )
                            }
                        }
                    }
                }
            }

            // 1. Master Switch Card
            Premium3DCard(contentPadding = PaddingValues(16.dp)) {
                NotificationToggleRow(
                    icon = Icons.Outlined.NotificationsActive,
                    title = stringResource(R.string.notifications_master_title),
                    subtitle = stringResource(R.string.notifications_master_subtitle),
                    checked = prefs.masterEnabled,
                    onCheckedChange = onSetMasterEnabled,
                    switchTestTag = "notification_master_switch"
                )
            }

            // 2. Five Notification Categories Card
            Premium3DCard(contentPadding = PaddingValues(16.dp)) {
                Text(
                    text = stringResource(R.string.notifications_categories_heading),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = colors.textPrimary
                )
                Spacer(modifier = Modifier.height(10.dp))

                NotificationCategory.entries.forEachIndexed { index, category ->
                    val checked = prefs.isCategoryEnabled(category)
                    NotificationToggleRow(
                        icon = iconForCategory(category),
                        title = category.title,
                        subtitle = category.description,
                        checked = checked,
                        enabled = prefs.masterEnabled,
                        onCheckedChange = { enabled -> onSetCategoryEnabled(category, enabled) },
                        switchTestTag = "notification_category_${category.name}_switch"
                    )
                    if (index < NotificationCategory.entries.lastIndex) {
                        HorizontalDivider(
                            color = colors.border,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    }
                }
            }

            // 3. Delivery & Behavior Card (Status Bar, Sound, Vibration)
            Premium3DCard(contentPadding = PaddingValues(16.dp)) {
                Text(
                    text = stringResource(R.string.notifications_delivery_heading),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = colors.textPrimary
                )
                Spacer(modifier = Modifier.height(10.dp))

                NotificationToggleRow(
                    icon = Icons.Outlined.NotificationsActive,
                    title = stringResource(R.string.notifications_status_bar_title),
                    subtitle = stringResource(R.string.notifications_status_bar_subtitle),
                    checked = prefs.statusBarEnabled,
                    enabled = prefs.masterEnabled,
                    onCheckedChange = { enabled ->
                        onSetStatusBarEnabled(enabled)
                        if (enabled &&
                            !uiState.hasOsPermission &&
                            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                        ) {
                            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    },
                    switchTestTag = "notification_status_bar_switch"
                )
                HorizontalDivider(color = colors.border, modifier = Modifier.padding(vertical = 8.dp))

                NotificationToggleRow(
                    icon = Icons.AutoMirrored.Outlined.VolumeUp,
                    title = stringResource(R.string.notifications_sound_title),
                    subtitle = stringResource(R.string.notifications_sound_subtitle),
                    checked = prefs.soundEnabled,
                    enabled = prefs.masterEnabled && prefs.statusBarEnabled,
                    onCheckedChange = onSetSoundEnabled,
                    switchTestTag = "notification_sound_switch"
                )
                HorizontalDivider(color = colors.border, modifier = Modifier.padding(vertical = 8.dp))

                NotificationToggleRow(
                    icon = Icons.Outlined.Vibration,
                    title = stringResource(R.string.notifications_vibration_title),
                    subtitle = stringResource(R.string.notifications_vibration_subtitle),
                    checked = prefs.vibrationEnabled,
                    enabled = prefs.masterEnabled && prefs.statusBarEnabled,
                    onCheckedChange = onSetVibrationEnabled,
                    switchTestTag = "notification_vibration_switch"
                )
            }

            // 4. Lock Screen Privacy Card
            Premium3DCard(contentPadding = PaddingValues(16.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = stringResource(R.string.notifications_privacy_heading),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = colors.textPrimary
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))

                NotificationLockScreenPrivacy.entries.forEach { option ->
                    val selected = prefs.lockScreenPrivacy == option
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) colors.accentSoft else colors.secondarySurface,
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (selected) colors.accent.copy(alpha = 0.55f) else colors.border
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .minimumInteractiveComponentSize()
                            .clickable(enabled = prefs.masterEnabled) {
                                onSetLockScreenPrivacy(option)
                            }
                            .testTag("notification_privacy_${option.name}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = selected,
                                onClick = null,
                                enabled = prefs.masterEnabled,
                                colors = RadioButtonDefaults.colors(
                                    selectedColor = colors.accent,
                                    unselectedColor = colors.textMuted
                                )
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = option.title,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = option.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                            }
                        }
                    }
                }
            }

            // 5. Maintenance & Reset Card
            Premium3DCard(contentPadding = PaddingValues(16.dp)) {
                Text(
                    text = stringResource(R.string.notifications_maintenance_heading),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = colors.textPrimary
                )
                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Premium3DButton(
                        text = stringResource(R.string.notifications_clear_history_action),
                        onClick = { showClearDialog = true },
                        style = Premium3DButtonStyle.DESTRUCTIVE,
                        icon = Icons.Outlined.DeleteSweep,
                        modifier = Modifier.weight(1f),
                        testTag = "notification_settings_clear_history_button"
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Premium3DButton(
                    text = stringResource(R.string.notifications_reset_prefs_action),
                    onClick = { showResetDialog = true },
                    style = Premium3DButtonStyle.SECONDARY,
                    icon = Icons.Outlined.RestartAlt,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "notification_settings_reset_prefs_button"
                )
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            containerColor = colors.elevatedSurface,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textSecondary,
            title = { Text(stringResource(R.string.notifications_clear_confirm_title)) },
            text = { Text(stringResource(R.string.notifications_clear_confirm_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearDialog = false
                        onClearHistory()
                    },
                    modifier = Modifier.testTag("notification_settings_clear_confirm_button")
                ) {
                    Text(
                        text = stringResource(R.string.notifications_clear_all),
                        color = colors.destructive,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            containerColor = colors.elevatedSurface,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textSecondary,
            title = { Text(stringResource(R.string.notifications_reset_confirm_title)) },
            text = { Text(stringResource(R.string.notifications_reset_confirm_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showResetDialog = false
                        onResetPreferences()
                    },
                    modifier = Modifier.testTag("notification_settings_reset_confirm_button")
                ) {
                    Text(
                        text = stringResource(R.string.action_confirm),
                        color = colors.accent,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun NotificationToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    switchTestTag: String,
    enabled: Boolean = true
) {
    val colors = QrSwiftTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.55f),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = CircleShape,
            color = colors.accentSoft,
            modifier = Modifier.size(38.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = colors.accentOnSoft,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                color = colors.textPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = colors.primaryButtonText,
                checkedTrackColor = colors.accent,
                uncheckedThumbColor = colors.textMuted,
                uncheckedTrackColor = colors.secondarySurface
            ),
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag(switchTestTag)
        )
    }
}

private fun iconForCategory(category: NotificationCategory): ImageVector = when (category) {
    NotificationCategory.SECURITY -> Icons.Outlined.Security
    NotificationCategory.SCAN_CREATE -> Icons.Outlined.QrCode2
    NotificationCategory.BACKUP_IMPORT_SYNC -> Icons.Outlined.Backup
    NotificationCategory.ACCOUNT -> Icons.Outlined.AccountCircle
    NotificationCategory.TIPS_UPDATES -> Icons.Outlined.AutoAwesome
}
