package com.browserbro.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Newspaper
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private data class Shortcut(
    val name: String,
    val icon: ImageVector,
    val url: String,
    val tint: Color = Color(0xFFBED6FA)
)

private val shortcuts = listOf(
    Shortcut("YouTube", Icons.Filled.PlayArrow, "https://www.youtube.com", Color(0xFFF9B0A9)),
    Shortcut("Facebook", Icons.Filled.People, "https://www.facebook.com"),
    Shortcut("Wikipedia", Icons.Filled.MenuBook, "https://www.wikipedia.org"),
    Shortcut("GitHub", Icons.Filled.Code, "https://github.com"),
    Shortcut("News", Icons.Filled.Newspaper, "https://news.google.com"),
    Shortcut("Reddit", Icons.Filled.Forum, "https://www.reddit.com", Color(0xFFFFC299)),
    Shortcut("X", Icons.Filled.AlternateEmail, "https://x.com", Color(0xFFC7B8FF)),
    Shortcut("Maps", Icons.Filled.Map, "https://maps.google.com")
)

/**
 * Cosmos home, matching the approved prototype's home step: planet artwork,
 * one calm "ask anything" bar with an Ask AI pill, and quick shortcuts.
 */
@OptIn(ExperimentalLayoutApi::class)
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
            .padding(horizontal = 21.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(15.dp))
        CosmosPlanet(compact = true)
        Spacer(modifier = Modifier.height(25.dp))

        // Search / ask bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .clip(RoundedCornerShape(16.dp))
                .border(1.dp, Color(0xFF434949), RoundedCornerShape(16.dp))
                .background(CosmosTileBg)
                .padding(start = 17.dp, end = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Filled.Search,
                contentDescription = null,
                tint = CosmosHint,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            BasicTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.weight(1f),
                singleLine = true,
                textStyle = TextStyle(
                    color = CosmosText,
                    fontFamily = DmSansFamily,
                    fontSize = 15.sp
                ),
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
                                fontFamily = DmSansFamily,
                                fontSize = 15.sp,
                                maxLines = 1
                            )
                        }
                        inner()
                    }
                }
            )
            Spacer(modifier = Modifier.width(7.dp))
            Row(
                modifier = Modifier
                    .height(37.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(Color(0xFF2B3544))
                    .clickable {
                        val text = query.trim()
                        if (text.isNotEmpty()) {
                            onAskAi(text)
                            query = ""
                        } else {
                            onOpenChat()
                        }
                    }
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.AutoAwesome,
                    contentDescription = "Ask AI",
                    tint = Color(0xFFBFD6FA),
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Ask AI",
                    color = Color(0xFFBFD6FA),
                    fontFamily = DmSansFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(modifier = Modifier.width(7.dp))
            Box(
                modifier = Modifier
                    .size(37.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(Color(0xFF2B3544))
                    .clickable(enabled = query.isNotBlank()) {
                        val text = query.trim()
                        if (text.isNotEmpty()) {
                            onNavigate(text)
                            query = ""
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.ArrowForward,
                    contentDescription = "Search",
                    tint = Color(0xFFBFD6FA).copy(alpha = if (query.isNotBlank()) 1f else 0.47f),
                    modifier = Modifier.size(17.dp)
                )
            }
        }

        // Quick shortcuts
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 22.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            shortcuts.forEach { item ->
                Column(
                    modifier = Modifier
                        .width(89.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .border(1.dp, CosmosLine, RoundedCornerShape(12.dp))
                        .background(CosmosTileBg)
                        .clickable { onNavigate(item.url) }
                        .padding(vertical = 11.dp, horizontal = 5.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(Color(0xFF32363B)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = item.icon,
                            contentDescription = null,
                            tint = item.tint,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = item.name,
                        color = Color(0xFFCBD0CD),
                        fontFamily = DmSansFamily,
                        fontSize = 12.sp,
                        maxLines = 1
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(32.dp))
    }
}
