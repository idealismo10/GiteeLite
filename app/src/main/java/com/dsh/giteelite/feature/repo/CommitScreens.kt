package com.dsh.giteelite.feature.repo

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dsh.giteelite.AppViewModel
import com.dsh.giteelite.core.model.Commit
import com.dsh.giteelite.core.network.ApiException
import com.dsh.giteelite.core.ui.HapticPullToRefreshBox
import com.dsh.giteelite.core.ui.AppIcons
import com.dsh.giteelite.core.ui.Avatar
import com.dsh.giteelite.core.ui.BackTopBar
import com.dsh.giteelite.core.ui.DiffFileCard
import com.dsh.giteelite.core.ui.EmptyState
import com.dsh.giteelite.core.ui.ErrorState
import com.dsh.giteelite.core.ui.LoadMoreFooter
import com.dsh.giteelite.core.ui.LoadingBox
import com.dsh.giteelite.core.ui.OfflineBanner
import com.dsh.giteelite.core.ui.TagPill
import com.dsh.giteelite.core.ui.copyText
import com.dsh.giteelite.core.ui.formatDateTime
import com.dsh.giteelite.core.ui.formatRelativeTime
import com.dsh.giteelite.core.ui.openInBrowser
import com.dsh.giteelite.core.ui.statusColor
import com.dsh.giteelite.core.ui.rememberAppHaptics
import com.dsh.giteelite.core.ui.rememberOneShotCard
import com.dsh.giteelite.navigation.Screen
import kotlinx.coroutines.launch

