package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.QrPureWhite
import com.example.ui.theme.QrSwiftTokens

/**
 * Balanced Premium 3D Card:
 * - Soft directional shadow (controlled ambient + spot color)
 * - Crisp 1dp theme border
 * - Subtle top specular rim highlight drawn natively without blur or heavy layers
 * - Optional tactile press elevation depress via animateDpAsState
 */
@Composable
fun Premium3DCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 20.dp,
    elevation: Dp = 6.dp,
    containerColor: Color = QrSwiftTokens.colors.elevatedSurface,
    borderColor: Color = QrSwiftTokens.colors.border,
    contentPadding: PaddingValues = PaddingValues(18.dp),
    onClick: (() -> Unit)? = null,
    testTag: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = QrSwiftTokens.colors
    val shape = RoundedCornerShape(cornerRadius)
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val targetElevation = when {
        onClick != null && isPressed -> 1.dp
        colors.isDark -> (elevation * 0.65f).coerceAtLeast(2.dp)
        else -> elevation
    }
    val animatedElevation by animateDpAsState(
        targetValue = targetElevation,
        animationSpec = tween(durationMillis = 100),
        label = "card_3d_elevation"
    )
    val pressScale by animateFloatAsState(
        targetValue = if (onClick != null && isPressed) 0.965f else 1f,
        animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.55f, stiffness = 500f),
        label = "card_3d_scale"
    )
    val highlightColor = colors.highlightEdge

    val baseModifier = modifier
        .fillMaxWidth()
        .graphicsLayer {
            scaleX = pressScale
            scaleY = pressScale
        }
        .shadow(
            elevation = animatedElevation,
            shape = shape,
            ambientColor = colors.ambientShadow,
            spotColor = colors.spotShadow,
            clip = false
        )

    Surface(
        modifier = baseModifier
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
        shape = shape,
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = 0.dp
    ) {
        val innerModifier = Modifier
            .fillMaxWidth()
            .drawWithContent {
                drawContent()
                val insetPx = cornerRadius.toPx() * 0.45f
                drawLine(
                    color = highlightColor,
                    start = Offset(insetPx, 1.dp.toPx()),
                    end = Offset((size.width - insetPx).coerceAtLeast(insetPx), 1.dp.toPx()),
                    strokeWidth = 1.dp.toPx()
                )
            }
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = androidx.compose.material3.ripple(),
                        onClick = onClick
                    )
                } else {
                    Modifier
                }
            )
            .padding(contentPadding)

        Column(
            modifier = innerModifier,
            content = content
        )
    }
}

enum class Premium3DButtonStyle {
    PRIMARY,
    SECONDARY,
    DESTRUCTIVE
}

/**
 * Tactile 3D Button with balanced depth:
 * - PRIMARY: crisp #3B82F6 -> #2563EB top-lit blue surface, pure white text, subtle blue shadow
 * - SECONDARY: pure #FFFFFF (Light) / #181D27 (Dark) surface, high-contrast dark/light text, visible border
 * - DESTRUCTIVE: accessible soft red surface with readable red text & border
 * - Tactile elevation depress via animateDpAsState + gentle scale on press
 */
