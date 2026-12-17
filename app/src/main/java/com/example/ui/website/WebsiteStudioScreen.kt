package com.example.ui.website

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.auth.AuthUser
import com.example.data.website.WebsiteZipExporter
import com.example.domain.website.DeploymentStatus
import com.example.domain.website.WebsiteCategory
import com.example.domain.website.WebsiteProject
import com.example.ui.components.Premium3DButton
import com.example.ui.components.Premium3DButtonStyle
import com.example.ui.components.Premium3DCard
import com.example.ui.components.Premium3DIconButton
import com.example.ui.components.StatusPillBadge
import com.example.ui.components.atmosphericBackdrop
import com.example.ui.components.swiftTextFieldColors
import com.example.ui.theme.FeatureSkyStart
import com.example.ui.theme.FeatureVioletEnd
import com.example.ui.theme.PureWhite
import com.example.ui.theme.QrSwiftTokens

private val PROMPT_EXAMPLES = listOf(
    "Create a premium business website for my clothing brand with product categories, WhatsApp integration, and contact form.",
    "Build a restaurant & cafe website with menu highlights, table reservation enquiry, and WhatsApp ordering.",
    "Design a modern freelancer portfolio website with case studies, skills, client testimonials, and hire CTA.",
    "Apne coaching institute ke liye Hinglish website banao with courses, batch timings, FAQ aur WhatsApp enquiry."
)