@Composable
fun CommitsScreen(vm: AppViewModel, owner: String, repo: String, ref: String, path: String?) {
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf<List<Commit>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var refreshing by remember { mutableStateOf(false) }
    var loadingMore by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var stale by remember { mutableStateOf(false) }
    var page by remember { mutableIntStateOf(1) }
    var hasMore by remember { mutableStateOf(false) }

    suspend fun load(p: Int, force: Boolean, append: Boolean) {
        if (append) loadingMore = true else if (force) refreshing = true else loading = true
        try {
            val cached = vm.repo.commits(owner, repo, ref, path, p, force = force)
            items = if (append) (items + cached.value.items).distinctBy { it.sha } else cached.value.items
            page = p
            hasMore = cached.value.hasMore
            stale = cached.isStale
            error = null
        } catch (e: ApiException) {
            error = e.userMessage
        } catch (e: Exception) {
            error = "加载提交失败：${e.message ?: "未知错误"}"
        } finally {
            loading = false; refreshing = false; loadingMore = false
        }
    }

    LaunchedEffect(owner, repo, ref, path) { load(1, false, false) }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = { BackTopBar(title = "提交历史", onBack = { vm.back() }) },
    ) { inner ->
        Column(Modifier.fillMaxSize().padding(inner)) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(AppIcons.Branch, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(ref, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (!path.isNullOrBlank()) {
                    Text("· ${path}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                }
            }
            if (stale) OfflineBanner()
            HapticPullToRefreshBox(
                isRefreshing = refreshing,
                onRefresh = { scope.launch { load(1, true, false) } },
                modifier = Modifier.fillMaxSize(),
            ) {
                when {
                    loading && items.isEmpty() -> LoadingBox("正在加载提交…")
                    error != null && items.isEmpty() -> ErrorState(message = error ?: "", title = "提交加载失败", onRetry = { scope.launch { load(1, true, false) } })
                    items.isEmpty() -> EmptyState(title = "暂无提交", message = if (path.isNullOrBlank()) "该分支还没有提交记录。" else "该路径没有提交记录。")
                    else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 20.dp)) {
                        items(items, key = { it.sha }) { commit ->
                            val commitCard = rememberOneShotCard(vm, Screen.CommitDetail(owner, repo, commit.sha), 0.dp, MaterialTheme.colorScheme.background)
                            CommitRow(commit, modifier = commitCard.modifier, onClick = { commitCard.launch() })
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                        }
                        item {
                            LoadMoreFooter(
                                loading = loadingMore,
                                error = if (error != null) error else null,
                                hasMore = hasMore,
                                onRetry = { if (hasMore) scope.launch { load(page + 1, true, true) } },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CommitRow(commit: Commit, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Avatar(commit.authorAvatar.ifBlank { null }, commit.authorName, 32.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(commit.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(commit.authorName.ifBlank { "未知作者" }, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                val t = formatRelativeTime(commit.authoredAt ?: commit.committedAt)
                if (t.isNotBlank()) Text("· $t", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Text(commit.shortSha, style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun CommitDetailScreen(vm: AppViewModel, owner: String, repo: String, sha: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val haptics = rememberAppHaptics()
    var commit by remember { mutableStateOf<Commit?>(null) }
    var loading by remember { mutableStateOf(true) }
    var refreshing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var stale by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }

    suspend fun load(force: Boolean) {
        if (force) refreshing = true else if (commit == null) loading = true
        try {
            val cached = vm.repo.commit(owner, repo, sha, force = force)
            commit = cached.value
            stale = cached.isStale
            error = null
        } catch (e: ApiException) {
            error = e.userMessage
        } catch (e: Exception) {
            error = "加载提交失败：${e.message ?: "未知错误"}"
        } finally {
            loading = false; refreshing = false
        }
    }

    LaunchedEffect(owner, repo, sha) { load(false) }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            BackTopBar(
                title = "提交 ${sha.take(7)}",
                onBack = { vm.back() },
                actions = {
                    IconButton(onClick = {
                        context.copyText("Commit SHA", commit?.sha ?: sha)
                        haptics.confirm()
                        scope.launch { snackbar.showSnackbar("已复制 SHA") }
                    }) { Icon(AppIcons.Copy, contentDescription = "复制 SHA") }
                    Box {
                        IconButton(onClick = { menuOpen = true }) { Icon(Icons.Default.MoreVert, contentDescription = "更多") }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(text = { Text("在浏览器打开") }, onClick = {
                                menuOpen = false
                                context.openInBrowser(commit?.htmlUrl?.takeIf { it.isNotBlank() } ?: "https://gitee.com/$owner/$repo/commit/${commit?.sha ?: sha}")
                            })
                            DropdownMenuItem(text = { Text("复制完整 SHA") }, onClick = {
                                menuOpen = false
                                context.copyText("Commit SHA", commit?.sha ?: sha)
                                haptics.confirm()
                            })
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
                loading && commit == null -> LoadingBox("正在加载提交详情…")
                error != null && commit == null -> ErrorState(message = error ?: "", title = "提交加载失败", onRetry = { scope.launch { load(true) } })
                commit != null -> {
                    val c = commit!!
                    HapticPullToRefreshBox(
                        isRefreshing = refreshing,
                        onRefresh = { scope.launch { load(true) } },
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            item {
                                OutlinedCard(Modifier.fillMaxWidth()) {
                                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(c.message.substringBefore('\n').trim().ifBlank { "(无提交信息)" }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                        Text(c.sha, style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.primary)
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Avatar(c.authorAvatar.ifBlank { null }, c.authorName, 36.dp)
                                            Column(Modifier.weight(1f)) {
                                                Text(c.authorName.ifBlank { "未知作者" }, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                                if (c.authorEmail.isNotBlank()) Text(c.authorEmail, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                val t = formatDateTime(c.authoredAt ?: c.committedAt)
                                                if (t.isNotBlank()) Text(t, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                        if (c.committerName.isNotBlank() && c.committerName != c.authorName) {
                                            Text("提交者：${c.committerName} · ${formatDateTime(c.committedAt)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        if (c.parentShas.isNotEmpty()) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Text("父提交", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                c.parentShas.take(3).forEach { p ->
                                                    TagPill(p.take(7))
                                                }
                                            }
                                        }
                                        val fullBody = c.message.substringAfter('\n', "").trim()
                                        if (fullBody.isNotEmpty()) {
                                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                            Text(fullBody, style = MaterialTheme.typography.bodyMedium, lineHeight = MaterialTheme.typography.bodyMedium.lineHeight)
                                        }
                                    }
                                }
                            }
                            item {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text("变更文件 (${c.files.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                    Text("+${c.additions}", style = MaterialTheme.typography.labelMedium, color = statusColor("open"), fontWeight = FontWeight.Bold)
                                    Text("-${c.deletions}", style = MaterialTheme.typography.labelMedium, color = statusColor("closed"), fontWeight = FontWeight.Bold)
                                }
                            }
                            if (c.files.isEmpty()) {
                                item {
                                    Text(
                                        "接口未返回文件级 diff" + if (c.truncated) "（diff 过大已截断）" else "",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            } else {
                                items(c.files, key = { it.filename + it.status }) { f ->
                                    DiffFileCard(f)
                                }
                                if (c.truncated || c.files.size >= 300) {
                                    item {
                                        Text("diff 较大，仅展示接口返回的前 ${c.files.size} 个文件（最多 300 个）。", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                            item { Spacer(Modifier.width(1.dp)) }
                        }
                    }
                }
            }
        }
    }
}
