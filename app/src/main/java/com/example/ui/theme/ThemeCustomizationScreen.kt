package com.example.ui.theme

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.components.IosSegmentedControl
import com.example.ui.components.Premium3DButton
import com.example.ui.components.Premium3DButtonStyle
import com.example.ui.components.Premium3DCard
import com.example.ui.components.Premium3DIconButton
import com.example.ui.components.StatusPillBadge
import com.example.ui.components.atmosphericBackdrop

@Composable
fun ThemeCustomizationScreen(
    customization: ThemeCustomization,
    isSyncing: Boolean,
    accountEmail: String?,
    onCustomizationChanged: (ThemeCustomization) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onBackgroundPicked: (android.net.Uri) -> Unit = {},
    onRemoveBackground: () -> Unit = {}
) {
    val colors = QrSwiftTokens.colors

    BackHandler(onBack = onBack)

    Column(
        modifier = modifier
            .fillMaxSize()
            .atmosphericBackdrop(colors)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp)
            .testTag("theme_customization_screen"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 640.dp),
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
                    testTag = "theme_studio_back_button"
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = stringResource(R.string.theme_studio_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.textPrimary
                    )
                    Text(
                        text = if (isSyncing) "Syncing to account…" else "Synced to your account",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.accent
                    )
                }
                Spacer(modifier = Modifier.size(44.dp))
            }

            // Live Appearance Preview Card
            Premium3DCard(
                cornerRadius = 22.dp,
                elevation = if (customization.interfaceStyle == InterfaceStyle.MINIMAL_FLAT) 1.dp else 8.dp,
                contentPadding = PaddingValues(18.dp),
                testTag = "theme_preview_card"
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(46.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    Brush.verticalGradient(
                                        listOf(colors.primaryButtonTop, colors.primaryButtonBg)
                                    )
                                )
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.QrCode2,
                                contentDescription = null,
                                tint = PureWhite,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = customization.accentScheme.displayName,
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.textPrimary
                            )
                            Text(
                                text = "${customization.interfaceStyle.displayName} • ${customization.themeMode.name.lowercase().replaceFirstChar { it.uppercase() }}",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                        }
                    }

                    StatusPillBadge(
                        text = if (isSyncing) "Syncing" else "Cloud Sync",
                        containerColor = colors.accentSoft,
                        contentColor = colors.accentOnSoft,
                        borderColor = colors.accent.copy(alpha = 0.3f),
                        icon = Icons.Outlined.CloudDone
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Premium3DButton(
                        text = "Primary Action",
                        onClick = {},
                        style = Premium3DButtonStyle.PRIMARY,
                        icon = Icons.Outlined.Palette,
                        modifier = Modifier.weight(1f)
                    )
                    Premium3DButton(
                        text = "Secondary",
                        onClick = {},
                        style = Premium3DButtonStyle.SECONDARY,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // 1. Light / Dark / System Mode
            Premium3DCard(
                cornerRadius = 20.dp,
                elevation = 5.dp,
                contentPadding = PaddingValues(16.dp)
            ) {
                Text(
                    text = "Display Mode",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Switch between Light, Dark, or Android system appearance.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
                Spacer(modifier = Modifier.height(12.dp))
                IosSegmentedControl(
                    items = ThemeMode.entries,
                    selectedItem = customization.themeMode,
                    itemLabel = { mode ->
                        when (mode) {
                            ThemeMode.SYSTEM -> "System"
                            ThemeMode.LIGHT -> "Light"
                            ThemeMode.DARK -> "Dark"
                        }
                    },
                    onItemSelected = { selected ->
                        onCustomizationChanged(customization.copy(themeMode = selected))
                    },
                    itemTestTagPrefix = "studio_theme_mode"
                )
            }

            // 2. Accent Color Schemes
            Premium3DCard(
                cornerRadius = 20.dp,
                elevation = 5.dp,
                contentPadding = PaddingValues(16.dp)
            ) {
                Text(
                    text = "Color Scheme",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Select a curated accent palette applied across buttons, highlights, and cards.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
                Spacer(modifier = Modifier.height(12.dp))

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    AccentScheme.entries.forEach { scheme ->
                        val selected = customization.accentScheme == scheme
                        Surface(
                            onClick = {
                                onCustomizationChanged(customization.copy(accentScheme = scheme))
                            },
                            shape = RoundedCornerShape(16.dp),
                            color = if (selected) colors.accentSoft else colors.secondarySurface,
                            border = BorderStroke(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) colors.accent else colors.border
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("theme_accent_${scheme.name.lowercase()}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(width = if (scheme.swatches.isEmpty()) 38.dp else 72.dp, height = 38.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(
                                            Brush.linearGradient(
                                                if (scheme.swatches.size >= 2) scheme.swatches
                                                else listOf(scheme.buttonTop, scheme.buttonBottom)
                                            )
                                        )
                                ) {
                                    if (selected) {
                                        Icon(
                                            imageVector = Icons.Outlined.Check,
                                            contentDescription = "Selected",
                                            tint = PureWhite,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = scheme.displayName,
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold
                                        ),
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        text = scheme.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 3. Interface Styles
            Premium3DCard(
                cornerRadius = 20.dp,
                elevation = 5.dp,
                contentPadding = PaddingValues(16.dp)
            ) {
                Text(
                    text = "Interface Style",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Customize card depth, surface borders, and contrast level.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
                Spacer(modifier = Modifier.height(12.dp))

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    InterfaceStyle.entries.forEach { style ->
                        val selected = customization.interfaceStyle == style
                        Surface(
                            onClick = {
                                onCustomizationChanged(customization.copy(interfaceStyle = style))
                            },
                            shape = RoundedCornerShape(16.dp),
                            color = if (selected) colors.accentSoft else colors.secondarySurface,
                            border = BorderStroke(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) colors.accent else colors.border
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("theme_style_${style.name.lowercase()}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = style.displayName,
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold
                                        ),
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        text = style.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary
                                    )
                                }
                                if (selected) {
                                    Surface(
                                        shape = CircleShape,
                                        color = colors.accent,
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Outlined.Check,
                                                contentDescription = "Selected",
                                                tint = PureWhite,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            AppearanceExtrasCards(
                customization = customization,
                onCustomizationChanged = onCustomizationChanged,
                onBackgroundPicked = onBackgroundPicked,
                onRemoveBackground = onRemoveBackground
            )

            if (!accountEmail.isNullOrBlank()) {
                Text(
                    text = "Theme preferences are saved to $accountEmail",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textMuted,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}
