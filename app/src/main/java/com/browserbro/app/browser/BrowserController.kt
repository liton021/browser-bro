package com.browserbro.app.browser

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.URLUtil
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

/** Default home page loaded in new tabs. */
const val HOME_URL = "https://www.google.com"

/** A single browser tab. */
class BrowserTab(
    val id: String,
    var url: String = HOME_URL,
    var title: String = "",
    var isIncognito: Boolean = false
) {
    var webView: WebView? = null
    var isLoading: Boolean = false
}

/**
 * Owns all WebView tabs and executes AI actions against the active tab.
 * Runs WebView work on the main thread; exposes suspend helpers so the agent
 * loop can call it from a coroutine.
 */
class BrowserController(context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val tabs = mutableListOf<BrowserTab>()
    private var activeTab: BrowserTab? = null
    private var nextTabId = 0

    private val prefs = appContext.getSharedPreferences("browserbro", Context.MODE_PRIVATE)
    private val defaultUserAgent = WebSettings.getDefaultUserAgent(appContext)
    private val desktopUserAgent =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"

    /** Desktop-site mode persists across sessions (Chrome does the same). */
    val isDesktopMode: Boolean get() = prefs.getBoolean("desktop_site", false)

    /** Set by the ViewModel to show the download permission/enqueue flow. */
    var onDownloadRequested: ((DownloadRequest) -> Unit)? = null

    /** Switch every open tab between mobile and desktop rendering. */
    fun setDesktopMode(enabled: Boolean) {
        prefs.edit().putBoolean("desktop_site", enabled).apply()
        tabs.forEach { tab ->
            tab.webView?.let { wv ->
                wv.settings.userAgentString = if (enabled) desktopUserAgent else defaultUserAgent
                wv.reload()
            }
        }
    }

    // Maps a snapshot ref id -> a short description of the element.
    private val elementDescriptions = mutableMapOf<String, String>()

    val tabList: List<BrowserTab> get() = tabs.toList()
    val active: BrowserTab? get() = activeTab

    /** Create a new tab and make it active. */
    fun newTab(url: String = HOME_URL, incognito: Boolean = false): BrowserTab {
        val tab = BrowserTab(id = "tab_${nextTabId++}", url = url, isIncognito = incognito)
        tabs.add(tab)
        activate(tab)
        return tab
    }

    /** Attach a real WebView to a tab (called by the UI when the tab is shown). */
    @SuppressLint("SetJavaScriptEnabled")
    fun attachWebView(
        tab: BrowserTab,
        webView: WebView,
        onPageFinished: ((BrowserTab, String, String) -> Unit)? = null
    ) {
        tab.webView = webView
        // Match the dark chrome so pages don't flash white while loading.
        webView.setBackgroundColor(0xFF202124.toInt())
        val settings = webView.settings
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.javaScriptCanOpenWindowsAutomatically = false
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        settings.mediaPlaybackRequiresUserGesture = false
        settings.loadWithOverviewMode = true
        settings.useWideViewPort = true
        settings.cacheMode = WebSettings.LOAD_DEFAULT
        settings.userAgentString = if (isDesktopMode) desktopUserAgent else defaultUserAgent

        // Note: WebView has no per-tab cookie jar, so incognito tabs only skip
        // history here. Wiping cookies would log out the normal tabs too.

        webView.webViewClient = object : WebViewClient() {
            override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                tab.isLoading = true
                tab.url = url ?: tab.url
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                tab.isLoading = false
                tab.url = url ?: tab.url
                val title = view?.title ?: ""
                if (isDesktopMode) {
                    // Render at a desktop width so the layout matches Chrome's
                    // "Desktop site" toggle.
                    view?.evaluateJavascript(
                        "(function(){var m=document.querySelector('meta[name=viewport]');" +
                            "if(m){m.setAttribute('content','width=1280');}else{" +
                            "var n=document.createElement('meta');n.name='viewport';" +
                            "n.content='width=1280';document.head.appendChild(n);}})()",
                        null
                    )
                }
                onPageFinished?.invoke(tab, url ?: tab.url, title)
            }

            override fun shouldOverrideUrlLoading(
                view: WebView?, request: WebResourceRequest?
            ): Boolean = false
        }

        // Default WebChromeClient handles JS dialogs.

        webView.addJavascriptInterface(SnapshotBridge(this), "BbBroBridge")

        // Hand downloads to the ViewModel so it can request storage access
        // (API <= 28) and enqueue with the system DownloadManager.
        webView.setDownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
            if (url.startsWith("http://") || url.startsWith("https://")) {
                val cookies = CookieManager.getInstance().getCookie(url).orEmpty()
                val guessed = URLUtil.guessFileName(url, contentDisposition, mimeType)
                val safeName = guessed
                    .replace(Regex("[\\\\/:*?\"<>|]"), "_")
                    .ifBlank { "download" }
                onDownloadRequested?.invoke(
                    DownloadRequest(
                        url = url,
                        fileName = safeName,
                        mimeType = mimeType ?: "application/octet-stream",
                        userAgent = userAgent,
                        cookies = cookies
                    )
                )
            }
        }

        if (tab.url.isNotBlank() && tab.url != "about:blank") {
            webView.loadUrl(tab.url)
        }
    }

    fun activate(tab: BrowserTab) {
        activeTab = tab
    }

    fun closeTab(tab: BrowserTab) {
        tab.webView?.destroy()
        tabs.remove(tab)
        if (activeTab == tab) {
            activeTab = tabs.firstOrNull()
        }
    }

    fun onUrlChanged(tab: BrowserTab, url: String, title: String) {
        tab.url = url
        tab.title = title
    }

    // -----------------------------------------------------------------
    // Action execution (called by the AI agent loop)
    // -----------------------------------------------------------------

    /** Navigate the active tab to a URL. */
    suspend fun navigate(url: String): ActionOutcome {
        val tab = activeTab ?: return ActionOutcome(false, "No active tab.")
        return withContext(Dispatchers.Main) {
            try {
                tab.webView?.loadUrl(normalizeUrl(url))
                tab.url = normalizeUrl(url)
                ActionOutcome(true, "Navigated to $url")
            } catch (e: Exception) {
                ActionOutcome(false, e.message ?: "Navigation failed")
            }
        }
    }

    /** Go back in the active tab. */
    suspend fun goBack(): ActionOutcome = withContext(Dispatchers.Main) {
        val tab = activeTab ?: return@withContext ActionOutcome(false, "No active tab.")
        if (tab.webView?.canGoBack() == true) {
            tab.webView!!.goBack()
            ActionOutcome(true, "Went back")
        } else {
            ActionOutcome(false, "Cannot go back")
        }
    }

    /** Go forward in the active tab. */
    suspend fun goForward(): ActionOutcome = withContext(Dispatchers.Main) {
        val tab = activeTab ?: return@withContext ActionOutcome(false, "No active tab.")
        if (tab.webView?.canGoForward() == true) {
            tab.webView!!.goForward()
            ActionOutcome(true, "Went forward")
        } else {
            ActionOutcome(false, "Cannot go forward")
        }
    }

    /** Scroll the active page up or down. */
    suspend fun scroll(direction: String): ActionOutcome = withContext(Dispatchers.Main) {
        val webView = activeTab?.webView ?: return@withContext ActionOutcome(false, "No active tab.")
        val js = if (direction == "up") {
            "window.scrollBy(0, -window.innerHeight);"
        } else {
            "window.scrollBy(0, window.innerHeight);"
        }
        val result = evaluateJs(webView, js)
        ActionOutcome(result != null, result ?: "Scrolled")
    }

    /** Click an element by its snapshot ref id. */
    suspend fun click(ref: String): ActionOutcome = withContext(Dispatchers.Main) {
        val webView = activeTab?.webView ?: return@withContext ActionOutcome(false, "No active tab.")
        val js = """
            (function() {
                var el = document.querySelector('[data-bbref="$ref"]');
                if (el) { el.scrollIntoView({block:'center'}); el.click(); return 'clicked'; }
                return 'not found';
            })();
        """.trimIndent()
        val result = evaluateJs(webView, js)
        ActionOutcome(result == "clicked", result ?: "Click failed")
    }

    /** Type text into an element by its snapshot ref id. */
    suspend fun type(ref: String, text: String): ActionOutcome = withContext(Dispatchers.Main) {
        val webView = activeTab?.webView ?: return@withContext ActionOutcome(false, "No active tab.")
        val js = """
            (function() {
                var el = document.querySelector('[data-bbref="$ref"]');
                if (!el) return 'not found';
                el.focus();
                el.value = '$text';
                el.dispatchEvent(new Event('input', {bubbles:true}));
                el.dispatchEvent(new Event('change', {bubbles:true}));
                return 'typed';
            })();
        """.trimIndent()
        val result = evaluateJs(webView, js)
        ActionOutcome(result == "typed", result ?: "Type failed")
    }

    /** Wait briefly for a condition (best-effort: just a short delay). */
    suspend fun wait(condition: String): ActionOutcome {
        kotlinx.coroutines.delay(1500)
        return ActionOutcome(true, "Waited for: $condition")
    }

    /**
     * Get a compact snapshot of the current page: interactable elements with
     * stable ref ids. This is what the AI sees instead of the full DOM.
     */
    suspend fun getSnapshot(): ActionOutcome = withContext(Dispatchers.Main) {
        val webView = activeTab?.webView ?: return@withContext ActionOutcome(false, "No active tab.")
        // First, clear old refs and collect new ones.
        elementDescriptions.clear()
        val js = """
            (function() {
                // Clear previous refs.
                document.querySelectorAll('[data-bbref]').forEach(function(el){ el.removeAttribute('data-bbref'); });
                var sel = 'a,button,input,textarea,select,[onclick],[role=button],[role=link]';
                var els = document.querySelectorAll(sel);
                var refs = [];
                var counter = 0;
                els.forEach(function(el){
                    if (counter >= 60) return;
                    var r = el.getBoundingClientRect();
                    if (r.width < 1 || r.height < 1) return;
                    var ref = 'e' + counter++;
                    el.setAttribute('data-bbref', ref);
                    var label = (el.getAttribute('aria-label') || el.textContent || el.getAttribute('placeholder') || el.getAttribute('name') || el.id || el.tagName || '').trim().substring(0, 40);
                    refs.push(ref + ' | ' + el.tagName.toLowerCase() + ' | ' + label);
                });
                return refs.join('\\n');
            })();
        """.trimIndent()
        val result = evaluateJs(webView, js)
        if (result != null) {
            ActionOutcome(true, result)
        } else {
            ActionOutcome(false, "Snapshot failed")
        }
    }

    /** Get readable text content of the current page. */
    suspend fun getPageText(): ActionOutcome = withContext(Dispatchers.Main) {
        val webView = activeTab?.webView ?: return@withContext ActionOutcome(false, "No active tab.")
        val js = """
            (function() {
                var body = document.body;
                if (!body) return '';
                return (body.innerText || body.textContent || '').trim().substring(0, 4000);
            })();
        """.trimIndent()
        val result = evaluateJs(webView, js)
        if (result != null) {
            ActionOutcome(true, result)
        } else {
            ActionOutcome(false, "Get text failed")
        }
    }

    fun normalizeUrl(input: String): String {
        val s = input.trim()
        if (s.startsWith("http://") || s.startsWith("https://")) return s
        if (s.contains(".") && !s.contains(" ")) return "https://$s"
        // Treat as a search.
        return "https://www.google.com/search?q=" + java.net.URLEncoder.encode(s, "UTF-8")
    }

    private suspend fun evaluateJs(webView: WebView, js: String): String? =
        suspendCancellableCoroutine { cont ->
            webView.post {
                webView.evaluateJavascript(js) { result ->
                    if (cont.isActive) cont.resume(result)
                }
            }
        }

    /** Mark a ref id's description for the permission dialog. */
    fun setElementDescription(ref: String, description: String) {
        elementDescriptions[ref] = description
    }

    fun lookupDescription(ref: String): String = elementDescriptions[ref] ?: ref
}

data class ActionOutcome(val success: Boolean, val output: String)

/**
 * JavaScript bridge. Injects snapshot refs and exposes helpers to the page.
 * This is the counterpart to the JS injected in [BrowserController].
 */
class SnapshotBridge(private val controller: BrowserController) {
    @JavascriptInterface
    fun getRefs(): String {
        return ""
    }
}
