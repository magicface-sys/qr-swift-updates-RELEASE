package com.example.ui.browser

import android.content.Intent
import android.net.Uri
import android.view.View
import android.webkit.WebChromeClient
import android.webkit.WebStorage
import android.webkit.CookieManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.Tab
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.browser.BrowserPreferences
import com.example.domain.browser.BrowserEntry
import com.example.domain.browser.BrowserSettings
import com.example.domain.browser.FoundCode
import com.example.domain.browser.HttpsUpgrader
import com.example.domain.browser.PageData
import com.example.domain.browser.ProductCodeExtractor
import com.example.domain.browser.SearchEngine
import com.example.domain.browser.UrlResolver
import com.example.ui.theme.QrSwiftTokens
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.json.JSONTokener

private enum class BrowserPanel { NONE, TABS, BOOKMARKS, HISTORY, CODES, ENGINE }

private const val PAGE_DATA_JS = """(function(){var r={jsonld:[],props:[],text:''};
document.querySelectorAll('script[type="application/ld+json"]').forEach(function(s){r.jsonld.push((s.textContent||'').slice(0,100000));});
document.querySelectorAll('[itemprop]').forEach(function(e){var p=e.getAttribute('itemprop');if(/^(gtin|gtin8|gtin12|gtin13|gtin14|sku|mpn|isbn)${'$'}/i.test(p)){r.props.push([p,e.getAttribute('content')||e.textContent||'']);}});
r.text=(document.body?document.body.innerText:'').slice(0,200000);
return JSON.stringify(r);})()"""

private fun parsePageData(raw: String?): PageData {
    if (raw.isNullOrBlank() || raw == "null") return PageData()
    return runCatching {
        val json = JSONTokener(raw).nextValue() as? String ?: return PageData()
        val o = JSONObject(json)
        val ld = o.optJSONArray("jsonld")
        val props = o.optJSONArray("props")
        PageData(
            jsonLd = (0 until (ld?.length() ?: 0)).map { ld!!.optString(it) },
            props = (0 until (props?.length() ?: 0)).mapNotNull { i ->
                val pair = props!!.optJSONArray(i) ?: return@mapNotNull null
                pair.optString(0) to pair.optString(1)
            },
            text = o.optString("text")
        )
    }.getOrDefault(PageData())
}

private val QUICK_LINKS = listOf(
    "Wikipedia" to "https://www.wikipedia.org",
    "YouTube" to "https://m.youtube.com",
    "DuckDuckGo" to "https://duckduckgo.com",
    "Open Food Facts" to "https://world.openfoodfacts.org",
    "GS1 Barcode Lookup" to "https://www.gs1.org/services/verified-by-gs1",
    "Internet Archive" to "https://archive.org"
)

