package com.browserbro.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tab
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.browserbro.app.BrowserViewModel
import com.browserbro.app.WebViewHost
import com.browserbro.app.ai.AiAction
import com.browserbro.app.ai.ChatMessage
import com.browserbro.app.ai.Role
import com.browserbro.app.browser.BrowserTab
import androidx.compose.material3.Surface
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle

// Chrome-style colors
private val ChromeOmniboxBg = Color(0xFFE8EAED)
private val ChromeToolbarBg = Color(0xFFFFFFFF)
private val ChromeTabBg = Color(0xFFE8EAED)
private val ChromeTabActiveBg = Color(0xFFD3E3FD)
private val ChromeAccent = Color(0xFF1A73E8)
private val ChromeIconColor = Color(0xFF5F6368)
private val ChromeTextColor = Color(0xFF202124)
private val ChromeDisabledColor = Color(0xFF9AA0A6)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserScreen(viewModel: BrowserViewModel) {
    val tabs by viewModel.tabs.collectAsState()
    val activeTabId by viewModel.activeTabId.collectAsState()
    val showChat by viewModel.showChat.collectAsState()
    val showSettings by viewModel.showSettings.collectAsState()
    val messages by viewModel.messages.collectAsState()
    val pendingAction by viewModel.agent.pendingAction.collectAsState()

    val activeTab = tabs.firstOrNull { it.id == activeTabId } ?: tabs.firstOrNull()
    var isLoading by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            // Chrome-style top bar: tabs button | omnibox | menu
            ChromeTopBar(
                tabCount = tabs.size,
                activeUrl = activeTab?.url ?: "",
                isLoading = isLoading,
                onUrlChange = { /* omnibox is editable via the field */ },
                onNavigate = { url ->
                    activeTab?.webView?.loadUrl(url)
                    isLoading = true
                },
                onReload = {
                    activeTab?.webView?.reload()
                    isLoading = true
                },
                onStop = {
                    activeTab?.webView?.stopLoading()
                    isLoading = false
                },
                onOpenTabs = { /* could open tab switcher */ },
                onOpenMenu = { viewModel.openSettings() },
            )
        },
        bottomBar = {
            // Chrome-style bottom navigation bar
            ChromeBottomBar(
                canGoBack = activeTab?.webView?.canGoBack() == true,
                canGoForward = activeTab?.webView?.canGoForward() == true,
                onBack = { activeTab?.webView?.goBack() },
                onForward = { activeTab?.webView?.goForward() },
                onNewTab = { viewModel.newTab() },
                onOpenTabs = { /* tab switcher */ },
                onToggleChat = { viewModel.toggleChat() },
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Tab strip (below top bar, above web content)
                if (tabs.isNotEmpty()) {
                    ChromeTabStrip(
                        tabs = tabs,
                        activeTabId = activeTabId,
                        onSelectTab = { viewModel.selectTab(it) },
                        onCloseTab = { viewModel.closeTab(it) },
                        onNewTab = { viewModel.newTab() },
                    )
                }

                // Web content
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    if (activeTab != null) {
                        WebViewHost(
                            tab = activeTab,
                            controller = viewModel.browser,
                            onPageFinished = { tab, url, title ->
                                viewModel.onPageFinished(tab, url, title)
                                isLoading = false
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Text("No tabs", modifier = Modifier.align(Alignment.Center))
                    }
                }
            }

            // AI chat overlay panel (Chrome-styled)
            if (showChat) {
                ChatPanel(
                    messages = messages,
                    onSend = { viewModel.sendMessage(it) },
                    onStop = { viewModel.stopAgent() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(300.dp)
                        .align(Alignment.BottomCenter)
                )
            }
        }
    }

    // Permission gate dialog
    pendingAction?.let { action ->
        PermissionDialog(
            action = action,
            onApprove = { viewModel.approveAction(action) },
            onDeny = { viewModel.denyAction(action) }
        )
    }

    // Settings dialog
    if (showSettings) {
        SettingsDialog(viewModel = viewModel, onDismiss = { viewModel.closeSettings() })
    }
}

