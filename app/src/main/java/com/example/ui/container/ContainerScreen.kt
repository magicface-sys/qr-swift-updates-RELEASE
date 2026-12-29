package com.example.ui.container

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.container.ContainerIdParser
import com.example.domain.container.ContainerQrStyle
import com.example.domain.container.ModuleShape
import com.example.domain.qr.QrErrorCorrection
import com.example.ui.components.AndroidIntentHelper
import com.example.ui.components.Premium3DButton
import com.example.ui.components.Premium3DButtonStyle
import com.example.ui.components.Premium3DCard
import com.example.ui.components.atmosphericBackdrop
import com.example.ui.components.swiftTextFieldColors
import com.example.ui.theme.QrSwiftMono
import com.example.ui.theme.QrSwiftTokens
import java.io.File

private val ForegroundPalette = listOf(
    0xFF000000, 0xFF0D1B4C, 0xFF3F3FD9, 0xFF0B6B3A, 0xFFB3261E, 0xFFC25400, 0xFF5B2A86, 0xFF444444
).map { it.toInt() }
private val BackgroundPalette = listOf(
    0xFFFFFFFF, 0xFFFFF4C2, 0xFFE6F0FF, 0xFFE8F5E9, 0xFFFDE7E7, 0xFFF2F2F2, 0xFFFFE9D6, 0xFFEDE4F7
).map { it.toInt() }

private fun parseHex(text: String): Int? {
    val h = text.trim().removePrefix("#")
    if (h.length != 6 || h.any { it !in "0123456789abcdefABCDEF" }) return null
    return (0xFF000000 or h.toLong(16)).toInt()
}

