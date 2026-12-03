package com.browserbro.app

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.browserbro.app.ai.AgentLoop
import com.browserbro.app.ai.AiAction
import com.browserbro.app.ai.AiEngine
import com.browserbro.app.ai.ChatMessage
import com.browserbro.app.ai.GeminiEngine
import com.browserbro.app.ai.Role
import com.browserbro.app.browser.BrowserController
import com.browserbro.app.browser.HOME_URL
import com.browserbro.app.browser.BrowserTab
import com.browserbro.app.data.BookmarkEntity
import com.browserbro.app.data.BrowserDao
import com.browserbro.app.data.BrowserDatabase
import com.browserbro.app.data.HistoryEntity
import com.google.gson.Gson
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient

/**
 * Central state holder. Owns the browser controller and the AI agent loop,
 * and bridges them to the UI via StateFlows.
 */
class BrowserViewModel(app: Application) : AndroidViewModel(app) {

    private val dao: BrowserDao = BrowserDatabase.get(app).browserDao()

    private val http = OkHttpClient.Builder()
        .connectTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
        .readTimeout(60, java.util.concurrent.TimeUnit.SECONDS)
        .build()

    private val engine: AiEngine = GeminiEngine(http, Gson())
    val browser = BrowserController(app)

    private val _tabs = MutableStateFlow<List<BrowserTab>>(emptyList())
    val tabs: StateFlow<List<BrowserTab>> = _tabs.asStateFlow()

    private val _desktopMode = MutableStateFlow(browser.isDesktopMode)
    val desktopMode: StateFlow<Boolean> = _desktopMode.asStateFlow()

    private val _bookmarkedUrls = MutableStateFlow<Set<String>>(emptySet())
    val bookmarkedUrls: StateFlow<Set<String>> = _bookmarkedUrls.asStateFlow()

    private val _activeTabId = MutableStateFlow<String?>(null)
    val activeTabId: StateFlow<String?> = _activeTabId.asStateFlow()

    private val _messages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()

    private val _showChat = MutableStateFlow(true)
    val showChat: StateFlow<Boolean> = _showChat.asStateFlow()

    private val _showSettings = MutableStateFlow(false)
    val showSettings: StateFlow<Boolean> = _showSettings.asStateFlow()

    val agent: AgentLoop = AgentLoop(
        engine = engine,
        browser = browser,
        onMessage = { msg -> _messages.value = _messages.value + msg },
        onActionResult = { /* could surface toasts here */ }
    )

    init {
        com.browserbro.app.ai.SharedPrefsHolder.init(app)
        // Start with one blank tab.
        newTab()
        viewModelScope.launch {
            _bookmarkedUrls.value = dao.getAllBookmarks().map { it.url }.toSet()
        }
    }

    fun setDesktopMode(enabled: Boolean) {
        browser.setDesktopMode(enabled)
        _desktopMode.value = enabled
    }

    fun newTab(url: String = HOME_URL, incognito: Boolean = false) {
        val tab = browser.newTab(url, incognito)
        _activeTabId.value = tab.id
        refreshTabs()
    }

    /** Navigate the active tab; turns free text into a Google search. */
    fun navigate(input: String) {
        val tab = browser.active ?: return
        val target = browser.normalizeUrl(input)
        tab.url = target
        tab.webView?.loadUrl(target)
        refreshTabs()
    }

    fun refreshTabs() {
        _tabs.value = browser.tabList
    }

    fun selectTab(tab: BrowserTab) {
        browser.activate(tab)
        _activeTabId.value = tab.id
    }

    fun closeTab(tab: BrowserTab) {
        browser.closeTab(tab)
        if (browser.tabList.isEmpty()) {
            // Chrome never leaves you with zero tabs.
            newTab()
            return
        }
        refreshTabs()
        _activeTabId.value = browser.active?.id
    }

    fun toggleChat() {
        _showChat.value = !_showChat.value
    }

    fun openSettings() { _showSettings.value = true }
    fun closeSettings() { _showSettings.value = false }

    fun onPageFinished(tab: BrowserTab, url: String, title: String) {
        browser.onUrlChanged(tab, url, title)
        // Record history (skip incognito and internal pages).
        if (!tab.isIncognito && url.isNotBlank() && !url.startsWith("chrome://")) {
            viewModelScope.launch {
                dao.addHistory(HistoryEntity(url = url, title = title.ifBlank { url }, visitedAt = System.currentTimeMillis()))
            }
        }
        refreshTabs()
    }

    fun sendMessage(text: String) {
        agent.run(text)
    }

    fun approveAction(action: AiAction) { agent.approve(action) }
    fun denyAction(action: AiAction) { agent.deny(action) }
    fun stopAgent() { agent.stop() }

    // ---------- Bookmarks ----------
    fun toggleBookmark(url: String, title: String) {
        viewModelScope.launch { toggleBookmarkNow(url, title) }
    }

    /** Awaitable bookmark toggle, used when a sheet must refresh right after. */
    suspend fun toggleBookmarkNow(url: String, title: String) {
        val existing = dao.getBookmarkByUrl(url)
        if (existing == null) {
            dao.addBookmark(BookmarkEntity(url = url, title = title.ifBlank { url }, createdAt = System.currentTimeMillis()))
        } else {
            dao.deleteBookmarkByUrl(url)
        }
        _bookmarkedUrls.value = dao.getAllBookmarks().map { it.url }.toSet()
    }

    suspend fun getBookmarks(): List<BookmarkEntity> = dao.getAllBookmarks()
    suspend fun getHistory(): List<HistoryEntity> = dao.getAllHistory()

    fun clearHistory() {
        viewModelScope.launch { dao.clearHistory() }
    }
}
