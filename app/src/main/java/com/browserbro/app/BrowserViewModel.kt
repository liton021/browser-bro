package com.browserbro.app

import android.app.Application
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Environment
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.browserbro.app.ai.AgentLoop
import com.browserbro.app.ai.AiAction
import com.browserbro.app.ai.AiEngine
import com.browserbro.app.ai.ChatMessage
import com.browserbro.app.ai.MultiProviderEngine
import com.browserbro.app.ai.PageSnapshot
import com.browserbro.app.ai.PageSnapshotStore
import com.browserbro.app.ai.Role
import com.browserbro.app.ai.AiProviderStore
import com.browserbro.app.ai.Prefs
import com.browserbro.app.browser.BrowserController
import com.browserbro.app.browser.DownloadItem
import com.browserbro.app.browser.DownloadRecord
import com.browserbro.app.browser.DownloadRequest
import com.browserbro.app.browser.DownloadState
import com.browserbro.app.browser.DownloadStore
import com.browserbro.app.browser.HOME_URL
import com.browserbro.app.browser.BrowserTab
import com.browserbro.app.data.BookmarkEntity
import com.browserbro.app.data.BrowserDao
import com.browserbro.app.data.BrowserDatabase
import com.browserbro.app.data.ConversationEntity
import com.browserbro.app.data.HistoryEntity
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.io.File

/**
 * Central state holder. Owns the browser controller and the AI agent loop,
 * and bridges them to the UI via StateFlows.
 */
class BrowserViewModel(app: Application) : AndroidViewModel(app) {

    private val onboardingPrefs = "browser_bro_prefs"
    private val keyOnboardingComplete = "onboarding_complete"
    private val keyUserName = "user_name"

    private val dao: BrowserDao = BrowserDatabase.get(app).browserDao()

    private val http = OkHttpClient.Builder()
        .connectTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
        .readTimeout(180, java.util.concurrent.TimeUnit.SECONDS)
        .build()

    private val engine: AiEngine = MultiProviderEngine(http, Gson())
    val browser = BrowserController(app)

    private val _tabs = MutableStateFlow<List<BrowserTab>>(emptyList())
    val tabs: StateFlow<List<BrowserTab>> = _tabs.asStateFlow()

    private val _desktopMode = MutableStateFlow(browser.isDesktopMode)
    val desktopMode: StateFlow<Boolean> = _desktopMode.asStateFlow()

    private val _activeAi = MutableStateFlow<com.browserbro.app.ai.AiProvider?>(null)
    val activeAi: StateFlow<com.browserbro.app.ai.AiProvider?> = _activeAi.asStateFlow()

    private val _bookmarkedUrls = MutableStateFlow<Set<String>>(emptySet())
    val bookmarkedUrls: StateFlow<Set<String>> = _bookmarkedUrls.asStateFlow()

    private val downloadStore = DownloadStore(app)
    private val _downloads = MutableStateFlow<List<DownloadItem>>(emptyList())
    val downloads: StateFlow<List<DownloadItem>> = _downloads.asStateFlow()
    private val _pendingDownload = MutableStateFlow<DownloadRequest?>(null)
    val pendingDownload: StateFlow<DownloadRequest?> = _pendingDownload.asStateFlow()

    private val _activeTabId = MutableStateFlow<String?>(null)
    val activeTabId: StateFlow<String?> = _activeTabId.asStateFlow()

    private val _messages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()

    private val _showChat = MutableStateFlow(false)
    val showChat: StateFlow<Boolean> = _showChat.asStateFlow()

    private val _showSettings = MutableStateFlow(false)
    val showSettings: StateFlow<Boolean> = _showSettings.asStateFlow()

    private val _onboardingComplete = MutableStateFlow(false)
    val onboardingComplete: StateFlow<Boolean> = _onboardingComplete.asStateFlow()

    /** Page thumbnails shown as cards in the chat. */
    private val snapshotStore = PageSnapshotStore()
    private val _snapshots = MutableStateFlow<List<PageSnapshot>>(emptyList())
    val snapshots: StateFlow<List<PageSnapshot>> = _snapshots.asStateFlow()

