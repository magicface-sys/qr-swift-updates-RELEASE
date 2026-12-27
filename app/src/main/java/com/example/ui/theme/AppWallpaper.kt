package com.example.ui.theme

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.example.data.appearance.BackgroundImageStore

/** Draws the user's wallpaper plus a dim layer (for text legibility) behind the whole app. */
@Composable
fun AppWallpaper(
    store: BackgroundImageStore,
    customization: ThemeCustomization,
    isDark: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = if (isDark) DarkCanvasBottom else LightCanvasBottom
    // Solid base so there is never a transparent window flash, even before the image decodes.
    val gradient = if (isDark) {
        Brush.verticalGradient(listOf(Color(0xFF080E1A), Color(0xFF0F182B), Color(0xFF070C17)))
    } else {
        Brush.verticalGradient(listOf(Color(0xFFEAF1FA), Color(0xFFF4F7FC), Color(0xFFDCE8F7)))
    }
    Box(modifier = modifier.fillMaxSize().background(colors))
    if (!customization.hasBackgroundImage) {
        Box(modifier = Modifier.fillMaxSize().background(gradient))
        run {
            // Subtle warm glow behind the main content, as in the neumorphic design.
            Box(
                modifier = Modifier.fillMaxSize().background(
                    Brush.radialGradient(
                        colors = listOf(Color(0xFFFFB66D).copy(alpha = if (isDark) 0.09f else 0.16f), Color.Transparent),
                        center = androidx.compose.ui.geometry.Offset(540f, 700f),
                        radius = 900f
                    )
                )
            )
        }
    }
    if (!customization.hasBackgroundImage) return

    var image by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(customization.backgroundImageVersion) {
        image = store.load()?.asImageBitmap()
    }
    image?.let {
        Image(
            bitmap = it,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    (if (isDark) Color.Black else Color.White)
                        .copy(alpha = customization.backgroundDimPercent.coerceIn(0, 80) / 100f)
                )
        )
    }
}
