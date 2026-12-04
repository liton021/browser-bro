package com.browserbro.app.ui

import android.widget.Toast
import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.imePadding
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
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Article
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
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
import com.browserbro.app.ai.PageSnapshot
import com.browserbro.app.ai.Role
import com.browserbro.app.ai.SavedAnswerStore
import com.browserbro.app.ai.StepStatus
import com.browserbro.app.ai.ThinkingLevel

private val UserBubbleBg = Color(0xFF2B3544)
private val SparklePurple = Color(0xFFC58AF9)
private val SuccessGreen = Color(0xFF81C995)
private val FailRed = Color(0xFFF28B82)
private val ThoughtBg = Color(0xFF1F2122)
private val AvatarGradient = Brush.linearGradient(
    listOf(Color(0xFF8AB4F8), Color(0xFFC58AF9))
)

/**
 * Cosmos chat: the app's home. Answers are full-width Markdown, reasoning folds
 * into one calm block, and the live agent timeline doubles as the window into
 * whatever the browser is doing.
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
    onOpenBrowser: () -> Unit,
    onBrowseUrl: (String) -> Unit,
    onOpenHistory: () -> Unit = {},
    agentError: String? = null,
    onRetry: () -> Unit = {},
    onDismissError: () -> Unit = {},
    snapshots: List<PageSnapshot> = emptyList(),
    onOpenSnapshot: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var input by remember { mutableStateOf("") }
    var showModelPicker by remember { mutableStateOf(false) }
    var showThinkingPicker by remember { mutableStateOf(false) }
    var showSaved by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val haptics = LocalHapticFeedback.current

    val visible = remember(messages) {
        val filtered = messages.filter {
            it.role != Role.TOOL && it.role != Role.SYSTEM &&
                !(it.role == Role.ASSISTANT && it.toolName != null)
        }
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

    fun submit() {
        val text = input.trim()
        if (text.isEmpty() || running) return
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        input = ""
        onSend(text)
    }

    LaunchedEffect(visible.size, steps.size, running) {
        // Only follow the conversation if the user is already near the bottom,
        // so reading an older answer is never yanked away by a new agent step.
        val layout = listState.layoutInfo
        val lastVisible = layout.visibleItemsInfo.lastOrNull()?.index ?: 0
        val nearBottom = lastVisible >= layout.totalItemsCount - 3
        val count = visible.size
        if (count > 0 && nearBottom) listState.animateScrollToItem(count - 1)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(CosmosBg)
            .imePadding()
    ) {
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
            onSavedClick = { showSaved = true },
            onHistoryClick = onOpenHistory
        )

        if (visible.isEmpty() && !running) {
            ChatWelcomePane(
                modifier = Modifier.weight(1f),
                provider = provider,
                onSuggestion = { prompt -> if (!running) onSend(prompt) },
                onOpenSettings = onOpenSettings,
                onOpenBrowser = onOpenBrowser
            )
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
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
                            },
                            onShare = {
                                val send = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, message.text)
                                }
                                runCatching {
                                    context.startActivity(Intent.createChooser(send, "Share answer"))
                                }
                            }
                        )
                        // The live timeline sits under the request it belongs
                        // to, so the final answer still reads last.
                        if (index == lastUserIndex && (steps.isNotEmpty() || running)) {
                            Spacer(modifier = Modifier.height(14.dp))
                            AgentTimeline(steps = steps, running = running, onOpenBrowser = onOpenBrowser)
                        }
                        // Pages the AI opened while answering this turn, shown as
                        // real cards you can tap back into.
                        if (index == lastUserIndex && snapshots.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                snapshots.takeLast(3).reversed().forEach { snapshot ->
                                    PageCard(snapshot = snapshot, onOpen = onOpenSnapshot)
                                }
                            }
                        }
                    }
                }
            }
        }

        if (agentError != null && !running) {
            AgentErrorCard(
                message = agentError,
                onRetry = onRetry,
                onDismiss = onDismissError
            )
        }

        ChatComposer(
            input = input,
            running = running,
            canSend = canSend,
            thinking = thinking,
            onInputChange = { input = it },
            onSend = { submit() },
            onStop = onStop,
            onThinkingClick = { showThinkingPicker = true },
            onBrowseClick = {
                val text = input.trim()
                if (text.isNotBlank()) {
                    onBrowseUrl(text)
                    input = ""
                } else {
                    onOpenBrowser()
                }
            }
        )
    }

    if (showModelPicker) {
        ModelSwitcherSheet(
            onDismiss = { showModelPicker = false },
            onModelSelected = onModelChanged,
            onManageProviders = {
                showModelPicker = false
                onOpenSettings()
            }
        )
    }

    if (showThinkingPicker) {
        ThinkingSheet(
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

// ---------------------------------------------------------------------------
// Top bar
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
    onHistoryClick: () -> Unit,
) {
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp)
                .padding(start = 10.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CosmosMark(modifier = Modifier.size(24.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Cosmos",
                color = CosmosText,
                fontFamily = DmSansFamily,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.4).sp
            )
            Spacer(modifier = Modifier.weight(1f))
            ModelPill(provider = provider, onClick = onModelClick)
            IconButton(onClick = onHistoryClick) {
                Icon(
                    Icons.Filled.History,
                    contentDescription = "Chat history",
                    tint = CosmosMuted,
                    modifier = Modifier.size(19.dp)
                )
            }
            IconButton(onClick = onSavedClick) {
                Icon(
                    Icons.Filled.Bookmark,
                    contentDescription = "Saved answers",
                    tint = CosmosMuted,
                    modifier = Modifier.size(19.dp)
                )
            }
            if (showNewChat) {
                IconButton(onClick = onNewChat, enabled = newChatEnabled) {
                    Icon(
                        Icons.Filled.Refresh,
                        contentDescription = "New chat",
                        tint = if (newChatEnabled) CosmosMuted else CosmosHint.copy(alpha = 0.4f),
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
            IconButton(onClick = onBack) {
                Icon(
                    Icons.Filled.OpenInBrowser,
                    contentDescription = "Open browser",
                    tint = CosmosMuted,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
        HorizontalDivider(color = CosmosLine.copy(alpha = 0.6f), thickness = 1.dp)
    }
}

@Composable
private fun ModelPill(provider: AiProvider?, onClick: () -> Unit) {
    val noProvider = provider == null
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(30.dp))
            .border(
                1.dp,
                if (noProvider) CosmosLine else CosmosAccent.copy(alpha = 0.35f),
                RoundedCornerShape(30.dp)
            )
            .background(if (noProvider) CosmosTileBg else Color(0x1F8AB4F8))
            .clickable(onClick = onClick)
            .padding(start = 9.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(5.dp)
                .clip(CircleShape)
                .background(if (noProvider) CosmosHint else CosmosAccent)
        )
        Spacer(modifier = Modifier.width(7.dp))
        Text(
            text = provider?.let { it.resolvedModel.substringAfterLast('/') } ?: "Choose model",
            color = if (noProvider) CosmosHint else Color(0xFFD5E6FF),
            fontFamily = DmSansFamily,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 130.dp)
        )
        Icon(
            Icons.Filled.KeyboardArrowDown,
            contentDescription = "Switch model",
            tint = if (noProvider) CosmosHint else Color(0xFFA7C8FF),
            modifier = Modifier.size(15.dp)
        )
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
    onShare: () -> Unit,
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
            onSave = onSave,
            onShare = onShare
        )

        else -> Unit
    }
}

@Composable
private fun AssistantMessage(text: String, onCopy: () -> Unit, onSave: () -> Unit, onShare: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Start,
        verticalAlignment = Alignment.Top
    ) {
        AssistantAvatar()
        Spacer(modifier = Modifier.width(11.dp))
        Column(modifier = Modifier.weight(1f)) {
            SelectionContainer {
                MarkdownText(markdown = text, fontSize = 14.sp, lineHeight = 22.sp)
            }
            Spacer(modifier = Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onCopy, modifier = Modifier.size(30.dp)) {
                    Icon(
                        Icons.Filled.ContentCopy,
                        contentDescription = "Copy answer",
                        tint = CosmosHint,
                        modifier = Modifier.size(15.dp)
                    )
                }
                IconButton(onClick = onSave, modifier = Modifier.size(30.dp)) {
                    Icon(
                        Icons.Filled.BookmarkAdd,
                        contentDescription = "Save answer",
                        tint = CosmosHint,
                        modifier = Modifier.size(16.dp)
                    )
                }
                IconButton(onClick = onShare, modifier = Modifier.size(30.dp)) {
                    Icon(
                        Icons.Filled.Share,
                        contentDescription = "Share answer",
                        tint = CosmosHint,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun AssistantAvatar() {
    Box(
        modifier = Modifier
            .padding(top = 2.dp)
            .size(26.dp)
            .clip(CircleShape)
            .background(AvatarGradient),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            Icons.Filled.AutoAwesome,
            contentDescription = null,
            tint = Color(0xFF17213A),
            modifier = Modifier.size(14.dp)
        )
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
            .border(1.dp, CosmosLine.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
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
                text = "Reasoning",
                color = SparklePurple,
                fontFamily = DmSansFamily,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            Icon(
                if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                contentDescription = if (expanded) "Hide reasoning" else "Show reasoning",
                tint = CosmosHint,
                modifier = Modifier.size(16.dp)
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = text,
            color = CosmosHint,
            fontFamily = DmSansFamily,
            fontSize = 12.sp,
            lineHeight = 18.sp,
            maxLines = if (expanded) 60 else 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun UserBubble(text: String) {
    Box(
        modifier = Modifier
            .widthIn(max = 310.dp)
            .clip(
                RoundedCornerShape(
                    topStart = 16.dp,
                    topEnd = 16.dp,
                    bottomEnd = 5.dp,
                    bottomStart = 16.dp
                )
            )
            .background(UserBubbleBg)
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Text(
            text = text,
            color = CosmosText,
            fontFamily = DmSansFamily,
            fontSize = 14.sp,
            lineHeight = 20.sp
        )
    }
}

// ---------------------------------------------------------------------------
// Live agent timeline (the "AI is working" surface)
// ---------------------------------------------------------------------------
@Composable
private fun AgentTimeline(steps: List<AgentStep>, running: Boolean, onOpenBrowser: () -> Unit) {
    var expanded by remember(running) { mutableStateOf(true) }
    val failedCount = steps.count { it.status == StepStatus.FAILED }

    val transition = rememberInfiniteTransition(label = "agentGlow")
    val pulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1300, easing = LinearEasing)),
        label = "pulse"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(CosmosTileBg)
            .border(
                1.dp,
                if (running) CosmosAccent.copy(alpha = 0.22f + 0.18f * pulse) else CosmosLine,
                RoundedCornerShape(14.dp)
            )
            .animateContentSize()
            .padding(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .clickable { expanded = !expanded },
            verticalAlignment = Alignment.CenterVertically
        ) {
            WorkingOrb(running = running, pulse = pulse, failed = failedCount > 0)
            Spacer(modifier = Modifier.width(9.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = when {
                        running -> steps.lastOrNull()?.label?.takeIf { it.isNotBlank() }
                            ?: "Thinking"
                        failedCount > 0 -> "Finished with $failedCount issue${if (failedCount == 1) "" else "s"}"
                        else -> "Finished in ${steps.size} step${if (steps.size == 1) "" else "s"}"
                    },
                    color = CosmosText,
                    fontFamily = DmSansFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (running) {
                    Text(
                        text = steps.count { it.status != StepStatus.RUNNING }.let { done ->
                            if (steps.isEmpty()) "Warming up" else "$done of ${steps.size} steps done"
                        },
                        color = CosmosHint,
                        fontFamily = DmSansFamily,
                        fontSize = 10.sp
                    )
                }
            }
            if (running) {
                Text(
                    text = "Live",
                    color = CosmosAccent,
                    fontFamily = DmSansFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(CosmosAccent.copy(alpha = 0.14f))
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            Icon(
                if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                contentDescription = if (expanded) "Hide steps" else "Show steps",
                tint = CosmosHint,
                modifier = Modifier.size(17.dp)
            )
        }

        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            Column(modifier = Modifier.padding(top = 10.dp)) {
                val shown = steps.takeLast(14)
                val hidden = steps.size - shown.size
                if (hidden > 0) {
                    Text(
                        text = "+$hidden earlier step${if (hidden == 1) "" else "s"}",
                        color = CosmosHint,
                        fontFamily = DmSansFamily,
                        fontSize = 10.sp,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                }
                shown.forEach { StepRow(it) }

                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF262E36))
                        .clickable(onClick = onOpenBrowser)
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Filled.OpenInBrowser,
                        contentDescription = null,
                        tint = Color(0xFFC5D9FA),
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (running) "Watch it work" else "Show the page",
                        color = Color(0xFFC5D9FA),
                        fontFamily = DmSansFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun WorkingOrb(running: Boolean, pulse: Float, failed: Boolean) {
    Box(modifier = Modifier.size(20.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val radius = size.minDimension / 2f
            if (running) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFF8AB4F8).copy(alpha = 0.42f * (1f - pulse)),
                            Color.Transparent
                        ),
                        center = center,
                        radius = radius * (0.75f + pulse * 0.6f)
                    ),
                    radius = radius
                )
                drawArc(
                    brush = Brush.sweepGradient(
                        listOf(Color(0xFF8AB4F8), Color(0xFFC58AF9), Color(0xFF8AB4F8))
                    ),
                    startAngle = pulse * 360f,
                    sweepAngle = 270f,
                    useCenter = false,
                    topLeft = Offset(size.width * 0.2f, size.height * 0.2f),
                    size = androidx.compose.ui.geometry.Size(size.width * 0.6f, size.height * 0.6f),
                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                )
            } else {
                drawCircle(
                    color = if (failed) FailRed else SuccessGreen,
                    radius = radius * 0.3f
                )
            }
        }
    }
}

@Composable
private fun StepRow(step: AgentStep) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier.padding(top = 1.dp).size(16.dp),
            contentAlignment = Alignment.Center
        ) {
            when (step.status) {
                StepStatus.RUNNING -> CircularProgressIndicator(
                    modifier = Modifier.size(12.dp),
                    color = CosmosAccent,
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
                color = CosmosText,
                fontFamily = DmSansFamily,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (step.detail.isNotBlank()) {
                Text(
                    text = step.detail,
                    color = CosmosHint,
                    fontFamily = DmSansFamily,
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
private fun ChatWelcomePane(
    modifier: Modifier = Modifier,
    provider: AiProvider?,
    onSuggestion: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenBrowser: () -> Unit,
) {
    val suggestions = remember {
        listOf(
            ChatSuggestion(
                "Summarize a page",
                "Open example.com and summarize what is on the page.",
                Icons.Filled.Article
            ),
            ChatSuggestion(
                "Search the web",
                "Search the web for today's top technology news and summarize it.",
                Icons.Filled.Search
            ),
            ChatSuggestion(
                "Explain in Bengali",
                "Explain how quantum computers work, in Bengali.",
                Icons.Filled.Translate
            ),
            ChatSuggestion(
                "What can you do?",
                "What can you do for me?",
                Icons.Filled.AutoAwesome
            )
        )
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(12.dp))
        CosmosPlanet(compact = true)
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = cosmosHeading("How can I ", "help?"),
            fontFamily = NewsreaderFamily,
            fontSize = 34.sp,
            lineHeight = 36.sp,
            letterSpacing = (-1.2).sp,
            textAlign = TextAlign.Center
        )
        Text(
            text = "I can search, read pages and act in the browser for you.",
            color = CosmosMuted,
            fontFamily = DmSansFamily,
            fontSize = 13.sp,
            lineHeight = 19.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 7.dp)
        )

        if (provider == null) {
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(CosmosAccent.copy(alpha = 0.08f))
                    .border(1.dp, CosmosAccent.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
                    .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Filled.AutoAwesome,
                    contentDescription = null,
                    tint = CosmosAccent,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "No AI provider connected",
                    color = CosmosText,
                    fontFamily = DmSansFamily,
                    fontSize = 12.sp,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = onOpenSettings) {
                    Text("Connect", color = CosmosAccent, fontFamily = DmSansFamily)
                }
            }
        }

        Spacer(modifier = Modifier.height(18.dp))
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

        Spacer(modifier = Modifier.height(14.dp))
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(9.dp))
                .border(1.dp, CosmosLine, RoundedCornerShape(9.dp))
                .clickable(onClick = onOpenBrowser)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Filled.Language,
                contentDescription = null,
                tint = CosmosMuted,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "Browse on my own",
                color = CosmosMuted,
                fontFamily = DmSansFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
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
            .clip(RoundedCornerShape(13.dp))
            .background(CosmosTileBg)
            .border(1.dp, CosmosLine, RoundedCornerShape(13.dp))
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(CircleShape)
                .background(CosmosAccent.copy(alpha = 0.13f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                suggestion.icon,
                contentDescription = null,
                tint = Color(0xFFBED6FA),
                modifier = Modifier.size(14.dp)
            )
        }
        Text(
            text = suggestion.title,
            color = Color(0xFFCBD0CD),
            fontFamily = DmSansFamily,
            fontSize = 12.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

// ---------------------------------------------------------------------------
// Agent error with retry
// ---------------------------------------------------------------------------
@Composable
private fun AgentErrorCard(message: String, onRetry: () -> Unit, onDismiss: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .padding(bottom = 8.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF2A2224))
            .border(1.dp, FailRed.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
            .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Something went wrong",
                color = CosmosText,
                fontFamily = DmSansFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = message,
                color = CosmosHint,
                fontFamily = DmSansFamily,
                fontSize = 11.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        TextButton(onClick = onRetry) {
            Text("Retry", color = CosmosAccent, fontFamily = DmSansFamily)
        }
        IconButton(onClick = onDismiss) {
            Icon(
                Icons.Filled.Close,
                contentDescription = "Dismiss error",
                tint = CosmosHint,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Composer
// ---------------------------------------------------------------------------
@Composable
private fun ChatComposer(
    input: String,
    running: Boolean,
    canSend: Boolean,
    thinking: ThinkingLevel,
    onInputChange: (String) -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
    onThinkingClick: () -> Unit,
    onBrowseClick: () -> Unit,
) {
    Column {
        HorizontalDivider(color = CosmosLine.copy(alpha = 0.6f), thickness = 1.dp)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(CosmosBg)
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .border(
                        1.dp,
                        if (input.isNotBlank()) CosmosAccent.copy(alpha = 0.4f) else Color(0xFF3B4140),
                        RoundedCornerShape(22.dp)
                    )
                    .background(CosmosTileBg)
                    .padding(start = 16.dp, end = 7.dp, top = 7.dp, bottom = 7.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                BasicTextField(
                    value = input,
                    onValueChange = onInputChange,
                    modifier = Modifier.weight(1f).padding(vertical = 6.dp),
                    textStyle = TextStyle(
                        color = CosmosText,
                        fontFamily = DmSansFamily,
                        fontSize = 15.sp,
                        lineHeight = 20.sp
                    ),
                    cursorBrush = SolidColor(CosmosAccent),
                    maxLines = 5,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { onSend() }),
                    decorationBox = { inner ->
                        Box {
                            if (input.isEmpty()) {
                                Text(
                                    text = "Ask anything, or tell me to open a site…",
                                    color = CosmosHint,
                                    fontFamily = DmSansFamily,
                                    fontSize = 15.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            inner()
                        }
                    }
                )
                Spacer(modifier = Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                running -> CosmosTileBg
                                canSend -> CosmosAccent
                                else -> Color(0xFF2A2D2E)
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
                            running -> CosmosText
                            canSend -> Color(0xFF12213A)
                            else -> CosmosHint
                        },
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .border(1.dp, CosmosLine, RoundedCornerShape(20.dp))
                        .clickable(onClick = onThinkingClick)
                        .padding(start = 8.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Filled.Psychology,
                        contentDescription = null,
                        tint = SparklePurple,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = thinking.label,
                        color = CosmosMuted,
                        fontFamily = DmSansFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Icon(
                        Icons.Filled.KeyboardArrowDown,
                        contentDescription = "Thinking level",
                        tint = CosmosHint,
                        modifier = Modifier.size(14.dp)
                    )
                }
                Spacer(modifier = Modifier.width(7.dp))
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .border(1.dp, CosmosLine, RoundedCornerShape(20.dp))
                        .clickable(onClick = onBrowseClick)
                        .padding(start = 8.dp, end = 10.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Filled.Language,
                        contentDescription = null,
                        tint = CosmosHint,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = if (input.isNotBlank()) "Open as page" else "Browser",
                        color = CosmosMuted,
                        fontFamily = DmSansFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                if (running) {
                    Text(
                        text = "Working…",
                        color = CosmosAccent,
                        fontFamily = DmSansFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Model switcher
// ---------------------------------------------------------------------------
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun ModelSwitcherSheet(
    onDismiss: () -> Unit,
    onModelSelected: () -> Unit,
    onManageProviders: () -> Unit,
) {
    val providers = remember { AiProviderStore.all() }
    val activeId = remember { AiProviderStore.activeProviderId() }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = CosmosBg,
        contentColor = CosmosText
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
                        text = "Model",
                        color = CosmosText,
                        fontFamily = NewsreaderFamily,
                        fontSize = 24.sp,
                        letterSpacing = (-0.6).sp
                    )
                    Text(
                        text = "Switches the assistant immediately",
                        color = CosmosHint,
                        fontFamily = DmSansFamily,
                        fontSize = 12.sp
                    )
                }
                TextButton(onClick = onManageProviders) {
                    Text("Manage", color = CosmosAccent, fontFamily = DmSansFamily)
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (providers.isEmpty()) {
                Text(
                    text = "No providers yet. Add Gemini, OpenAI or any OpenAI-compatible key.",
                    color = CosmosHint,
                    fontFamily = DmSansFamily,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
                TextButton(onClick = onManageProviders) {
                    Text("Add provider", color = CosmosAccent, fontFamily = DmSansFamily)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 430.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(providers, key = { it.id }) { p ->
                        ProviderModelBlock(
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
private fun ProviderModelBlock(provider: AiProvider, active: Boolean, onPick: (String) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(CosmosTileBg)
            .border(
                1.dp,
                if (active) CosmosAccent.copy(alpha = 0.35f) else CosmosLine,
                RoundedCornerShape(14.dp)
            )
            .padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(CosmosAccent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = provider.name.take(1).uppercase().ifBlank { "?" },
                    color = Color(0xFFA7C8FF),
                    fontFamily = DmSansFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = provider.name,
                    color = CosmosText,
                    fontFamily = DmSansFamily,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = provider.type.label,
                    color = CosmosHint,
                    fontFamily = DmSansFamily,
                    fontSize = 11.sp
                )
            }
            if (active) {
                Text(
                    text = "Active",
                    color = CosmosAccent,
                    fontFamily = DmSansFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(CosmosAccent.copy(alpha = 0.14f))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                )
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
                            .background(if (selected) Color(0xFF2A3B52) else Color(0xFF212323))
                            .border(
                                1.dp,
                                if (selected) Color(0xFF7699CC) else Color(0xFF383E3E),
                                RoundedCornerShape(9.dp)
                            )
                            .clickable { onPick(model) }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (selected) {
                            Icon(
                                Icons.Filled.Check,
                                contentDescription = null,
                                tint = Color(0xFFA7C8FF),
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                        }
                        Text(
                            text = model,
                            color = if (selected) Color(0xFFD5E6FF) else Color(0xFFC3CAC7),
                            fontFamily = DmSansFamily,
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
// Thinking level
// ---------------------------------------------------------------------------
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ThinkingSheet(
    current: ThinkingLevel,
    onPick: (ThinkingLevel) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = CosmosBg,
        contentColor = CosmosText
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp)
        ) {
            Text(
                text = "Thinking",
                color = CosmosText,
                fontFamily = NewsreaderFamily,
                fontSize = 24.sp,
                letterSpacing = (-0.6).sp
            )
            Text(
                text = "How deeply the model reasons before each action.",
                color = CosmosHint,
                fontFamily = DmSansFamily,
                fontSize = 12.sp
            )

            Spacer(modifier = Modifier.height(10.dp))

            ThinkingLevel.entries.forEach { level ->
                val selected = level == current
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selected) CosmosAccent.copy(alpha = 0.08f) else Color.Transparent)
                        .clickable { onPick(level) }
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(
                                if (selected) CosmosAccent.copy(alpha = 0.16f) else CosmosTileBg
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Filled.Psychology,
                            contentDescription = null,
                            tint = if (selected) CosmosAccent else CosmosHint,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = level.label,
                            color = CosmosText,
                            fontFamily = DmSansFamily,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = level.hint,
                            color = CosmosHint,
                            fontFamily = DmSansFamily,
                            fontSize = 11.sp
                        )
                    }
                    if (selected) {
                        Icon(
                            Icons.Filled.Check,
                            contentDescription = null,
                            tint = CosmosAccent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Works best with Gemini 2.5, OpenAI o-series, DeepSeek R1 and " +
                    "OpenRouter reasoning models.",
                color = CosmosHint,
                fontFamily = DmSansFamily,
                fontSize = 11.sp,
                lineHeight = 16.sp
            )
        }
    }
}