    // ---------- Chat history (persisted conversations) ----------
    private val chatGson = Gson()
    private val chatListType = object : TypeToken<List<ChatMessage>>() {}.type
    private var conversationId = AiProviderStore.newId()
    private var conversationCreatedAt = System.currentTimeMillis()
    private var persistJob: Job? = null

    private val _conversations = MutableStateFlow<List<ConversationEntity>>(emptyList())
    val conversations: StateFlow<List<ConversationEntity>> = _conversations.asStateFlow()

    // --- AI-first shell state -------------------------------------------
    /** Inline browser panel visibility (collapsed by default, per design). */
    private val _showInlineBrowser = MutableStateFlow(false)
    val showInlineBrowser: StateFlow<Boolean> = _showInlineBrowser.asStateFlow()

    private val _inlineBrowserExpanded = MutableStateFlow(false)
    val inlineBrowserExpanded: StateFlow<Boolean> = _inlineBrowserExpanded.asStateFlow()

    /** True once the user opens the panel themselves; auto-collapse then stops. */
    private val _panelPinned = MutableStateFlow(false)
    val panelPinned: StateFlow<Boolean> = _panelPinned.asStateFlow()

    /** Set when the user asks for the full browser UI. */
    private val _showFullBrowser = MutableStateFlow(false)
    val showFullBrowser: StateFlow<Boolean> = _showFullBrowser.asStateFlow()

    /** Address the full browser should open next, if any. */
    private val _pendingBrowserUrl = MutableStateFlow<String?>(null)
    val pendingBrowserUrl: StateFlow<String?> = _pendingBrowserUrl.asStateFlow()

    val userName: String get() = Prefs.get(onboardingPrefs, keyUserName, "")

    val agent: AgentLoop = AgentLoop(
        engine = engine,
        browser = browser,
        onMessage = { msg ->
            _messages.value = _messages.value + msg
            schedulePersist()
        },
        onActionResult = { result ->
            // A handoff means the human must use the page, so get the chat out
            // of the way instead of covering the site.
            if (result.action is AiAction.Handoff) _showChat.value = false
        },
        userName = { userName }
    )

