package com.browserbro.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColors = darkColorScheme(
    primary = Color(0xFF8AB4F8),
    onPrimary = Color(0xFF1B1B1F),
    primaryContainer = Color(0xFF3A3A44),
    onPrimaryContainer = Color(0xFFE6E0F9),
    secondary = Color(0xFFB39DDB),
    background = Color(0xFF121318),
    onBackground = Color(0xFFE6E1E5),
    surface = Color(0xFF1B1C22),
    onSurface = Color(0xFFE6E1E5),
    surfaceVariant = Color(0xFF2A2B33),
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF3B5BDB),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDCE4FF),
    onPrimaryContainer = Color(0xFF00194C),
    secondary = Color(0xFF5B5B6E),
    background = Color(0xFFFBF7FF),
    onBackground = Color(0xFF1B1B1F),
    surface = Color(0xFFFCF8FD),
    onSurface = Color(0xFF1B1B1F),
    surfaceVariant = Color(0xFFE2E0E9),
)

@Composable
fun BrowserBroTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content
    )
}
