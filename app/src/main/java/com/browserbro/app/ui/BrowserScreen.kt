package com.browserbro.app.ui

import android.Manifest
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.webkit.CookieManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import com.browserbro.app.BrowserViewModel
import com.browserbro.app.WebViewHost
import com.browserbro.app.ai.AiAction
import com.browserbro.app.browser.DownloadItem
import com.browserbro.app.browser.DownloadRequest
import com.browserbro.app.browser.DownloadState
import com.browserbro.app.browser.HOME_URL
import com.browserbro.app.data.BookmarkEntity
import com.browserbro.app.data.HistoryEntity
import kotlinx.coroutines.launch

private const val OmniboxHint = "Search or type URL"

@Composable
fun BrowserScreen(viewModel: BrowserViewModel) {
    val tabs by viewModel.tabs.collectAsState()
    val activeTabId by viewModel.activeTabId.collectAsState()
    val showSettings by viewModel.showSettings.collectAsState()
    val pendingAction by viewModel.agent.pendingAction.collectAsState()
    val bookmarkedUrls by viewModel.bookmarkedUrls.collectAsState()
    val desktopMode by viewModel.desktopMode.collectAsState()
    val downloads by viewModel.downloads.collectAsState()
    val pendingDownload by viewModel.pendingDownload.collectAsState()
    val showChat by viewModel.showChat.collectAsState()
    val chatMessages by viewModel.messages.collectAsState()
    val agentSteps by viewModel.agentSteps.collectAsState()
    val agentRunning by viewModel.agent.running.collectAsState()
    val activeAi by viewModel.activeAi.collectAsState()

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val activeTab = tabs.firstOrNull { it.id == activeTabId } ?: tabs.firstOrNull()
    val currentId = activeTab?.id
    val currentUrl = activeTab?.url ?: ""

    var isLoading by remember { mutableStateOf(false) }
    var showTabs by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }
    var showBookmarks by remember { mutableStateOf(false) }
    var showDeleteData by remember { mutableStateOf(false) }
    var showFind by remember { mutableStateOf(false) }
    var showDownloads by remember { mutableStateOf(false) }

    var downloadAwaitingPermission by remember { mutableStateOf<DownloadRequest?>(null) }

    // Android 9 and below need WRITE_EXTERNAL_STORAGE to save into Downloads/.
    val storagePermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val request = downloadAwaitingPermission
        downloadAwaitingPermission = null
        if (granted && request != null) {
            viewModel.enqueueDownload(request)
            Toast.makeText(context, "Download started", Toast.LENGTH_SHORT).show()
        } else if (!granted) {
            Toast.makeText(
                context,
                "Storage permission is needed to save downloads",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    var findQuery by remember { mutableStateOf("") }
    var findCurrent by remember { mutableStateOf(0) }
    var findTotal by remember { mutableStateOf(0) }

    var historyItems by remember { mutableStateOf<List<HistoryEntity>>(emptyList()) }
    var bookmarkItems by remember { mutableStateOf<List<BookmarkEntity>>(emptyList()) }

    val findWebView = activeTab?.webView

    // Find-in-page results are delivered asynchronously by the WebView.
    DisposableEffect(currentId, currentUrl, showFind) {
        if (showFind) {
            findWebView?.setFindListener { activeMatch, matches, _ ->
                findCurrent = activeMatch
                findTotal = matches
            }
        }
        onDispose {
            findWebView?.setFindListener(null)
            findWebView?.clearMatches()
        }
    }

    LaunchedEffect(findQuery, showFind, currentId, currentUrl) {
        if (!showFind) return@LaunchedEffect
        val wv = findWebView ?: return@LaunchedEffect
        if (findQuery.isBlank()) {
            wv.clearMatches()
            findCurrent = 0
            findTotal = 0
        } else {
            wv.findAllAsync(findQuery)
        }
    }

    LaunchedEffect(showHistory) {
        if (showHistory) historyItems = viewModel.getHistory()
    }
    LaunchedEffect(showBookmarks) {
        if (showBookmarks) bookmarkItems = viewModel.getBookmarks()
    }

    // System back closes the find bar first, then walks web history.
    BackHandler(enabled = showFind || activeTab?.webView?.canGoBack() == true) {
        if (showFind) showFind = false else activeTab?.webView?.goBack()
    }

    val menuActions = ChromeMenuActions(
        canGoBack = activeTab?.webView?.canGoBack() == true,
        canGoForward = activeTab?.webView?.canGoForward() == true,
        isBookmarked = currentUrl.isNotBlank() && currentUrl in bookmarkedUrls,
        desktopMode = desktopMode,
        hasActiveDownloads = downloads.any {
            it.state == DownloadState.PENDING ||
                it.state == DownloadState.RUNNING ||
                it.state == DownloadState.PAUSED
        },
        onBack = { activeTab?.webView?.goBack() },
        onForward = { activeTab?.webView?.goForward() },
        onToggleBookmark = { activeTab?.let { viewModel.toggleBookmark(it.url, it.title) } },
        onReload = {
            activeTab?.webView?.reload()
            isLoading = true
        },
        onNewTab = { viewModel.newTab() },
        onNewIncognitoTab = { viewModel.newTab(incognito = true) },
        onHistory = { showHistory = true },
        onDeleteBrowsingData = { showDeleteData = true },
        onBookmarks = { showBookmarks = true },
        onDownloads = { showDownloads = true },
        onShare = {
            activeTab?.let { tab ->
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, tab.title)
                    putExtra(Intent.EXTRA_TEXT, tab.url)
                }
                context.startActivity(Intent.createChooser(send, "Share link"))
            }
        },
        onFindInPage = {
            findQuery = ""
            findCurrent = 0
            findTotal = 0
            showFind = true
        },
        onToggleDesktopSite = { viewModel.setDesktopMode(!desktopMode) },
        onSettings = { viewModel.openSettings() },
    )

    Box(modifier = Modifier.fillMaxSize()) {
    Column(modifier = Modifier.fillMaxSize().background(ChromeToolbarBg)) {
        ChromeTopBar(
            tabCount = tabs.size,
            url = currentUrl,
            isLoading = isLoading,
            menuActions = menuActions,
            onHome = { viewModel.goHome() },
            onNavigate = { input ->
                viewModel.navigate(input)
                isLoading = true
            },
            onStop = {
                activeTab?.webView?.stopLoading()
                isLoading = false
            },
            onNewTab = { viewModel.newTab() },
            onOpenTabs = { showTabs = true },
            onOpenChat = { viewModel.openChat() },
        )

        // Thin page-load progress bar under the toolbar.
        if (isLoading) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth().height(2.dp),
                color = ChromeAccent,
                trackColor = ChromeToolbarBg
            )
        }

        if (showFind) {
            FindBar(
                query = findQuery,
                onQueryChange = { findQuery = it },
                current = findCurrent,
                total = findTotal,
                onPrevious = { findWebView?.findNext(false) },
                onNext = { findWebView?.findNext(true) },
                onClose = { showFind = false }
            )
        }

        // Web content fills everything below the toolbar. Every tab keeps its
        // own WebView alive; only the active one is visible/interactive.
        Box(modifier = Modifier.weight(1f).fillMaxWidth().background(ChromeToolbarBg)) {
            tabs.forEach { tab ->
                key(tab.id) {
                    val isActive = tab.id == currentId
                    WebViewHost(
                        tab = tab,
                        controller = viewModel.browser,
                        onPageFinished = { finished, url, title ->
                            viewModel.onPageFinished(finished, url, title)
                            if (finished.id == viewModel.activeTabId.value) {
                                isLoading = false
                            }
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .zIndex(if (isActive) 1f else 0f)
                            .alpha(if (isActive) 1f else 0f)
                    )
                }
            }

            // The native Cosmos home screen replaces web content on home tabs.
            if (activeTab?.url == HOME_URL) {
                HomeScreen(
                    onNavigate = { input ->
                        viewModel.navigate(input)
                        isLoading = true
                    },
                    onAskAi = { question ->
                        viewModel.openChat()
                        viewModel.sendMessage(question)
                    },
                    onOpenChat = { viewModel.openChat() },
                    modifier = Modifier.zIndex(2f)
                )
            }
        }
    }

        if (showChat) {
            AiChatScreen(
                messages = chatMessages,
                steps = agentSteps,
                running = agentRunning,
                provider = activeAi,
                onSend = { viewModel.sendMessage(it) },
                onStop = { viewModel.stopAgent() },
                onClose = { viewModel.closeChat() },
                onClearChat = { viewModel.clearChat() },
                onOpenSettings = { viewModel.openSettings() },
                onModelChanged = { viewModel.refreshActiveAi() },
                onThinkingChanged = { viewModel.setThinkingLevel(it) },
                onOpenBrowser = { viewModel.showBrowserPanel(expand = true) },
                onBrowseUrl = { input ->
                    viewModel.navigate(input)
                    viewModel.showBrowserPanel(expand = true)
                }
            )
        }

        if (showSettings) {
            SettingsScreen(
                onClose = {
                    viewModel.closeSettings()
                    viewModel.refreshActiveAi()
                },
                onClearHistory = { viewModel.clearHistory() }
            )
        }
    }

    if (showTabs) {
        TabsSheet(
            tabs = tabs,
            activeTabId = currentId,
            onSelect = {
                viewModel.selectTab(it)
                showTabs = false
            },
            onClose = { viewModel.closeTab(it) },
            onNewTab = {
                viewModel.newTab()
                showTabs = false
            },
            onDismiss = { showTabs = false }
        )
    }

    if (showHistory) {
        HistorySheet(
            items = historyItems,
            onOpen = {
                viewModel.navigate(it.url)
                showHistory = false
            },
            onClearAll = {
                viewModel.clearHistory()
                historyItems = emptyList()
            },
            onDismiss = { showHistory = false }
        )
    }

    if (showBookmarks) {
        BookmarksSheet(
            items = bookmarkItems,
            onOpen = {
                viewModel.navigate(it.url)
                showBookmarks = false
            },
            onDelete = { bookmark ->
                scope.launch {
                    viewModel.toggleBookmarkNow(bookmark.url, bookmark.title)
                    bookmarkItems = viewModel.getBookmarks()
                }
            },
            onDismiss = { showBookmarks = false }
        )
    }

    if (showDownloads) {
        DownloadsSheet(
            items = downloads,
            onOpen = { item -> openDownload(context, item) },
            onDelete = { viewModel.deleteDownload(it) },
            onDismiss = { showDownloads = false }
        )
    }

    if (showDeleteData) {
        DeleteBrowsingDataDialog(
            onDismiss = { showDeleteData = false },
            onDelete = { history, cookies, cache ->
                if (history) viewModel.clearHistory()
                if (cookies) {
                    CookieManager.getInstance().removeAllCookies(null)
                    CookieManager.getInstance().flush()
                }
                if (cache) activeTab?.webView?.clearCache(true)
            }
        )
    }

    pendingDownload?.let { request ->
        DownloadConfirmDialog(
            request = request,
            onDownload = {
                val needsPermission = Build.VERSION.SDK_INT <= Build.VERSION_CODES.P &&
                    ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.WRITE_EXTERNAL_STORAGE
                    ) != PackageManager.PERMISSION_GRANTED
                if (needsPermission) {
                    downloadAwaitingPermission = request
                    storagePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                } else {
                    viewModel.enqueueDownload(request)
                    Toast.makeText(context, "Download started", Toast.LENGTH_SHORT).show()
                }
                viewModel.dismissPendingDownload()
            },
            onDismiss = { viewModel.dismissPendingDownload() }
        )
    }

    pendingAction?.let { action ->
        PermissionDialog(
            action = action,
            onApprove = { viewModel.approveAction(action) },
            onAllowAll = { viewModel.allowAllActions() },
            onDeny = { viewModel.denyAction(action) }
        )
    }
}

