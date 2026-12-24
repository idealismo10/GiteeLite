package com.dsh.giteelite.core.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class SyntaxPalette(
    val comment: Color,
    val keyword: Color,
    val string: Color,
    val number: Color,
    val annotation: Color,
    val tag: Color,
    val plain: Color,
)

@Composable
fun rememberSyntaxPalette(): SyntaxPalette {
    val c = MaterialTheme.colorScheme
    return remember(c) {
        SyntaxPalette(
            comment = c.onSurfaceVariant.copy(alpha = 0.75f),
            keyword = c.primary,
            string = c.tertiary,
            number = c.secondary,
            annotation = c.error,
            tag = c.primary,
            plain = c.onSurface,
        )
    }
}

fun languageFromFilename(name: String): String {
    val ext = name.substringAfterLast('.', "").lowercase()
    val base = name.substringBeforeLast('.').lowercase()
    return when {
        base == "dockerfile" -> "dockerfile"
        base == "makefile" -> "makefile"
        ext in setOf("kt", "kts") -> "kotlin"
        ext == "java" -> "java"
        ext == "py" -> "python"
        ext in setOf("js", "mjs", "cjs", "jsx") -> "javascript"
        ext in setOf("ts", "tsx") -> "typescript"
        ext == "go" -> "go"
        ext in setOf("c", "h") -> "c"
        ext in setOf("cpp", "cc", "cxx", "hpp", "hh") -> "cpp"
        ext in setOf("cs", "fs") -> "csharp"
        ext in setOf("rs", "fs") -> "rust"
        ext == "swift" -> "swift"
        ext == "dart" -> "dart"
        ext in setOf("sh", "bash", "zsh", "fish") -> "shell"
        ext == "ps1" -> "powershell"
        ext in setOf("yml", "yaml") -> "yaml"
        ext == "toml" -> "toml"
        ext == "json" -> "json"
        ext in setOf("xml", "html", "htm", "svg", "xhtml") -> "xml"
        ext in setOf("css", "scss", "sass", "less") -> "css"
        ext == "sql" -> "sql"
        ext == "php" -> "php"
        ext == "rb" -> "ruby"
        ext == "lua" -> "lua"
        ext in setOf("md", "markdown") -> "markdown"
        ext == "gradle" || ext == "groovy" -> "groovy"
        ext == "proto" -> "proto"
        ext in setOf("txt", "log", "csv", "tsv") -> "text"
        else -> ""
    }
}

