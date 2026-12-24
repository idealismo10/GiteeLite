package com.dsh.giteelite.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun MarkdownView(
    markdown: String,
    modifier: Modifier = Modifier,
    linkResolver: (String) -> String = { it },
    imageResolver: (String) -> String = { it },
    emptyText: String = "（无内容）",
) {
    val blocks = remember(markdown) { MarkdownParser.parse(markdown) }
    if (blocks.isEmpty()) {
        Text(emptyText, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium, modifier = modifier)
        return
    }
    MarkdownBlocks(blocks, modifier, linkResolver, imageResolver)
}

@Composable
private fun MarkdownBlocks(
    blocks: List<MdBlock>,
    modifier: Modifier,
    linkResolver: (String) -> String,
    imageResolver: (String) -> String,
    depth: Int = 0,
) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        blocks.forEach { block ->
            when (block) {
                is MdBlock.Heading -> {
                    val style = when (block.level) {
                        1 -> MaterialTheme.typography.headlineSmall
                        2 -> MaterialTheme.typography.titleLarge
                        3 -> MaterialTheme.typography.titleMedium
                        else -> MaterialTheme.typography.titleSmall
                    }
                    val inline = remember(block.text, scheme.primary, scheme.surfaceContainerHigh, scheme.onSurface) {
                        buildInlineMarkdown(block.text, scheme.primary, scheme.surfaceContainerHigh, scheme.onSurface, linkResolver, imageResolver)
                    }
                    Text(
                        text = inline,
                        style = style.copy(fontWeight = FontWeight.Bold),
                        color = scheme.onSurface,
                        modifier = Modifier.padding(top = if (depth == 0) 8.dp else 0.dp),
                    )
                }
                is MdBlock.Paragraph -> {
                    val inline = remember(block.text, scheme.primary, scheme.surfaceContainerHigh, scheme.onSurface) {
                        buildInlineMarkdown(block.text, scheme.primary, scheme.surfaceContainerHigh, scheme.onSurface, linkResolver, imageResolver)
                    }
                    Text(
                        text = inline,
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurface,
                        lineHeight = 22.sp,
                    )
                }
                is MdBlock.Code -> CodeBlockView(code = block.code, language = block.language)
                is MdBlock.Quote -> {
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                        Box(
                            Modifier
                                .width(4.dp)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(2.dp))
                                .background(scheme.primary.copy(alpha = 0.65f))
                        )
                        MarkdownBlocks(
                            blocks = block.blocks,
                            modifier = Modifier.padding(start = 12.dp).weight(1f),
                            linkResolver = linkResolver,
                            imageResolver = imageResolver,
                            depth = depth + 1,
                        )
                    }
                }
                is MdBlock.ListBlock -> {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        block.items.forEach { item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = (item.depth * 16).dp),
                            ) {
                                val marker = when {
                                    item.checked != null -> if (item.checked) "☑" else "☐"
                                    block.ordered -> "${item.number}."
                                    else -> if (item.depth == 0) "•" else "◦"
                                }
                                Text(
                                    text = marker,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = scheme.onSurfaceVariant,
                                    modifier = Modifier.widthIn(min = 22.dp).padding(end = 4.dp),
                                )
                                val inline = remember(item.text, scheme.primary, scheme.surfaceContainerHigh, scheme.onSurface) {
                                    buildInlineMarkdown(item.text, scheme.primary, scheme.surfaceContainerHigh, scheme.onSurface, linkResolver, imageResolver)
                                }
                                Text(
                                    text = inline,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = scheme.onSurface,
                                    lineHeight = 22.sp,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
                is MdBlock.Table -> {
                    Box(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                        Column {
                            Row(Modifier.background(scheme.surfaceContainerHigh)) {
                                block.headers.forEachIndexed { idx, h ->
                                    val inline = remember(h) {
                                        buildInlineMarkdown(h, scheme.primary, scheme.surfaceContainer, scheme.onSurface, linkResolver, imageResolver)
                                    }
                                    Text(
                                        text = inline,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = alignOf(block.alignments.getOrElse(idx) { 0 }),
                                        modifier = Modifier.width(140.dp).padding(horizontal = 10.dp, vertical = 8.dp),
                                    )
                                }
                            }
                            HorizontalDivider(color = scheme.outlineVariant)
                            block.rows.forEach { row ->
                                Row {
                                    row.forEachIndexed { idx, cell ->
                                        val inline = remember(cell) {
                                            buildInlineMarkdown(cell, scheme.primary, scheme.surfaceContainerHigh, scheme.onSurface, linkResolver, imageResolver)
                                        }
                                        Text(
                                            text = inline,
                                            style = MaterialTheme.typography.bodySmall,
                                            textAlign = alignOf(block.alignments.getOrElse(idx) { 0 }),
                                            modifier = Modifier.width(140.dp).padding(horizontal = 10.dp, vertical = 8.dp),
                                        )
                                    }
                                }
                                HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.5f))
                            }
                        }
                    }
                }
                is MdBlock.Image -> {
                    val resolved = remember(block.url) { imageResolver(block.url) }
                    val lower = resolved.lowercase()
                    val isBadge = lower.contains("img.shields.io") || lower.contains("badgen") || lower.contains("travis-ci") ||
                        lower.contains("codecov") || lower.contains("coveralls") || lower.contains("api.codacy.com") ||
                        (lower.contains(".svg") && (lower.contains("badge") || lower.contains("license") || lower.contains("shields")))
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        NetImage(
                            url = resolved,
                            contentDescription = block.alt,
                            modifier = Modifier.fillMaxWidth().height(if (isBadge) 48.dp else 200.dp),
                            contentScale = ContentScale.Fit,
                            shape = RoundedCornerShape(10.dp),
                            errorText = "图片加载失败",
                        )
                        if (block.alt.isNotBlank()) {
                            Text(block.alt, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                        }
                    }
                }
                MdBlock.Hr -> HorizontalDivider(color = scheme.outlineVariant, modifier = Modifier.padding(vertical = 4.dp))
            }
        }
    }
}

