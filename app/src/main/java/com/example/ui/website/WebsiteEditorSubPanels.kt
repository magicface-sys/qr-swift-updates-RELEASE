package com.example.ui.website

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Refresh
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.website.HostingProviderCredentials
import com.example.data.website.WebsiteZipExporter
import com.example.domain.website.AiAssistantAction
import com.example.domain.website.DeploymentStatus
import com.example.domain.website.HostingProviderType
import com.example.domain.website.PreviewDeviceMode
import com.example.domain.website.WebsiteProject
import com.example.ui.components.Premium3DButton
import com.example.ui.components.Premium3DButtonStyle
import com.example.ui.components.Premium3DCard
import com.example.ui.components.StatusPillBadge
import com.example.ui.components.swiftTextFieldColors
import com.example.ui.theme.QrSwiftTokens

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebsitePreviewPanel(
    html: String,
    deviceMode: PreviewDeviceMode,
    onDeviceModeChange: (PreviewDeviceMode) -> Unit
) {
    val colors = QrSwiftTokens.colors
    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("website_preview_panel")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PreviewDeviceMode.entries.forEach { mode ->
                FilterChip(
                    selected = deviceMode == mode,
                    onClick = { onDeviceModeChange(mode) },
                    label = { Text(mode.label) }
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxSize()
                .weight(1f),
            contentAlignment = Alignment.TopCenter
        ) {
            val widthCap = when (deviceMode) {
                PreviewDeviceMode.MOBILE -> 390.dp
                PreviewDeviceMode.TABLET -> 680.dp
                PreviewDeviceMode.DESKTOP -> 980.dp
            }
            Surface(
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, colors.borderStrong),
                modifier = Modifier
                    .widthIn(max = widthCap)
                    .fillMaxSize()
            ) {
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            settings.javaScriptEnabled = true
                            settings.allowFileAccess = false
                            settings.allowContentAccess = false
                            settings.domStorageEnabled = false
                            settings.loadWithOverviewMode = true
                            settings.useWideViewPort = true
                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: WebResourceRequest?
                                ): Boolean {
                                    // Keep sandboxed preview locked to local preview origin
                                    val host = request?.url?.host.orEmpty()
                                    return host != "preview.qrswift.invalid"
                                }
                            }
                            loadDataWithBaseURL(
                                "https://preview.qrswift.invalid/",
                                html,
                                "text/html",
                                "UTF-8",
                                null
                            )
                        }
                    },
                    update = { webView ->
                        webView.loadDataWithBaseURL(
                            "https://preview.qrswift.invalid/",
                            html,
                            "text/html",
                            "UTF-8",
                            null
                        )
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

@Composable
fun WebsiteAiAssistantPanel(
    uiState: WebsiteStudioUiState,
    signedInUid: String?,
    viewModel: WebsiteStudioViewModel
) {
    val colors = QrSwiftTokens.colors
    var input by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("website_ai_assistant_panel")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AiAssistantAction.entries.forEach { action ->
                FilterChip(
                    selected = false,
                    enabled = !uiState.isAiEditing,
                    onClick = { viewModel.runAiAssistantQuickAction(action, signedInUid) },
                    label = { Text(action.label) }
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(vertical = 4.dp)
        ) {
            items(uiState.aiChatMessages, key = { it.id }) { msg ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (msg.fromUser) colors.accentSoft else colors.elevatedSurface,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = if (msg.fromUser) "You" else "AI Website Assistant",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (msg.fromUser) colors.accentOnSoft else colors.accent
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = msg.text,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textPrimary
                        )
                        msg.appliedChangesSummary?.let { note ->
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = note,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.success
                            )
                        }
                    }
                }
            }
            if (uiState.isAiEditing) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text("Applying AI edits safely…", style = MaterialTheme.typography.bodySmall, color = colors.accent)
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                placeholder = { Text("Ask AI to redesign, add FAQ, change colors…") },
                singleLine = true,
                colors = swiftTextFieldColors(),
                modifier = Modifier
                    .weight(1f)
                    .testTag("website_ai_chat_input")
            )
            IconButton(
                onClick = {
                    if (input.isNotBlank()) {
                        viewModel.sendAiAssistantCommand(input, signedInUid)
                        input = ""
                    }
                },
                enabled = !uiState.isAiEditing && input.isNotBlank(),
                modifier = Modifier.testTag("website_ai_chat_send")
            ) {
                Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = "Send AI Command", tint = colors.accent)
            }
        }
    }
}

