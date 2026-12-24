package com.dsh.giteelite.feature.repo

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dsh.giteelite.AppViewModel
import com.dsh.giteelite.core.data.ContentsResult
import com.dsh.giteelite.core.data.Downloader
import com.dsh.giteelite.core.data.decodeBase64Bytes
import com.dsh.giteelite.core.data.isProbablyBinary
import com.dsh.giteelite.core.model.FileContent
import com.dsh.giteelite.core.network.ApiException
import com.dsh.giteelite.core.ui.AppIcons
import com.dsh.giteelite.core.ui.BackTopBar
import com.dsh.giteelite.core.ui.CodeLineRow
import com.dsh.giteelite.core.ui.EmptyState
import com.dsh.giteelite.core.ui.ErrorState
import com.dsh.giteelite.core.ui.LoadingBox
import com.dsh.giteelite.core.ui.NetImage
import com.dsh.giteelite.core.ui.OfflineBanner
import com.dsh.giteelite.core.ui.TagPill
import com.dsh.giteelite.core.ui.copyText
import com.dsh.giteelite.core.ui.formatBytes
import com.dsh.giteelite.core.ui.languageFromFilename
import com.dsh.giteelite.core.ui.openInBrowser
import com.dsh.giteelite.core.ui.rememberAppHaptics
import kotlinx.coroutines.launch

private val IMAGE_EXTS = setOf("png", "jpg", "jpeg", "gif", "webp", "bmp", "ico")
private val BINARY_EXTS = setOf(
    "zip", "jar", "apk", "aab", "pdf", "exe", "dll", "so", "a", "o", "class", "pyc", "pyo",
    "mp3", "wav", "flac", "ogg", "mp4", "mov", "avi", "mkv", "webm",
    "ttf", "otf", "woff", "woff2", "7z", "rar", "tar", "gz", "bz2", "xz", "zst",
    "db", "sqlite", "bin", "dat", "img", "iso", "doc", "docx", "xls", "xlsx", "ppt", "pptx",
)

private const val MAX_TEXT_BYTES = 1_000_000L
private const val MAX_RENDER_LINES = 12_000

