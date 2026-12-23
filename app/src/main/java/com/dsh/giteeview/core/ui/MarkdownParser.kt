package com.dsh.giteeview.core.ui

/** 纯 Kotlin 的轻量 Markdown 块级解析器（不执行 HTML/脚本），便于单元测试。 */
sealed interface MdBlock {
    data class Heading(val level: Int, val text: String) : MdBlock
    data class Paragraph(val text: String) : MdBlock
    data class Code(val language: String, val code: String) : MdBlock
    data class Quote(val blocks: List<MdBlock>) : MdBlock
    data class ListBlock(val ordered: Boolean, val items: List<MdListItem>) : MdBlock
    data class Table(val headers: List<String>, val rows: List<List<String>>, val alignments: List<Int>) : MdBlock
    data class Image(val alt: String, val url: String) : MdBlock
    data object Hr : MdBlock
}

data class MdListItem(val text: String, val checked: Boolean? = null, val depth: Int = 0, val number: Int = 0)

object MarkdownParser {
    private val headingRe = Regex("^(#{1,6})\\s+(.*?)\\s*#*\\s*$")
    private val hrRe = Regex("^\\s{0,3}([-*_])(\\s*\\1){2,}\\s*$")
    private val listRe = Regex("^(\\s*)([-*+]|\\d+[.)])\\s+(.*)$")
    private val imageRe = Regex("^!\\[([^\\]]*)\\]\\(\\s*<?([^)\\s>]+)>?(?:\\s+\"[^\"]*\")?\\s*\\)\\s*$")
    private val fenceRe = Regex("^\\s{0,3}(```+|~~~+)(.*)$")
    private val tableSepRe = Regex("^\\s*\\|?\\s*:?-{2,}:?\\s*(\\|\\s*:?-{2,}:?\\s*)*\\|?\\s*$")