    init {
        com.browserbro.app.ai.SharedPrefsHolder.init(app)
        _activeAi.value = com.browserbro.app.ai.AiProviderStore.activeProvider()
        // First launch shows the Cosmos setup flow until it has been finished
        // (or a provider already exists from before onboarding was added).
        _onboardingComplete.value =
            Prefs.get(onboardingPrefs, keyOnboardingComplete, "") == "1" ||
                AiProviderStore.all().isNotEmpty()
        browser.onDownloadRequested = { request -> _pendingDownload.value = request }
        // Capture a thumbnail whenever the AI finishes a page, so the chat can
        // show a real card for what it looked at.
        browser.onPageLoaded = { tab ->
            val wv = tab.webView
            if (wv != null && tab.url.isNotBlank() && tab.url != HOME_URL) {
                viewModelScope.launch(Dispatchers.Main) {
                    val shot = runCatching {
                        val bmp = Bitmap.createBitmap(
                            wv.width.coerceAtLeast(1),
                            wv.height.coerceAtLeast(1),
                            Bitmap.Config.RGB_565
                        )
                        val canvas = android.graphics.Canvas(bmp)
                        wv.draw(canvas)
                        bmp
                    }.getOrNull()
                    if (shot != null) {
                        snapshotStore.add(PageSnapshot.capture(shot, tab.url, tab.title))
                        shot.recycle()
                        _snapshots.value = snapshotStore.all()
                    }
                }
            }
        }
        // Start with one blank tab.
        newTab()
        viewModelScope.launch {
            _bookmarkedUrls.value = dao.getAllBookmarks().map { it.url }.toSet()
        }
        // Bring back the thread the user was last reading.
        viewModelScope.launch(Dispatchers.IO) {
            _conversations.value = dao.getConversations()
            val latest = _conversations.value.firstOrNull()
            if (latest != null) openConversation(latest.id)
        }
        viewModelScope.launch(Dispatchers.IO) {
            refreshDownloadsNow()
            // Live progress only while something is actually downloading.
            while (true) {
                delay(2000)
                val active = _downloads.value.any {
                    it.state == DownloadState.PENDING ||
                        it.state == DownloadState.RUNNING ||
                        it.state == DownloadState.PAUSED
                }
                if (active) refreshDownloadsNow()
            }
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

    /** Show the native Cosmos home screen in the active tab. */
    fun goHome() {
        val tab = browser.active ?: return
        tab.url = HOME_URL
        tab.title = ""
        // Clear any loaded page; the home screen is drawn natively.
        tab.webView?.loadUrl("about:blank")
        refreshTabs()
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

    /** Called when the user finishes the first-run setup flow. */
    fun completeOnboarding(name: String) {
        Prefs.set(onboardingPrefs, keyUserName, name.trim())
        Prefs.set(onboardingPrefs, keyOnboardingComplete, "1")
        refreshActiveAi()
        _onboardingComplete.value = true
    }

    fun toggleChat() {
        _showChat.value = !_showChat.value
    }

    fun openChat() { _showChat.value = true }
    fun closeChat() { _showChat.value = false }

    // ---------- AI-first shell (inline browser) ----------

    /** Opens the inline panel; the tab itself lives on in the background. */
    fun showBrowserPanel(expand: Boolean = false, pinned: Boolean = false) {
        _showInlineBrowser.value = true
        if (expand) _inlineBrowserExpanded.value = true
        if (pinned) _panelPinned.value = true
    }

    fun hideBrowserPanel() {
        // Closing the panel only hides it: the tab keeps running so the AI can
        // pick the page up again whenever it needs to.
        _showInlineBrowser.value = false
        _inlineBrowserExpanded.value = false
        _panelPinned.value = false
    }

    fun toggleBrowserPanelExpanded() {
        if (!_showInlineBrowser.value) {
            _showInlineBrowser.value = true
            _inlineBrowserExpanded.value = true
            _panelPinned.value = true
            return
        }
        _inlineBrowserExpanded.value = !_inlineBrowserExpanded.value
        // A deliberate drag/tap means the user is in charge from now on.
        _panelPinned.value = _inlineBrowserExpanded.value
    }

    fun openFullBrowser() { _showFullBrowser.value = true }
    fun closeFullBrowser() {
        _showFullBrowser.value = false
        _pendingBrowserUrl.value = null
    }

    /** Opens the full browser on a specific address (used by "Open in browser"). */
    fun openFullBrowserAt(url: String) {
        if (url.isNotBlank()) navigate(url)
        _pendingBrowserUrl.value = url
        _showFullBrowser.value = true
    }

    /**
     * Picks up agent activity: while the AI works the inline browser appears so
     * the user can watch it, and it stays collapsed once the answer is in.
     */
    fun onAgentActivityChanged(running: Boolean) {
        if (running) {
            _showInlineBrowser.value = true
            _inlineBrowserExpanded.value = true
        } else if (!_panelPinned.value) {
            // Keep the panel (and its tab) around, just shrink it down, unless
            // the user opened it themselves and wants to keep watching.
            _inlineBrowserExpanded.value = false
        }
    }

    /** Live step timeline of the running agent. */
    val agentSteps: kotlinx.coroutines.flow.StateFlow<List<com.browserbro.app.ai.AgentStep>>
        get() = agent.steps

    /** Last agent failure, shown with a retry action in the chat. */
    val agentError: StateFlow<String?> get() = agent.lastError

    private val _lastPrompt = MutableStateFlow("")

    fun retryLastPrompt() {
        agent.clearError()
        val prompt = _lastPrompt.value
        if (prompt.isNotBlank()) sendMessage(prompt)
    }

    fun dismissAgentError() { agent.clearError() }

    /** Re-reads the active provider/model after Settings or the picker changes it. */
    fun refreshActiveAi() {
        _activeAi.value = com.browserbro.app.ai.AiProviderStore.activeProvider()
    }

    /** Changes how deeply the active provider reasons before acting. */
    fun setThinkingLevel(level: com.browserbro.app.ai.ThinkingLevel) {
        val provider = com.browserbro.app.ai.AiProviderStore.activeProvider() ?: return
        com.browserbro.app.ai.AiProviderStore.setThinkingLevel(provider.id, level)
        _activeAi.value = com.browserbro.app.ai.AiProviderStore.activeProvider()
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
        // "Open example.com" / "go to youtube" -> let the agent browse, and make
        // the inline panel visible so the user can watch the AI work.
        val lower = text.trim().lowercase()
        val looksLikeBrowse = lower.startsWith("open ") ||
            lower.startsWith("go to ") ||
            lower.startsWith("visit ") ||
            lower.startsWith("browse ")
        if (looksLikeBrowse) showBrowserPanel(expand = true)
        _lastPrompt.value = text
        agent.run(text)
    }

    /** Starts a fresh thread, saving the current one into chat history first. */
    fun clearChat() {
        stopAgent()
        viewModelScope.launch(Dispatchers.IO) {
            persistConversationNow()
            withContext(Dispatchers.Main) {
                conversationId = AiProviderStore.newId()
                conversationCreatedAt = System.currentTimeMillis()
                _messages.value = emptyList()
                snapshotStore.clear()
                _snapshots.value = emptyList()
                agent.reset()
            }
            _conversations.value = dao.getConversations()
        }
    }

    /** Opens a saved thread and restores the agent's context for follow-ups. */
    fun openConversation(id: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val entity = dao.getConversation(id) ?: return@launch
            val restored = runCatching {
                chatGson.fromJson<List<ChatMessage>>(entity.messagesJson, chatListType)
            }.getOrNull().orEmpty()
            withContext(Dispatchers.Main) {
                stopAgent()
                conversationId = entity.id
                conversationCreatedAt = entity.createdAt
                _messages.value = restored
                snapshotStore.clear()
                _snapshots.value = emptyList()
                agent.restoreContext(restored)
            }
        }
    }

    fun deleteConversation(id: String) {
        viewModelScope.launch(Dispatchers.IO) {
            dao.deleteConversation(id)
            _conversations.value = dao.getConversations()
            if (id == conversationId) {
                withContext(Dispatchers.Main) {
                    stopAgent()
                    conversationId = AiProviderStore.newId()
                    conversationCreatedAt = System.currentTimeMillis()
                    _messages.value = emptyList()
                    snapshotStore.clear()
                    _snapshots.value = emptyList()
                    agent.reset()
                }
            }
        }
    }

    /** Debounced so a fast stream of agent steps doesn't hammer the database. */
    private fun schedulePersist() {
        persistJob?.cancel()
        persistJob = viewModelScope.launch(Dispatchers.IO) {
            delay(500)
            persistConversationNow()
        }
    }

    private suspend fun persistConversationNow() {
        val current = _messages.value
        if (current.isEmpty()) return
        val title = current.firstOrNull { it.role == Role.USER }
            ?.text?.lineSequence()?.firstOrNull { it.isNotBlank() }
            ?.trim()?.take(60)
            ?.ifBlank { null } ?: "New chat"
        val now = System.currentTimeMillis()
        runCatching {
            dao.upsertConversation(
                ConversationEntity(
                    id = conversationId,
                    title = title,
                    messagesJson = chatGson.toJson(current, chatListType),
                    createdAt = conversationCreatedAt,
                    updatedAt = now
                )
            )
            _conversations.value = dao.getConversations()
        }
    }

    /** Opens a page from a chat page card, keeping it inside the inline panel. */
    fun openSnapshot(url: String) {
        navigate(url)
        showBrowserPanel(expand = true)
    }

    fun approveAction(action: AiAction) { agent.approve(action) }
    fun allowAllActions() { agent.approveAll() }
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

    // ---------- Downloads ----------

    fun dismissPendingDownload() {
        _pendingDownload.value = null
    }

    /**
     * Hand a WebView download to the system DownloadManager. Files land in
     * Downloads/BrowserBro/ so they show up in the phone's Files app too.
     */
    fun enqueueDownload(request: DownloadRequest) {
        _pendingDownload.value = null
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val dm = getApplication<Application>()
                    .getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                val fileName = uniqueDownloadName(request.fileName)
                val dmRequest = DownloadManager.Request(Uri.parse(request.url)).apply {
                    setTitle(fileName)
                    setDescription(request.url)
                    setMimeType(request.mimeType)
                    setNotificationVisibility(
                        DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED
                    )
                    setAllowedOverMetered(true)
                    setAllowedOverRoaming(true)
                    if (request.cookies.isNotBlank()) {
                        addRequestHeader("Cookie", request.cookies)
                    }
                    if (request.userAgent.isNotBlank()) {
                        addRequestHeader("User-Agent", request.userAgent)
                    }
                    setDestinationInExternalPublicDir(
                        Environment.DIRECTORY_DOWNLOADS,
                        "BrowserBro/$fileName"
                    )
                }
                val id = dm.enqueue(dmRequest)
                downloadStore.add(
                    DownloadRecord(
                        id = id,
                        url = request.url,
                        fileName = fileName,
                        mimeType = request.mimeType,
                        startedAt = System.currentTimeMillis()
                    )
                )
            } catch (e: Exception) {
                // Nothing to show in the list; DownloadManager itself failed.
            }
            refreshDownloadsNow()
        }
    }