@Composable
fun WebsitePublishAndQrPanel(
    project: WebsiteProject,
    uiState: WebsiteStudioUiState,
    signedInUid: String?,
    viewModel: WebsiteStudioViewModel,
    onCreateQrForUrl: (String) -> Unit,
    onCreateBulkQrForUrls: (List<String>) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val colors = QrSwiftTokens.colors
    val context = LocalContext.current
    var showCredDialog by remember { mutableStateOf(false) }
    var domainInput by remember(project.customDomain.domain) { mutableStateOf(project.customDomain.domain) }
    var analyticsInput by remember(project.analyticsEndpointUrl) { mutableStateOf(project.analyticsEndpointUrl) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("website_publish_panel"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 28.dp)
    ) {
        // 1. Free Hosting Provider Selection
        item {
            Premium3DCard(cornerRadius = 18.dp, elevation = 5.dp, contentPadding = PaddingValues(14.dp)) {
                Text("Free Static Hosting Provider", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = colors.textPrimary)
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HostingProviderType.entries.forEach { provider ->
                        FilterChip(
                            selected = project.hostingProvider == provider,
                            onClick = { viewModel.selectHostingProvider(provider, signedInUid) },
                            label = { Text(provider.displayName) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = project.hostingProvider.freeTierSummary,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusPillBadge(
                        text = if (uiState.selectedProviderCreds.isConfigured) "Token Connected" else "Token Needed",
                        containerColor = if (uiState.selectedProviderCreds.isConfigured) colors.successSoft else colors.accentSoft,
                        contentColor = if (uiState.selectedProviderCreds.isConfigured) colors.successOnSoft else colors.accentOnSoft,
                        icon = Icons.Outlined.Key
                    )
                    TextButton(
                        onClick = { showCredDialog = true },
                        modifier = Modifier.testTag("website_configure_token_button")
                    ) {
                        Text(if (uiState.selectedProviderCreds.isConfigured) "Update Token" else "Connect Token")
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                if (uiState.isDeploying) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Text("Deploying live to ${project.hostingProvider.displayName}…", style = MaterialTheme.typography.bodySmall, color = colors.accent)
                    }
                } else {
                    Premium3DButton(
                        text = if (project.deploymentStatus == DeploymentStatus.PUBLISHED) "Republish Latest Changes" else "Publish Website Live",
                        onClick = { viewModel.publishActiveProject(signedInUid) },
                        icon = Icons.Outlined.CloudUpload,
                        style = Premium3DButtonStyle.PRIMARY,
                        testTag = "website_publish_button",
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (uiState.deploymentLogs.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    uiState.deploymentLogs.takeLast(6).forEach { logLine ->
                        Text("• $logLine", style = MaterialTheme.typography.labelSmall, color = colors.textSecondary)
                    }
                }
                if (project.publishedUrl.isNotBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = project.publishedUrl,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.accent,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = {
                            if (project.publishedUrl.startsWith("https://", ignoreCase = true)) {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(project.publishedUrl)))
                                }
                            }
                        }) {
                            Icon(Icons.Outlined.OpenInBrowser, contentDescription = "Open Live Website", tint = colors.accent)
                        }
                        TextButton(onClick = { viewModel.unpublishActiveProject(signedInUid) }) {
                            Text("Unpublish", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }

        // 2. Deep QR Swift Ecosystem Integration
        item {
            Premium3DCard(cornerRadius = 18.dp, elevation = 5.dp, contentPadding = PaddingValues(14.dp)) {
                Text("QR Swift Integration", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = colors.textPrimary)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Generate scannable QR codes for your live website or create a bulk QR pack for every page (with QR visit attribution tags).",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
                Spacer(modifier = Modifier.height(10.dp))
                val liveUrl = viewModel.buildQrTargetUrl(project)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Premium3DButton(
                        text = "Website QR",
                        onClick = {
                            if (liveUrl != null) onCreateQrForUrl(liveUrl)
                            else onShowMessage("Publish your website first so the QR code links to a live HTTPS URL.")
                        },
                        icon = Icons.Outlined.QrCode2,
                        style = Premium3DButtonStyle.PRIMARY,
                        testTag = "website_generate_qr_button",
                        modifier = Modifier.weight(1f)
                    )
                    Premium3DButton(
                        text = "Bulk Page QRs",
                        onClick = {
                            val urls = viewModel.buildAllPageUrlsForBulkQr(project)
                            if (urls.isNotEmpty()) onCreateBulkQrForUrls(urls)
                            else onShowMessage("Publish your website first to generate Bulk QR codes for all pages.")
                        },
                        icon = Icons.Outlined.GridView,
                        style = Premium3DButtonStyle.SECONDARY,
                        testTag = "website_bulk_qr_button",
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Premium3DButton(
                    text = "Download / Share Static ZIP Source",
                    onClick = {
                        WebsiteZipExporter.shareZipArchive(context, project)
                            .onSuccess(onShowMessage)
                            .onFailure { onShowMessage(it.message ?: "ZIP export failed") }
                    },
                    icon = Icons.Outlined.FolderZip,
                    style = Premium3DButtonStyle.SECONDARY,
                    testTag = "website_export_zip_button",
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // 3. Custom Domain & Privacy Analytics Worker
        item {
            Premium3DCard(cornerRadius = 18.dp, elevation = 4.dp, contentPadding = PaddingValues(14.dp)) {
                Text("Custom Domain & SSL", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = colors.textPrimary)
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = domainInput,
                    onValueChange = { domainInput = it },
                    placeholder = { Text("www.yourbrand.com") },
                    singleLine = true,
                    colors = swiftTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                TextButton(onClick = { viewModel.configureCustomDomain(domainInput, signedInUid) }) {
                    Text("Configure Custom Domain & DNS")
                }
                if (project.customDomain.dnsInstructions.isNotBlank()) {
                    Text(
                        text = project.customDomain.dnsInstructions,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text("Privacy-First Analytics Worker URL (Optional)", style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
                Spacer(modifier = Modifier.height(4.dp))
                OutlinedTextField(
                    value = analyticsInput,
                    onValueChange = { analyticsInput = it },
                    placeholder = { Text("https://your-worker.workers.dev") },
                    singleLine = true,
                    colors = swiftTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
                TextButton(onClick = {
                    viewModel.updateAnalyticsEndpoint(analyticsInput, signedInUid)
                    onShowMessage("Saved analytics endpoint. Open SEO & Stats to sync real metrics.")
                }) { Text("Save Analytics Endpoint") }
            }
        }
    }

    if (showCredDialog) {
        HostingCredentialsDialog(
            initial = uiState.selectedProviderCreds,
            onDismiss = { showCredDialog = false },
            onSave = {
                viewModel.saveProviderCredentials(it)
                showCredDialog = false
            },
            onClear = {
                viewModel.clearProviderCredentials(project.hostingProvider)
                showCredDialog = false
            }
        )
    }
}

@Composable
private fun HostingCredentialsDialog(
    initial: HostingProviderCredentials,
    onDismiss: () -> Unit,
    onSave: (HostingProviderCredentials) -> Unit,
    onClear: () -> Unit
) {
    var apiToken by remember(initial) { mutableStateOf(initial.apiToken) }
    var accountId by remember(initial) { mutableStateOf(initial.accountOrOwnerId) }
    var repoOrSite by remember(initial) { mutableStateOf(initial.targetRepoOrSiteId) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Connect ${initial.provider.displayName}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Tokens are encrypted on-device with Android Keystore AES-256-GCM and never uploaded to Firestore.",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = apiToken,
                    onValueChange = { apiToken = it },
                    label = { Text("API Token") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (initial.provider == HostingProviderType.CLOUDFLARE_PAGES || initial.provider == HostingProviderType.GITHUB_PAGES) {
                    OutlinedTextField(
                        value = accountId,
                        onValueChange = { accountId = it },
                        label = {
                            Text(
                                if (initial.provider == HostingProviderType.CLOUDFLARE_PAGES) "Cloudflare Account ID"
                                else "GitHub Username"
                            )
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (initial.provider == HostingProviderType.GITHUB_PAGES || initial.provider == HostingProviderType.NETLIFY) {
                    OutlinedTextField(
                        value = repoOrSite,
                        onValueChange = { repoOrSite = it },
                        label = {
                            Text(
                                if (initial.provider == HostingProviderType.GITHUB_PAGES) "Repository Name (optional)"
                                else "Existing Site ID (optional)"
                            )
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(
                        HostingProviderCredentials(
                            provider = initial.provider,
                            apiToken = apiToken.trim(),
                            accountOrOwnerId = accountId.trim(),
                            targetRepoOrSiteId = repoOrSite.trim()
                        )
                    )
                }
            ) { Text("Save Encrypted") }
        },
        dismissButton = {
            Row {
                if (initial.isConfigured) {
                    TextButton(onClick = onClear) { Text("Clear", color = MaterialTheme.colorScheme.error) }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}

@Composable
fun WebsiteSeoAndAnalyticsPanel(
    project: WebsiteProject,
    uiState: WebsiteStudioUiState,
    signedInUid: String?,
    viewModel: WebsiteStudioViewModel
) {
    val colors = QrSwiftTokens.colors
    val audit = uiState.seoAudit
    var metaTitle by remember(project.id, project.seo.metaTitle) { mutableStateOf(project.seo.metaTitle) }
    var metaDesc by remember(project.id, project.seo.metaDescription) { mutableStateOf(project.seo.metaDescription) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("website_seo_analytics_panel"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 28.dp)
    ) {
        if (audit != null) {
            item {
                Premium3DCard(cornerRadius = 18.dp, elevation = 5.dp, contentPadding = PaddingValues(14.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("SEO & Performance Score", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = colors.textPrimary)
                        StatusPillBadge(
                            text = "${audit.overallScore}/100",
                            containerColor = if (audit.overallScore >= 80) colors.successSoft else colors.accentSoft,
                            contentColor = if (audit.overallScore >= 80) colors.successOnSoft else colors.accentOnSoft
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "SEO ${audit.seoScore}% • Accessibility ${audit.accessibilityScore}% • Performance ${audit.performanceScore}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.textSecondary
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    audit.checks.forEach { check ->
                        Row(
                            modifier = Modifier.padding(vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (check.passed) Icons.Outlined.CheckCircle else Icons.Outlined.ErrorOutline,
                                contentDescription = null,
                                tint = if (check.passed) colors.success else MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(16.dp)
                            )
                            Column {
                                Text(check.title, style = MaterialTheme.typography.labelMedium, color = colors.textPrimary)
                                Text(check.recommendation, style = MaterialTheme.typography.labelSmall, color = colors.textSecondary)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Premium3DButton(
                        text = "Auto-Optimize SEO with AI",
                        onClick = { viewModel.runAiAssistantQuickAction(AiAssistantAction.SEO_BOOST, signedInUid) },
                        icon = Icons.Outlined.AutoAwesome,
                        style = Premium3DButtonStyle.SECONDARY,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        item {
            Premium3DCard(cornerRadius = 18.dp, elevation = 4.dp, contentPadding = PaddingValues(14.dp)) {
                Text("Meta Tags & Open Graph", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = colors.textPrimary)
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = metaTitle,
                    onValueChange = { metaTitle = it },
                    label = { Text("SEO Title") },
                    singleLine = true,
                    colors = swiftTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = metaDesc,
                    onValueChange = { metaDesc = it },
                    label = { Text("Meta Description") },
                    minLines = 2,
                    colors = swiftTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
                TextButton(onClick = {
                    viewModel.updateSeo(project.seo.copy(metaTitle = metaTitle.trim(), metaDescription = metaDesc.trim()), signedInUid)
                }) { Text("Save SEO Metadata") }
            }
        }

        item {
            val stats = uiState.analyticsSnapshot
            Premium3DCard(cornerRadius = 18.dp, elevation = 4.dp, contentPadding = PaddingValues(14.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Privacy-First Website Analytics", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = colors.textPrimary)
                    IconButton(onClick = { viewModel.refreshAnalytics() }) {
                        Icon(Icons.Outlined.Refresh, contentDescription = "Refresh Analytics", tint = colors.accent)
                    }
                }
                if (uiState.isAnalyticsLoading) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                } else if (!stats.configured) {
                    Text(stats.statusNote, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                } else {
                    Text(
                        text = "Visitors: ${stats.totalVisitors} • Page Views: ${stats.totalPageViews} • QR Code Visits: ${stats.qrCodeVisits}",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = colors.accent
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    stats.topPages.forEach { (path, views) ->
                        Text("• $path — $views view(s)", style = MaterialTheme.typography.bodySmall, color = colors.textPrimary)
                    }
                }
            }
        }
    }
}
