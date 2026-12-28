package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.QrSwiftTokens

@Composable
fun SwiftTopHeader(
    title: String,
    subtitle: String,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    showBrandMark: Boolean = false,
    trailingContent: (@Composable () -> Unit)? = null
) {
    val colors = QrSwiftTokens.colors

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(Color.Transparent)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (showBrandMark) {
            val markShape = RoundedCornerShape(13.dp)
            Surface(
                shape = markShape,
                color = colors.elevatedSurface,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier
                    .size(44.dp)
                    .shadow(
                        elevation = if (colors.isDark) 4.dp else 5.dp,
                        shape = markShape,
                        ambientColor = colors.ambientShadow,
                        spotColor = colors.spotShadow,
                        clip = false
                    )
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_qr_swift_mark),
                    contentDescription = stringResource(R.string.app_name),
                    modifier = Modifier.clip(markShape)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle.isNotBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (trailingContent != null) {
            trailingContent()
            Spacer(modifier = Modifier.width(4.dp))
        }

        Premium3DIconButton(
            icon = Icons.Outlined.Settings,
            contentDescription = stringResource(R.string.action_settings),
            onClick = onOpenSettings,
            containerColor = colors.elevatedSurface,
            testTag = "settings_button"
        )
    }
}

@Composable
fun GroupedSurfaceCard(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(18.dp),
    containerColor: Color = QrSwiftTokens.colors.elevatedSurface,
    content: @Composable ColumnScope.() -> Unit
) {
    Premium3DCard(
        modifier = modifier,
        cornerRadius = 20.dp,
        elevation = 5.dp,
        containerColor = containerColor,
        contentPadding = contentPadding,
        content = content
    )
}

