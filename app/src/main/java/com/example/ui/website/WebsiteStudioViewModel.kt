package com.example.ui.website

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.notifications.NotificationEventHandler
import com.example.data.website.HostingProviderCredentials
import com.example.data.website.WebsiteCredentialVault
import com.example.data.website.WebsiteHostingGateway
import com.example.data.website.WebsiteRepository
import com.example.domain.website.AiAssistantAction
import com.example.domain.website.AiEditorMessage
import com.example.domain.website.DeploymentRecord
import com.example.domain.website.DeploymentStatus
import com.example.domain.website.HostingProviderType
import com.example.domain.website.PreviewDeviceMode
import com.example.domain.website.SectionItem
import com.example.domain.website.SectionType
import com.example.domain.website.SeoAuditReport
import com.example.domain.website.SeoMetadata
import com.example.domain.website.WebsiteAiGateway
import com.example.domain.website.WebsiteAnalyticsSnapshot
import com.example.domain.website.WebsiteCategory
import com.example.domain.website.WebsiteHtmlCompiler
import com.example.domain.website.WebsitePage
import com.example.domain.website.WebsiteProject
import com.example.domain.website.WebsiteSection
import com.example.domain.website.WebsiteTemplateCatalog
import com.example.domain.website.WebsiteTheme
import com.example.domain.website.WebsiteVersionSnapshot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONArray
import java.util.UUID

enum class StudioHubTab(val label: String) {
    AI_BUILDER("AI Studio"),
    TEMPLATES("Templates"),
    MY_WEBSITES("My Sites")
}

enum class EditorSubTab(val label: String) {
    DESIGN("Design"),
    PREVIEW("Preview"),
    AI_CHAT("AI Assist"),
    PUBLISH_QR("Publish & QR"),
    SEO_STATS("SEO & Stats")
}

enum class WebsiteSortMode(val label: String) {
    UPDATED_DESC("Recently Updated"),
    NAME_ASC("Name A–Z"),
    STATUS("Published First")
}

data class WebsiteStudioUiState(
    val projects: List<WebsiteProject> = emptyList(),
    val activeHubTab: StudioHubTab = StudioHubTab.AI_BUILDER,
    val promptInput: String = "",
    val selectedPromptCategory: WebsiteCategory? = null,
    val templateSearchQuery: String = "",
    val dashboardSearchQuery: String = "",
    val dashboardStatusFilter: DeploymentStatus? = null,
    val dashboardSortMode: WebsiteSortMode = WebsiteSortMode.UPDATED_DESC,
    val activeProject: WebsiteProject? = null,
    val activeEditorTab: EditorSubTab = EditorSubTab.DESIGN,
    val activePageIndex: Int = 0,
    val previewDeviceMode: PreviewDeviceMode = PreviewDeviceMode.MOBILE,
    val compiledPreviewHtml: String = "",
    val seoAudit: SeoAuditReport? = null,
    val analyticsSnapshot: WebsiteAnalyticsSnapshot = WebsiteAnalyticsSnapshot(),
    val isAnalyticsLoading: Boolean = false,
    val isGenerating: Boolean = false,
    val generationStatus: String = "",
    val isAiEditing: Boolean = false,
    val aiChatMessages: List<AiEditorMessage> = emptyList(),
    val isDeploying: Boolean = false,
    val deploymentLogs: List<String> = emptyList(),
    val selectedProviderCreds: HostingProviderCredentials = HostingProviderCredentials(HostingProviderType.CLOUDFLARE_PAGES),
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val hasClipboardSection: Boolean = false,
    val guestAiRequestsUsed: Int = 0,
    val guestAiLimit: Int = WebsiteStudioViewModel.MAX_GUEST_AI_CALLS,
    val guestProjectLimit: Int = WebsiteStudioViewModel.MAX_GUEST_PROJECTS,
    val pendingGuestDraftCount: Int = 0,
    val isMigratingGuestDrafts: Boolean = false,
    val isSyncingCloud: Boolean = false,
    val bannerMessage: String? = null,
    val errorMessage: String? = null
)

