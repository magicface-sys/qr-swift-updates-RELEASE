package com.example.ui.assistant

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal val AiDeepSpace = Color(0xFF0B0F19)
internal val AiViolet = Color(0xFF202B37)
internal val AiCyan = Color(0xFFFF8700)
internal val AiPink = Color(0xFFF78D21)

/** Slowly drifting glowing blobs on a deep-obsidian base: the assistant's animated background. */
@Composable
fun AiGlowBackground(accent: Color, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "ai_bg")
    val t by transition.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(18000, easing = LinearEasing), RepeatMode.Restart),
        label = "ai_bg_t"
    )
    Canvas(modifier = modifier.fillMaxSize()) {
        drawRect(Brush.verticalGradient(listOf(AiDeepSpace, Color(0xFF141C26), AiDeepSpace)))
        val a = (t * 2 * PI).toFloat()
        fun blob(color: Color, cx: Float, cy: Float, radius: Float, alpha: Float) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(color.copy(alpha = alpha), Color.Transparent),
                    center = Offset(cx, cy), radius = radius
                ),
                radius = radius, center = Offset(cx, cy)
            )
        }
        val w = size.width
        val h = size.height
        blob(accent, w * (0.25f + 0.12f * cos(a)), h * (0.22f + 0.08f * sin(a)), w * 0.75f, 0.42f)
        blob(AiCyan, w * (0.8f + 0.1f * sin(a + 1f)), h * (0.5f + 0.1f * cos(a + 2f)), w * 0.7f, 0.28f)
        blob(AiPink, w * (0.35f + 0.15f * sin(a + 3f)), h * (0.85f + 0.06f * cos(a)), w * 0.8f, 0.24f)
    }
}

/**
 * The floating "drop": a glossy 3D orb with a pulsing glow that gently floats.
 * [size] is the visible orb; the glow is drawn around it.
 */
@Composable
fun AiOrb(accent: Color, orbSize: Dp = 56.dp, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "ai_orb")
    val pulse by transition.animateFloat(
        initialValue = 0.35f, targetValue = 0.8f,
        animationSpec = infiniteRepeatable(tween(1800), RepeatMode.Reverse), label = "pulse"
    )
    val float by transition.animateFloat(
        initialValue = -2f, targetValue = 2f,
        animationSpec = infiniteRepeatable(tween(2400), RepeatMode.Reverse), label = "float"
    )
    val spin by transition.animateFloat(
        initialValue = 0f, targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(6000, easing = LinearEasing), RepeatMode.Restart), label = "spin"
    )
    Box(modifier = modifier.size(orbSize * 1.7f)) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val c = Offset(size.width / 2f, size.height / 2f + float.dp.toPx())
            val r = orbSize.toPx() / 2f
            // Outer glow
            drawCircle(
                brush = Brush.radialGradient(listOf(accent.copy(alpha = pulse), Color.Transparent), center = c, radius = r * 1.75f),
                radius = r * 1.75f, center = c
            )
            // Ground shadow gives the orb depth
            drawOval(
                color = Color.Black.copy(alpha = 0.28f),
                topLeft = Offset(c.x - r * 0.7f, c.y + r * 1.05f),
                size = androidx.compose.ui.geometry.Size(r * 1.4f, r * 0.3f)
            )
            // Body: light from the top-left
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White.copy(alpha = 0.95f), accent, AiViolet.copy(alpha = 0.95f), Color(0xFF0B0F19)),
                    center = Offset(c.x - r * 0.35f, c.y - r * 0.4f), radius = r * 1.5f
                ),
                radius = r, center = c
            )
            // Rotating rim light
            drawCircle(
                brush = Brush.sweepGradient(
                    listOf(Color.Transparent, AiCyan.copy(alpha = 0.9f), Color.Transparent, Color.Transparent),
                    center = c
                ),
                radius = r - 1.5f.dp.toPx(), center = c, style = Stroke(width = 2.5f.dp.toPx())
            )
            // Specular highlight
            drawOval(
                color = Color.White.copy(alpha = 0.75f),
                topLeft = Offset(c.x - r * 0.55f, c.y - r * 0.78f),
                size = androidx.compose.ui.geometry.Size(r * 0.85f, r * 0.42f)
            )
            // Small spinning spark so the orb feels alive
            val ang = (spin * PI / 180f).toFloat()
            drawCircle(Color.White.copy(alpha = 0.9f), radius = 2.5f.dp.toPx(), center = Offset(c.x + r * 0.55f * cos(ang), c.y + r * 0.55f * sin(ang)))
        }
    }
}
