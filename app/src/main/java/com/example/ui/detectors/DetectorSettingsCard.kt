package com.example.ui.detectors

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.domain.sku.BinLocations
import com.example.domain.sku.DetectionFocus
import com.example.ui.components.Premium3DButton
import com.example.ui.components.Premium3DButtonStyle
import com.example.ui.components.Premium3DCard
import com.example.ui.theme.QrSwiftTokens

/**
 * Smart Detectors settings, shown on the Smart Detectors screen itself: the accuracy it starts with and the bin
 * layout. Saved on this phone only. Defaults are the app's own behaviour.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun DetectorSettingsCard(
    focus: DetectionFocus,
    onFocusChanged: (DetectionFocus) -> Unit,
    savedBinRules: String?,
    onSaveBinRules: (String) -> Boolean,
    onResetBinRules: () -> Unit
) {
    val colors = QrSwiftTokens.colors
    val shown = savedBinRules ?: BinLocations.encodeRules(BinLocations.DEFAULT_RULES)
    var text by remember(shown) { mutableStateOf(shown) }
    var note by remember { mutableStateOf<String?>(null) }

    Premium3DCard(contentPadding = PaddingValues(16.dp), elevation = 4.dp, testTag = "detector_settings_card") {
        Text("Smart Detectors settings", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
        Text("Saved on this phone only.", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
        Spacer(Modifier.height(10.dp))
        Text("Starts by looking for", style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
        Spacer(Modifier.height(6.dp))
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            DetectionFocus.entries.forEach { f ->
                val on = f == focus
                Box(
                    Modifier.clip(RoundedCornerShape(50)).background(if (on) colors.accent else colors.accentSoft)
                        .clickable { onFocusChanged(f) }.padding(horizontal = 12.dp, vertical = 8.dp)
                        .testTag("settings_focus_${f.name.lowercase()}")
                ) {
                    Text(f.label, style = MaterialTheme.typography.labelMedium, color = if (on) colors.primaryButtonText else colors.accentOnSoft)
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Text("Bin rules", style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
        Text(
            "One line per aisle range: letter, aisles, top level. For example F 1-20 H means F-01 to F-20, levels A to H.",
            style = MaterialTheme.typography.bodySmall, color = colors.textSecondary
        )
        Spacer(Modifier.height(6.dp))
        OutlinedTextField(
            value = text, onValueChange = { text = it }, minLines = 4, maxLines = 12,
            modifier = Modifier.fillMaxWidth().testTag("detector_bin_rules_input")
        )
        note?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary) }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Premium3DButton(
                text = "Save rules",
                onClick = {
                    note = if (onSaveBinRules(text)) "Saved on this phone." else "A line was not understood. Use: F 1-20 H"
                },
                modifier = Modifier.weight(1f), testTag = "detector_bin_rules_save"
            )
            Premium3DButton(
                text = "Reset",
                style = Premium3DButtonStyle.SECONDARY,
                onClick = { onResetBinRules(); note = "Back to the app's own layout." },
                modifier = Modifier.weight(1f), testTag = "detector_bin_rules_reset"
            )
        }
    }
}
