package com.dsh.giteelite.core.ui

/** 纯 Kotlin 的轻量 Markdown 块级解析器（不执行 HTML/脚本），便于单元测试。 */
sealed interface MdBlock {
    data class Heading(val level: Int, val text: String) : MdBlock
    data class Paragraph(val text: String) : MdBlock
    data class Code(val language: String, val code: String) : MdBlock
    data class Quote(val blocks: List<MdBlock>) : MdBlock
    data class ListBlock(val ordered: Boolean, val items: List<MdListItem>) : MdBlock
    data class Table(val headers: List<String>, val rows: List<List<String>>, val alignments: List<Int>) : MdBlock
    data class Image(
        val alt: String,
        val url: String,
        val linkUrl: String? = null,
        val widthDp: Int? = null,
        val heightDp: Int? = null,
    ) : MdBlock
    data object Hr : MdBlock
}

data class MdListItem(
    val text: String,
    val checked: Boolean? = null,
    val depth: Int = 0,
    val number: Int = 0,
    val children: List<MdBlock> = emptyList(),
)

object MarkdownParser {
    private val headingRe = Regex("^(#{1,6})\\s+(.*?)\\s*#*\\s*$")
    private val setextRe = Regex("^(=+|-+)\\s*$")
    private val hrRe = Regex("^\\s{0,3}([-*_])(\\s*\\1){2,}\\s*$")
    private val listRe = Regex("^(\\s*)([-*+]|\\d+[.)])\\s+(.*)$")
    private val listFenceRe = Regex("^(\\s*)(```+|~~~+)(.*)$")
    private val imageRe = Regex("^!\\[([^\\]]*)\\]\\(\\s*<?([^)\\s>]+)>?(?:\\s+\"([^\"]*)\")?\\s*\\)\\s*$")
    private val linkedImageRe = Regex("^\\[!\\[([^\\]]*)\\]\\(\\s*<?([^)\\s>]+)>?(?:\\s+\"([^\"]*)\")?\\s*\\)\\]\\(\\s*<?([^)\\s>]+)>?(?:\\s+\"([^\"]*)\")?\\s*\\)\\s*$")
    private val fenceRe = Regex("^\\s{0,3}(```+|~~~+)(.*)$")
    private val tableSepRe = Regex("^\\s*\\|?\\s*:?-+:?\\s*(\\|\\s*:?-+:?\\s*)*\\|?\\s*$")

