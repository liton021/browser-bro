package com.browserbro.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val CosmosBg = Color(0xFF191A1A)
private val CosmosSearchBg = Color(0xFF202222)
private val CosmosSearchBorder = Color(0xFF303333)
private val CosmosText = Color(0xFFE8EAE6)
private val CosmosHint = Color(0xFF8A8F8C)
private val CosmosAccent = Color(0xFF8AB4F8)
private val CosmosTileBg = Color(0xFF202222)
private val CosmosLogoBrush = Brush.linearGradient(
    colors = listOf(Color(0xFF8AB4F8), Color(0xFFC58AF9), Color(0xFF7DD3C0))
)

private data class Shortcut(
    val name: String,
    val emoji: String,
    val url: String
)

private val shortcuts = listOf(
    Shortcut("YouTube", "▶️", "https://www.youtube.com"),
    Shortcut("Facebook", "📘", "https://www.facebook.com"),
    Shortcut("Wikipedia", "📖", "https://www.wikipedia.org"),
    Shortcut("GitHub", "🐙", "https://github.com"),
    Shortcut("News", "📰", "https://news.google.com"),
    Shortcut("Reddit", "🤖", "https://www.reddit.com"),
    Shortcut("X", "🐦", "https://x.com"),
    Shortcut("Maps", "🗺️", "https://maps.google.com")
)

/**
 * Perplexity-inspired Cosmos home screen: calm, centered, AI-first.
 * A big "ask anything" box, quick shortcuts, and an AI entry point.
 */
@Composable
fun HomeScreen(
    onNavigate: (String) -> Unit,
    onAskAi: (String) -> Unit,
    onOpenChat: () -> Unit,
    modifier: Modifier = Modifier
) {
    var query by remember { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(CosmosBg)
            .verticalScroll(rememberScrollState())
            .imePadding()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(96.dp))

        // Wordmark
        Text(
            text = "Cosmos",
            fontSize = 44.sp,
            fontWeight = FontWeight.Light,
            letterSpacing = 2.sp,
            color = CosmosText
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Where knowledge begins",
            fontSize = 14.sp,
            color = CosmosHint
        )

        Spacer(modifier = Modifier.height(40.dp))

        // Big ask / search box
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(CosmosSearchBg)
                .padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
            BasicTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                textStyle = TextStyle(color = CosmosText, fontSize = 17.sp),
                cursorBrush = SolidColor(CosmosAccent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {
                    val text = query.trim()
                    if (text.isNotEmpty()) {
                        onNavigate(text)
                        query = ""
                    }
                }),
                decorationBox = { inner ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) {
                            Text(
                                text = "Ask anything or search the web…",
                                color = CosmosHint,
                                fontSize = 17.sp
                            )
                        }
                        inner()
                    }
                }
            )

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Ask AI pill
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(CosmosTileBg)
                        .clickable {
                            val text = query.trim()
                            if (text.isNotEmpty()) {
                                onAskAi(text)
                                query = ""
                            } else {
                                onOpenChat()
                            }
                        }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Filled.AutoAwesome,
                        contentDescription = "Ask AI",
                        tint = CosmosAccent,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Ask AI", color = CosmosAccent, fontSize = 13.sp)
                }

                Spacer(modifier = Modifier.weight(1f))

                // Go / search button
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(if (query.isNotBlank()) CosmosAccent else CosmosTileBg)
                        .clickable {
                            val text = query.trim()
                            if (text.isNotEmpty()) {
                                onNavigate(text)
                                query = ""
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Filled.ArrowForward,
                        contentDescription = "Search",
                        tint = if (query.isNotBlank()) CosmosBg else CosmosHint,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(36.dp))

        // Quick shortcuts grid
        Text(
            text = "Quick access",
            color = CosmosHint,
            fontSize = 13.sp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp)
        )

        shortcuts.chunked(4).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                row.forEach { item ->
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(CosmosTileBg)
                            .clickable { onNavigate(item.url) }
                            .padding(vertical = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(item.emoji, fontSize = 24.sp)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(item.name, color = CosmosText, fontSize = 12.sp, maxLines = 1)
                    }
                }
                // Keep grid aligned if a row is not full
                repeat(4 - row.size) { Spacer(modifier = Modifier.weight(1f)) }
            }
            Spacer(modifier = Modifier.height(10.dp))
        }

        Spacer(modifier = Modifier.height(48.dp))
    }
}
