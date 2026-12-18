package com.example.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.HeroGradientEnd
import com.example.ui.theme.HeroGradientMid
import com.example.ui.theme.HeroGradientStart
import com.example.ui.theme.LightTextPrimary
import com.example.ui.theme.PureWhite
import com.example.ui.theme.QrSwiftExtendedColors
import com.example.ui.theme.QrSwiftTokens

/**
 * Lightweight native atmospheric backdrop matching the deep midnight-indigo radial glow
 * in Dark Mode and soft airy cool-indigo canvas in Light Mode.
 */
fun Modifier.atmosphericBackdrop(colors: QrSwiftExtendedColors): Modifier = if (colors.hasBackgroundImage) {
    // A custom wallpaper is drawn behind the whole app; do not paint over it.
    this
} else drawBehind {
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(colors.canvasBackground, colors.canvasBottom)
        )
    )
    drawRect(
        brush = Brush.radialGradient(
            colors = listOf(
                colors.canvasGlowTop.copy(alpha = if (colors.isDark) 0.9f else 0.75f),
                Color.Transparent
            ),
            center = Offset(size.width * 0.5f, size.height * 0.06f),
            radius = size.width * 1.15f
        )
    )
}

/**
 * Signature Electric Blue -> Indigo -> Purple Hero 3D Banner Card:
 * Features bold display headline, crisp white pill CTA button + translucent secondary pill,
 * tilted 3D QR studio device graphic on the right, and circular forward badge.
 */
