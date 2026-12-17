package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.website.DeploymentOutcome
import com.example.data.website.HostingProviderCredentials
import com.example.data.website.WebsiteCloudSyncGateway
import com.example.data.website.WebsiteCredentialVault
import com.example.data.website.WebsiteHostingGateway
import com.example.data.website.WebsiteRepository
import com.example.domain.website.AiWebsiteEditOutcome
import com.example.domain.website.CompiledStaticSite
import com.example.domain.website.CustomDomainConfig
import com.example.domain.website.DeploymentStatus
import com.example.domain.website.HostingProviderType
import com.example.domain.website.SectionType
import com.example.domain.website.WebsiteAiGateway
import com.example.domain.website.WebsiteAnalyticsSnapshot
import com.example.domain.website.WebsiteCategory
import com.example.domain.website.WebsiteHtmlCompiler
import com.example.domain.website.WebsitePage
import com.example.domain.website.WebsiteProject
import com.example.domain.website.WebsiteSection
import com.example.domain.website.WebsiteTemplateCatalog
import com.example.ui.theme.QrSwiftTheme
import com.example.ui.theme.ThemeCustomization
import com.example.ui.website.WebsiteStudioViewModel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream

private class FakeWebsiteAiGateway : WebsiteAiGateway {
    var generateCalls = 0
    override suspend fun generateWebsiteFromPrompt(
        userPrompt: String,
        preferredCategory: WebsiteCategory?,
        isGuestDraft: Boolean
    ): Result<WebsiteProject> {
        generateCalls++
        val cat = preferredCategory ?: WebsiteCategory.ECOMMERCE
        val base = WebsiteTemplateCatalog.createFromTemplate(cat)
        return Result.success(base.copy(name = "AI Generated Brand", slug = "ai-generated-brand", isGuestDraft = isGuestDraft))
    }

    override suspend fun applyAiAssistantCommand(
        currentProject: WebsiteProject,
        command: String
    ): Result<AiWebsiteEditOutcome> {
        val updated = currentProject.copy(
            seo = currentProject.seo.copy(
                metaTitle = "${currentProject.name} — Official Website & Store",
                metaDescription = "Explore our curated offerings, transparent pricing, and fast WhatsApp support tailored for mobile visitors."
            )
        )
        return Result.success(
            AiWebsiteEditOutcome(
                updatedProject = updated,
                assistantReply = "Optimized SEO metadata per your request.",
                changesSummary = "Updated SEO title and meta description."
            )
        )
    }
}

private class FakeWebsiteCloudGateway : WebsiteCloudSyncGateway {
    val cloudSites = linkedMapOf<String, MutableMap<String, WebsiteProject>>()

    override suspend fun syncProjectToCloud(userId: String, project: WebsiteProject): Result<Unit> {
        cloudSites.getOrPut(userId) { linkedMapOf() }[project.id] = project
        return Result.success(Unit)
    }

    override suspend fun fetchCloudProjects(userId: String): Result<List<WebsiteProject>> =
        Result.success(cloudSites[userId]?.values?.toList().orEmpty())

    override suspend fun deleteCloudProject(userId: String, siteId: String): Result<Unit> {
        cloudSites[userId]?.remove(siteId)
        return Result.success(Unit)
    }
}

