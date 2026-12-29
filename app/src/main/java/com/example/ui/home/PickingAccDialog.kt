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
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import kotlinx.coroutines.launch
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.foundation.layout.width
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
import com.example.domain.qr.BagType
import com.example.domain.qr.PickingConfig
import com.example.domain.qr.PickingGen
import com.example.domain.qr.PickingGroup
import com.example.domain.qr.QrCodeEngine
import com.example.ui.theme.QrSwiftTokens

private val NAVY = Color(0xFF071A3B)

/**
 * Picking Acc. as saved on this phone: opens the person's own bag sizes and lists. The gear button opens the editor.
 */
@Composable
fun PickingAccDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember(context) {
        (context.applicationContext as? com.example.QrSwiftApplication)?.container?.userPreferencesRepository
    }
    val scope = rememberCoroutineScope()
    var fallback by remember { mutableStateOf(PickingConfig.DEFAULT) }
    val saved = prefs?.pickingConfig?.collectAsState(initial = PickingConfig.DEFAULT)?.value ?: fallback
    PickingAccContent(
        config = saved,
        onDismiss = onDismiss,
        onSave = { c -> if (prefs != null) scope.launch { prefs.setPickingConfig(c) } else fallback = c },
        onReset = { if (prefs != null) scope.launch { prefs.resetPickingConfig() } else fallback = PickingConfig.DEFAULT }
    )
}

@Composable
fun PickingAccContent(
    config: PickingConfig,
    onDismiss: () -> Unit,
    onSave: (PickingConfig) -> Unit,
    onReset: () -> Unit
) {
    val colors = QrSwiftTokens.colors
    var section by remember { mutableStateOf(-1) } // -1 = bag sizes
    var editing by remember { mutableStateOf(false) }
    val tabs = listOf(config.bagsLabel) + config.groups.map { it.label }
    if (section >= config.groups.size) section = -1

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
                        Text(if (editing) "Change types, ID formats and your own lists" else "Scan-ready QR codes for picking", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                    }
                    IconButton(onClick = { editing = !editing }, modifier = Modifier.testTag("picking_acc_edit")) {
                        Icon(if (editing) Icons.Filled.Check else Icons.Outlined.Settings, contentDescription = if (editing) "Done editing" else "Edit Picking Acc.", tint = colors.textPrimary)
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.testTag("picking_acc_close")) {
                        Icon(Icons.Outlined.Close, contentDescription = "Close", tint = colors.textPrimary)
                    }
                }
                if (editing) {
                    PickingEditor(config, onSave, onReset)
                } else {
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
                    if (section < 0) BbSlotPanel(config) else AccessoryQrPanel(config.groups[section])
                }
            }
        }
    }
}