    fun parse(input: String): List<MdBlock> {
        val text = normalizeHtml(input).replace("\r\n", "\n").replace('\r', '\n').replace("\t", "    ")
        val lines = text.split('\n')
        val blocks = mutableListOf<MdBlock>()
        var i = 0
        val sb = StringBuilder()

        fun flushParagraph() {
            if (sb.isNotEmpty()) {
                val p = sb.toString().trim()
                if (p.isNotEmpty()) blocks.add(MdBlock.Paragraph(p))
                sb.clear()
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
                while (i < lines.size) {
                    val l = lines[i]
                    if (l.trim().startsWith(marker.take(3)) && Regex("^\\s*" + Regex.escape(marker.take(3)) + "+\\s*$").matches(l)) break
                    code.append(l).append('\n')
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
                var current: MdListItem? = null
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
                        current = MdListItem(body, checked, depth = (indent / 2).coerceAtMost(6), number = if (ordered) number else 0)
                        items.add(current)
                        if (ordered) number++
                        i++
                    } else if (l.isBlank()) {
                        // 空行后如果仍是列表项则继续，否则结束
                        val next = lines.getOrNull(i + 1)
                        if (next != null && listRe.matches(next)) {
                            i++
                            continue
                        }
                        break
                    } else if (l.startsWith("  ") || l.startsWith("\t")) {
                        // 续行
                        val last = items.lastOrNull()
                        if (last != null) {
                            items[items.lastIndex] = last.copy(text = last.text + "\n" + l.trim())
                        }
                        i++
                    } else {
                        break
                    }
                }
                blocks.add(MdBlock.ListBlock(ordered, items))
                continue
            }

            val im = imageRe.find(trimmed)
            if (im != null) {
                flushParagraph()
                blocks.add(MdBlock.Image(im.groupValues[1], im.groupValues[2]))
                i++
                continue
            }

            // 普通段落
            sb.append(line.trimEnd()).append('\n')
            i++
        }
        flushParagraph()
        return blocks
    }

    private fun splitTableRow(row: String): List<String> {
        var s = row.trim()
        if (s.startsWith("|")) s = s.substring(1)
        if (s.endsWith("|")) s = s.dropLast(1)
        // 支持 \| 转义
        val result = mutableListOf<String>()
        val cur = StringBuilder()
        var k = 0
        while (k < s.length) {
            val c = s[k]
            if (c == '\\' && k + 1 < s.length && s[k + 1] == '|') {
                cur.append('|'); k += 2
            } else if (c == '|') {
                result.add(cur.toString().trim()); cur.clear(); k++
            } else {
                cur.append(c); k++
            }
        }
        result.add(cur.toString().trim())
        return result
    }

    private val htmlTagRe = Regex("<\\s*/?\\s*(p|div|a|img|br|hr|ul|ol|li|h[1-6]|code|pre|table|tr|td|th|blockquote|strong|em|b|i|span|details|summary)\\b", RegexOption.IGNORE_CASE)

    /** 将 Gitee 评论常见的简单 HTML 转为安全 Markdown 文本（不保留任何可执行内容）。 */
    fun normalizeHtml(input: String): String {
        if (!htmlTagRe.containsMatchIn(input)) return input
        var s = input
        // 整块移除脚本、样式与注释：不执行也不展示其中内容
        s = Regex("<script\\b[^>]*>.*?</script>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).replace(s, "")
        s = Regex("<style\\b[^>]*>.*?</style>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).replace(s, "")
        s = Regex("<!--.*?-->", RegexOption.DOT_MATCHES_ALL).replace(s, "")
        // 包裹单张图片的链接：去掉外层 <a>，保留图片本身，避免生成 [![](img)](href)
        s = Regex("<a\\b[^>]*>\\s*(<img\\b[^>]*?>)\\s*</a>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).replace(s) { it.groupValues[1] }
        // 其余链接：若内部含图片则同样只保留内部 HTML，否则转为 Markdown 链接
        s = Regex("<a\\b[^>]*?href\\s*=\\s*[\"']([^\"']+)[\"'][^>]*?>(.*?)</a>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).replace(s) { m ->
            val url = m.groupValues[1]
            val rawInner = m.groupValues[2]
            if (rawInner.contains("<img", ignoreCase = true)) rawInner
            else {
                val inner = rawInner.replace(Regex("<[^>]+>"), "").trim()
                if (inner.isBlank()) "" else "[$inner]($url)"
            }
        }
        // 粗体 / 强调
        s = Regex("<(strong|b)\\b[^>]*>(.*?)</\\1>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).replace(s) { "**${it.groupValues[2]}**" }
        s = Regex("<(em|i)\\b[^>]*>(.*?)</\\1>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).replace(s) { "*${it.groupValues[2]}*" }
        s = Regex("<img\\b[^>]*?>", RegexOption.IGNORE_CASE).replace(s) { m ->
            val tag = m.value
            val src = Regex("src\\s*=\\s*[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE).find(tag)?.groupValues?.get(1).orEmpty()
            val alt = Regex("alt\\s*=\\s*[\"']([^\"']*)[\"']", RegexOption.IGNORE_CASE).find(tag)?.groupValues?.get(1).orEmpty()
            if (src.isBlank()) "" else "\n![$alt]($src)\n"
        }
        s = Regex("<br\\s*/?>", RegexOption.IGNORE_CASE).replace(s, "\n")
        s = Regex("<(li|tr)\\b[^>]*>", RegexOption.IGNORE_CASE).replace(s, "\n- ")
        s = Regex("<(/?)(p|div|h[1-6]|ul|ol|table|blockquote|pre|details|summary)\\b[^>]*>", RegexOption.IGNORE_CASE).replace(s, "\n\n")
        s = Regex("<code\\b[^>]*>", RegexOption.IGNORE_CASE).replace(s, "`")
        s = Regex("</code>", RegexOption.IGNORE_CASE).replace(s, "`")
        s = Regex("<[^>]+>").replace(s, "")
        s = s.replace("&nbsp;", " ").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"")
            .replace("&#39;", "'").replace("&apos;", "'").replace("&amp;", "&")
        // 压缩过多空行
        s = Regex("\\n{3,}").replace(s, "\n\n")
        return s.trim()
    }
}
