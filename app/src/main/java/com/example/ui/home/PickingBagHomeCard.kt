package com.example.ui.home

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import com.example.domain.qr.PickingBag
import com.example.domain.qr.PickingBags
import com.example.domain.qr.QrCodeEngine
import com.example.ui.components.Premium3DCard
import com.example.ui.theme.QrSwiftTokens

/**
 * Picking bags on the home screen, right under "Create Instant QR Codes": Small on the left, Medium in the
 * middle, Large on the right. The chosen bag shows its ID with a Refresh button (only the nine digits change)
 * and its QR just below, ready for the picker to scan.
 */
@Composable
fun PickingBagHomeCard(modifier: Modifier = Modifier) {
    val colors = QrSwiftTokens.colors
    val engine = remember { QrCodeEngine() }
    var selected by remember { mutableStateOf<PickingBag?>(null) }
    var ids by remember { mutableStateOf(PickingBag.entries.associateWith { it.sampleId }) }

    Premium3DCard(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = 24.dp,
        contentPadding = PaddingValues(14.dp),
        testTag = "home_picking_bag_card"
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.animateContentSize()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    Modifier.size(44.dp).background(colors.accent.copy(alpha = 0.16f), CircleShape),
                    contentAlignment = Alignment.Center
                ) { Icon(Icons.Outlined.ShoppingBag, null, tint = colors.accent) }
                Column {
                    Text("Picking Bag", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = colors.textPrimary)
                    Text("Select Bag Size", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                PickingBag.entries.forEach { bag ->
                    val on = selected == bag
                    val shape = RoundedCornerShape(18.dp)
                    Box(
                        Modifier
                            .weight(1f)
                            .height(76.dp)
                            .background(if (on) Color.White else Color.White.copy(alpha = 0.06f), shape)
                            .border(BorderStroke(1.dp, if (on) Color.Transparent else colors.border), shape)
                            .clickable { selected = if (on) null else bag }
                            .testTag("picking_bag_${bag.name.lowercase()}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(Icons.Outlined.ShoppingBag, null, tint = if (on) Color(0xFF111827) else colors.textSecondary)
                            Text(
                                bag.label,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = if (on) Color(0xFF111827) else colors.textSecondary
                            )
                        }
                        if (on) {
                            Box(
                                Modifier.align(Alignment.TopEnd).padding(6.dp).size(18.dp).background(Color(0xFF10B981), CircleShape),
                                contentAlignment = Alignment.Center
                            ) { Icon(Icons.Filled.Check, null, tint = Color.White, modifier = Modifier.size(12.dp)) }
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
                            Text("Picking bags - ${bag.label}", style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
                            Text(
                                id,
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                fontFamily = FontFamily.Monospace,
                                color = colors.textPrimary,
                                modifier = Modifier.testTag("home_picking_bag_id")
                            )
                        }
                        IconButton(
                            onClick = { ids = ids + (bag to PickingBags.refresh(bag, id)) },
                            modifier = Modifier.testTag("home_picking_bag_refresh")
                        ) { Icon(Icons.Outlined.Refresh, contentDescription = "Refresh ${bag.label} bag ID", tint = colors.accent) }
                    }
                    qr?.let {
                        Box(Modifier.padding(top = 6.dp).background(Color.White, RoundedCornerShape(16.dp)).padding(10.dp)) {
                            Image(
                                bitmap = it.asImageBitmap(),
                                contentDescription = "QR for $id",
                                modifier = Modifier.size(180.dp).testTag("home_picking_bag_qr")
                            )
                        }
                    }
                }
            }
        }
    }
}
