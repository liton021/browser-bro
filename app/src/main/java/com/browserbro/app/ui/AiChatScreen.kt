package com.browserbro.app.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Warning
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.browserbro.app.ai.AgentStep
import com.browserbro.app.ai.AiProvider
import com.browserbro.app.ai.AiProviderStore
import com.browserbro.app.ai.ChatMessage
import com.browserbro.app.ai.Role
import com.browserbro.app.ai.SavedAnswerStore
import com.browserbro.app.ai.StepStatus
import com.browserbro.app.ai.ThinkingLevel
import androidx.compose.foundation.text.selection.SelectionContainer

private val UserBubbleBg = Color(0xFF394B6B)
private val SparklePurple = Color(0xFFC58AF9)
private val SuccessGreen = Color(0xFF81C995)
private val FailRed = Color(0xFFF28B82)
private val ThoughtBg = Color(0xFF232427)

/**
 * Full-screen AI assistant. Answers render as full-width Markdown (not bubbles),
 * reasoning is collapsible, and a live timeline shows every step the agent takes.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AiChatScreen(
    messages: List<ChatMessage>,
    steps: List<AgentStep>,
    running: Boolean,
    provider: AiProvider?,
    onSend: (String) -> Unit,
    onStop: () -> Unit,
    onClose: () -> Unit,
    onClearChat: () -> Unit,
    onOpenSettings: () -> Unit,
    onModelChanged: () -> Unit,
    onThinkingChanged: (ThinkingLevel) -> Unit,
) {
    var input by remember { mutableStateOf("") }
    var showModelPicker by remember { mutableStateOf(false) }
    var showThinkingPicker by remember { mutableStateOf(false) }
    var showSaved by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    val visible = remember(messages) {
        val filtered = messages.filter {
            it.role != Role.TOOL && it.role != Role.SYSTEM &&
                !(it.role == Role.ASSISTANT && it.toolName != null)
        }
        // One turn can produce a dozen reasoning fragments; keep them in a
        // single collapsible block instead of flooding the chat.
        val merged = mutableListOf<ChatMessage>()
        filtered.forEach { message ->
            val last = merged.lastOrNull()
            if (message.role == Role.THOUGHT && last?.role == Role.THOUGHT) {
                merged[merged.lastIndex] = last.copy(text = last.text + "\n\n" + message.text)
            } else {
                merged.add(message)
            }
        }
        merged
    }
    val canSend = input.isNotBlank() && !running
    val thinking = provider?.thinkingLevel ?: ThinkingLevel.MEDIUM
    val lastUserIndex = remember(visible) { visible.indexOfLast { it.role == Role.USER } }
    val extraItems = if (steps.isNotEmpty()) 1 else if (running) 1 else 0

    fun submit() {
        val text = input.trim()
        if (text.isEmpty() || running) return
        input = ""
        onSend(text)
    }

    BackHandler { onClose() }

    LaunchedEffect(visible.size, steps.size, running) {
        val count = visible.size + extraItems
        if (count > 0) listState.animateScrollToItem(count - 1)
    }

    Box(modifier = Modifier.fillMaxSize().background(ChromeToolbarBg)) {
        Column(modifier = Modifier.fillMaxSize()) {
            ChatTopBar(
                provider = provider,
                showNewChat = visible.isNotEmpty(),
                newChatEnabled = !running,
                onBack = onClose,
                onNewChat = {
                    onClearChat()
                    input = ""
                },
                onModelClick = { showModelPicker = true },
                onSavedClick = { showSaved = true }
            )

            if (visible.isEmpty() && !running) {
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
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    itemsIndexed(visible) { index, message ->
                        Column {
                            ChatMessageRow(
                                message = message,
                                onCopy = {
                                    clipboard.setText(AnnotatedString(message.text))
                                    Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
                                },
                                onSave = {
                                    val title = message.text.lineSequence()
                                        .firstOrNull { it.isNotBlank() }
                                        ?.trim()
                                        ?.trimStart('#', '*', '-', ' ')
                                        ?.take(60)
                                        .orEmpty()
                                    SavedAnswerStore.save(message.text, title = title)
                                    Toast.makeText(context, "Saved", Toast.LENGTH_SHORT).show()
                                }
                            )
                            // The latest turn's timeline sits right under the
                            // request, so the final answer still comes last.
                            if (index == lastUserIndex && steps.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(14.dp))
                                AgentActivityCard(steps = steps, running = running)
                            }
                        }
                    }
                    if (running && steps.isEmpty()) {
                        item { PreparingRow() }
                    }
                }
            }

            ThinkingBar(
                level = thinking,
                running = running,
                onClick = { showThinkingPicker = true }
            )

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

        if (showThinkingPicker) {
            ThinkingLevelSheet(
                current = thinking,
                onPick = { level ->
                    showThinkingPicker = false
                    onThinkingChanged(level)
                },
                onDismiss = { showThinkingPicker = false }
            )
        }

        if (showSaved) {
            SavedAnswersSheet(onDismiss = { showSaved = false })
        }
    }
}

// ---------------------------------------------------------------------------
// Header
// ---------------------------------------------------------------------------
@Composable
private fun ChatTopBar(
    provider: AiProvider?,
    showNewChat: Boolean,
    newChatEnabled: Boolean,
    onBack: () -> Unit,
    onNewChat: () -> Unit,
    onModelClick: () -> Unit,
    onSavedClick: () -> Unit,
) {
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp)
                .padding(start = 4.dp, end = 4.dp),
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
                    .background(Brush.linearGradient(listOf(ChromeAccent, SparklePurple))),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Filled.AutoAwesome,
                    contentDescription = null,
                    tint = Color(0xFF202124),
                    modifier = Modifier.size(17.dp)
                )
            }
            Spacer(modifier = Modifier.width(9.dp))
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onModelClick)
                    .padding(vertical = 3.dp)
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
                            .background(if (provider == null) ChromeHintColor else ChromeAccent)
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
            IconButton(onClick = onSavedClick) {
                Icon(
                    Icons.Filled.Bookmark,
                    contentDescription = "Saved answers",
                    tint = ChromeIconColor,
                    modifier = Modifier.size(20.dp)
                )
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
private fun ChatMessageRow(
    message: ChatMessage,
    onCopy: () -> Unit,
    onSave: () -> Unit,
) {
    when (message.role) {
        Role.USER -> Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            UserBubble(message.text)
        }

        Role.THOUGHT -> ThoughtBlock(message.text)

        Role.ASSISTANT -> AssistantMessage(
            text = message.text,
            onCopy = onCopy,
            onSave = onSave
        )

        else -> Unit
    }
}

@Composable
private fun AssistantMessage(
    text: String,
    onCopy: () -> Unit,
    onSave: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Start,
        verticalAlignment = Alignment.Top
    ) {
        AssistantAvatar()
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            SelectionContainer {
                MarkdownText(
                    markdown = text,
                    fontSize = 14.sp,
                    lineHeight = 21.sp
                )
            }
            Spacer(modifier = Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onCopy, modifier = Modifier.size(30.dp)) {
                    Icon(
                        Icons.Filled.ContentCopy,
                        contentDescription = "Copy answer",
                        tint = ChromeHintColor,
                        modifier = Modifier.size(15.dp)
                    )
                }
                IconButton(onClick = onSave, modifier = Modifier.size(30.dp)) {
                    Icon(
                        Icons.Filled.BookmarkAdd,
                        contentDescription = "Save answer",
                        tint = ChromeHintColor,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ThoughtBlock(text: String) {
    var expanded by remember(text) { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(ThoughtBg)
            .border(1.dp, ChromeDivider.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
            .clickable { expanded = !expanded }
            .padding(horizontal = 12.dp, vertical = 9.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Filled.Psychology,
                contentDescription = null,
                tint = SparklePurple,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "Thinking",
                color = SparklePurple,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f)
            )
            Icon(
                if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                contentDescription = if (expanded) "Hide reasoning" else "Show reasoning",
                tint = ChromeHintColor,
                modifier = Modifier.size(16.dp)
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = text,
            color = ChromeHintColor,
            fontSize = 12.sp,
            lineHeight = 17.sp,
            maxLines = if (expanded) 60 else 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun UserBubble(text: String) {
    Box(
        modifier = Modifier
            .widthIn(max = 300.dp)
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
private fun PreparingRow() {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Start,
        verticalAlignment = Alignment.CenterVertically
    ) {
        AssistantAvatar()
        Spacer(modifier = Modifier.width(8.dp))
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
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
            Text(text = "Getting ready…", color = ChromeHintColor, fontSize = 12.sp)
        }
    }
}

// ---------------------------------------------------------------------------
// Step timeline
// ---------------------------------------------------------------------------
@Composable
private fun AgentActivityCard(steps: List<AgentStep>, running: Boolean) {
    var expanded by remember(running) { mutableStateOf(running) }
    val doneCount = steps.count { it.status != StepStatus.RUNNING }
    val failedCount = steps.count { it.status == StepStatus.FAILED }

    val transition = rememberInfiniteTransition(label = "agent")
    val pulse by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(850), RepeatMode.Reverse),
        label = "pulse"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF26272A))
            .border(1.dp, ChromeDivider, RoundedCornerShape(16.dp))
            .animateContentSize()
            .padding(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable { expanded = !expanded },
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (running) {
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(ChromeAccent.copy(alpha = pulse))
                )
            } else {
                Icon(
                    if (failedCount > 0) Icons.Filled.Warning else Icons.Filled.CheckCircle,
                    contentDescription = null,
                    tint = if (failedCount > 0) FailRed else SuccessGreen,
                    modifier = Modifier.size(15.dp)
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = when {
                    running -> "Working step by step"
                    failedCount > 0 -> "Finished with $failedCount issue${if (failedCount == 1) "" else "s"}"
                    else -> "Finished in ${steps.size} steps"
                },
                color = ChromeTextColor,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f)
            )
            if (running) {
                Text(
                    text = "$doneCount/${steps.size}",
                    color = ChromeHintColor,
                    fontSize = 11.sp
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            Icon(
                if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                contentDescription = if (expanded) "Hide steps" else "Show steps",
                tint = ChromeHintColor,
                modifier = Modifier.size(18.dp)
            )
        }

        if (expanded) {
            Spacer(modifier = Modifier.height(8.dp))
            val shown = steps.takeLast(12)
            val hidden = steps.size - shown.size
            if (hidden > 0) {
                Text(
                    text = "+$hidden earlier step${if (hidden == 1) "" else "s"}",
                    color = ChromeHintColor,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
            }
            shown.forEach { step ->
                StepRow(step)
            }
        }
    }
}

@Composable
private fun StepRow(step: AgentStep) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .padding(top = 1.dp)
                .size(16.dp),
            contentAlignment = Alignment.Center
        ) {
            when (step.status) {
                StepStatus.RUNNING -> CircularProgressIndicator(
                    modifier = Modifier.size(12.dp),
                    color = ChromeAccent,
                    strokeWidth = 2.dp
                )

                StepStatus.DONE -> Icon(
                    Icons.Filled.Check,
                    contentDescription = null,
                    tint = SuccessGreen,
                    modifier = Modifier.size(13.dp)
                )

                StepStatus.FAILED -> Icon(
                    Icons.Filled.Close,
                    contentDescription = null,
                    tint = FailRed,
                    modifier = Modifier.size(13.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = step.label,
                color = ChromeTextColor,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (step.detail.isNotBlank()) {
                Text(
                    text = step.detail,
                    color = ChromeHintColor,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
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
                "Summarize this page",
                "Summarize the page I'm currently viewing.",
                Icons.Filled.Article
            ),
            ChatSuggestion(
                "Explain in Bengali",
                "Explain the current page in Bengali.",
                Icons.Filled.Translate
            ),
            ChatSuggestion(
                "Find key information",
                "Find the most important information on this page.",
                Icons.Filled.Article
            ),
            ChatSuggestion(
                "What can you do?",
                "What can you do in this browser?",
                Icons.Filled.AutoAwesome
            )
        )
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(20.dp))

        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(ChromeAccent, SparklePurple))),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Filled.AutoAwesome,
                contentDescription = null,
                tint = Color(0xFF1B1B1F),
                modifier = Modifier.size(29.dp)
            )
        }

        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = "How can I help?",
            color = ChromeTextColor,
            fontSize = 23.sp,
            fontWeight = FontWeight.Medium
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "I can see the page, tap, type and browse with you.",
            color = ChromeHintColor,
            fontSize = 13.sp,
            textAlign = TextAlign.Center
        )

        if (provider == null) {
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(ChromeAccent.copy(alpha = 0.10f))
                    .border(1.dp, ChromeAccent.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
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

        Spacer(modifier = Modifier.height(20.dp))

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

        Spacer(modifier = Modifier.height(24.dp))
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
// Input
// ---------------------------------------------------------------------------
@Composable
private fun ThinkingBar(level: ThinkingLevel, running: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(20.dp))
                .background(ChromeOmniboxBg)
                .border(1.dp, ChromeDivider, RoundedCornerShape(20.dp))
                .clickable(onClick = onClick)
                .padding(start = 9.dp, end = 8.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Filled.Psychology,
                contentDescription = null,
                tint = SparklePurple,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = "Thinking · ${level.label}",
                color = ChromeTextColor,
                fontSize = 11.sp
            )
            Icon(
                Icons.Filled.KeyboardArrowDown,
                contentDescription = "Change thinking level",
                tint = ChromeHintColor,
                modifier = Modifier.size(14.dp)
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = if (running) "Agent is acting on the page" else "Step-by-step browsing",
            color = ChromeHintColor,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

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
                .padding(horizontal = 12.dp, vertical = 9.dp),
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
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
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
                    imageVector = if (running) Icons.Filled.Stop else Icons.AutoMirrored.Filled.Send,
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

// ---------------------------------------------------------------------------
// Thinking level picker
// ---------------------------------------------------------------------------
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ThinkingLevelSheet(
    current: ThinkingLevel,
    onPick: (ThinkingLevel) -> Unit,
    onDismiss: () -> Unit,
) {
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
            Text(
                text = "Thinking level",
                color = ChromeTextColor,
                fontSize = 20.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = "How deeply the model reasons before each action.",
                color = ChromeHintColor,
                fontSize = 12.sp
            )

            Spacer(modifier = Modifier.height(10.dp))

            ThinkingLevel.entries.forEach { level ->
                val selected = level == current
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (selected) ChromeAccent.copy(alpha = 0.10f) else Color.Transparent)
                        .clickable { onPick(level) }
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(
                                if (selected) ChromeAccent.copy(alpha = 0.18f) else ChromeOmniboxBg
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Filled.Psychology,
                            contentDescription = null,
                            tint = if (selected) ChromeAccent else ChromeHintColor,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = level.label,
                            color = ChromeTextColor,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(text = level.hint, color = ChromeHintColor, fontSize = 11.sp)
                    }
                    if (selected) {
                        Icon(
                            Icons.Filled.Check,
                            contentDescription = null,
                            tint = ChromeAccent,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Works best with Gemini 2.5, OpenAI o-series, DeepSeek R1 and " +
                    "OpenRouter reasoning models. Other models still get a depth hint.",
                color = ChromeHintColor,
                fontSize = 11.sp,
                lineHeight = 16.sp
            )
        }
    }
}
