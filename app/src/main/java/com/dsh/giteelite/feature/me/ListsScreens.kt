package com.dsh.giteelite.feature.me

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dsh.giteelite.AppViewModel
import com.dsh.giteelite.core.data.Cached
import com.dsh.giteelite.core.model.Issue
import com.dsh.giteelite.core.model.Paged
import com.dsh.giteelite.core.model.Pull
import com.dsh.giteelite.core.model.Repo
import com.dsh.giteelite.core.network.ApiException
import com.dsh.giteelite.core.ui.HapticPullToRefreshBox
import com.dsh.giteelite.core.ui.AppIcons
import com.dsh.giteelite.core.ui.BackTopBar
import com.dsh.giteelite.core.ui.EmptyState
import com.dsh.giteelite.core.ui.ErrorState
import com.dsh.giteelite.core.ui.IssueRow
import com.dsh.giteelite.core.ui.LoadMoreFooter
import com.dsh.giteelite.core.ui.LoadingBox
import com.dsh.giteelite.core.ui.OfflineBanner
import com.dsh.giteelite.core.ui.PullRow
import com.dsh.giteelite.core.ui.RepoCard
import com.dsh.giteelite.core.ui.OneShotRepoCard
import com.dsh.giteelite.core.ui.formatRelativeTime
import com.dsh.giteelite.core.ui.openInBrowser
import com.dsh.giteelite.core.ui.rememberOneShotCard
import com.dsh.giteelite.core.ui.rememberAppHaptics
import com.dsh.giteelite.navigation.Screen
import kotlinx.coroutines.launch

