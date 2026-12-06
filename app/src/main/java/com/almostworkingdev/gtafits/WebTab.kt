package com.almostworkingdev.gtafits

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.view.Gravity
import android.view.View
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.google.android.material.button.MaterialButton

/** Hides the userscript's own ⚙ button and panel: the native My game screen replaces them. */
const val PRELUDE =
    "(function(){var s=document.createElement('style');" +
        "s.textContent='#gfp-fab,.gfp-panel{display:none!important}';" +
        "document.documentElement.appendChild(s);})();"

private val ORIGINS = setOf("https://gtafits.com", "https://www.gtafits.com")

/** One bottom-bar tab: a WebView with the fix script, pull-to-refresh and an offline overlay. */
@SuppressLint("SetJavaScriptEnabled", "ViewConstructor")
class WebTab(
    context: Context,
    val tab: Tab,
    private val startUrl: String,
    private val script: String,
    private val host: Host,
) : FrameLayout(context) {

    interface Host {
        fun onTitle(tab: Tab, title: String)
        fun onProgress(tab: Tab, p: Int)
        fun onFirstLoad(tab: Tab)
        fun onUrl(tab: Tab)
        fun openFileChooser(cb: ValueCallback<Array<Uri>>, params: WebChromeClient.FileChooserParams): Boolean
    }

    val webView = WebView(context)
    private val state = PageState()
    val loaded get() = state.loaded

    /** On a working gtafits.com page right now, so its localStorage holds the userscript's settings. */
    val onSite get() = state.onSite(webView.url)
    var title = ""
        private set
    private var started = false
    private val refresh = SwipeRefreshLayout(context)
    private val offline = offlineOverlay()
    private val docStart = WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)

    init {
        setBackgroundColor(ContextCompat.getColor(context, R.color.bg))
        webView.setBackgroundColor(ContextCompat.getColor(context, R.color.bg))
        webView.settings.javaScriptEnabled = true
        webView.settings.domStorageEnabled = true
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true)

        if (docStart) {
            // Must run before the site's router, or the back-button fix is too late.
            WebViewCompat.addDocumentStartJavaScript(webView, script, ORIGINS)
            WebViewCompat.addDocumentStartJavaScript(webView, PRELUDE, ORIGINS)
        }
        webView.webViewClient = Client()
        webView.webChromeClient = Chrome()

        refresh.setColorSchemeColors(ContextCompat.getColor(context, R.color.accent))
        refresh.setOnChildScrollUpCallback { _, _ -> tab == Tab.MAP || webView.scrollY > 0 }
        refresh.setOnRefreshListener { webView.reload() }
        refresh.addView(webView)
        addView(refresh)
        addView(offline)
    }

    fun ensureLoaded() {
        if (!started) open(startUrl)
    }

    fun open(url: String) {
        started = true
        webView.loadUrl(Links.canonical(url))
    }

    /** After process death: picks up where the tab was. */
    fun restore(state: android.os.Bundle?) {
        if (state != null && webView.restoreState(state) != null) started = true
    }

    private inner class Client : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            val url = request.url.toString()
            return when (Links.route(url, request.isForMainFrame, request.hasGesture(), request.isRedirect)) {
                Route.ALLOW -> false
                Route.BLOCK -> true
                Route.REWRITE -> {
                    view.loadUrl(Links.canonical(url))
                    true
                }
                Route.EXTERNAL -> {
                    try {
                        context.startActivity(Intent(Intent.ACTION_VIEW, request.url))
                    } catch (e: ActivityNotFoundException) {
                        // Nothing handles it (an odd scheme): ignore the tap.
                    }
                    true
                }
            }
        }

        override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
            state.started()
            if (!docStart && Links.isInApp(url)) {
                // shortcut: old WebView without document-start support; the back fix may land after the router.
                view.evaluateJavascript(script, null)
                view.evaluateJavascript(PRELUDE, null)
            }
        }

        override fun onPageFinished(view: WebView, url: String) {
            refresh.isRefreshing = false
            // A failed load still fires onPageFinished; keep the overlay until a load succeeds.
            if (!state.failed) offline.visibility = View.GONE
            if (state.finished(url)) host.onFirstLoad(tab)
        }

        // Also fires for the site's pushState navigations, so the toolbar star follows the page.
        override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
            PageLog.add("${tab.name.lowercase()}: page ${url.removePrefix(Links.HOME)}")
            host.onUrl(tab)
        }

        override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
            if (Links.isAd(request.url.toString())) WebResourceResponse("text/plain", "utf-8", java.io.ByteArrayInputStream(ByteArray(0))) else null

        override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, response: WebResourceResponse) {
            PageLog.add("${tab.name.lowercase()}: HTTP ${response.statusCode} ${request.method} ${request.url}")
        }

        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
            PageLog.add("${tab.name.lowercase()}: failed ${request.url}: ${error.description}")
            state.error(request.isForMainFrame)
            if (request.isForMainFrame) {
                offline.visibility = View.VISIBLE
                refresh.isRefreshing = false
            }
        }
    }

    private inner class Chrome : WebChromeClient() {
        override fun onReceivedTitle(view: WebView, t: String?) {
            title = t.orEmpty()
            host.onTitle(tab, title)
        }

        override fun onProgressChanged(view: WebView, p: Int) = host.onProgress(tab, p)

        override fun onConsoleMessage(m: ConsoleMessage): Boolean {
            if (m.messageLevel() == ConsoleMessage.MessageLevel.ERROR || m.messageLevel() == ConsoleMessage.MessageLevel.WARNING) {
                PageLog.add("${tab.name.lowercase()}: ${m.message()} (${m.sourceId().substringAfterLast('/')}:${m.lineNumber()})")
            }
            return false
        }

        override fun onShowFileChooser(
            view: WebView,
            cb: ValueCallback<Array<Uri>>,
            params: FileChooserParams,
        ): Boolean = host.openFileChooser(cb, params)
    }

    private fun offlineOverlay(): View {
        val pad = (24 * resources.displayMetrics.density).toInt()
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(pad, pad, pad, pad)
            setBackgroundColor(ContextCompat.getColor(context, R.color.bg))
            visibility = View.GONE
            isClickable = true
            addView(TextView(context).apply {
                text = "Can't reach GTA Fits. Check your connection."
                setTextColor(ContextCompat.getColor(context, R.color.text))
                textSize = 16f
                gravity = Gravity.CENTER
            })
            addView(MaterialButton(context).apply {
                text = "Retry"
                setOnClickListener { webView.reload() }
            })
        }
    }
}