@Composable
fun WebsiteStudioScreen(
    viewModel: WebsiteStudioViewModel,
    authUser: AuthUser?,
    onBack: () -> Unit,
    onOpenSignIn: () -> Unit,
    onCreateQrForUrl: (String) -> Unit,
    onCreateBulkQrForUrls: (List<String>) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = QrSwiftTokens.colors
    val context = LocalContext.current
    val signedInUid = authUser?.uid

    LaunchedEffect(signedInUid) {
        viewModel.onAuthStateChanged(signedInUid)
    }

    LaunchedEffect(uiState.bannerMessage, uiState.errorMessage) {
        uiState.bannerMessage?.let {
            onShowMessage(it)
            viewModel.clearMessages()
        }
        uiState.errorMessage?.let {
            onShowMessage(it)
            viewModel.clearMessages()
        }
    }

    val activeProject = uiState.activeProject
    if (activeProject != null) {
        WebsiteEditorScreen(
            project = activeProject,
            uiState = uiState,
            authUser = authUser,
            viewModel = viewModel,
            onBackToStudio = { viewModel.closeEditor() },
            onOpenSignIn = onOpenSignIn,
            onCreateQrForUrl = onCreateQrForUrl,
            onCreateBulkQrForUrls = onCreateBulkQrForUrls,
            onShowMessage = onShowMessage,
            modifier = modifier
        )
        return
    }

    BackHandler(onBack = onBack)

    var renameTarget by remember { mutableStateOf<WebsiteProject?>(null) }
    var renameInput by remember { mutableStateOf("") }
    var deleteTarget by remember { mutableStateOf<WebsiteProject?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .atmosphericBackdrop(colors)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("website_studio_screen"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 720.dp)
                .fillMaxSize()
        ) {
            // Top Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Premium3DIconButton(
                    icon = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = stringResource(R.string.action_close),
                    onClick = onBack,
                    containerColor = colors.elevatedSurface,
                    testTag = "website_studio_back_button"
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = stringResource(R.string.website_studio_title),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = colors.textPrimary
                    )
                    Text(
                        text = if (authUser != null) "Cloud Sync Active" else "Guest Mode • ${uiState.guestAiLimit - uiState.guestAiRequestsUsed} AI builds left",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary
                    )
                }
                StatusPillBadge(
                    text = if (authUser != null) "Pro" else "Guest",
                    containerColor = if (authUser != null) colors.successSoft else colors.accentSoft,
                    contentColor = if (authUser != null) colors.successOnSoft else colors.accentOnSoft,
                    icon = if (authUser != null) Icons.Outlined.VerifiedUser else Icons.Outlined.Language
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 3-Tab Switcher
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StudioHubTab.entries.forEachIndexed { idx, tab ->
                    val selected = uiState.activeHubTab == tab
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) colors.primaryButtonBg else colors.elevatedSurface,
                        border = BorderStroke(1.dp, if (selected) colors.primaryButtonBg else colors.border),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { viewModel.selectHubTab(tab) }
                            .testTag("website_tab_$idx")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(vertical = 11.dp, horizontal = 8.dp)
                        ) {
                            Text(
                                text = if (tab == StudioHubTab.MY_WEBSITES) "${tab.label} (${uiState.projects.size})" else tab.label,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = if (selected) PureWhite else colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Explicit Guest-to-Account Migration Card (only when signed in & local guest drafts exist)
            if (authUser != null && uiState.pendingGuestDraftCount > 0) {
                Premium3DCard(
                    cornerRadius = 18.dp,
                    elevation = 5.dp,
                    contentPadding = PaddingValues(14.dp),
                    testTag = "website_guest_migration_card"
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Import ${uiState.pendingGuestDraftCount} Guest Website(s)",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = colors.textPrimary
                            )
                            Text(
                                text = "Sync your local guest drafts to your Google account without duplicates or data loss.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        TextButton(
                            onClick = { viewModel.migrateGuestDrafts(authUser.uid) },
                            enabled = !uiState.isMigratingGuestDrafts,
                            modifier = Modifier.testTag("website_migrate_guest_button")
                        ) {
                            Text(if (uiState.isMigratingGuestDrafts) "Importing…" else "Import")
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }

            // Tab Content
            when (uiState.activeHubTab) {
                StudioHubTab.AI_BUILDER -> AiBuilderHubTab(
                    uiState = uiState,
                    authUser = authUser,
                    viewModel = viewModel,
                    onOpenSignIn = onOpenSignIn
                )
                StudioHubTab.TEMPLATES -> TemplateGalleryTab(
                    searchQuery = uiState.templateSearchQuery,
                    onSearchChange = viewModel::updateTemplateSearch,
                    onSelectCategory = { cat -> viewModel.createFromTemplate(cat, signedInUid) }
                )
                StudioHubTab.MY_WEBSITES -> MyWebsitesDashboardTab(
                    uiState = uiState,
                    authUser = authUser,
                    viewModel = viewModel,
                    onOpenSignIn = onOpenSignIn,
                    onRenameRequest = { project ->
                        renameTarget = project
                        renameInput = project.name
                    },
                    onDeleteRequest = { deleteTarget = it },
                    onExportZip = { project ->
                        WebsiteZipExporter.shareZipArchive(context, project)
                            .onSuccess(onShowMessage)
                            .onFailure { onShowMessage(it.message ?: "Export failed") }
                    },
                    onCreateQr = { project ->
                        val url = viewModel.buildQrTargetUrl(project)
                        if (url != null) {
                            onCreateQrForUrl(url)
                        } else {
                            viewModel.openProjectInEditor(project)
                            viewModel.selectEditorTab(EditorSubTab.PUBLISH_QR)
                            onShowMessage("Publish your site first to generate a live website QR code.")
                        }
                    }
                )
            }
        }
    }

    renameTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename Website") },
            text = {
                OutlinedTextField(
                    value = renameInput,
                    onValueChange = { renameInput = it },
                    label = { Text("Website Name") },
                    singleLine = true,
                    colors = swiftTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.renameProject(target, renameInput, signedInUid)
                        renameTarget = null
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancel") }
            }
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Delete '${target.name}'?") },
            text = { Text("This removes the website draft from this device${if (authUser != null) " and your cloud account" else ""}.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteProject(target.id, signedInUid)
                        deleteTarget = null
                    }
                ) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun AiBuilderHubTab(
    uiState: WebsiteStudioUiState,
    authUser: AuthUser?,
    viewModel: WebsiteStudioViewModel,
    onOpenSignIn: () -> Unit
) {
    val colors = QrSwiftTokens.colors
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .background(Brush.linearGradient(listOf(FeatureSkyStart, FeatureVioletEnd)))
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = PureWhite)
                        Text(
                            text = "AI Website Builder + Free Hosting",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = PureWhite
                        )
                    }
                    Text(
                        text = "Describe your business, portfolio, menu, or store in English, Hindi, or Hinglish. Edit visually, host free on Cloudflare/GitHub/Netlify/Vercel, and generate instant QR codes.",
                        style = MaterialTheme.typography.bodySmall,
                        color = PureWhite.copy(alpha = 0.92f)
                    )
                }
            }
        }

        item {
            Premium3DCard(
                cornerRadius = 20.dp,
                elevation = 6.dp,
                contentPadding = PaddingValues(16.dp),
                testTag = "website_ai_prompt_card"
            ) {
                Text(
                    text = "Describe Your Website",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = colors.textPrimary
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = uiState.promptInput,
                    onValueChange = viewModel::updatePromptInput,
                    placeholder = { Text("e.g. Modern bakery website with menu, photo gallery, WhatsApp orders & map…") },
                    minLines = 3,
                    maxLines = 5,
                    colors = swiftTextFieldColors(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("website_prompt_input")
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Optional Category Focus",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textSecondary
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = uiState.selectedPromptCategory == null,
                        onClick = { viewModel.selectPromptCategory(null) },
                        label = { Text("Auto Detect") }
                    )
                    WebsiteCategory.entries.take(10).forEach { cat ->
                        FilterChip(
                            selected = uiState.selectedPromptCategory == cat,
                            onClick = { viewModel.selectPromptCategory(cat) },
                            label = { Text(cat.displayName) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                if (uiState.isGenerating) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                        Text(
                            text = uiState.generationStatus.ifBlank { "Generating your website…" },
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.accent
                        )
                    }
                } else {
                    Premium3DButton(
                        text = "Generate Website with AI",
                        onClick = { viewModel.generateWebsiteFromPrompt(authUser?.uid) },
                        icon = Icons.Outlined.AutoAwesome,
                        style = Premium3DButtonStyle.PRIMARY,
                        testTag = "website_generate_button",
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        item {
            Text(
                text = "Tap an Example Prompt",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = colors.textPrimary
            )
        }

        items(PROMPT_EXAMPLES) { example ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = colors.elevatedSurface,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { viewModel.updatePromptInput(example) }
            ) {
                Text(
                    text = example,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        if (authUser == null) {
            item {
                Premium3DCard(
                    cornerRadius = 18.dp,
                    elevation = 4.dp,
                    contentPadding = PaddingValues(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Guest Mode Active",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = colors.textPrimary
                            )
                            Text(
                                text = "Sign in with Google anytime to unlock unlimited AI builds, cloud sync, version backups, and cross-device access.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                        }
                        TextButton(onClick = onOpenSignIn) { Text("Sign In") }
                    }
                }
            }
        }
    }
}

@Composable
private fun TemplateGalleryTab(
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    onSelectCategory: (WebsiteCategory) -> Unit
) {
    val colors = QrSwiftTokens.colors
    val filtered = remember(searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isBlank()) WebsiteCategory.entries
        else WebsiteCategory.entries.filter {
            it.displayName.lowercase().contains(q) || it.tagline.lowercase().contains(q)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            placeholder = { Text("Search 21 website templates…") },
            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
            singleLine = true,
            colors = swiftTextFieldColors(),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("website_template_search")
        )
        Spacer(modifier = Modifier.height(10.dp))
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            items(filtered, key = { it.name }) { category ->
                Premium3DCard(
                    cornerRadius = 18.dp,
                    elevation = 4.dp,
                    contentPadding = PaddingValues(14.dp),
                    onClick = { onSelectCategory(category) },
                    testTag = "template_card_${category.name.lowercase()}"
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = category.displayName,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = colors.textPrimary
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = category.tagline,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = CircleShape,
                            color = colors.accentSoft,
                            modifier = Modifier.padding(4.dp)
                        ) {
                            Text(
                                text = "Use",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = colors.accentOnSoft,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MyWebsitesDashboardTab(
    uiState: WebsiteStudioUiState,
    authUser: AuthUser?,
    viewModel: WebsiteStudioViewModel,
    onOpenSignIn: () -> Unit,
    onRenameRequest: (WebsiteProject) -> Unit,
    onDeleteRequest: (WebsiteProject) -> Unit,
    onExportZip: (WebsiteProject) -> Unit,
    onCreateQr: (WebsiteProject) -> Unit
) {
    val colors = QrSwiftTokens.colors
    val publishedCount = remember(uiState.projects) { uiState.projects.count { it.deploymentStatus == DeploymentStatus.PUBLISHED } }
    val draftCount = remember(uiState.projects) { uiState.projects.size - publishedCount }

    val filtered = remember(uiState.projects, uiState.dashboardSearchQuery, uiState.dashboardStatusFilter, uiState.dashboardSortMode) {
        val q = uiState.dashboardSearchQuery.trim().lowercase()
        uiState.projects
            .filter { p ->
                (q.isBlank() || p.name.lowercase().contains(q) || p.category.displayName.lowercase().contains(q)) &&
                    (uiState.dashboardStatusFilter == null || p.deploymentStatus == uiState.dashboardStatusFilter)
            }
            .let { list ->
                when (uiState.dashboardSortMode) {
                    WebsiteSortMode.UPDATED_DESC -> list.sortedByDescending { it.updatedAtMs }
                    WebsiteSortMode.NAME_ASC -> list.sortedBy { it.name.lowercase() }
                    WebsiteSortMode.STATUS -> list.sortedByDescending { it.deploymentStatus == DeploymentStatus.PUBLISHED }
                }
            }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                DashboardKpiCard("Total Sites", "${uiState.projects.size}", Modifier.weight(1f))
                DashboardKpiCard("Live", "$publishedCount", Modifier.weight(1f))
                DashboardKpiCard("Drafts", "$draftCount", Modifier.weight(1f))
            }
        }

        item {
            OutlinedTextField(
                value = uiState.dashboardSearchQuery,
                onValueChange = viewModel::updateDashboardSearch,
                placeholder = { Text("Search your websites…") },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                singleLine = true,
                colors = swiftTextFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = uiState.dashboardStatusFilter == null,
                    onClick = { viewModel.updateDashboardStatusFilter(null) },
                    label = { Text("All") }
                )
                FilterChip(
                    selected = uiState.dashboardStatusFilter == DeploymentStatus.PUBLISHED,
                    onClick = { viewModel.updateDashboardStatusFilter(DeploymentStatus.PUBLISHED) },
                    label = { Text("Published") }
                )
                FilterChip(
                    selected = uiState.dashboardStatusFilter == DeploymentStatus.DRAFT,
                    onClick = { viewModel.updateDashboardStatusFilter(DeploymentStatus.DRAFT) },
                    label = { Text("Drafts") }
                )
                WebsiteSortMode.entries.forEach { mode ->
                    FilterChip(
                        selected = uiState.dashboardSortMode == mode,
                        onClick = { viewModel.updateDashboardSort(mode) },
                        label = { Text(mode.label) }
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                Premium3DCard(cornerRadius = 18.dp, elevation = 4.dp, contentPadding = PaddingValues(20.dp)) {
                    Text(
                        text = "No websites yet",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = colors.textPrimary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Generate one with AI or pick any of the 21 ready-made templates to start building.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    if (authUser == null) {
                        TextButton(onClick = onOpenSignIn) { Text("Sign in for Cloud Sync") }
                    }
                }
            }
        } else {
            items(filtered, key = { it.id }) { project ->
                Premium3DCard(
                    cornerRadius = 18.dp,
                    elevation = 5.dp,
                    contentPadding = PaddingValues(14.dp),
                    onClick = { viewModel.openProjectInEditor(project) },
                    testTag = "website_project_card_${project.id}"
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = project.name,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${project.category.displayName} • ${project.pages.size} page(s) • ${if (project.isGuestDraft) "Local Draft" else "Cloud Synced"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                            if (project.publishedUrl.isNotBlank()) {
                                Text(
                                    text = project.publishedUrl,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.accent,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        StatusPillBadge(
                            text = project.deploymentStatus.label,
                            containerColor = if (project.deploymentStatus == DeploymentStatus.PUBLISHED) colors.successSoft else colors.accentSoft,
                            contentColor = if (project.deploymentStatus == DeploymentStatus.PUBLISHED) colors.successOnSoft else colors.accentOnSoft
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            IconButton(onClick = { viewModel.openProjectInEditor(project) }) {
                                Icon(Icons.Outlined.Edit, contentDescription = "Edit Website", tint = colors.accent)
                            }
                            IconButton(onClick = { onCreateQr(project) }) {
                                Icon(Icons.Outlined.QrCode2, contentDescription = "Generate QR", tint = colors.textPrimary)
                            }
                            IconButton(onClick = { onExportZip(project) }) {
                                Icon(Icons.Outlined.FolderZip, contentDescription = "Export ZIP", tint = colors.textPrimary)
                            }
                            IconButton(onClick = { viewModel.duplicateProject(project, authUser?.uid) }) {
                                Icon(Icons.Outlined.ContentCopy, contentDescription = "Duplicate", tint = colors.textSecondary)
                            }
                        }
                        Row {
                            TextButton(onClick = { onRenameRequest(project) }) { Text("Rename") }
                            IconButton(onClick = { onDeleteRequest(project) }) {
                                Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DashboardKpiCard(title: String, value: String, modifier: Modifier = Modifier) {
    val colors = QrSwiftTokens.colors
    Premium3DCard(modifier = modifier, cornerRadius = 16.dp, elevation = 4.dp, contentPadding = PaddingValues(12.dp)) {
        Text(text = value, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), color = colors.accent)
        Text(text = title, style = MaterialTheme.typography.labelSmall, color = colors.textSecondary)
    }
}