    fun parse(input: String): List<MdBlock> {
        val text = normalizeHtml(input).replace("\r\n", "\n").replace('\r', '\n').replace("\t", "    ")
        val lines = text.split('\n')
        val blocks = mutableListOf<MdBlock>()
        var i = 0
        val paraLines = mutableListOf<String>()

        fun flushParagraph() {
            if (paraLines.isNotEmpty()) {
                val p = joinSoftLines(paraLines).trim()
                if (p.isNotEmpty()) blocks.add(MdBlock.Paragraph(p))
                paraLines.clear()
            }
        }

        while (i < lines.size) {
            val line = lines[i]
            val trimmed = line.trim()

            // 围栏代码块
            val fence = fenceRe.find(line)
            if (fence != null) {
                flushParagraph()
                val marker = fence.groupValues[1]
                val lang = fence.groupValues[2].trim().split(Regex("\\s+")).firstOrNull().orEmpty()
                val code = StringBuilder()
                i++
                val closeRe = fenceCloseRe(marker)
                while (i < lines.size && !closeRe.matches(lines[i])) {
                    code.append(lines[i]).append('\n')
                    i++
                }
                if (i < lines.size) i++
                blocks.add(MdBlock.Code(lang, code.toString().trimEnd('\n')))
                continue
            }

            if (trimmed.isEmpty()) {
                flushParagraph()
                i++
                continue
            }

            val h = headingRe.find(trimmed)
            if (h != null) {
                flushParagraph()
                blocks.add(MdBlock.Heading(h.groupValues[1].length, h.groupValues[2].trim()))
                i++
                continue
            }

            // Setext 标题：段落紧跟 === / ---
            val setext = setextRe.matchEntire(trimmed)
            if (setext != null && paraLines.isNotEmpty()) {
                val level = if (setext.groupValues[1].startsWith("=")) 1 else 2
                val headingText = joinSoftLines(paraLines).trim()
                paraLines.clear()
                blocks.add(MdBlock.Heading(level, headingText))
                i++
                continue
            }

            if (hrRe.matches(line) && !trimmed.startsWith("- ") && !trimmed.startsWith("* ")) {
                flushParagraph()
                blocks.add(MdBlock.Hr)
                i++
                continue
            }

            if (trimmed.startsWith(">")) {
                flushParagraph()
                val quoteLines = mutableListOf<String>()
                while (i < lines.size && lines[i].trim().startsWith(">")) {
                    quoteLines.add(lines[i].trim().removePrefix(">").removePrefix(" "))
                    i++
                }
                blocks.add(MdBlock.Quote(parse(quoteLines.joinToString("\n"))))
                continue
            }

            // 表格：当前行含 | 且下一行是分隔行
            if (trimmed.contains('|') && i + 1 < lines.size && tableSepRe.matches(lines[i + 1])) {
                flushParagraph()
                val headers = splitTableRow(lines[i])
                val aligns = splitTableRow(lines[i + 1]).map { cell ->
                    val c = cell.trim()
                    when {
                        c.startsWith(":") && c.endsWith(":") -> 1
                        c.endsWith(":") -> 2
                        else -> 0
                    }
                }
                val rows = mutableListOf<List<String>>()
                i += 2
                while (i < lines.size && lines[i].contains('|') && lines[i].isNotBlank()) {
                    val cells = splitTableRow(lines[i])
                    rows.add(List(headers.size) { idx -> cells.getOrElse(idx) { "" } })
                    i++
                }
                blocks.add(MdBlock.Table(headers, rows, aligns))
                continue
            }

            val lm = listRe.find(line)
            if (lm != null) {
                flushParagraph()
                val ordered = lm.groupValues[2].first().isDigit()
                val items = mutableListOf<MdListItem>()
                var number = lm.groupValues[2].dropLast(1).toIntOrNull() ?: 1
                while (i < lines.size) {
                    val l = lines[i]
                    val m = listRe.find(l)
                    if (m != null) {
                        val indent = m.groupValues[1].length
                        var body = m.groupValues[3]
                        var checked: Boolean? = null
                        val task = Regex("^\\[([ xX])]\\s+(.*)$").find(body)
                        if (task != null) {
                            checked = task.groupValues[1].equals("x", true)
                            body = task.groupValues[2]
                        }
                        items.add(MdListItem(body, checked, depth = (indent / 2).coerceAtMost(6), number = if (ordered) number else 0))
                        if (ordered) number++
                        i++
                        continue
                    }
                    if (l.isBlank()) {
                        // 空行后如果仍是列表项则继续，否则结束
                        val next = lines.getOrNull(i + 1)
                        if (next != null && listRe.matches(next)) {
                            i++
                            continue
                        }
                        break
                    }
                    // 列表项内的缩进围栏代码块
                    val indentedFence = if (l.startsWith(" ") || l.startsWith("\t")) listFenceRe.find(l) else null
                    if (indentedFence != null) {
                        val indentStr = indentedFence.groupValues[1]
                        val marker = indentedFence.groupValues[2]
                        val lang = indentedFence.groupValues[3].trim().split(Regex("\\s+")).firstOrNull().orEmpty()
                        val code = StringBuilder()
                        i++
                        val closeRe = fenceCloseRe(marker)
                        while (i < lines.size && !closeRe.matches(lines[i])) {
                            val cl = lines[i]
                            val stripped = if (cl.startsWith(indentStr)) cl.drop(indentStr.length) else cl.trimStart()
                            code.append(stripped).append('\n')
                            i++
                        }
                        if (i < lines.size) i++
                        val last = items.lastOrNull()
                        val codeBlock = MdBlock.Code(lang, code.toString().trimEnd('\n'))
                        if (last != null) items[items.lastIndex] = last.copy(children = last.children + codeBlock)
                        else blocks.add(codeBlock)
                        continue
                    }
                    if (l.startsWith("  ") || l.startsWith("\t")) {
                        // 续行：单独一行的图片提升为子块，其余按软换行拼进条目文本
                        val last = items.lastOrNull()
                        val t = l.trim()
                        val im = imageRe.find(t)
                        val lim = if (im == null) linkedImageRe.find(t) else null
                        if (last != null && im != null) {
                            val (w, ht) = imageSizeFromTitle(im.groupValues[3])
                            items[items.lastIndex] = last.copy(
                                children = last.children + MdBlock.Image(im.groupValues[1], im.groupValues[2], widthDp = w, heightDp = ht)
                            )
                        } else if (last != null && lim != null) {
                            val (w, ht) = imageSizeFromTitle(lim.groupValues[3])
                            items[items.lastIndex] = last.copy(
                                children = last.children + MdBlock.Image(lim.groupValues[1], lim.groupValues[2], lim.groupValues[4], w, ht)
                            )
                        } else if (last != null) {
                            items[items.lastIndex] = last.copy(text = appendSoftLine(last.text, t))
                        }
                        i++
                        continue
                    }
                    break
                }
                blocks.add(MdBlock.ListBlock(ordered, items))
                continue
            }

            val im = imageRe.find(trimmed)
            if (im != null) {
                flushParagraph()
                val (w, ht) = imageSizeFromTitle(im.groupValues[3])
                blocks.add(MdBlock.Image(im.groupValues[1], im.groupValues[2], widthDp = w, heightDp = ht))
                i++
                continue
            }

            val lim = linkedImageRe.find(trimmed)
            if (lim != null) {
                flushParagraph()
                val (w, ht) = imageSizeFromTitle(lim.groupValues[3])
                blocks.add(MdBlock.Image(lim.groupValues[1], lim.groupValues[2], lim.groupValues[4], w, ht))
                i++
                continue
            }

            // 顶层缩进代码块（4 空格或 Tab）
            if (paraLines.isEmpty() && (line.startsWith("    ") || line.startsWith("\t"))) {
                val code = StringBuilder()
                while (i < lines.size) {
                    val l = lines[i]
                    if (l.isBlank()) {
                        code.append('\n')
                        i++
                    } else if (l.startsWith("    ")) {
                        code.append(l.drop(4)).append('\n')
                        i++
                    } else if (l.startsWith("\t")) {
                        code.append(l.drop(1)).append('\n')
                        i++
                    } else break
                }
                val body = code.toString().trimEnd('\n')
                if (body.isNotBlank()) blocks.add(MdBlock.Code("", body))
                continue
            }

            // 普通段落
            paraLines.add(line.trimStart())
            i++
        }
        flushParagraph()
        return blocks
    }

