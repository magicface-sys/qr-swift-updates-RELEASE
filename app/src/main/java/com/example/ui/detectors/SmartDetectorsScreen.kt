package com.example.ui.detectors

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import com.example.domain.sku.DetectionFocus
import androidx.compose.material3.RadioButton
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.AssistChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.sku.BinAssignmentEntity
import com.example.data.sku.BinItemKind
import com.example.data.sku.PlatformMarkEntity
import com.example.data.sku.Platforms
import com.example.data.sku.SkuCategory
import com.example.data.sku.SkuItemView
import com.example.data.sku.SkuLookupRepository
import com.example.data.sku.SkuLookupResult
import com.example.domain.sku.BinLocations
import com.example.domain.sku.DetectorTiles
import com.example.ui.components.AndroidIntentHelper
import com.example.ui.components.Premium3DButton
import com.example.ui.components.Premium3DButtonStyle
import com.example.ui.components.Premium3DCard
import com.example.ui.components.atmosphericBackdrop
import com.example.ui.components.swiftTextFieldColors
import com.example.ui.theme.QrSwiftMono
import com.example.ui.theme.QrSwiftTokens
import java.io.File

/** What the hub was opened with from outside (the Android share sheet). */
data class SharedToDetectors(val text: String? = null, val image: Uri? = null, val nonce: Long = System.nanoTime())

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SmartDetectorsScreen(
    viewModel: SmartDetectorsViewModel,
    shared: SharedToDetectors?,
    onSharedHandled: () -> Unit,
    onBack: () -> Unit,
    onCreateQr: (String) -> Unit,
    onOpenContainerGenerator: (List<String>) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = QrSwiftTokens.colors
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()

    BackHandler { onBack() }
    LaunchedEffect(Unit) { viewModel.refreshSignInState() }

    LaunchedEffect(state.message) {
        state.message?.let {
            onShowMessage(it)
            viewModel.consumeMessage()
        }
    }
    LaunchedEffect(shared?.nonce) {
        if (shared != null) {
            shared.image?.let { viewModel.analyzeImage(context, it) }
            shared.text?.let { viewModel.onSharedText(it) }
            onSharedHandled()
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) viewModel.analyzeImage(context, uri)
    }
    var cameraUri by remember { mutableStateOf<Uri?>(null) }
    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val uri = cameraUri
        if (ok && uri != null) viewModel.analyzeImage(context, uri)
    }
    fun launchCamera() {
        val dir = File(context.cacheDir, "container_capture").apply { mkdirs() }
        val file = File.createTempFile("detect_", ".jpg", dir)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        cameraUri = uri
        takePicture.launch(uri)
    }
    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) launchCamera() else onShowMessage("Camera permission is needed to photograph labels.")
    }

    var showFocus by remember { mutableStateOf(false) }
    val edgePx = with(LocalDensity.current) { 48.dp.toPx() }
    val swipePx = with(LocalDensity.current) { 56.dp.toPx() }

    if (showFocus) {
        DetectionFocusSheet(
            current = state.focus,
            onPick = { viewModel.setFocus(it); showFocus = false },
            onDismiss = { showFocus = false }
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize().atmosphericBackdrop(colors).testTag("detectors_screen")
            // Slide in from the left edge to open the accuracy options.
            .pointerInput(Unit) {
                var startX = 0f
                var total = 0f
                detectHorizontalDragGestures(
                    onDragStart = { startX = it.x; total = 0f },
                    onDragEnd = { if (startX < edgePx && total > swipePx) showFocus = true },
                    onDragCancel = { total = 0f }
                ) { _, drag -> total += drag }
            },
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("detectors_back")) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", tint = colors.textPrimary)
                }
                IconButton(onClick = { showFocus = true }, modifier = Modifier.testTag("detectors_focus_menu")) {
                    Icon(Icons.Outlined.MoreVert, contentDescription = "Accuracy options", tint = colors.textPrimary)
                }
                Column(Modifier.weight(1f)) {
                    Text("Smart Detectors", style = MaterialTheme.typography.headlineSmall, color = colors.textPrimary)
                    Text(
                        "One screen for container, bin and SKU. It works out what you gave it.",
                        style = MaterialTheme.typography.bodySmall, color = colors.textSecondary
                    )
                }
            }
        }

        if (state.focus != DetectionFocus.ALL) {
            item {
                Text(
                    "Accuracy: only ${state.focus.label}",
                    style = MaterialTheme.typography.labelLarge, color = colors.accentOnSoft,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(colors.accentSoft)
                        .clickable { showFocus = true }.padding(horizontal = 14.dp, vertical = 6.dp)
                        .testTag("detectors_focus_chip")
                )
            }
        }

        item {
            Premium3DCard(cornerRadius = 20.dp, contentPadding = PaddingValues(16.dp)) {
                Text(AUTO_HINT, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = state.query,
                    onValueChange = viewModel::onQueryChange,
                    label = { Text(AUTO_LABEL) },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = QrSwiftMono),
                    colors = swiftTextFieldColors(),
                    modifier = Modifier.fillMaxWidth().testTag("detector_query")
                )
                Spacer(Modifier.height(10.dp))
                val qrText = DetectorQrContent.build(state.query, state.result)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Premium3DButton(
                        text = "Search", icon = Icons.Outlined.Search, enabled = !state.isBusy && state.query.isNotBlank(),
                        onClick = viewModel::search, modifier = Modifier.weight(1f), testTag = "detector_search"
                    )
                    Premium3DButton(
                        text = "Generate QR", icon = Icons.Outlined.QrCode2, enabled = !state.isBusy && qrText != null,
                        style = Premium3DButtonStyle.SECONDARY,
                        onClick = { qrText?.let(onCreateQr) }, modifier = Modifier.weight(1f), testTag = "detector_generate_qr"
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Premium3DButton(
                        text = "Camera", icon = Icons.Outlined.CameraAlt, enabled = !state.isBusy,
                        style = Premium3DButtonStyle.SECONDARY,
                        onClick = {
                            if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                                PackageManager.PERMISSION_GRANTED
                            ) launchCamera() else cameraPermission.launch(Manifest.permission.CAMERA)
                        },
                        modifier = Modifier.weight(1f), testTag = "detector_camera"
                    )
                    Premium3DButton(
                        text = "Photo / Screenshot", icon = Icons.Outlined.Image, enabled = !state.isBusy,
                        style = Premium3DButtonStyle.SECONDARY,
                        onClick = {
                            galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        modifier = Modifier.weight(1f), testTag = "detector_photo"
                    )
                }
                if (state.isBusy) {
                    Spacer(Modifier.height(10.dp))
                    LinearProgressIndicator(Modifier.fillMaxWidth(), color = colors.accent)
                    Text(state.busyLabel ?: "Working...", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                }
            }
        }

        item {
            val d = state.detected
            DetectorTileRow(
                order = state.tileOrder,
                counts = mapOf(
                    DetectorTiles.CONTAINER to (d?.containerIds?.size ?: 0),
                    DetectorTiles.SKU to ((d?.numericCodes?.size ?: 0) + (d?.nameLines?.size ?: 0)),
                    DetectorTiles.BIN to (d?.binCodes?.size ?: 0)
                ),
                onTap = { tile -> viewModel.onTileTapped(tile)?.let(onCreateQr) },
                onMove = viewModel::moveTile,
                onDragEnd = viewModel::saveTileOrder
            )
        }

        state.activeBin?.let { bin ->
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Working in bin $bin. Found items can be saved here.",
                        style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = viewModel::clearActiveBin) { Text("Done") }
                }
            }
        }

        state.detected?.takeIf { !it.isEmpty }?.let { d ->
            item {
                Premium3DCard(cornerRadius = 20.dp, contentPadding = PaddingValues(16.dp)) {
                    Text("Found in the image", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                    state.routeReason?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                    }
                    Spacer(Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        d.numericCodes.take(8).forEach { c ->
                            AssistChip(
                                onClick = { viewModel.searchFor(c.digits) },
                                label = { Text(if (c.validGtin) "${c.digits} (barcode)" else c.digits, fontFamily = QrSwiftMono) }
                            )
                        }
                        d.binCodes.take(6).forEach { b ->
                            AssistChip(onClick = { viewModel.searchFor(b) }, label = { Text("Bin $b", fontFamily = QrSwiftMono) })
                        }
                        d.nameLines.take(4).forEach { n ->
                            AssistChip(onClick = { viewModel.searchFor(n) }, label = { Text(n, maxLines = 1) })
                        }
                    }
                    if (d.mrp != null || d.batch != null || d.pack.packSize != null) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            listOfNotNull(
                                d.mrp?.let { "MRP $it" }, d.pack.packSize?.let { "Pack $it" }, d.batch?.let { "Batch $it" }
                            ).joinToString("  |  "),
                            style = MaterialTheme.typography.bodySmall, color = colors.textSecondary
                        )
                    }
                    if (d.containerIds.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "${d.containerIds.size} container ID(s) found.",
                            style = MaterialTheme.typography.bodySmall, color = colors.textSecondary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Premium3DButton(
                                text = "Container Generator", icon = Icons.Outlined.QrCode2,
                                style = Premium3DButtonStyle.SECONDARY,
                                onClick = { onOpenContainerGenerator(d.containerIds) },
                                modifier = Modifier.weight(1f), testTag = "detector_to_container"
                            )
                            val bin = state.activeBin ?: d.binCodes.firstOrNull()
                            if (bin != null) {
                                Premium3DButton(
                                    text = "Save to bin $bin",
                                    style = Premium3DButtonStyle.SECONDARY,
                                    onClick = { viewModel.putContainersInBin(bin, d.containerIds) },
                                    modifier = Modifier.weight(1f), testTag = "detector_containers_to_bin"
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            ResultSection(
                result = state.result,
                onOpen = viewModel::selectItem,
                onAdd = { viewModel.openEditor(it) },
                onRemoveFromBin = viewModel::removeFromBin,
                onBrowser = { url ->
                    if (!AndroidIntentHelper.openVerifiedHttpUrl(context, url)) onShowMessage("No browser available.")
                }
            )
        }

        item {
            PrivacyCard(
                insightsOn = state.insightsOn,
                contributeOn = state.contributeOn,
                signedIn = state.signedIn,
                onInsights = viewModel::setInsightsSharing,
                onContribute = viewModel::setContributeLinks
            )
        }

        item {
            val defaultFocus by viewModel.defaultFocus.collectAsStateWithLifecycle(initialValue = DetectionFocus.ALL)
            val savedRules by viewModel.binRulesText.collectAsStateWithLifecycle(initialValue = null)
            DetectorSettingsCard(
                focus = defaultFocus,
                onFocusChanged = viewModel::setDefaultFocus,
                savedBinRules = savedRules,
                onSaveBinRules = viewModel::saveBinRules,
                onResetBinRules = viewModel::resetBinRules
            )
        }

        item {
            TextButton(onClick = { viewModel.openEditor(null) }, modifier = Modifier.testTag("detector_add_item")) {
                Icon(Icons.Outlined.Add, contentDescription = null)
                Spacer(Modifier.padding(horizontal = 4.dp))
                Text("Add an item to the catalogue")
            }
        }
    }

    if (state.askCompany) {
        CompanyDialog(onSubmit = viewModel::submitCompany, onCancel = viewModel::cancelCompany)
    }

    state.selected?.let { item ->
        ItemSheet(
            item = item,
            activeBin = state.activeBin,
            platformMark = state.platformMark,
            onLoadPlatform = viewModel::loadPlatform,
            onChoosePlatform = viewModel::choosePlatform,
            onDismiss = viewModel::dismissSelected,
            onPutInBin = viewModel::putSelectedInBin,
            onEdit = viewModel::editSelected,
            onCreateQr = { onCreateQr(item.key) },
            onCopy = { text ->
                if (AndroidIntentHelper.copyTextToClipboard(context, "Code", text)) onShowMessage("Copied.")
            },
            onBrowser = {
                AndroidIntentHelper.openVerifiedHttpUrl(context, SkuLookupRepository.browserSearchUrl(item.name))
            }
        )
    }

    state.editor?.let { editor ->
        EditorDialog(
            editor = editor,
            onChange = viewModel::updateEditor,
            onSave = viewModel::saveEditor,
            onDismiss = viewModel::dismissEditor
        )
    }
}

@Composable
private fun PrivacyCard(
    insightsOn: Boolean,
    contributeOn: Boolean,
    signedIn: Boolean,
    onInsights: (Boolean) -> Unit,
    onContribute: (Boolean) -> Unit
) {
    val colors = QrSwiftTokens.colors
    Premium3DCard(cornerRadius = 20.dp, contentPadding = PaddingValues(16.dp), testTag = "detector_privacy_card") {
        Text("Learning and privacy", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
        Text(
            "This phone always remembers which product you picked for a photo or text, so the next lookup is faster. " +
                "Photos are read on the phone and never uploaded. Both switches below are off until you turn them on.",
            style = MaterialTheme.typography.bodySmall, color = colors.textSecondary
        )
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Share usage insights with the app admin", style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
                Text(
                    "Sends your Google name and e-mail, your phone's name and model, app version and simple activity logs " +
                        "(what kind of lookup, found or not). Never your photos or what you searched. Turning it off deletes it.",
                    style = MaterialTheme.typography.bodySmall, color = colors.textSecondary
                )
            }
            Switch(checked = insightsOn, onCheckedChange = onInsights, modifier = Modifier.testTag("detector_insights_switch"))
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Help improve results for everyone", style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
                Text(
                    "Offers the text of matches you confirm (for example a product line and the item you chose) to the admin. " +
                        "After approval it speeds up lookups for all users.",
                    style = MaterialTheme.typography.bodySmall, color = colors.textSecondary
                )
            }
            Switch(checked = contributeOn, onCheckedChange = onContribute, modifier = Modifier.testTag("detector_contribute_switch"))
        }
        if (!signedIn) {
            Spacer(Modifier.height(8.dp))
            Text(
                "Sign in with Google (Profile) to use these switches.",
                style = MaterialTheme.typography.bodySmall, color = colors.textMuted
            )
        }
    }
}