/** Generate Container: reads container IDs from text or photos and turns them into styled QR codes (500+ at once). */
@Composable
fun ContainerScreen(
    viewModel: ContainerViewModel,
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit,
    containerPrefixes: List<String> = emptyList(),
    onAddContainerPrefix: (String) -> Unit = {},
    onRemoveContainerPrefix: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = QrSwiftTokens.colors
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val style = state.style

    BackHandler { if (state.showResults) viewModel.closeResults() else onBack() }

    LaunchedEffect(state.message) {
        state.message?.let {
            onShowMessage(it)
            viewModel.consumeMessage()
        }
    }
    LaunchedEffect(state.pendingShare) {
        state.pendingShare?.let {
            AndroidIntentHelper.shareFileUri(context, it, "application/zip", "Share container QR codes")
            viewModel.consumeShare()
        }
    }

    // Live preview of the first container ID in the current style.
    var preview by remember { mutableStateOf<Bitmap?>(null) }
    val firstId = state.ids.firstOrNull() ?: "GP25-GU-BC-E4758"
    LaunchedEffect(firstId, style) { preview = viewModel.renderPreview(firstId, style) }

    // Image pickers
    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(10)
    ) { uris -> viewModel.scanImages(context, uris) }

    var cameraUri by remember { mutableStateOf<Uri?>(null) }
    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val uri = cameraUri
        if (ok && uri != null) viewModel.scanImages(context, listOf(uri))
    }
    fun launchCamera() {
        val dir = File(context.cacheDir, "container_capture").apply { mkdirs() }
        val file = File.createTempFile("capture_", ".jpg", dir)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        cameraUri = uri
        takePicture.launch(uri)
    }
    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) launchCamera() else onShowMessage("Camera permission is needed to photograph containers.")
    }

    // Save destinations
    val zipSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) viewModel.exportZipTo(context, uri)
    }
    val pdfSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if (uri != null) viewModel.exportPdfTo(context, uri)
    }

    var hexForeground by remember(style.foreground) { mutableStateOf("") }
    var hexBackground by remember(style.background) { mutableStateOf("") }
    val ids = state.ids

    if (state.showResults) {
        ContainerResultsList(
            ids = ids,
            style = style,
            render = viewModel::renderPreview,
            onBack = viewModel::closeResults,
            modifier = modifier
        )
        return
    }

    LazyColumn(
        modifier = modifier.fillMaxSize().atmosphericBackdrop(colors).testTag("container_screen"),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("container_back")) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", tint = colors.textPrimary)
                }
                Column(Modifier.weight(1f)) {
                    Text("Generate Container", style = MaterialTheme.typography.headlineSmall, color = colors.textPrimary)
                    Text(
                        "Container IDs from a photo or text, turned into QR codes",
                        style = MaterialTheme.typography.bodySmall, color = colors.textSecondary
                    )
                }
                if (state.rawText.isNotEmpty()) {
                    TextButton(onClick = viewModel::clearAll, modifier = Modifier.testTag("container_clear")) { Text("Clear") }
                }
            }
        }

        // ---- Input ----
        item {
            Premium3DCard(cornerRadius = 20.dp, contentPadding = PaddingValues(16.dp)) {
                Text("1. Add container IDs", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Take or choose photos of container IDs, or paste/type them. IDs split over two lines are joined automatically " +
                        "(e.g. TMP-2185598608-FMCG-A + -093406-13 becomes TMP-2185598608-FMCG-A-093406-13).",
                    style = MaterialTheme.typography.bodySmall, color = colors.textSecondary
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Premium3DButton(
                        text = "Photos", icon = Icons.Outlined.Image, enabled = !state.isScanning,
                        onClick = {
                            galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        modifier = Modifier.weight(1f), testTag = "container_pick_photos"
                    )
                    Premium3DButton(
                        text = "Camera", icon = Icons.Outlined.CameraAlt, enabled = !state.isScanning,
                        style = Premium3DButtonStyle.SECONDARY,
                        onClick = {
                            if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                                PackageManager.PERMISSION_GRANTED
                            ) launchCamera() else cameraPermission.launch(Manifest.permission.CAMERA)
                        },
                        modifier = Modifier.weight(1f), testTag = "container_camera"
                    )
                }
                if (state.isScanning) {
                    Spacer(Modifier.height(10.dp))
                    LinearProgressIndicator(Modifier.fillMaxWidth(), color = colors.accent)
                    Text(state.scanProgress ?: "Reading…", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = state.rawText,
                    onValueChange = viewModel::onTextChanged,
                    label = { Text("Container IDs (one per line)") },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = QrSwiftMono),
                    minLines = 4, maxLines = 10,
                    colors = swiftTextFieldColors(),
                    modifier = Modifier.fillMaxWidth().testTag("container_input")
                )
            }
        }

        // ---- Detected IDs summary ----
        item {
            Premium3DCard(cornerRadius = 20.dp, contentPadding = PaddingValues(16.dp)) {
                Text(
                    "${ids.size} container ID${if (ids.size == 1) "" else "s"} ready",
                    style = MaterialTheme.typography.titleMedium, color = colors.textPrimary,
                    modifier = Modifier.testTag("container_count")
                )
                val notes = buildList {
                    if (state.parsed.duplicateCount > 0) add("${state.parsed.duplicateCount} duplicate(s) ignored")
                    if (state.excluded.isNotEmpty()) add("${state.excluded.size} removed")
                    if (state.parsed.truncated) add("limit of ${ContainerIdParser.MAX_IDS} reached; extra IDs were left out")
                }
                if (notes.isNotEmpty()) {
                    Text(notes.joinToString(" • "), style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                }
                if (state.parsed.rejected.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Not recognised as container IDs (check spelling): " + state.parsed.rejected.take(8).joinToString(", "),
                        style = MaterialTheme.typography.bodySmall, color = colors.destructive
                    )
                }
                if (state.excluded.isNotEmpty()) {
                    TextButton(onClick = viewModel::restoreRemoved) { Text("Restore removed IDs") }
                }
            }
        }

        // ---- Customise ----
        item {
            Premium3DCard(cornerRadius = 20.dp, contentPadding = PaddingValues(16.dp)) {
                Text("2. Customise QR", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                Spacer(Modifier.height(10.dp))
                preview?.let {
                    Image(
                        bitmap = it.asImageBitmap(), contentDescription = "QR preview",
                        modifier = Modifier.size(180.dp).align(Alignment.CenterHorizontally).testTag("container_preview")
                    )
                }
                Spacer(Modifier.height(10.dp))

                SwatchRow("QR colour", ForegroundPalette, style.foreground, hexForeground, { hexForeground = it }) { c ->
                    viewModel.updateStyle { s -> s.copy(foreground = c) }
                }
                Spacer(Modifier.height(8.dp))
                SwatchRow("Background", BackgroundPalette, style.background, hexBackground, { hexBackground = it }) { c ->
                    viewModel.updateStyle { s -> s.copy(background = c) }
                }
                if (!style.isScannable) {
                    Text(
                        "Low contrast: use a dark QR colour on a light background so scanners can read it.",
                        style = MaterialTheme.typography.bodySmall, color = colors.destructive,
                        modifier = Modifier.padding(top = 6.dp).testTag("container_contrast_warning")
                    )
                }

                Spacer(Modifier.height(12.dp))
                Text("Dot style", style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ModuleShape.entries.forEach { shape ->
                        FilterChip(
                            selected = style.shape == shape,
                            onClick = { viewModel.updateStyle { it.copy(shape = shape) } },
                            label = { Text(shape.label) },
                            modifier = Modifier.testTag("container_shape_${shape.name.lowercase()}")
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))
                Text("Error correction", style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    QrErrorCorrection.entries.forEach { ec ->
                        FilterChip(
                            selected = style.errorCorrection == ec,
                            onClick = { viewModel.updateStyle { it.copy(errorCorrection = ec) } },
                            label = { Text("${ec.label} · ${ec.description}") }
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))
                Text("Size: ${style.sizePx} px", style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
                Slider(
                    value = style.sizePx.toFloat(),
                    onValueChange = { v -> viewModel.updateStyle { it.copy(sizePx = (Math.round(v / 128f) * 128)) } },
                    valueRange = ContainerQrStyle.MIN_SIZE.toFloat()..ContainerQrStyle.MAX_SIZE.toFloat(),
                    steps = 5
                )
                Text("Quiet margin: ${style.marginModules} modules", style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
                Slider(
                    value = style.marginModules.toFloat(),
                    onValueChange = { v -> viewModel.updateStyle { it.copy(marginModules = v.toInt()) } },
                    valueRange = 0f..6f, steps = 5
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Print the ID under each QR", style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary,
                        modifier = Modifier.weight(1f))
                    Switch(
                        checked = style.showCaption,
                        onCheckedChange = { c -> viewModel.updateStyle { it.copy(showCaption = c) } },
                        modifier = Modifier.testTag("container_caption_switch")
                    )
                }
            }
        }

        item { ContainerFormatsCard(containerPrefixes, onAddContainerPrefix, onRemoveContainerPrefix) }

        // ---- Export ----
        item {
            Premium3DCard(cornerRadius = 20.dp, contentPadding = PaddingValues(16.dp)) {
                Text("3. Create QR codes", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                Spacer(Modifier.height(8.dp))
                if (state.isExporting) {
                    val p = state.progress
                    LinearProgressIndicator(
                        progress = { if (p != null && p.total > 0) p.completed / p.total.toFloat() else 0f },
                        modifier = Modifier.fillMaxWidth(), color = colors.accent
                    )
                    Text(p?.message ?: "Working…", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                    TextButton(onClick = viewModel::cancel) { Text("Cancel") }
                } else {
                    Premium3DButton(
                        text = "View QR codes here (${ids.size})", enabled = ids.isNotEmpty(),
                        onClick = viewModel::openResults,
                        modifier = Modifier.fillMaxWidth(), testTag = "container_view_results"
                    )
                    Text(
                        "See every QR in a list inside the app. No download needed.",
                        style = MaterialTheme.typography.bodySmall, color = colors.textSecondary,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                    Spacer(Modifier.height(8.dp))
                    Premium3DButton(
                        text = "Save ZIP of PNGs (${ids.size})", enabled = ids.isNotEmpty(),
                        style = Premium3DButtonStyle.SECONDARY,
                        onClick = { zipSaver.launch("Switz_Containers_${ids.size}.zip") },
                        modifier = Modifier.fillMaxWidth(), testTag = "container_save_zip"
                    )
                    Spacer(Modifier.height(8.dp))
                    Premium3DButton(
                        text = "Save printable PDF sheet", enabled = ids.isNotEmpty(),
                        style = Premium3DButtonStyle.SECONDARY,
                        onClick = { pdfSaver.launch("Switz_Containers_${ids.size}.pdf") },
                        modifier = Modifier.fillMaxWidth(), testTag = "container_save_pdf"
                    )
                    Spacer(Modifier.height(8.dp))
                    Premium3DButton(
                        text = "Share ZIP", enabled = ids.isNotEmpty(),
                        style = Premium3DButtonStyle.SECONDARY,
                        onClick = viewModel::shareZip,
                        modifier = Modifier.fillMaxWidth(), testTag = "container_share_zip"
                    )
                }
            }
        }

        // ---- ID list (review & remove) ----
        if (ids.isNotEmpty()) {
            item { Text("Detected IDs", style = MaterialTheme.typography.titleSmall, color = colors.textPrimary) }
            items(ids, key = { it }) { id ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.secondarySurface, RoundedCornerShape(12.dp))
                        .padding(start = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                        Text(id, style = MaterialTheme.typography.bodyMedium.copy(fontFamily = QrSwiftMono, fontWeight = FontWeight.SemiBold),
                            color = colors.textPrimary)
                        if (ContainerIdParser.hasValidIsoCheckDigit(id)) {
                            Text("ISO 6346 check digit OK", style = MaterialTheme.typography.labelSmall, color = colors.success)
                        }
                    }
                    IconButton(onClick = { viewModel.removeId(id) }) {
                        Icon(Icons.Outlined.Close, contentDescription = "Remove $id", tint = colors.textSecondary)
                    }
                }
            }
        }
        item { Spacer(Modifier.height(20.dp)) }
    }
}

/**
 * In-app results: every generated container QR in a scrollable, searchable list.
 * QR bitmaps are rendered only for rows that are on screen, so 500+ IDs stay light on memory.
 */
@Composable
private fun ContainerResultsList(
    ids: List<String>,
    style: ContainerQrStyle,
    render: suspend (String, ContainerQrStyle) -> Bitmap?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = QrSwiftTokens.colors
    var query by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf<String?>(null) }
    val numbers = remember(ids) { ids.withIndex().associate { it.value to it.index + 1 } }
    val visible = remember(ids, query) {
        val q = query.trim()
        if (q.isEmpty()) ids else ids.filter { it.contains(q, ignoreCase = true) }
    }
    val thumbStyle = remember(style) { style.copy(sizePx = 320, showCaption = false) }

    LazyColumn(
        modifier = modifier.fillMaxSize().atmosphericBackdrop(colors).testTag("container_results"),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("container_results_back")) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", tint = colors.textPrimary)
                }
                Column(Modifier.weight(1f)) {
                    Text("QR codes", style = MaterialTheme.typography.headlineSmall, color = colors.textPrimary)
                    Text(
                        if (visible.size == ids.size) "${ids.size} container QR code${if (ids.size == 1) "" else "s"}"
                        else "${visible.size} of ${ids.size} shown",
                        style = MaterialTheme.typography.bodySmall, color = colors.textSecondary,
                        modifier = Modifier.testTag("container_results_count")
                    )
                }
            }
        }
        if (ids.size > 8) {
            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Search container ID") },
                    singleLine = true,
                    colors = swiftTextFieldColors(),
                    modifier = Modifier.fillMaxWidth().testTag("container_results_search")
                )
            }
        }
        if (visible.isEmpty()) {
            item {
                Text("No container ID matches \"${query.trim()}\".", style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
            }
        }
        items(visible, key = { it }) { id ->
            var bitmap by remember(id, thumbStyle) { mutableStateOf<Bitmap?>(null) }
            LaunchedEffect(id, thumbStyle) { bitmap = render(id, thumbStyle) }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.secondarySurface, RoundedCornerShape(14.dp))
                    .clickable { selected = id }
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(Modifier.size(96.dp).background(Color(style.background), RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
                    bitmap?.let {
                        Image(bitmap = it.asImageBitmap(), contentDescription = "QR code for $id", modifier = Modifier.fillMaxSize())
                    }
                }
                Column(Modifier.weight(1f)) {
                    Text("#${numbers[id] ?: 0}", style = MaterialTheme.typography.labelSmall, color = colors.textSecondary)
                    Text(
                        id,
                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = QrSwiftMono, fontWeight = FontWeight.SemiBold),
                        color = colors.textPrimary
                    )
                    Text("Tap to enlarge", style = MaterialTheme.typography.labelSmall, color = colors.textSecondary)
                }
            }
        }
        item { Spacer(Modifier.height(20.dp)) }
    }

    selected?.let { id ->
        Dialog(onDismissRequest = { selected = null }) {
            var big by remember(id, style) { mutableStateOf<Bitmap?>(null) }
            LaunchedEffect(id, style) { big = render(id, style) }
            Column(
                modifier = Modifier
                    .background(colors.secondarySurface, RoundedCornerShape(20.dp))
                    .padding(16.dp)
                    .testTag("container_results_dialog"),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(Modifier.size(280.dp), contentAlignment = Alignment.Center) {
                    big?.let {
                        Image(bitmap = it.asImageBitmap(), contentDescription = "QR code for $id", modifier = Modifier.fillMaxSize())
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    id,
                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = QrSwiftMono, fontWeight = FontWeight.SemiBold),
                    color = colors.textPrimary
                )
                TextButton(onClick = { selected = null }) { Text("Close") }
            }
        }
    }
}

@Composable
private fun SwatchRow(
    label: String,
    palette: List<Int>,
    selected: Int,
    hex: String,
    onHexChange: (String) -> Unit,
    onPick: (Int) -> Unit
) {
    val colors = QrSwiftTokens.colors
    Text(label, style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
    Spacer(Modifier.height(6.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        palette.forEach { argb ->
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .background(Color(argb), CircleShape)
                    .then(
                        if (argb == selected) Modifier.androidxBorder(BorderStroke(3.dp, colors.accent))
                        else Modifier.androidxBorder(BorderStroke(1.dp, colors.border))
                    )
                    .clickable { onPick(argb) }
            )
        }
    }
    OutlinedTextField(
        value = hex,
        onValueChange = {
            onHexChange(it)
            parseHex(it)?.let(onPick)
        },
        label = { Text("Custom hex, e.g. #1A73E8") },
        singleLine = true,
        colors = swiftTextFieldColors(),
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
    )
}

private fun Modifier.androidxBorder(stroke: BorderStroke): Modifier =
    this.then(Modifier.border(stroke, CircleShape))
