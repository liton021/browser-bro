package com.browserbro.app.ui

import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.browserbro.app.data.ConversationEntity
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

/**
 * Chat history: every conversation is stored on-device, so threads survive app
 * restarts and can be reopened with their full context.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ChatHistorySheet(
    conversations: List<ConversationEntity>,
    onOpen: (String) -> Unit,
    onDelete: (String) -> Unit,
    onNewChat: () -> Unit,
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
                .padding(bottom = 26.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Your chats",
                        color = CosmosText,
                        fontFamily = NewsreaderFamily,
                        fontSize = 24.sp,
                        letterSpacing = (-0.6).sp
                    )
                    Text(
                        text = "Saved on this device · ${conversations.size} thread${if (conversations.size == 1) "" else "s"}",
                        color = CosmosHint,
                        fontFamily = DmSansFamily,
                        fontSize = 12.sp
                    )
                }
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(9.dp))
                        .background(Color(0xFF262E36))
                        .border(1.dp, Color(0xFF3D5068), RoundedCornerShape(9.dp))
                        .clickable(onClick = onNewChat)
                        .padding(horizontal = 11.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = null,
                        tint = Color(0xFFC5D9FA),
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "New chat",
                        color = Color(0xFFC5D9FA),
                        fontFamily = DmSansFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            if (conversations.isEmpty()) {
                Text(
                    text = "No conversations yet. Ask Cosmos anything and the thread will be kept here.",
                    color = CosmosHint,
                    fontFamily = DmSansFamily,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    modifier = Modifier.padding(vertical = 20.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 440.dp)
                        .padding(top = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(conversations, key = { it.id }) { conversation ->
                        ConversationRow(
                            conversation = conversation,
                            onOpen = { onOpen(conversation.id) },
                            onDelete = { onDelete(conversation.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ConversationRow(
    conversation: ConversationEntity,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
) {
    val preview = remember(conversation.updatedAt) { conversationPreview(conversation.messagesJson) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(CosmosTileBg)
            .border(1.dp, CosmosLine, RoundedCornerShape(12.dp))
            .clickable(onClick = onOpen)
            .padding(start = 11.dp, end = 2.dp, top = 9.dp, bottom = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(CosmosAccent.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.Chat,
                contentDescription = null,
                tint = Color(0xFFA7C8FF),
                modifier = Modifier.size(15.dp)
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = conversation.title,
                color = CosmosText,
                fontFamily = DmSansFamily,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = preview,
                color = CosmosHint,
                fontFamily = DmSansFamily,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = DateUtils.getRelativeTimeSpanString(
                    conversation.updatedAt,
                    System.currentTimeMillis(),
                    DateUtils.MINUTE_IN_MILLIS
                ).toString(),
                color = CosmosHint.copy(alpha = 0.8f),
                fontFamily = DmSansFamily,
                fontSize = 10.sp
            )
        }
        IconButton(onClick = onDelete) {
            Icon(
                imageVector = Icons.Filled.Delete,
                contentDescription = "Delete conversation",
                tint = CosmosHint,
                modifier = Modifier.size(17.dp)
            )
        }
    }
}

private fun conversationPreview(json: String): String {
    return runCatching {
        val type = object : TypeToken<List<Map<String, Any?>>>() {}.type
        val messages = Gson().fromJson<List<Map<String, Any?>>>(json, type).orEmpty()
        val lastText = messages.lastOrNull {
            (it["role"] == "ASSISTANT" || it["role"] == "USER") &&
                (it["text"] as? String)?.isNotBlank() == true
        }?.get("text") as? String
        val clean = lastText?.replace(Regex("[#*>`]"), "")?.trim()?.take(70).orEmpty()
        if (clean.isBlank()) "${messages.size} messages" else clean
    }.getOrDefault("Saved conversation")
}