@Composable
fun Hero3DBannerCard(
    headline: String,
    primaryCtaLabel: String,
    secondaryCtaLabel: String,
    onPrimaryClick: () -> Unit,
    onSecondaryClick: () -> Unit,
    modifier: Modifier = Modifier,
    cardTestTag: String = "home_create_card",
    primaryButtonTestTag: String = "home_create_text_button",
    secondaryButtonTestTag: String = "home_create_url_button"
) {
    val shape = RoundedCornerShape(24.dp)
    val heroBrush = Brush.linearGradient(
        colors = listOf(HeroGradientStart, HeroGradientMid, HeroGradientEnd),
        start = Offset(0f, 0f),
        end = Offset(900f, 700f)
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = 14.dp,
                shape = shape,
                ambientColor = HeroGradientMid.copy(alpha = 0.45f),
                spotColor = HeroGradientEnd.copy(alpha = 0.55f),
                clip = false
            )
            .clip(shape)
            .background(heroBrush)
            .drawWithContent {
                drawContent()
                // Crisp luminous specular edge along top of hero card
                drawLine(
                    color = Color.White.copy(alpha = 0.4f),
                    start = Offset(24.dp.toPx(), 1.dp.toPx()),
                    end = Offset(size.width - 24.dp.toPx(), 1.dp.toPx()),
                    strokeWidth = 1.dp.toPx()
                )
            }
            .testTag(cardTestTag)
    ) {
        // Soft ambient purple-cyan glow orbs inside the hero card
        Canvas(modifier = Modifier.matchParentSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x55FF6AD5), Color.Transparent),
                    center = Offset(size.width * 0.78f, size.height * 0.48f),
                    radius = size.width * 0.36f
                ),
                center = Offset(size.width * 0.78f, size.height * 0.48f),
                radius = size.width * 0.36f
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x4038BDF8), Color.Transparent),
                    center = Offset(size.width * 0.12f, size.height * 0.15f),
                    radius = size.width * 0.34f
                ),
                center = Offset(size.width * 0.12f, size.height * 0.15f),
                radius = size.width * 0.34f
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1.18f),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = headline,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 22.sp,
                        lineHeight = 28.sp,
                        letterSpacing = (-0.3).sp
                    ),
                    color = PureWhite
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Crisp pure-white pill CTA (inspired by the "Explore" pill button)
                    Surface(
                        shape = RoundedCornerShape(100.dp),
                        color = PureWhite,
                        shadowElevation = 4.dp,
                        modifier = Modifier
                            .heightIn(min = 42.dp)
                            .clip(RoundedCornerShape(100.dp))
                            .clickable(onClick = onPrimaryClick)
                            .testTag(primaryButtonTestTag)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = primaryCtaLabel,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = LightTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Translucent glass-white pill for URL QR shortcut
                    Surface(
                        shape = RoundedCornerShape(100.dp),
                        color = Color.White.copy(alpha = 0.2f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.42f)),
                        modifier = Modifier
                            .heightIn(min = 42.dp)
                            .clip(RoundedCornerShape(100.dp))
                            .clickable(onClick = onSecondaryClick)
                            .testTag(secondaryButtonTestTag)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = secondaryCtaLabel,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                                color = PureWhite,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            // Right side: Sleek tilted 3D mini QR device illustration + circular chevron badge
            Box(
                modifier = Modifier
                    .width(106.dp)
                    .height(126.dp),
                contentAlignment = Alignment.Center
            ) {
                Tilted3DQrDeviceArtwork(
                    modifier = Modifier
                        .size(width = 86.dp, height = 114.dp)
                        .graphicsLayer {
                            rotationZ = 14f
                        }
                )

                Surface(
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.28f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .size(30.dp)
                        .align(Alignment.BottomEnd)
                        .clip(CircleShape)
                        .clickable(onClick = onPrimaryClick)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                            contentDescription = primaryCtaLabel,
                            tint = PureWhite,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Pure vector Compose 3D mini phone/QR emblem rendered inside the hero banner
 * (zero raster blur, crisp at any screen density).
 */
@Composable
private fun Tilted3DQrDeviceArtwork(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val radius = CornerRadius(14.dp.toPx(), 14.dp.toPx())

        // Soft ambient back shadow
        drawRoundRect(
            color = Color(0x55080B24),
            topLeft = Offset(4.dp.toPx(), 6.dp.toPx()),
            size = Size(w, h),
            cornerRadius = radius
        )

        // Outer metallic indigo-obsidian bezel
        drawRoundRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFF1F2A5C), Color(0xFF0B102B))
            ),
            topLeft = Offset.Zero,
            size = Size(w, h),
            cornerRadius = radius
        )

        // Luminous glass rim
        drawRoundRect(
            color = Color(0x88A5B4FC),
            topLeft = Offset.Zero,
            size = Size(w, h),
            cornerRadius = radius,
            style = Stroke(width = 1.5.dp.toPx())
        )

        // Inner vibrant glowing screen
        val pad = 5.dp.toPx()
        val innerW = w - pad * 2
        val innerH = h - pad * 2
        drawRoundRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFF4F8BFF), Color(0xFF6D4CFF), Color(0xFF282068))
            ),
            topLeft = Offset(pad, pad),
            size = Size(innerW, innerH),
            cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
        )

        // Top pill notch
        val notchW = innerW * 0.34f
        drawRoundRect(
            color = Color(0xCC0A0F28),
            topLeft = Offset((w - notchW) / 2f, pad + 4.dp.toPx()),
            size = Size(notchW, 4.dp.toPx()),
            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
        )

        // Crisp floating white QR square card inside mini screen
        val qrBoxSize = innerW * 0.62f
        val qrLeft = (w - qrBoxSize) / 2f
        val qrTop = pad + 16.dp.toPx()
        drawRoundRect(
            color = Color.White.copy(alpha = 0.94f),
            topLeft = Offset(qrLeft, qrTop),
            size = Size(qrBoxSize, qrBoxSize),
            cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
        )

        // Stylized crisp QR finder squares inside the mini card
        val cell = qrBoxSize / 7f
        val finderColor = Color(0xFF1E295E)
        val accentDot = Color(0xFF5D52FF)
        fun drawFinder(cx: Float, cy: Float) {
            drawRoundRect(
                color = finderColor,
                topLeft = Offset(qrLeft + cx * cell, qrTop + cy * cell),
                size = Size(cell * 2.1f, cell * 2.1f),
                cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
                style = Stroke(width = 1.8.dp.toPx())
            )
            drawRect(
                color = accentDot,
                topLeft = Offset(qrLeft + (cx + 0.65f) * cell, qrTop + (cy + 0.65f) * cell),
                size = Size(cell * 0.8f, cell * 0.8f)
            )
        }
        drawFinder(0.8f, 0.8f)
        drawFinder(4.1f, 0.8f)
        drawFinder(0.8f, 4.1f)
        // Mini data dots
        drawRect(finderColor, Offset(qrLeft + 4.2f * cell, qrTop + 4.2f * cell), Size(cell * 0.85f, cell * 0.85f))
        drawRect(accentDot, Offset(qrLeft + 5.3f * cell, qrTop + 5.2f * cell), Size(cell * 0.85f, cell * 0.85f))

        // Mini glowing UI bars below the QR preview
        val barTop = qrTop + qrBoxSize + 8.dp.toPx()
        drawRoundRect(
            color = Color.White.copy(alpha = 0.28f),
            topLeft = Offset(pad + 6.dp.toPx(), barTop),
            size = Size(innerW - 12.dp.toPx(), 10.dp.toPx()),
            cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx())
        )
        drawRoundRect(
            color = Color(0xFF38BDF8).copy(alpha = 0.85f),
            topLeft = Offset(pad + 6.dp.toPx(), barTop + 15.dp.toPx()),
            size = Size((innerW - 12.dp.toPx()) * 0.68f, 7.dp.toPx()),
            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
        )
    }
}

