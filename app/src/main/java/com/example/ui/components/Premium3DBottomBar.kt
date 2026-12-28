package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.navigation.QrSwiftDestination
import com.example.ui.theme.QrSwiftTokens

/**
 * Floating Midnight-Obsidian Capsule Bottom Bar (Brand Identity V2.0):
 * - Always sculpted obsidian (#202B37) across Porcelain Light & Midnight Dark modes
 * - Glowing Solar Amber active tab icon, label & radial halo
 * - Respects WindowInsets.navigationBars so system gesture pill / 3-button nav never overlaps
 */
@Composable
fun Premium3DBottomBar(
    destinations: List<QrSwiftDestination>,
    currentDestination: QrSwiftDestination,
    onSelect: (QrSwiftDestination) -> Unit,
    modifier: Modifier = Modifier,
    lockedDestinations: Set<QrSwiftDestination> = emptySet()
) {
    val colors = QrSwiftTokens.colors
    val dockShape = RoundedCornerShape(28.dp)
    val inactiveTint = Color(0xFF9AA8BA)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(if (colors.hasBackgroundImage) Color.Transparent else colors.canvasBottom)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = dockShape,
            color = colors.obsidianSurface,
            border = BorderStroke(1.dp, colors.amberGlow.copy(alpha = 0.24f)),
            modifier = Modifier
                .fillMaxWidth()
                .shadow(
                    elevation = 14.dp,
                    shape = dockShape,
                    ambientColor = colors.obsidianDeep.copy(alpha = 0.45f),
                    spotColor = colors.amberGlow.copy(alpha = 0.34f),
                    clip = false
                )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                destinations.forEach { dest ->
                    val selected = dest == currentDestination
                    val pillColor by animateColorAsState(
                        targetValue = if (selected) colors.amberAccent.copy(alpha = 0.14f) else Color.Transparent,
                        animationSpec = tween(durationMillis = 200),
                        label = "nav_pill_bg"
                    )
                    val contentColor by animateColorAsState(
                        targetValue = if (selected) colors.amberAccent else inactiveTint,
                        animationSpec = tween(durationMillis = 150),
                        label = "nav_pill_fg"
                    )
                    val label = stringResource(dest.labelRes)
                    val itemShape = RoundedCornerShape(18.dp)

                    Surface(
                        shape = itemShape,
                        color = pillColor,
                        border = if (selected) {
                            BorderStroke(1.dp, colors.amberGlow.copy(alpha = 0.3f))
                        } else null,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp)
                            .clip(itemShape)
                            .then(
                                if (selected) {
                                    Modifier.drawBehind {
                                        drawCircle(
                                            brush = Brush.radialGradient(
                                                colors = listOf(
                                                    colors.amberGlow.copy(alpha = 0.26f),
                                                    Color.Transparent
                                                ),
                                                center = Offset(size.width / 2f, size.height * 0.42f),
                                                radius = size.width * 0.56f
                                            )
                                        )
                                    }
                                } else Modifier
                            )
                            .clickable { onSelect(dest) }
                            .testTag(dest.testTag)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            val isLocked = dest in lockedDestinations
                            Box(contentAlignment = Alignment.TopEnd) {
                                Icon(
                                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                    contentDescription = if (isLocked) "$label (Login required)" else label,
                                    tint = contentColor,
                                    modifier = Modifier.size(21.dp)
                                )
                                if (isLocked) {
                                    Icon(
                                        imageVector = Icons.Outlined.Lock,
                                        contentDescription = null,
                                        tint = colors.amberAccent,
                                        modifier = Modifier.size(10.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                ),
                                color = contentColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (selected) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Box(
                                    modifier = Modifier
                                        .size(width = 14.dp, height = 2.5.dp)
                                        .clip(CircleShape)
                                        .background(colors.amberAccent)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