@Composable
private fun <T> PagedScreen(
    vm: AppViewModel,
    title: String,
    subtitle: String? = null,
    emptyTitle: String,
    emptyMessage: String? = null,
    keyOf: (T) -> Any,
    load: suspend (Int, Boolean) -> Cached<Paged<T>>,
    itemContent: @Composable (T) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf<List<T>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var refreshing by remember { mutableStateOf(false) }
    var loadingMore by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var stale by remember { mutableStateOf(false) }
    var page by remember { mutableIntStateOf(1) }
    var hasMore by remember { mutableStateOf(false) }

    suspend fun loadPage(p: Int, force: Boolean, append: Boolean) {
        if (append) loadingMore = true else if (force) refreshing = true else loading = true
        try {
            val cached = load(p, force)
            items = if (append) (items + cached.value.items).distinctBy(keyOf) else cached.value.items
            page = p
            hasMore = cached.value.hasMore
            stale = cached.isStale
            error = null
        } catch (e: ApiException) {
            error = e.userMessage
        } catch (e: Exception) {
            error = "加载失败：${e.message ?: "未知错误"}"
        } finally {
            loading = false; refreshing = false; loadingMore = false
        }
    }

    LaunchedEffect(title) { loadPage(1, false, false) }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = { BackTopBar(title = title, onBack = { vm.back() }) },
    ) { inner ->
        Column(Modifier.fillMaxSize().padding(inner)) {
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
            }
            if (stale) OfflineBanner()
            HapticPullToRefreshBox(
                isRefreshing = refreshing,
                onRefresh = { scope.launch { loadPage(1, true, false) } },
                modifier = Modifier.fillMaxSize(),
            ) {
                when {
                    loading && items.isEmpty() -> LoadingBox("正在加载…")
                    error != null && items.isEmpty() -> ErrorState(message = error ?: "", title = "加载失败", onRetry = { scope.launch { loadPage(1, true, false) } })
                    items.isEmpty() -> EmptyState(title = emptyTitle, message = emptyMessage)
                    else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 20.dp)) {
                        items(items, key = { keyOf(it).toString() }) { item ->
                            itemContent(item)
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                        }
                        item {
                            LoadMoreFooter(loadingMore, error, hasMore, onRetry = { if (hasMore) scope.launch { loadPage(page + 1, true, true) } })
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MyIssuesScreen(vm: AppViewModel, state: String = "all") {
    val context = LocalContext.current
    PagedScreen(
        vm = vm,
        title = "我的 Issue",
        subtitle = "我创建或参与的 Issue（Gitee user/issues 接口）",
        emptyTitle = "暂无 Issue",
        emptyMessage = "当前账号没有创建或参与的 Issue。",
        keyOf = { it: Issue -> it.htmlUrl.ifBlank { it.number } },
        load = { p, force -> vm.repo.myIssues("all", p, force = force) },
    ) { issue ->
        val full = issue.repoFullName
        if (full.contains('/')) {
            val (o, r) = full.split('/', limit = 2)
            val card = rememberOneShotCard(vm, Screen.IssueDetail(o, r, issue.number), 0.dp, MaterialTheme.colorScheme.background)
            IssueRow(issue, showRepo = true, modifier = card.modifier, onClick = { card.launch() })
        } else {
            IssueRow(issue, showRepo = true, onClick = {
                if (issue.htmlUrl.isNotBlank()) context.openInBrowser(issue.htmlUrl)
            })
        }
    }
}

@Composable
fun MyPullsScreen(vm: AppViewModel, state: String = "all") {
    val context = LocalContext.current
    PagedScreen(
        vm = vm,
        title = "我的 PR",
        subtitle = "我提交的 Pull Request（Gitee user/pulls 接口）",
        emptyTitle = "暂无 Pull Request",
        emptyMessage = "当前账号没有提交的 PR；若接口不可用，页面会给出错误提示与重试。",
        keyOf = { it: Pull -> "${it.repoFullName}_${it.number}" },
        load = { p, force -> vm.repo.myPulls("all", p, force = force) },
    ) { pull ->
        val full = pull.repoFullName
        if (full.contains('/')) {
            val (o, r) = full.split('/', limit = 2)
            val card = rememberOneShotCard(vm, Screen.PullDetail(o, r, pull.number), 0.dp, MaterialTheme.colorScheme.background)
            PullRow(pull, showRepo = true, modifier = card.modifier, onClick = { card.launch() })
        } else {
            PullRow(pull, showRepo = true, onClick = {
                if (pull.htmlUrl.isNotBlank()) context.openInBrowser(pull.htmlUrl)
            })
        }
    }
}

@Composable
fun MyReposScreen(vm: AppViewModel, privateOnly: Boolean = false) {
    PagedScreen(
        vm = vm,
        title = "我的仓库",
        subtitle = "包含私有仓库 · 按最近更新排序",
        emptyTitle = "暂无仓库",
        emptyMessage = "当前账号没有可见的仓库。",
        keyOf = { it: Repo -> it.fullName },
        load = { p, force -> vm.repo.myRepos(p, force = force) },
    ) { repo ->
        OneShotRepoCard(
            vm = vm,
            repo = repo,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
        )
    }
}

@Composable
fun MySubscriptionsScreen(vm: AppViewModel) {
    PagedScreen(
        vm = vm,
        title = "我 Watch 的",
        subtitle = "我关注的仓库（Gitee user/subscriptions 接口）",
        emptyTitle = "还没有 Watch 的仓库",
        emptyMessage = "在 Gitee 上 Watch 仓库后，会出现在这里。",
        keyOf = { it: Repo -> it.fullName },
        load = { p, force -> vm.repo.mySubscriptions(p, force = force) },
    ) { repo ->
        OneShotRepoCard(
            vm = vm,
            repo = repo,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
        )
    }
}

@Composable
fun BookmarksScreen(vm: AppViewModel) {
    val bookmarks by vm.bookmarks.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val haptics = rememberAppHaptics()
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = { BackTopBar(title = "本地收藏", onBack = { vm.back() }) },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { inner ->
        if (bookmarks.isEmpty()) {
            EmptyState(
                title = "还没有本地收藏",
                message = "在仓库详情页点击书签图标即可收藏。收藏只保存在本机，不会上传到 Gitee。",
                modifier = Modifier.padding(inner),
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(inner),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(bookmarks, key = { it.fullName }) { repo ->
                    OneShotRepoCard(
                        vm = vm,
                        repo = repo,
                        trailing = {
                            IconButton(onClick = {
                                val added = vm.store.toggleBookmark(repo)
                                haptics.toggle(added)
                                scope.launch { snackbar.showSnackbar("已取消收藏 ${repo.fullName}") }
                            }) {
                                Icon(AppIcons.Bookmark, contentDescription = "取消收藏", tint = MaterialTheme.colorScheme.primary)
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
fun HistoryScreen(vm: AppViewModel) {
    val history by vm.history.collectAsStateWithLifecycle()
    val haptics = rememberAppHaptics()
    var showClear by remember { mutableStateOf(false) }
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            BackTopBar(
                title = "浏览历史",
                onBack = { vm.back() },
                actions = {
                    if (history.isNotEmpty()) {
                        IconButton(onClick = { showClear = true }) { Icon(Icons.Default.Delete, contentDescription = "清空浏览历史") }
                    }
                },
            )
        },
    ) { inner ->
        if (history.isEmpty()) {
            EmptyState(
                title = "暂无浏览历史",
                message = "打开过的仓库会记录在这里，最多保留 100 条，仅保存在本机。",
                modifier = Modifier.padding(inner),
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(inner),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(history, key = { it.repo.fullName }) { entry ->
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        OneShotRepoCard(
                            vm = vm,
                            repo = entry.repo,
                        )
                        Text(
                            "最近访问：${formatRelativeTime(java.time.Instant.ofEpochMilli(entry.visitedAt).atOffset(java.time.ZoneOffset.UTC).toString())}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                }
            }
        }
    }
    if (showClear) {
        AlertDialog(
            onDismissRequest = { showClear = false },
            title = { Text("清空浏览历史？") },
            text = { Text("将删除本机全部浏览记录，不影响收藏、令牌和缓存。") },
            confirmButton = {
                TextButton(onClick = {
                    showClear = false
                    haptics.confirm()
                    vm.store.clearHistory()
                }) { Text("清空") }
            },
            dismissButton = { TextButton(onClick = { showClear = false }) { Text("取消") } },
        )
    }
}
