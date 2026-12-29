package com.example.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.product.ProductRefreshMode
import com.example.domain.sku.DetectionFocus
import com.example.ui.components.Premium3DButton
import com.example.ui.components.Premium3DButtonStyle
import com.example.ui.components.Premium3DCard
import com.example.ui.theme.QrSwiftTokens

/**
 * Settings > Behaviour and My data. Everything here is saved on this phone only. The defaults are exactly what the
 * app did before these options existed.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun SettingsBehaviourAndData(
    detectorFocus: DetectionFocus,
    onDetectorFocusChanged: (DetectionFocus) -> Unit,
    refreshMode: ProductRefreshMode,
    onRefreshModeChanged: (ProductRefreshMode) -> Unit,
    containerPrefixes: List<String>,
    onAddContainerPrefix: (String) -> Unit,
    onRemoveContainerPrefix: (String) -> Unit,
    onOpenSmartDetectors: (() -> Unit)?
) {
    val colors = QrSwiftTokens.colors
    var prefixInput by remember { mutableStateOf("") }

    @Composable
    fun Chip(text: String, on: Boolean, tag: String, onClick: () -> Unit) {
        Box(
            Modifier.clip(RoundedCornerShape(50)).background(if (on) colors.accent else colors.accentSoft)
                .clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp).testTag(tag)
        ) {
            Text(text, style = MaterialTheme.typography.labelMedium, color = if (on) colors.primaryButtonText else colors.accentOnSoft)
        }
    }

    Premium3DCard(contentPadding = PaddingValues(16.dp), elevation = 4.dp, testTag = "settings_behaviour_section") {
        Text("Behaviour", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
        Text("Choose how the app reacts. Saved on this phone only.", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
        Spacer(Modifier.height(12.dp))
        Text("Smart Detectors looks for", style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
        Text("The accuracy it starts with. You can still change it inside Smart Detectors.", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
        Spacer(Modifier.height(6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            DetectionFocus.entries.forEach { f ->
                Chip(f.label, f == detectorFocus, "settings_focus_${f.name.lowercase()}") { onDetectorFocusChanged(f) }
            }
        }
        Spacer(Modifier.height(14.dp))
        Text("Saved products: look for newer information", style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
        Spacer(Modifier.height(6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ProductRefreshMode.entries.forEach { m ->
                Chip(m.label, m == refreshMode, "settings_refresh_${m.name.lowercase()}") { onRefreshModeChanged(m) }
            }
        }
    }

    Spacer(Modifier.height(12.dp))

    Premium3DCard(contentPadding = PaddingValues(16.dp), elevation = 4.dp, testTag = "settings_mydata_section") {
        Text("My data", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
        Text(
            "Teach the app your own formats. They are kept on this phone and never uploaded.",
            style = MaterialTheme.typography.bodySmall, color = colors.textSecondary
        )
        Spacer(Modifier.height(12.dp))
        Text("My container ID prefixes", style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
        Text(
            "Add the start of your container IDs, for example BNO1-PO. Anything that starts with it is recognised as a container.",
            style = MaterialTheme.typography.bodySmall, color = colors.textSecondary
        )
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = prefixInput,
                onValueChange = { prefixInput = it.take(20) },
                label = { Text("Prefix") },
                singleLine = true,
                modifier = Modifier.weight(1f).testTag("settings_prefix_input")
            )
            Premium3DButton(
                text = "Add",
                enabled = prefixInput.isNotBlank(),
                onClick = { onAddContainerPrefix(prefixInput); prefixInput = "" },
                testTag = "settings_prefix_add"
            )
        }
        if (containerPrefixes.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                containerPrefixes.forEach { p ->
                    Row(
                        Modifier.clip(RoundedCornerShape(50)).background(colors.accentSoft)
                            .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
                            .testTag("settings_prefix_$p"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(p, style = MaterialTheme.typography.labelMedium, color = colors.accentOnSoft)
                        Box(Modifier.clickable { onRemoveContainerPrefix(p) }.padding(6.dp)) {
                            Icon(Icons.Outlined.Close, contentDescription = "Remove $p", tint = colors.accentOnSoft, modifier = Modifier.height(16.dp))
                        }
                    }
                }
            }
        }
        if (onOpenSmartDetectors != null) {
            Spacer(Modifier.height(14.dp))
            Text("My SKU/EAN items and bins", style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
            Text(
                "Add your own items, names you use for them, and bin locations. Each one you add makes the next lookup more accurate.",
                style = MaterialTheme.typography.bodySmall, color = colors.textSecondary
            )
            Spacer(Modifier.height(8.dp))
            Premium3DButton(
                text = "Open Smart Detectors to add items",
                style = Premium3DButtonStyle.SECONDARY,
                onClick = onOpenSmartDetectors,
                testTag = "settings_open_detectors",
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
    Spacer(Modifier.height(12.dp))
}
