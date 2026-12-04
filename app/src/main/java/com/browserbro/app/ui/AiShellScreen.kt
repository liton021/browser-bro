package com.browserbro.app.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.ui.zIndex
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.browserbro.app.BrowserViewModel
import com.browserbro.app.WebViewHost
import com.browserbro.app.browser.DownloadRequest
import com.browserbro.app.browser.HOME_URL

/**
 * Cosmos AI-first shell: the conversation is the app, and the browser is an
 * inline panel that opens while the AI acts or when the user asks for it.
 *
 * The panel is only ever hidden, never destroyed: every tab's WebView stays
 * alive so the AI can keep reading and acting on a page in the background.
 */
@Composable
fun AiShellScreen(viewModel: BrowserViewModel) {
    val tabs by viewModel.tabs.collectAsState()
    val activeTabId by viewModel.activeTabId.collectAsState()
    val showInlineBrowser by viewModel.showInlineBrowser.collectAsState()
    val inlineExpanded by viewModel.inlineBrowserExpanded.collectAsState()
    val showFullBrowser by viewModel.showFullBrowser.collectAsState()
    val showSettings by viewModel.showSettings.collectAsState()
    val pendingAction by viewModel.agent.pendingAction.collectAsState()
    val pendingDownload by viewModel.pendingDownload.collectAsState()
    val steps by viewModel.agentSteps.collectAsState()
    val running by viewModel.agent.running.collectAsState()
    val messages by viewModel.messages.collectAsState()
    val provider by viewModel.activeAi.collectAsState()

    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    var isLoading by remember { mutableStateOf(false) }
    var downloadAwaitingPermission by remember { mutableStateOf<DownloadRequest?>(null) }
    val snapshots by viewModel.snapshots.collectAsState()
    val conversations by viewModel.conversations.collectAsState()
    val agentError by viewModel.agentError.collectAsState()
    var showChatHistory by remember { mutableStateOf(false) }

    val activeTab = tabs.firstOrNull { it.id == activeTabId } ?: tabs.firstOrNull()
    val currentId = activeTab?.id
    val currentUrl = activeTab?.url ?: ""

    val storagePermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val request = downloadAwaitingPermission
        downloadAwaitingPermission = null
        if (granted && request != null) {
            viewModel.enqueueDownload(request)
            Toast.makeText(context, "Download started", Toast.LENGTH_SHORT).show()
        }
    }

    // Collapsed = a compact peek of the page; expanded = most of the screen.
    // Dragging the handle resizes freely between the two.
    var panelHeightOverride by remember { mutableStateOf<Dp?>(null) }
    val basePanelHeight = if (inlineExpanded) 420.dp else 160.dp
    val panelHeight by animateDpAsState(
        targetValue = panelHeightOverride ?: basePanelHeight,
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "panelHeight"
    )
    val density = LocalDensity.current

    // Auto-open while the AI works; after the answer lands, keep the final page
    // visible briefly, then collapse (unless the user pinned the panel).
    LaunchedEffect(running) {
        if (running) {
            viewModel.onAgentActivityChanged(true)
        } else {
            kotlinx.coroutines.delay(2200)
            viewModel.onAgentActivityChanged(false)
        }
    }

    // Back unwinds the shell instead of leaving the app.
    androidx.activity.compose.BackHandler(
        enabled = showFullBrowser || showSettings || (showInlineBrowser && inlineExpanded)
    ) {
        when {
            showSettings -> viewModel.closeSettings()
            showFullBrowser -> viewModel.closeFullBrowser()
            inlineExpanded -> viewModel.toggleBrowserPanelExpanded()
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(CosmosBg).imePadding()) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (showInlineBrowser) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    InlineBrowserHeader(
                        url = currentUrl,
                        title = activeTab?.title.orEmpty(),
                        step = steps.lastOrNull(),
                        running = running,
                        expanded = inlineExpanded,
                        onOpenFullBrowser = { viewModel.openFullBrowser() },
                        onClose = { viewModel.hideBrowserPanel() },
                        onToggleExpand = { viewModel.toggleBrowserPanelExpanded() }
                    )
                    AiActivityStrip(step = steps.lastOrNull(), running = running)
                    PanelDragHandle(
                        expanded = inlineExpanded,
                        onToggle = {
                            panelHeightOverride = null
                            viewModel.toggleBrowserPanelExpanded()
                        },
                        onDrag = { delta ->
                            val deltaDp = with(density) { delta.toDp() }
                            val current = panelHeightOverride ?: basePanelHeight
                            panelHeightOverride = (current + deltaDp).coerceIn(140.dp, 620.dp)
                        }
                    )
                }
            }

            // Every tab's WebView is mounted here and only alpha/size-hidden,
            // so background tabs keep loading and remain readable by the AI.
            // While the full browser is open, that surface owns the WebViews.
            if (!showFullBrowser) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (showInlineBrowser) panelHeight else 0.dp)
            ) {
                tabs.forEach { tab ->
                    key(tab.id) {
                        val isActive = tab.id == currentId
                        WebViewHost(
                            tab = tab,
                            controller = viewModel.browser,
                            onPageFinished = { finished, url, title ->
                                viewModel.onPageFinished(finished, url, title)
                                if (finished.id == viewModel.activeTabId.value) isLoading = false
                            },
                            modifier = Modifier
                                .fillMaxSize()
                                .zIndex(if (isActive) 1f else 0f)
                                .alpha(if (isActive) 1f else 0f)
                        )
                    }
                }

                if (showInlineBrowser && (currentUrl.isBlank() || currentUrl == HOME_URL)) {
                    EmptyInlineBrowser(onOpenFullBrowser = { viewModel.openFullBrowser() })
                }

                // Collapsed peek is a preview, not a page you accidentally scroll:
                // tapping it expands the panel. This also stops the WebView from
                // stealing touch/keyboard focus while you chat.
                if (showInlineBrowser && !inlineExpanded) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clickable { viewModel.toggleBrowserPanelExpanded() }
                    )
                }

                if (isLoading) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .height(2.dp),
                        color = CosmosAccent,
                        trackColor = CosmosTileBg
                    )
                }
            }
            }

            AiChatScreen(
                modifier = Modifier.weight(1f),
                messages = messages,
                steps = steps,
                running = running,
                provider = provider,
                onSend = { viewModel.sendMessage(it) },
                onStop = { viewModel.stopAgent() },
                onClose = { viewModel.openFullBrowser() },
                onClearChat = { viewModel.clearChat() },
                onOpenSettings = { viewModel.openSettings() },
                onModelChanged = { viewModel.refreshActiveAi() },
                onThinkingChanged = { viewModel.setThinkingLevel(it) },
                onOpenBrowser = { viewModel.showBrowserPanel(expand = true, pinned = true) },
                onOpenHistory = { showChatHistory = true },
                agentError = agentError,
                onRetry = { viewModel.retryLastPrompt() },
                onDismissError = { viewModel.dismissAgentError() },
                snapshots = snapshots,
                onOpenSnapshot = { url ->
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    viewModel.openSnapshot(url)
                    isLoading = true
                },
                onBrowseUrl = { input ->
                    viewModel.navigate(input)
                    isLoading = true
                    viewModel.showBrowserPanel(expand = true)
                }
            )
        }

        if (showFullBrowser) {
            BrowserScreen(viewModel = viewModel)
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

        if (showChatHistory) {
            ChatHistorySheet(
                conversations = conversations,
                onOpen = {
                    viewModel.openConversation(it)
                    showChatHistory = false
                },
                onDelete = { viewModel.deleteConversation(it) },
                onNewChat = {
                    viewModel.clearChat()
                    showChatHistory = false
                },
                onDismiss = { showChatHistory = false }
            )
        }
    }

    // Back unwinds the chat history sheet too.
    androidx.activity.compose.BackHandler(enabled = showChatHistory) {
        showChatHistory = false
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
