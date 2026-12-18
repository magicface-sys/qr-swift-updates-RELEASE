package com.example.ui.theme

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.components.Premium3DCard

/** Font, text size and custom background image cards for the Customize Themes screen. */
@Composable
fun AppearanceExtrasCards(
    customization: ThemeCustomization,
    onCustomizationChanged: (ThemeCustomization) -> Unit,
    onBackgroundPicked: (Uri) -> Unit,
    onRemoveBackground: () -> Unit
) {
    val colors = QrSwiftTokens.colors

    // ---- Font ----
    Premium3DCard(cornerRadius = 20.dp, elevation = 5.dp, contentPadding = PaddingValues(16.dp)) {
        Text("Font", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
        Spacer(Modifier.height(4.dp))
        Text(
            "Choose the typeface used across the whole app.",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )
        Spacer(Modifier.height(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            AppFontStyle.entries.forEach { font ->
                val selected = customization.fontStyle == font
                Surface(
                    onClick = { onCustomizationChanged(customization.copy(fontStyle = font)) },
                    shape = RoundedCornerShape(16.dp),
                    color = if (selected) colors.accentSoft else colors.secondarySurface,
                    border = BorderStroke(
                        if (selected) 1.5.dp else 1.dp,
                        if (selected) colors.accent else colors.border
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("theme_font_${font.name.lowercase()}")
                ) {
                    Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                        Text(
                            font.displayName,
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = font.toFontFamily(),
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold
                            ),
                            color = colors.textPrimary
                        )
                        Text(
                            font.sample,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = font.toFontFamily()),
                            color = colors.textSecondary
                        )
                    }
                }
            }
        }
    }

    // ---- Text size ----
    var draftScale by remember(customization.textScalePercent) {
        mutableFloatStateOf(customization.textScalePercent.toFloat())
    }
    Premium3DCard(cornerRadius = 20.dp, elevation = 5.dp, contentPadding = PaddingValues(16.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Text size", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
            Text(
                "${draftScale.toInt()}%",
                style = MaterialTheme.typography.titleMedium,
                color = colors.accent,
                modifier = Modifier.testTag("theme_text_scale_value")
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            "Make all text smaller or larger.",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )
        Slider(
            value = draftScale,
            onValueChange = { draftScale = it },
            onValueChangeFinished = {
                onCustomizationChanged(
                    customization.copy(textScalePercent = clampTextScale(draftScale.toInt()))
                )
            },
            valueRange = TEXT_SCALE_MIN.toFloat()..TEXT_SCALE_MAX.toFloat(),
            steps = (TEXT_SCALE_MAX - TEXT_SCALE_MIN) / 5 - 1,
            modifier = Modifier.testTag("theme_text_scale_slider")
        )
        // Live preview responds while dragging, independent of the committed value.
        val preview = remember(customization.fontStyle, draftScale) {
            qrSwiftTypography(customization.fontStyle, draftScale.toInt())
        }
        Text("The quick brown fox jumps over the lazy dog.", style = preview.bodyLarge, color = colors.textPrimary)
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = { onCustomizationChanged(customization.copy(textScalePercent = TEXT_SCALE_DEFAULT)) },
            enabled = customization.textScalePercent != TEXT_SCALE_DEFAULT
        ) { Text("Reset to 100%") }
    }

    // ---- Background image ----
    var draftDim by remember(customization.backgroundDimPercent) {
        mutableFloatStateOf(customization.backgroundDimPercent.toFloat())
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onBackgroundPicked(uri)
    }
    Premium3DCard(cornerRadius = 20.dp, elevation = 5.dp, contentPadding = PaddingValues(16.dp)) {
        Text("Background image", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
        Spacer(Modifier.height(4.dp))
        Text(
            "Use a photo from your gallery as the app background. It stays on this device only.",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = {
                    picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                modifier = Modifier.testTag("theme_background_choose")
            ) { Text(if (customization.hasBackgroundImage) "Change image" else "Choose image") }
            if (customization.hasBackgroundImage) {
                OutlinedButton(
                    onClick = onRemoveBackground,
                    modifier = Modifier.testTag("theme_background_remove")
                ) { Text("Remove") }
            }
        }
        if (customization.hasBackgroundImage) {
            Spacer(Modifier.height(12.dp))
            Text(
                "Dim overlay: ${draftDim.toInt()}%",
                style = MaterialTheme.typography.labelLarge,
                color = colors.textPrimary
            )
            Slider(
                value = draftDim,
                onValueChange = { draftDim = it },
                onValueChangeFinished = {
                    onCustomizationChanged(customization.copy(backgroundDimPercent = draftDim.toInt()))
                },
                valueRange = 0f..80f,
                steps = 15,
                modifier = Modifier.testTag("theme_background_dim_slider")
            )
            Text(
                "Raise the dim level if text is hard to read on a bright photo.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textMuted
            )
        }
    }
}