@Composable
private fun BbSlotPanel(config: PickingConfig) {
    val colors = QrSwiftTokens.colors
    val engine = remember { QrCodeEngine() }
    var selectedIdx by remember { mutableStateOf(0) }
    var ids by remember(config.bags) { mutableStateOf(config.bags.associateWith { PickingGen.bagSample(it) }) }
    if (config.bags.isEmpty()) {
        Text("No bag sizes yet. Tap the gear to add one.", color = colors.textSecondary)
        return
    }
    val bag = config.bags[selectedIdx.coerceIn(0, config.bags.lastIndex)]
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            config.bags.forEachIndexed { i, b ->
                val on = b == bag
                val shape = RoundedCornerShape(18.dp)
                Box(
                    Modifier.width(104.dp).height(76.dp)
                        .background(if (on) Color.White.copy(alpha = 0.92f) else colors.primarySurface.copy(alpha = 0.4f), shape)
                        .border(BorderStroke(1.dp, if (on) Color.Transparent else colors.border), shape)
                        .clickable { selectedIdx = i }
                        .testTag("picking_bag_${b.label.lowercase().filter { it.isLetterOrDigit() }}"),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(Icons.Outlined.ShoppingBag, null, tint = if (on) NAVY else colors.textSecondary)
                        Text(b.label, maxLines = 1, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold), color = if (on) NAVY else colors.textSecondary)
                    }
                    if (on) {
                        Box(Modifier.align(Alignment.TopEnd).padding(6.dp).size(18.dp).background(Color(0xFF10B981), CircleShape), contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.Check, null, tint = Color.White, modifier = Modifier.size(12.dp))
                        }
                    }
                }
            }
        }
        val id = ids[bag] ?: PickingGen.bagSample(bag)
        val qr = remember(id) { engine.generateQrBitmap(id, sizePx = 520).getOrNull() }
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("${config.bagsLabel} - ${bag.label}", style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
                    Text(id, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), fontFamily = FontFamily.Monospace, color = colors.textPrimary, modifier = Modifier.testTag("picking_acc_bag_id"))
                }
                IconButton(onClick = { ids = ids + (bag to PickingGen.bagRefresh(bag, id)) }, modifier = Modifier.testTag("picking_acc_bag_refresh")) {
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

@Composable
private fun AccessoryQrPanel(group: PickingGroup) {
    val colors = QrSwiftTokens.colors
    val engine = remember { QrCodeEngine() }
    val own = group.catalogue.isNotEmpty()
    var batch by remember(group) { mutableStateOf(PickingGen.batch(group)) }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (own) {
            Text("Showing your own list (${group.catalogue.size}). Change it with the gear.", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
        } else {
            Surface(
                onClick = { batch = PickingGen.batch(group) },
                shape = RoundedCornerShape(50),
                color = NAVY,
                shadowElevation = 6.dp,
                modifier = Modifier.fillMaxWidth().testTag("picking_acc_refresh")
            ) {
                Row(Modifier.padding(vertical = 12.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Refresh, null, tint = Color.White)
                    Text("  Refresh ${group.label} QR codes", color = Color.White, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
        batch.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { id ->
                    val qr = remember(id) { engine.generateQrBitmap(id, sizePx = 420).getOrNull() }
                    Box(Modifier.weight(1f).background(Color.White, RoundedCornerShape(16.dp)).padding(10.dp), contentAlignment = Alignment.Center) {
                        qr?.let { Image(it.asImageBitmap(), contentDescription = "${group.label} QR", modifier = Modifier.fillMaxWidth().testTag("picking_acc_qr")) }
                    }
                }
                if (row.size == 1) Box(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun PickingEditor(config: PickingConfig, onSave: (PickingConfig) -> Unit, onReset: () -> Unit) {
    val colors = QrSwiftTokens.colors
    // Editing happens on text; "Save" cleans it and stores it on this phone.
    var bagsLabel by remember(config) { mutableStateOf(config.bagsLabel) }
    val bags = remember(config) { mutableStateListOf<BagType>().apply { addAll(config.bags) } }
    val groups = remember(config) { mutableStateListOf<PickingGroup>().apply { addAll(config.groups) } }
    var note by remember { mutableStateOf<String?>(null) }
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).clickable(
            interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null, onClick = {}
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        EditorCard {
            Text("Bag sizes", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
            OutlinedTextField(bagsLabel, { bagsLabel = it }, label = { Text("Section name") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("picking_edit_bags_label"))
            bags.forEachIndexed { i, b ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(b.label, { bags[i] = b.copy(label = it) }, label = { Text("Name") }, singleLine = true, modifier = Modifier.weight(1.2f))
                    OutlinedTextField(b.prefix, { bags[i] = b.copy(prefix = it.uppercase()) }, label = { Text("ID start") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(b.digits.toString(), { v -> bags[i] = b.copy(digits = v.filter(Char::isDigit).take(2).toIntOrNull() ?: 0) }, label = { Text("Digits") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(0.7f))
                    IconButton(onClick = { bags.removeAt(i) }) { Icon(Icons.Outlined.Delete, "Remove ${b.label}", tint = colors.textSecondary) }
                }
            }
            if (bags.size < PickingConfig.MAX_BAGS) TextButton(onClick = { bags.add(BagType("New", "NEW", 9)) }, modifier = Modifier.testTag("picking_edit_add_bag")) { Icon(Icons.Outlined.Add, null); Text(" Add bag size") }
        }
        groups.forEachIndexed { i, g ->
            EditorCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(g.label, { groups[i] = g.copy(label = it) }, label = { Text("Name") }, singleLine = true, modifier = Modifier.weight(1f))
                    IconButton(onClick = { groups.removeAt(i) }) { Icon(Icons.Outlined.Delete, "Remove ${g.label}", tint = colors.textSecondary) }
                }
                OutlinedTextField(g.prefix, { groups[i] = g.copy(prefix = it.uppercase()) }, label = { Text("ID start, e.g. BKT-") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val num = KeyboardOptions(keyboardType = KeyboardType.Number)
                    OutlinedTextField(g.digits.toString(), { v -> groups[i] = g.copy(digits = v.filter(Char::isDigit).take(2).toIntOrNull() ?: 0) }, label = { Text("Digits") }, singleLine = true, keyboardOptions = num, modifier = Modifier.weight(0.8f))
                    OutlinedTextField(g.from.toString(), { v -> groups[i] = g.copy(from = v.filter(Char::isDigit).take(12).toLongOrNull() ?: 0L) }, label = { Text("From") }, singleLine = true, keyboardOptions = num, modifier = Modifier.weight(1f))
                    OutlinedTextField(g.to.toString(), { v -> groups[i] = g.copy(to = v.filter(Char::isDigit).take(12).toLongOrNull() ?: 0L) }, label = { Text("To") }, singleLine = true, keyboardOptions = num, modifier = Modifier.weight(1f))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.Switch(g.consecutive, { groups[i] = g.copy(consecutive = it) })
                    Text("  IDs in a row (1, 2, 3...)", color = colors.textPrimary, style = MaterialTheme.typography.bodyMedium)
                }
                OutlinedTextField(
                    g.catalogue.joinToString("\n"),
                    { t -> groups[i] = g.copy(catalogue = t.split('\n')) },
                    label = { Text("Your own list, one ID per line") },
                    supportingText = { Text("When filled, only these QR codes are shown.") },
                    minLines = 3, maxLines = 8, modifier = Modifier.fillMaxWidth()
                )
            }
        }
        if (groups.size < PickingConfig.MAX_GROUPS) TextButton(onClick = { groups.add(PickingGroup("", "New list", "ID-", 4, 1, 9999)) }, modifier = Modifier.testTag("picking_edit_add_group")) { Icon(Icons.Outlined.Add, null); Text(" Add list") }
        note?.let { Text(it, color = colors.textSecondary, style = MaterialTheme.typography.bodySmall) }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            Surface(
                onClick = {
                    val cleanBags = bags.mapNotNull { PickingConfig.cleanBag(it) }
                    val cleanGroups = groups.mapNotNull { PickingConfig.cleanGroup(it) }
                    val dropped = (bags.size - cleanBags.size) + (groups.size - cleanGroups.size)
                    onSave(PickingConfig(PickingConfig.cleanLabel(bagsLabel) ?: "BB NOW/Slot", cleanBags, cleanGroups))
                    note = if (dropped > 0) "Saved. $dropped item(s) with a missing name or ID start were left out." else "Saved on this phone."
                },
                shape = RoundedCornerShape(50), color = NAVY, shadowElevation = 6.dp,
                modifier = Modifier.weight(1f).testTag("picking_edit_save")
            ) { Text("Save", color = Color.White, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(vertical = 12.dp).fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
            Surface(
                onClick = { onReset(); note = "Back to the app's own set." },
                shape = RoundedCornerShape(50), color = colors.primarySurface.copy(alpha = 0.6f),
                modifier = Modifier.weight(1f).testTag("picking_edit_reset")
            ) { Text("Reset to default", color = colors.textPrimary, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(vertical = 12.dp).fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
        }
    }
}

@Composable
private fun EditorCard(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    val colors = QrSwiftTokens.colors
    Column(
        Modifier.fillMaxWidth().background(colors.primarySurface.copy(alpha = 0.85f), RoundedCornerShape(18.dp)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp), content = content
    )
}
