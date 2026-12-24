package com.dsh.giteelite.feature.repo

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.dsh.giteelite.AppViewModel
import com.dsh.giteelite.core.model.Comment
import com.dsh.giteelite.core.model.Commit
import com.dsh.giteelite.core.model.CommitFile
import com.dsh.giteelite.core.model.Pull
import com.dsh.giteelite.core.model.Repo
import com.dsh.giteelite.core.network.ApiException
import com.dsh.giteelite.core.ui.HapticPullToRefreshBox
import com.dsh.giteelite.core.ui.AppIcons
import com.dsh.giteelite.core.ui.Avatar
import com.dsh.giteelite.core.ui.BackTopBar
import com.dsh.giteelite.core.ui.DiffFileCard
import com.dsh.giteelite.core.ui.EmptyState
import com.dsh.giteelite.core.ui.ErrorState
import com.dsh.giteelite.core.ui.LabelRow
import com.dsh.giteelite.core.ui.LoadMoreFooter
import com.dsh.giteelite.core.ui.LoadingBox
import com.dsh.giteelite.core.ui.MarkdownView
import com.dsh.giteelite.core.ui.OfflineBanner
import com.dsh.giteelite.core.ui.PullRow
import com.dsh.giteelite.core.ui.TagPill
import com.dsh.giteelite.core.ui.copyText
import com.dsh.giteelite.core.ui.formatDateTime
import com.dsh.giteelite.core.ui.formatRelativeTime
import com.dsh.giteelite.core.ui.openInBrowser
import com.dsh.giteelite.core.ui.statusColor
import com.dsh.giteelite.core.ui.rememberAppHaptics
import com.dsh.giteelite.core.ui.rememberOneShotCard
import com.dsh.giteelite.navigation.Screen
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

@Composable
fun RepoPullsTab(vm: AppViewModel, repo: Repo) {
    val scope = rememberCoroutineScope()
    val haptics = rememberAppHaptics()
    val filters = listOf("open" to "开启中", "closed" to "已关闭", "merged" to "已合并", "all" to "全部")
    var filter by rememberSaveable(repo.fullName) { mutableStateOf("open") }
    var items by remember { mutableStateOf<List<Pull>>(emptyList()) }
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
            val cached = vm.repo.pulls(repo.owner, repo.name, filter, p, force = force)
            items = if (append) (items + cached.value.items).distinctBy { it.number } else cached.value.items
            page = p
            hasMore = cached.value.hasMore
            stale = cached.isStale
            error = null
        } catch (e: ApiException) {
            error = e.userMessage
        } catch (e: Exception) {
            error = "加载 PR 失败：${e.message ?: "未知错误"}"
        } finally {
            loading = false; refreshing = false; loadingMore = false
        }
    }

    LaunchedEffect(repo.fullName, filter) {
        loading = true
        items = emptyList()
        load(1, false, false)
    }

    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            filters.forEach { (key, label) ->
                FilterChip(selected = filter == key, onClick = { if (filter != key) { haptics.tick(); filter = key } }, label = { Text(label) })
            }
        }
        if (stale) OfflineBanner()
        HapticPullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = { scope.launch { load(1, true, false) } },
            modifier = Modifier.fillMaxSize(),
        ) {
            when {
                loading && items.isEmpty() -> LoadingBox("正在加载 Pull Request…")
                error != null && items.isEmpty() -> ErrorState(message = error ?: "", title = "PR 加载失败", onRetry = { scope.launch { load(1, true, false) } })
                items.isEmpty() -> EmptyState(
                    title = when (filter) {
                        "open" -> "没有开启中的 Pull Request"
                        "closed" -> "没有已关闭的 Pull Request"
                        "merged" -> "没有已合并的 Pull Request"
                        else -> "暂无 Pull Request"
                    },
                    message = "该仓库在当前筛选条件下没有 Pull Request。",
                )
                else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 20.dp)) {
                    items(items, key = { it.number }) { pull ->
                        val card = rememberOneShotCard(vm, Screen.PullDetail(repo.owner, repo.name, pull.number), 0.dp, MaterialTheme.colorScheme.background)
                        PullRow(pull, modifier = card.modifier, onClick = { card.launch() })
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                    }
                    item {
                        LoadMoreFooter(
                            loading = loadingMore,
                            error = error,
                            hasMore = hasMore,
                            onRetry = { if (hasMore) scope.launch { load(page + 1, true, true) } },
                        )
                    }
                }
            }
        }
    }
        FloatingActionButton(
            onClick = { haptics.tick(); vm.navigate(Screen.NewPull(repo.owner, repo.name)) },
            modifier = Modifier.align(Alignment.BottomEnd).padding(18.dp),
        ) {
            Icon(Icons.Default.Add, contentDescription = "新建 Pull Request")
        }
    }
}