private val keywordsByLanguage: Map<String, Set<String>> = mapOf(
    "kotlin" to setOf("package", "import", "class", "interface", "object", "fun", "val", "var", "if", "else", "when", "for", "while", "do", "return", "break", "continue", "try", "catch", "finally", "throw", "null", "true", "false", "this", "super", "is", "in", "as", "data", "sealed", "enum", "private", "public", "protected", "internal", "override", "open", "abstract", "suspend", "inline", "companion", "lateinit", "by", "get", "set", "init", "typealias", "where", "out", "vararg"),
    "java" to setOf("package", "import", "class", "interface", "enum", "extends", "implements", "public", "private", "protected", "static", "final", "void", "int", "long", "double", "float", "boolean", "char", "byte", "short", "if", "else", "for", "while", "do", "switch", "case", "default", "return", "break", "continue", "try", "catch", "finally", "throw", "throws", "new", "null", "true", "false", "this", "super", "abstract", "synchronized", "volatile", "transient", "native", "instanceof", "record", "var"),
    "python" to setOf("def", "class", "import", "from", "as", "if", "elif", "else", "for", "while", "return", "yield", "break", "continue", "try", "except", "finally", "raise", "with", "lambda", "None", "True", "False", "and", "or", "not", "in", "is", "global", "nonlocal", "pass", "async", "await", "assert", "del"),
    "javascript" to setOf("function", "const", "let", "var", "class", "extends", "return", "if", "else", "for", "while", "do", "switch", "case", "default", "break", "continue", "try", "catch", "finally", "throw", "new", "null", "undefined", "true", "false", "this", "super", "import", "export", "from", "async", "await", "yield", "typeof", "instanceof", "in", "of", "delete", "void", "static", "get", "set"),
    "go" to setOf("package", "import", "func", "var", "const", "type", "struct", "interface", "map", "chan", "go", "defer", "if", "else", "for", "range", "switch", "case", "default", "return", "break", "continue", "select", "nil", "true", "false", "make", "new", "len", "cap", "append"),
    "c" to setOf("int", "long", "short", "char", "float", "double", "void", "unsigned", "signed", "struct", "union", "enum", "typedef", "const", "static", "extern", "if", "else", "for", "while", "do", "switch", "case", "default", "return", "break", "continue", "sizeof", "NULL", "true", "false", "include", "define"),
    "shell" to setOf("if", "then", "else", "elif", "fi", "for", "while", "do", "done", "case", "esac", "function", "return", "export", "local", "echo", "cd", "exit", "set", "unset", "source", "readonly"),
    "sql" to setOf("select", "from", "where", "insert", "into", "values", "update", "set", "delete", "create", "table", "drop", "alter", "index", "join", "left", "right", "inner", "outer", "on", "group", "by", "order", "limit", "offset", "having", "as", "and", "or", "not", "null", "distinct", "union", "primary", "key", "foreign", "references", "default"),
    "yaml" to setOf("true", "false", "null"),
    "css" to setOf("import", "media", "keyframes", "important"),
    "ruby" to setOf("def", "class", "module", "end", "if", "elsif", "else", "unless", "while", "for", "return", "do", "begin", "rescue", "ensure", "nil", "true", "false", "self", "require", "include"),
    "rust" to setOf("fn", "let", "mut", "pub", "use", "mod", "struct", "enum", "trait", "impl", "for", "in", "if", "else", "match", "loop", "while", "return", "break", "continue", "self", "Self", "true", "false", "as", "where", "move", "ref", "const", "static", "unsafe", "async", "await", "dyn"),
    "php" to setOf("function", "class", "public", "private", "protected", "static", "return", "if", "else", "elseif", "foreach", "for", "while", "echo", "new", "null", "true", "false", "use", "namespace", "extends", "implements", "array"),
    "swift" to setOf("func", "let", "var", "class", "struct", "enum", "protocol", "extension", "import", "if", "else", "guard", "for", "in", "while", "repeat", "switch", "case", "default", "return", "break", "continue", "nil", "true", "false", "self", "Self", "throws", "try", "catch", "async", "await", "public", "private", "internal", "static", "init", "deinit"),
    "dart" to setOf("void", "var", "final", "const", "class", "extends", "implements", "with", "import", "if", "else", "for", "while", "do", "switch", "case", "default", "return", "break", "continue", "null", "true", "false", "this", "super", "async", "await", "Future", "Stream", "Widget", "State"),
)

private fun keywordsFor(lang: String): Set<String> = when (lang) {
    "kotlin" -> keywordsByLanguage["kotlin"]!!
    "java" -> keywordsByLanguage["java"]!!
    "python" -> keywordsByLanguage["python"]!!
    "javascript", "typescript" -> keywordsByLanguage["javascript"]!!
    "go" -> keywordsByLanguage["go"]!!
    "c", "cpp", "csharp", "groovy", "proto" -> keywordsByLanguage["c"]!!
    "shell", "dockerfile", "makefile", "powershell" -> keywordsByLanguage["shell"]!!
    "sql" -> keywordsByLanguage["sql"]!!
    "yaml", "toml" -> keywordsByLanguage["yaml"]!!
    "css" -> keywordsByLanguage["css"]!!
    "ruby" -> keywordsByLanguage["ruby"]!!
    "rust" -> keywordsByLanguage["rust"]!!
    "php" -> keywordsByLanguage["php"]!!
    "swift" -> keywordsByLanguage["swift"]!!
    "dart" -> keywordsByLanguage["dart"]!!
    else -> emptySet()
}