// ---------------------------------------------------------------------------
// Top toolbar: home | omnibox pill | + | tab count | ⋮
// ---------------------------------------------------------------------------
@Composable
private fun ChromeTopBar(
    tabCount: Int,
    url: String,
    isLoading: Boolean,
    menuActions: ChromeMenuActions,
    onHome: () -> Unit,
    onNavigate: (String) -> Unit,
    onStop: () -> Unit,
    onNewTab: () -> Unit,
    onOpenTabs: () -> Unit,
    onOpenChat: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    var field by remember { mutableStateOf(TextFieldValue(displayUrl(url))) }
    var isFocused by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current

    // Keep the omnibox in sync with page navigation while the user isn't editing.
    LaunchedEffect(url, isFocused) {
        if (!isFocused) field = TextFieldValue(displayUrl(url))
    }

    Surface(color = ChromeToolbarBg) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ChromeIconButton(Icons.Outlined.Home, "Home", onHome)

            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (isFocused) ChromeOmniboxFocusedBg else ChromeOmniboxBg)
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Secure-site indicator, hidden while editing the URL.
                if (!isFocused && url.startsWith("https://")) {
                    Icon(
                        Icons.Filled.Lock,
                        contentDescription = "Secure connection",
                        tint = ChromeHintColor,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }

                BasicTextField(
                    value = field,
                    onValueChange = { field = it },
                    modifier = Modifier
                        .weight(1f)
                        .onFocusChanged { state ->
                            if (state.isFocused && !isFocused) {
                                isFocused = true
                                // Select all on focus, like Chrome.
                                field = field.copy(selection = TextRange(0, field.text.length))
                            } else if (!state.isFocused) {
                                isFocused = false
                            }
                        },
                    textStyle = TextStyle(color = ChromeTextColor, fontSize = 16.sp),
                    singleLine = true,
                    cursorBrush = SolidColor(ChromeAccent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = {
                        val text = field.text.trim()
                        if (text.isNotEmpty()) {
                            onNavigate(text)
                            focusManager.clearFocus()
                        }
                    }),
                    decorationBox = { inner ->
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (field.text.isEmpty()) {
                                Text(
                                    text = OmniboxHint,
                                    color = ChromeHintColor,
                                    fontSize = 16.sp,
                                    maxLines = 1
                                )
                            }
                            inner()
                        }
                    }
                )

                if (isLoading) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onStop),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Filled.Stop,
                            contentDescription = "Stop",
                            tint = ChromeIconColor,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(6.dp))

            ChromeIconButton(Icons.Filled.AutoAwesome, "AI assistant", onOpenChat)

            ChromeIconButton(Icons.Filled.Add, "New tab", onNewTab)

            // Tab count: rounded-square outline with the number inside.
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onOpenTabs),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .border(1.5.dp, ChromeIconColor, RoundedCornerShape(7.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (tabCount > 99) "99+" else tabCount.toString(),
                        color = ChromeTextColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            Box {
                ChromeIconButton(Icons.Filled.MoreVert, "More options") { menuOpen = true }
                ChromeMenuSurface(
                    expanded = menuOpen,
                    actions = menuActions,
                    onDismiss = { menuOpen = false }
                )
            }
        }
    }
}