/**
 * Vibrant 3D Gradient Feature Tile (Coral-Rose, Cyan-Blue, or Orchid-Violet):
 * Directly inspired by the 3 colorful elevated feature tiles in the reference UI.
 */
@Composable
fun VibrantFeatureTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    gradientStart: Color,
    gradientEnd: Color,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
    locked: Boolean = false
) {
    val shape = RoundedCornerShape(20.dp)
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val animatedElevation by animateDpAsState(
        targetValue = if (isPressed) 2.dp else 9.dp,
        animationSpec = tween(durationMillis = 90),
        label = "feature_tile_elev"
    )
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.965f else 1f,
        animationSpec = tween(durationMillis = 90),
        label = "feature_tile_scale"
    )

    Box(
        modifier = modifier
            .heightIn(min = 132.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(
                elevation = animatedElevation,
                shape = shape,
                ambientColor = gradientEnd.copy(alpha = 0.35f),
                spotColor = gradientEnd.copy(alpha = 0.55f),
                clip = false
            )
            .clip(shape)
            .background(
                Brush.verticalGradient(colors = listOf(gradientStart, gradientEnd))
            )
            .drawWithContent {
                drawContent()
                drawLine(
                    color = Color.White.copy(alpha = 0.42f),
                    start = Offset(14.dp.toPx(), 1.dp.toPx()),
                    end = Offset(size.width - 14.dp.toPx(), 1.dp.toPx()),
                    strokeWidth = 1.dp.toPx()
                )
            }
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(color = PureWhite),
                onClick = onClick
            )
            .testTag(testTag)
            .padding(horizontal = 10.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Surface(
                shape = CircleShape,
                color = Color.White.copy(alpha = 0.22f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = PureWhite,
                        modifier = Modifier.size(23.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    lineHeight = 18.sp
                ),
                color = PureWhite,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.5.sp,
                    lineHeight = 14.sp
                ),
                color = PureWhite.copy(alpha = 0.88f),
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (locked) {
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.34f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(22.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = "Login required",
                        tint = PureWhite,
                        modifier = Modifier.size(12.dp)
                    )
                }
            }
        }
    }
}
