package com.example.ui.browser

import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.os.Build
import android.os.Environment
import android.view.View
import android.webkit.CookieManager
import android.webkit.DownloadListener
import android.webkit.SslErrorHandler
import android.webkit.URLUtil
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.example.domain.browser.AdBlocker
import com.example.domain.browser.BrowserEntry
import com.example.domain.browser.BrowserSettings
import com.example.domain.browser.HttpsUpgrader
import java.io.ByteArrayInputStream

/** Mutable bridge between the Compose screen and the WebView callbacks (which outlive recompositions). */
class BrowserRuntime(
    var settings: BrowserSettings,
    val onVisited: (BrowserEntry) -> Unit,
    val onCustomView: (View?, WebChromeClient.CustomViewCallback?) -> Unit,
    val onMessage: (String) -> Unit
)

internal const val DESKTOP_UA =
    "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"

@SuppressLint("SetJavaScriptEnabled")
internal fun createBrowserWebView(context: Context, tab: BrowserTabState, runtime: BrowserRuntime): WebView {
    val webView = WebView(context)
    val defaultUa = webView.settings.userAgentString
    webView.tag = defaultUa
    webView.settings.apply {
        javaScriptEnabled = true
        domStorageEnabled = true
        allowFileAccess = false
        allowContentAccess = false
        setGeolocationEnabled(false)
        mediaPlaybackRequiresUserGesture = true
        javaScriptCanOpenWindowsAutomatically = false
        setSupportMultipleWindows(false)
        setSupportZoom(true)
        builtInZoomControls = true
        displayZoomControls = false
        // Cleartext is blocked app-wide; also never allow https pages to pull in http content.
        mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        if (Build.VERSION.SDK_INT >= 26) safeBrowsingEnabled = true
    }
    applyBrowserSettings(webView, runtime.settings)

    webView.webViewClient = object : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            val uri = request.url
            val scheme = uri.scheme?.lowercase()
            return when (scheme) {
                "https" -> false
                "http" -> {
                    val upgraded = HttpsUpgrader.upgrade(uri.toString())
                    if (upgraded != uri.toString()) {
                        tab.upgradedFrom = uri.toString()
                        view.loadUrl(upgraded)
                        true
                    } else {
                        tab.securityNotice = "Blocked an insecure (HTTP) page. This site does not offer HTTPS."
                        true
                    }
                }
                "mailto", "tel", "sms" -> {
                    runCatching {
                        view.context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                    true
                }
                else -> true // intent:, file:, javascript: and other schemes are never followed
            }
        }

        override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
            if (!runtime.settings.adBlockEnabled || request.isForMainFrame) return null
            if (AdBlocker.shouldBlock(request.url.toString(), HttpsUpgrader.hostOf(tab.url))) {
                view.post { tab.blockedCount++ }
                return WebResourceResponse("text/plain", "UTF-8", ByteArrayInputStream(ByteArray(0)))
            }
            return null
        }

        override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
            tab.url = url
            tab.securityNotice = null
            tab.blockedCount = 0
            tab.canGoBack = view.canGoBack()
            tab.canGoForward = view.canGoForward()
        }

        override fun onPageFinished(view: WebView, url: String) {
            tab.url = url
            tab.title = view.title?.takeIf { it.isNotBlank() } ?: url
            tab.canGoBack = view.canGoBack()
            tab.canGoForward = view.canGoForward()
            if (tab.securityNotice == null) {
                tab.upgradedFrom = null
                runtime.onVisited(BrowserEntry(url, tab.title, System.currentTimeMillis()))
            }
            if (runtime.settings.adBlockEnabled) {
                val css = AdBlocker.COSMETIC_CSS
                view.evaluateJavascript(
                    "(function(){var s=document.createElement('style');s.textContent='$css';" +
                        "(document.head||document.documentElement).appendChild(s);})()",
                    null
                )
            }
        }

        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
            if (!request.isForMainFrame) return
            val fallback = tab.upgradedFrom
            tab.securityNotice = if (fallback != null) {
                "This site does not support a secure HTTPS connection, so Switz blocked the HTTP version."
            } else {
                "Page could not be loaded: ${error.description}"
            }
        }

        override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
            handler.cancel() // never proceed past certificate problems
            tab.securityNotice = "Blocked: this site's security certificate is not trusted."
        }
    }

    webView.webChromeClient = object : WebChromeClient() {
        override fun onProgressChanged(view: WebView, newProgress: Int) {
            tab.progress = newProgress
        }

        override fun onReceivedTitle(view: WebView, title: String?) {
            if (!title.isNullOrBlank()) tab.title = title
        }

        override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
            runtime.onCustomView(view, callback)
        }

        override fun onHideCustomView() {
            runtime.onCustomView(null, null)
        }
    }

    webView.setDownloadListener(DownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
        val scheme = Uri.parse(url).scheme?.lowercase()
        if (scheme != "https") {
            runtime.onMessage("Only secure (HTTPS) downloads are allowed.")
            return@DownloadListener
        }
        runCatching {
            val name = URLUtil.guessFileName(url, contentDisposition, mimeType)
            val request = DownloadManager.Request(Uri.parse(url))
                .setMimeType(mimeType)
                .addRequestHeader("User-Agent", userAgent)
                .setTitle(name)
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name)
            (webView.context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).enqueue(request)
            runtime.onMessage("Downloading $name")
        }.onFailure { runtime.onMessage("Download could not be started.") }
    })

    tab.webView = webView
    return webView
}

/** Applies settings that can change while the tab is open. */
internal fun applyBrowserSettings(webView: WebView, settings: BrowserSettings) {
    val defaultUa = webView.tag as? String
    webView.settings.userAgentString = if (settings.desktopSite) DESKTOP_UA else defaultUa
    webView.settings.useWideViewPort = settings.desktopSite
    webView.settings.loadWithOverviewMode = settings.desktopSite
    // Third-party cookies are the main tracking vector; blocked while the ad blocker is on.
    CookieManager.getInstance().setAcceptThirdPartyCookies(webView, !settings.adBlockEnabled)
}
