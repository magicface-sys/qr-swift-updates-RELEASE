package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

/**
 * Smooth entrance for a block of the screen: it fades in and glides up a little, one block after another.
 * [index] sets the order (about 70 ms apart). Plays once when the block first appears; the content is composed
 * immediately, so layout, tests and accessibility see it from the first frame.
 */
@Composable
fun PremiumEntrance(index: Int, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        progress.animateTo(
            1f,
            tween(durationMillis = 420, delayMillis = (index.coerceIn(0, 10)) * 70, easing = FastOutSlowInEasing)
        )
    }
    Box(
        modifier.graphicsLayer {
            val p = progress.value
            alpha = p
            translationY = (1f - p) * 28.dp.toPx()
        }
    ) { content() }
}
