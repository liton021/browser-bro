package com.browserbro.app.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.browserbro.app.ai.AgentStep
import com.browserbro.app.ai.StepStatus

private val ActivityBlue = Color(0xFF8AB4F8)
private val ActivityViolet = Color(0xFFC58AF9)
private val ActivityGreen = Color(0xFF81C995)
private val ActivityRed = Color(0xFFF28B82)

/**
 * Chrome-free header for the inline browser: site chip, live activity text,
 * and expand/collapse/close controls.
 */
@Composable
internal fun InlineBrowserHeader(
    url: String,
    title: String,
    step: AgentStep?,
    running: Boolean,
    expanded: Boolean,
    onOpenFullBrowser: () -> Unit,
    onClose: () -> Unit,
    onToggleExpand: () -> Unit,
) {
    val transition = rememberInfiniteTransition(label = "browserGlow")
    val glow by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1400, easing = LinearEasing)),
        label = "glow"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(CosmosTileBg)
            .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Pulsing AI status orb
        Box(
            modifier = Modifier.size(22.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val radius = size.minDimension / 2f
                if (running) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                ActivityBlue.copy(alpha = 0.5f * (1f - glow)),
                                Color.Transparent
                            ),
                            center = center,
                            radius = radius * (0.8f + glow * 0.7f)
                        ),
                        radius = radius
                    )
                    drawArc(
                        brush = Brush.sweepGradient(
                            listOf(ActivityBlue, ActivityViolet, ActivityBlue)
                        ),
                        startAngle = glow * 360f,
                        sweepAngle = 260f,
                        useCenter = false,
                        topLeft = Offset(size.width * 0.22f, size.height * 0.22f),
                        size = Size(
                            size.width * 0.56f,
                            size.height * 0.56f
                        ),
                        style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                    )
                } else {
                    drawCircle(
                        color = if (step?.status == StepStatus.FAILED) ActivityRed else ActivityGreen,
                        radius = radius * 0.28f
                    )
                }
            }
        }
        Spacer(modifier = Modifier.width(9.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = step?.label?.takeIf { running } ?: displayUrl(url).ifBlank { "New page" },
                color = CosmosText,
                fontFamily = DmSansFamily,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = when {
                    running && step?.detail?.isNotBlank() == true -> step.detail
                    running -> "AI is working on the page"
                    else -> displayUrl(url).ifBlank { title.ifBlank { "Browser" } }
                },
                color = CosmosHint,
                fontFamily = DmSansFamily,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        BrowserIconAction(Icons.Filled.OpenInBrowser, "Open full browser", onOpenFullBrowser)
        BrowserIconAction(
            if (expanded) Icons.Filled.KeyboardArrowDown else Icons.Filled.KeyboardArrowUp,
            if (expanded) "Collapse" else "Expand",
            onToggleExpand
        )
        BrowserIconAction(Icons.Filled.Close, "Close browser", onClose)
    }
}

@Composable
private fun BrowserIconAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = CosmosHint,
            modifier = Modifier.size(17.dp)
        )
    }
}

/**
 * Glowing strip that sits under the page while the agent is acting, so the
 * screen visibly breathes while AI is working.
 */
@Composable
internal fun AiActivityStrip(
    step: AgentStep?,
    running: Boolean,
    modifier: Modifier = Modifier,
) {
    if (!running) return
    val transition = rememberInfiniteTransition(label = "activityStrip")
    val shift by transition.animateFloat(
        initialValue = -1f,
        targetValue = 2f,
        animationSpec = infiniteRepeatable(tween(1600, easing = LinearEasing)),
        label = "shift"
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(2.dp)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        Color.Transparent,
                        ActivityBlue,
                        ActivityViolet,
                        ActivityBlue,
                        Color.Transparent
                    ),
                    start = Offset(shift * 400f, 0f),
                    end = Offset(shift * 400f + 400f, 0f)
                )
            )
    )
}

/**
 * Empty-browser placeholder shown when the panel is expanded but no page has
 * been opened yet.
 */
@Composable
internal fun EmptyInlineBrowser(onOpenFullBrowser: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CosmosBg),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(CosmosTileBg)
                .border(1.dp, CosmosLine, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.Public,
                contentDescription = null,
                tint = CosmosHint,
                modifier = Modifier.size(21.dp)
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = "No page open yet",
            color = CosmosText,
            fontFamily = DmSansFamily,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = "Ask the AI to open a site, or browse yourself.",
            color = CosmosHint,
            fontFamily = DmSansFamily,
            fontSize = 11.sp
        )
        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(9.dp))
                .background(Color(0xFF2B3544))
                .clickable(onClick = onOpenFullBrowser)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Filled.OpenInBrowser,
                contentDescription = null,
                tint = Color(0xFFBFD6FA),
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "Open browser",
                color = Color(0xFFBFD6FA),
                fontFamily = DmSansFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}
