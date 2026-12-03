package com.browserbro.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.browserbro.app.BrowserViewModel
import com.browserbro.app.WebViewHost
import com.browserbro.app.ai.AiAction
import com.browserbro.app.browser.BrowserTab
import com.browserbro.app.browser.HOME_URL

// Chrome dark palette, matched to the reference screenshot.
private val ChromeToolbarBg = Color(0xFF202124)
private val ChromeOmniboxBg = Color(0xFF303134)
private val ChromeOmniboxFocusedBg = Color(0xFF3C4043)
private val ChromeTextColor = Color(0xFFE8EAED)
private val ChromeHintColor = Color(0xFF9AA0A6)
private val ChromeIconColor = Color(0xFFE8EAED)
private val ChromeAccent = Color(0xFF8AB4F8)
private val SheetBg = Color(0xFF202124)
private val SheetRowBg = Color(0xFF292A2D)
private val SheetRowActiveBg = Color(0xFF3C4043)

private const val OmniboxHint = "Search or type URL"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserScreen(viewModel: BrowserViewModel) {
    val tabs by viewModel.tabs.collectAsState()
    val activeTabId by viewModel.activeTabId.collectAsState()
    val showSettings by viewModel.showSettings.collectAsState()
    val pendingAction by viewModel.agent.pendingAction.collectAsState()

    val activeTab = tabs.firstOrNull { it.id == activeTabId } ?: tabs.firstOrNull()
    val currentId = activeTab?.id

    var isLoading by remember { mutableStateOf(false) }
    var showTabs by remember { mutableStateOf(false) }

    // System back navigates web history first.
    BackHandler(enabled = activeTab?.webView?.canGoBack() == true) {
        activeTab?.webView?.goBack()
    }

    Column(modifier = Modifier.fillMaxSize().background(ChromeToolbarBg)) {
        ChromeTopBar(
            tabCount = tabs.size,
            url = activeTab?.url ?: "",
            isLoading = isLoading,
            onHome = {
                activeTab?.webView?.loadUrl(HOME_URL)
                isLoading = true
            },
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
            onReload = {
                activeTab?.webView?.reload()
                isLoading = true
            },
            onSettings = { viewModel.openSettings() },
        )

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

    pendingAction?.let { action ->
        PermissionDialog(
            action = action,
            onApprove = { viewModel.approveAction(action) },
            onDeny = { viewModel.denyAction(action) }
        )
    }

    if (showSettings) {
        SettingsDialog(viewModel = viewModel, onDismiss = { viewModel.closeSettings() })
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
    onHome: () -> Unit,
    onNavigate: (String) -> Unit,
    onStop: () -> Unit,
    onNewTab: () -> Unit,
    onOpenTabs: () -> Unit,
    onReload: () -> Unit,
    onSettings: () -> Unit,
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
                DropdownMenu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("New tab") },
                        leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null) },
                        onClick = {
                            menuOpen = false
                            onNewTab()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Reload") },
                        leadingIcon = { Icon(Icons.Filled.Refresh, contentDescription = null) },
                        onClick = {
                            menuOpen = false
                            onReload()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Settings") },
                        leadingIcon = { Icon(Icons.Filled.Settings, contentDescription = null) },
                        onClick = {
                            menuOpen = false
                            onSettings()
                        }
                    )
                }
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
// Tab switcher (Chrome-style bottom sheet)
// ---------------------------------------------------------------------------
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TabsSheet(
    tabs: List<BrowserTab>,
    activeTabId: String?,
    onSelect: (BrowserTab) -> Unit,
    onClose: (BrowserTab) -> Unit,
    onNewTab: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SheetBg,
        contentColor = ChromeTextColor
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Tabs",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = onNewTab) {
                    Icon(
                        Icons.Filled.Add,
                        contentDescription = null,
                        tint = ChromeAccent,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("New tab", color = ChromeAccent)
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(tabs, key = { it.id }) { tab ->
                    val isActive = tab.id == activeTabId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isActive) SheetRowActiveBg else SheetRowBg)
                            .clickable { onSelect(tab) }
                            .padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tab.title.ifBlank {
                                    displayUrl(tab.url).ifBlank { "New tab" }
                                },
                                color = ChromeTextColor,
                                fontSize = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = displayUrl(tab.url),
                                color = ChromeHintColor,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .clickable { onClose(tab) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Filled.Close,
                                contentDescription = "Close tab",
                                tint = ChromeIconColor,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// AI permission gate
// ---------------------------------------------------------------------------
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
                        text = action.summary,
                        modifier = Modifier.padding(12.dp),
                        color = ChromeTextColor,
                        fontSize = 14.sp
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

/**
 * Chrome shows the bare domain in the omnibox: drop the scheme, "www." and
 * the trailing slash (e.g. "https://www.google.com/" -> "google.com").
 */
private fun displayUrl(url: String): String {
    if (url.isBlank()) return ""
    var s = url.trim()
    s = when {
        s.startsWith("https://") -> s.removePrefix("https://")
        s.startsWith("http://") -> s.removePrefix("http://")
        else -> s
    }
    if (s.startsWith("www.")) s = s.removePrefix("www.")
    return s.trimEnd('/')
}
