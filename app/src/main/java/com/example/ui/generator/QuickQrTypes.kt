package com.example.ui.generator

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Sms
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import com.example.domain.qr.PayloadResult
import com.example.domain.qr.PickingBag
import com.example.domain.qr.PickingBags
import com.example.domain.qr.QrPayloads
import com.example.ui.components.Premium3DCard
import com.example.ui.theme.QrSwiftTokens

private enum class QuickType(val label: String, val icon: ImageVector) {
    WIFI("Wi-Fi", Icons.Outlined.Wifi),
    UPI("UPI Pay", Icons.Outlined.Payments),
    CONTACT("Contact", Icons.Outlined.Person),
    SMS("SMS", Icons.Outlined.Sms),
    LOCATION("Location", Icons.Outlined.LocationOn),
    EMAIL("Email", Icons.Outlined.Email),
    BAGS("Picking Acc.", Icons.Outlined.ShoppingBag)
}

/** Six ready-made QR types in a 3 x 2 grid. Picking one asks for its fields and puts the finished text in the generator. */
@Composable
fun QuickQrTypes(onUse: (String) -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf<QuickType?>(null) }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        QuickType.entries.filter { it != QuickType.BAGS }.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                row.forEach { type ->
                    Premium3DCard(
                        modifier = Modifier.weight(1f),
                        cornerRadius = 18.dp,
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 10.dp, horizontal = 6.dp),
                        onClick = { open = type },
                        testTag = "quick_type_${type.name.lowercase()}"
                    ) {
                        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(type.icon, null, tint = QrSwiftTokens.colors.accent, modifier = Modifier.size(24.dp))
                            Text(type.label, style = MaterialTheme.typography.labelLarge, color = QrSwiftTokens.colors.textPrimary, maxLines = 1)
                        }
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
    open?.let { type ->
        if (type == QuickType.BAGS) {
            PickingBagsDialog(onDismiss = { open = null }, onUse = { id -> open = null; onUse(id) })
            return@let
        }
        QuickTypeDialog(type, onDismiss = { open = null }, onDone = { text -> open = null; onUse(text) })
    }
}

@Composable
private fun QuickTypeDialog(type: QuickType, onDismiss: () -> Unit, onDone: (String) -> Unit) {
    var a by remember(type) { mutableStateOf("") }
    var b by remember(type) { mutableStateOf("") }
    var c by remember(type) { mutableStateOf("") }
    var d by remember(type) { mutableStateOf("") }
    var security by remember(type) { mutableStateOf("WPA") }
    var hidden by remember(type) { mutableStateOf(false) }
    var error by remember(type) { mutableStateOf<String?>(null) }

    val labels: List<Pair<String, KeyboardType>> = when (type) {
        QuickType.WIFI -> listOf("Network name" to KeyboardType.Text, "Password" to KeyboardType.Password)
        QuickType.UPI -> listOf("UPI ID (name@bank)" to KeyboardType.Email, "Payee name" to KeyboardType.Text,
            "Amount (optional)" to KeyboardType.Decimal, "Note (optional)" to KeyboardType.Text)
        QuickType.CONTACT -> listOf("Name" to KeyboardType.Text, "Phone" to KeyboardType.Phone,
            "Email (optional)" to KeyboardType.Email, "Company (optional)" to KeyboardType.Text)
        QuickType.SMS -> listOf("Phone number" to KeyboardType.Phone, "Message (optional)" to KeyboardType.Text)
        QuickType.LOCATION -> listOf("Latitude" to KeyboardType.Decimal, "Longitude" to KeyboardType.Decimal)
        QuickType.EMAIL -> listOf("To" to KeyboardType.Email, "Subject (optional)" to KeyboardType.Text, "Message (optional)" to KeyboardType.Text)
        QuickType.BAGS -> emptyList() // handled by PickingBagsDialog
    }
    val values = listOf(a, b, c, d)
    val setters = listOf<(String) -> Unit>({ a = it }, { b = it }, { c = it }, { d = it })

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(type.label) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                labels.forEachIndexed { i, (label, kb) ->
                    OutlinedTextField(
                        value = values[i], onValueChange = { setters[i](it); error = null },
                        label = { Text(label) }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = kb),
                        modifier = Modifier.fillMaxWidth().testTag("quick_field_$i")
                    )
                }
                if (type == QuickType.WIFI) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("WPA", "WEP", "NONE").forEach { s ->
                            FilterChip(selected = security == s, onClick = { security = s },
                                label = { Text(if (s == "NONE") "No password" else s) })
                        }
                    }
                    FilterChip(selected = hidden, onClick = { hidden = !hidden }, label = { Text("Hidden network") })
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 2.dp)) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val r = when (type) {
                    QuickType.WIFI -> QrPayloads.wifi(a, b, security, hidden)
                    QuickType.UPI -> QrPayloads.upi(a, b, c, d)
                    QuickType.CONTACT -> QrPayloads.contact(a, b, c, d)
                    QuickType.SMS -> QrPayloads.sms(a, b)
                    QuickType.LOCATION -> QrPayloads.location(a, b)
                    QuickType.EMAIL -> QrPayloads.email(a, b, c)
                    QuickType.BAGS -> PayloadResult.Error("Use the picking bags dialog.")
                }
                when (r) {
                    is PayloadResult.Ok -> onDone(r.text)
                    is PayloadResult.Error -> error = r.message
                }
            }) { Text("Make QR") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

/** The three picking bags with their IDs. Refresh gives a new nine-digit number; the letters never change. */
@Composable
private fun PickingBagsDialog(onDismiss: () -> Unit, onUse: (String) -> Unit) {
    var ids by remember {
        mutableStateOf(PickingBag.entries.map { it.sampleId })
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Picking Acc.") },
        text = {
            val engine = remember { com.example.domain.qr.QrCodeEngine() }
            Column(
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState())
            ) {
                PickingBag.entries.forEachIndexed { i, bag ->
                    val qr = remember(ids[i]) { engine.generateQrBitmap(ids[i], sizePx = 480).getOrNull() }
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("Picking bags - ${bag.label}", style = MaterialTheme.typography.labelMedium)
                                Text(ids[i], style = MaterialTheme.typography.titleMedium, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                    modifier = Modifier.testTag("picking_bag_id_${bag.name.lowercase()}"))
                            }
                            androidx.compose.material3.IconButton(
                                onClick = { ids = ids.toMutableList().also { it[i] = PickingBags.refresh(bag, it[i]) } },
                                modifier = Modifier.testTag("picking_bag_refresh_${bag.name.lowercase()}")
                            ) { Icon(Icons.Outlined.Refresh, contentDescription = "Refresh ${bag.label} bag ID") }
                        }
                        // The bag's QR, right under its ID, so the picker can scan it straight away.
                        qr?.let {
                            androidx.compose.foundation.Image(
                                bitmap = it.asImageBitmap(),
                                contentDescription = "QR for ${ids[i]}",
                                modifier = Modifier.size(170.dp).testTag("picking_bag_qr_${bag.name.lowercase()}")
                            )
                        }
                        TextButton(onClick = { onUse(ids[i]) }) { Text("Open full size") }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { ids = PickingBag.entries.mapIndexed { i, b -> PickingBags.refresh(b, ids[i]) } },
                modifier = Modifier.testTag("picking_bag_refresh_all")
            ) { Text("Refresh all") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}