    /** 围栏闭合：同字符且长度不少于起始围栏，后面不能有 info 文本。 */
    private fun fenceCloseRe(marker: String): Regex {
        val ch = Regex.escape(marker.substring(0, 1))
        return Regex("^\\s*$ch{${marker.length},}\\s*$")
    }

    private fun imageSizeFromTitle(title: String?): Pair<Int?, Int?> {
        if (title.isNullOrBlank()) return null to null
        val m = Regex("gl-size=(\\d+)x(\\d+)").find(title) ?: return null to null
        val w = m.groupValues[1].toIntOrNull()?.takeIf { it in 1..2000 }
        val ht = m.groupValues[2].toIntOrNull()?.takeIf { it in 1..2000 }
        return w to ht
    }

    private fun isCjk(c: Char?): Boolean {
        if (c == null) return false
        val code = c.code
        return code in 0x3000..0x303F || code in 0x3400..0x4DBF || code in 0x4E00..0x9FFF ||
            code in 0xF900..0xFAFF || code in 0xFF00..0xFFEF
    }

    private fun joinSoftLines(lines: List<String>): String {
        val out = StringBuilder()
        var prevHard = false
        for ((idx, raw) in lines.withIndex()) {
            val hard = raw.endsWith("  ") || raw.endsWith("\\")
            val text = (if (raw.endsWith("\\")) raw.dropLast(1) else raw).trimEnd().trimStart()
            if (idx > 0) {
                if (prevHard) out.append('\n')
                else if (isCjk(out.lastOrNull()) && isCjk(text.firstOrNull())) { /* 中文软换行不插空格 */ }
                else out.append(' ')
            }
            out.append(text)
            prevHard = hard
        }
        return out.toString()
    }

