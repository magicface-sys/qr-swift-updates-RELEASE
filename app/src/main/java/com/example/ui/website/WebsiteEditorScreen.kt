package com.example.ui.website

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.auth.AuthUser
import com.example.domain.website.FontPairing
import com.example.domain.website.SectionItem
import com.example.domain.website.SectionType
import com.example.domain.website.WebsiteProject
import com.example.domain.website.WebsiteSection
import com.example.ui.components.Premium3DCard
import com.example.ui.components.Premium3DIconButton
import com.example.ui.components.atmosphericBackdrop
import com.example.ui.components.swiftTextFieldColors
import com.example.ui.theme.PureWhite
import com.example.ui.theme.QrSwiftTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val THEME_PALETTES = listOf(
    Triple("Cobalt", "#1D4ED8", "#0EA5E9"),
    Triple("Emerald", "#047857", "#10B981"),
    Triple("Crimson", "#BE123C", "#F97316"),
    Triple("Royal", "#6D28D9", "#EC4899"),
    Triple("Amber", "#B45309", "#F59E0B"),
    Triple("Slate", "#0F172A", "#38BDF8")
)

@Composable
fun WebsiteEditorScreen(
    project: WebsiteProject,
    uiState: WebsiteStudioUiState,
    authUser: AuthUser?,
    viewModel: WebsiteStudioViewModel,
    onBackToStudio: () -> Unit,
    onOpenSignIn: () -> Unit,
    onCreateQrForUrl: (String) -> Unit,
    onCreateBulkQrForUrls: (List<String>) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBackToStudio)

    val colors = QrSwiftTokens.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val signedInUid = authUser?.uid

    var showAddSectionDialog by remember { mutableStateOf(false) }
    var showAddPageDialog by remember { mutableStateOf(false) }
    var newPageTitle by remember { mutableStateOf("") }
    var showVersionHistoryDialog by remember { mutableStateOf(false) }
    var pendingPhotoSectionId by remember { mutableStateOf<String?>(null) }

    // Zero-permission Android Photo Picker (Google Play Policy compliant)
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        val targetSectionId = pendingPhotoSectionId
        pendingPhotoSectionId = null
        if (uri != null && targetSectionId != null) {
            scope.launch {
                val result = compressImageToSafeDataUri(context, uri)
                result.onSuccess { dataUri ->
                    viewModel.attachImageDataUriToSection(targetSectionId, dataUri, "Uploaded Image", signedInUid)
                    onShowMessage("Image optimized and attached to section.")
                }.onFailure { err ->
                    onShowMessage(err.message ?: "Unsupported image file.")
                }
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .atmosphericBackdrop(colors)
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag("website_editor_screen"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 760.dp)
                .fillMaxSize()
        ) {
            // Editor Top Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Premium3DIconButton(
                    icon = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = "Back to Website Studio",
                    onClick = onBackToStudio,
                    containerColor = colors.elevatedSurface,
                    testTag = "website_editor_back"
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = project.name,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${project.category.displayName} • ${project.deploymentStatus.label}",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { viewModel.undo(signedInUid) },
                        enabled = uiState.canUndo,
                        modifier = Modifier.testTag("website_editor_undo")
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.Undo, contentDescription = "Undo")
                    }
                    IconButton(
                        onClick = { viewModel.redo(signedInUid) },
                        enabled = uiState.canRedo,
                        modifier = Modifier.testTag("website_editor_redo")
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.Redo, contentDescription = "Redo")
                    }
                    IconButton(
                        onClick = { showVersionHistoryDialog = true },
                        modifier = Modifier.testTag("website_editor_versions")
                    ) {
                        Icon(Icons.Outlined.History, contentDescription = "Version History")
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // 5 Editor Sub-Tabs
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                EditorSubTab.entries.forEach { tab ->
                    val selected = uiState.activeEditorTab == tab
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) colors.primaryButtonBg else colors.elevatedSurface,
                        border = BorderStroke(1.dp, if (selected) colors.primaryButtonBg else colors.border),
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { viewModel.selectEditorTab(tab) }
                            .testTag("editor_tab_${tab.name.lowercase()}")
                    ) {
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = if (selected) PureWhite else colors.textPrimary,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Sub-Tab Body
            Box(modifier = Modifier.weight(1f)) {
                when (uiState.activeEditorTab) {
                    EditorSubTab.DESIGN -> VisualDesignCanvas(
                        project = project,
                        uiState = uiState,
                        signedInUid = signedInUid,
                        viewModel = viewModel,
                        onOpenAddPage = { showAddPageDialog = true },
                        onOpenAddSection = { showAddSectionDialog = true },
                        onPickPhotoForSection = { sectionId ->
                            pendingPhotoSectionId = sectionId
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                    )
                    EditorSubTab.PREVIEW -> WebsitePreviewPanel(
                        html = uiState.compiledPreviewHtml,
                        deviceMode = uiState.previewDeviceMode,
                        onDeviceModeChange = viewModel::setPreviewDeviceMode
                    )
                    EditorSubTab.AI_CHAT -> WebsiteAiAssistantPanel(
                        uiState = uiState,
                        signedInUid = signedInUid,
                        viewModel = viewModel
                    )
                    EditorSubTab.PUBLISH_QR -> WebsitePublishAndQrPanel(
                        project = project,
                        uiState = uiState,
                        signedInUid = signedInUid,
                        viewModel = viewModel,
                        onCreateQrForUrl = onCreateQrForUrl,
                        onCreateBulkQrForUrls = onCreateBulkQrForUrls,
                        onShowMessage = onShowMessage
                    )
                    EditorSubTab.SEO_STATS -> WebsiteSeoAndAnalyticsPanel(
                        project = project,
                        uiState = uiState,
                        signedInUid = signedInUid,
                        viewModel = viewModel
                    )
                }
            }
        }
    }

    if (showAddSectionDialog) {
        AlertDialog(
            onDismissRequest = { showAddSectionDialog = false },
            title = { Text("Add Website Section") },
            text = {
                LazyColumn(
                    modifier = Modifier.height(340.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    itemsIndexed(SectionType.entries) { _, type ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = colors.elevatedSurface,
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    viewModel.addSection(type, signedInUid)
                                    showAddSectionDialog = false
                                }
                        ) {
                            Text(
                                text = type.displayName,
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textPrimary,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAddSectionDialog = false }) { Text("Close") }
            }
        )
    }

    if (showAddPageDialog) {
        AlertDialog(
            onDismissRequest = { showAddPageDialog = false },
            title = { Text("Add New Page") },
            text = {
                OutlinedTextField(
                    value = newPageTitle,
                    onValueChange = { newPageTitle = it },
                    label = { Text("Page Name (e.g. Services, About, Pricing)") },
                    singleLine = true,
                    colors = swiftTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.addPage(newPageTitle, signedInUid)
                    newPageTitle = ""
                    showAddPageDialog = false
                }) { Text("Add Page") }
            },
            dismissButton = {
                TextButton(onClick = { showAddPageDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showVersionHistoryDialog) {
        AlertDialog(
            onDismissRequest = { showVersionHistoryDialog = false },
            title = { Text("Version History & Checkpoints") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { viewModel.saveVersionSnapshot("Manual Save", signedInUid) }) {
                        Text("+ Save Checkpoint Now")
                    }
                    if (project.versionHistory.isEmpty()) {
                        Text("No checkpoints saved yet.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        val fmt = remember { SimpleDateFormat("MMM d • h:mm a", Locale.getDefault()) }
                        project.versionHistory.take(6).forEach { snap ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(snap.label, style = MaterialTheme.typography.labelLarge)
                                    Text(fmt.format(Date(snap.savedAtMs)), style = MaterialTheme.typography.labelSmall)
                                }
                                TextButton(onClick = {
                                    viewModel.restoreVersionSnapshot(snap.versionId, signedInUid)
                                    showVersionHistoryDialog = false
                                }) { Text("Restore") }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showVersionHistoryDialog = false }) { Text("Done") }
            }
        )
    }
}

@Composable
private fun VisualDesignCanvas(
    project: WebsiteProject,
    uiState: WebsiteStudioUiState,
    signedInUid: String?,
    viewModel: WebsiteStudioViewModel,
    onOpenAddPage: () -> Unit,
    onOpenAddSection: () -> Unit,
    onPickPhotoForSection: (String) -> Unit
) {
    val colors = QrSwiftTokens.colors
    val activePage = project.pages.getOrNull(uiState.activePageIndex)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("website_design_canvas"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 28.dp)
    ) {
        // Page Switcher & Add Page
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                project.pages.forEachIndexed { idx, page ->
                    FilterChip(
                        selected = idx == uiState.activePageIndex,
                        onClick = { viewModel.selectPage(idx) },
                        label = { Text(page.title) }
                    )
                }
                FilterChip(
                    selected = false,
                    onClick = onOpenAddPage,
                    label = { Text("+ Page") }
                )
            }
        }

        // Theme Palette & Font Pairing Card
        item {
            Premium3DCard(cornerRadius = 18.dp, elevation = 4.dp, contentPadding = PaddingValues(14.dp)) {
                Text("Brand Colors & Typography", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = colors.textPrimary)
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    THEME_PALETTES.forEach { (label, primaryHex, accentHex) ->
                        val selected = project.theme.primaryHex.equals(primaryHex, ignoreCase = true)
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = colors.elevatedSurface,
                            border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) colors.accent else colors.border),
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    viewModel.updateTheme(
                                        project.theme.copy(primaryHex = primaryHex, accentHex = accentHex),
                                        signedInUid
                                    )
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .background(Color(android.graphics.Color.parseColor(primaryHex)))
                                )
                                Text(label, style = MaterialTheme.typography.labelSmall, color = colors.textPrimary)
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FontPairing.entries.forEach { pairing ->
                        FilterChip(
                            selected = project.theme.fontPairing == pairing,
                            onClick = { viewModel.updateTheme(project.theme.copy(fontPairing = pairing), signedInUid) },
                            label = { Text(pairing.displayName) }
                        )
                    }
                }
            }
        }

        // Section Toolbar (Add / Paste)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Page Sections (${activePage?.sections?.size ?: 0})",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = colors.textPrimary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (uiState.hasClipboardSection) {
                        TextButton(onClick = { viewModel.pasteSection(signedInUid) }) {
                            Icon(Icons.Outlined.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Paste")
                        }
                    }
                    TextButton(
                        onClick = onOpenAddSection,
                        modifier = Modifier.testTag("website_add_section_button")
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Add Section")
                    }
                }
            }
        }

        val sections = activePage?.sections.orEmpty()
        itemsIndexed(sections, key = { _, sec -> sec.id }) { idx, section ->
            SectionEditorCard(
                section = section,
                canMoveUp = idx > 0,
                canMoveDown = idx < sections.lastIndex,
                onMoveUp = { viewModel.moveSection(section.id, -1, signedInUid) },
                onMoveDown = { viewModel.moveSection(section.id, 1, signedInUid) },
                onDuplicate = { viewModel.duplicateSection(section.id, signedInUid) },
                onCopy = { viewModel.copySection(section.id) },
                onDelete = { viewModel.removeSection(section.id, signedInUid) },
                onPickPhoto = { onPickPhotoForSection(section.id) },
                onUpdate = { updated -> viewModel.updateSection(updated, signedInUid) }
            )
        }
    }
}

