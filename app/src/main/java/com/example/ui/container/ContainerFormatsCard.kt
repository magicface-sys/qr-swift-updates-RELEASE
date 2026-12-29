package com.example.ui.container

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxWidth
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
import com.example.ui.components.Premium3DButton
import com.example.ui.components.Premium3DCard
import com.example.ui.theme.QrSwiftTokens

/** Generate Container setting: the start of the person's own container IDs. Saved on this phone only. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun ContainerFormatsCard(
    prefixes: List<String>,
    onAdd: (String) -> Unit,
    onRemove: (String) -> Unit
) {
    val colors = QrSwiftTokens.colors
    var input by remember { mutableStateOf("") }
    Premium3DCard(cornerRadius = 20.dp, contentPadding = PaddingValues(16.dp), testTag = "container_formats_card") {
        Text("My container ID formats", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
        Text(
            "Add the start of your own container IDs, for example BNO1-PO. Anything that starts with it is recognised as a container, here and in Smart Detectors. Saved on this phone only.",
            style = MaterialTheme.typography.bodySmall, color = colors.textSecondary
        )
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = input, onValueChange = { input = it.take(20) }, label = { Text("ID start") }, singleLine = true,
                modifier = Modifier.weight(1f).testTag("settings_prefix_input")
            )
            Premium3DButton(text = "Add", enabled = input.isNotBlank(), onClick = { onAdd(input); input = "" }, testTag = "settings_prefix_add")
        }
        if (prefixes.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                prefixes.forEach { p ->
                    Row(
                        Modifier.clip(RoundedCornerShape(50)).background(colors.accentSoft)
                            .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp).testTag("settings_prefix_$p"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(p, style = MaterialTheme.typography.labelMedium, color = colors.accentOnSoft)
                        Box(Modifier.clickable { onRemove(p) }.padding(6.dp)) {
                            Icon(Icons.Outlined.Close, contentDescription = "Remove $p", tint = colors.accentOnSoft, modifier = Modifier.height(16.dp))
                        }
                    }
                }
            }
        }
    }
}
