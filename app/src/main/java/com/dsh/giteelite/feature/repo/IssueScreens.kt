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
import androidx.compose.material3.OutlinedCard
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dsh.giteelite.AppViewModel
import com.dsh.giteelite.core.model.Comment
import com.dsh.giteelite.core.model.Issue
import com.dsh.giteelite.core.model.Repo
import com.dsh.giteelite.core.network.ApiException
import com.dsh.giteelite.core.ui.HapticPullToRefreshBox
import com.dsh.giteelite.core.ui.AppIcons
import com.dsh.giteelite.core.ui.Avatar
import com.dsh.giteelite.core.ui.BackTopBar
import com.dsh.giteelite.core.ui.EmptyState
import com.dsh.giteelite.core.ui.ErrorState
import com.dsh.giteelite.core.ui.IssueRow
import com.dsh.giteelite.core.ui.LabelRow
import com.dsh.giteelite.core.ui.LoadMoreFooter
import com.dsh.giteelite.core.ui.LoadingBox
import com.dsh.giteelite.core.ui.MarkdownView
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
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

@Composable
fun RepoIssuesTab(vm: AppViewModel, repo: Repo) {
    val scope = rememberCoroutineScope()
    val haptics = rememberAppHaptics()
    val filters = listOf("open" to "开启中", "closed" to "已关闭", "all" to "全部")
    var filter by rememberSaveable(repo.fullName) { mutableStateOf("open") }
    var items by remember { mutableStateOf<List<Issue>>(emptyList()) }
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
            val cached = vm.repo.issues(repo.owner, repo.name, filter, p, force = force)
            items = if (append) (items + cached.value.items).distinctBy { it.htmlUrl.ifBlank { it.number } } else cached.value.items
            page = p
            hasMore = cached.value.hasMore
            stale = cached.isStale
            error = null
        } catch (e: ApiException) {
            error = e.userMessage
        } catch (e: Exception) {
            error = "加载 Issue 失败：${e.message ?: "未知错误"}"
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
                loading && items.isEmpty() -> LoadingBox("正在加载 Issue…")
                error != null && items.isEmpty() -> ErrorState(message = error ?: "", title = "Issue 加载失败", onRetry = { scope.launch { load(1, true, false) } })
                items.isEmpty() -> EmptyState(
                    title = when (filter) {
                        "open" -> "没有开启中的 Issue"
                        "closed" -> "没有已关闭的 Issue"
                        else -> "暂无 Issue"
                    },
                    message = "该仓库在当前筛选条件下没有 Issue。",
                )
                else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 20.dp)) {
                    items(items, key = { it.number + it.htmlUrl }) { issue ->
                        val card = rememberOneShotCard(vm, Screen.IssueDetail(repo.owner, repo.name, issue.number), 0.dp, MaterialTheme.colorScheme.background)
                        IssueRow(issue, modifier = card.modifier, onClick = { card.launch() })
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
            onClick = { haptics.tick(); vm.navigate(Screen.NewIssue(repo.owner, repo.name)) },
            modifier = Modifier.align(Alignment.BottomEnd).padding(18.dp),
        ) {
            Icon(Icons.Default.Add, contentDescription = "新建 Issue")
        }
    }
}

