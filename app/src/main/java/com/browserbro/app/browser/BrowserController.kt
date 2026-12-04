package com.browserbro.app.browser

import android.annotation.SuppressLint
import android.content.Context
import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.webkit.CookieManager
import android.webkit.URLUtil
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.google.gson.Gson
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/** Default home page. An internal marker: the native Cosmos home screen is
 *  shown for this URL instead of loading a web page. */
const val HOME_URL = "cosmos://home"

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

/** One interactive element extracted from the page. */
data class PageElement(
    val ref: String = "",
    val role: String = "",
    val name: String = "",
    val value: String = "",
    val extra: String = "",
    val offscreen: Boolean = false,
    val disabled: Boolean = false
)

/** Compact, LLM-friendly description of the current page. */
data class PageInfo(
    val url: String = "",
    val title: String = "",
    val scrollY: Int = 0,
    val scrollHeight: Int = 0,
    val innerHeight: Int = 0,
    val innerWidth: Int = 0,
    val readyState: String = "",
    val elements: List<PageElement> = emptyList(),
    val moreCount: Int = 0,
    val text: String = ""
)

/** Where an element sits on screen, resolved by JS before a native tap. */
data class TapTarget(
    val ok: Boolean = false,
    val x: Float = 0f,
    val y: Float = 0f,
    val innerWidth: Float = 0f,
    val name: String = "",
    val covered: String = "",
    val reason: String = ""
)

/**
 * Owns all WebView tabs and executes AI actions against the active tab.
 *
 * The AI "sees" through [getPageState] (a compact element tree) and "acts"
 * through trusted native input: a real [MotionEvent] tap and IME-style text
 * commits. That is what makes React/Vue sites, search boxes and buttons behave
 * exactly as if a finger touched them.
 */
