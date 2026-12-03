package com.browserbro.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.browserbro.app.R

internal val CosmosBg = Color(0xFF191A1A)
internal val CosmosTileBg = Color(0xFF202222)
internal val CosmosEditorBg = Color(0xFF1C1E1E)
internal val CosmosText = Color(0xFFE8EAE6)
internal val CosmosHint = Color(0xFF8A8F8C)
internal val CosmosMuted = Color(0xFFA7ADA9)
internal val CosmosAccent = Color(0xFF8AB4F8)
internal val CosmosLine = Color(0xFF323636)
internal val CosmosHeadingAccent = Color(0xFFA8C5F8)
internal val CosmosDanger = Color(0xFFE0B89A)

internal val DmSansFamily = FontFamily(
    Font(R.font.dm_sans, FontWeight.Normal),
    Font(
        R.font.dm_sans,
        FontWeight.Medium,
        variationSettings = FontVariation.Settings(FontVariation.weight(500))
    ),
    Font(
        R.font.dm_sans,
        FontWeight.SemiBold,
        variationSettings = FontVariation.Settings(FontVariation.weight(600))
    ),
    Font(
        R.font.dm_sans,
        FontWeight.Bold,
        variationSettings = FontVariation.Settings(FontVariation.weight(700))
    )
)

internal val NewsreaderFamily = FontFamily(
    Font(R.font.newsreader, FontWeight.Normal),
    Font(
        R.font.newsreader_italic,
        FontWeight.Normal,
        style = FontStyle.Italic
    )
)

internal fun cosmosHeading(plain: String, accent: String): AnnotatedString =
    buildAnnotatedString {
        withStyle(SpanStyle(color = CosmosText)) { append(plain) }
        withStyle(
            SpanStyle(
                color = CosmosHeadingAccent,
                fontStyle = FontStyle.Italic
            )
        ) { append(accent) }
    }

/** The chosen Cosmos logo, used in the masthead and footer. */
@Composable
internal fun CosmosMark(modifier: Modifier = Modifier, size: Dp = 32.dp) {
    Image(
        painter = painterResource(id = R.drawable.ic_cosmos_logo),
        contentDescription = "Cosmos",
        modifier = modifier
            .size(size)
            .clip(CircleShape),
        contentScale = ContentScale.Fit
    )
}

/** Planet artwork, fine grid, and the soft blue halo from the approved UI. */
@Composable
internal fun CosmosPlanet(modifier: Modifier = Modifier, compact: Boolean = false) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(if (compact) 196.dp else 224.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(Color(0x1A8AAAF9), Color.Transparent)
                    )
                )
        )
        Canvas(modifier = Modifier.fillMaxSize()) {
            val step = 33.dp.toPx()
            val gridColor = Color(0x0EA5C3FF)
            var x = 0f
            while (x <= size.width) {
                drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
                x += step
            }
            var y = 0f
            while (y <= size.height) {
                drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                y += step
            }
        }
        Image(
            painter = painterResource(id = R.drawable.cosmos_planet),
            contentDescription = "Cosmos planet",
            modifier = Modifier.fillMaxWidth(),
            contentScale = ContentScale.Fit
        )
    }
}

@Composable
internal fun OnboardingProgress(step: Int, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "STEP ",
            color = CosmosHint,
            fontFamily = DmSansFamily,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.4.sp
        )
        Text(
            text = "0$step",
            color = Color(0xFFC4D3ED),
            fontFamily = DmSansFamily,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.4.sp
        )
        Text(
            text = " / 03",
            color = CosmosHint,
            fontFamily = DmSansFamily,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.4.sp
        )
        Spacer(modifier = Modifier.width(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            (1..3).forEach { index ->
                val color = when {
                    index < step -> Color(0xFF617C9F)
                    index == step -> CosmosAccent
                    else -> Color(0xFF3C4143)
                }
                Box(
                    modifier = Modifier
                        .width(21.dp)
                        .height(2.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(color)
                )
            }
        }
    }
}

@Composable
internal fun SetupPill() {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(30.dp))
            .border(1.dp, Color(0xFF363A3C), RoundedCornerShape(30.dp))
            .background(Color(0x7A1E2121)),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Spacer(modifier = Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .size(5.dp)
                .clip(CircleShape)
                .background(CosmosAccent)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = "BROWSER SETUP",
            color = Color(0xFFB4BAB7),
            fontFamily = DmSansFamily,
            fontSize = 9.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.2.sp
        )
        Spacer(modifier = Modifier.width(8.dp))
    }
}