private fun alignOf(a: Int): TextAlign = when (a) {
    1 -> TextAlign.Center
    2 -> TextAlign.End
    else -> TextAlign.Start
}

fun buildInlineMarkdown(
    text: String,
    linkColor: Color,
    codeBg: Color,
    codeColor: Color,
    linkResolver: (String) -> String = { it },
    imageResolver: (String) -> String = { it },
): AnnotatedString {
    return buildAnnotatedString {
        appendInline(this, text, linkColor, codeBg, codeColor, linkResolver, imageResolver)
    }
}

private fun appendInline(
    b: AnnotatedString.Builder,
    s: String,
    linkColor: Color,
    codeBg: Color,
    codeColor: Color,
    linkResolver: (String) -> String,
    imageResolver: (String) -> String,
) {
    val plain = StringBuilder()
    fun flush() {
        if (plain.isNotEmpty()) {
            b.append(plain.toString())
            plain.clear()
        }
    }
    var i = 0
    val n = s.length
    while (i < n) {
        val rest = s.substring(i)
        // 图片：![alt](url)
        if (rest.startsWith("![")) {
            val closeBracket = s.indexOf(']', i + 2)
            if (closeBracket > 0 && closeBracket + 1 < n && s[closeBracket + 1] == '(') {
                val closeParen = s.indexOf(')', closeBracket + 2)
                if (closeParen > 0) {
                    val alt = s.substring(i + 2, closeBracket)
                    val urlRaw = s.substring(closeBracket + 2, closeParen).trim().substringBefore(' ')
                    val resolved = imageResolver(urlRaw)
                    flush()
                    val label = if (alt.isBlank()) "[图片]" else "[图片: $alt]"
                    val start = b.length
                    b.pushStyle(SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline))
                    b.append(label)
                    b.pop()
                    b.addLink(LinkAnnotation.Url(url = resolved, styles = TextLinkStyles(style = SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline))), start, b.length)
                    i = closeParen + 1
                    continue
                }
            }
        }
        // 链接：[text](url)
        if (s[i] == '[') {
            val closeBracket = s.indexOf(']', i + 1)
            if (closeBracket > i && closeBracket + 1 < n && s[closeBracket + 1] == '(') {
                val closeParen = s.indexOf(')', closeBracket + 2)
                if (closeParen > closeBracket) {
                    val label = s.substring(i + 1, closeBracket)
                    val urlRaw = s.substring(closeBracket + 2, closeParen).trim()
                    val url = urlRaw.substringBefore(' ').trim('<', '>')
                    val resolved = linkResolver(url)
                    flush()
                    val start = b.length
                    b.pushStyle(SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline))
                    appendInline(b, label, linkColor, codeBg, codeColor, linkResolver, imageResolver)
                    b.pop()
                    if (resolved.isNotBlank()) {
                        b.addLink(LinkAnnotation.Url(url = resolved, styles = TextLinkStyles(style = SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline))), start, b.length)
                    }
                    i = closeParen + 1
                    continue
                }
            }
        }
        // 行内代码
        if (s[i] == '`') {
            var tickEnd = i
            while (tickEnd < n && s[tickEnd] == '`') tickEnd++
            val ticks = s.substring(i, tickEnd)
            val close = s.indexOf(ticks, tickEnd)
            if (close > tickEnd) {
                flush()
                b.pushStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = codeBg, color = codeColor, fontSize = 13.sp))
                b.append(s.substring(tickEnd, close))
                b.pop()
                i = close + ticks.length
                continue
            }
        }
        // 粗体
        if (rest.startsWith("**") || rest.startsWith("__")) {
            val marker = rest.substring(0, 2)
            val close = s.indexOf(marker, i + 2)
            if (close > i + 2) {
                flush()
                b.pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
                appendInline(b, s.substring(i + 2, close), linkColor, codeBg, codeColor, linkResolver, imageResolver)
                b.pop()
                i = close + 2
                continue
            }
        }
        // 删除线
        if (rest.startsWith("~~")) {
            val close = s.indexOf("~~", i + 2)
            if (close > i + 2) {
                flush()
                b.pushStyle(SpanStyle(textDecoration = TextDecoration.LineThrough))
                appendInline(b, s.substring(i + 2, close), linkColor, codeBg, codeColor, linkResolver, imageResolver)
                b.pop()
                i = close + 2
                continue
            }
        }
        // 斜体
        if ((s[i] == '*' || s[i] == '_') && i + 1 < n && !s[i + 1].isWhitespace()) {
            val marker = s[i]
            val prevOk = marker != '_' || i == 0 || !s[i - 1].isLetterOrDigit()
            if (prevOk) {
                var close = -1
                var k = i + 1
                while (k < n) {
                    if (s[k] == marker && (k + 1 >= n || !s[k + 1].isLetterOrDigit() || marker == '*')) {
                        close = k; break
                    }
                    k++
                }
                if (close > i + 1) {
                    flush()
                    b.pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
                    appendInline(b, s.substring(i + 1, close), linkColor, codeBg, codeColor, linkResolver, imageResolver)
                    b.pop()
                    i = close + 1
                    continue
                }
            }
        }
        // 裸 URL
        if (rest.startsWith("http://") || rest.startsWith("https://")) {
            var j = i
            while (j < n && !s[j].isWhitespace() && s[j] != '<' && s[j] != '>' && s[j] != ')' && s[j] != '，' && s[j] != '。') j++
            val url = s.substring(i, j).trimEnd('.', ',', ';', ':', '!', '?')
            flush()
            val start = b.length
            b.pushStyle(SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline))
            b.append(url)
            b.pop()
            if (url.isNotBlank()) {
                b.addLink(LinkAnnotation.Url(url = linkResolver(url), styles = TextLinkStyles(style = SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline))), start, b.length)
            }
            i += url.length
            continue
        }
        // 转义
        if (s[i] == '\\' && i + 1 < n) {
            plain.append(s[i + 1]); i += 2; continue
        }
        plain.append(s[i])
        i++
    }
    flush()
}
