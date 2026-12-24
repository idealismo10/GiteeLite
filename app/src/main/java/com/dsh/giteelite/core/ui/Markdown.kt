package com.dsh.giteelite.core.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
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
                    InlineMarkdownText(
                        text = block.text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurface,
                        linkResolver = linkResolver,
                        imageResolver = imageResolver,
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
                            Column(Modifier.fillMaxWidth().padding(start = (item.depth * 16).dp)) {
                                Row(Modifier.fillMaxWidth()) {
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
                                    InlineMarkdownText(
                                        text = item.text,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = scheme.onSurface,
                                        linkResolver = linkResolver,
                                        imageResolver = imageResolver,
                                        lineHeight = 22.sp,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                if (item.children.isNotEmpty()) {
                                    MarkdownBlocks(
                                        blocks = item.children,
                                        modifier = Modifier.padding(start = 26.dp, top = 4.dp),
                                        linkResolver = linkResolver,
                                        imageResolver = imageResolver,
                                        depth = depth + 1,
                                    )
                                }
                            }
                        }
                    }
                }
                is MdBlock.Table -> {
                    Box(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                        Column {
                            Row(Modifier.background(scheme.surfaceContainerHigh)) {
                                block.headers.forEachIndexed { idx, h ->
                                    InlineMarkdownText(
                                        text = h,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = scheme.onSurface,
                                        linkResolver = linkResolver,
                                        imageResolver = imageResolver,
                                        modifier = Modifier.width(140.dp).padding(horizontal = 10.dp, vertical = 8.dp),
                                        textAlign = alignOf(block.alignments.getOrElse(idx) { 0 }),
                                    )
                                }
                            }
                            HorizontalDivider(color = scheme.outlineVariant)
                            block.rows.forEach { row ->
                                Row {
                                    row.forEachIndexed { idx, cell ->
                                        InlineMarkdownText(
                                            text = cell,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = scheme.onSurface,
                                            linkResolver = linkResolver,
                                            imageResolver = imageResolver,
                                            modifier = Modifier.width(140.dp).padding(horizontal = 10.dp, vertical = 8.dp),
                                            textAlign = alignOf(block.alignments.getOrElse(idx) { 0 }),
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
                    val linkResolved = block.linkUrl?.let { remember(it) { linkResolver(it) } }
                    val uriHandler = LocalUriHandler.current
                    val openLink: (() -> Unit)? = linkResolved?.takeIf { it.isNotBlank() }?.let { url ->
                        { runCatching { uriHandler.openUri(url) } }
                    }
                    val lower = resolved.lowercase()
                    val isBadge = lower.contains("img.shields.io") || lower.contains("badgen") || lower.contains("travis-ci") ||
                        lower.contains("codecov") || lower.contains("coveralls") || lower.contains("api.codacy.com") ||
                        (lower.contains(".svg") && (lower.contains("badge") || lower.contains("license") || lower.contains("shields"))) ||
                        (block.linkUrl != null && lower.contains(".svg"))
                    if (isBadge) {
                        BadgeImage(url = resolved, alt = block.alt, onClick = openLink)
                    } else {
                        val imageModifier = if (block.widthDp != null && block.heightDp != null) {
                            Modifier.size(block.widthDp.dp, block.heightDp.dp)
                        } else {
                            Modifier.fillMaxWidth().height(200.dp)
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            NetImage(
                                url = resolved,
                                contentDescription = block.alt,
                                modifier = imageModifier.then(
                                    if (openLink != null) Modifier.clickable { openLink() } else Modifier
                                ),
                                contentScale = ContentScale.Fit,
                                shape = RoundedCornerShape(10.dp),
                                errorText = "图片加载失败",
                            )
                            if (block.alt.isNotBlank()) {
                                Text(
                                    block.alt,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = scheme.onSurfaceVariant,
                                    modifier = if (openLink != null) Modifier.clickable { openLink() } else Modifier,
                                )
                            }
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
    inlineContent: MutableMap<String, InlineTextContent>? = null,
): AnnotatedString {
    return buildAnnotatedString {
        appendInline(this, text, linkColor, codeBg, codeColor, linkResolver, imageResolver, inlineContent)
    }
}

private data class InlineImageSyntax(val alt: String, val url: String, val end: Int)

/** 从 start 处的 open 字符开始找配对的 close，支持括号/方括号嵌套与反斜杠转义。 */
private fun findMatching(s: String, start: Int, open: Char, close: Char): Int {
    var depth = 0
    var i = start
    while (i < s.length) {
        val c = s[i]
        if (c == '\\') { i += 2; continue }
        if (c == open) depth++
        else if (c == close) {
            depth--
            if (depth == 0) return i
        }
        i++
    }
    return -1
}

private fun parseImageAt(s: String, start: Int): InlineImageSyntax? {
    if (!s.startsWith("![", start)) return null
    val closeBracket = findMatching(s, start + 2, '[', ']')
    if (closeBracket <= start || s.getOrNull(closeBracket + 1) != '(') return null
    val closeParen = findMatching(s, closeBracket + 1, '(', ')')
    if (closeParen <= closeBracket) return null
    val alt = s.substring(start + 2, closeBracket)
    val urlRaw = s.substring(closeBracket + 2, closeParen).trim().substringBefore(' ').trim('<', '>')
    return InlineImageSyntax(alt, urlRaw, closeParen + 1)
}

private fun appendInline(
    b: AnnotatedString.Builder,
    s: String,
    linkColor: Color,
    codeBg: Color,
    codeColor: Color,
    linkResolver: (String) -> String,
    imageResolver: (String) -> String,
    inlineContent: MutableMap<String, InlineTextContent>? = null,
    linkTarget: String? = null,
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
        // 自动链接：<https://...> / <mailto:...> / <a@b.com>
        if (s[i] == '<') {
            val auto = Regex("^<((?:https?|ftp)://[^>\\s]+)>").find(rest)
                ?: Regex("^<mailto:([^>\\s]+)>").find(rest)
                ?: Regex("^<([A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,})>").find(rest)
            if (auto != null) {
                val raw = auto.groupValues[1]
                val isMail = rest.startsWith("<mailto:", ignoreCase = true) || (!raw.contains("://") && raw.contains('@'))
                val target = if (isMail) "mailto:$raw" else linkResolver(raw)
                flush()
                val start = b.length
                b.pushStyle(SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline))
                b.append(raw)
                b.pop()
                b.addLink(LinkAnnotation.Url(url = target, styles = TextLinkStyles(style = SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline))), start, b.length)
                i += auto.value.length
                continue
            }
        }
        // 图片：![alt](url)（含位于链接内的图片 [![alt](img)](href)，由外层链接传入 linkTarget）
        if (rest.startsWith("![")) {
            val img = parseImageAt(s, i)
            if (img != null) {
                val resolved = imageResolver(img.url)
                flush()
                if (inlineContent != null) {
                    val id = "mdimg_${inlineContent.size}"
                    val target = linkTarget
                    inlineContent[id] = InlineTextContent(
                        placeholder = Placeholder(
                            width = 9.em,
                            height = 1.6.em,
                            placeholderVerticalAlign = PlaceholderVerticalAlign.Center,
                        ),
                    ) { altText -> MarkdownInlineImage(resolved, altText, target) }
                    b.appendInlineContent(id, img.alt.ifBlank { "图片" })
                } else {
                    val label = if (img.alt.isBlank()) "[图片]" else "[图片: ${img.alt}]"
                    val target = linkTarget ?: resolved
                    val start = b.length
                    b.pushStyle(SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline))
                    b.append(label)
                    b.pop()
                    if (target.isNotBlank()) {
                        b.addLink(LinkAnnotation.Url(url = target, styles = TextLinkStyles(style = SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline))), start, b.length)
                    }
                }
                i = img.end
                continue
            }
        }
        // 链接：[text](url)；括号匹配支持内部嵌套 [![alt](img)](href) 形式的图片
        if (s[i] == '[') {
            val closeBracket = findMatching(s, i, '[', ']')
            if (closeBracket > i && s.getOrNull(closeBracket + 1) == '(') {
                val closeParen = findMatching(s, closeBracket + 1, '(', ')')
                if (closeParen > closeBracket) {
                    val label = s.substring(i + 1, closeBracket)
                    val urlRaw = s.substring(closeBracket + 2, closeParen).trim()
                    val url = urlRaw.substringBefore(' ').trim('<', '>')
                    val resolved = linkResolver(url)
                    flush()
                    val start = b.length
                    b.pushStyle(SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline))
                    appendInline(
                        b, label, linkColor, codeBg, codeColor, linkResolver, imageResolver, inlineContent,
                        linkTarget = resolved.takeIf { it.isNotBlank() } ?: linkTarget,
                    )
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
            val prevOk = marker != "__" || i == 0 || !s[i - 1].isLetterOrDigit()
            if (prevOk) {
                var close = s.indexOf(marker, i + 2)
                if (marker == "__") {
                    while (close > 0 && close + 2 < n && s[close + 2].isLetterOrDigit()) {
                        close = s.indexOf(marker, close + 2)
                    }
                }
                if (close > i + 2) {
                    flush()
                    b.pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
                    appendInline(b, s.substring(i + 2, close), linkColor, codeBg, codeColor, linkResolver, imageResolver, inlineContent)
                    b.pop()
                    i = close + 2
                    continue
                }
            }
        }
        // 删除线
        if (rest.startsWith("~~")) {
            val close = s.indexOf("~~", i + 2)
            if (close > i + 2) {
                flush()
                b.pushStyle(SpanStyle(textDecoration = TextDecoration.LineThrough))
                appendInline(b, s.substring(i + 2, close), linkColor, codeBg, codeColor, linkResolver, imageResolver, inlineContent)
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
                    appendInline(b, s.substring(i + 1, close), linkColor, codeBg, codeColor, linkResolver, imageResolver, inlineContent)
                    b.pop()
                    i = close + 1
                    continue
                }
            }
        }
        // 裸 URL / 邮箱 / www.
        val lowerRest = rest.take(8).lowercase()
        val bareWww = rest.startsWith("www.")
        val bareScheme = lowerRest.startsWith("http://") || lowerRest.startsWith("https://") ||
            lowerRest.startsWith("ftp://") || lowerRest.startsWith("mailto:")
        if (bareWww || bareScheme) {
            var j = i
            while (j < n && !s[j].isWhitespace() && s[j] != '<' && s[j] != '>' && s[j] != ')' && s[j] != '，' && s[j] != '。') j++
            val url = s.substring(i, j).trimEnd('.', ',', ';', ':', '!', '?')
            flush()
            val start = b.length
            b.pushStyle(SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline))
            b.append(url)
            b.pop()
            if (url.isNotBlank()) {
                val target = when {
                    bareWww -> "https://$url"
                    url.startsWith("mailto:", ignoreCase = true) -> url
                    else -> linkResolver(url)
                }
                b.addLink(LinkAnnotation.Url(url = target, styles = TextLinkStyles(style = SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline))), start, b.length)
            }
            i += url.length
            continue
        }
        // 裸邮箱
        if (s[i].isLetterOrDigit() && (i == 0 || (!s[i - 1].isLetterOrDigit() && s[i - 1] != '@' && s[i - 1] != '.'))) {
            val email = Regex("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}").find(rest)
            if (email != null) {
                val raw = email.value
                flush()
                val start = b.length
                b.pushStyle(SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline))
                b.append(raw)
                b.pop()
                b.addLink(LinkAnnotation.Url(url = "mailto:$raw", styles = TextLinkStyles(style = SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline))), start, b.length)
                i += raw.length
                continue
            }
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


@Composable
private fun InlineMarkdownText(
    text: String,
    style: TextStyle,
    color: Color,
    linkResolver: (String) -> String,
    imageResolver: (String) -> String,
    modifier: Modifier = Modifier,
    lineHeight: androidx.compose.ui.unit.TextUnit = androidx.compose.ui.unit.TextUnit.Unspecified,
    textAlign: TextAlign? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val (annotated, inlineContent) = remember(
        text, linkResolver, imageResolver, scheme.primary, scheme.surfaceContainerHigh, scheme.onSurface,
    ) {
        val map = mutableMapOf<String, InlineTextContent>()
        val built = buildInlineMarkdown(
            text, scheme.primary, scheme.surfaceContainerHigh, scheme.onSurface,
            linkResolver, imageResolver, map,
        )
        built to map
    }
    var effectiveStyle = style
    if (lineHeight != androidx.compose.ui.unit.TextUnit.Unspecified) effectiveStyle = effectiveStyle.copy(lineHeight = lineHeight)
    if (textAlign != null) effectiveStyle = effectiveStyle.copy(textAlign = textAlign)
    Text(
        text = annotated,
        style = effectiveStyle,
        color = color,
        inlineContent = inlineContent,
        modifier = modifier,
    )
}

@Composable
private fun MarkdownInlineImage(url: String, alt: String, linkUrl: String? = null) {
    val bitmap by produceState<androidx.compose.ui.graphics.ImageBitmap?>(
        initialValue = ImageLoader.memoryGet(url),
        key1 = url,
    ) {
        if (value == null) value = ImageLoader.load(url)
    }
    val uriHandler = LocalUriHandler.current
    val click = if (!linkUrl.isNullOrBlank()) {
        Modifier.clickable { runCatching { uriHandler.openUri(linkUrl) } }
    } else Modifier
    val bmp = bitmap
    if (bmp != null) {
        Image(
            bitmap = bmp,
            contentDescription = alt,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize().padding(horizontal = 2.dp).then(click),
        )
    } else {
        Box(
            Modifier.fillMaxSize().padding(horizontal = 2.dp).clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.surfaceVariant).then(click),
            contentAlignment = Alignment.Center,
        ) {
            Text("图", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun BadgeImage(url: String, alt: String, onClick: (() -> Unit)? = null) {
    val scheme = MaterialTheme.colorScheme
    var failed by remember(url) { mutableStateOf(false) }
    val bitmap by produceState<androidx.compose.ui.graphics.ImageBitmap?>(
        initialValue = ImageLoader.memoryGet(url),
        key1 = url,
    ) {
        if (value == null) {
            val loaded = ImageLoader.load(url)
            value = loaded
            failed = loaded == null
        }
    }
    val click = if (onClick != null) Modifier.clickable { onClick() } else Modifier
    val bmp = bitmap
    if (bmp != null) {
        val widthDp = (48f * bmp.width / bmp.height.coerceAtLeast(1)).coerceIn(24f, 260f).dp
        Image(
            bitmap = bmp,
            contentDescription = alt.ifBlank { null },
            contentScale = ContentScale.Fit,
            modifier = Modifier.height(48.dp).width(widthDp).clip(RoundedCornerShape(6.dp)).then(click),
        )
    } else {
        Box(
            Modifier.height(24.dp).width(if (failed) 112.dp else 72.dp).clip(RoundedCornerShape(6.dp)).background(scheme.surfaceVariant.copy(alpha = 0.7f)).then(click),
            contentAlignment = Alignment.Center,
        ) {
            Text(if (failed) "图片加载失败" else "加载中…", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
        }
    }
}