    private fun appendSoftLine(existing: String, next: String): String {
        if (existing.isEmpty()) return next
        val hard = existing.endsWith("  ") || existing.endsWith("\\")
        val base = (if (existing.endsWith("\\")) existing.dropLast(1) else existing).trimEnd()
        val add = next.trim()
        if (add.isEmpty()) return base
        return when {
            hard -> base + "\n" + add
            isCjk(base.lastOrNull()) && isCjk(add.firstOrNull()) -> base + add
            else -> "$base $add"
        }
    }

    private fun splitTableRow(row: String): List<String> {
        var s = row.trim()
        if (s.startsWith("|")) s = s.substring(1)
        if (s.endsWith("|")) s = s.dropLast(1)
        // 支持 \| 转义；忽略行内代码中的 |
        val result = mutableListOf<String>()
        val cur = StringBuilder()
        var k = 0
        var codeTicks = 0
        while (k < s.length) {
            val c = s[k]
            if (c == '\\' && k + 1 < s.length && s[k + 1] == '|') {
                cur.append('|'); k += 2
            } else if (c == '`') {
                var end = k
                while (end < s.length && s[end] == '`') end++
                val run = end - k
                if (codeTicks == 0) codeTicks = run else if (codeTicks == run) codeTicks = 0
                cur.append(s, k, end); k = end
            } else if (c == '|' && codeTicks == 0) {
                result.add(cur.toString().trim()); cur.clear(); k++
            } else {
                cur.append(c); k++
            }
        }
        result.add(cur.toString().trim())
        return result
    }

    private const val HTML_TAG_NAMES =
        "a|abbr|article|aside|audio|b|big|blockquote|br|center|code|dd|del|details|div|dl|dt|em|figcaption|figure|font|footer|" +
            "h[1-6]|header|hr|i|iframe|img|ins|kbd|li|main|mark|nav|ol|p|picture|pre|q|s|section|small|source|span|strike|strong|" +
            "sub|summary|sup|svg|table|tbody|td|tfoot|th|thead|tr|tt|u|ul|var|video"
    private val htmlTagRe = Regex("<\\s*/?\\s*(?:$HTML_TAG_NAMES)\\b[^>]*>|<!--", RegexOption.IGNORE_CASE)
    private val stripKnownTagsRe = Regex("<\\s*/?\\s*(?:$HTML_TAG_NAMES)\\b[^>]*>", RegexOption.IGNORE_CASE)

    private val namedEntities = mapOf(
        "nbsp" to " ", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "amp" to "&",
        "mdash" to "—", "ndash" to "–", "hellip" to "…", "copy" to "©", "reg" to "®", "trade" to "™",
        "laquo" to "«", "raquo" to "»", "middot" to "·", "times" to "×", "divide" to "÷", "bull" to "•",
        "rarr" to "→", "larr" to "←", "uarr" to "↑", "darr" to "↓", "emsp" to "　", "ensp" to " ",
        "thinsp" to " ", "le" to "≤", "ge" to "≥", "ne" to "≠",
    )

    private fun decodeEntities(s: String): String {
        var out = Regex("&#[xX]([0-9a-fA-F]+);").replace(s) { m ->
            val cp = m.groupValues[1].toIntOrNull(16)
            if (cp != null && Character.isValidCodePoint(cp)) String(Character.toChars(cp)) else m.value
        }
        out = Regex("&#(\\d+);").replace(out) { m ->
            val cp = m.groupValues[1].toIntOrNull()
            if (cp != null && Character.isValidCodePoint(cp)) String(Character.toChars(cp)) else m.value
        }
        out = Regex("&([a-zA-Z][a-zA-Z0-9]+);").replace(out) { m ->
            namedEntities[m.groupValues[1].lowercase()] ?: m.value
        }
        return out
    }