@Composable
fun IssueDetailScreen(vm: AppViewModel, owner: String, repoName: String, number: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val haptics = rememberAppHaptics()
    var issue by remember { mutableStateOf<Issue?>(null) }
    var loading by remember { mutableStateOf(true) }
    var refreshing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var stale by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var commentText by rememberSaveable { mutableStateOf("") }
    var sendingComment by remember { mutableStateOf(false) }
    var stateBusy by remember { mutableStateOf(false) }
    var showLabelsDialog by remember { mutableStateOf(false) }
    var labelsText by remember { mutableStateOf("") }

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
            val cached = vm.repo.issueComments(owner, repoName, number, p, force = force)
            comments = if (append) (comments + cached.value.items).distinctBy { it.id } else cached.value.items
            commentsPage = p
            commentsHasMore = cached.value.hasMore
            commentsError = null
        } catch (e: ApiException) {
            commentsError = e.userMessage
        } catch (e: Exception) {
            commentsError = "评论加载失败"
        } finally {
            commentsLoading = false; commentsLoadingMore = false; commentsLoadingMore = false
        }
    }

    suspend fun load(force: Boolean) {
        if (force) refreshing = true else if (issue == null) loading = true
        coroutineScope {
            val a = async {
                try {
                    val cached = vm.repo.issue(owner, repoName, number, force = force)
                    issue = cached.value
                    stale = cached.isStale
                    error = null
                } catch (e: ApiException) {
                    error = e.userMessage
                } catch (e: Exception) {
                    error = "加载 Issue 失败：${e.message ?: "未知错误"}"
                } finally {
                    loading = false
                }
            }
            val b = async { loadComments(1, force, false) }
            a.await(); b.await()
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
                val c = vm.repo.addIssueComment(owner, repoName, number, text)
                commentText = ""
                if (c != null) {
                    comments = comments + c
                    issue = issue?.copy(comments = (issue?.comments ?: 0) + 1)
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

    fun toggleIssueState() {
        val cur = issue ?: return
        if (stateBusy) return
        val target = if (cur.isOpen) "closed" else "open"
        stateBusy = true
        scope.launch {
            try {
                vm.repo.updateIssueState(owner, repoName, number, target)
                issue = issue?.copy(state = target)
                haptics.confirm()
                snackbar.showSnackbar(if (target == "closed") "Issue 已关闭" else "Issue 已重新打开")
                load(true)
            } catch (e: ApiException) {
                haptics.reject()
                snackbar.showSnackbar("操作失败：${e.userMessage}")
            } catch (e: Exception) {
                haptics.reject()
                snackbar.showSnackbar("操作失败，请稍后重试")
            } finally {
                stateBusy = false
            }
        }
    }


    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            BackTopBar(
                title = "Issue #$number",
                onBack = { vm.back() },
                actions = {
                    Box {
                        IconButton(onClick = { menuOpen = true }) { Icon(Icons.Default.MoreVert, contentDescription = "更多") }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(text = { Text("在浏览器打开") }, onClick = {
                                menuOpen = false
                                context.openInBrowser(issue?.htmlUrl?.takeIf { it.isNotBlank() } ?: "https://gitee.com/$owner/$repoName/issues/$number")
                            })
                            DropdownMenuItem(text = { Text("复制链接") }, onClick = {
                                menuOpen = false
                                val url = issue?.htmlUrl?.takeIf { it.isNotBlank() } ?: "https://gitee.com/$owner/$repoName/issues/$number"
                                context.copyText("Issue 链接", url)
                                haptics.confirm()
                                scope.launch { snackbar.showSnackbar("已复制链接") }
                            })
                            DropdownMenuItem(text = { Text("收藏仓库") }, onClick = {
                                menuOpen = false
                                val added = vm.store.toggleBookmark(pseudoRepo)
                                haptics.toggle(added)
                                scope.launch { snackbar.showSnackbar(if (added) "已收藏仓库 $owner/$repoName" else "已取消收藏") }
                            })
                            val curIssue = issue
                            if (curIssue != null) {
                                DropdownMenuItem(
                                    text = { Text(if (curIssue.isOpen) "关闭 Issue" else "重新打开 Issue") },
                                    enabled = !stateBusy,
                                    onClick = { menuOpen = false; toggleIssueState() },
                                )
                                DropdownMenuItem(
                                    text = { Text("编辑标签") },
                                    onClick = {
                                        menuOpen = false
                                        labelsText = curIssue.labels.joinToString(",") { it.name }
                                        showLabelsDialog = true
                                    },
                                )
                            }
                        }
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (issue != null) {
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
                loading && issue == null -> LoadingBox("正在加载 Issue…")
                error != null && issue == null -> ErrorState(message = error ?: "", title = "Issue 加载失败", onRetry = { scope.launch { load(true) } })
                issue != null -> {
                    val it0 = issue!!
                    val status = if (it0.isOpen) "open" else "closed"
                    HapticPullToRefreshBox(
                        isRefreshing = refreshing,
                        onRefresh = { scope.launch { load(true) } },
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            item {
                                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Icon(AppIcons.Issue, contentDescription = if (it0.isOpen) "开启中" else "已关闭", tint = statusColor(status), modifier = Modifier.padding(top = 2.dp).size(22.dp))
                                        Text(it0.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        TagPill(if (it0.isOpen) "开启中" else "已关闭", container = statusColor(status).copy(alpha = 0.18f), content = statusColor(status))
                                        Avatar(it0.userAvatar, it0.userLogin, 24.dp)
                                        Text(it0.userLogin.ifBlank { "未知用户" }, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium)
                                        Text("#${it0.number}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        val t = formatRelativeTime(it0.createdAt)
                                        if (t.isNotBlank()) Text("· $t", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    if (it0.labels.isNotEmpty()) LabelRow(it0.labels, max = 6)
                                    if (it0.type != null) Text("类型：${it0.type}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                    if (it0.body.isBlank()) {
                                        Text("（没有描述）", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    } else {
                                        MarkdownView(
                                            markdown = it0.body,
                                            linkResolver = { url -> resolveRepoLink(pseudoRepo, "master", "", url) },
                                            imageResolver = { src -> resolveRepoImage(pseudoRepo, "master", "", src) },
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }
                                    if (it0.updatedAt != null && it0.updatedAt != it0.createdAt) {
                                        Text("最后更新：${formatDateTime(it0.updatedAt)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                            item {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                Text(
                                    "评论 (${it0.comments})",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                )
                            }
                            when {
                                commentsLoading && comments.isEmpty() -> item { LoadingBox("正在加载评论…") }
                                commentsError != null && comments.isEmpty() -> item {
                                    ErrorState(message = commentsError ?: "", title = "评论加载失败", onRetry = { scope.launch { loadComments(1, true, false) } })
                                }
                                comments.isEmpty() -> item {
                                    Text("暂无评论", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                                }
                                else -> {
                                    items(comments, key = { "c_${it.id}_${it.createdAt}" }) { c ->
                                        CommentCard(c, pseudoRepo)
                                    }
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
                        }
                    }
                }
            }
        }
    }

    if (showLabelsDialog) {
        AlertDialog(
            onDismissRequest = { showLabelsDialog = false },
            title = { Text("编辑 Issue 标签") },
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
                    scope.launch {
                        try {
                            vm.repo.setIssueLabels(owner, repoName, number, labels)
                            haptics.confirm()
                            snackbar.showSnackbar("标签已更新")
                            load(true)
                        } catch (e: ApiException) {
                            haptics.reject()
                            snackbar.showSnackbar("更新标签失败：${e.userMessage}")
                        } catch (e: Exception) {
                            haptics.reject()
                            snackbar.showSnackbar("更新标签失败，请稍后重试")
                        }
                    }
                }) { Text("保存") }
            },
            dismissButton = { TextButton(onClick = { showLabelsDialog = false }) { Text("取消") } },
        )
    }
}

@Composable
fun CommentCard(comment: Comment, repo: Repo) {
    OutlinedCard(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Avatar(comment.userAvatar, comment.userLogin, 28.dp)
                Text(comment.userLogin.ifBlank { "未知用户" }, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                val t = formatRelativeTime(comment.createdAt)
                if (t.isNotBlank()) Text("· $t", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.weight(1f))
                if (comment.updatedAt != null && comment.updatedAt != comment.createdAt) {
                    Text("已编辑", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (comment.body.isBlank()) {
                Text("（空评论）", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                MarkdownView(
                    markdown = comment.body,
                    linkResolver = { url -> resolveRepoLink(repo, "master", "", url) },
                    imageResolver = { src -> resolveRepoImage(repo, "master", "", src) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            val dt = formatDateTime(comment.createdAt)
            if (dt.isNotBlank()) {
                Text(dt, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
