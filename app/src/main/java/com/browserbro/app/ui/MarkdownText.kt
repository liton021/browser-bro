@file:OptIn(ExperimentalTextApi::class)

package com.browserbro.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Small, dependency-free Markdown renderer for chat answers.
 *
 * Supports headings, bold/italic/strikethrough, inline code, fenced code
 * blocks, bullet and numbered lists, quotes, horizontal rules, links and
 * pipe tables.
 */
@Composable
internal fun MarkdownText(
    markdown: String,
    modifier: Modifier = Modifier,
    color: Color = ChromeTextColor,
    fontSize: TextUnit = 14.sp,
    lineHeight: TextUnit = 21.sp,
) {
    val blocks = remember(markdown) { parseMarkdown(markdown) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        blocks.forEach { block ->
            when (block) {
                is MdBlock.Para -> InlineText(
                    text = block.text,
                    color = color,
                    fontSize = fontSize,
                    lineHeight = lineHeight
                )

                is MdBlock.Head -> {
                    val size = when (block.level) {
                        1 -> 20.sp
                        2 -> 17.sp
                        3 -> 15.sp
                        else -> 14.sp
                    }
                    Text(
                        text = inlineMarkdown(block.text, ChromeAccent),
                        color = ChromeTextColor,
                        fontSize = size,
                        lineHeight = size * 1.35f,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(top = if (block.level <= 2) 4.dp else 0.dp)
                    )
                }

                is MdBlock.Bullets -> Column(
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    block.items.forEach { item ->
                        Row(verticalAlignment = Alignment.Top) {
                            Text(
                                text = "•",
                                color = ChromeAccent,
                                fontSize = fontSize,
                                lineHeight = lineHeight,
                                modifier = Modifier.width(16.dp)
                            )
                            Text(
                                text = inlineMarkdown(item, ChromeAccent),
                                color = color,
                                fontSize = fontSize,
                                lineHeight = lineHeight,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                is MdBlock.Numbers -> Column(
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    block.items.forEachIndexed { index, item ->
                        Row(verticalAlignment = Alignment.Top) {
                            Text(
                                text = "${index + 1}.",
                                color = ChromeHintColor,
                                fontSize = fontSize,
                                lineHeight = lineHeight,
                                modifier = Modifier.width(22.dp)
                            )
                            Text(
                                text = inlineMarkdown(item, ChromeAccent),
                                color = color,
                                fontSize = fontSize,
                                lineHeight = lineHeight,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                is MdBlock.Code -> CodeBlock(block.code)

                is MdBlock.Quote -> Row {
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .padding(top = 2.dp, bottom = 2.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(ChromeAccent.copy(alpha = 0.55f))
                    )
                    Text(
                        text = inlineMarkdown(block.text, ChromeAccent),
                        color = ChromeHintColor,
                        fontSize = fontSize,
                        lineHeight = lineHeight,
                        fontStyle = FontStyle.Italic,
                        modifier = Modifier.padding(start = 10.dp)
                    )
                }

                is MdBlock.Table -> Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF1B1B1F))
                        .border(1.dp, ChromeDivider, RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    block.rows.forEach { row ->
                        Text(
                            text = row,
                            color = ChromeTextColor,
                            fontSize = 11.sp,
                            lineHeight = 16.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }

                MdBlock.Rule -> Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(ChromeDivider)
                )
            }
        }
    }
}

@Composable
private fun InlineText(
    text: String,
    color: Color,
    fontSize: TextUnit,
    lineHeight: TextUnit,
) {
    Text(
        text = inlineMarkdown(text, ChromeAccent),
        color = color,
        fontSize = fontSize,
        lineHeight = lineHeight
    )
}

@Composable
private fun CodeBlock(code: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF1B1B1F))
            .border(1.dp, ChromeDivider, RoundedCornerShape(10.dp))
            .padding(12.dp)
    ) {
        Text(
            text = code,
            color = Color(0xFFE8EAED),
            fontSize = 12.sp,
            lineHeight = 18.sp,
            fontFamily = FontFamily.Monospace
        )
    }
}

// ---------------------------------------------------------------------------
// Block parser
// ---------------------------------------------------------------------------
private sealed interface MdBlock {
    data class Para(val text: String) : MdBlock
    data class Head(val level: Int, val text: String) : MdBlock
    data class Bullets(val items: List<String>) : MdBlock
    data class Numbers(val items: List<String>) : MdBlock
    data class Code(val code: String) : MdBlock
    data class Quote(val text: String) : MdBlock
    data class Table(val rows: List<String>) : MdBlock
    data object Rule : MdBlock
}

private fun parseMarkdown(source: String): List<MdBlock> {
    val lines = source.replace("\r\n", "\n").split('\n')
    val blocks = mutableListOf<MdBlock>()
    val paragraph = StringBuilder()

    fun flushParagraph() {
        if (paragraph.isNotBlank()) {
            blocks.add(MdBlock.Para(paragraph.toString().trim()))
            paragraph.clear()
        }
    }

    var i = 0
    while (i < lines.size) {
        val raw = lines[i]
        val line = raw.trim()

        when {
            line.startsWith("```") -> {
                flushParagraph()
                val code = StringBuilder()
                i++
                while (i < lines.size && !lines[i].trim().startsWith("```")) {
                    code.append(lines[i]).append('\n')
                    i++
                }
                blocks.add(MdBlock.Code(code.toString().trimEnd()))
            }

            line.startsWith("#") -> {
                flushParagraph()
                val level = line.takeWhile { it == '#' }.length.coerceIn(1, 4)
                val text = line.drop(level).trim()
                if (text.isNotEmpty()) blocks.add(MdBlock.Head(level, text))
            }

            line == "---" || line == "***" || line == "___" -> {
                flushParagraph()
                blocks.add(MdBlock.Rule)
            }

            line.startsWith("> ") || line == ">" -> {
                flushParagraph()
                val quote = mutableListOf<String>()
                while (i < lines.size && (lines[i].trim().startsWith(">") || lines[i].trim() == ">")) {
                    quote.add(lines[i].trim().removePrefix(">").trim())
                    i++
                }
                blocks.add(MdBlock.Quote(quote.joinToString(" ")))
                continue
            }

            isBullet(line) -> {
                flushParagraph()
                val items = mutableListOf<String>()
                while (i < lines.size && isBullet(lines[i].trim())) {
                    items.add(lines[i].trim().drop(2).trim())
                    i++
                }
                blocks.add(MdBlock.Bullets(items))
                continue
            }

            isNumbered(line) -> {
                flushParagraph()
                val items = mutableListOf<String>()
                while (i < lines.size && isNumbered(lines[i].trim())) {
                    val item = lines[i].trim()
                    items.add(item.substringAfter(' ').trim())
                    i++
                }
                blocks.add(MdBlock.Numbers(items))
                continue
            }

            line.startsWith("|") -> {
                flushParagraph()
                val rows = mutableListOf<String>()
                while (i < lines.size && lines[i].trim().startsWith("|")) {
                    val row = lines[i].trim()
                    val cells = row.trim('|').split('|').map { it.trim() }
                    val isSeparator = cells.all { cell ->
                        cell.isNotEmpty() && cell.all { it == '-' || it == ':' }
                    }
                    if (!isSeparator) rows.add(cells.joinToString("  ·  "))
                    i++
                }
                if (rows.isNotEmpty()) blocks.add(MdBlock.Table(rows))
                continue
            }

            line.isEmpty() -> flushParagraph()

            else -> {
                if (paragraph.isNotEmpty()) paragraph.append('\n')
                paragraph.append(line)
            }
        }
        i++
    }

    flushParagraph()
    return blocks
}

private fun isBullet(line: String): Boolean =
    line.startsWith("- ") || line.startsWith("* ") || line.startsWith("+ ")

private fun isNumbered(line: String): Boolean {
    val dot = line.indexOfFirst { it == '.' || it == ')' }
    if (dot <= 0 || dot > 2) return false
    if (dot + 1 >= line.length || line[dot + 1] != ' ') return false
    return line.take(dot).all { it.isDigit() }
}

// ---------------------------------------------------------------------------
// Inline formatting
// ---------------------------------------------------------------------------
private fun inlineMarkdown(text: String, accent: Color): AnnotatedString =
    buildAnnotatedString {
        var i = 0
        while (i < text.length) {
            when {
                text.startsWith("**", i) || text.startsWith("__", i) -> {
                    val marker = text.substring(i, i + 2)
                    val end = text.indexOf(marker, i + 2)
                    if (end > i + 2) {
                        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                            append(inlineMarkdown(text.substring(i + 2, end), accent))
                        }
                        i = end + 2
                    } else {
                        append(text[i])
                        i++
                    }
                }

                text.startsWith("~~", i) -> {
                    val end = text.indexOf("~~", i + 2)
                    if (end > i + 2) {
                        withStyle(
                            SpanStyle(textDecoration = TextDecoration.LineThrough)
                        ) {
                            append(inlineMarkdown(text.substring(i + 2, end), accent))
                        }
                        i = end + 2
                    } else {
                        append(text[i])
                        i++
                    }
                }

                text[i] == '`' -> {
                    val end = text.indexOf('`', i + 1)
                    if (end > i + 1) {
                        withStyle(
                            SpanStyle(
                                fontFamily = FontFamily.Monospace,
                                background = Color(0xFF2A2B2E),
                                color = Color(0xFFE8EAED)
                            )
                        ) {
                            append(text.substring(i + 1, end))
                        }
                        i = end + 1
                    } else {
                        append(text[i])
                        i++
                    }
                }

                text[i] == '[' -> {
                    val close = text.indexOf(']', i + 1)
                    if (close > i && close + 1 < text.length && text[close + 1] == '(') {
                        val endUrl = text.indexOf(')', close + 2)
                        if (endUrl > close + 2) {
                            val label = text.substring(i + 1, close)
                            val url = text.substring(close + 2, endUrl).trim()
                            if (url.startsWith("http://") || url.startsWith("https://")) {
                                withLink(
                                    LinkAnnotation.Url(
                                        url,
                                        TextLinkStyles(
                                            style = SpanStyle(
                                                color = accent,
                                                textDecoration = TextDecoration.Underline
                                            )
                                        )
                                    )
                                ) {
                                    append(label)
                                }
                            } else {
                                append(label)
                            }
                            i = endUrl + 1
                        } else {
                            append(text[i])
                            i++
                        }
                    } else {
                        append(text[i])
                        i++
                    }
                }

                text[i] == '*' || text[i] == '_' -> {
                    val marker = text[i].toString()
                    val end = text.indexOf(marker, i + 1)
                    if (end > i + 1) {
                        withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                            append(inlineMarkdown(text.substring(i + 1, end), accent))
                        }
                        i = end + 1
                    } else {
                        append(text[i])
                        i++
                    }
                }

                else -> {
                    append(text[i])
                    i++
                }
            }
        }
    }
