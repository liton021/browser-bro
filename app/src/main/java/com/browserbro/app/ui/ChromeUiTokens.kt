package com.browserbro.app.ui

import androidx.compose.ui.graphics.Color

// Chrome dark palette, matched to the reference screenshots.
internal val ChromeToolbarBg = Color(0xFF202124)
internal val ChromeOmniboxBg = Color(0xFF303134)
internal val ChromeOmniboxFocusedBg = Color(0xFF3C4043)
internal val ChromeTextColor = Color(0xFFE8EAED)
internal val ChromeHintColor = Color(0xFF9AA0A6)
internal val ChromeIconColor = Color(0xFFE8EAED)
internal val ChromeAccent = Color(0xFF8AB4F8)
internal val ChromeMenuBg = Color(0xFF292A2D)
internal val ChromeDivider = Color(0xFF3C4043)
internal val SheetBg = Color(0xFF202124)
internal val SheetRowBg = Color(0xFF292A2D)
internal val SheetRowActiveBg = Color(0xFF3C4043)

/**
 * Chrome shows the bare domain in the omnibox: drop the scheme, "www." and
 * the trailing slash (e.g. "https://www.google.com/" -> "google.com").
 */
internal fun displayUrl(url: String): String {
    if (url.isBlank() || url == "cosmos://home" || url == "about:blank") return ""
    var s = url.trim()
    s = when {
        s.startsWith("https://") -> s.removePrefix("https://")
        s.startsWith("http://") -> s.removePrefix("http://")
        else -> s
    }
    if (s.startsWith("www.")) s = s.removePrefix("www.")
    return s.trimEnd('/')
}