@Composable
fun Premium3DButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: Premium3DButtonStyle = Premium3DButtonStyle.PRIMARY,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    testTag: String? = null
) {
    val colors = QrSwiftTokens.colors
    val shape = RoundedCornerShape(100.dp)
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val restElevation = when {
        !enabled -> 0.dp
        style == Premium3DButtonStyle.PRIMARY -> 8.dp
        else -> if (colors.isDark) 2.dp else 3.dp
    }
    val animatedElevation by animateDpAsState(
        targetValue = if (isPressed && enabled) 1.dp else restElevation,
        animationSpec = tween(durationMillis = 90),
        label = "btn_3d_elevation"
    )
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled) 0.982f else 1f,
        animationSpec = tween(durationMillis = 90),
        label = "btn_3d_scale"
    )

    val contentColor = when {
        !enabled -> colors.disabledText
        style == Premium3DButtonStyle.PRIMARY -> colors.primaryButtonText
        style == Premium3DButtonStyle.DESTRUCTIVE -> colors.destructiveOnSoft
        else -> colors.secondaryButtonText
    }
    val borderStroke = when {
        !enabled -> BorderStroke(1.dp, colors.border)
        style == Premium3DButtonStyle.PRIMARY -> BorderStroke(1.dp, colors.amberGlow.copy(alpha = 0.48f))
        style == Premium3DButtonStyle.DESTRUCTIVE -> BorderStroke(1.dp, colors.destructive.copy(alpha = 0.35f))
        else -> BorderStroke(1.dp, colors.secondaryButtonBorder)
    }
    val shadowSpotColor = if (style == Premium3DButtonStyle.PRIMARY && enabled) {
        colors.amberGlow.copy(alpha = 0.52f)
    } else {
        colors.spotShadow
    }
    val bgBrush = when {
        !enabled -> null
        style == Premium3DButtonStyle.PRIMARY -> Brush.verticalGradient(
            colors = listOf(colors.primaryButtonTop, colors.primaryButtonBg)
        )
        else -> null
    }
    val containerColor = when {
        !enabled -> colors.disabledBackground
        style == Premium3DButtonStyle.PRIMARY -> colors.primaryButtonBg
        style == Premium3DButtonStyle.DESTRUCTIVE -> colors.destructiveSoft
        else -> colors.secondaryButtonBg
    }

    Surface(
        shape = shape,
        color = containerColor,
        border = borderStroke,
        modifier = modifier
            .heightIn(min = 48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(
                elevation = animatedElevation,
                shape = shape,
                ambientColor = colors.ambientShadow,
                spotColor = shadowSpotColor,
                clip = false
            )
            .clip(shape)
            .then(if (bgBrush != null) Modifier.background(bgBrush) else Modifier)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick
            )
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 15.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(7.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Tactile 3D Icon Button meeting >= 48dp minimum touch target with raised circular/rounded surface.
 */
@Composable
fun Premium3DIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = QrSwiftTokens.colors.textPrimary,
    containerColor: Color = QrSwiftTokens.colors.elevatedSurface,
    shape: Shape = CircleShape,
    enabled: Boolean = true,
    testTag: String? = null
) {
    val colors = QrSwiftTokens.colors
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val elevation by animateDpAsState(
        targetValue = when {
            !enabled -> 0.dp
            isPressed -> 1.dp
            colors.isDark -> 3.dp
            else -> 4.dp
        },
        animationSpec = tween(durationMillis = 90),
        label = "icon_btn_3d_elev"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
    ) {
        Surface(
            shape = shape,
            color = if (enabled) containerColor else colors.disabledBackground,
            border = BorderStroke(1.dp, colors.border),
            modifier = Modifier
                .size(42.dp)
                .shadow(
                    elevation = elevation,
                    shape = shape,
                    ambientColor = colors.ambientShadow,
                    spotColor = colors.spotShadow,
                    clip = false
                )
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = if (enabled) tint else colors.disabledText,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

/**
 * Refined 3D layered icon badge (raised rounded-square surface with subtle specular depth).
 */
@Composable
fun Premium3DIconBadge(
    icon: ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    iconSize: Dp = 24.dp,
    prominent: Boolean = false
) {
    val colors = QrSwiftTokens.colors
    val shape = RoundedCornerShape(14.dp)
    val bgBrush = if (prominent) {
        Brush.verticalGradient(listOf(colors.primaryButtonTop, colors.primaryButtonBg))
    } else {
        Brush.verticalGradient(
            listOf(
                colors.accentSoft,
                if (colors.isDark) colors.secondarySurface else colors.accentSoft.copy(alpha = 0.65f)
            )
        )
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .shadow(
                elevation = if (prominent) 6.dp else 3.dp,
                shape = shape,
                ambientColor = colors.ambientShadow,
                spotColor = if (prominent) colors.accentShadow else colors.spotShadow,
                clip = false
            )
            .clip(shape)
            .background(bgBrush)
            .drawWithContent {
                drawContent()
                drawLine(
                    color = if (prominent) Color.White.copy(alpha = 0.35f) else colors.highlightEdge,
                    start = Offset(6.dp.toPx(), 1.dp.toPx()),
                    end = Offset(this.size.width - 6.dp.toPx(), 1.dp.toPx()),
                    strokeWidth = 1.dp.toPx()
                )
            }
    ) {
        Surface(
            color = Color.Transparent,
            shape = shape,
            border = BorderStroke(
                1.dp,
                if (prominent) Color.White.copy(alpha = 0.24f) else colors.accent.copy(alpha = 0.22f)
            ),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = if (prominent) Color.White else colors.accent,
                    modifier = Modifier.size(iconSize)
                )
            }
        }
    }
}

/**
 * Premium 3D Input Field:
 * Pure white surface in Light Mode (#FFFFFF), layered dark input in Dark Mode (#141821),
 * dark readable text, accessible placeholder, visible focus ring, and full multiline/Unicode support.
 */
@Composable
fun Premium3DInput(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    textStyle: TextStyle = MaterialTheme.typography.bodyLarge,
    minLines: Int = 1,
    maxLines: Int = Int.MAX_VALUE,
    singleLine: Boolean = false,
    isError: Boolean = false,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    obsidianSurface: Boolean = false,
    testTag: String? = null
) {
    val colors = QrSwiftTokens.colors
    val shape = RoundedCornerShape(14.dp)

    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = {
            Text(
                text = placeholder,
                style = MaterialTheme.typography.bodyLarge,
                color = if (obsidianSurface) Color(0xFFA7B4C6) else colors.placeholder
            )
        },
        textStyle = textStyle.copy(color = if (obsidianSurface) Color.White else colors.textPrimary),
        minLines = if (singleLine) 1 else minLines,
        maxLines = if (singleLine) 1 else maxLines,
        singleLine = singleLine,
        isError = isError,
        keyboardOptions = keyboardOptions,
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        shape = shape,
        colors = if (obsidianSurface) obsidianTextFieldColors() else swiftTextFieldColors(),
        modifier = modifier
            .fillMaxWidth()
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
    )
}

/**
 * Elevated QR Preview Pedestal:
 * Outer pedestal has subtle 3D elevation & shadow, while the inner quiet zone is 100% pure white (#FFFFFF)
 * and the QR code bitmap itself has ZERO transforms, ZERO gradients, ZERO shadows, and ZERO distortion.
 */
@Composable
fun Premium3DQRPreviewCard(
    bitmap: Bitmap?,
    isGenerating: Boolean,
    errorMessage: String?,
    emptyHint: String,
    modifier: Modifier = Modifier,
    previewSize: Dp = 220.dp,
    onQrClick: (() -> Unit)? = null,
    imageTestTag: String = "generator_qr_image",
    errorTestTag: String = "generator_error_text"
) {
    val colors = QrSwiftTokens.colors
    val outerShape = RoundedCornerShape(22.dp)

    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = outerShape,
            color = QrPureWhite,
            border = BorderStroke(1.dp, colors.border),
            modifier = Modifier
                .size(previewSize)
                .aspectRatio(1f)
                .shadow(
                    elevation = if (colors.isDark) 8.dp else 10.dp,
                    shape = outerShape,
                    ambientColor = colors.ambientShadow,
                    spotColor = colors.spotShadow,
                    clip = false
                )
        ) {
            // Flat, pure white quiet zone — never apply 3D transforms or gradients to QR modules
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .background(QrPureWhite)
                    .padding(14.dp)
            ) {
                AnimatedContent(
                    targetState = Triple(bitmap, isGenerating, errorMessage),
                    transitionSpec = { fadeIn(tween(140)) togetherWith fadeOut(tween(120)) },
                    label = "qr_3d_preview_state"
                ) { (bmp, loading, error) ->
                    when {
                        error != null -> {
                            Text(
                                text = error,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.destructive,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .padding(8.dp)
                                    .testTag(errorTestTag)
                            )
                        }
                        bmp != null -> {
                            val imageBitmap = remember(bmp) { bmp.asImageBitmap() }
                            Image(
                                bitmap = imageBitmap,
                                contentDescription = "Generated QR code preview",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .then(
                                        if (onQrClick != null) Modifier.clickable(onClick = onQrClick)
                                        else Modifier
                                    )
                                    .testTag(imageTestTag)
                            )
                        }
                        loading -> {
                            CircularProgressIndicator(
                                strokeWidth = 2.5.dp,
                                color = colors.accent,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                        else -> {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                                modifier = Modifier.padding(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.QrCode2,
                                    contentDescription = null,
                                    tint = colors.textMuted,
                                    modifier = Modifier.size(44.dp)
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = emptyHint,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Consistent Premium 3D Section Header with optional subtitle and trailing action.
 */
@Composable
fun Premium3DSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    trailingAction: (@Composable () -> Unit)? = null
) {
    val colors = QrSwiftTokens.colors

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (trailingAction != null) {
            Spacer(modifier = Modifier.width(8.dp))
            trailingAction()
        }
    }
}

/**
 * Elevated Tactile Action Card with 3D icon badge, crisp title, readable subtitle, and optional chevron.
 */
@Composable
fun Premium3DActionCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    prominentIcon: Boolean = false,
    showChevron: Boolean = true,
    testTag: String? = null
) {
    val colors = QrSwiftTokens.colors

    Premium3DCard(
        modifier = modifier,
        cornerRadius = 20.dp,
        elevation = 6.dp,
        contentPadding = PaddingValues(16.dp),
        onClick = onClick,
        testTag = testTag
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Premium3DIconBadge(
                icon = icon,
                contentDescription = title,
                size = 46.dp,
                iconSize = 23.dp,
                prominent = prominentIcon
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (showChevron) {
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                    contentDescription = null,
                    tint = colors.textMuted,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}