/** Switz in-app browser: tabs, ad blocker, HTTPS protection, media playback and EAN/SKU finder. */
@Composable
fun BrowserScreen(
    preferences: BrowserPreferences,
    onBack: () -> Unit,
    onCaptureProduct: () -> Unit,
    onCreateQrForUrl: (String) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = QrSwiftTokens.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val settings by preferences.settings.collectAsStateWithLifecycle(initialValue = BrowserSettings())
    val bookmarks by preferences.bookmarks.collectAsStateWithLifecycle(initialValue = emptyList())
    val history by preferences.history.collectAsStateWithLifecycle(initialValue = emptyList())

    var nextTabId by remember { mutableLongStateOf(2L) }
    val tabs = remember { mutableStateListOf(BrowserTabState(1L)) }
    var activeId by remember { mutableLongStateOf(1L) }
    val active = tabs.firstOrNull { it.id == activeId } ?: tabs.first()

    var panel by remember { mutableStateOf(BrowserPanel.NONE) }
    var menuOpen by remember { mutableStateOf(false) }
    var findOpen by remember { mutableStateOf(false) }
    var findQuery by remember { mutableStateOf("") }
    var findCount by remember { mutableStateOf("") }
    var codes by remember { mutableStateOf<List<FoundCode>>(emptyList()) }
    var scanning by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var urlField by remember { mutableStateOf(TextFieldValue("")) }

    val customView = remember { mutableStateOf<View?>(null) }
    val customCallback = remember { arrayOfNulls<WebChromeClient.CustomViewCallback>(1) }

    val runtime = remember {
        BrowserRuntime(
            settings = BrowserSettings(),
            onVisited = { entry -> scope.launch { preferences.addHistory(entry) } },
            onCustomView = { view, callback ->
                customView.value = view
                customCallback[0] = callback
            },
            onMessage = onShowMessage
        )
    }
    SideEffect { runtime.settings = settings }

    LaunchedEffect(active.id, active.url, editing) {
        if (!editing) urlField = TextFieldValue(active.url)
    }

    // Pause media/JS timers while the app is in the background; clean up WebViews on exit.
    val lifecycle = (context as? LifecycleOwner)?.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> tabs.forEach { it.webView?.onPause() }
                Lifecycle.Event.ON_RESUME -> tabs.forEach { it.webView?.onResume() }
                else -> Unit
            }
        }
        lifecycle?.addObserver(observer)
        onDispose {
            lifecycle?.removeObserver(observer)
            tabs.forEach { tab ->
                tab.webView?.apply {
                    stopLoading()
                    (parent as? android.view.ViewGroup)?.removeView(this)
                    destroy()
                }
                tab.webView = null
            }
        }
    }

    fun navigate(tab: BrowserTabState, input: String) {
        val resolved = UrlResolver.resolve(input, settings.searchEngine) ?: return
        val target = HttpsUpgrader.upgrade(resolved)
        tab.upgradedFrom = if (target != resolved) resolved else null
        tab.url = target
        if (HttpsUpgrader.isInsecure(target)) {
            tab.securityNotice = "Blocked an insecure (HTTP) page. This site does not offer HTTPS."
            return
        }
        tab.securityNotice = null
        tab.pendingLoad = target
    }

    fun newTab(url: String? = null) {
        val tab = BrowserTabState(nextTabId++)
        tabs.add(tab)
        activeId = tab.id
        if (url != null) navigate(tab, url)
    }

    fun closeTab(tab: BrowserTabState) {
        tab.webView?.apply {
            stopLoading()
            (parent as? android.view.ViewGroup)?.removeView(this)
            destroy()
        }
        tab.webView = null
        val index = tabs.indexOf(tab)
        tabs.remove(tab)
        if (tabs.isEmpty()) {
            val fresh = BrowserTabState(nextTabId++)
            tabs.add(fresh)
            activeId = fresh.id
        } else if (tab.id == activeId) {
            activeId = tabs[(index - 1).coerceAtLeast(0)].id
        }
    }

    fun saveSettings(updated: BrowserSettings) {
        scope.launch { preferences.saveSettings(updated) }
        runtime.settings = updated
        tabs.forEach { t -> t.webView?.let { applyBrowserSettings(it, updated) } }
    }

    fun findCodesOnPage() {
        val wv = active.webView
        if (active.isBlank || wv == null) {
            onShowMessage("Open a product page first, then tap Find EAN / SKU.")
            return
        }
        scanning = true
        wv.evaluateJavascript(PAGE_DATA_JS) { raw ->
            scanning = false
            codes = ProductCodeExtractor.extract(parsePageData(raw))
            panel = BrowserPanel.CODES
        }
    }

    fun clearBrowsingData() {
        scope.launch { preferences.clearHistory() }
        tabs.forEach { t ->
            t.webView?.apply { clearCache(true); clearHistory(); clearFormData() }
        }
        CookieManager.getInstance().removeAllCookies(null)
        WebStorage.getInstance().deleteAllData()
        onShowMessage("Browsing data cleared.")
    }

    val isBookmarked = bookmarks.any { it.url == active.url }

    BackHandler {
        when {
            customView.value != null -> customCallback[0]?.onCustomViewHidden()
            findOpen -> {
                findOpen = false
                active.webView?.clearMatches()
            }
            !active.isBlank && active.canGoBack -> active.webView?.goBack()
            !active.isBlank -> {
                active.webView?.stopLoading()
                active.url = ""
                active.securityNotice = null
            }
            else -> onBack()
        }
    }

    Box(modifier = modifier.fillMaxSize().testTag("browser_screen")) {
        Column(modifier = Modifier.fillMaxSize().background(colors.canvasBackground)) {
            // ---- Address bar ----
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("browser_close")) {
                    Icon(Icons.Outlined.Close, contentDescription = "Close browser", tint = colors.textPrimary)
                }
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = colors.inputBackground,
                    border = androidx.compose.foundation.BorderStroke(1.dp, colors.border),
                    modifier = Modifier.weight(1f).height(44.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (active.isBlank) Icons.Outlined.Search
                            else if (active.isSecure) Icons.Outlined.Lock else Icons.Outlined.LockOpen,
                            contentDescription = if (active.isSecure) "Secure connection" else "Not secure",
                            tint = if (!active.isBlank && !active.isSecure) colors.destructive else colors.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        BasicTextField(
                            value = urlField,
                            onValueChange = { urlField = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.textPrimary),
                            cursorBrush = SolidColor(colors.accent),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                            keyboardActions = KeyboardActions(onGo = {
                                editing = false
                                navigate(active, urlField.text)
                            }),
                            decorationBox = { inner ->
                                Box(contentAlignment = Alignment.CenterStart) {
                                    if (urlField.text.isEmpty()) {
                                        Text(
                                            "Search or type address",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = colors.placeholder
                                        )
                                    }
                                    inner()
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .onFocusChanged {
                                    editing = it.isFocused
                                    if (it.isFocused) {
                                        urlField = urlField.copy(selection = TextRange(0, urlField.text.length))
                                    }
                                }
                                .testTag("browser_url_field")
                        )
                        if (!active.isBlank) {
                            IconButton(
                                onClick = {
                                    if (active.progress in 1..99) active.webView?.stopLoading() else active.webView?.reload()
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    if (active.progress in 1..99) Icons.Outlined.Close else Icons.Outlined.Refresh,
                                    contentDescription = "Reload",
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
                if (settings.adBlockEnabled) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(start = 4.dp)) {
                        Icon(
                            Icons.Outlined.Shield,
                            contentDescription = "Ad blocker on, ${active.blockedCount} blocked",
                            tint = colors.accent,
                            modifier = Modifier.size(22.dp).testTag("browser_shield")
                        )
                    }
                    if (active.blockedCount > 0) {
                        Text(
                            "${active.blockedCount}",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.accent,
                            modifier = Modifier.padding(start = 2.dp)
                        )
                    }
                }
            }
            if (active.progress in 1..99 && !active.isBlank) {
                LinearProgressIndicator(
                    progress = { active.progress / 100f },
                    modifier = Modifier.fillMaxWidth().height(2.dp),
                    color = colors.accent
                )
            }

            // ---- Find in page ----
            if (findOpen) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BasicTextField(
                        value = findQuery,
                        onValueChange = {
                            findQuery = it
                            active.webView?.findAllAsync(it)
                        },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.textPrimary),
                        cursorBrush = SolidColor(colors.accent),
                        modifier = Modifier
                            .weight(1f)
                            .border(1.dp, colors.border, RoundedCornerShape(10.dp))
                            .padding(10.dp)
                            .testTag("browser_find_field")
                    )
                    Text(findCount, style = MaterialTheme.typography.labelMedium, color = colors.textSecondary,
                        modifier = Modifier.padding(horizontal = 8.dp))
                    TextButton(onClick = { active.webView?.findNext(false) }) { Text("Prev") }
                    TextButton(onClick = { active.webView?.findNext(true) }) { Text("Next") }
                    IconButton(onClick = { findOpen = false; active.webView?.clearMatches() }) {
                        Icon(Icons.Outlined.Close, contentDescription = "Close find", tint = colors.textPrimary)
                    }
                }
            }

            // ---- Content ----
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                if (active.isBlank) {
                    StartPage(
                        bookmarks = bookmarks,
                        engine = settings.searchEngine,
                        blockedInfo = settings.adBlockEnabled,
                        onOpen = { navigate(active, it) },
                        onCapture = onCaptureProduct
                    )
                } else {
                    androidx.compose.runtime.key(active.id) {
                        AndroidView(
                            factory = { ctx ->
                                active.webView ?: createBrowserWebView(ctx, active, runtime)
                            },
                            update = { wv ->
                                active.pendingLoad?.let { target ->
                                    active.pendingLoad = null
                                    wv.loadUrl(target)
                                }
                                wv.setFindListener { index, count, _ ->
                                    findCount = if (count == 0) "0" else "${index + 1}/$count"
                                }
                            },
                            modifier = Modifier.fillMaxSize().testTag("browser_webview")
                        )
                    }
                    active.securityNotice?.let { notice ->
                        SecurityNotice(
                            message = notice,
                            onGoBack = {
                                active.securityNotice = null
                                if (active.canGoBack) active.webView?.goBack() else active.url = ""
                            },
                            onOpenExternally = {
                                val target = active.upgradedFrom ?: active.url
                                runCatching {
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse(target)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                }
                            }
                        )
                    }
                }
                if (scanning) {
                    Text(
                        "Scanning page for EAN / SKU…",
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.textPrimary,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 8.dp)
                            .background(colors.primarySurface, RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            // ---- Bottom toolbar ----
            Surface(color = colors.primarySurface, tonalElevation = 2.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceAround,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { active.webView?.goBack() }, enabled = active.canGoBack && !active.isBlank) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", tint = colors.textPrimary)
                    }
                    IconButton(onClick = { active.webView?.goForward() }, enabled = active.canGoForward && !active.isBlank) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowForward, contentDescription = "Forward", tint = colors.textPrimary)
                    }
                    IconButton(onClick = {
                        active.webView?.stopLoading()
                        active.url = ""
                        active.securityNotice = null
                    }) {
                        Icon(Icons.Outlined.Home, contentDescription = "Start page", tint = colors.textPrimary)
                    }
                    IconButton(onClick = { panel = BrowserPanel.TABS }, modifier = Modifier.testTag("browser_tabs_button")) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Outlined.Tab, contentDescription = "Tabs", tint = colors.textPrimary)
                            Text(
                                "${tabs.size}",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = colors.accent
                            )
                        }
                    }
                    Box {
                        IconButton(onClick = { menuOpen = true }, modifier = Modifier.testTag("browser_menu_button")) {
                            Icon(Icons.Outlined.MoreVert, contentDescription = "Menu", tint = colors.textPrimary)
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            MenuRow("New tab", Icons.Outlined.Add, "browser_menu_new_tab") { menuOpen = false; newTab() }
                            MenuRow("Find EAN / SKU on this page", Icons.Outlined.Search, "browser_menu_find_codes") {
                                menuOpen = false; findCodesOnPage()
                            }
                            MenuRow("Capture product photo", Icons.Outlined.CameraAlt, "browser_menu_capture") {
                                menuOpen = false; onCaptureProduct()
                            }
                            MenuRow(
                                if (isBookmarked) "Remove bookmark" else "Bookmark this page",
                                if (isBookmarked) Icons.Outlined.Star else Icons.Outlined.StarBorder,
                                "browser_menu_bookmark"
                            ) {
                                menuOpen = false
                                if (!active.isBlank) scope.launch {
                                    val added = preferences.toggleBookmark(BrowserEntry(active.url, active.title, System.currentTimeMillis()))
                                    onShowMessage(if (added) "Bookmark added" else "Bookmark removed")
                                }
                            }
                            MenuRow("Bookmarks", Icons.Outlined.Bookmarks, "browser_menu_bookmarks") { menuOpen = false; panel = BrowserPanel.BOOKMARKS }
                            MenuRow("History", Icons.Outlined.History, "browser_menu_history") { menuOpen = false; panel = BrowserPanel.HISTORY }
                            MenuRow("Find in page", Icons.Outlined.Search, "browser_menu_find") {
                                menuOpen = false; findOpen = true
                            }
                            MenuRow(
                                "Ad blocker: " + if (settings.adBlockEnabled) "On" else "Off",
                                Icons.Outlined.Shield, "browser_menu_adblock"
                            ) {
                                menuOpen = false
                                saveSettings(settings.copy(adBlockEnabled = !settings.adBlockEnabled))
                                active.webView?.reload()
                            }
                            MenuRow(
                                "Desktop site: " + if (settings.desktopSite) "On" else "Off",
                                Icons.Outlined.Public, "browser_menu_desktop"
                            ) {
                                menuOpen = false
                                saveSettings(settings.copy(desktopSite = !settings.desktopSite))
                                active.webView?.reload()
                            }
                            MenuRow("Search engine: ${settings.searchEngine.displayName}", Icons.Outlined.Search, "browser_menu_engine") {
                                menuOpen = false; panel = BrowserPanel.ENGINE
                            }
                            MenuRow("Create QR for this page", Icons.Outlined.QrCode2, "browser_menu_qr") {
                                menuOpen = false
                                if (!active.isBlank) onCreateQrForUrl(active.url)
                            }
                            MenuRow("Share page", Icons.Outlined.Share, "browser_menu_share") {
                                menuOpen = false
                                if (!active.isBlank) {
                                    val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                                        .putExtra(Intent.EXTRA_TEXT, active.url)
                                    runCatching { context.startActivity(Intent.createChooser(send, "Share page").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                                }
                            }
                            MenuRow("Clear browsing data", Icons.Outlined.Delete, "browser_menu_clear") {
                                menuOpen = false; clearBrowsingData()
                            }
                        }
                    }
                }
            }
        }

        // Fullscreen video overlay
        customView.value?.let { view ->
            AndroidView(
                factory = {
                    (view.parent as? android.view.ViewGroup)?.removeView(view)
                    view
                },
                modifier = Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black)
            )
        }
    }

    // ---- Panels ----
    when (panel) {
        BrowserPanel.NONE -> Unit
        BrowserPanel.TABS -> AlertDialog(
            onDismissRequest = { panel = BrowserPanel.NONE },
            title = { Text("Tabs (${tabs.size})") },
            text = {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(tabs.toList(), key = { it.id }) { tab ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { activeId = tab.id; panel = BrowserPanel.NONE }
                                .background(
                                    if (tab.id == activeId) colors.accentSoft else colors.secondarySurface,
                                    RoundedCornerShape(12.dp)
                                )
                                .padding(start = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    if (tab.isBlank) "New tab" else tab.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    tab.url.ifBlank { "Start page" },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = { closeTab(tab) }) {
                                Icon(Icons.Outlined.Close, contentDescription = "Close tab")
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { panel = BrowserPanel.NONE; newTab() }) { Text("New tab") } },
            dismissButton = { TextButton(onClick = { panel = BrowserPanel.NONE }) { Text("Done") } }
        )
        BrowserPanel.BOOKMARKS -> EntryListDialog(
            title = "Bookmarks",
            empty = "No bookmarks yet. Use the menu > Bookmark this page.",
            entries = bookmarks,
            onOpen = { panel = BrowserPanel.NONE; navigate(active, it.url) },
            onRemove = { entry -> scope.launch { preferences.toggleBookmark(entry) } },
            onDismiss = { panel = BrowserPanel.NONE }
        )
        BrowserPanel.HISTORY -> EntryListDialog(
            title = "History",
            empty = "No browsing history.",
            entries = history,
            onOpen = { panel = BrowserPanel.NONE; navigate(active, it.url) },
            onRemove = { entry -> scope.launch { preferences.removeHistory(entry.url) } },
            onDismiss = { panel = BrowserPanel.NONE },
            clearLabel = "Clear all",
            onClear = { scope.launch { preferences.clearHistory() } }
        )
        BrowserPanel.ENGINE -> AlertDialog(
            onDismissRequest = { panel = BrowserPanel.NONE },
            title = { Text("Search engine") },
            text = {
                Column {
                    SearchEngine.entries.forEach { engine ->
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable {
                                saveSettings(settings.copy(searchEngine = engine)); panel = BrowserPanel.NONE
                            }.padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                engine.displayName,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontWeight = if (engine == settings.searchEngine) FontWeight.Bold else FontWeight.Normal
                                )
                            )
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { panel = BrowserPanel.NONE }) { Text("Close") } }
        )
        BrowserPanel.CODES -> AlertDialog(
            onDismissRequest = { panel = BrowserPanel.NONE },
            title = { Text("EAN / SKU finder") },
            text = {
                if (codes.isEmpty()) {
                    Text(
                        "No EAN, UPC, GTIN or SKU was found on this page. Open a product page, or capture a photo of the product.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(codes, key = { "${it.kind}:${it.value}" }) { code ->
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .background(colors.secondarySurface, RoundedCornerShape(12.dp))
                                    .padding(12.dp)
                            ) {
                                Text(code.kind.label, style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
                                Text(code.value, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(onClick = {
                                        val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                        cm.setPrimaryClip(android.content.ClipData.newPlainText(code.kind.label, code.value))
                                        onShowMessage("${code.kind.label} copied")
                                    }) {
                                        Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Copy")
                                    }
                                    OutlinedButton(onClick = {
                                        panel = BrowserPanel.NONE
                                        newTab(if (code.isBarcode) "${code.value} product" else "${code.value}")
                                    }) { Text("Search") }
                                    OutlinedButton(onClick = { panel = BrowserPanel.NONE; onCreateQrForUrl(code.value) }) { Text("QR") }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { panel = BrowserPanel.NONE }) { Text("Done") } },
            dismissButton = {
                TextButton(onClick = { panel = BrowserPanel.NONE; onCaptureProduct() }) { Text("Capture photo") }
            }
        )
    }
}

@Composable
private fun MenuRow(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tag: String,
    onClick: () -> Unit
) {
    DropdownMenuItem(
        text = { Text(label) },
        leadingIcon = { Icon(icon, contentDescription = null) },
        onClick = onClick,
        modifier = Modifier.testTag(tag)
    )
}

@Composable
private fun EntryListDialog(
    title: String,
    empty: String,
    entries: List<BrowserEntry>,
    onOpen: (BrowserEntry) -> Unit,
    onRemove: (BrowserEntry) -> Unit,
    onDismiss: () -> Unit,
    clearLabel: String? = null,
    onClear: (() -> Unit)? = null
) {
    val colors = QrSwiftTokens.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            if (entries.isEmpty()) {
                Text(empty, style = MaterialTheme.typography.bodyMedium)
            } else {
                LazyColumn {
                    items(entries, key = { it.url }) { entry ->
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable { onOpen(entry) }.padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    entry.title.ifBlank { entry.url },
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    entry.url,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = { onRemove(entry) }) {
                                Icon(Icons.Outlined.Close, contentDescription = "Remove")
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
        dismissButton = if (clearLabel != null && onClear != null && entries.isNotEmpty()) {
            { TextButton(onClick = onClear) { Text(clearLabel) } }
        } else null
    )
}

@Composable
private fun SecurityNotice(
    message: String,
    onGoBack: () -> Unit,
    onOpenExternally: () -> Unit
) {
    val colors = QrSwiftTokens.colors
    Box(
        modifier = Modifier.fillMaxSize().background(colors.canvasBackground).padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.testTag("browser_security_notice")) {
            Icon(Icons.Outlined.LockOpen, contentDescription = null, tint = colors.destructive, modifier = Modifier.size(40.dp))
            Spacer(Modifier.height(12.dp))
            Text("Connection blocked", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
            Spacer(Modifier.height(6.dp))
            Text(message, style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onGoBack) { Text("Go back") }
                TextButton(onClick = onOpenExternally) { Text("Open in another browser") }
            }
        }
    }
}

@Composable
private fun StartPage(
    bookmarks: List<BrowserEntry>,
    engine: SearchEngine,
    blockedInfo: Boolean,
    onOpen: (String) -> Unit,
    onCapture: () -> Unit
) {
    val colors = QrSwiftTokens.colors
    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("browser_start_page"),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text("Switz Browser", style = MaterialTheme.typography.headlineSmall, color = colors.textPrimary)
            Text(
                "Private search with ${engine.displayName}. HTTPS protection is always on" +
                    if (blockedInfo) ", and the ad blocker is active." else ".",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary
            )
            Spacer(Modifier.height(6.dp))
            OutlinedButton(onClick = onCapture, modifier = Modifier.testTag("browser_start_capture")) {
                Icon(Icons.Outlined.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Capture a product photo")
            }
        }
        if (bookmarks.isNotEmpty()) {
            item { Text("Bookmarks", style = MaterialTheme.typography.titleSmall, color = colors.textPrimary) }
            items(bookmarks.take(6), key = { "b:" + it.url }) { b -> LinkRow(b.title.ifBlank { b.url }, b.url, onOpen) }
        }
        item { Text("Quick links", style = MaterialTheme.typography.titleSmall, color = colors.textPrimary) }
        items(QUICK_LINKS, key = { it.second }) { (name, url) -> LinkRow(name, url, onOpen) }
    }
}

@Composable
private fun LinkRow(title: String, url: String, onOpen: (String) -> Unit) {
    val colors = QrSwiftTokens.colors
    Column(
        Modifier
            .fillMaxWidth()
            .clickable { onOpen(url) }
            .background(colors.secondarySurface, RoundedCornerShape(12.dp))
            .padding(12.dp)
    ) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(url, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