private const val AUTO_HINT =
    "Scan, photograph or type anything: a container ID, a bin such as F-01-A-1, a SKU, a barcode or a product name. " +
        "The app detects which one it is."
private const val AUTO_LABEL = "Container, bin, SKU, EAN or name"

@Composable
private fun ResultSection(
    result: SkuLookupResult?,
    onOpen: (SkuItemView) -> Unit,
    onAdd: (String) -> Unit,
    onRemoveFromBin: (String, String, String) -> Unit,
    onBrowser: (String) -> Unit
) {
    val colors = QrSwiftTokens.colors
    when (result) {
        null -> Unit
        is SkuLookupResult.Found -> ItemRow(result.item, onOpen)
        is SkuLookupResult.Candidates -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "${result.matches.size} match(es) for \"${result.query}\"",
                style = MaterialTheme.typography.titleSmall, color = colors.textPrimary
            )
            result.matches.take(40).forEach { ItemRow(it.item, onOpen) }
        }
        is SkuLookupResult.BinContents -> Premium3DCard(cornerRadius = 20.dp, contentPadding = PaddingValues(16.dp)) {
            Text("Bin ${result.binCode}", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
            if (result.items.isEmpty()) {
                Text(
                    "Nothing saved in this bin yet. Look up an item, then save it here.",
                    style = MaterialTheme.typography.bodySmall, color = colors.textSecondary
                )
            }
            result.items.forEach { a -> BinRow(result.binCode, a, onRemoveFromBin) }
        }
        is SkuLookupResult.NotFound -> Premium3DCard(cornerRadius = 20.dp, contentPadding = PaddingValues(16.dp)) {
            Text("Not found", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
            Text(
                result.note ?: "\"${result.query}\" is not in the catalogue and no online record was found.",
                style = MaterialTheme.typography.bodySmall, color = colors.textSecondary
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Premium3DButton(
                    text = "Add it", icon = Icons.Outlined.Add, onClick = { onAdd(result.query) },
                    modifier = Modifier.weight(1f), testTag = "detector_not_found_add"
                )
                Premium3DButton(
                    text = "View in browser", icon = Icons.AutoMirrored.Outlined.OpenInNew,
                    style = Premium3DButtonStyle.SECONDARY, onClick = { onBrowser(result.browserSearchUrl) },
                    modifier = Modifier.weight(1f), testTag = "detector_not_found_browser"
                )
            }
        }
        is SkuLookupResult.Invalid -> Text(result.message, style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
        is SkuLookupResult.Unavailable -> Premium3DCard(cornerRadius = 20.dp, contentPadding = PaddingValues(16.dp)) {
            Text("Could not check online", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
            Text(result.message, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
            Spacer(Modifier.height(10.dp))
            Premium3DButton(
                text = "View in browser", icon = Icons.AutoMirrored.Outlined.OpenInNew,
                style = Premium3DButtonStyle.SECONDARY, onClick = { onBrowser(result.browserSearchUrl) },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun ItemRow(item: SkuItemView, onOpen: (SkuItemView) -> Unit) {
    val colors = QrSwiftTokens.colors
    Premium3DCard(
        cornerRadius = 16.dp, contentPadding = PaddingValues(14.dp), onClick = { onOpen(item) },
        testTag = "detector_result_${item.key}"
    ) {
        Text(item.name, style = MaterialTheme.typography.titleSmall, color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
        Text(
            listOfNotNull(
                "${item.keyKind} ${item.key}", item.packSize, item.stackingGroup, item.brand?.takeIf { it != "fresho!" }
            ).joinToString("  |  "),
            style = MaterialTheme.typography.bodySmall, color = colors.textSecondary
        )
    }
}

@Composable
private fun BinRow(bin: String, a: BinAssignmentEntity, onRemove: (String, String, String) -> Unit) {
    val colors = QrSwiftTokens.colors
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f)) {
            Text(a.label ?: a.itemKey, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
            Text("${a.itemKind} ${a.itemKey}", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
        }
        TextButton(onClick = { onRemove(bin, a.itemKind, a.itemKey) }) { Text("Remove") }
    }
    HorizontalDivider(color = colors.border)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun ItemSheet(
    item: SkuItemView,
    activeBin: String?,
    platformMark: PlatformMarkEntity?,
    onLoadPlatform: (String) -> Unit,
    onChoosePlatform: (String) -> Unit,
    onDismiss: () -> Unit,
    onPutInBin: (String) -> Unit,
    onEdit: () -> Unit,
    onCreateQr: () -> Unit,
    onCopy: (String) -> Unit,
    onBrowser: () -> Unit
) {
    val colors = QrSwiftTokens.colors
    var binText by remember(item.key) { mutableStateOf(activeBin.orEmpty()) }
    LaunchedEffect(item.key) { onLoadPlatform(item.key) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.elevatedSurface
    ) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp).testTag("detector_item_sheet"),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(item.name, style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
            Text("Sold on", style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.testTag("detector_platforms")) {
                Platforms.all.forEach { p ->
                    FilterChip(
                        selected = platformMark?.platform == p,
                        onClick = { onChoosePlatform(p) },
                        label = {
                            Text(
                                if (p == Platforms.OTHER && platformMark?.platform == p && platformMark.company != null)
                                    "Other: ${platformMark.company}" else Platforms.label(p),
                                maxLines = 1
                            )
                        },
                        modifier = Modifier.testTag("detector_platform_${p.lowercase()}")
                    )
                }
            }
            DetailLine("${item.keyKind}", item.key, mono = true)
            DetailLine("Brand", item.brand)
            DetailLine("Company", item.company)
            DetailLine("Warehouse zone", item.zone)
            DetailLine("Pack type", item.packType)
            DetailLine("Weight / pack", item.packSize)
            DetailLine("Stacking group", item.stackingGroup)
            DetailLine("Category", item.category)
            DetailLine("Organic", if (item.organic) "Yes" else null)
            DetailLine("MRP", item.mrp)
            DetailLine("Source", item.origin.label)
            DetailLine("Bins", item.bins.takeIf { it.isNotEmpty() }?.joinToString(", "))
            if (item.relatedEans.isEmpty()) {
                DetailLine("Related EANs", "None linked yet")
            } else {
                Text("Related EANs", style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item.relatedEans.forEach { e ->
                        AssistChip(
                            onClick = { onCopy(e) },
                            label = { Text(e, fontFamily = QrSwiftMono) },
                            trailingIcon = { Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy $e") },
                            border = BorderStroke(1.dp, colors.border)
                        )
                    }
                }
            }
            HorizontalDivider(color = colors.border)
            OutlinedTextField(
                value = binText,
                onValueChange = { binText = it.uppercase().take(16) },
                label = { Text("Bin location (e.g. F-01-A-1)") },
                supportingText = {
                    val ok = BinLocations.normalize(binText)
                    when {
                        binText.isBlank() -> Text("Format: aisle letter, 2-digit aisle, level, position 1-3")
                        ok != null -> Text("Valid bin: $ok")
                        else -> Text("This bin does not exist in the warehouse map")
                    }
                },
                singleLine = true,
                colors = swiftTextFieldColors(),
                modifier = Modifier.fillMaxWidth().testTag("detector_bin_input")
            )
            Premium3DButton(
                text = "Save to bin", onClick = { onPutInBin(binText) }, enabled = binText.isNotBlank(),
                modifier = Modifier.fillMaxWidth(), testTag = "detector_save_bin"
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Premium3DButton(
                    text = "Create QR", icon = Icons.Outlined.QrCode2, style = Premium3DButtonStyle.SECONDARY,
                    onClick = onCreateQr, modifier = Modifier.weight(1f), testTag = "detector_create_qr"
                )
                Premium3DButton(
                    text = "Edit", style = Premium3DButtonStyle.SECONDARY, onClick = onEdit,
                    modifier = Modifier.weight(1f), testTag = "detector_edit"
                )
            }
            Premium3DButton(
                text = "View in browser", icon = Icons.AutoMirrored.Outlined.OpenInNew,
                style = Premium3DButtonStyle.SECONDARY, onClick = onBrowser,
                modifier = Modifier.fillMaxWidth(), testTag = "detector_view_browser"
            )
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun DetailLine(label: String, value: String?, mono: Boolean = false) {
    if (value.isNullOrBlank()) return
    val colors = QrSwiftTokens.colors
    Row(Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary, modifier = Modifier.weight(0.4f))
        Text(
            value, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary,
            fontFamily = if (mono) QrSwiftMono else null, modifier = Modifier.weight(0.6f)
        )
    }
}

@Composable
private fun EditorDialog(
    editor: ItemEditorState,
    onChange: ((ItemEditorState) -> ItemEditorState) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (editor.skuLocked) "Edit item" else "Add item") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = editor.sku, onValueChange = { v -> onChange { it.copy(sku = v.filter { c -> c.isLetterOrDigit() }.take(20)) } },
                    label = { Text("SKU") }, singleLine = true, enabled = !editor.skuLocked,
                    modifier = Modifier.fillMaxWidth().testTag("editor_sku")
                )
                OutlinedTextField(
                    value = editor.name, onValueChange = { v -> onChange { it.copy(name = v.take(120)) } },
                    label = { Text("Product name") }, modifier = Modifier.fillMaxWidth().testTag("editor_name")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = editor.category == SkuCategory.FRUIT_VEG,
                        onClick = { onChange { it.copy(category = SkuCategory.FRUIT_VEG) } },
                        label = { Text("F/V") }
                    )
                    FilterChip(
                        selected = editor.category == SkuCategory.FMCG,
                        onClick = { onChange { it.copy(category = SkuCategory.FMCG) } },
                        label = { Text("FMCG / CF") }
                    )
                }
                OutlinedTextField(
                    value = editor.group, onValueChange = { v -> onChange { it.copy(group = v.take(20)) } },
                    label = { Text("Stacking group (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = editor.brand, onValueChange = { v -> onChange { it.copy(brand = v.take(60)) } },
                    label = { Text("Brand (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = editor.eans, onValueChange = { v -> onChange { it.copy(eans = v.take(200)) } },
                    label = { Text("Related EANs, comma separated") }, modifier = Modifier.fillMaxWidth().testTag("editor_eans")
                )
                OutlinedTextField(
                    value = editor.mrp, onValueChange = { v -> onChange { it.copy(mrp = v.take(12)) } },
                    label = { Text("MRP (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                editor.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = { TextButton(onClick = onSave, modifier = Modifier.testTag("editor_save")) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun CompanyDialog(onSubmit: (String) -> Unit, onCancel: () -> Unit) {
    var text by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("Which company?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Type the company or platform this product is sold on.")
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(Platforms.COMPANY_MAX) },
                    label = { Text("Company name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("detector_company_input")
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSubmit(text) }, enabled = text.trim().length >= Platforms.COMPANY_MIN) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onCancel) { Text("Cancel") } }
    )
}

/** Extra accuracy: choose what the detector looks for. Opened by sliding in from the left edge or the three dots. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DetectionFocusSheet(current: DetectionFocus, onPick: (DetectionFocus) -> Unit, onDismiss: () -> Unit) {
    val colors = QrSwiftTokens.colors
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = colors.primarySurface) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp).testTag("detectors_focus_sheet")) {
            Text("Extra accuracy", style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
            Text(
                "Choose what to look for. A single choice stops other codes on the same label from getting in the way.",
                style = MaterialTheme.typography.bodySmall, color = colors.textSecondary,
                modifier = Modifier.padding(top = 4.dp, bottom = 12.dp)
            )
            DetectionFocus.entries.forEach { f ->
                val on = f == current
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(16.dp))
                        .background(if (on) colors.accentSoft else colors.secondarySurface)
                        .clickable { onPick(f) }.padding(horizontal = 14.dp, vertical = 12.dp)
                        .testTag("detectors_focus_${f.name.lowercase()}"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = on, onClick = { onPick(f) })
                    Column(Modifier.padding(start = 8.dp)) {
                        Text(
                            if (f == DetectionFocus.ALL) "All (container, SKU/EAN, bin)" else f.label,
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.textPrimary
                        )
                        Text(f.detail, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                    }
                }
            }
        }
    }
}