@Composable
private fun SectionEditorCard(
    section: WebsiteSection,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDuplicate: () -> Unit,
    onCopy: () -> Unit,
    onDelete: () -> Unit,
    onPickPhoto: () -> Unit,
    onUpdate: (WebsiteSection) -> Unit
) {
    val colors = QrSwiftTokens.colors
    var expanded by remember(section.id) { mutableStateOf(section.type == SectionType.HERO) }

    Premium3DCard(
        cornerRadius = 18.dp,
        elevation = 4.dp,
        contentPadding = PaddingValues(14.dp),
        testTag = "section_card_${section.id}"
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = section.type.displayName,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = colors.accent
                )
                Text(
                    text = section.heading.ifBlank { "(Tap to edit section)" },
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row {
                IconButton(onClick = onMoveUp, enabled = canMoveUp) {
                    Icon(Icons.Outlined.ArrowUpward, contentDescription = "Move Up", modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onMoveDown, enabled = canMoveDown) {
                    Icon(Icons.Outlined.ArrowDownward, contentDescription = "Move Down", modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onCopy) {
                    Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy Section", modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete Section", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                }
            }
        }

        if (expanded) {
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = section.heading,
                onValueChange = { onUpdate(section.copy(heading = it)) },
                label = { Text("Heading") },
                singleLine = true,
                colors = swiftTextFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedTextField(
                value = section.subheading,
                onValueChange = { onUpdate(section.copy(subheading = it)) },
                label = { Text("Subheading") },
                minLines = 2,
                colors = swiftTextFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )
            if (section.type == SectionType.WHATSAPP_CTA) {
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = section.whatsappNumber,
                    onValueChange = { onUpdate(section.copy(whatsappNumber = it)) },
                    label = { Text("WhatsApp Phone (with country code)") },
                    singleLine = true,
                    colors = swiftTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (section.type == SectionType.CUSTOM_HTML) {
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = section.customCodeSnippet,
                    onValueChange = { onUpdate(section.copy(customCodeSnippet = it)) },
                    label = { Text("Sandboxed HTML / CSS / JS Snippet") },
                    minLines = 3,
                    colors = swiftTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = section.ctaLabel,
                    onValueChange = { onUpdate(section.copy(ctaLabel = it)) },
                    label = { Text("Button Label") },
                    singleLine = true,
                    colors = swiftTextFieldColors(),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = section.ctaUrl,
                    onValueChange = { onUpdate(section.copy(ctaUrl = it)) },
                    label = { Text("Button Link") },
                    singleLine = true,
                    colors = swiftTextFieldColors(),
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = onPickPhoto) {
                    Icon(Icons.Outlined.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add Photo")
                }
                Row {
                    if (section.type in setOf(SectionType.FEATURES, SectionType.PRODUCTS, SectionType.FAQ, SectionType.PRICING, SectionType.TESTIMONIALS, SectionType.BLOG_POSTS)) {
                        TextButton(onClick = {
                            val newItem = SectionItem(title = "New Item", subtitle = "Tap to customize details.", priceOrMeta = "")
                            onUpdate(section.copy(items = section.items + newItem))
                        }) { Text("+ Item") }
                    }
                    TextButton(onClick = onDuplicate) { Text("Duplicate") }
                }
            }
        }
    }
}

private suspend fun compressImageToSafeDataUri(context: Context, uri: Uri): Result<String> = withContext(Dispatchers.IO) {
    runCatching {
        val mime = context.contentResolver.getType(uri).orEmpty().lowercase()
        require(mime.startsWith("image/jpeg") || mime.startsWith("image/png") || mime.startsWith("image/webp")) {
            "Only JPG, PNG, and WebP images are supported."
        }
        val bitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream)
        } ?: error("Could not read selected image.")
        val maxSide = 720
        val scale = minOf(1f, maxSide.toFloat() / maxOf(bitmap.width, bitmap.height).coerceAtLeast(1))
        val scaled = if (scale < 1f) {
            Bitmap.createScaledBitmap(bitmap, (bitmap.width * scale).toInt().coerceAtLeast(1), (bitmap.height * scale).toInt().coerceAtLeast(1), true)
        } else bitmap
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 78, out)
        val bytes = out.toByteArray()
        require(bytes.size <= 140_000) { "Image is too large even after optimization. Pick a smaller image." }
        "data:image/jpeg;base64,${Base64.encodeToString(bytes, Base64.NO_WRAP)}"
    }
}
