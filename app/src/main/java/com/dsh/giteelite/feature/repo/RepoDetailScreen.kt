package com.dsh.giteelite.feature.repo

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dsh.giteelite.AppViewModel
import com.dsh.giteelite.core.model.Repo
import com.dsh.giteelite.core.network.ApiException
import com.dsh.giteelite.core.ui.AppIcons
import com.dsh.giteelite.core.ui.Avatar
import com.dsh.giteelite.core.ui.BackTopBar
import com.dsh.giteelite.core.ui.ErrorState
import com.dsh.giteelite.core.ui.LoadingBox
import com.dsh.giteelite.core.ui.OfflineBanner
import com.dsh.giteelite.core.ui.TagPill
import com.dsh.giteelite.core.ui.copyText
import com.dsh.giteelite.core.ui.formatCount
import com.dsh.giteelite.core.ui.languageColor
import com.dsh.giteelite.core.ui.openInBrowser
import com.dsh.giteelite.core.ui.shareText
import com.dsh.giteelite.core.ui.rememberAppHaptics
import com.dsh.giteelite.navigation.Screen
import kotlinx.coroutines.launch

private val REPO_TABS = listOf("概览", "代码", "Issue", "PR")

@Composable
fun RepoDetailScreen(vm: AppViewModel, owner: String, repoName: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val haptics = rememberAppHaptics()
    val tabStateHolder = rememberSaveableStateHolder()

    var repo by remember { mutableStateOf<Repo?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var stale by remember { mutableStateOf(false) }
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var menuOpen by remember { mutableStateOf(false) }
    var headerCollapsed by rememberSaveable { mutableStateOf(false) }
    var starred by remember { mutableStateOf<Boolean?>(null) }
    var watched by remember { mutableStateOf<Boolean?>(null) }
    var busyStar by remember { mutableStateOf(false) }
    var busyWatch by remember { mutableStateOf(false) }
    var busyFork by remember { mutableStateOf(false) }
    var starDelta by remember { mutableIntStateOf(0) }
    var watchDelta by remember { mutableIntStateOf(0) }
    var forkDelta by remember { mutableIntStateOf(0) }
    val bookmarks by vm.bookmarks.collectAsStateWithLifecycle()

    suspend fun load(force: Boolean) {
        if (repo == null) loading = true
        try {
            val cached = vm.repo.repo(owner, repoName, force = force)
            repo = cached.value
            stale = cached.isStale
            error = null
        } catch (e: ApiException) {
            error = e.userMessage
        } catch (e: Exception) {
            error = "加载仓库失败：${e.message ?: "未知错误"}"
        } finally {
            loading = false
        }
    }

    LaunchedEffect(owner, repoName) { load(false) }
    LaunchedEffect(repo?.fullName) {
        repo?.let {
            vm.recordVisit(it)
            launch { starred = runCatching { vm.repo.isStarred(it.owner, it.name) }.getOrNull() }
            launch { watched = runCatching { vm.repo.isWatched(it.owner, it.name) }.getOrNull() }
        }
    }

    val r = repo
    val bookmarked = r != null && bookmarks.any { it.fullName.equals(r.fullName, true) }

    // 向上滚动内容时收起仓库头部（简介、统计与操作按钮），回到顶部下拉时展开。
    val collapseConnection = remember {
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput) {
                    // 嵌套滚动坐标与手指方向一致：向上滑动内容为负，向下拉为正。
                    val dy = if (consumed.y != 0f) consumed.y else available.y
                    if (!headerCollapsed && dy < -6f) {
                        headerCollapsed = true
                    } else if (headerCollapsed && dy > 6f) {
                        headerCollapsed = false
                    }
                }
                return Offset.Zero
            }
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            BackTopBar(
                title = "${r?.owner ?: owner}/${r?.name ?: repoName}",
                onBack = { vm.back() },
                actions = {
                    if (r != null) {
                        IconButton(onClick = { headerCollapsed = !headerCollapsed }) {
                            Icon(
                                if (headerCollapsed) Icons.Default.KeyboardArrowDown else Icons.Default.KeyboardArrowUp,
                                contentDescription = if (headerCollapsed) "展开仓库信息" else "收起仓库信息",
                            )
                        }
                        IconButton(onClick = {
                            val added = vm.store.toggleBookmark(r)
                            haptics.toggle(added)
                            scope.launch { snackbar.showSnackbar(if (added) "已收藏到本机" else "已取消收藏") }
                        }) {
                            Icon(
                                if (bookmarked) AppIcons.Bookmark else AppIcons.BookmarkBorder,
                                contentDescription = if (bookmarked) "取消收藏" else "收藏",
                                tint = if (bookmarked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Box {
                            IconButton(onClick = { menuOpen = true }) {
                                Icon(Icons.Default.MoreVert, contentDescription = "更多")
                            }
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                DropdownMenuItem(
                                    text = { Text("复制克隆地址") },
                                    onClick = {
                                        menuOpen = false
                                        context.copyText("克隆地址", r.cloneUrl.ifBlank { r.webUrl + ".git" })
                                        haptics.confirm()
                                        scope.launch { snackbar.showSnackbar("已复制克隆地址") }
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("在浏览器打开") },
                                    onClick = { menuOpen = false; context.openInBrowser(r.webUrl) },
                                )
                                DropdownMenuItem(
                                    text = { Text("分享仓库") },
                                    onClick = { menuOpen = false; context.shareText("${r.fullName}\n${r.webUrl}", "分享仓库") },
                                )
                            }
                        }
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { inner ->
        Column(Modifier.fillMaxSize().padding(inner).nestedScroll(collapseConnection)) {
            when {
                loading && r == null -> LoadingBox("正在加载仓库…")
                error != null && r == null -> ErrorState(message = error ?: "", title = "仓库加载失败", onRetry = { scope.launch { load(true) } })
                r != null -> {
                    if (stale) OfflineBanner()
                    val shownRepo = r.copy(
                        stars = (r.stars + starDelta).coerceAtLeast(0),
                        watchers = (r.watchers + watchDelta).coerceAtLeast(0),
                        forks = (r.forks + forkDelta).coerceAtLeast(0),
                    )
                    AnimatedVisibility(
                        visible = !headerCollapsed,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut(),
                    ) {
                        Column {
                            RepoHeader(shownRepo) {
                                if (it.isNotBlank()) vm.navigate(Screen.UserProfile(it))
                            }
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                val isStarred = starred == true
                                OutlinedButton(
                                    onClick = {
                                        if (busyStar) return@OutlinedButton
                                        val target = !isStarred
                                        busyStar = true
                                        scope.launch {
                                            try {
                                                vm.repo.setStarred(r.owner, r.name, target)
                                                starred = target
                                                starDelta = if (target) 1 else -1
                                                haptics.toggle(target)
                                                snackbar.showSnackbar(if (target) "已 Star ${r.fullName}" else "已取消 Star")
                                            } catch (e: ApiException) {
                                                haptics.reject()
                                                snackbar.showSnackbar("Star 操作失败：${e.userMessage}")
                                            } catch (e: Exception) {
                                                haptics.reject()
                                                snackbar.showSnackbar("Star 操作失败，请稍后重试")
                                            } finally {
                                                busyStar = false
                                            }
                                        }
                                    },
                                    enabled = !busyStar,
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                                    modifier = Modifier.weight(1f).heightIn(min = 40.dp),
                                ) {
                                    Text(
                                        if (isStarred) "★ 已 Star" else "☆ Star",
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }

                                val isWatched = watched == true
                                OutlinedButton(
                                    onClick = {
                                        if (busyWatch) return@OutlinedButton
                                        val target = !isWatched
                                        busyWatch = true
                                        scope.launch {
                                            try {
                                                vm.repo.setWatched(r.owner, r.name, target)
                                                watched = target
                                                watchDelta = if (target) 1 else -1
                                                haptics.toggle(target)
                                                snackbar.showSnackbar(if (target) "已 Watch 仓库" else "已取消 Watch")
                                            } catch (e: ApiException) {
                                                haptics.reject()
                                                snackbar.showSnackbar("Watch 操作失败：${e.userMessage}")
                                            } catch (e: Exception) {
                                                haptics.reject()
                                                snackbar.showSnackbar("Watch 操作失败，请稍后重试")
                                            } finally {
                                                busyWatch = false
                                            }
                                        }
                                    },
                                    enabled = !busyWatch,
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                                    modifier = Modifier.weight(1f).heightIn(min = 40.dp),
                                ) {
                                    Text(
                                        if (isWatched) "已 Watch" else "Watch",
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }

                                OutlinedButton(
                                    onClick = {
                                        if (busyFork) return@OutlinedButton
                                        busyFork = true
                                        scope.launch {
                                            try {
                                                val forked = vm.repo.forkRepo(r.owner, r.name)
                                                forkDelta += 1
                                                haptics.confirm()
                                                snackbar.showSnackbar(forked?.fullName?.let { "已 Fork 到 $it" } ?: "已创建 Fork")
                                            } catch (e: ApiException) {
                                                haptics.reject()
                                                snackbar.showSnackbar("Fork 失败：${e.userMessage}")
                                            } catch (e: Exception) {
                                                haptics.reject()
                                                snackbar.showSnackbar("Fork 失败，请稍后重试")
                                            } finally {
                                                busyFork = false
                                            }
                                        }
                                    },
                                    enabled = !busyFork,
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                                    modifier = Modifier.weight(1f).heightIn(min = 40.dp),
                                ) {
                                    Text("Fork", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                    TabRow(selectedTabIndex = selectedTab, containerColor = MaterialTheme.colorScheme.background) {
                        REPO_TABS.forEachIndexed { index, title ->
                            Tab(
                                selected = selectedTab == index,
                                onClick = { haptics.tick(); selectedTab = index },
                                text = { Text(title, maxLines = 1) },
                            )
                        }
                    }
                    Box(Modifier.fillMaxSize()) {
                        tabStateHolder.SaveableStateProvider("repo_tab_$selectedTab") {
                            when (selectedTab) {
                                0 -> RepoOverviewTab(vm, r)
                                1 -> RepoCodeTab(vm, r)
                                2 -> RepoIssuesTab(vm, r)
                                else -> RepoPullsTab(vm, r)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RepoHeader(repo: Repo, onOwnerClick: (String) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Avatar(repo.ownerAvatar, repo.owner, 34.dp)
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        repo.owner,
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(4.dp)).clickable { onOwnerClick(repo.owner) },
                    )
                    Text(" / ", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                    Text(
                        repo.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = scheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (repo.isPrivate) {
                        Spacer(Modifier.width(6.dp))
                        TagPill("私有")
                    }
                }
            }
        }
        if (repo.description.isNotBlank()) {
            Text(repo.description, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!repo.language.isNullOrBlank()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(languageColor(repo.language)))
                    Spacer(Modifier.width(4.dp))
                    Text(repo.language, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                }
            }
            HeaderStat(AppIcons.Comment, formatCount(repo.stars), "Star")
            HeaderStat(AppIcons.Fork, formatCount(repo.forks), "Fork")
            HeaderStat(AppIcons.Bookmark, formatCount(repo.watchers), "Watch")
            HeaderStat(AppIcons.Issue, formatCount(repo.openIssues), "Issue")
            TagPill("分支 ${repo.defaultBranch}")
        }
        if (repo.topics.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repo.topics.take(8).forEach { TagPill(it) }
            }
        }
    }
}

@Composable
private fun HeaderStat(icon: androidx.compose.ui.graphics.vector.ImageVector, value: String, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = label, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(3.dp))
        Text("$value $label", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