@Composable
fun PullDetailScreen(vm: AppViewModel, owner: String, repoName: String, number: Int) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val haptics = rememberAppHaptics()
    var pull by remember { mutableStateOf<Pull?>(null) }
    var loading by remember { mutableStateOf(true) }
    var refreshing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var stale by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var commentText by rememberSaveable { mutableStateOf("") }
    var sendingComment by remember { mutableStateOf(false) }
    var actionBusy by remember { mutableStateOf(false) }
    var pendingMergeMethod by remember { mutableStateOf<String?>(null) }
    var showLabelsDialog by remember { mutableStateOf(false) }
    var labelsText by remember { mutableStateOf("") }

    var commits by remember { mutableStateOf<List<Commit>>(emptyList()) }
    var commitsLoading by remember { mutableStateOf(true) }
    var commitsError by remember { mutableStateOf<String?>(null) }
    var files by remember { mutableStateOf<List<CommitFile>>(emptyList()) }
    var filesLoading by remember { mutableStateOf(true) }
    var filesError by remember { mutableStateOf<String?>(null) }
    var comments by remember { mutableStateOf<List<Comment>>(emptyList()) }
    var commentsLoading by remember { mutableStateOf(true) }
    var commentsError by remember { mutableStateOf<String?>(null) }
    var commentsPage by remember { mutableIntStateOf(1) }
    var commentsHasMore by remember { mutableStateOf(false) }
    var commentsLoadingMore by remember { mutableStateOf(false) }

    val pseudoRepo = remember(owner, repoName) {
        Repo(fullName = "$owner/$repoName", owner = owner, name = repoName, htmlUrl = "https://gitee.com/$owner/$repoName", defaultBranch = "master")
    }

    suspend fun loadComments(p: Int, force: Boolean, append: Boolean) {
        if (append) commentsLoadingMore = true else commentsLoading = true
        try {
            val cached = vm.repo.pullComments(owner, repoName, number, p, force = force)
            comments = if (append) (comments + cached.value.items).distinctBy { it.id } else cached.value.items
            commentsPage = p
            commentsHasMore = cached.value.hasMore
            commentsError = null
        } catch (e: ApiException) {
            commentsError = e.userMessage
        } catch (e: Exception) {
            commentsError = "评论加载失败"
        } finally {
            commentsLoading = false; commentsLoadingMore = false
        }
    }

    suspend fun load(force: Boolean) {
        if (force) refreshing = true else if (pull == null) loading = true
        if (force) {
            commitsLoading = true; filesLoading = true; commentsLoading = true
        }
        coroutineScope {
            val a = async {
                try {
                    val cached = vm.repo.pull(owner, repoName, number, force = force)
                    pull = cached.value
                    stale = cached.isStale
                    error = null
                } catch (e: ApiException) {
                    error = e.userMessage
                } catch (e: Exception) {
                    error = "加载 PR 失败：${e.message ?: "未知错误"}"
                } finally { loading = false }
            }
            val b = async {
                try {
                    commits = vm.repo.pullCommits(owner, repoName, number, force = force).value
                    commitsError = null
                } catch (e: ApiException) { commitsError = e.userMessage } catch (e: Exception) { commitsError = "提交列表加载失败" }
                finally { commitsLoading = false }
            }
            val c = async {
                try {
                    files = vm.repo.pullFiles(owner, repoName, number, force = force).value
                    filesError = null
                } catch (e: ApiException) { filesError = e.userMessage } catch (e: Exception) { filesError = "文件差异加载失败" }
                finally { filesLoading = false }
            }
            val d = async { loadComments(1, force, false) }
            listOf(a, b, c, d).forEach { it.await() }
        }
        refreshing = false
    }

    LaunchedEffect(owner, repoName, number) { load(false) }

    fun sendComment() {
        val text = commentText.trim()
        if (text.isBlank() || sendingComment) return
        sendingComment = true
        scope.launch {
            try {
                val c = vm.repo.addPullComment(owner, repoName, number, text)
                commentText = ""
                if (c != null) {
                    comments = comments + c
                    pull = pull?.copy(comments = (pull?.comments ?: 0) + 1)
                } else {
                    loadComments(1, force = true, append = false)
                }
                haptics.confirm()
                snackbar.showSnackbar("评论已发送")
            } catch (e: ApiException) {
                haptics.reject()
                snackbar.showSnackbar("发送失败：${e.userMessage}")
            } catch (e: Exception) {
                haptics.reject()
                snackbar.showSnackbar("发送失败，请稍后重试")
            } finally {
                sendingComment = false
            }
        }
    }

    fun runPullAction(successMessage: String, block: suspend () -> Unit) {
        if (actionBusy) return
        actionBusy = true
        scope.launch {
            try {
                block()
                haptics.confirm()
                snackbar.showSnackbar(successMessage)
                load(true)
            } catch (e: ApiException) {
                haptics.reject()
                snackbar.showSnackbar("操作失败：${e.userMessage}")
            } catch (e: Exception) {
                haptics.reject()
                snackbar.showSnackbar("操作失败，请稍后重试")
            } finally {
                actionBusy = false
            }
        }
    }


    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            BackTopBar(
                title = "Pull Request #$number",
                onBack = { vm.back() },
                actions = {
                    Box {
                        IconButton(onClick = { menuOpen = true }) { Icon(Icons.Default.MoreVert, contentDescription = "更多") }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(text = { Text("在浏览器打开") }, onClick = {
                                menuOpen = false
                                context.openInBrowser(pull?.htmlUrl?.takeIf { it.isNotBlank() } ?: "https://gitee.com/$owner/$repoName/pulls/$number")
                            })
                            DropdownMenuItem(text = { Text("复制链接") }, onClick = {
                                menuOpen = false
                                val url = pull?.htmlUrl?.takeIf { it.isNotBlank() } ?: "https://gitee.com/$owner/$repoName/pulls/$number"
                                context.copyText("PR 链接", url)
                                haptics.confirm()
                                scope.launch { snackbar.showSnackbar("已复制链接") }
                            })
                            DropdownMenuItem(text = { Text("收藏仓库") }, onClick = {
                                menuOpen = false
                                val added = vm.store.toggleBookmark(pseudoRepo)
                                haptics.toggle(added)
                                scope.launch { snackbar.showSnackbar(if (added) "已收藏仓库 $owner/$repoName" else "已取消收藏") }
                            })
                            val curPull = pull
                            if (curPull != null) {
                                if (curPull.isOpen) {
                                    DropdownMenuItem(
                                        text = { Text("合并 PR（merge）") },
                                        enabled = !actionBusy,
                                        onClick = { menuOpen = false; pendingMergeMethod = "merge" },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("合并 PR（squash）") },
                                        enabled = !actionBusy,
                                        onClick = { menuOpen = false; pendingMergeMethod = "squash" },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("审查通过") },
                                        enabled = !actionBusy,
                                        onClick = {
                                            menuOpen = false
                                            runPullAction("已提交审查通过") { vm.repo.reviewPull(owner, repoName, number) }
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("测试通过") },
                                        enabled = !actionBusy,
                                        onClick = {
                                            menuOpen = false
                                            runPullAction("已提交测试通过") { vm.repo.testPull(owner, repoName, number) }
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("关闭 PR") },
                                        enabled = !actionBusy,
                                        onClick = {
                                            menuOpen = false
                                            runPullAction("Pull Request 已关闭") { vm.repo.updatePullState(owner, repoName, number, "closed") }
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("编辑标签") },
                                        onClick = {
                                            menuOpen = false
                                            labelsText = curPull.labels.joinToString(",") { it.name }
                                            showLabelsDialog = true
                                        },
                                    )
                                } else if (!curPull.isMerged) {
                                    DropdownMenuItem(
                                        text = { Text("重新打开 PR") },
                                        enabled = !actionBusy,
                                        onClick = {
                                            menuOpen = false
                                            runPullAction("Pull Request 已重新打开") { vm.repo.updatePullState(owner, repoName, number, "open") }
                                        },
                                    )
                                }
                            }
                        }
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (pull != null) {
                Surface(tonalElevation = 3.dp, shadowElevation = 3.dp) {
                    Row(
                        Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = commentText,
                            onValueChange = { commentText = it },
                            placeholder = { Text("写评论（支持 Markdown）") },
                            maxLines = 4,
                            shape = RoundedCornerShape(20.dp),
                            enabled = !sendingComment,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { sendComment() }, enabled = !sendingComment && commentText.isNotBlank()) {
                            Text(if (sendingComment) "发送中…" else "发送")
                        }
                    }
                }
            }
        },
    ) { inner ->
        Column(Modifier.fillMaxSize().padding(inner)) {
            if (stale) OfflineBanner()
            when {
                loading && pull == null -> LoadingBox("正在加载 Pull Request…")
                error != null && pull == null -> ErrorState(message = error ?: "", title = "PR 加载失败", onRetry = { scope.launch { load(true) } })
                pull != null -> {
                    val p = pull!!
                    val status = p.statusKey
                    HapticPullToRefreshBox(
                        isRefreshing = refreshing,
                        onRefresh = { scope.launch { load(true) } },
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            item {
                                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Icon(AppIcons.PullRequest, contentDescription = if (p.isMerged) "已合并" else if (p.isClosed) "已关闭" else "开启中", tint = statusColor(status), modifier = Modifier.padding(top = 2.dp).size(22.dp))
                                        Text(p.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        val label = when { p.isMerged -> "已合并"; p.isClosed -> "已关闭"; p.draft -> "草稿"; else -> "开启中" }
                                        TagPill(label, container = statusColor(status).copy(alpha = 0.18f), content = statusColor(status))
                                        Avatar(p.userAvatar, p.userLogin, 24.dp)
                                        Text(p.userLogin.ifBlank { "未知用户" }, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium)
                                        Text("#${p.number}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        val t = formatRelativeTime(p.createdAt)
                                        if (t.isNotBlank()) Text("· $t", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    if (p.headRef.isNotBlank() || p.baseRef.isNotBlank()) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Icon(AppIcons.Branch, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                            TagPill(p.headRef.ifBlank { "?" })
                                            Text("→", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            TagPill(p.baseRef.ifBlank { "?" })
                                        }
                                    }
                                    val statsLine = buildString {
                                        val a = p.additions
                                        val d = p.deletions
                                        if (a != null) append("+$a ")
                                        if (d != null) append("-$d ")
                                        if (files.isNotEmpty()) append("· ${files.size} 个文件")
                                        if (commits.isNotEmpty()) append(" · ${commits.size} 个提交")
                                    }.trim()
                                    if (statsLine.isNotEmpty()) {
                                        Text(statsLine, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    if (p.labels.isNotEmpty()) LabelRow(p.labels, max = 6)
                                    if (p.mergedAt != null) {
                                        Text("合并时间：${formatDateTime(p.mergedAt)}", style = MaterialTheme.typography.labelSmall, color = statusColor("merged"))
                                    }
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                    if (p.body.isBlank()) {
                                        Text("（没有描述）", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    } else {
                                        MarkdownView(
                                            markdown = p.body,
                                            linkResolver = { url -> resolveRepoLink(pseudoRepo, "master", "", url) },
                                            imageResolver = { src -> resolveRepoImage(pseudoRepo, "master", "", src) },
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }
                                }
                            }
                            item { HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)) }

                            // 提交列表
                            item {
                                Text("提交（${commits.size}）", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                            }
                            when {
                                commitsLoading && commits.isEmpty() -> item { LoadingBox("正在加载提交…") }
                                commitsError != null && commits.isEmpty() -> item {
                                    TextButton(onClick = { scope.launch { load(true) } }, modifier = Modifier.padding(horizontal = 8.dp)) {
                                        Text("提交列表加载失败：$commitsError，点击重试")
                                    }
                                }
                                commits.isEmpty() -> item {
                                    Text("没有提交记录", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp))
                                }
                                else -> {
                                    items(commits, key = { "pc_${it.sha}" }) { c ->
                                        val commitCard = rememberOneShotCard(vm, Screen.CommitDetail(owner, repoName, c.sha), 0.dp, MaterialTheme.colorScheme.background)
                                        CommitRow(c, modifier = commitCard.modifier, onClick = { commitCard.launch() })
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f), modifier = Modifier.padding(horizontal = 16.dp))
                                    }
                                    if (commits.size >= 250) {
                                        item {
                                            Text("仅展示前 250 条提交（Gitee 接口上限 250 条）。", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                                        }
                                    }
                                }
                            }

                            // 文件差异
                            item {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), modifier = Modifier.padding(top = 6.dp))
                                Text("文件变更（${files.size}）", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                            }
                            when {
                                filesLoading && files.isEmpty() -> item { LoadingBox("正在加载文件差异…") }
                                filesError != null && files.isEmpty() -> item {
                                    TextButton(onClick = { scope.launch { load(true) } }, modifier = Modifier.padding(horizontal = 8.dp)) {
                                        Text("文件差异加载失败：$filesError，点击重试")
                                    }
                                }
                                files.isEmpty() -> item {
                                    Text("没有文件变更", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp))
                                }
                                else -> {
                                    items(files, key = { "pf_${it.filename}_${it.status}" }) { f ->
                                        DiffFileCard(f, Modifier.padding(horizontal = 16.dp))
                                    }
                                    if (files.size >= 300) {
                                        item {
                                            Text("仅展示前 300 个文件（Gitee 接口上限 300 条）。", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                                        }
                                    }
                                }
                            }

                            // 评论
                            item {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), modifier = Modifier.padding(top = 6.dp))
                                Text("评论（${if (commentsLoading && comments.isEmpty()) p.comments else comments.size}）", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                            }
                            when {
                                commentsLoading && comments.isEmpty() -> item { LoadingBox("正在加载评论…") }
                                commentsError != null && comments.isEmpty() -> item {
                                    TextButton(onClick = { scope.launch { loadComments(1, true, false) } }, modifier = Modifier.padding(horizontal = 8.dp)) {
                                        Text("评论加载失败：$commentsError，点击重试")
                                    }
                                }
                                comments.isEmpty() -> item {
                                    Text("暂无评论", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp))
                                }
                                else -> {
                                    items(comments, key = { "prc_${it.id}_${it.createdAt}" }) { c -> CommentCard(c, pseudoRepo) }
                                    item {
                                        LoadMoreFooter(
                                            loading = commentsLoadingMore,
                                            error = commentsError,
                                            hasMore = commentsHasMore,
                                            onRetry = { if (commentsHasMore) scope.launch { loadComments(commentsPage + 1, true, true) } },
                                        )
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

    val mergeMethod = pendingMergeMethod
    if (mergeMethod != null) {
        AlertDialog(
            onDismissRequest = { pendingMergeMethod = null },
            title = { Text("合并 Pull Request？") },
            text = { Text("将使用 $mergeMethod 方式把 #$number 合并到目标分支，此操作会立即写入 Gitee。") },
            confirmButton = {
                TextButton(onClick = {
                    pendingMergeMethod = null
                    runPullAction("Pull Request 已合并") { vm.repo.mergePull(owner, repoName, number, mergeMethod) }
                }) { Text("合并") }
            },
            dismissButton = { TextButton(onClick = { pendingMergeMethod = null }) { Text("取消") } },
        )
    }

    if (showLabelsDialog) {
        AlertDialog(
            onDismissRequest = { showLabelsDialog = false },
            title = { Text("编辑 PR 标签") },
            text = {
                OutlinedTextField(
                    value = labelsText,
                    onValueChange = { labelsText = it },
                    label = { Text("标签（逗号分隔）") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showLabelsDialog = false
                    val labels = labelsText.split(',').map { it.trim() }.filter { it.isNotBlank() }
                    runPullAction("标签已更新") { vm.repo.setPullLabels(owner, repoName, number, labels) }
                }) { Text("保存") }
            },
            dismissButton = { TextButton(onClick = { showLabelsDialog = false }) { Text("取消") } },
        )
    }
}
