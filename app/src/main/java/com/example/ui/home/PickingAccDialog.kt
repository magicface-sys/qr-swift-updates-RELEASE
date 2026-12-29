package com.example.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.domain.qr.PickingAcc
import com.example.domain.qr.PickingAccessory
import com.example.domain.qr.PickingBag
import com.example.domain.qr.PickingBags
import com.example.domain.qr.QrCodeEngine
import com.example.ui.theme.QrSwiftTokens

private val NAVY = Color(0xFF071A3B)

/**
 * Picking Acc.: BB NOW/Slot (Small / Medium / Large bags with ID + QR), Container, Insulated bag and Gel pad.
 * The last three show QR codes only; every refresh makes a new batch of IDs.
 */
@Composable
fun PickingAccDialog(onDismiss: () -> Unit) {
    val colors = QrSwiftTokens.colors
    var section by remember { mutableStateOf(-1) } // -1 = BB NOW/Slot
    val tabs = listOf("BB NOW/Slot") + PickingAccessory.entries.map { it.label }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.fillMaxSize().testTag("picking_acc_dialog")
                // Tapping any empty, transparent part of the screen closes Picking Acc.
                .clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null, onClick = onDismiss),
            color = colors.canvasBackground.copy(alpha = 0.35f)
        ) {
            Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Picking Acc.", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), color = colors.textPrimary)
                        Text("Scan-ready QR codes for picking", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.testTag("picking_acc_close")) {
                        Icon(Icons.Outlined.Close, contentDescription = "Close", tint = colors.textPrimary)
                    }
                }
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    tabs.forEachIndexed { i, label ->
                        val on = section == i - 1
                        Surface(
                            onClick = { section = i - 1 },
                            shape = RoundedCornerShape(50),
                            color = if (on) NAVY else colors.primarySurface.copy(alpha = 0.5f),
                            shadowElevation = 4.dp,
                            modifier = Modifier.testTag("picking_acc_tab_$i")
                        ) {
                            Text(
                                label,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = if (on) Color.White else colors.textPrimary,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                            )
                        }
                    }
                }
                if (section < 0) BbSlotPanel() else AccessoryQrPanel(PickingAccessory.entries[section])
            }
        }
    }
}

@Composable
private fun BbSlotPanel() {
    val colors = QrSwiftTokens.colors
    val engine = remember { QrCodeEngine() }
    var selected by remember { mutableStateOf<PickingBag?>(PickingBag.SMALL) }
    var ids by remember { mutableStateOf(PickingBag.entries.associateWith { it.sampleId }) }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            PickingBag.entries.forEach { bag ->
                val on = selected == bag
                val shape = RoundedCornerShape(18.dp)
                Box(
                    Modifier.weight(1f).height(76.dp)
                        .background(if (on) Color.White.copy(alpha = 0.92f) else colors.primarySurface.copy(alpha = 0.4f), shape)
                        .border(BorderStroke(1.dp, if (on) Color.Transparent else colors.border), shape)
                        .clickable { selected = bag }
                        .testTag("picking_bag_${bag.name.lowercase()}"),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(Icons.Outlined.ShoppingBag, null, tint = if (on) NAVY else colors.textSecondary)
                        Text(bag.label, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold), color = if (on) NAVY else colors.textSecondary)
                    }
                    if (on) {
                        Box(Modifier.align(Alignment.TopEnd).padding(6.dp).size(18.dp).background(Color(0xFF10B981), CircleShape), contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.Check, null, tint = Color.White, modifier = Modifier.size(12.dp))
                        }
                    }
                }
            }
        }
        selected?.let { bag ->
            val id = ids.getValue(bag)
            val qr = remember(id) { engine.generateQrBitmap(id, sizePx = 520).getOrNull() }
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text("BB NOW/Slot - ${bag.label}", style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
                        Text(id, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), fontFamily = FontFamily.Monospace, color = colors.textPrimary, modifier = Modifier.testTag("picking_acc_bag_id"))
                    }
                    IconButton(onClick = { ids = ids + (bag to PickingBags.refresh(bag, id)) }, modifier = Modifier.testTag("picking_acc_bag_refresh")) {
                        Icon(Icons.Outlined.Refresh, contentDescription = "Refresh ${bag.label} bag ID", tint = colors.accent)
                    }
                }
                qr?.let {
                    Box(Modifier.padding(top = 8.dp).background(Color.White, RoundedCornerShape(16.dp)).padding(10.dp)) {
                        Image(it.asImageBitmap(), contentDescription = "QR for $id", modifier = Modifier.size(220.dp).testTag("picking_acc_bag_qr"))
                    }
                }
            }
        }
    }
}

@Composable
private fun AccessoryQrPanel(acc: PickingAccessory) {
    val colors = QrSwiftTokens.colors
    val engine = remember { QrCodeEngine() }
    var batch by remember(acc) { mutableStateOf(PickingAcc.newBatch(acc)) }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(
            onClick = { batch = PickingAcc.newBatch(acc) },
            shape = RoundedCornerShape(50),
            color = NAVY,
            shadowElevation = 6.dp,
            modifier = Modifier.fillMaxWidth().testTag("picking_acc_refresh")
        ) {
            Row(Modifier.padding(vertical = 12.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Refresh, null, tint = Color.White)
                Text("  Refresh ${acc.label} QR codes", color = Color.White, style = MaterialTheme.typography.labelLarge)
            }
        }
        batch.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { id ->
                    val qr = remember(id) { engine.generateQrBitmap(id, sizePx = 420).getOrNull() }
                    Box(Modifier.weight(1f).background(Color.White, RoundedCornerShape(16.dp)).padding(10.dp), contentAlignment = Alignment.Center) {
                        qr?.let { Image(it.asImageBitmap(), contentDescription = "${acc.label} QR", modifier = Modifier.fillMaxWidth().testTag("picking_acc_qr")) }
                    }
                }
            }
        }
    }
}
