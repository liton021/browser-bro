package com.browserbro.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.browserbro.app.browser.BrowserTab
import com.browserbro.app.browser.DownloadItem
import com.browserbro.app.browser.DownloadRequest
import com.browserbro.app.browser.DownloadState
import com.browserbro.app.data.BookmarkEntity
import com.browserbro.app.data.HistoryEntity

// ---------------------------------------------------------------------------
// Find in page bar (Chrome-style, shown right under the toolbar)
// ---------------------------------------------------------------------------
@Composable
internal fun FindBar(
    query: String,
    onQueryChange: (String) -> Unit,
    current: Int,
    total: Int,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onClose: () -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(ChromeMenuBg)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .height(40.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(ChromeOmniboxBg)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Filled.Search,
                contentDescription = null,
                tint = ChromeHintColor,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(focusRequester),
                textStyle = TextStyle(color = ChromeTextColor, fontSize = 15.sp),
                singleLine = true,
                cursorBrush = SolidColor(ChromeAccent),
                decorationBox = { inner ->
                    if (query.isEmpty()) {
                        Text(
                            text = "Find in page",
                            color = ChromeHintColor,
                            fontSize = 15.sp,
                            maxLines = 1
                        )
                    }
                    inner()
                }
            )
            Text(
                text = if (total > 0) "$current/$total" else "0/0",
                color = ChromeHintColor,
                fontSize = 12.sp
            )
        }

        FindBarButton(Icons.Filled.KeyboardArrowUp, "Previous match", onPrevious)
        FindBarButton(Icons.Filled.KeyboardArrowDown, "Next match", onNext)
        FindBarButton(Icons.Filled.Close, "Close find bar", onClose)
    }
}

@Composable
private fun FindBarButton(icon: androidx.compose.ui.graphics.vector.ImageVector, description: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = description, tint = ChromeIconColor, modifier = Modifier.size(22.dp))
    }
}

// ---------------------------------------------------------------------------
// Common bottom-sheet scaffolding
// ---------------------------------------------------------------------------
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChromeSheet(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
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
                .padding(bottom = 24.dp),
            content = content
        )
    }
}

@Composable
private fun SheetHeader(title: String, actions: @Composable RowScope.() -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            fontSize = 20.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f)
        )
        actions()
    }
}