private fun lineCommentMarkers(lang: String): List<String> = when (lang) {
    "python", "shell", "yaml", "toml", "ruby", "dockerfile", "makefile", "powershell" -> listOf("#")
    "sql" -> listOf("--")
    "xml", "html" -> listOf("<!--")
    "" -> emptyList()
    else -> listOf("//")
}

fun highlightCodeLine(line: String, language: String, palette: SyntaxPalette): AnnotatedString {
    val lang = language.lowercase()
    if (lang.isBlank() || lang == "text" || lang == "markdown") {
        return AnnotatedString(line)
    }
    val keywords = keywordsFor(lang)
    val comments = lineCommentMarkers(lang)
    return buildAnnotatedString {
        var i = 0
        val n = line.length
        var plainStart = 0
        fun flushPlain(end: Int) {
            if (end > plainStart) {
                withStyle(SpanStyle(color = palette.plain)) { append(line.substring(plainStart, end)) }
            }
        }
        while (i < n) {
            val ch = line[i]
            val two = if (i + 1 < n) line.substring(i, i + 2) else ""
            val three = if (i + 2 < n) line.substring(i, i + 3) else ""
            // 注释
            val commentMatch = comments.any { line.startsWith(it, i) && (it != "#" || i == 0 || line[i - 1].isWhitespace()) }
            if (commentMatch) {
                flushPlain(i)
                withStyle(SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic)) { append(line.substring(i)) }
                i = n; plainStart = n
                break
            }
            // 字符串
            if (ch == '"' || ch == '\'' || (ch == '`' && lang in setOf("javascript", "typescript", "go"))) {
                flushPlain(i)
                val quote = ch
                var j = i + 1
                while (j < n) {
                    if (line[j] == '\\') { j += 2; continue }
                    if (line[j] == quote) { j++; break }
                    j++
                }
                val end = j.coerceAtMost(n)
                withStyle(SpanStyle(color = palette.string)) { append(line.substring(i, end)) }
                i = end; plainStart = i
                continue
            }
            // XML/HTML 标签
            if ((lang == "xml" || lang == "html") && ch == '<') {
                val close = line.indexOf('>', i)
                if (close > i) {
                    flushPlain(i)
                    withStyle(SpanStyle(color = palette.tag)) { append(line.substring(i, close + 1)) }
                    i = close + 1; plainStart = i
                    continue
                }
            }
            // 注解
            if (ch == '@' && i + 1 < n && (line[i + 1].isLetter() || line[i + 1] == '_')) {
                var j = i + 1
                while (j < n && (line[j].isLetterOrDigit() || line[j] == '_')) j++
                flushPlain(i)
                withStyle(SpanStyle(color = palette.annotation)) { append(line.substring(i, j)) }
                i = j; plainStart = i
                continue
            }
            // 数字
            if (ch.isDigit() && (i == 0 || !line[i - 1].isLetterOrDigit() && line[i - 1] != '_')) {
                var j = i
                while (j < n && (line[j].isLetterOrDigit() || line[j] == '_' || line[j] == '.')) j++
                flushPlain(i)
                withStyle(SpanStyle(color = palette.number)) { append(line.substring(i, j)) }
                i = j; plainStart = i
                continue
            }
            // 标识符/关键字
            if (ch.isLetter() || ch == '_') {
                var j = i + 1
                while (j < n && (line[j].isLetterOrDigit() || line[j] == '_')) j++
                val word = line.substring(i, j)
                if (word in keywords) {
                    flushPlain(i)
                    withStyle(SpanStyle(color = palette.keyword, fontWeight = FontWeight.SemiBold)) { append(word) }
                    i = j; plainStart = i
                    continue
                }
                i = j
                continue
            }
            i++
        }
        flushPlain(n)
    }
}