private class FakeWebsiteHostingGateway(
    var shouldFailDeploy: Boolean = false
) : WebsiteHostingGateway {
    override suspend fun deploySite(
        project: WebsiteProject,
        compiled: CompiledStaticSite,
        credentials: HostingProviderCredentials,
        onProgress: (String) -> Unit
    ): Result<DeploymentOutcome> {
        onProgress("Uploading ${compiled.files.size} files…")
        if (shouldFailDeploy) {
            return Result.failure(IllegalStateException("Simulated HTTP 401 Invalid API Token"))
        }
        return Result.success(
            DeploymentOutcome(
                publishedUrl = "https://${project.slug}.pages.dev",
                remoteSiteOrProjectId = project.slug,
                logs = listOf("Verified HTTP 200 live deployment"),
                summary = "Deployed ${compiled.files.size} files"
            )
        )
    }

    override suspend fun unpublishSite(
        project: WebsiteProject,
        credentials: HostingProviderCredentials
    ): Result<String> = Result.success("Site unpublished.")

    override suspend fun configureCustomDomain(
        project: WebsiteProject,
        domain: String,
        credentials: HostingProviderCredentials
    ): Result<CustomDomainConfig> = Result.success(
        CustomDomainConfig(domain = domain, verified = false, sslActive = false, dnsInstructions = "Point CNAME to ${project.slug}.pages.dev")
    )

    override suspend fun fetchAnalyticsSnapshot(project: WebsiteProject): WebsiteAnalyticsSnapshot =
        WebsiteAnalyticsSnapshot(configured = false)
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WebsiteStudioTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var app: QrSwiftApplication
    private lateinit var testDb: AppDatabase

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        testDb = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        testDb.close()
    }

    @Test
    fun all21WebsiteTemplates_compileAndRoundTripJsonCleanly() {
        assertEquals(21, WebsiteCategory.entries.size)
        WebsiteCategory.entries.forEach { category ->
            val template = WebsiteTemplateCatalog.createFromTemplate(category)
            assertTrue("Template ${category.name} should have pages", template.pages.isNotEmpty())
            val json = template.toJsonString()
            val restored = WebsiteProject.fromJsonString(json).getOrThrow()
            assertEquals(template.id, restored.id)
            assertEquals(template.category, restored.category)
            assertEquals(template.pages.size, restored.pages.size)

            val compiled = WebsiteHtmlCompiler.compile(restored)
            assertTrue(compiled.files.containsKey("index.html"))
            assertTrue(compiled.files.containsKey("robots.txt"))
            assertTrue(compiled.files.containsKey("sitemap.xml"))
            assertTrue(compiled.files.containsKey("404.html"))
        }
    }

    @Test
    fun htmlCompiler_escapesXss_sandboxesCustomHtml_andBuildsValidZip() {
        val xssProject = WebsiteProject(
            name = "Test <script>alert(1)</script> Store",
            slug = "test-store",
            pages = listOf(
                WebsitePage(
                    slug = "index",
                    title = "Home",
                    sections = listOf(
                        WebsiteSection(
                            type = SectionType.HERO,
                            heading = "Hello <img src=x onerror=alert(1)>",
                            ctaLabel = "Click",
                            ctaUrl = "javascript:alert(1)"
                        ),
                        WebsiteSection(
                            type = SectionType.CUSTOM_HTML,
                            heading = "Custom Block",
                            customCodeSnippet = "<p>Widget</p><script>console.log('isolated')</script>"
                        )
                    )
                )
            )
        )

        val compiled = WebsiteHtmlCompiler.compile(xssProject)
        assertFalse("Raw script tag must be escaped", compiled.indexHtml.contains("<script>alert(1)</script>"))
        assertFalse("Unsafe javascript: URL must be neutralized", compiled.indexHtml.contains("href=\"javascript:"))
        assertTrue(
            "Custom HTML must be sandboxed inside iframe",
            compiled.indexHtml.contains("<iframe class=\"sandbox-frame\" sandbox=\"allow-scripts\"") &&
                compiled.indexHtml.contains("srcdoc=")
        )

        val zipBytes = WebsiteHtmlCompiler.buildZipBytes(compiled)
        val entryNames = mutableSetOf<String>()
        ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                entryNames += entry.name
                entry = zis.nextEntry
            }
        }
        assertTrue(entryNames.contains("index.html"))
        assertTrue(entryNames.contains("sitemap.xml"))
        assertTrue(entryNames.contains("robots.txt"))

        val audit = WebsiteHtmlCompiler.auditSeoAndPerformance(xssProject)
        assertTrue(audit.overallScore in 0..100)
        assertTrue(audit.checks.isNotEmpty())
    }

    @Test
    fun guestToAccountMigration_deduplicatesAndNeverDeletesLocalDrafts() = runBlocking {
        val cloud = FakeWebsiteCloudGateway()
        val repo = WebsiteRepository(testDb.websiteDraftDao(), cloud)

        val guestSite1 = WebsiteTemplateCatalog.createFromTemplate(WebsiteCategory.BUSINESS).copy(isGuestDraft = true)
        val guestSite2 = WebsiteTemplateCatalog.createFromTemplate(WebsiteCategory.RESTAURANT).copy(isGuestDraft = true)

        repo.saveLocalProject(guestSite1)
        repo.saveLocalProject(guestSite2)
        // Pre-populate guestSite2 in cloud to verify duplicate protection
        cloud.syncProjectToCloud("uid_1", guestSite2)

        assertEquals(2, repo.countPendingGuestDrafts())

        val summary = repo.migrateGuestDraftsToAccount("uid_1").getOrThrow()
        assertEquals(1, summary.migratedCount)
        assertEquals(1, summary.skippedDuplicates)
        assertEquals(2, cloud.fetchCloudProjects("uid_1").getOrThrow().size)
        // Local records still preserved
        assertNotNull(testDb.websiteDraftDao().getById(guestSite1.id))
        assertNotNull(testDb.websiteDraftDao().getById(guestSite2.id))
    }

    @Test
    fun viewModel_editorUndoRedo_hostingFailVsSuccess_andQrUrlHandoff() = runBlocking {
        val cloud = FakeWebsiteCloudGateway()
        val ai = FakeWebsiteAiGateway()
        val hosting = FakeWebsiteHostingGateway(shouldFailDeploy = true)
        val vault = WebsiteCredentialVault(app)
        vault.saveCredentials(
            HostingProviderCredentials(
                provider = HostingProviderType.CLOUDFLARE_PAGES,
                apiToken = "test_token_123",
                accountOrOwnerId = "acc_123"
            )
        )
        val repo = WebsiteRepository(testDb.websiteDraftDao(), cloud)
        val vmStore = ViewModelStore()
        val vm = ViewModelProvider(
            vmStore,
            WebsiteStudioViewModel.Factory(repo, ai, hosting, vault)
        )[WebsiteStudioViewModel::class.java]

        try {
            val starter = WebsiteTemplateCatalog.createFromTemplate(WebsiteCategory.PORTFOLIO)
            vm.openProjectInEditor(starter)
            val initialSections = vm.uiState.value.activeProject!!.pages.first().sections.size

            // Add section + undo + redo
            vm.addSection(SectionType.FAQ, signedInUserId = null)
            assertEquals(initialSections + 1, vm.uiState.value.activeProject!!.pages.first().sections.size)
            assertTrue(vm.uiState.value.canUndo)
            vm.undo(signedInUserId = null)
            assertEquals(initialSections, vm.uiState.value.activeProject!!.pages.first().sections.size)
            vm.redo(signedInUserId = null)
            assertEquals(initialSections + 1, vm.uiState.value.activeProject!!.pages.first().sections.size)

            // Unpublished site returns null QR target URL (never fakes a live URL)
            assertNull(vm.buildQrTargetUrl(vm.uiState.value.activeProject!!))

            // Failed deploy must NEVER mark PUBLISHED
            vm.publishActiveProject(signedInUserId = null)
            waitUntil { !vm.uiState.value.isDeploying }
            assertEquals(DeploymentStatus.FAILED, vm.uiState.value.activeProject!!.deploymentStatus)
            assertTrue(vm.uiState.value.activeProject!!.publishedUrl.isBlank())

            // Verified 2xx deploy marks PUBLISHED and provides real QR URL with attribution
            hosting.shouldFailDeploy = false
            vm.publishActiveProject(signedInUserId = null)
            waitUntil { !vm.uiState.value.isDeploying }
            val liveSite = vm.uiState.value.activeProject!!
            assertEquals(DeploymentStatus.PUBLISHED, liveSite.deploymentStatus)
            assertTrue(liveSite.publishedUrl.startsWith("https://"))
            val qrUrl = vm.buildQrTargetUrl(liveSite)
            assertNotNull(qrUrl)
            assertTrue(qrUrl!!.contains("utm_source=qrswift_qr"))
        } finally {
            vmStore.clear()
            Thread.sleep(50)
        }
    }

    @Test
    fun guestUser_canOpenWebsiteStudioAndCreateTemplateWithoutForcedLogin() {
        val fakeAuth = FakeAuthRepository(initialUser = null)
        val container = QrSwiftContainer(
            application = app,
            authRepositoryOverride = fakeAuth,
            websiteAiGatewayOverride = FakeWebsiteAiGateway(),
            websiteCloudGatewayOverride = FakeWebsiteCloudGateway(),
            websiteHostingGatewayOverride = FakeWebsiteHostingGateway()
        )

        composeRule.setContent {
            QrSwiftTheme {
                QrSwiftApp(
                    container = container,
                    themeCustomization = ThemeCustomization(),
                    skipBulkDuplicates = true
                )
            }
        }

        // Guest sees Website Studio card on Home and enters directly without Auth Gate
        composeRule.onNodeWithTag("home_website_studio_card").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("website_studio_screen").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("website_studio_screen").assertIsDisplayed()

        // Switch to Templates tab and create Business template -> enters Visual Editor
        composeRule.onNodeWithTag("website_tab_1").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("template_card_business").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("template_card_business").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("website_editor_screen").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("website_editor_screen").assertIsDisplayed()
    }

    private fun waitUntil(timeoutMs: Long = 5_000, predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (predicate()) return
            Thread.sleep(20)
        }
    }
}