// ---------------------------------------------------------------------------
// Chrome-style Top Bar: tabs button | omnibox | menu
// ---------------------------------------------------------------------------
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChromeTopBar(
    tabCount: Int,
    activeUrl: String,
    isLoading: Boolean,
    onUrlChange: (String) -> Unit,
    onNavigate: (String) -> Unit,
    onReload: () -> Unit,
    onStop: () -> Unit,
    onOpenTabs: () -> Unit,
    onOpenMenu: () -> Unit,
) {
    var urlText by remember(activeUrl) { mutableStateOf(activeUrl) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .background(ChromeToolbarBg),
        color = ChromeToolbarBg
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Tabs button (left)
            IconButton(onClick = onOpenTabs) {
                Icon(
                    Icons.Filled.Tab,
                    contentDescription = "Tabs (${tabCount})",
                    tint = ChromeIconColor
                )
            }

            // Omnibox (centered, Chrome-style rounded field)
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(36.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(ChromeOmniboxBg)
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = urlText,
                    onValueChange = {
                        urlText = it
                        onUrlChange(it)
                    },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("Search Google or type a URL", color = ChromeDisabledColor) },
                    singleLine = true,
                    textStyle = androidx.compose.ui.text.TextStyle(color = ChromeTextColor, fontSize = 14.sp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = {
                        if (urlText.isNotBlank()) onNavigate(urlText.trim())
                    }),
                    cursorBrush = androidx.compose.ui.graphics.Brush.single(ChromeAccent),
                    shape = RoundedCornerShape(0.dp),
                    border = null,
                    colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color.Transparent,
                        unfocusedBorderColor = Color.Transparent,
                        focusedTextColor = ChromeTextColor,
                        unfocusedTextColor = ChromeTextColor
                    )
                )
                // Reload / Stop icon
                IconButton(
                    onClick = { if (isLoading) onStop() else onReload() },
                    modifier = Modifier.clip(CircleShape)
                ) {
                    Icon(
                        if (isLoading) Icons.Filled.Stop else Icons.Filled.Refresh,
                        contentDescription = if (isLoading) "Stop" else "Reload",
                        tint = ChromeIconColor,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Menu (right)
            IconButton(onClick = onOpenMenu) {
                Icon(Icons.Filled.MoreVert, contentDescription = "Menu", tint = ChromeIconColor)
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Chrome-style Tab Strip
// ---------------------------------------------------------------------------
@Composable
private fun ChromeTabStrip(
    tabs: List<BrowserTab>,
    activeTabId: String?,
    onSelectTab: (BrowserTab) -> Unit,
    onCloseTab: (BrowserTab) -> Unit,
    onNewTab: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(ChromeToolbarBg)
            .padding(horizontal = 4.dp, vertical = 3.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        tabs.forEach { tab ->
            val isActive = tab.id == activeTabId
            ChromeTabChip(
                title = tab.title.ifBlank { hostOf(tab.url) },
                isActive = isActive,
                onClick = { onSelectTab(tab) },
                onClose = { onCloseTab(tab) }
            )
        }
        // New tab button
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .background(ChromeOmniboxBg)
                .clickable(onClick = onNewTab)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Filled.Add, contentDescription = "New tab", tint = ChromeIconColor, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun ChromeTabChip(
    title: String,
    isActive: Boolean,
    onClick: () -> Unit,
    onClose: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (isActive) ChromeTabActiveBg else ChromeTabBg)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title.take(18),
            style = androidx.compose.ui.text.TextStyle(
                color = ChromeTextColor,
                fontSize = 12.sp
            ),
            maxLines = 1
        )
        Spacer(modifier = Modifier.width(6.dp))
        IconButton(onClick = onClose, modifier = Modifier.size(16.dp)) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Close tab",
                modifier = Modifier.size(12.dp),
                tint = if (isActive) ChromeAccent else ChromeIconColor
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Chrome-style Bottom Navigation Bar
// ---------------------------------------------------------------------------
@Composable
private fun ChromeBottomBar(
    canGoBack: Boolean,
    canGoForward: Boolean,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onNewTab: () -> Unit,
    onOpenTabs: () -> Unit,
    onToggleChat: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth(),
        color = ChromeToolbarBg
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left: back + forward
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                IconButton(onClick = onBack, enabled = canGoBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = if (canGoBack) ChromeAccent else ChromeDisabledColor)
                }
                IconButton(onClick = onForward, enabled = canGoForward) {
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Forward", tint = if (canGoForward) ChromeAccent else ChromeDisabledColor)
                }
            }

            // Center: new tab
            IconButton(onClick = onNewTab) {
                Icon(Icons.Filled.Add, contentDescription = "New tab", tint = ChromeAccent, modifier = Modifier.size(24.dp))
            }

            // Right: tabs + AI assistant
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                IconButton(onClick = onOpenTabs) {
                    Icon(Icons.Filled.Tab, contentDescription = "Tabs", tint = ChromeIconColor)
                }
                IconButton(onClick = onToggleChat) {
                    Icon(Icons.Filled.Tab, contentDescription = "AI Assistant", tint = ChromeAccent)
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Chat panel (Chrome-styled)
// ---------------------------------------------------------------------------
@Composable
private fun ChatPanel(
    messages: List<ChatMessage>,
    onSend: (String) -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        colors = CardDefaults.cardColors(
            containerColor = ChromeToolbarBg
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "AI Assistant",
                    style = androidx.compose.ui.text.TextStyle(color = ChromeTextColor, fontSize = 14.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Medium)
                )
                IconButton(onClick = onStop) {
                    Icon(Icons.Filled.Stop, contentDescription = "Stop", tint = ChromeAccent, modifier = Modifier.size(18.dp))
                }
            }

            val reversed = messages.reversed()
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(160.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
            ) {
                items(reversed) { msg ->
                    MessageBubble(msg)
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                var input by remember { mutableStateOf("") }
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("Ask or command the browser…", color = ChromeDisabledColor) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = {
                        if (input.isNotBlank()) {
                            onSend(input.trim())
                            input = ""
                        }
                    }),
                    cursorBrush = androidx.compose.ui.graphics.Brush.single(ChromeAccent),
                    shape = RoundedCornerShape(20.dp),
                    colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ChromeAccent,
                        unfocusedBorderColor = ChromeIconColor,
                        focusedTextColor = ChromeTextColor,
                        unfocusedTextColor = ChromeTextColor
                    )
                )
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = {
                        if (input.isNotBlank()) {
                            onSend(input.trim())
                            input = ""
                        }
                    },
                    shape = RoundedCornerShape(20.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ChromeAccent)
                ) {
                    Text("Send", color = Color.White)
                }
            }
        }
    }
}

