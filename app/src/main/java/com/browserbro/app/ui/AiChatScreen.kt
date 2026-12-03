package com.browserbro.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Article
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.browserbro.app.ai.AiProvider
import com.browserbro.app.ai.AiProviderStore
import com.browserbro.app.ai.ChatMessage
import com.browserbro.app.ai.Role

private val UserBubbleBg = Color(0xFF394B6B)
private val SparklePurple = Color(0xFFC58AF9)

/**
 * Full-screen AI assistant: chat history, model picker, and an input bar.
 * Sits over the browser so the WebView (and the agent's current page) stays
 * alive while the user talks to it.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun AiChatScreen(
    messages: List<ChatMessage>,
    running: Boolean,
    provider: AiProvider?,
    onSend: (String) -> Unit,
    onStop: () -> Unit,
    onClose: () -> Unit,
    onClearChat: () -> Unit,
    onOpenSettings: () -> Unit,
    onModelChanged: () -> Unit,
) {
    var input by remember { mutableStateOf("") }
    var showModelPicker by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    val canSend = input.isNotBlank() && !running

    fun submit() {
        val text = input.trim()
        if (text.isEmpty() || running) return
        input = ""
        onSend(text)
    }

    BackHandler { onClose() }

    LaunchedEffect(messages.size, running) {
        val count = messages.size + if (running) 1 else 0
        if (count > 0) listState.animateScrollToItem(count - 1)
    }

    Box(modifier = Modifier.fillMaxSize().background(ChromeToolbarBg)) {
        Column(modifier = Modifier.fillMaxSize()) {
            ChatTopBar(
                provider = provider,
                showNewChat = messages.isNotEmpty(),
                newChatEnabled = !running,
                onBack = onClose,
                onNewChat = {
                    onClearChat()
                    input = ""
                },
                onModelClick = { showModelPicker = true }
            )

            if (messages.isEmpty() && !running) {
                WelcomePane(
                    modifier = Modifier.weight(1f),
                    provider = provider,
                    onSuggestion = { prompt -> if (!running) onSend(prompt) },
                    onOpenSettings = onOpenSettings
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(messages) { message ->
                        ChatMessageRow(message)
                    }
                    if (running) {
                        item { TypingRow() }
                    }
                }
            }

            ChatInputBar(
                input = input,
                running = running,
                canSend = canSend,
                onInputChange = { input = it },
                onSend = { submit() },
                onStop = onStop
            )
        }

        if (showModelPicker) {
            ModelPickerSheet(
                onDismiss = { showModelPicker = false },
                onModelSelected = onModelChanged,
                onManageProviders = {
                    showModelPicker = false
                    onOpenSettings()
                }
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Header + model selector
// ---------------------------------------------------------------------------
@Composable
private fun ChatTopBar(
    provider: AiProvider?,
    showNewChat: Boolean,
    newChatEnabled: Boolean,
    onBack: () -> Unit,
    onNewChat: () -> Unit,
    onModelClick: () -> Unit,
) {
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp)
                .padding(start = 4.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Close chat",
                    tint = ChromeIconColor
                )
            }
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(listOf(ChromeAccent, SparklePurple))
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Filled.AutoAwesome,
                    contentDescription = null,
                    tint = Color(0xFF202124),
                    modifier = Modifier.size(17.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onModelClick)
                    .padding(vertical = 2.dp)
            ) {
                Text(
                    text = "Browser Bro AI",
                    color = ChromeTextColor,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(
                                if (provider == null) ChromeHintColor else ChromeAccent
                            )
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = provider?.let {
                            "${it.name} · ${it.resolvedModel.substringAfterLast('/')}"
                        } ?: "No provider · Choose model",
                        color = if (provider == null) ChromeHintColor else ChromeAccent,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Icon(
                        Icons.Filled.KeyboardArrowDown,
                        contentDescription = "Choose model",
                        tint = ChromeHintColor,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
            if (showNewChat) {
                IconButton(onClick = onNewChat, enabled = newChatEnabled) {
                    Icon(
                        Icons.Filled.Refresh,
                        contentDescription = "New chat",
                        tint = if (newChatEnabled) ChromeIconColor else ChromeHintColor.copy(alpha = 0.5f),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
        HorizontalDivider(color = ChromeDivider, thickness = 1.dp)
    }
}

// ---------------------------------------------------------------------------
// Messages
// ---------------------------------------------------------------------------
@Composable
private fun ChatMessageRow(message: ChatMessage) {
    when (message.role) {
        Role.ACTION -> ActionPill(message.text)
        Role.USER -> Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            UserBubble(message.text)
        }
        else -> Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Start,
            verticalAlignment = Alignment.Top
        ) {
            AssistantAvatar()
            Spacer(modifier = Modifier.width(8.dp))
            AssistantBubble(message.text)
        }
    }
}

@Composable
private fun ActionPill(text: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center
    ) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(20.dp))
                .background(ChromeOmniboxBg)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Filled.AutoAwesome,
                contentDescription = null,
                tint = ChromeHintColor,
                modifier = Modifier.size(12.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = text.removePrefix("Performing: "),
                color = ChromeHintColor,
                fontSize = 11.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun UserBubble(text: String) {
    Box(
        modifier = Modifier
            .widthIn(max = 286.dp)
            .clip(
                RoundedCornerShape(
                    topStart = 18.dp,
                    topEnd = 18.dp,
                    bottomEnd = 6.dp,
                    bottomStart = 18.dp
                )
            )
            .background(UserBubbleBg)
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Text(
            text = text,
            color = ChromeTextColor,
            fontSize = 14.sp,
            lineHeight = 20.sp
        )
    }
}

@Composable
private fun AssistantBubble(text: String) {
    val shape = RoundedCornerShape(
        topStart = 18.dp,
        topEnd = 18.dp,
        bottomEnd = 18.dp,
        bottomStart = 6.dp
    )
    Box(
        modifier = Modifier
            .widthIn(max = 300.dp)
            .clip(shape)
            .background(ChromeMenuBg)
            .border(1.dp, ChromeDivider, shape)
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Text(
            text = text,
            color = ChromeTextColor,
            fontSize = 14.sp,
            lineHeight = 20.sp
        )
    }
}

@Composable
private fun AssistantAvatar() {
    Box(
        modifier = Modifier
            .padding(top = 2.dp)
            .size(26.dp)
            .clip(CircleShape)
            .background(ChromeAccent.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            Icons.Filled.AutoAwesome,
            contentDescription = null,
            tint = ChromeAccent,
            modifier = Modifier.size(14.dp)
        )
    }
}

@Composable
private fun TypingRow() {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Start,
        verticalAlignment = Alignment.CenterVertically
    ) {
        AssistantAvatar()
        Spacer(modifier = Modifier.width(8.dp))
        Row(
            modifier = Modifier
                .clip(
                    RoundedCornerShape(
                        topStart = 18.dp,
                        topEnd = 18.dp,
                        bottomEnd = 18.dp,
                        bottomStart = 6.dp
                    )
                )
                .background(ChromeMenuBg)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(14.dp),
                color = ChromeAccent,
                strokeWidth = 2.dp
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(text = "Working…", color = ChromeHintColor, fontSize = 12.sp)
        }
    }
}

// ---------------------------------------------------------------------------
// Empty state
// ---------------------------------------------------------------------------
private data class ChatSuggestion(
    val title: String,
    val prompt: String,
    val icon: ImageVector
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WelcomePane(
    modifier: Modifier = Modifier,
    provider: AiProvider?,
    onSuggestion: (String) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val suggestions = remember {
        listOf(
            ChatSuggestion(
                title = "Summarize this page",
                prompt = "Summarize the page I'm currently viewing.",
                icon = Icons.Filled.Article
            ),
            ChatSuggestion(
                title = "Explain in Bengali",
                prompt = "Explain the current page in Bengali.",
                icon = Icons.Filled.Translate
            ),
            ChatSuggestion(
                title = "Find key information",
                prompt = "Find the most important information on this page.",
                icon = Icons.Filled.Article
            ),
            ChatSuggestion(
                title = "What can you do?",
                prompt = "What can you do in this browser?",
                icon = Icons.Filled.AutoAwesome
            )
        )
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(28.dp))

        Box(
            modifier = Modifier
                .size(66.dp)
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(ChromeAccent, SparklePurple))),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Filled.AutoAwesome,
                contentDescription = null,
                tint = Color(0xFF1B1B1F),
                modifier = Modifier.size(30.dp)
            )
        }

        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "How can I help?",
            color = ChromeTextColor,
            fontSize = 23.sp,
            fontWeight = FontWeight.Medium
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "I can browse, read and act on pages with you.",
            color = ChromeHintColor,
            fontSize = 13.sp,
            textAlign = TextAlign.Center
        )

        if (provider == null) {
            Spacer(modifier = Modifier.height(18.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(ChromeAccent.copy(alpha = 0.10f))
                    .border(
                        1.dp,
                        ChromeAccent.copy(alpha = 0.35f),
                        RoundedCornerShape(14.dp)
                    )
                    .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Filled.AutoAwesome,
                    contentDescription = null,
                    tint = ChromeAccent,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "No AI provider yet",
                    color = ChromeTextColor,
                    fontSize = 12.sp,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = onOpenSettings) {
                    Text("Add provider", color = ChromeAccent)
                }
            }
        }

        Spacer(modifier = Modifier.height(22.dp))

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            suggestions.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { suggestion ->
                        SuggestionCard(
                            suggestion = suggestion,
                            modifier = Modifier.weight(1f),
                            onClick = { onSuggestion(suggestion.prompt) }
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(28.dp))
    }
}

@Composable
private fun SuggestionCard(
    suggestion: ChatSuggestion,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(ChromeMenuBg)
            .border(1.dp, ChromeDivider, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(ChromeAccent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                suggestion.icon,
                contentDescription = null,
                tint = ChromeAccent,
                modifier = Modifier.size(15.dp)
            )
        }
        Text(
            text = suggestion.title,
            color = ChromeTextColor,
            fontSize = 12.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

// ---------------------------------------------------------------------------
// Input bar
// ---------------------------------------------------------------------------
@Composable
private fun ChatInputBar(
    input: String,
    running: Boolean,
    canSend: Boolean,
    onInputChange: (String) -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
) {
    Column {
        HorizontalDivider(color = ChromeDivider, thickness = 1.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(ChromeToolbarBg)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(24.dp))
                    .background(ChromeOmniboxBg)
                    .border(1.dp, ChromeDivider, RoundedCornerShape(24.dp))
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                BasicTextField(
                    value = input,
                    onValueChange = onInputChange,
                    textStyle = TextStyle(color = ChromeTextColor, fontSize = 15.sp),
                    cursorBrush = SolidColor(ChromeAccent),
                    maxLines = 4,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { onSend() }),
                    decorationBox = { inner ->
                        if (input.isEmpty()) {
                            Text(
                                text = "Ask anything or tell me what to do…",
                                color = ChromeHintColor,
                                fontSize = 15.sp,
                                maxLines = 1
                            )
                        }
                        inner()
                    }
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            running -> ChromeOmniboxBg
                            canSend -> ChromeAccent
                            else -> ChromeOmniboxBg
                        }
                    )
                    .clickable(enabled = running || canSend) {
                        if (running) onStop() else onSend()
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (running) {
                        Icons.Filled.Stop
                    } else {
                        Icons.AutoMirrored.Filled.Send
                    },
                    contentDescription = if (running) "Stop" else "Send",
                    tint = when {
                        running -> ChromeTextColor
                        canSend -> ChromeToolbarBg
                        else -> ChromeHintColor
                    },
                    modifier = Modifier.size(21.dp)
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Model picker
// ---------------------------------------------------------------------------
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun ModelPickerSheet(
    onDismiss: () -> Unit,
    onModelSelected: () -> Unit,
    onManageProviders: () -> Unit,
) {
    val providers = remember { AiProviderStore.all() }
    val activeId = remember { AiProviderStore.activeProviderId() }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = ChromeMenuBg,
        contentColor = ChromeTextColor
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Choose model",
                        color = ChromeTextColor,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "Switches the assistant immediately",
                        color = ChromeHintColor,
                        fontSize = 12.sp
                    )
                }
                TextButton(onClick = onManageProviders) {
                    Text("Manage", color = ChromeAccent)
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            if (providers.isEmpty()) {
                Text(
                    text = "No providers yet. Add Gemini, OpenAI or any OpenAI-compatible key.",
                    color = ChromeHintColor,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
                TextButton(onClick = onManageProviders) {
                    Text("Add provider", color = ChromeAccent)
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 430.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(providers, key = { it.id }) { p ->
                        ModelProviderBlock(
                            provider = p,
                            active = p.id == activeId,
                            onPick = { model ->
                                AiProviderStore.setActiveModel(p.id, model)
                                onModelSelected()
                                onDismiss()
                            }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ModelProviderBlock(
    provider: AiProvider,
    active: Boolean,
    onPick: (String) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(if (active) SheetRowActiveBg else SheetRowBg)
            .border(
                1.dp,
                if (active) ChromeAccent.copy(alpha = 0.4f) else Color.Transparent,
                RoundedCornerShape(16.dp)
            )
            .padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(ChromeAccent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = provider.name.take(1).uppercase().ifBlank { "?" },
                    color = ChromeAccent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = provider.name,
                    color = ChromeTextColor,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = provider.type.label,
                    color = ChromeHintColor,
                    fontSize = 11.sp
                )
            }
            if (active) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(ChromeAccent.copy(alpha = 0.16f))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = "Active",
                        color = ChromeAccent,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        if (provider.models.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                provider.models.forEach { model ->
                    val selected = active && provider.resolvedModel == model
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(9.dp))
                            .background(
                                if (selected) ChromeAccent.copy(alpha = 0.16f) else ChromeOmniboxBg
                            )
                            .border(
                                1.dp,
                                if (selected) ChromeAccent.copy(alpha = 0.55f) else Color.Transparent,
                                RoundedCornerShape(9.dp)
                            )
                            .clickable { onPick(model) }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (selected) {
                            Box(
                                modifier = Modifier
                                    .size(5.dp)
                                    .clip(CircleShape)
                                    .background(ChromeAccent)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                        Text(
                            text = model,
                            color = if (selected) ChromeAccent else ChromeHintColor,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 220.dp)
                        )
                    }
                }
            }
        }
    }
}