    private fun htmlAttr(tag: String, name: String): String? {
        val re = Regex("\\b" + Regex.escape(name) + "\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s>]+))", RegexOption.IGNORE_CASE)
        val m = re.find(tag) ?: return null
        return m.groupValues[1].ifEmpty { m.groupValues[2] }.ifEmpty { m.groupValues[3] }.trim()
    }

    private fun parseHtmlDim(v: String?): Int? {
        if (v == null) return null
        val m = Regex("^(\\d+)(?:px)?$", RegexOption.IGNORE_CASE).matchEntire(v.trim()) ?: return null
        return m.groupValues[1].toIntOrNull()?.takeIf { it in 1..2000 }
    }

    private fun htmlImageMarkdown(tag: String, linkHref: String?, linkTitle: String?): String {
        val src = htmlAttr(tag, "src").orEmpty().trim()
        if (src.isBlank()) return ""
        val alt = htmlAttr(tag, "alt").orEmpty()
            .ifBlank { htmlAttr(tag, "title").orEmpty() }
            .ifBlank { linkTitle.orEmpty() }
        val w = parseHtmlDim(htmlAttr(tag, "width"))
        val h = parseHtmlDim(htmlAttr(tag, "height"))
        val sizeMarker = if (w != null && h != null) "gl-size=${w}x${h}" else ""
        val title = sizeMarker.ifBlank { htmlAttr(tag, "title").orEmpty() }
        val safeAlt = alt.replace("[", "(").replace("]", ")")
        val titlePart = if (title.isNotBlank()) " \"${title.replace("\"", "'")}\"" else ""
        val img = "![$safeAlt]($src$titlePart)"
        val href = linkHref?.trim().orEmpty()
        return if (href.isNotEmpty()) "[$img]($href)" else img
    }

    /** 把围栏代码块与行内代码替换为占位符，避免 HTML/实体处理误伤代码内容。 */
    private fun protectCode(input: String, store: MutableList<String>): String {
        fun token(idx: Int) = "\uE000$idx\uE001"
        val lines = input.split('\n')
        val out = mutableListOf<String>()
        var i = 0
        val fenceStartRe = Regex("^\\s{0,3}(```+|~~~+)")
        while (i < lines.size) {
            val f = fenceStartRe.find(lines[i])
            if (f != null) {
                val marker = f.groupValues[1]
                val buf = StringBuilder(lines[i])
                val closeRe = fenceCloseRe(marker)
                i++
                while (i < lines.size) {
                    buf.append('\n').append(lines[i])
                    if (closeRe.matches(lines[i])) {
                        i++
                        break
                    }
                    i++
                }
                val idx = store.size
                store.add(buf.toString())
                out.add(token(idx))
            } else {
                out.add(lines[i])
                i++
            }
        }
        val joined = out.joinToString("\n")
        val sb = StringBuilder()
        var k = 0
        while (k < joined.length) {
            if (joined[k] == '`') {
                var end = k
                while (end < joined.length && joined[end] == '`') end++
                val ticks = joined.substring(k, end)
                val close = joined.indexOf(ticks, end)
                if (close > end) {
                    val idx = store.size
                    store.add(joined.substring(k, close + ticks.length))
                    sb.append(token(idx))
                    k = close + ticks.length
                    continue
                }
            }
            sb.append(joined[k])
            k++
        }
        return sb.toString()
    }

    private fun restoreCode(s: String, store: List<String>): String =
        Regex("\uE000(\\d+)\uE001").replace(s) { m ->
            store.getOrElse(m.groupValues[1].toIntOrNull() ?: -1) { m.value }
        }

    /**
     * 将 Gitee README/评论里的常见 HTML 转为安全 Markdown 文本（不执行脚本、不保留可执行内容）。
     * 围栏代码块与行内代码会先保护，避免把示例里的 <dependency>、<your token> 当成 HTML 删除。
     */
    fun normalizeHtml(input: String): String {
        val store = mutableListOf<String>()
        var s = protectCode(input, store)
        if (!htmlTagRe.containsMatchIn(s)) {
            return restoreCode(decodeEntities(s), store).trim()
        }
        // 整块移除脚本、样式与注释：不执行也不展示其中内容
        s = Regex("<script\\b[^>]*>.*?</script>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).replace(s, "")
        s = Regex("<style\\b[^>]*>.*?</style>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).replace(s, "")
        s = Regex("<!--.*?-->", RegexOption.DOT_MATCHES_ALL).replace(s, "")
        // 链接包图片：保留外层链接与图片尺寸，生成 [![alt](img)](href)
        s = Regex("<a\\b([^>]*)>\\s*(<img\\b[^>]*?>)\\s*</a>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).replace(s) { m ->
            val md = htmlImageMarkdown(m.groupValues[2], htmlAttr(m.groupValues[1], "href"), htmlAttr(m.groupValues[1], "title"))
            if (md.isBlank()) "" else "\n$md\n"
        }
        // 其余链接：内部含图片时逐个转成带链接图片，否则转 Markdown 链接
        s = Regex("<a\\b([^>]*)>(.*?)</a>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).replace(s) { m ->
            val href = htmlAttr("a ${m.groupValues[1]}", "href")
            val linkTitle = htmlAttr("a ${m.groupValues[1]}", "title")
            val rawInner = m.groupValues[2]
            if (rawInner.contains("<img", ignoreCase = true)) {
                Regex("<img\\b[^>]*?>", RegexOption.IGNORE_CASE).replace(rawInner) { im ->
                    val md = htmlImageMarkdown(im.value, href, linkTitle)
                    if (md.isBlank()) "" else "\n$md\n"
                }
            } else {
                val inner = stripKnownTagsRe.replace(rawInner, "").trim()
                if (inner.isBlank()) "" else if (href.isNullOrBlank()) inner else "[$inner]($href)"
            }
        }
        // 独立 <img>：转 Markdown 图片（带尺寸提示）
        s = Regex("<img\\b[^>]*?>", RegexOption.IGNORE_CASE).replace(s) { m ->
            val md = htmlImageMarkdown(m.value, null, null)
            if (md.isBlank()) "" else "\n$md\n"
        }
        // 粗体 / 强调 / 删除线 / 键盘
        s = Regex("<(strong|b)\\b[^>]*>(.*?)</\\1>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).replace(s) { "**${it.groupValues[2]}**" }
        s = Regex("<(em|i)\\b[^>]*>(.*?)</\\1>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).replace(s) { "*${it.groupValues[2]}*" }
        s = Regex("<(del|s|strike)\\b[^>]*>(.*?)</\\1>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).replace(s) { "~~${it.groupValues[2]}~~" }
        s = Regex("<kbd\\b[^>]*>(.*?)</kbd>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).replace(s) { "`${it.groupValues[1]}`" }
        s = Regex("<br\\s*/?>", RegexOption.IGNORE_CASE).replace(s, "\n")
        s = Regex("<li\\b[^>]*>", RegexOption.IGNORE_CASE).replace(s, "\n- ")
        s = Regex("<tr\\b[^>]*>", RegexOption.IGNORE_CASE).replace(s, "\n")
        s = Regex("<(td|th)\\b[^>]*>", RegexOption.IGNORE_CASE).replace(s, "\n")
        s = Regex("<summary\\b[^>]*>", RegexOption.IGNORE_CASE).replace(s, "\n\n")
        s = Regex("</summary\\s*>", RegexOption.IGNORE_CASE).replace(s, "\n\n")
        s = Regex("<(/?)(p|div|h[1-6]|ul|ol|table|blockquote|pre|details|section|article|header|footer|nav|main|aside|figure|figcaption|dl|dt|dd)\\b[^>]*>", RegexOption.IGNORE_CASE).replace(s, "\n\n")
        s = Regex("<code\\b[^>]*>", RegexOption.IGNORE_CASE).replace(s, "`")
        s = Regex("</code\\s*>", RegexOption.IGNORE_CASE).replace(s, "`")
        s = stripKnownTagsRe.replace(s, "")
        s = decodeEntities(s)
        // 压缩过多空行
        s = Regex("\\n{3,}").replace(s, "\n\n")
        return restoreCode(s, store).trim()
    }
}