class WebsiteStudioViewModel(
    private val repository: WebsiteRepository,
    private val aiGateway: WebsiteAiGateway,
    private val hostingGateway: WebsiteHostingGateway,
    private val credentialVault: WebsiteCredentialVault,
    private val notificationEventHandler: NotificationEventHandler? = null
) : ViewModel() {

    companion object {
        const val MAX_GUEST_AI_CALLS = 5
        const val MAX_GUEST_PROJECTS = 3
        private const val MAX_UNDO_HISTORY = 25
    }

    private val _uiState = MutableStateFlow(
        WebsiteStudioUiState(
            selectedProviderCreds = credentialVault.loadCredentials(HostingProviderType.CLOUDFLARE_PAGES)
        )
    )
    val uiState: StateFlow<WebsiteStudioUiState> = _uiState.asStateFlow()

    private val undoStack = ArrayDeque<WebsiteProject>()
    private val redoStack = ArrayDeque<WebsiteProject>()
    private var clipboardSection: WebsiteSection? = null
    private var lastSyncedUserId: String? = null

    init {
        viewModelScope.launch {
            repository.observeProjects().collect { list ->
                val guestCount = list.count { it.isGuestDraft }
                _uiState.update { state ->
                    state.copy(
                        projects = list,
                        pendingGuestDraftCount = guestCount
                    )
                }
            }
        }
    }

    // -------------------------------------------------------------------------
    // Auth Session Sync & Guest-to-Account Migration
    // -------------------------------------------------------------------------

    fun onAuthStateChanged(signedInUserId: String?) {
        if (signedInUserId.isNullOrBlank()) {
            lastSyncedUserId = null
            return
        }
        if (lastSyncedUserId == signedInUserId) return
        lastSyncedUserId = signedInUserId
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncingCloud = true) }
            val pullResult = repository.pullCloudProjectsToLocalCache(signedInUserId)
            val syncedCount = pullResult.getOrNull() ?: 0
            if (syncedCount > 0) {
                notificationEventHandler?.onBackupCompleted("Cloud sync ($syncedCount website(s))")
            }
            val pendingGuests = repository.countPendingGuestDrafts()
            _uiState.update {
                it.copy(
                    isSyncingCloud = false,
                    pendingGuestDraftCount = pendingGuests,
                    bannerMessage = syncedCount.takeIf { count -> count > 0 }
                        ?.let { count -> "Synced $count cloud website(s) to this device." }
                )
            }
        }
    }

    fun migrateGuestDrafts(signedInUserId: String) {
        if (signedInUserId.isBlank()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isMigratingGuestDrafts = true, errorMessage = null) }
            repository.migrateGuestDraftsToAccount(signedInUserId)
                .onSuccess { summary ->
                    if (summary.migratedCount > 0) {
                        notificationEventHandler?.onBackupCompleted("${summary.migratedCount} website draft(s)")
                    }
                    val msg = buildString {
                        append("Imported ${summary.migratedCount} guest website(s) to your account.")
                        if (summary.skippedDuplicates > 0) {
                            append(" Skipped ${summary.skippedDuplicates} duplicate(s).")
                        }
                    }
                    _uiState.update {
                        it.copy(
                            isMigratingGuestDrafts = false,
                            pendingGuestDraftCount = 0,
                            bannerMessage = msg
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isMigratingGuestDrafts = false,
                            errorMessage = err.message ?: "Could not migrate guest websites."
                        )
                    }
                }
        }
    }

    // -------------------------------------------------------------------------
    // Hub Navigation, Search & Filters
    // -------------------------------------------------------------------------

    fun selectHubTab(tab: StudioHubTab) {
        _uiState.update { it.copy(activeHubTab = tab) }
    }

    fun updatePromptInput(value: String) {
        _uiState.update { it.copy(promptInput = value) }
    }

    fun selectPromptCategory(category: WebsiteCategory?) {
        _uiState.update { it.copy(selectedPromptCategory = category) }
    }

    fun updateTemplateSearch(query: String) {
        _uiState.update { it.copy(templateSearchQuery = query) }
    }

    fun updateDashboardSearch(query: String) {
        _uiState.update { it.copy(dashboardSearchQuery = query) }
    }

    fun updateDashboardStatusFilter(status: DeploymentStatus?) {
        _uiState.update { it.copy(dashboardStatusFilter = status) }
    }

    fun updateDashboardSort(mode: WebsiteSortMode) {
        _uiState.update { it.copy(dashboardSortMode = mode) }
    }

    fun clearMessages() {
        _uiState.update { it.copy(bannerMessage = null, errorMessage = null) }
    }

    // -------------------------------------------------------------------------
    // AI Website Creation & Templates
    // -------------------------------------------------------------------------

    fun generateWebsiteFromPrompt(signedInUserId: String?) {
        val state = _uiState.value
        val prompt = state.promptInput.trim()
        if (prompt.length < 6) {
            _uiState.update { it.copy(errorMessage = "Describe your website idea in at least a few words.") }
            return
        }
        val isGuest = signedInUserId.isNullOrBlank()
        if (isGuest && state.guestAiRequestsUsed >= MAX_GUEST_AI_CALLS) {
            _uiState.update {
                it.copy(errorMessage = "Guest AI limit reached ($MAX_GUEST_AI_CALLS/$MAX_GUEST_AI_CALLS). Sign in with Google for unlimited AI builds and cloud sync.")
            }
            return
        }
        if (isGuest && state.projects.size >= MAX_GUEST_PROJECTS) {
            _uiState.update {
                it.copy(errorMessage = "Guest mode allows up to $MAX_GUEST_PROJECTS local drafts. Sign in or delete an older draft to create more.")
            }
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isGenerating = true,
                    generationStatus = "Analyzing prompt & designing layout…",
                    errorMessage = null
                )
            }
            val result = aiGateway.generateWebsiteFromPrompt(
                userPrompt = prompt,
                preferredCategory = state.selectedPromptCategory,
                isGuestDraft = isGuest
            )
            result.onSuccess { generated ->
                val stamped = generated.copy(
                    isGuestDraft = isGuest,
                    versionHistory = listOf(snapshotOf(generated, "Initial AI Build"))
                )
                val saved = repository.saveAndOptionallySync(stamped, signedInUserId)
                    .getOrElse { repository.saveLocalProject(stamped, signedInUserId.orEmpty()) }
                _uiState.update {
                    it.copy(
                        isGenerating = false,
                        generationStatus = "",
                        guestAiRequestsUsed = if (isGuest) it.guestAiRequestsUsed + 1 else it.guestAiRequestsUsed,
                        bannerMessage = "Generated '${saved.name}' with ${saved.pages.size} page(s)."
                    )
                }
                openProjectInEditor(saved)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isGenerating = false,
                        generationStatus = "",
                        errorMessage = err.message ?: "AI generation failed. Try again or start from a template."
                    )
                }
            }
        }
    }

    fun createFromTemplate(category: WebsiteCategory, signedInUserId: String?) {
        val isGuest = signedInUserId.isNullOrBlank()
        if (isGuest && _uiState.value.projects.size >= MAX_GUEST_PROJECTS) {
            _uiState.update {
                it.copy(errorMessage = "Guest mode allows up to $MAX_GUEST_PROJECTS local drafts. Sign in with Google for unlimited cloud websites.")
            }
            return
        }
        viewModelScope.launch {
            val starter = WebsiteTemplateCatalog.createFromTemplate(category)
                .copy(isGuestDraft = isGuest)
            val withVersion = starter.copy(
                versionHistory = listOf(snapshotOf(starter, "Template Starter"))
            )
            val saved = repository.saveAndOptionallySync(withVersion, signedInUserId)
                .getOrElse { repository.saveLocalProject(withVersion, signedInUserId.orEmpty()) }
            _uiState.update { it.copy(bannerMessage = "Created '${saved.name}' from ${category.displayName} template.") }
            openProjectInEditor(saved)
        }
    }

    fun openProjectInEditor(project: WebsiteProject) {
        undoStack.clear()
        redoStack.clear()
        val compiled = WebsiteHtmlCompiler.compile(project)
        val audit = WebsiteHtmlCompiler.auditSeoAndPerformance(project)
        val creds = credentialVault.loadCredentials(project.hostingProvider)
        _uiState.update {
            it.copy(
                activeProject = project,
                activeEditorTab = EditorSubTab.DESIGN,
                activePageIndex = 0,
                compiledPreviewHtml = compiled.indexHtml,
                seoAudit = audit,
                selectedProviderCreds = creds,
                deploymentLogs = emptyList(),
                aiChatMessages = listOf(
                    AiEditorMessage(
                        fromUser = false,
                        text = "AI Website Assistant is ready for '${project.name}'. Ask me to redesign sections, rewrite copy, boost SEO, add products, or translate to Hinglish."
                    )
                ),
                canUndo = false,
                canRedo = false,
                hasClipboardSection = clipboardSection != null
            )
        }
    }

    fun closeEditor() {
        _uiState.update { it.copy(activeProject = null) }
    }

    fun duplicateProject(project: WebsiteProject, signedInUserId: String?) {
        val isGuest = signedInUserId.isNullOrBlank()
        if (isGuest && _uiState.value.projects.size >= MAX_GUEST_PROJECTS) {
            _uiState.update { it.copy(errorMessage = "Guest limit reached ($MAX_GUEST_PROJECTS projects). Sign in for unlimited websites.") }
            return
        }
        viewModelScope.launch {
            val copyName = "${project.name} Copy".take(72)
            val copyProject = project.copy(
                id = "site_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                name = copyName,
                slug = WebsiteProject.sanitizeSlug(copyName),
                deploymentStatus = DeploymentStatus.DRAFT,
                publishedUrl = "",
                isGuestDraft = isGuest,
                createdAtMs = System.currentTimeMillis(),
                updatedAtMs = System.currentTimeMillis()
            )
            repository.saveAndOptionallySync(copyProject, signedInUserId)
            _uiState.update { it.copy(bannerMessage = "Duplicated '${project.name}'.") }
        }
    }

    fun renameProject(project: WebsiteProject, newName: String, signedInUserId: String?) {
        val cleaned = newName.trim().take(72)
        if (cleaned.isBlank()) return
        viewModelScope.launch {
            val updated = project.copy(
                name = cleaned,
                slug = WebsiteProject.sanitizeSlug(cleaned)
            )
            repository.saveAndOptionallySync(updated, signedInUserId)
            if (_uiState.value.activeProject?.id == project.id) {
                refreshActiveProjectState(updated)
            }
            _uiState.update { it.copy(bannerMessage = "Renamed website to '$cleaned'.") }
        }
    }

    fun deleteProject(siteId: String, signedInUserId: String?) {
        viewModelScope.launch {
            repository.deleteProject(siteId, signedInUserId)
            if (_uiState.value.activeProject?.id == siteId) {
                _uiState.update { it.copy(activeProject = null) }
            }
            _uiState.update { it.copy(bannerMessage = "Website deleted.") }
        }
    }

    // -------------------------------------------------------------------------
    // Visual Website Editor Controls
    // -------------------------------------------------------------------------

    fun selectEditorTab(tab: EditorSubTab) {
        _uiState.update { it.copy(activeEditorTab = tab) }
        if (tab == EditorSubTab.SEO_STATS) {
            refreshAnalytics()
        }
    }

    fun selectPage(index: Int) {
        val project = _uiState.value.activeProject ?: return
        val safeIndex = index.coerceIn(0, (project.pages.size - 1).coerceAtLeast(0))
        val compiled = WebsiteHtmlCompiler.compile(project)
        val page = project.pages.getOrNull(safeIndex)
        val html = if (page == null || safeIndex == 0 || page.slug == "index") {
            compiled.indexHtml
        } else {
            compiled.files["${WebsiteProject.sanitizeSlug(page.slug)}.html"] ?: compiled.indexHtml
        }
        _uiState.update { it.copy(activePageIndex = safeIndex, compiledPreviewHtml = html) }
    }

    fun setPreviewDeviceMode(mode: PreviewDeviceMode) {
        _uiState.update { it.copy(previewDeviceMode = mode) }
    }

    fun addPage(title: String, signedInUserId: String?) {
        val cleaned = title.trim().take(40).ifBlank { "New Page" }
        mutateActiveProject(signedInUserId) { project ->
            val slug = WebsiteProject.sanitizeSlug(cleaned)
            val newPage = WebsitePage(
                slug = slug,
                title = cleaned,
                sections = listOf(
                    WebsiteSection(
                        type = SectionType.HERO,
                        heading = cleaned,
                        subheading = "Customize this page with sections, images, forms, and WhatsApp links.",
                        ctaLabel = "Contact Us",
                        ctaUrl = "#contact"
                    ),
                    WebsiteSection(
                        type = SectionType.FEATURES,
                        heading = "Key Highlights",
                        items = listOf(
                            SectionItem(title = "Highlight One", subtitle = "Edit this card to showcase your offerings."),
                            SectionItem(title = "Highlight Two", subtitle = "Add pricing, specs, or booking links.")
                        )
                    )
                )
            )
            project.copy(pages = project.pages + newPage)
        }
        val count = _uiState.value.activeProject?.pages?.size ?: 1
        selectPage(count - 1)
    }

    fun updateTheme(theme: WebsiteTheme, signedInUserId: String?) {
        mutateActiveProject(signedInUserId) { it.copy(theme = theme) }
    }

    fun updateSeo(seo: SeoMetadata, signedInUserId: String?) {
        mutateActiveProject(signedInUserId) { it.copy(seo = seo) }
    }

    fun updateAnalyticsEndpoint(endpointUrl: String, signedInUserId: String?) {
        mutateActiveProject(signedInUserId) { it.copy(analyticsEndpointUrl = endpointUrl.trim()) }
    }

    fun addSection(type: SectionType, signedInUserId: String?) {
        val pageIdx = _uiState.value.activePageIndex
        mutateActiveProject(signedInUserId) { project ->
            val newSection = defaultSectionForType(type, project.name)
            val updatedPages = project.pages.mapIndexed { idx, page ->
                if (idx == pageIdx) page.copy(sections = page.sections + newSection) else page
            }
            project.copy(pages = updatedPages)
        }
    }

    fun updateSection(updatedSection: WebsiteSection, signedInUserId: String?) {
        val pageIdx = _uiState.value.activePageIndex
        mutateActiveProject(signedInUserId) { project ->
            val updatedPages = project.pages.mapIndexed { idx, page ->
                if (idx == pageIdx) {
                    page.copy(sections = page.sections.map { if (it.id == updatedSection.id) updatedSection else it })
                } else page
            }
            project.copy(pages = updatedPages)
        }
    }

    fun removeSection(sectionId: String, signedInUserId: String?) {
        val pageIdx = _uiState.value.activePageIndex
        mutateActiveProject(signedInUserId) { project ->
            val updatedPages = project.pages.mapIndexed { idx, page ->
                if (idx == pageIdx) page.copy(sections = page.sections.filterNot { it.id == sectionId }) else page
            }
            project.copy(pages = updatedPages)
        }
    }

    fun moveSection(sectionId: String, delta: Int, signedInUserId: String?) {
        val pageIdx = _uiState.value.activePageIndex
        mutateActiveProject(signedInUserId) { project ->
            val updatedPages = project.pages.mapIndexed { idx, page ->
                if (idx != pageIdx) return@mapIndexed page
                val list = page.sections.toMutableList()
                val cur = list.indexOfFirst { it.id == sectionId }
                val target = (cur + delta).coerceIn(0, (list.size - 1).coerceAtLeast(0))
                if (cur >= 0 && cur != target) {
                    val item = list.removeAt(cur)
                    list.add(target, item)
                }
                page.copy(sections = list)
            }
            project.copy(pages = updatedPages)
        }
    }

    fun duplicateSection(sectionId: String, signedInUserId: String?) {
        val pageIdx = _uiState.value.activePageIndex
        mutateActiveProject(signedInUserId) { project ->
            val updatedPages = project.pages.mapIndexed { idx, page ->
                if (idx != pageIdx) return@mapIndexed page
                val list = page.sections.toMutableList()
                val cur = list.indexOfFirst { it.id == sectionId }
                if (cur >= 0) {
                    val copy = list[cur].copy(
                        id = UUID.randomUUID().toString().take(8),
                        heading = "${list[cur].heading} (Copy)".trim()
                    )
                    list.add(cur + 1, copy)
                }
                page.copy(sections = list)
            }
            project.copy(pages = updatedPages)
        }
    }

    fun copySection(sectionId: String) {
        val page = currentPage() ?: return
        val target = page.sections.firstOrNull { it.id == sectionId } ?: return
        clipboardSection = target.copy(id = UUID.randomUUID().toString().take(8))
        _uiState.update { it.copy(hasClipboardSection = true, bannerMessage = "Copied '${target.type.displayName}' section.") }
    }

    fun pasteSection(signedInUserId: String?) {
        val clip = clipboardSection ?: return
        val pageIdx = _uiState.value.activePageIndex
        mutateActiveProject(signedInUserId) { project ->
            val pasted = clip.copy(id = UUID.randomUUID().toString().take(8))
            val updatedPages = project.pages.mapIndexed { idx, page ->
                if (idx == pageIdx) page.copy(sections = page.sections + pasted) else page
            }
            project.copy(pages = updatedPages)
        }
    }

    fun attachImageDataUriToSection(sectionId: String, dataUri: String, altText: String, signedInUserId: String?) {
        val page = currentPage() ?: return
        val target = page.sections.firstOrNull { it.id == sectionId } ?: return
        val updated = if (target.type == SectionType.GALLERY || target.type == SectionType.PRODUCTS) {
            val newItem = SectionItem(
                title = altText.ifBlank { "Uploaded Photo" },
                subtitle = "Added from device gallery",
                imageUrl = dataUri,
                imageAlt = altText.ifBlank { "Uploaded photo" }
            )
            target.copy(items = target.items + newItem)
        } else {
            target.copy(mediaUrl = dataUri, mediaAlt = altText.ifBlank { target.heading })
        }
        updateSection(updated, signedInUserId)
    }

    fun undo(signedInUserId: String?) {
        val current = _uiState.value.activeProject ?: return
        val previous = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(current)
        refreshActiveProjectState(previous)
        persistQuietly(previous, signedInUserId)
    }

    fun redo(signedInUserId: String?) {
        val current = _uiState.value.activeProject ?: return
        val next = redoStack.removeLastOrNull() ?: return
        undoStack.addLast(current)
        refreshActiveProjectState(next)
        persistQuietly(next, signedInUserId)
    }

    fun saveVersionSnapshot(label: String, signedInUserId: String?) {
        val project = _uiState.value.activeProject ?: return
        val snap = snapshotOf(project, label.ifBlank { "Manual Checkpoint" })
        val updated = project.copy(versionHistory = (listOf(snap) + project.versionHistory).take(10))
        refreshActiveProjectState(updated)
        persistQuietly(updated, signedInUserId)
        notificationEventHandler?.onBackupCompleted("Website checkpoint '${snap.label}'")
        _uiState.update { it.copy(bannerMessage = "Saved checkpoint '${snap.label}'.") }
    }

    fun restoreVersionSnapshot(versionId: String, signedInUserId: String?) {
        val project = _uiState.value.activeProject ?: return
        val snap = project.versionHistory.firstOrNull { it.versionId == versionId } ?: return
        val restoredPages = runCatching {
            val arr = JSONArray(snap.pagesJson)
            buildList {
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { add(WebsitePage.fromJson(it)) }
                }
            }
        }.getOrNull().orEmpty()
        if (restoredPages.isEmpty()) return
        mutateActiveProject(signedInUserId) { it.copy(pages = restoredPages) }
        notificationEventHandler?.onRestoreCompleted("Website version '${snap.label}'")
        _uiState.update { it.copy(bannerMessage = "Restored version '${snap.label}'.") }
    }

    // -------------------------------------------------------------------------
    // AI Website Assistant (Incremental Edits)
    // -------------------------------------------------------------------------

    fun runAiAssistantQuickAction(action: AiAssistantAction, signedInUserId: String?) {
        sendAiAssistantCommand(action.promptPrefix, signedInUserId)
    }

    fun sendAiAssistantCommand(instruction: String, signedInUserId: String?) {
        val cleaned = instruction.trim()
        val project = _uiState.value.activeProject ?: return
        if (cleaned.isBlank()) return
        val isGuest = signedInUserId.isNullOrBlank()
        if (isGuest && _uiState.value.guestAiRequestsUsed >= MAX_GUEST_AI_CALLS) {
            _uiState.update {
                it.copy(errorMessage = "Guest AI limit reached ($MAX_GUEST_AI_CALLS/$MAX_GUEST_AI_CALLS). Sign in with Google to continue using AI Assistant.")
            }
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isAiEditing = true,
                    errorMessage = null,
                    aiChatMessages = it.aiChatMessages + AiEditorMessage(fromUser = true, text = cleaned)
                )
            }
            aiGateway.applyAiAssistantCommand(project, cleaned)
                .onSuccess { outcome ->
                    val updatedProject = outcome.updatedProject
                    pushUndo(project)
                    val stamped = updatedProject.copy(
                        versionHistory = (listOf(snapshotOf(updatedProject, "AI: ${cleaned.take(24)}")) + project.versionHistory).take(10)
                    )
                    refreshActiveProjectState(stamped)
                    persistQuietly(stamped, signedInUserId)
                    _uiState.update {
                        it.copy(
                            isAiEditing = false,
                            guestAiRequestsUsed = if (isGuest) it.guestAiRequestsUsed + 1 else it.guestAiRequestsUsed,
                            aiChatMessages = it.aiChatMessages + AiEditorMessage(
                                fromUser = false,
                                text = outcome.assistantReply,
                                appliedChangesSummary = outcome.changesSummary.ifBlank {
                                    "Applied live to '${stamped.name}' — Undo available."
                                }
                            )
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isAiEditing = false,
                            aiChatMessages = it.aiChatMessages + AiEditorMessage(
                                fromUser = false,
                                text = "Could not apply edit: ${err.message ?: "try rephrasing your request."}"
                            )
                        )
                    }
                }
        }
    }

    // -------------------------------------------------------------------------
    // Free Hosting, Publishing, Custom Domains & Real Analytics
    // -------------------------------------------------------------------------

    fun selectHostingProvider(provider: HostingProviderType, signedInUserId: String?) {
        val creds = credentialVault.loadCredentials(provider)
        _uiState.update { it.copy(selectedProviderCreds = creds) }
        val project = _uiState.value.activeProject ?: return
        if (project.hostingProvider != provider) {
            mutateActiveProject(signedInUserId) { it.copy(hostingProvider = provider) }
        }
    }

    fun saveProviderCredentials(creds: HostingProviderCredentials) {
        credentialVault.saveCredentials(creds)
        _uiState.update {
            it.copy(
                selectedProviderCreds = creds,
                bannerMessage = "${creds.provider.displayName} credentials saved securely in encrypted device keystore."
            )
        }
    }

    fun clearProviderCredentials(provider: HostingProviderType) {
        credentialVault.clearCredentials(provider)
        _uiState.update {
            it.copy(
                selectedProviderCreds = HostingProviderCredentials(provider),
                bannerMessage = "Cleared ${provider.displayName} token from device."
            )
        }
    }

    fun publishActiveProject(signedInUserId: String?) {
        val project = _uiState.value.activeProject ?: return
        val creds = credentialVault.loadCredentials(project.hostingProvider)
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isDeploying = true,
                    deploymentLogs = listOf("Compiling responsive HTML5, CSS3, sitemap.xml & robots.txt…"),
                    errorMessage = null
                )
            }
            val compiled = WebsiteHtmlCompiler.compile(project)
            val result = hostingGateway.deploySite(
                project = project,
                compiled = compiled,
                credentials = creds,
                onProgress = { step ->
                    _uiState.update { it.copy(deploymentLogs = it.deploymentLogs + step) }
                }
            )
            result.onSuccess { outcome ->
                if (outcome.remoteSiteOrProjectId.isNotBlank() && creds.targetRepoOrSiteId.isBlank()) {
                    val updatedCreds = creds.copy(targetRepoOrSiteId = outcome.remoteSiteOrProjectId)
                    credentialVault.saveCredentials(updatedCreds)
                    _uiState.update { it.copy(selectedProviderCreds = updatedCreds) }
                }
                val record = DeploymentRecord(
                    provider = project.hostingProvider,
                    publishedUrl = outcome.publishedUrl,
                    status = DeploymentStatus.PUBLISHED,
                    summary = outcome.summary
                )
                val updated = project.copy(
                    deploymentStatus = DeploymentStatus.PUBLISHED,
                    publishedUrl = outcome.publishedUrl,
                    seo = project.seo.copy(canonicalUrl = outcome.publishedUrl),
                    deploymentHistory = (listOf(record) + project.deploymentHistory).take(15)
                )
                refreshActiveProjectState(updated)
                persistQuietly(updated, signedInUserId)
                _uiState.update {
                    it.copy(
                        isDeploying = false,
                        deploymentLogs = it.deploymentLogs + outcome.logs,
                        bannerMessage = "Published live at ${outcome.publishedUrl}"
                    )
                }
            }.onFailure { err ->
                val failRecord = DeploymentRecord(
                    provider = project.hostingProvider,
                    publishedUrl = project.publishedUrl,
                    status = DeploymentStatus.FAILED,
                    summary = err.message ?: "Deployment failed"
                )
                val failedProject = project.copy(
                    deploymentStatus = DeploymentStatus.FAILED,
                    deploymentHistory = (listOf(failRecord) + project.deploymentHistory).take(15)
                )
                refreshActiveProjectState(failedProject)
                persistQuietly(failedProject, signedInUserId)
                _uiState.update {
                    it.copy(
                        isDeploying = false,
                        deploymentLogs = it.deploymentLogs + "Error: ${err.message ?: "Deployment failed"}",
                        errorMessage = err.message ?: "Publishing failed. Check your provider token and network."
                    )
                }
            }
        }
    }

    fun unpublishActiveProject(signedInUserId: String?) {
        val project = _uiState.value.activeProject ?: return
        val creds = credentialVault.loadCredentials(project.hostingProvider)
        viewModelScope.launch {
            _uiState.update { it.copy(isDeploying = true, errorMessage = null) }
            hostingGateway.unpublishSite(project, creds)
                .onSuccess { msg ->
                    val updated = project.copy(
                        deploymentStatus = DeploymentStatus.UNPUBLISHED,
                        publishedUrl = ""
                    )
                    refreshActiveProjectState(updated)
                    persistQuietly(updated, signedInUserId)
                    _uiState.update { it.copy(isDeploying = false, bannerMessage = msg) }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isDeploying = false,
                            errorMessage = err.message ?: "Could not unpublish site."
                        )
                    }
                }
        }
    }

    fun configureCustomDomain(domain: String, signedInUserId: String?) {
        val project = _uiState.value.activeProject ?: return
        val creds = credentialVault.loadCredentials(project.hostingProvider)
        viewModelScope.launch {
            hostingGateway.configureCustomDomain(project, domain, creds)
                .onSuccess { config ->
                    val updated = project.copy(customDomain = config)
                    refreshActiveProjectState(updated)
                    persistQuietly(updated, signedInUserId)
                    _uiState.update {
                        it.copy(bannerMessage = "Saved custom domain '${config.domain}'. Follow DNS instructions to complete SSL activation.")
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(errorMessage = err.message ?: "Invalid custom domain.") }
                }
        }
    }

    fun refreshAnalytics() {
        val project = _uiState.value.activeProject ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isAnalyticsLoading = true) }
            val snapshot = hostingGateway.fetchAnalyticsSnapshot(project)
            _uiState.update {
                it.copy(
                    isAnalyticsLoading = false,
                    analyticsSnapshot = snapshot
                )
            }
        }
    }

    fun buildQrTargetUrl(project: WebsiteProject, includeQrUtm: Boolean = true): String? {
        val base = when {
            project.customDomain.verified && project.customDomain.domain.isNotBlank() ->
                "https://${project.customDomain.domain}"
            project.publishedUrl.startsWith("https://") -> project.publishedUrl
            else -> null
        } ?: return null
        if (!includeQrUtm) return base
        val sep = if (base.contains("?")) "&" else "?"
        return "${base}${sep}utm_source=qrswift_qr&utm_medium=qr"
    }

    fun buildAllPageUrlsForBulkQr(project: WebsiteProject): List<String> {
        val base = buildQrTargetUrl(project, includeQrUtm = false)?.trimEnd('/') ?: return emptyList()
        return project.pages.mapIndexed { idx, page ->
            val path = if (idx == 0 || page.slug == "index") "" else "/${WebsiteProject.sanitizeSlug(page.slug)}.html"
            "$base$path?utm_source=qrswift_qr&utm_medium=bulk_qr"
        }
    }

    // -------------------------------------------------------------------------
    // Internal Mutation Helpers
    // -------------------------------------------------------------------------

    private fun currentPage(): WebsitePage? {
        val state = _uiState.value
        return state.activeProject?.pages?.getOrNull(state.activePageIndex)
    }

    private fun pushUndo(snapshot: WebsiteProject) {
        undoStack.addLast(snapshot)
        while (undoStack.size > MAX_UNDO_HISTORY) {
            undoStack.removeFirst()
        }
        redoStack.clear()
    }

    private fun mutateActiveProject(
        signedInUserId: String?,
        transform: (WebsiteProject) -> WebsiteProject
    ) {
        val current = _uiState.value.activeProject ?: return
        val updated = transform(current).copy(updatedAtMs = System.currentTimeMillis())
        if (updated == current) return
        pushUndo(current)
        refreshActiveProjectState(updated)
        persistQuietly(updated, signedInUserId)
    }

    private fun refreshActiveProjectState(project: WebsiteProject) {
        val compiled = WebsiteHtmlCompiler.compile(project)
        val audit = WebsiteHtmlCompiler.auditSeoAndPerformance(project)
        val safePageIdx = _uiState.value.activePageIndex.coerceIn(0, (project.pages.size - 1).coerceAtLeast(0))
        val page = project.pages.getOrNull(safePageIdx)
        val html = if (page == null || safePageIdx == 0 || page.slug == "index") {
            compiled.indexHtml
        } else {
            compiled.files["${WebsiteProject.sanitizeSlug(page.slug)}.html"] ?: compiled.indexHtml
        }
        _uiState.update {
            it.copy(
                activeProject = project,
                activePageIndex = safePageIdx,
                compiledPreviewHtml = html,
                seoAudit = audit,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
                hasClipboardSection = clipboardSection != null
            )
        }
    }

    private fun persistQuietly(project: WebsiteProject, signedInUserId: String?) {
        viewModelScope.launch {
            try {
                repository.saveAndOptionallySync(project, signedInUserId)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                // Local/cloud autosave failure is non-fatal; explicit Save/Publish surfaces errors
            }
        }
    }

    private fun snapshotOf(project: WebsiteProject, label: String): WebsiteVersionSnapshot {
        val pagesJson = JSONArray().apply { project.pages.forEach { put(it.toJson()) } }.toString()
        return WebsiteVersionSnapshot(label = label, pagesJson = pagesJson)
    }

    private fun defaultSectionForType(type: SectionType, brandName: String): WebsiteSection = when (type) {
        SectionType.HERO -> WebsiteSection(
            type = type,
            heading = "Welcome to $brandName",
            subheading = "Craft a compelling headline and call-to-action.",
            ctaLabel = "Get Started",
            ctaUrl = "#contact"
        )
        SectionType.FEATURES -> WebsiteSection(
            type = type,
            heading = "Why Choose $brandName",
            items = listOf(
                SectionItem(title = "Fast & Reliable", subtitle = "Built for mobile and desktop visitors."),
                SectionItem(title = "Direct Support", subtitle = "Connect with customers in seconds.")
            )
        )
        SectionType.PRODUCTS -> WebsiteSection(
            type = type,
            heading = "Featured Products",
            subheading = "Browse our catalog and enquire directly.",
            items = listOf(
                SectionItem(title = "Signature Item", subtitle = "Premium finish and quick dispatch.", priceOrMeta = "₹1,499"),
                SectionItem(title = "Popular Bundle", subtitle = "Best value for new customers.", priceOrMeta = "₹2,499")
            )
        )
        SectionType.GALLERY -> WebsiteSection(
            type = type,
            heading = "Photo Gallery",
            subheading = "Tap 'Add Photo' to attach images securely from your device."
        )
        SectionType.TESTIMONIALS -> WebsiteSection(
            type = type,
            heading = "Customer Reviews",
            items = listOf(
                SectionItem(title = "Aarav S.", subtitle = "Super responsive team and excellent quality.", priceOrMeta = "Verified Customer")
            )
        )
        SectionType.FAQ -> WebsiteSection(
            type = type,
            heading = "Frequently Asked Questions",
            items = listOf(
                SectionItem(title = "How quickly do you respond?", subtitle = "We typically reply within 15 minutes during business hours."),
                SectionItem(title = "Do you accept custom orders?", subtitle = "Yes — send us your details via WhatsApp or the enquiry form.")
            )
        )
        SectionType.CONTACT_FORM -> WebsiteSection(
            type = type,
            heading = "Send an Enquiry",
            subheading = "Leave your details and we will follow up promptly.",
            ctaLabel = "Send Message"
        )
        SectionType.NEWSLETTER -> WebsiteSection(
            type = type,
            heading = "Join Our Updates",
            subheading = "Get new launches and seasonal offers straight to your inbox.",
            ctaLabel = "Subscribe"
        )
        SectionType.WHATSAPP_CTA -> WebsiteSection(
            type = type,
            heading = "Chat Directly on WhatsApp",
            subheading = "Instant answers, pricing, and bookings.",
            ctaLabel = "Message on WhatsApp",
            whatsappNumber = "+919876543210"
        )
        SectionType.VIDEO_EMBED -> WebsiteSection(
            type = type,
            heading = "Watch Our Story",
            subheading = "Paste a YouTube or Vimeo embed HTTPS URL below.",
            mediaUrl = ""
        )
        SectionType.MAP_EMBED -> WebsiteSection(
            type = type,
            heading = "Visit Our Location",
            subheading = "Paste a Google Maps embed URL or directions link.",
            ctaLabel = "Open Directions",
            ctaUrl = "https://maps.google.com"
        )
        SectionType.BLOG_POSTS -> WebsiteSection(
            type = type,
            heading = "Latest Articles",
            items = listOf(
                SectionItem(title = "Getting Started Guide", subtitle = "Key tips and announcements from our team.", priceOrMeta = "3 min read")
            )
        )
        SectionType.PRICING -> WebsiteSection(
            type = type,
            heading = "Simple Plans",
            items = listOf(
                SectionItem(title = "Starter", subtitle = "Essential package for individuals.", priceOrMeta = "₹999"),
                SectionItem(title = "Pro", subtitle = "Full-featured package with priority support.", priceOrMeta = "₹2,499")
            )
        )
        SectionType.CUSTOM_HTML -> WebsiteSection(
            type = type,
            heading = "Custom HTML / CSS / JS Widget",
            subheading = "Runs securely inside a sandboxed iframe.",
            customCodeSnippet = "<div style='font-family:system-ui;padding:12px;text-align:center'><strong>Custom Sandboxed Block</strong><p>Edit this HTML/CSS/JS snippet in the visual editor.</p></div>"
        )
        SectionType.FOOTER -> WebsiteSection(
            type = type,
            heading = brandName,
            body = "© $brandName • Built with QR Swift AI Website Studio"
        )
    }

    class Factory(
        private val repository: WebsiteRepository,
        private val aiGateway: WebsiteAiGateway,
        private val hostingGateway: WebsiteHostingGateway,
        private val credentialVault: WebsiteCredentialVault,
        private val notificationEventHandler: NotificationEventHandler? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            WebsiteStudioViewModel(
                repository = repository,
                aiGateway = aiGateway,
                hostingGateway = hostingGateway,
                credentialVault = credentialVault,
                notificationEventHandler = notificationEventHandler
            ) as T
    }
}