@Composable
fun FileViewerScreen(vm: AppViewModel, owner: String, repo: String, path: String, ref: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = rememberAppHaptics()
    val snackbar = remember { SnackbarHostState() }
    val listState = rememberLazyListState()
    var file by remember { mutableStateOf<FileContent?>(null) }
    var isDirectory by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var stale by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var reloadTick by remember { mutableStateOf(0) }
    var searchMode by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var matchIndex by remember { mutableIntStateOf(0) }
    var wrap by rememberSaveable { mutableStateOf(false) }
    var downloading by remember { mutableStateOf(false) }

    suspend fun load(force: Boolean) {
        loading = file == null
        try {
            val cached = vm.repo.contents(owner, repo, path, ref, force = force)
            when (val v = cached.value) {
                is ContentsResult.File -> { file = v.file; isDirectory = false; error = null }
                is ContentsResult.Directory -> { file = null; isDirectory = true; error = null }
            }
            stale = cached.isStale
        } catch (e: ApiException) {
            error = e.userMessage
        } catch (e: Exception) {
            error = "加载文件失败：${e.message ?: "未知错误"}"
        } finally {
            loading = false
        }
    }

    LaunchedEffect(owner, repo, path, ref, reloadTick) { load(force = false) }

    val fileName = path.substringAfterLast('/')
    val ext = fileName.substringAfterLast('.', "").lowercase()
    val isImageExt = ext in IMAGE_EXTS
    val language = remember(fileName) { languageFromFilename(fileName) }
    val rawUrl = file?.downloadUrl?.takeIf { it.isNotBlank() } ?: "https://gitee.com/$owner/$repo/raw/${encodeRef(ref)}/${encodeUrlPath(path)}"
    val webUrl = file?.htmlUrl?.takeIf { it.isNotBlank() } ?: "https://gitee.com/$owner/$repo/blob/${encodeRef(ref)}/${encodeUrlPath(path)}"

    val decoded = remember(file?.content, file?.size) {
        val fc = file ?: return@remember null
        val tooLarge = fc.size > MAX_TEXT_BYTES
        val bytes = if (tooLarge) ByteArray(0) else decodeBase64Bytes(fc.content)
        val isImage = ext in IMAGE_EXTS
        val binary = !isImage && (ext in BINARY_EXTS || (!tooLarge && isProbablyBinary(bytes)) || (bytes.isNotEmpty() && bytes.any { it == 0.toByte() }))
        val text = if (tooLarge || binary || isImage) "" else String(bytes, Charsets.UTF_8).replace("\r\n", "\n")
        Decoded(tooLarge = tooLarge, isImage = isImage, binary = binary, text = text, textBytes = bytes.size)
    }
    val isTextReadable = decoded != null && !decoded.tooLarge && !decoded.binary && !decoded.isImage
    val lines = remember(decoded?.text) {
        val t = decoded?.text ?: return@remember emptyList()
        t.split('\n').let { if (it.size > 1 && it.last().isEmpty()) it.dropLast(1) else it }
    }
    val shownLines = remember(lines) { lines.take(MAX_RENDER_LINES) }
    val matches = remember(shownLines, searchQuery) {
        val q = searchQuery.trim()
        if (q.isBlank()) emptyList() else shownLines.withIndex().filter { it.value.contains(q, ignoreCase = true) }.map { it.index }
    }
    LaunchedEffect(matches) {
        if (matches.isNotEmpty()) {
            matchIndex = 0
            runCatching { listState.scrollToItem(matches.first()) }
        }
    }

    fun jumpMatch(delta: Int) {
        if (matches.isEmpty()) return
        matchIndex = (matchIndex + delta + matches.size) % matches.size
        val target = matches[matchIndex]
        if (target < shownLines.size) {
            scope.launch { runCatching { listState.animateScrollToItem(target) } }
        }
    }

    fun download() {
        if (downloading) return
        downloading = true
        scope.launch {
            try {
                val res = Downloader.download(context, rawUrl, fileName, vm.currentToken())
                haptics.confirm()
                snackbar.showSnackbar("已下载到 ${res.displayPath}（${formatBytes(res.bytes)}）")
            } catch (e: Exception) {
                haptics.reject()
                snackbar.showSnackbar("下载失败：${e.message ?: "未知错误"}")
            } finally {
                downloading = false
            }
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            BackTopBar(
                title = fileName.ifBlank { path },
                onBack = { vm.back() },
                actions = {
                    if (isTextReadable) {
                        IconButton(onClick = {
                            searchMode = !searchMode
                            if (!searchMode) { searchQuery = ""; matchIndex = 0 }
                        }) { Icon(Icons.Default.Search, contentDescription = if (searchMode) "关闭搜索" else "文件内搜索") }
                    }
                    if (isTextReadable) {
                        IconButton(onClick = {
                            context.copyText("文件内容", decoded?.text.orEmpty())
                            haptics.confirm()
                            scope.launch { snackbar.showSnackbar("已复制全文") }
                        }) { Icon(AppIcons.Copy, contentDescription = "复制全文") }
                    }
                    Box {
                        IconButton(onClick = { menuOpen = true }) { Icon(Icons.Default.MoreVert, contentDescription = "更多") }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text(if (downloading) "下载中…" else "下载文件") },
                                enabled = !downloading,
                                onClick = { menuOpen = false; download() },
                            )
                            if (isTextReadable) {
                                DropdownMenuItem(
                                    text = { Text(if (wrap) "关闭自动换行" else "自动换行") },
                                    onClick = { menuOpen = false; wrap = !wrap },
                                )
                            }
                            DropdownMenuItem(text = { Text("查看原始文件") }, onClick = { menuOpen = false; context.openInBrowser(rawUrl) })
                            DropdownMenuItem(text = { Text("在浏览器打开") }, onClick = { menuOpen = false; context.openInBrowser(webUrl) })
                            DropdownMenuItem(text = { Text("复制文件路径") }, onClick = { menuOpen = false; context.copyText("路径", path); haptics.confirm() })
                        }
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { inner ->
        Column(Modifier.fillMaxSize().padding(inner)) {
            if (stale) OfflineBanner()
            when {
                loading && file == null && !isDirectory -> LoadingBox("正在加载文件…")
                error != null && file == null && !isDirectory -> ErrorState(message = error ?: "", title = "文件加载失败", onRetry = { reloadTick++ })
                isDirectory -> EmptyState(
                    title = "这是一个目录",
                    message = "请在代码页浏览目录内容。",
                    actionText = "返回",
                    onAction = { vm.back() },
                )
                file != null -> {
                    val fc = file!!
                    val d = decoded
                    Row(
                        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer).padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(path, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        if (language.isNotBlank()) TagPill(language)
                        Text(formatBytes(fc.size), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (searchMode && isTextReadable) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = { Text("在文件中查找…") },
                                singleLine = true,
                                shape = RoundedCornerShape(24.dp),
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                if (searchQuery.isBlank()) "" else if (matches.isEmpty()) "0/0" else "${matchIndex + 1}/${matches.size}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            IconButton(onClick = { jumpMatch(-1) }, enabled = matches.isNotEmpty()) {
                                Icon(Icons.Default.KeyboardArrowUp, contentDescription = "上一个匹配")
                            }
                            IconButton(onClick = { jumpMatch(1) }, enabled = matches.isNotEmpty()) {
                                Icon(Icons.Default.KeyboardArrowDown, contentDescription = "下一个匹配")
                            }
                            IconButton(onClick = { searchMode = false; searchQuery = ""; matchIndex = 0 }) {
                                Icon(Icons.Default.Close, contentDescription = "关闭搜索")
                            }
                        }
                    }
                    when {
                        d == null -> LoadingBox()
                        d.isImage -> Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            NetImage(
                                url = rawUrl,
                                contentDescription = fileName,
                                modifier = Modifier.fillMaxWidth().height(340.dp),
                                contentScale = ContentScale.Fit,
                                shape = RoundedCornerShape(12.dp),
                            )
                            Text("图片预览（$fileName，${formatBytes(fc.size)}）", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("如未显示（例如私有仓库或格式不支持），可打开原始文件或下载文件。", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        d.tooLarge -> EmptyState(
                            title = "文件过大",
                            message = "文件大小 ${formatBytes(fc.size)}，超过 1MB 的文本不会在应用内渲染，以避免卡顿和内存占用。可下载或到浏览器查看。",
                            actionText = if (downloading) "下载中…" else "下载文件",
                            onAction = { download() },
                        )
                        d.binary -> EmptyState(
                            title = "二进制文件",
                            message = "无法以文本显示该文件（$fileName，${formatBytes(fc.size)}）。",
                            actionText = if (downloading) "下载中…" else "下载文件",
                            onAction = { download() },
                        )
                        else -> {
                            val shown = shownLines
                            LazyColumn(
                                state = listState,
                                modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface),
                            ) {
                                itemsIndexed(shown) { index, line ->
                                    CodeLineRow(
                                        lineNumber = index + 1,
                                        line = line,
                                        language = language,
                                        modifier = Modifier.padding(vertical = 1.dp),
                                        highlight = searchQuery.trim().takeIf { it.isNotBlank() },
                                        softWrap = wrap,
                                        onLongClick = {
                                            context.copyText("第 ${index + 1} 行", line)
                                            haptics.confirm()
                                            scope.launch { snackbar.showSnackbar("已复制第 ${index + 1} 行") }
                                        },
                                    )
                                }
                                if (lines.size > MAX_RENDER_LINES) {
                                    item {
                                        EmptyState(
                                            title = "仅渲染前 $MAX_RENDER_LINES 行（共 ${lines.size} 行）",
                                            actionText = "下载文件",
                                            onAction = { download() },
                                        )
                                    }
                                }
                                item { Spacer(Modifier.height(24.dp)) }
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class Decoded(val tooLarge: Boolean, val isImage: Boolean, val binary: Boolean, val text: String, val textBytes: Int)
