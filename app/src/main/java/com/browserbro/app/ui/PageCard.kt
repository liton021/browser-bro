package com.browserbro.app.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.browserbro.app.ai.PageSnapshot

/**
 * Tappable page card shown inside the conversation: a real thumbnail of the page
 * the AI visited plus its title and domain. Opening it jumps back to that page.
 */
@Composable
internal fun PageCard(
    snapshot: PageSnapshot,
    onOpen: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(13.dp))
            .border(1.dp, CosmosLine, RoundedCornerShape(13.dp))
            .background(CosmosTileBg)
            .clickable {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                onOpen(snapshot.url)
            }
    ) {
        val bitmap = snapshot.bitmap
        if (bitmap != null) {
            Image(
                bitmap = remember(bitmap) { bitmap.asImageBitmap() },
                contentDescription = snapshot.title,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(132.dp)
                    .background(CosmosBg),
                contentScale = ContentScale.Crop
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(132.dp)
                    .background(CosmosBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Public,
                    contentDescription = null,
                    tint = CosmosHint,
                    modifier = Modifier.size(24.dp)
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 11.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = snapshot.title.ifBlank { snapshot.url },
                    color = CosmosText,
                    fontFamily = DmSansFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = displayUrl(snapshot.url),
                    color = CosmosHint,
                    fontFamily = DmSansFamily,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF262E36)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.OpenInBrowser,
                    contentDescription = "Open page",
                    tint = Color(0xFFC5D9FA),
                    modifier = Modifier.size(13.dp)
                )
            }
        }
    }
}

/**
 * Drag handle for the inline browser panel. Pulling it down collapses the panel,
 * pushing up expands it, with a soft haptic tick on each state change.
 */
@Composable
internal fun PanelDragHandle(
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    onDrag: (Float) -> Unit = {},
) {
    val haptics = LocalHapticFeedback.current
    val progress by animateFloatAsState(
        targetValue = if (expanded) 1f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "handleProgress"
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(22.dp)
            .background(CosmosTileBg)
            .pointerInput(expanded) {
                var total = 0f
                detectVerticalDragGestures(
                    onDragStart = { total = 0f },
                    onDragEnd = {
                        val threshold = 28f
                        when {
                            total > threshold && expanded -> {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onToggle()
                            }
                            total < -threshold && !expanded -> {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onToggle()
                            }
                        }
                    },
                    onVerticalDrag = { _, dragAmount ->
                        total += dragAmount
                        onDrag(dragAmount)
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .width(34.dp + (6.dp * progress))
                .height(4.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(CosmosHint.copy(alpha = 0.45f + 0.35f * progress))
        )
    }
}