class BrowserController(context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val tabs = mutableListOf<BrowserTab>()
    private var activeTab: BrowserTab? = null
    private var nextTabId = 0
    private val gson = Gson()

    private val prefs = appContext.getSharedPreferences("browserbro", Context.MODE_PRIVATE)
    private val defaultUserAgent = WebSettings.getDefaultUserAgent(appContext)
    private val desktopUserAgent =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"

    // Refs already shown to the model for the current page, so new ones can be
    // marked with a "*" in the next snapshot.
    private val shownRefs = mutableSetOf<String>()
    private var shownUrl = ""

    /** Desktop-site mode persists across sessions (Chrome does the same). */
    val isDesktopMode: Boolean get() = prefs.getBoolean("desktop_site", false)

    /** Set by the ViewModel to show the download permission/enqueue flow. */
    var onDownloadRequested: ((DownloadRequest) -> Unit)? = null

    /**
     * Called whenever the active tab finishes loading a page. Used to capture a
     * small thumbnail for the chat's page cards.
     */
    var onPageLoaded: ((BrowserTab) -> Unit)? = null

    val tabList: List<BrowserTab> get() = tabs.toList()
    val active: BrowserTab? get() = activeTab

    // Latest UI callback per tab, so a WebView can move between the inline panel
    // and the full browser without being recreated or reloaded.
    private val pageCallbacks = mutableMapOf<String, (BrowserTab, String, String) -> Unit>()

    /**
     * Returns the tab's existing WebView if there is one, creating it only once.
     * Reusing the instance preserves scroll position, form input and page state
     * when the user switches between the chat panel and the full browser.
     */
    fun obtainWebView(
        context: Context,
        tab: BrowserTab,
        onPageFinished: (BrowserTab, String, String) -> Unit
    ): WebView {
        pageCallbacks[tab.id] = onPageFinished
        val existing = tab.webView
        if (existing != null) {
            (existing.parent as? ViewGroup)?.removeView(existing)
            return existing
        }
        val webView = WebView(context)
        attachWebView(tab, webView) { finished, url, title ->
            pageCallbacks[finished.id]?.invoke(finished, url, title)
        }
        return webView
    }

    /** Keeps callbacks current when Compose recomposes the host. */
    fun updateWebViewCallback(
        tab: BrowserTab,
        onPageFinished: (BrowserTab, String, String) -> Unit
    ) {
        pageCallbacks[tab.id] = onPageFinished
    }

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

        webView.isFocusable = true
        webView.isFocusableInTouchMode = true

        webView.webViewClient = object : WebViewClient() {
            override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                tab.isLoading = true
                tab.url = url ?: tab.url
                // New document: old refs are gone, don't mark everything "*".
                shownRefs.clear()
                shownUrl = ""
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                tab.isLoading = false
                tab.url = url ?: tab.url
                val title = view?.title ?: ""
                if (isDesktopMode) {
                    view?.evaluateJavascript(
                        "(function(){var m=document.querySelector('meta[name=viewport]');" +
                            "if(m){m.setAttribute('content','width=1280');}else{" +
                            "var n=document.createElement('meta');n.name='viewport';" +
                            "n.content='width=1280';document.head.appendChild(n);}})()",
                        null
                    )
                }
                onPageFinished?.invoke(tab, url ?: tab.url, title)
                onPageLoaded?.invoke(tab)
            }

            override fun shouldOverrideUrlLoading(
                view: WebView?, request: WebResourceRequest?
            ): Boolean = false
        }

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

        if (tab.url.isNotBlank() && tab.url != "about:blank" && tab.url != HOME_URL) {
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
    // Seeing: compact page state
    // -----------------------------------------------------------------

    /** Reads the page and returns the text the model sees on every step. */
    suspend fun getPageState(): ActionOutcome = withContext(Dispatchers.Main) {
        val webView = activeTab?.webView
            ?: return@withContext ActionOutcome(false, "No active tab.")
        // JS can briefly return nothing while a navigation commits; retry
        // instead of failing the whole task on a race.
        var info = fetchPageInfo(webView)
        var tries = 0
        while (info == null && tries < 2) {
            delay(600)
            info = fetchPageInfo(webView)
            tries++
        }
        val page = info ?: return@withContext ActionOutcome(false, "Could not read the page.")

        val newRefs = if (page.url == shownUrl) {
            page.elements.map { it.ref }.filterNot { it in shownRefs }.toSet()
        } else {
            emptySet()
        }
        shownRefs.clear()
        shownRefs.addAll(page.elements.map { it.ref })
        shownUrl = page.url

        ActionOutcome(true, formatPage(page, newRefs))
    }

    /** Element list only (the get_snapshot tool). */
    suspend fun getSnapshot(): ActionOutcome = getPageState()

    /** Readable text of the page. */
    suspend fun getPageText(): ActionOutcome = withContext(Dispatchers.Main) {
        val webView = activeTab?.webView
            ?: return@withContext ActionOutcome(false, "No active tab.")
        val result = decodeJsString(
            evaluateJs(
                webView,
                "(function(){var b=document.body;return b?String(b.innerText||b.textContent||'').trim().slice(0,12000):'';})()"
            )
        )
        if (result.isNullOrBlank()) {
            ActionOutcome(false, "The page has no readable text.")
        } else {
            ActionOutcome(true, result)
        }
    }

    private suspend fun fetchPageInfo(webView: WebView): PageInfo? {
        val raw = evaluateJs(webView, pageProbeJs()) ?: return null
        return runCatching { gson.fromJson(raw, PageInfo::class.java) }.getOrNull()
    }

    private fun formatPage(info: PageInfo, newRefs: Set<String>): String {
        val sb = StringBuilder()
        sb.append("URL: ").append(info.url.ifBlank { "(unknown)" }).append('\n')
        sb.append("Title: ").append(info.title.ifBlank { "(untitled)" }).append('\n')
        val total = info.scrollHeight.coerceAtLeast(1)
        val pct = ((info.scrollY.toFloat() / total) * 100f).toInt().coerceIn(0, 100)
        sb.append("Scroll: ").append(pct).append("% (y=").append(info.scrollY)
            .append(", page=").append(info.scrollHeight).append(", viewport=")
            .append(info.innerWidth).append('x').append(info.innerHeight).append(")\n")
        sb.append("Interactive elements (").append(info.elements.size).append("):\n")
        var shownElements = 0
        var elementsTruncated = false
        info.elements.forEach { e ->
            if (shownElements >= 70 || sb.length > 6800) {
                elementsTruncated = true
                return@forEach
            }
            if (e.ref in newRefs) sb.append('*')
            sb.append('[').append(e.ref).append("] ").append(e.role)
            if (e.name.isNotBlank()) sb.append(" \"").append(e.name.take(70)).append('"')
            if (e.value.isNotBlank()) sb.append(" value=\"").append(e.value.take(60)).append('"')
            if (e.extra.isNotBlank()) sb.append(" (").append(e.extra.take(50)).append(')')
            if (e.disabled) sb.append(" [disabled]")
            if (e.offscreen) sb.append(" [offscreen]")
            sb.append('\n')
            shownElements++
        }
        if (elementsTruncated) {
            sb.append("(showing the $shownElements most relevant of ")
                .append(info.elements.size)
                .append(" — scroll, or re-read the page for the rest)\n")
        }
        if (info.moreCount > 0) {
            sb.append('(').append(info.moreCount)
                .append(" more elements not captured — scroll or re-read)\n")
        }
        if (info.text.isNotBlank()) {
            val room = (12000 - sb.length).coerceAtLeast(2500)
            sb.append("\nPage text:\n").append(info.text.take(room))
        }
        return sb.toString()
    }

    // -----------------------------------------------------------------
    // Acting: trusted native input
    // -----------------------------------------------------------------

    suspend fun navigate(url: String): ActionOutcome = withContext(Dispatchers.Main) {
        val tab = activeTab ?: return@withContext ActionOutcome(false, "No active tab.")
        val target = normalizeUrl(url)
        shownRefs.clear()
        shownUrl = ""
        return@withContext try {
            tab.webView?.loadUrl(target)
            tab.url = target
            tab.isLoading = true
            awaitSettle()
            ActionOutcome(true, "Opened $target")
        } catch (e: Exception) {
            ActionOutcome(false, e.message ?: "Navigation failed")
        }
    }

    suspend fun goBack(): ActionOutcome = withContext(Dispatchers.Main) {
        val tab = activeTab ?: return@withContext ActionOutcome(false, "No active tab.")
        if (tab.webView?.canGoBack() == true) {
            tab.webView!!.goBack()
            awaitSettle()
            ActionOutcome(true, "Went back to ${tab.webView?.url ?: "the previous page"}")
        } else {
            ActionOutcome(false, "There is no previous page in this tab.")
        }
    }

    suspend fun goForward(): ActionOutcome = withContext(Dispatchers.Main) {
        val tab = activeTab ?: return@withContext ActionOutcome(false, "No active tab.")
        if (tab.webView?.canGoForward() == true) {
            tab.webView!!.goForward()
            awaitSettle()
            ActionOutcome(true, "Went forward to ${tab.webView?.url ?: "the next page"}")
        } else {
            ActionOutcome(false, "There is no next page in this tab.")
        }
    }

    /**
     * Click by ref. Primary path: scroll into view, then a real touch event at
     * the element's centre (isTrusted = true). Fallback: a DOM click.
     */
    suspend fun click(ref: String): ActionOutcome = withContext(Dispatchers.Main) {
        val webView = activeTab?.webView
            ?: return@withContext ActionOutcome(false, "No active tab.")
        val safeRef = ref.filter { it.isLetterOrDigit() }
        val target = resolveTapTarget(webView, safeRef, scroll = true)
            ?: return@withContext ActionOutcome(false, "Element [$ref] is no longer on the page. Take a fresh snapshot.")

        val before = pageSignature(webView)
        highlight(webView, safeRef)
        delay(120)
        val tapped = tapAt(webView, target.x, target.y, target.innerWidth)
        delay(420)
        awaitSettle()

        val after = pageSignature(webView)
        val changed = before != null && after != null && before != after
        val label = target.name.ifBlank { ref }
        val coveredNote = if (target.covered.isNotBlank()) {
            " It may be covered by <${target.covered}>."
        } else {
            ""
        }

        if (!tapped) {
            val fallback = evaluateJs(
                webView,
                "(function(){var el=(window.__bbRefs||{})[\"$safeRef\"];" +
                    "if(!el) el=document.querySelector('[data-bbref=\"$safeRef\"]');" +
                    "if(!el) return 'missing'; el.click(); return 'clicked';})()"
            )
            val ok = decodeJsString(fallback) == "clicked"
            return@withContext ActionOutcome(
                ok,
                if (ok) "Clicked \"$label\" with a DOM click. Page changed: $changed."
                else "Could not click \"$label\".$coveredNote"
            )
        }

        ActionOutcome(
            true,
            "Tapped \"$label\" at (${target.x.toInt()}, ${target.y.toInt()}). " +
                "Page changed: $changed.$coveredNote" +
                if (changed) " URL: ${activeTab?.webView?.url.orEmpty()}" else ""
        )
    }

    /** Focus a field with a real tap, then type through the IME input path. */
    suspend fun type(ref: String, text: String, submit: Boolean = false): ActionOutcome =
        withContext(Dispatchers.Main) {
            val webView = activeTab?.webView
                ?: return@withContext ActionOutcome(false, "No active tab.")
            val safeRef = ref.filter { it.isLetterOrDigit() }
            val target = resolveTapTarget(webView, safeRef, scroll = true, selectAll = true)
                ?: return@withContext ActionOutcome(false, "Field [$ref] is no longer on the page. Take a fresh snapshot.")

            val before = pageSignature(webView)
            highlight(webView, safeRef)
            tapAt(webView, target.x, target.y, target.innerWidth)
            delay(280)

            webView.requestFocus()
            var typed = false
            try {
                val info = EditorInfo()
                info.inputType = android.text.InputType.TYPE_CLASS_TEXT
                val connection = webView.onCreateInputConnection(info)
                if (connection != null) {
                    typed = connection.commitText(text, 1)
                    connection.finishComposingText()
                }
            } catch (_: Exception) {
                typed = false
            }

            // commitText can report success without the DOM seeing the text, so
            // read the field back and fall back to a native setter if needed.
            delay(180)
            val needle = text.trim().take(12)
            val current = decodeJsString(evaluateJs(webView, fieldValueJs(safeRef))).orEmpty()
            val landed = needle.isEmpty() || current.contains(needle)
            if (!typed || !landed) {
                typed = setFieldValue(webView, safeRef, text)
            }

            delay(200)
            if (submit) {
                pressEnter(webView)
                delay(300)
            }
            awaitSettle()
            val after = pageSignature(webView)
            val changed = before != null && after != null && before != after
            val label = target.name.ifBlank { ref }

            ActionOutcome(
                typed,
                if (typed) {
                    "Typed into \"$label\"" + (if (submit) " and pressed Enter" else "") +
                        ". Page changed: $changed."
                } else {
                    "Could not type into \"$label\". The field may be hidden or read-only."
                }
            )
        }

    private fun fieldValueJs(safeRef: String): String =
        "(function(){var el=(window.__bbRefs||{})[\"$safeRef\"];" +
            "if(!el) el=document.querySelector('[data-bbref=\"$safeRef\"]');" +
            "if(!el) return '';" +
            "if(el.isContentEditable) return String(el.innerText||'');" +
            "return String(el.value==null?'':el.value);})()"

    /** Framework-proof fallback: native value setter + input/change events. */
    private suspend fun setFieldValue(
        webView: WebView,
        safeRef: String,
        text: String
    ): Boolean {
        val quoted = gson.toJson(text)
        val js = "(function(){var el=(window.__bbRefs||{})[\"$safeRef\"];" +
            "if(!el) el=document.querySelector('[data-bbref=\"$safeRef\"]');" +
            "if(!el) return 'missing';" +
            "var proto=el.tagName==='TEXTAREA'?HTMLTextAreaElement.prototype:HTMLInputElement.prototype;" +
            "var setter=Object.getOwnPropertyDescriptor(proto,'value');" +
            "try{ if(el.isContentEditable){ el.innerText=$quoted; } else if(setter){ setter.set.call(el,$quoted); } else { el.value=$quoted; } }" +
            "catch(e){ try{ el.value=$quoted; }catch(e2){} }" +
            "try{ el.dispatchEvent(new InputEvent('input',{bubbles:true,data:$quoted,inputType:'insertText'})); }" +
            "catch(e){ el.dispatchEvent(new Event('input',{bubbles:true})); }" +
            "el.dispatchEvent(new Event('change',{bubbles:true}));" +
            "return 'typed';})()"
        return decodeJsString(evaluateJs(webView, js)) == "typed"
    }

    suspend fun selectOption(ref: String, value: String): ActionOutcome =
        withContext(Dispatchers.Main) {
            val webView = activeTab?.webView
                ?: return@withContext ActionOutcome(false, "No active tab.")
            val safeRef = ref.filter { it.isLetterOrDigit() }
            val quoted = gson.toJson(value)
            val js = "(function(){var el=(window.__bbRefs||{})[\"$safeRef\"];" +
                "if(!el) el=document.querySelector('[data-bbref=\"$safeRef\"]');" +
                "if(!el||el.tagName!=='SELECT') return {ok:false, reason:'not a select'};" +
                "var want=$quoted; var pick=null; var opts=[];" +
                "for(var i=0;i<el.options.length;i++){var o=el.options[i]; opts.push(o.text.trim());" +
                "if(o.value===want||o.text.trim().toLowerCase()===String(want).toLowerCase()){pick=o;break;}}" +
                "if(!pick) return {ok:false, reason:'option not found', options:opts.slice(0,20)};" +
                "el.value=pick.value;" +
                "el.dispatchEvent(new Event('input',{bubbles:true}));" +
                "el.dispatchEvent(new Event('change',{bubbles:true}));" +
                "return {ok:true, selected:pick.text.trim()};})()"
            val raw = evaluateJs(webView, js)
            val obj = runCatching { gson.fromJson(raw, com.google.gson.JsonObject::class.java) }
                .getOrNull()
            val ok = obj?.get("ok")?.takeIf { it.isJsonPrimitive }?.asBoolean == true
            val selected = obj?.get("selected")?.takeIf { it.isJsonPrimitive }?.asString
            val reason = obj?.get("reason")?.takeIf { it.isJsonPrimitive }?.asString
            delay(250)
            awaitSettle()
            ActionOutcome(
                ok,
                if (ok) "Selected \"${selected.orEmpty()}\" in [$ref]."
                else "Could not select \"$value\": ${reason ?: "unknown reason"}."
            )
        }

    suspend fun pressKey(key: String): ActionOutcome = withContext(Dispatchers.Main) {
        val webView = activeTab?.webView
            ?: return@withContext ActionOutcome(false, "No active tab.")
        val code = when (key.trim().lowercase()) {
            "enter", "return" -> KeyEvent.KEYCODE_ENTER
            "tab" -> KeyEvent.KEYCODE_TAB
            "escape", "esc" -> KeyEvent.KEYCODE_ESCAPE
            "backspace", "delete" -> KeyEvent.KEYCODE_DEL
            "space" -> KeyEvent.KEYCODE_SPACE
            "arrowdown", "down" -> KeyEvent.KEYCODE_DPAD_DOWN
            "arrowup", "up" -> KeyEvent.KEYCODE_DPAD_UP
            else -> -1
        }
        if (code == -1) return@withContext ActionOutcome(false, "Unknown key: $key")
        val now = SystemClock.uptimeMillis()
        webView.dispatchKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, code, 0))
        webView.dispatchKeyEvent(KeyEvent(now, now + 20, KeyEvent.ACTION_UP, code, 0))
        delay(300)
        awaitSettle()
        ActionOutcome(true, "Pressed $key.")
    }

    suspend fun scroll(direction: String): ActionOutcome = withContext(Dispatchers.Main) {
        val webView = activeTab?.webView
            ?: return@withContext ActionOutcome(false, "No active tab.")
        val dir = if (direction.trim().lowercase() == "up") "up" else "down"
        val raw = evaluateJs(webView, scrollJs(dir))
        val obj = runCatching { gson.fromJson(raw, com.google.gson.JsonObject::class.java) }.getOrNull()
        val y = obj?.get("y")?.takeIf { it.isJsonPrimitive }?.asInt ?: 0
        val total = obj?.get("total")?.takeIf { it.isJsonPrimitive }?.asInt ?: 0
        val inner = obj?.get("inner")?.takeIf { it.isJsonPrimitive }?.asInt ?: 1
        delay(450)
        awaitSettle()
        val atEnd = total > 0 && y + inner >= total - 40
        ActionOutcome(
            true,
            "Scrolled $dir to y=$y" +
                (if (atEnd) " (reached the bottom of the page)" else "")
        )
    }

    suspend fun scrollTo(ref: String): ActionOutcome = withContext(Dispatchers.Main) {
        val webView = activeTab?.webView
            ?: return@withContext ActionOutcome(false, "No active tab.")
        val safeRef = ref.filter { it.isLetterOrDigit() }
        val target = resolveTapTarget(webView, safeRef, scroll = true)
            ?: return@withContext ActionOutcome(false, "Element [$ref] was not found.")
        delay(300)
        ActionOutcome(true, "Scrolled to \"${target.name.ifBlank { ref }}\".")
    }

    /** Polls the page until [condition] matches, or times out. */
    suspend fun wait(condition: String): ActionOutcome = withContext(Dispatchers.Main) {
        val webView = activeTab?.webView
            ?: return@withContext ActionOutcome(false, "No active tab.")
        val quoted = gson.toJson(condition)
        val js = "(function(){var c=$quoted;var kind='',val=c;" +
            "if(c.indexOf('url:')===0){kind='url';val=c.slice(4);}" +
            "else if(c.indexOf('text:')===0){kind='text';val=c.slice(5);}" +
            "else if(c.indexOf('selector:')===0){kind='sel';val=c.slice(9);}" +
            "else if(c.indexOf('gone:')===0){kind='gone';val=c.slice(5);}" +
            "try{" +
            "if(kind==='url') return location.href.indexOf(val)>=0;" +
            "if(kind==='sel') return !!document.querySelector(val);" +
            "if(kind==='gone') return !document.querySelector(val);" +
            "if(kind==='text') return ((document.body&&document.body.innerText)||'').indexOf(val)>=0;" +
            "try{ if(document.querySelector(c)) return true; }catch(e){}" +
            "return ((document.body&&document.body.innerText)||'').indexOf(c)>=0;" +
            "}catch(e){ return false; }})()"

        val deadline = SystemClock.uptimeMillis() + 10_000
        while (SystemClock.uptimeMillis() < deadline) {
            if (decodeJsString(evaluateJs(webView, js)) == "true") {
                return@withContext ActionOutcome(true, "Condition met: $condition")
            }
            delay(350)
        }
        ActionOutcome(false, "Timed out waiting for: $condition")
    }

    /** Waits for the page to load and the DOM to stop changing. */
    suspend fun awaitSettle(timeoutMs: Long = 9000) = withContext(Dispatchers.Main) {
        val webView = activeTab?.webView ?: return@withContext
        val deadline = SystemClock.uptimeMillis() + timeoutMs
        while (SystemClock.uptimeMillis() < deadline) {
            val ready = decodeJsString(evaluateJs(webView, "document.readyState")) ?: ""
            if (activeTab?.isLoading != true && ready == "complete") break
            delay(200)
        }
        var last = ""
        var stable = 0
        var spent = 0L
        while (spent < 2600) {
            val sig = decodeJsString(
                evaluateJs(
                    webView,
                    "location.href+'|'+(document.body?document.body.innerText.length:0)"
                )
            ) ?: ""
            if (sig == last) stable++ else {
                stable = 0
                last = sig
            }
            if (stable >= 2) break
            delay(250)
            spent += 250
        }
        delay(120)
    }

    private suspend fun pageSignature(webView: WebView): String? = decodeJsString(
        evaluateJs(
            webView,
            "location.href+'|'+(document.body?document.body.innerText.length:0)+'|'+" +
                "(document.querySelectorAll('[data-bbref]').length)"
        )
    )

    private suspend fun resolveTapTarget(
        webView: WebView,
        safeRef: String,
        scroll: Boolean,
        selectAll: Boolean = false
    ): TapTarget? {
        val raw = evaluateJs(webView, tapTargetJs(safeRef, scroll, selectAll))
            ?: return null
        val target = runCatching { gson.fromJson(raw, TapTarget::class.java) }.getOrNull()
        return if (target?.ok == true) target else null
    }

    /** Sends a genuine touch tap. Returns false if it cannot be mapped. */
    private suspend fun tapAt(webView: WebView, cssX: Float, cssY: Float, innerWidth: Float): Boolean {
        val viewWidth = webView.width
        if (viewWidth <= 0 || innerWidth <= 0f) return false
        val scale = viewWidth.toFloat() / innerWidth
        val x = cssX * scale
        val y = cssY * scale
        if (x < 0f || y < 0f || x > viewWidth || y > webView.height) return false

        webView.requestFocus()
        val downTime = SystemClock.uptimeMillis()
        val down = MotionEvent.obtain(downTime, downTime, MotionEvent.ACTION_DOWN, x, y, 0)
        down.source = InputDevice.SOURCE_TOUCHSCREEN
        webView.dispatchTouchEvent(down)
        down.recycle()
        delay(70)
        val up = MotionEvent.obtain(
            downTime,
            SystemClock.uptimeMillis(),
            MotionEvent.ACTION_UP,
            x,
            y,
            0
        )
        up.source = InputDevice.SOURCE_TOUCHSCREEN
        webView.dispatchTouchEvent(up)
        up.recycle()
        return true
    }

    private fun pressEnter(webView: WebView) {
        val now = SystemClock.uptimeMillis()
        webView.dispatchKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER, 0))
        webView.dispatchKeyEvent(
            KeyEvent(now, now + 20, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER, 0)
        )
    }

    private fun highlight(webView: WebView, safeRef: String) {
        val js = "(function(){var el=(window.__bbRefs||{})[\"$safeRef\"];" +
            "if(!el) el=document.querySelector('[data-bbref=\"$safeRef\"]');" +
            "if(!el) return;" +
            "try{el.style.setProperty('outline','3px solid #8AB4F8','important');" +
            "el.style.setProperty('outline-offset','2px','important');" +
            "setTimeout(function(){el.style.removeProperty('outline');" +
            "el.style.removeProperty('outline-offset');},900);}catch(e){}})()"
        webView.evaluateJavascript(js, null)
    }

    fun normalizeUrl(input: String): String {
        val s = input.trim()
        if (s.startsWith("http://") || s.startsWith("https://")) return s
        if (s.contains(".") && !s.contains(" ")) return "https://$s"
        return "https://www.google.com/search?q=" + java.net.URLEncoder.encode(s, "UTF-8")
    }

    private suspend fun evaluateJs(webView: WebView, js: String): String? =
        withTimeoutOrNull(10_000) {
            suspendCancellableCoroutine { cont ->
                webView.post {
                    webView.evaluateJavascript(js) { result ->
                        if (cont.isActive) cont.resume(result)
                    }
                }
            }
        }

    private fun decodeJsString(result: String?): String? {
        if (result == null || result == "null") return null
        val trimmed = result.trim()
        if (trimmed.startsWith("\"")) {
            return runCatching { gson.fromJson(trimmed, String::class.java) }.getOrNull()
        }
        // Booleans/numbers come back unquoted; return them as text.
        return trimmed
    }

    // -----------------------------------------------------------------
    // Injected JavaScript
    // -----------------------------------------------------------------

    private fun pageProbeJs(): String = """
        (function(){
          var W = window;
          var reg = W.__bbRefs || (W.__bbRefs = {});
          var counter = W.__bbRefCounter || 0;
          var out = [];
          var more = 0;
          var LIMIT = 90;

          function roleOf(el){
            var tag=(el.tagName||'').toLowerCase();
            var r=(el.getAttribute&&el.getAttribute('role'))||'';
            if(r) return r;
            if(tag==='a') return 'link';
            if(tag==='button'||tag==='summary') return 'button';
            if(tag==='textarea') return 'textbox';
            if(tag==='select') return 'combobox';
            if(tag==='input'){
              var t=(el.type||'text').toLowerCase();
              if(t==='checkbox') return 'checkbox';
              if(t==='radio') return 'radio';
              if(t==='search') return 'searchbox';
              if(t==='password') return 'password';
              if(t==='file') return 'file';
              if(t==='submit'||t==='button'||t==='reset'||t==='image') return 'button';
              return 'textbox';
            }
            if(el.isContentEditable) return 'textbox';
            return 'clickable';
          }

          function nameOf(el){
            var t='';
            try{ t=el.getAttribute('aria-label')||''; }catch(e){}
            if(!t){
              try{
                var ids=(el.getAttribute('aria-labelledby')||'').split(/\s+/);
                var doc=el.ownerDocument||document;
                var parts=[];
                for(var i=0;i<ids.length;i++){
                  var n=ids[i]?doc.getElementById(ids[i]):null;
                  if(n&&n.innerText) parts.push(n.innerText);
                }
                t=parts.join(' ');
              }catch(e){}
            }
            if(!t&&el.id){
              try{
                var doc2=el.ownerDocument||document;
                var lab=doc2.querySelector('label[for="'+el.id+'"]');
                if(lab&&lab.innerText) t=lab.innerText;
              }catch(e){}
            }
            if(!t){
              try{
                var wrap=el.closest&&el.closest('label');
                if(wrap&&wrap.innerText) t=wrap.innerText;
              }catch(e){}
            }
            if(!t) t=el.getAttribute('placeholder')||'';
            if(!t) t=el.getAttribute('title')||'';
            if(!t) t=el.getAttribute('alt')||'';
            if(!t) t=el.getAttribute('name')||'';
            var tag=(el.tagName||'').toLowerCase();
            if(!t&&(tag==='button'||tag==='a'||tag==='summary'||tag==='label')) t=el.innerText||'';
            if(!String(t||'').trim()){
              try{ var img=el.querySelector&&el.querySelector('img[alt]'); if(img) t=img.getAttribute('alt')||''; }catch(e){}
            }
            if(!String(t||'').trim()){
              try{ var svgt=el.querySelector&&el.querySelector('svg title'); if(svgt) t=svgt.textContent||''; }catch(e){}
            }
            if(!String(t||'').trim()){
              try{ t=el.textContent||''; }catch(e){}
            }
            if(!String(t||'').trim()&&tag==='a'){
              // Icon-only links still need a usable label: use the URL path.
              try{
                var href=el.getAttribute('href')||'';
                var seg=href.split(/[?#]/)[0].split('/').filter(Boolean).pop()||href;
                t=decodeURIComponent(seg).replace(/[_-]+/g,' ');
              }catch(e){}
            }
            return String(t||'').replace(/\s+/g,' ').trim().slice(0,70);
          }

          function valueOf(el){
            try{
              var tag=(el.tagName||'').toLowerCase();
              var type=(el.type||'').toLowerCase();
              if(tag==='select'){
                var o=el.options&&el.selectedIndex>=0?el.options[el.selectedIndex]:null;
                return o?String(o.text||o.value||'').replace(/\s+/g,' ').slice(0,60):'';
              }
              if(tag==='input'||tag==='textarea'){
                if(type==='password') return el.value?'••••':'';
                if(type==='file') return el.files&&el.files.length?String(el.files[0].name):'';
                if(type==='checkbox'||type==='radio') return '';
                return String(el.value||'').replace(/\s+/g,' ').slice(0,70);
              }
              if(el.isContentEditable) return String(el.innerText||'').replace(/\s+/g,' ').slice(0,70);
            }catch(e){}
            return '';
          }

          function extraOf(el){
            var parts=[];
            try{
              var tag=(el.tagName||'').toLowerCase();
              var type=(el.type||'').toLowerCase();
              if(tag==='input'&&type) parts.push(type);
              if((type==='checkbox'||type==='radio')&&el.checked!==undefined) parts.push(el.checked?'checked':'unchecked');
              if(el.disabled) parts.push('disabled');
              var ex=el.getAttribute('aria-expanded');
              if(ex) parts.push('expanded='+ex);
              var h=el.getAttribute('href');
              if(h&&h.indexOf('javascript:')!==0) parts.push('href='+h.slice(0,70));
            }catch(e){}
            return parts.join(', ');
          }

          function candidate(el){
            try{
              var tag=(el.tagName||'').toLowerCase();
              var role=((el.getAttribute&&el.getAttribute('role'))||'').toLowerCase();
              if(tag==='a'&&el.hasAttribute('href')) return true;
              if(tag==='button'||tag==='textarea'||tag==='select'||tag==='summary') return true;
              if(tag==='input'&&(el.type||'').toLowerCase()!=='hidden') return true;
              if(el.isContentEditable) return true;
              if(el.hasAttribute&&el.hasAttribute('onclick')) return true;
              return ['button','link','textbox','checkbox','radio','switch','tab','menuitem','option','combobox','searchbox','slider'].indexOf(role)>=0;
            }catch(e){ return false; }
          }

          function visible(el,r){
            if(!r||r.width<3||r.height<3) return false;
            try{
              if(el.getAttribute&&el.getAttribute('aria-hidden')==='true') return false;
              var s=(el.ownerDocument.defaultView||window).getComputedStyle(el);
              if(s.display==='none'||s.visibility==='hidden'||parseFloat(s.opacity||'1')<0.05) return false;
            }catch(e){}
            if(el.checkVisibility){
              try{ if(!el.checkVisibility({checkOpacity:true,checkVisibilityCSS:true})) return false; }catch(e){}
            }
            return true;
          }

          function walk(root,depth){
            if(depth>6||out.length>400) return;
            var nodes;
            try{ nodes=root.querySelectorAll('*'); }catch(e){ return; }
            for(var i=0;i<nodes.length;i++){
              if(out.length>400) return;
              var el=nodes[i];
              try{
                if(candidate(el)){
                  var r=el.getBoundingClientRect();
                  if(visible(el,r)){
                    if(out.length>=LIMIT){ more++; }
                    else{
                      var ref=el.getAttribute('data-bbref');
                      if(!ref){
                        ref='e'+(counter++);
                        el.setAttribute('data-bbref',ref);
                      }
                      reg[ref]=el;
                      out.push({
                        ref:ref,
                        role:roleOf(el),
                        name:nameOf(el),
                        value:valueOf(el),
                        extra:extraOf(el),
                        offscreen:(r.bottom<0||r.top>(W.innerHeight||0)),
                        disabled:!!el.disabled
                      });
                    }
                  }
                }
                if(el.shadowRoot){ walk(el.shadowRoot,depth+1); }
                var tg=(el.tagName||'').toLowerCase();
                if(tg==='iframe'||tg==='frame'){
                  var d=null;
                  try{ d=el.contentDocument; }catch(e){}
                  if(d) walk(d,depth+1);
                }
              }catch(e){}
            }
          }

          walk(document,0);
          W.__bbRefCounter=counter;
          // Show what the user can actually see first; DOM order otherwise
          // floods the list with nav/footer links on big pages.
          out.sort(function(a,b){ return (a.offscreen?1:0)-(b.offscreen?1:0); });

          var doc=document;
          var main=doc.querySelector('article')||doc.querySelector('main')||doc.body;
          var text=main?(main.innerText||main.textContent||''):'';
          text=String(text).replace(/\n{2,}/g,'\n').replace(/[ \t]{2,}/g,' ').trim().slice(0,3000);

          return {
            url:String(location.href||''),
            title:String(doc.title||''),
            scrollY:Math.round(W.scrollY||0),
            scrollHeight:Math.round((doc.documentElement&&doc.documentElement.scrollHeight)||0),
            innerHeight:Math.round(W.innerHeight||0),
            innerWidth:Math.round(W.innerWidth||0),
            readyState:String(doc.readyState||''),
            elements:out,
            moreCount:more,
            text:text
          };
        })()
    """.trimIndent()

    private fun tapTargetJs(safeRef: String, scroll: Boolean, selectAll: Boolean): String = """
        (function(){
          var el=(window.__bbRefs||{})["$safeRef"];
          if(!el||!el.isConnected) el=document.querySelector('[data-bbref="$safeRef"]');
          if(!el) return {ok:false, reason:'not found'};
          try{ ${if (scroll) "el.scrollIntoView({block:'center',inline:'center',behavior:'instant'});" else ""} }catch(e){}
          try{ el.focus({preventScroll:true}); }catch(e){ try{ el.focus(); }catch(e2){} }
          ${if (selectAll) "try{ if(el.tagName==='INPUT'||el.tagName==='TEXTAREA'){ if(el.setSelectionRange) el.setSelectionRange(0,(el.value||'').length); } else if(el.isContentEditable){ var rg=document.createRange(); rg.selectNodeContents(el); var sel=window.getSelection(); sel.removeAllRanges(); sel.addRange(rg); } }catch(e){}" else ""}
          var r=el.getBoundingClientRect();
          var x=r.left+r.width/2;
          var y=r.top+r.height/2;
          var top=null;
          try{ top=document.elementFromPoint(x,y); }catch(e){}
          var covered='';
          if(top&&top!==el&&!el.contains(top)) covered=(top.tagName||'').toLowerCase();
          var nm=el.getAttribute('aria-label')||el.getAttribute('placeholder')||el.innerText||el.getAttribute('name')||'';
          nm=String(nm).replace(/\s+/g,' ').trim().slice(0,50);
          return {ok:true, x:x, y:y, innerWidth:(window.innerWidth||0), name:nm, covered:covered};
        })()
    """.trimIndent()

    private fun scrollJs(dir: String): String = """
        (function(){
          var step=Math.round((window.innerHeight||600)*0.85);
          var delta='$dir'==='up'?-step:step;
          var x=Math.round((window.innerWidth||360)/2);
          var y=Math.round((window.innerHeight||600)/2);
          var el=null;
          try{ el=document.elementFromPoint(x,y); }catch(e){}
          var target=null;
          while(el){
            try{
              var s=getComputedStyle(el);
              if((s.overflowY==='auto'||s.overflowY==='scroll')&&el.scrollHeight>el.clientHeight+20){target=el;break;}
            }catch(e){}
            el=el.parentElement;
          }
          if(target){ target.scrollBy(0,delta); }
          else { window.scrollBy(0,delta); }
          return {
            y:Math.round(window.scrollY||0),
            inner:Math.round(window.innerHeight||0),
            total:Math.round((document.documentElement&&document.documentElement.scrollHeight)||0)
          };
        })()
    """.trimIndent()
}

data class ActionOutcome(val success: Boolean, val output: String)
