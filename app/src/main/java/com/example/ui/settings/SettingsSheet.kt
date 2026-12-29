package com.example.ui.settings

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.ImportExport
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.data.auth.AuthUser
import com.example.ui.components.AndroidIntentHelper
import com.example.ui.components.IosSegmentedControl
import com.example.ui.components.Premium3DCard
import com.example.ui.components.Premium3DIconButton
import com.example.ui.components.StatusPillBadge
import com.example.ui.theme.QrSwiftTokens
import com.example.ui.theme.ThemeCustomization
import com.example.ui.theme.ThemeMode

enum class SettingsTab(val label: String) {
    APPEARANCE("Settings"),
    PRIVACY("Privacy"),
    ABOUT("About")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    themeMode: ThemeMode,
    onThemeModeSelected: (ThemeMode) -> Unit,
    authUser: AuthUser? = null,
    themeCustomization: ThemeCustomization = ThemeCustomization(themeMode = themeMode),
    onOpenProfileOrSignIn: (() -> Unit)? = null,
    onOpenCustomizeThemes: (() -> Unit)? = null,
    onOpenImportExport: (() -> Unit)? = null,
    onOpenNotifications: (() -> Unit)? = null,
    skipBulkDuplicates: Boolean = true,
    onSkipBulkDuplicatesChanged: ((Boolean) -> Unit)? = null,
    detectorFocus: com.example.domain.sku.DetectionFocus = com.example.domain.sku.DetectionFocus.ALL,
    onDetectorFocusChanged: ((com.example.domain.sku.DetectionFocus) -> Unit)? = null,
    productRefreshMode: com.example.data.product.ProductRefreshMode = com.example.data.product.ProductRefreshMode.PERMANENT,
    onProductRefreshModeChanged: ((com.example.data.product.ProductRefreshMode) -> Unit)? = null,
    containerPrefixes: List<String> = emptyList(),
    onAddContainerPrefix: ((String) -> Unit)? = null,
    onRemoveContainerPrefix: ((String) -> Unit)? = null,
    onOpenSmartDetectors: (() -> Unit)? = null,
    initialTab: SettingsTab = SettingsTab.APPEARANCE,
    onDismiss: () -> Unit
) {
    val colors = QrSwiftTokens.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var activeTab by remember(initialTab) { mutableStateOf(initialTab) }
    val isGuest = authUser == null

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
                .testTag("settings_sheet")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.settings_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.textPrimary
                    )
                    Text(
                        text = "BigBee v${BuildConfig.VERSION_NAME} • ${stringResource(R.string.release_label_major)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
                Premium3DIconButton(
                    icon = Icons.Outlined.Close,
                    contentDescription = stringResource(R.string.action_close),
                    onClick = onDismiss,
                    tint = colors.textSecondary,
                    testTag = "settings_close_button"
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            IosSegmentedControl(
                items = SettingsTab.entries,
                selectedItem = activeTab,
                itemLabel = { it.label },
                onItemSelected = { activeTab = it },
                itemTestTagPrefix = "settings_tab"
            )

            Spacer(modifier = Modifier.height(16.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                when (activeTab) {
                    SettingsTab.APPEARANCE -> {
                        if (onOpenProfileOrSignIn != null) {
                            Premium3DCard(
                                contentPadding = PaddingValues(16.dp),
                                elevation = 5.dp,
                                onClick = {
                                    onDismiss()
                                    onOpenProfileOrSignIn()
                                },
                                testTag = "settings_account_card"
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = if (isGuest) colors.accentSoft else colors.successSoft,
                                        modifier = Modifier.size(42.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = if (isGuest) Icons.Outlined.Person else Icons.Outlined.VerifiedUser,
                                                contentDescription = null,
                                                tint = if (isGuest) colors.accent else colors.success,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = authUser?.displayName ?: "Guest Mode",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = colors.textPrimary
                                        )
                                        Text(
                                            text = authUser?.email
                                                ?: "Sign in to unlock Bulk QR, Import/Export, Themes & Product Finder",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textSecondary
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                                        contentDescription = null,
                                        tint = colors.textMuted
                                    )
                                }
                            }
                        }

                        Premium3DCard(
                            contentPadding = PaddingValues(16.dp),
                            elevation = 4.dp
                        ) {
                            Text(
                                text = stringResource(R.string.settings_theme),
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.textPrimary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Choose Light Mode, Dark Mode, or follow your Android system setting.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            IosSegmentedControl(
                                items = ThemeMode.entries,
                                selectedItem = themeMode,
                                itemLabel = { mode ->
                                    when (mode) {
                                        ThemeMode.SYSTEM -> "System"
                                        ThemeMode.LIGHT -> "Light"
                                        ThemeMode.DARK -> "Dark"
                                    }
                                },
                                onItemSelected = onThemeModeSelected,
                                itemTestTagPrefix = "theme_mode"
                            )
                        }

                        if (onOpenCustomizeThemes != null) {
                            Premium3DCard(
                                contentPadding = PaddingValues(16.dp),
                                elevation = 4.dp,
                                onClick = {
                                    onDismiss()
                                    onOpenCustomizeThemes()
                                },
                                testTag = "settings_customize_themes_button"
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Palette,
                                        contentDescription = null,
                                        tint = colors.accent,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = stringResource(R.string.theme_studio_title),
                                            style = MaterialTheme.typography.titleSmall,
                                            color = colors.textPrimary
                                        )
                                        Text(
                                            text = if (isGuest) {
                                                "Color schemes, 3D styles & cloud sync"
                                            } else {
                                                "${themeCustomization.accentScheme.displayName} • ${themeCustomization.interfaceStyle.displayName}"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textSecondary
                                        )
                                    }
                                    if (isGuest) {
                                        StatusPillBadge(
                                            text = stringResource(R.string.feature_locked_badge),
                                            containerColor = colors.accentSoft,
                                            contentColor = colors.accentOnSoft,
                                            icon = Icons.Outlined.Lock
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                                            contentDescription = null,
                                            tint = colors.textMuted
                                        )
                                    }
                                }
                            }
                        }

                        if (onOpenImportExport != null) {
                            Premium3DCard(
                                contentPadding = PaddingValues(16.dp),
                                elevation = 4.dp,
                                onClick = {
                                    onDismiss()
                                    onOpenImportExport()
                                },
                                testTag = "settings_import_export_button"
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.ImportExport,
                                        contentDescription = null,
                                        tint = colors.accent,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = stringResource(R.string.transfer_title),
                                            style = MaterialTheme.typography.titleSmall,
                                            color = colors.textPrimary
                                        )
                                        Text(
                                            text = "CSV, Excel (.xlsx), PDF & PNG export",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textSecondary
                                        )
                                    }
                                    if (isGuest) {
                                        StatusPillBadge(
                                            text = stringResource(R.string.feature_locked_badge),
                                            containerColor = colors.accentSoft,
                                            contentColor = colors.accentOnSoft,
                                            icon = Icons.Outlined.Lock
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                                            contentDescription = null,
                                            tint = colors.textMuted
                                        )
                                    }
                                }
                            }
                        }

                        if (onOpenNotifications != null) {
                            Premium3DCard(
                                contentPadding = PaddingValues(16.dp),
                                elevation = 4.dp,
                                onClick = {
                                    onDismiss()
                                    onOpenNotifications()
                                },
                                testTag = "settings_notifications_button"
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.NotificationsActive,
                                        contentDescription = null,
                                        tint = colors.accent,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = stringResource(R.string.settings_notifications_title),
                                            style = MaterialTheme.typography.titleSmall,
                                            color = colors.textPrimary
                                        )
                                        Text(
                                            text = stringResource(R.string.settings_notifications_subtitle),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textSecondary
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                                        contentDescription = null,
                                        tint = colors.textMuted
                                    )
                                }
                            }
                        }

                        if (onSkipBulkDuplicatesChanged != null) {
                            Premium3DCard(
                                contentPadding = PaddingValues(16.dp),
                                elevation = 4.dp
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = stringResource(R.string.bulk_skip_duplicates),
                                            style = MaterialTheme.typography.titleSmall,
                                            color = colors.textPrimary
                                        )
                                        Spacer(modifier = Modifier.height(3.dp))
                                        Text(
                                            text = "Automatically deduplicate identical entries during bulk QR generation.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textSecondary
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Switch(
                                        checked = skipBulkDuplicates,
                                        onCheckedChange = onSkipBulkDuplicatesChanged,
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = colors.primaryButtonText,
                                            checkedTrackColor = colors.accent
                                        ),
                                        modifier = Modifier.testTag("settings_skip_duplicates_switch")
                                    )
                                }
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = colors.successSoft,
                            border = BorderStroke(1.dp, colors.success.copy(alpha = 0.3f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                StatusPillBadge(
                                    text = stringResource(R.string.settings_offline_badge),
                                    containerColor = colors.elevatedSurface,
                                    contentColor = colors.successOnSoft,
                                    borderColor = colors.success.copy(alpha = 0.25f),
                                    icon = Icons.Outlined.Shield
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = stringResource(R.string.settings_privacy_summary),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textPrimary
                                )
                            }
                        }

                        if (onDetectorFocusChanged != null && onProductRefreshModeChanged != null &&
                            onAddContainerPrefix != null && onRemoveContainerPrefix != null
                        ) {
                            Spacer(modifier = Modifier.height(14.dp))
                            SettingsBehaviourAndData(
                                detectorFocus = detectorFocus,
                                onDetectorFocusChanged = onDetectorFocusChanged,
                                refreshMode = productRefreshMode,
                                onRefreshModeChanged = onProductRefreshModeChanged,
                                containerPrefixes = containerPrefixes,
                                onAddContainerPrefix = onAddContainerPrefix,
                                onRemoveContainerPrefix = onRemoveContainerPrefix,
                                onOpenSmartDetectors = onOpenSmartDetectors
                            )
                        }
                    }

                    SettingsTab.PRIVACY -> {
                        Premium3DCard(
                            contentPadding = PaddingValues(16.dp),
                            elevation = 4.dp,
                            testTag = "settings_privacy_section"
                        ) {
                            Text(
                                text = "Privacy & Account Safety",
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.textPrimary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Ordinary QR creation, scanning, and local history stay available without login and never upload personal QR history without consent.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                            Spacer(modifier = Modifier.height(14.dp))

                            InfoBulletRow(
                                icon = Icons.Outlined.WifiOff,
                                title = "Guest-First Offline QR Core",
                                body = "Individual QR generation, live QR scanning, and local Room history work offline without creating an account."
                            )
                            HorizontalDivider(
                                color = colors.border,
                                modifier = Modifier.padding(vertical = 10.dp)
                            )
                            InfoBulletRow(
                                icon = Icons.Outlined.Storage,
                                title = "Zero Unconsented Cloud History Uploads",
                                body = "Signing in only syncs your profile and theme preferences. Your personal QR history stays strictly on your device."
                            )
                            HorizontalDivider(
                                color = colors.border,
                                modifier = Modifier.padding(vertical = 10.dp)
                            )
                            InfoBulletRow(
                                icon = Icons.Outlined.Lock,
                                title = "Safe Link Protection",
                                body = "Scanned URLs never open automatically. Suspicious schemes are blocked and web links require confirmation."
                            )
                            HorizontalDivider(
                                color = colors.border,
                                modifier = Modifier.padding(vertical = 10.dp)
                            )
                            InfoBulletRow(
                                icon = Icons.Outlined.PhotoLibrary,
                                title = "Minimal Permissions",
                                body = "Only Camera permission is requested for live scanning. Gallery scanning and exports use Android Photo Picker and SAF."
                            )
                        }
                    }

                    SettingsTab.ABOUT -> {
                        Premium3DCard(
                            contentPadding = PaddingValues(16.dp),
                            elevation = 4.dp,
                            testTag = "settings_about_section"
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val logoShape = RoundedCornerShape(14.dp)
                                Surface(
                                    shape = logoShape,
                                    color = colors.elevatedSurface,
                                    border = BorderStroke(1.dp, colors.border),
                                    modifier = Modifier
                                        .size(52.dp)
                                        .shadow(
                                            elevation = if (colors.isDark) 4.dp else 6.dp,
                                            shape = logoShape,
                                            ambientColor = colors.ambientShadow,
                                            spotColor = colors.spotShadow,
                                            clip = false
                                        )
                                ) {
                                    Image(
                                        painter = painterResource(id = R.drawable.ic_qr_swift_mark),
                                        contentDescription = stringResource(R.string.app_name),
                                        modifier = Modifier.clip(logoShape)
                                    )
                                }
                                Spacer(modifier = Modifier.width(14.dp))
                                Column {
                                    Text(
                                        text = stringResource(R.string.app_name),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        text = "Version ${BuildConfig.VERSION_NAME} • ${stringResource(R.string.release_label_major)} (Build ${BuildConfig.VERSION_CODE})",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary,
                                        modifier = Modifier.testTag("settings_about_version")
                                    )
                                    Text(
                                        text = stringResource(R.string.settings_about_developer_credit),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.accent,
                                        modifier = Modifier.testTag("settings_about_developer")
                                    )
                                }
                            }

                            HorizontalDivider(
                                color = colors.border,
                                modifier = Modifier.padding(vertical = 14.dp)
                            )

                            InfoBulletRow(
                                icon = Icons.Outlined.Person,
                                title = stringResource(R.string.settings_about_developer_title),
                                body = stringResource(R.string.settings_about_developer_name)
                            )
                            HorizontalDivider(
                                color = colors.border,
                                modifier = Modifier.padding(vertical = 10.dp)
                            )

                            val context = LocalContext.current
                            val supportEmail = stringResource(R.string.settings_about_support_email)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        val mailIntent = Intent(Intent.ACTION_SENDTO).apply {
                                            data = Uri.parse("mailto:$supportEmail")
                                            putExtra(Intent.EXTRA_SUBJECT, "BigBee Support")
                                        }
                                        val launched = runCatching {
                                            context.startActivity(mailIntent)
                                            true
                                        }.getOrDefault(false)
                                        if (!launched) {
                                            AndroidIntentHelper.copyTextToClipboard(context, "Support Email", supportEmail)
                                            Toast.makeText(context, "Copied $supportEmail", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                    .padding(vertical = 4.dp)
                                    .testTag("settings_about_support_email"),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Email,
                                    contentDescription = null,
                                    tint = colors.accent,
                                    modifier = Modifier
                                        .padding(top = 2.dp)
                                        .size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.settings_about_support_title),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = colors.textPrimary
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = supportEmail,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.accent
                                    )
                                }
                            }
                            HorizontalDivider(
                                color = colors.border,
                                modifier = Modifier.padding(vertical = 10.dp)
                            )

                            InfoBulletRow(
                                icon = Icons.Outlined.Info,
                                title = "Multilingual UTF-8 QR Engine",
                                body = "Full support for English, Hindi (Devanagari), Urdu (Arabic), emojis, multiline notes, and URLs up to 2,953 UTF-8 bytes."
                            )
                            HorizontalDivider(
                                color = colors.border,
                                modifier = Modifier.padding(vertical = 10.dp)
                            )
                            InfoBulletRow(
                                icon = Icons.Outlined.VerifiedUser,
                                title = "Version 2.0.0 Account Studio",
                                body = "Optional Google Sign-In unlocks Bulk QR Generation, CSV/Excel/PDF/PNG Import & Export, synced Theme Customization, and Product Finder."
                            )
                            AboutLegalSections(
                                versionLabel = "${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                                packageName = BuildConfig.APPLICATION_ID
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@Composable
private fun InfoBulletRow(
    icon: ImageVector,
    title: String,
    body: String
) {
    val colors = QrSwiftTokens.colors

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.accent,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(20.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = colors.textPrimary
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
        }
    }
}