// ---------------------------------------------------------------------------
// Tab switcher
// ---------------------------------------------------------------------------
@Composable
internal fun TabsSheet(
    tabs: List<BrowserTab>,
    activeTabId: String?,
    onSelect: (BrowserTab) -> Unit,
    onClose: (BrowserTab) -> Unit,
    onNewTab: () -> Unit,
    onDismiss: () -> Unit,
) {
    ChromeSheet(onDismiss = onDismiss) {
        SheetHeader("Tabs") {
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

// ---------------------------------------------------------------------------
// History
// ---------------------------------------------------------------------------
@Composable
internal fun HistorySheet(
    items: List<HistoryEntity>,
    onOpen: (HistoryEntity) -> Unit,
    onClearAll: () -> Unit,
    onDismiss: () -> Unit,
) {
    ChromeSheet(onDismiss = onDismiss) {
        SheetHeader("History") {
            TextButton(onClick = onClearAll) {
                Text("Clear all", color = ChromeAccent)
            }
        }

        if (items.isEmpty()) {
            EmptySheetText("No history yet")
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                items(items, key = { it.id }) { item ->
                    SheetRow(
                        title = item.title.ifBlank { displayUrl(item.url) },
                        subtitle = displayUrl(item.url),
                        leading = {
                            Icon(
                                Icons.Filled.History,
                                contentDescription = null,
                                tint = ChromeHintColor,
                                modifier = Modifier.size(20.dp)
                            )
                        },
                        onClick = { onOpen(item) }
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Bookmarks
// ---------------------------------------------------------------------------
@Composable
internal fun BookmarksSheet(
    items: List<BookmarkEntity>,
    onOpen: (BookmarkEntity) -> Unit,
    onDelete: (BookmarkEntity) -> Unit,
    onDismiss: () -> Unit,
) {
    ChromeSheet(onDismiss = onDismiss) {
        SheetHeader("Bookmarks") {}

        if (items.isEmpty()) {
            EmptySheetText("No bookmarks yet")
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                items(items, key = { it.id }) { item ->
                    SheetRow(
                        title = item.title.ifBlank { displayUrl(item.url) },
                        subtitle = displayUrl(item.url),
                        leading = {
                            Icon(
                                Icons.Filled.Star,
                                contentDescription = null,
                                tint = ChromeHintColor,
                                modifier = Modifier.size(20.dp)
                            )
                        },
                        trailing = {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .clickable { onDelete(item) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Outlined.Delete,
                                    contentDescription = "Delete bookmark",
                                    tint = ChromeHintColor,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        },
                        onClick = { onOpen(item) }
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Downloads
// ---------------------------------------------------------------------------
@Composable
internal fun DownloadsSheet(
    items: List<DownloadItem>,
    onOpen: (DownloadItem) -> Unit,
    onDelete: (DownloadItem) -> Unit,
    onDismiss: () -> Unit,
) {
    ChromeSheet(onDismiss = onDismiss) {
        SheetHeader("Downloads") {}

        if (items.isEmpty()) {
            EmptySheetText("No downloads yet")
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                items(items, key = { it.id }) { item ->
                    DownloadRow(item, onOpen, onDelete)
                }
            }
        }
    }
}

@Composable
private fun DownloadRow(
    item: DownloadItem,
    onOpen: (DownloadItem) -> Unit,
    onDelete: (DownloadItem) -> Unit,
) {
    val active = item.state == DownloadState.RUNNING ||
        item.state == DownloadState.PENDING ||
        item.state == DownloadState.PAUSED
    val canOpen = item.state == DownloadState.COMPLETE

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = canOpen) { onOpen(item) }
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(SheetRowBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Filled.Download,
                contentDescription = null,
                tint = if (active) ChromeAccent else ChromeHintColor,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.fileName,
                color = if (canOpen) ChromeTextColor else ChromeTextColor.copy(alpha = 0.75f),
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = downloadStatusText(item),
                color = when (item.state) {
                    DownloadState.FAILED, DownloadState.MISSING -> Color(0xFFF28B82)
                    else -> ChromeHintColor
                },
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (item.state == DownloadState.RUNNING || item.state == DownloadState.PENDING) {
                LinearProgressIndicator(
                    progress = { item.progress / 100f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp)
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp)),
                    color = ChromeAccent,
                    trackColor = ChromeDivider
                )
            }
        }
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .clickable { onDelete(item) },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Outlined.Delete,
                contentDescription = "Delete download",
                tint = ChromeHintColor,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

private fun downloadStatusText(item: DownloadItem): String = when (item.state) {
    DownloadState.PENDING -> "Waiting to download…"
    DownloadState.RUNNING -> "Downloading… ${item.progress}%"
    DownloadState.PAUSED -> "Paused"
    DownloadState.COMPLETE -> buildString {
        append("Completed")
        if (item.sizeBytes > 0) {
            append(" · ")
            append(formatFileSize(item.sizeBytes))
        }
    }
    DownloadState.FAILED -> "Download failed"
    DownloadState.MISSING -> "File not found"
}

private fun formatFileSize(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024) return String.format("%.1f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024) return String.format("%.1f MB", mb)
    return String.format("%.2f GB", mb / 1024.0)
}

@Composable
internal fun DownloadConfirmDialog(
    request: DownloadRequest,
    onDownload: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Download file?") },
        text = {
            Column {
                Text(request.fileName, fontSize = 15.sp)
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = displayUrl(request.url),
                    color = ChromeHintColor,
                    fontSize = 12.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDownload) {
                Text("Download", color = ChromeAccent)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun SheetRow(
    title: String,
    subtitle: String,
    leading: @Composable () -> Unit,
    trailing: @Composable (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        leading()
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = ChromeTextColor,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                color = ChromeHintColor,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        trailing?.invoke()
    }
}

@Composable
private fun EmptySheetText(text: String) {
    Text(
        text = text,
        color = ChromeHintColor,
        fontSize = 14.sp,
        modifier = Modifier.padding(vertical = 24.dp)
    )
}

// ---------------------------------------------------------------------------
// Delete browsing data
// ---------------------------------------------------------------------------
@Composable
internal fun DeleteBrowsingDataDialog(
    onDismiss: () -> Unit,
    onDelete: (history: Boolean, cookies: Boolean, cache: Boolean) -> Unit,
) {
    var history by remember { mutableStateOf(true) }
    var cookies by remember { mutableStateOf(true) }
    var cache by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Delete browsing data") },
        text = {
            Column {
                DataCheck("Browsing history", history) { history = it }
                DataCheck("Cookies and site data", cookies) { cookies = it }
                DataCheck("Cached images and files", cache) { cache = it }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onDelete(history, cookies, cache)
                onDismiss()
            }) {
                Text("Delete", color = ChromeAccent)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun DataCheck(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = onChange,
            colors = CheckboxDefaults.colors(
                checkedColor = ChromeAccent,
                uncheckedColor = ChromeHintColor,
                checkmarkColor = ChromeMenuBg
            )
        )
        Text(label, fontSize = 14.sp)
    }
}