    /** Reads live status/progress for every stored download. */
    suspend fun refreshDownloadsNow() {
        val records = downloadStore.all()
        if (records.isEmpty()) {
            _downloads.value = emptyList()
            return
        }
        val dm = getApplication<Application>()
            .getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager

        val byId = mutableMapOf<Long, DownloadItem>()
        runCatching {
            val cursor = dm.query(DownloadManager.Query().setFilterById(*records.map { it.id }.toLongArray()))
            cursor?.use { c ->
                val idIdx = c.getColumnIndex(DownloadManager.COLUMN_ID)
                val statusIdx = c.getColumnIndex(DownloadManager.COLUMN_STATUS)
                val doneIdx = c.getColumnIndex(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
                val totalIdx = c.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
                while (c.moveToNext()) {
                    val id = if (idIdx >= 0) c.getLong(idIdx) else continue
                    val record = records.firstOrNull { it.id == id } ?: continue
                    val status = if (statusIdx >= 0) c.getInt(statusIdx) else -1
                    val done = if (doneIdx >= 0) c.getLong(doneIdx) else 0L
                    val total = if (totalIdx >= 0) c.getLong(totalIdx) else -1L
                    val progress = if (total > 0) ((done * 100) / total).toInt() else 0
                    byId[id] = DownloadItem(
                        id = id,
                        fileName = record.fileName,
                        url = record.url,
                        mimeType = record.mimeType,
                        state = status.toDownloadState(),
                        progress = progress.coerceIn(0, 100),
                        sizeBytes = total,
                        startedAt = record.startedAt
                    )
                }
            }
        }

        // Keep the store's order (newest first) and mark vanished IDs as missing.
        _downloads.value = records.map { record ->
            byId[record.id] ?: DownloadItem(
                id = record.id,
                fileName = record.fileName,
                url = record.url,
                mimeType = record.mimeType,
                state = DownloadState.MISSING,
                progress = 0,
                sizeBytes = 0,
                startedAt = record.startedAt
            )
        }
    }

    fun deleteDownload(item: DownloadItem) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val dm = getApplication<Application>()
                    .getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                // remove() also deletes the file for completed downloads.
                dm.remove(item.id)
            }
            downloadStore.remove(item.id)
            refreshDownloadsNow()
        }
    }

    private fun uniqueDownloadName(name: String): String {
        val existing = downloadStore.all().map { it.fileName }.toMutableSet()
        runCatching {
            val dir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                "BrowserBro"
            )
            dir.listFiles()?.forEach { existing.add(it.name) }
        }
        if (name !in existing) return name
        val dot = name.lastIndexOf('.')
        val base = if (dot > 0) name.substring(0, dot) else name
        val ext = if (dot > 0) name.substring(dot) else ""
        var i = 1
        while ("$base ($i)$ext" in existing) i++
        return "$base ($i)$ext"
    }

    private fun Int.toDownloadState(): DownloadState = when (this) {
        DownloadManager.STATUS_PENDING -> DownloadState.PENDING
        DownloadManager.STATUS_RUNNING -> DownloadState.RUNNING
        DownloadManager.STATUS_PAUSED -> DownloadState.PAUSED
        DownloadManager.STATUS_SUCCESSFUL -> DownloadState.COMPLETE
        DownloadManager.STATUS_FAILED -> DownloadState.FAILED
        else -> DownloadState.FAILED
    }
}