@Composable
private fun MessageBubble(msg: ChatMessage) {
    val isUser = msg.role == Role.USER
    val isAction = msg.role == Role.ACTION
    val bg = when {
        isUser -> ChromeAccent
        isAction -> Color(0xFFE8F0FE)
        else -> ChromeOmniboxBg
    }
    val fg = when {
        isUser -> Color.White
        else -> ChromeTextColor
    }
    Card(
        colors = CardDefaults.cardColors(containerColor = bg),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = msg.text,
            style = androidx.compose.ui.text.TextStyle(color = fg, fontSize = 13.sp),
            modifier = Modifier.padding(10.dp)
        )
    }
}

@Composable
private fun PermissionDialog(
    action: AiAction,
    onApprove: () -> Unit,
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
                        action.summary,
                        modifier = Modifier.padding(12.dp),
                        style = androidx.compose.ui.text.TextStyle(color = ChromeTextColor, fontSize = 14.sp)
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onApprove) { Text("Allow", color = ChromeAccent) }
        },
        dismissButton = {
            TextButton(onClick = onDeny) { Text("Deny") }
        }
    )
}

// Helper: extract host from URL for tab titles
private fun hostOf(url: String): String {
    if (url.isBlank()) return "New tab"
    return try {
        val u = java.net.URI(url)
        u.host ?: url.take(24)
    } catch (e: Exception) {
        url.take(24)
    }
}