@Composable
fun CodeBlockView(
    code: String,
    language: String,
    modifier: Modifier = Modifier,
    maxInitialLines: Int = 80,
) {
    val palette = rememberSyntaxPalette()
    val lines = remember(code) { code.split('\n') }
    var expanded by remember { mutableStateOf(false) }
    val visibleCount = if (expanded) lines.size else lines.size.coerceAtMost(maxInitialLines)
    val annotated = remember(code, language, palette, visibleCount) {
        val shown = lines.take(visibleCount).joinToString("\n")
        highlightCodeText(shown, language, palette)
    }
    val codeFont = LocalCodeFontSize.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(modifier = Modifier.fillMaxWidth().animateContentSize()) {
            if (language.isNotBlank()) {
                Text(
                    text = language,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 12.dp, top = 8.dp, end = 12.dp),
                )
            }
            Box(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                Text(
                    text = annotated,
                    fontFamily = FontFamily.Monospace,
                    fontSize = codeFont.sp,
                    lineHeight = (codeFont * 1.5f).sp,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    softWrap = false,
                )
            }
            if (lines.size > maxInitialLines) {
                TextButton(
                    onClick = { expanded = !expanded },
                    modifier = Modifier.padding(horizontal = 4.dp),
                ) {
                    Text(if (expanded) "收起代码" else "展开全部（共 ${lines.size} 行）")
                }
            }
        }
    }
}

private fun highlightCodeText(code: String, language: String, palette: SyntaxPalette): AnnotatedString {
    return buildAnnotatedString {
        val lines = code.split('\n')
        lines.forEachIndexed { idx, line ->
            val hl = highlightCodeLine(line, language, palette)
            append(hl)
            if (idx < lines.lastIndex) append("\n")
        }
    }
}

/** 全屏文件查看里的单行（带行号；支持关键词高亮、自动换行与长按复制）。 */
@Composable
fun CodeLineRow(
    lineNumber: Int,
    line: String,
    language: String,
    modifier: Modifier = Modifier,
    highlight: String? = null,
    softWrap: Boolean = false,
    onLongClick: (() -> Unit)? = null,
) {
    val palette = rememberSyntaxPalette()
    val base = remember(line, language, palette) { highlightCodeLine(line, language, palette) }
    val annotated = remember(base, highlight, line) {
        if (highlight.isNullOrBlank()) base else buildAnnotatedString {
            append(base)
            var idx = line.indexOf(highlight, 0, ignoreCase = true)
            while (idx >= 0) {
                addStyle(SpanStyle(background = Color(0x66FFC107)), idx, (idx + highlight.length).coerceAtMost(line.length))
                idx = line.indexOf(highlight, idx + highlight.length.coerceAtLeast(1), ignoreCase = true)
            }
        }
    }
    val codeFont = LocalCodeFontSize.current
    val rowModifier = modifier.fillMaxWidth().then(
        if (onLongClick != null) Modifier.combinedClickable(onClick = {}, onLongClick = onLongClick) else Modifier
    )
    Row(modifier = rowModifier) {
        Text(
            text = lineNumber.toString(),
            fontFamily = FontFamily.Monospace,
            fontSize = (codeFont - 2).coerceAtLeast(9).sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
            modifier = Modifier.widthIn(min = 40.dp).padding(start = 8.dp, end = 8.dp),
            maxLines = 1,
            overflow = TextOverflow.Clip,
        )
        if (softWrap) {
            Text(
                text = annotated,
                fontFamily = FontFamily.Monospace,
                fontSize = codeFont.sp,
                lineHeight = (codeFont * 1.5f).sp,
                softWrap = true,
                modifier = Modifier.weight(1f).padding(end = 16.dp),
            )
        } else {
            Box(Modifier.horizontalScroll(rememberScrollState())) {
                Text(
                    text = annotated,
                    fontFamily = FontFamily.Monospace,
                    fontSize = codeFont.sp,
                    lineHeight = (codeFont * 1.5f).sp,
                    softWrap = false,
                    modifier = Modifier.padding(end = 16.dp),
                )
            }
        }
    }
}
