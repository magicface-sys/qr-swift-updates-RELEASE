package com.example.ui.browser

import android.webkit.WebView
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** UI state for one browser tab. The WebView itself is created lazily and owned by the screen. */
class BrowserTabState(val id: Long) {
    var title by mutableStateOf("New tab")
    var url by mutableStateOf("")
    var progress by mutableIntStateOf(0)
    var canGoBack by mutableStateOf(false)
    var canGoForward by mutableStateOf(false)
    var blockedCount by mutableIntStateOf(0)
    /** Set when a page could not be loaded securely (certificate error or no HTTPS available). */
    var securityNotice by mutableStateOf<String?>(null)
    /** The original http:// address when the current page was auto-upgraded to https. */
    var upgradedFrom: String? = null
    /** Address waiting to be loaded as soon as the tab's WebView exists. */
    var pendingLoad by mutableStateOf<String?>(null)
    var webView: WebView? = null

    val isBlank: Boolean get() = url.isBlank()
    val isSecure: Boolean get() = url.startsWith("https://", ignoreCase = true) && securityNotice == null
}
