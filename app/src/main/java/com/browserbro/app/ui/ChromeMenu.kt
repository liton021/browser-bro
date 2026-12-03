package com.browserbro.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Every action the overflow menu can trigger. Flags reflect the current tab
 * so the menu renders enabled/checked states like Chrome.
 */
internal data class ChromeMenuActions(
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val isBookmarked: Boolean = false,
    val desktopMode: Boolean = false,
    val hasActiveDownloads: Boolean = false,
    val onBack: () -> Unit = {},
    val onForward: () -> Unit = {},
    val onToggleBookmark: () -> Unit = {},
    val onReload: () -> Unit = {},
    val onDownloads: () -> Unit = {},
    val onNewTab: () -> Unit = {},
    val onNewIncognitoTab: () -> Unit = {},
    val onHistory: () -> Unit = {},
    val onDeleteBrowsingData: () -> Unit = {},
    val onBookmarks: () -> Unit = {},
    val onShare: () -> Unit = {},
    val onFindInPage: () -> Unit = {},
    val onToggleDesktopSite: () -> Unit = {},
    val onSettings: () -> Unit = {},
)

@Composable
internal fun ChromeMenuSurface(
    expanded: Boolean,
    actions: ChromeMenuActions,
    onDismiss: () -> Unit,
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        modifier = Modifier.width(276.dp),
        shape = RoundedCornerShape(16.dp),
        containerColor = ChromeMenuBg,
    ) {
        // Quick actions row: back, forward, bookmark, downloads, reload.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            MenuCircleButton(Icons.AutoMirrored.Filled.ArrowBack, "Back", actions.canGoBack) {
                onDismiss(); actions.onBack()
            }
            MenuCircleButton(Icons.AutoMirrored.Filled.ArrowForward, "Forward", actions.canGoForward) {
                onDismiss(); actions.onForward()
            }
            MenuCircleButton(
                icon = if (actions.isBookmarked) Icons.Filled.Star else Icons.Filled.StarBorder,
                description = if (actions.isBookmarked) "Remove bookmark" else "Bookmark",
                enabled = true
            ) {
                onDismiss(); actions.onToggleBookmark()
            }
            MenuCircleButton(
                icon = Icons.Filled.Download,
                description = "Downloads",
                enabled = true,
                showDot = actions.hasActiveDownloads
            ) {
                onDismiss(); actions.onDownloads()
            }
            MenuCircleButton(Icons.Filled.Refresh, "Reload", true) {
                onDismiss(); actions.onReload()
            }
        }

        MenuDivider()

        MenuItem(Icons.Filled.Add, "New tab") {
            onDismiss(); actions.onNewTab()
        }
        MenuItem(Icons.Outlined.VisibilityOff, "New Incognito tab") {
            onDismiss(); actions.onNewIncognitoTab()
        }

        MenuDivider()

        MenuItem(Icons.Filled.History, "History") {
            onDismiss(); actions.onHistory()
        }
        MenuItem(Icons.Filled.Delete, "Delete browsing data") {
            onDismiss(); actions.onDeleteBrowsingData()
        }

        MenuDivider()

        MenuItem(Icons.Filled.Download, "Downloads") {
            onDismiss(); actions.onDownloads()
        }
        MenuItem(Icons.Filled.Star, "Bookmarks") {
            onDismiss(); actions.onBookmarks()
        }

        MenuDivider()

        MenuItem(Icons.Filled.Share, "Share…") {
            onDismiss(); actions.onShare()
        }
        MenuItem(Icons.Filled.Search, "Find in page") {
            onDismiss(); actions.onFindInPage()
        }

        MenuDivider()

        MenuItem(Icons.Filled.Computer, "Desktop site", checked = actions.desktopMode) {
            onDismiss(); actions.onToggleDesktopSite()
        }
        MenuItem(Icons.Filled.Settings, "Settings") {
            onDismiss(); actions.onSettings()
        }
    }
}

@Composable
private fun MenuItem(
    icon: ImageVector,
    label: String,
    checked: Boolean? = null,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = ChromeTextColor,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(18.dp))
        Text(
            text = label,
            color = ChromeTextColor,
            fontSize = 15.sp,
            modifier = Modifier.weight(1f)
        )
        if (checked != null) {
            Checkbox(
                checked = checked,
                onCheckedChange = null,
                colors = CheckboxDefaults.colors(
                    checkedColor = ChromeAccent,
                    uncheckedColor = ChromeHintColor,
                    checkmarkColor = ChromeMenuBg
                )
            )
        }
    }
}

@Composable
private fun MenuCircleButton(
    icon: ImageVector,
    description: String,
    enabled: Boolean,
    showDot: Boolean = false,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(ChromeOmniboxFocusedBg)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = if (enabled) ChromeTextColor else ChromeHintColor,
            modifier = Modifier.size(20.dp)
        )
        if (showDot) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 7.dp, end = 8.dp)
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(ChromeAccent)
            )
        }
    }
}

@Composable
private fun MenuDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(vertical = 6.dp),
        thickness = 1.dp,
        color = ChromeDivider
    )
}