@Composable
private fun ChromeIconButton(icon: ImageVector, description: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = ChromeIconColor,
            modifier = Modifier.size(24.dp)
        )
    }
}

// ---------------------------------------------------------------------------
// Downloads
// ---------------------------------------------------------------------------
private fun openDownload(context: Context, item: DownloadItem) {
    val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
    val uri = dm.getUriForDownloadedFile(item.id)
    if (uri == null) {
        Toast.makeText(context, "File is not available yet", Toast.LENGTH_SHORT).show()
        return
    }
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, item.mimeType)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    try {
        context.startActivity(intent)
    } catch (e: Exception) {
        // No viewer for this type: fall back to the system Downloads app.
        try {
            context.startActivity(Intent(DownloadManager.ACTION_VIEW_DOWNLOADS))
        } catch (_: Exception) {
            Toast.makeText(context, "No app can open this file", Toast.LENGTH_SHORT).show()
        }
    }
}

// ---------------------------------------------------------------------------
// AI permission gate
// ---------------------------------------------------------------------------
@Composable
internal fun PermissionDialog(
    action: AiAction,
    onApprove: () -> Unit,
    onAllowAll: () -> Unit,
    onDeny: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDeny,
        title = { Text("AI wants to act") },
        text = {
            Column {
                Text("The AI assistant requests to perform this action:")
                Spacer(modifier = Modifier.height(8.dp))
                Card(colors = CardDefaults.cardColors(containerColor = ChromeOmniboxBg)) {
                    Text(
                        text = action.summary,
                        modifier = Modifier.padding(12.dp),
                        color = ChromeTextColor,
                        fontSize = 14.sp
                    )
                }
            }
        },
        confirmButton = {
            Row {
                TextButton(onClick = onAllowAll) {
                    Text("Allow all", color = ChromeHintColor)
                }
                TextButton(onClick = onApprove) { Text("Allow", color = ChromeAccent) }
            }
        },
        dismissButton = {
            TextButton(onClick = onDeny) { Text("Deny") }
        }
    )
}
