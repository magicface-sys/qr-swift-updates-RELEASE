package com.example.ui.detectors

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.sku.DetectorTiles

private data class TileLook(val title: String, val icon: ImageVector, val glow: Color)

private fun look(tile: String) = when (tile) {
    DetectorTiles.CONTAINER -> TileLook("Container", Icons.Outlined.QrCode2, Color(0xFFFFB020))
    DetectorTiles.BIN -> TileLook("Bin", Icons.Outlined.LocationOn, Color(0xFF22D3EE))
    else -> TileLook("SKU", Icons.Outlined.Inventory2, Color(0xFF34D399))
}

/**
 * The three detectors as glowing, softly animated 3D tiles. Tap one to act on what the photo or screenshot
 * contained; press and hold, then drag sideways, to put the tiles in the order you like (saved on the phone).
 */
@Composable
fun DetectorTileRow(
    order: List<String>,
    counts: Map<String, Int>,
    onTap: (String) -> Unit,
    onMove: (from: Int, to: Int) -> Unit,
    onDragEnd: () -> Unit,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "detectorGlow")
    val pulse by transition.animateFloat(
        initialValue = 0.35f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1600, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "pulse"
    )
    val tilt by transition.animateFloat(
        initialValue = -4f, targetValue = 4f,
        animationSpec = infiniteRepeatable(tween(2800, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "tilt"
    )
    val currentOrder by rememberUpdatedState(order)
    val currentMove by rememberUpdatedState(onMove)
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            order.forEachIndexed { index, tile ->
                var drag by remember(tile) { mutableFloatStateOf(0f) }
                var width by remember { mutableIntStateOf(1) }
                var lifted by remember(tile) { mutableStateOf(false) }
                val l = look(tile)
                val n = counts[tile] ?: 0
                val shape = RoundedCornerShape(22.dp)
                val glow = l.glow.copy(alpha = if (n > 0) pulse else 0.25f)
                Box(
                    Modifier
                        .weight(1f)
                        .height(120.dp)
                        .graphicsLayer {
                            translationX = drag
                            rotationY = if (lifted) 0f else tilt
                            cameraDistance = 14f * density
                            scaleX = if (lifted) 1.06f else 1f
                            scaleY = if (lifted) 1.06f else 1f
                        }
                        .shadow(if (lifted) 18.dp else 10.dp, shape, ambientColor = glow, spotColor = glow)
                        .background(Brush.verticalGradient(listOf(l.glow.copy(alpha = 0.30f), Color(0xFF111827).copy(alpha = 0.55f))), shape)
                        .border(BorderStroke(2.dp, l.glow.copy(alpha = glow.alpha)), shape)
                        .semantics { contentDescription = "${l.title} detector, $n found. Press and hold to drag." }
                        .testTag("detector_tile_${tile.lowercase()}")
                        .pointerInput(tile) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = { lifted = true },
                                onDragEnd = { lifted = false; drag = 0f; onDragEnd() },
                                onDragCancel = { lifted = false; drag = 0f },
                                onDrag = { change, amount ->
                                    change.consume()
                                    drag += amount.x
                                    val step = width + 10.dp.toPx()
                                    val pos = currentOrder.indexOf(tile)
                                    if (drag > step * 0.6f && pos < currentOrder.lastIndex) {
                                        currentMove(pos, pos + 1); drag -= step
                                    } else if (drag < -step * 0.6f && pos > 0) {
                                        currentMove(pos, pos - 1); drag += step
                                    }
                                }
                            )
                        }
                        .clickable { onTap(tile) }
                        .onSizeChanged { width = it.width }
                ) {
                    Column(
                        Modifier.align(Alignment.Center).padding(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(l.icon, null, tint = Color.White, modifier = Modifier.alpha(0.6f + 0.4f * pulse))
                        Text(l.title, color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                        Text(
                            if (n > 0) "$n found" else "tap / add photo",
                            color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            }
        }
        Text(
            "Press and hold a tile, then drag to rearrange.",
            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