@Composable
fun <T> IosSegmentedControl(
    items: List<T>,
    selectedItem: T,
    itemLabel: (T) -> String,
    onItemSelected: (T) -> Unit,
    modifier: Modifier = Modifier,
    itemTestTagPrefix: String = "segment",
    highlightActiveAmber: Boolean = false
) {
    val colors = QrSwiftTokens.colors
    val trackShape = RoundedCornerShape(14.dp)

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = trackShape,
        color = colors.secondarySurface,
        border = BorderStroke(1.dp, colors.border)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            items.forEachIndexed { index, item ->
                val isSelected = item == selectedItem
                val targetBg = when {
                    isSelected && highlightActiveAmber -> colors.amberAccent
                    isSelected -> colors.elevatedSurface
                    else -> Color.Transparent
                }
                val targetFg = when {
                    isSelected && highlightActiveAmber -> colors.obsidianDeep
                    isSelected -> colors.textPrimary
                    else -> colors.textSecondary
                }
                val bgColor by animateColorAsState(
                    targetValue = targetBg,
                    animationSpec = tween(durationMillis = 140),
                    label = "segment_bg"
                )
                val textColor by animateColorAsState(
                    targetValue = targetFg,
                    animationSpec = tween(durationMillis = 140),
                    label = "segment_fg"
                )
                val pillShape = RoundedCornerShape(10.dp)

                Surface(
                    shape = pillShape,
                    color = bgColor,
                    border = when {
                        isSelected && highlightActiveAmber -> BorderStroke(1.dp, colors.amberGlow)
                        isSelected -> BorderStroke(1.dp, colors.border)
                        else -> null
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 42.dp)
                        .then(
                            if (isSelected) {
                                Modifier.shadow(
                                    elevation = if (highlightActiveAmber) 5.dp else if (colors.isDark) 2.dp else 3.dp,
                                    shape = pillShape,
                                    ambientColor = if (highlightActiveAmber) colors.amberGlow.copy(alpha = 0.4f) else colors.ambientShadow,
                                    spotColor = if (highlightActiveAmber) colors.amberGlow.copy(alpha = 0.5f) else colors.spotShadow,
                                    clip = false
                                )
                            } else Modifier
                        )
                        .clip(pillShape)
                        .clickable { onItemSelected(item) }
                        .testTag("${itemTestTagPrefix}_$index")
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 9.dp)
                    ) {
                        Text(
                            text = itemLabel(item),
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = textColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SwiftPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    testTag: String? = null
) {
    Premium3DButton(
        text = text,
        onClick = onClick,
        modifier = modifier,
        style = Premium3DButtonStyle.PRIMARY,
        icon = icon,
        enabled = enabled,
        testTag = testTag
    )
}

@Composable
fun SwiftTonalButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    isDestructive: Boolean = false,
    testTag: String? = null
) {
    Premium3DButton(
        text = text,
        onClick = onClick,
        modifier = modifier,
        style = if (isDestructive) Premium3DButtonStyle.DESTRUCTIVE else Premium3DButtonStyle.SECONDARY,
        icon = icon,
        enabled = enabled,
        testTag = testTag
    )
}

/**
 * Unified WCAG AA high-contrast text field colors for Light & Dark modes.
 */
@Composable
fun swiftTextFieldColors(): TextFieldColors {
    val colors = QrSwiftTokens.colors
    return OutlinedTextFieldDefaults.colors(
        focusedTextColor = colors.textPrimary,
        unfocusedTextColor = colors.textPrimary,
        disabledTextColor = colors.disabledText,
        errorTextColor = colors.textPrimary,
        focusedContainerColor = colors.inputBackground,
        unfocusedContainerColor = colors.inputBackground,
        disabledContainerColor = colors.disabledBackground,
        errorContainerColor = colors.inputBackground,
        cursorColor = colors.amberAccent,
        errorCursorColor = colors.destructive,
        focusedBorderColor = colors.amberAccent,
        unfocusedBorderColor = colors.borderStrong,
        disabledBorderColor = colors.border,
        errorBorderColor = colors.destructive,
        focusedPlaceholderColor = colors.placeholder,
        unfocusedPlaceholderColor = colors.placeholder,
        focusedLeadingIconColor = colors.textSecondary,
        unfocusedLeadingIconColor = colors.textSecondary,
        focusedTrailingIconColor = colors.textSecondary,
        unfocusedTrailingIconColor = colors.textSecondary
    )
}

/**
 * Sculpted deep obsidian text input box matching Brand Identity V2.0
 * (Create QR Text Content & Bulk Studio Line-by-Line Entries).
 */
@Composable
fun obsidianTextFieldColors(): TextFieldColors {
    val colors = QrSwiftTokens.colors
    return OutlinedTextFieldDefaults.colors(
        focusedTextColor = Color.White,
        unfocusedTextColor = Color.White,
        disabledTextColor = Color(0xFF9AA8BA),
        errorTextColor = Color.White,
        focusedContainerColor = colors.obsidianSurface,
        unfocusedContainerColor = colors.obsidianSurface,
        disabledContainerColor = colors.obsidianSurface.copy(alpha = 0.7f),
        errorContainerColor = colors.obsidianSurface,
        cursorColor = colors.amberAccent,
        errorCursorColor = colors.destructive,
        focusedBorderColor = colors.amberGlow,
        unfocusedBorderColor = colors.amberGlow.copy(alpha = 0.28f),
        disabledBorderColor = Color(0xFF334254),
        errorBorderColor = colors.destructive,
        focusedPlaceholderColor = Color(0xFFA7B4C6),
        unfocusedPlaceholderColor = Color(0xFFA7B4C6),
        focusedLeadingIconColor = Color(0xFFC2CDDC),
        unfocusedLeadingIconColor = Color(0xFFC2CDDC),
        focusedTrailingIconColor = Color(0xFFC2CDDC),
        unfocusedTrailingIconColor = Color(0xFFC2CDDC)
    )
}

@Composable
fun StatusPillBadge(
    text: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    borderColor: Color? = null
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(100.dp),
        color = containerColor,
        border = borderColor?.let { BorderStroke(1.dp, it) }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(14.dp)
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun SwiftEmptyState(
    icon: ImageVector,
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null
) {
    val colors = QrSwiftTokens.colors

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 28.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Premium3DIconBadge(
            icon = icon,
            contentDescription = null,
            size = 64.dp,
            iconSize = 28.dp
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = colors.textPrimary,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
            textAlign = TextAlign.Center
        )
        if (action != null) {
            Spacer(modifier = Modifier.height(20.dp))
            action()
        }
    }
}

object AndroidIntentHelper {

    fun copyTextToClipboard(context: Context, label: String, text: String): Boolean {
        return runCatching {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
            true
        }.getOrDefault(false)
    }

    fun readTextFromClipboard(context: Context): String? {
        return runCatching {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val clip = clipboard.primaryClip ?: return null
            if (clip.itemCount > 0) clip.getItemAt(0).coerceToText(context)?.toString() else null
        }.getOrNull()
    }

    fun sharePlainText(context: Context, text: String, chooserTitle: String = "Share QR Content") {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, chooserTitle))
        }
    }

    fun shareFileUri(
        context: Context,
        uri: Uri,
        mimeType: String,
        chooserTitle: String
    ) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newUri(context.contentResolver, chooserTitle, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, chooserTitle))
        }
    }

    /**
     * Opens ONLY verified http:// or https:// URLs upon explicit user confirmation.
     */
    fun openVerifiedHttpUrl(context: Context, url: String): Boolean {
        val trimmed = url.trim()
        val lower = trimmed.lowercase()
        if (!lower.startsWith("https://") && !lower.startsWith("http://")) {
            return false
        }
        return runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(trimmed)).apply {
                addCategory(Intent.CATEGORY_BROWSABLE)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun openAppSettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null)
        )
        runCatching { context.startActivity(intent) }
    }
}
