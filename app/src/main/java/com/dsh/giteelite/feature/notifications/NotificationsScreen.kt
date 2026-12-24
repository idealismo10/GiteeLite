package com.dsh.giteelite.feature.notifications

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dsh.giteelite.AppViewModel
import com.dsh.giteelite.core.data.NotificationFilter
import com.dsh.giteelite.core.data.NotificationType
import com.dsh.giteelite.core.model.NotificationThread
import com.dsh.giteelite.core.network.ApiException
import com.dsh.giteelite.core.ui.HapticPullToRefreshBox
import com.dsh.giteelite.core.ui.AppIcons
import com.dsh.giteelite.core.ui.Avatar
import com.dsh.giteelite.core.ui.BackTopBar
import com.dsh.giteelite.core.ui.EmptyState
import com.dsh.giteelite.core.ui.ErrorState
import com.dsh.giteelite.core.ui.LoadMoreFooter
import com.dsh.giteelite.core.ui.LoadingBox
import com.dsh.giteelite.core.ui.OfflineBanner
import com.dsh.giteelite.core.ui.TagPill
import com.dsh.giteelite.core.ui.formatRelativeTime
import com.dsh.giteelite.core.ui.openInBrowser
import com.dsh.giteelite.core.ui.rememberAppHaptics
import com.dsh.giteelite.core.ui.rememberOneShotCard
import com.dsh.giteelite.navigation.Screen
import kotlinx.coroutines.launch

private fun reasonLabel(reason: String): String = when (reason.lowercase()) {
    "subscribe" -> "你关注了该仓库"
    "participating" -> "你参与了讨论"
    "mention" -> "有人提到了你"
    "review_requested" -> "请求你审查"
    "assign", "assigned" -> "指派给你"
    "team_mention" -> "提及了你所在的团队"
    "state_change" -> "状态发生变更"
    else -> if (reason.isBlank()) "" else reason
}

@Composable
fun NotificationsScreen(vm: AppViewModel, initialFilter: String = "all") {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val haptics = rememberAppHaptics()
    var filterName by remember { mutableStateOf(initialFilter) }
    val filter = NotificationFilter.entries.firstOrNull { it.key == filterName } ?: NotificationFilter.ALL
    var typeName by remember { mutableStateOf(NotificationType.ALL.name) }
    val type = NotificationType.entries.firstOrNull { it.name == typeName } ?: NotificationType.ALL
    var groupByRepo by remember { mutableStateOf(false) }

    var items by remember { mutableStateOf<List<NotificationThread>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var refreshing by remember { mutableStateOf(false) }
    var loadingMore by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var stale by remember { mutableStateOf(false) }
    var page by remember { mutableIntStateOf(1) }
    var hasMore by remember { mutableStateOf(false) }
    var showConfirmAll by remember { mutableStateOf(false) }
    val unreadCount by vm.unread.collectAsStateWithLifecycle()
    val groupedItems = remember(items, groupByRepo) {
        if (groupByRepo) groupNotificationsByRepo(items) else emptyList()
    }

    suspend fun load(pageToLoad: Int, force: Boolean, append: Boolean) {
        if (append) loadingMore = true else if (force) refreshing = true else loading = true
        try {
            val cached = vm.repo.notifications(filter, type, pageToLoad, force = force)
            val paged = cached.value
            items = if (append) (items + paged.items).distinctBy { it.id } else paged.items
            page = pageToLoad
            hasMore = paged.hasMore
            stale = cached.isStale
            error = null
        } catch (e: ApiException) {
            error = e.userMessage
            if (!append) stale = false
        } catch (e: Exception) {
            error = "加载通知失败：${e.message ?: "未知错误"}"
        } finally {
            loading = false; refreshing = false; loadingMore = false
        }
    }

    LaunchedEffect(filterName, typeName) {
        loading = true
        items = emptyList()
        load(1, force = false, append = false)
        vm.refreshUnread(false)
    }

    fun markOneRead(thread: NotificationThread, thenNavigate: Boolean = false, navigate: (() -> Unit)? = null) {
        haptics.tick()
        if (!thread.unread) {
            if (thenNavigate) {
                if (navigate != null) navigate() else vm.navigate(Screen.NotificationDetail(thread))
            }
            return
        }
        val before = items
        val beforeUnread = unreadCount
        items = if (filter == NotificationFilter.UNREAD) items.filterNot { it.id == thread.id }
        else items.map { if (it.id == thread.id) it.copy(unread = false) else it }
        vm.setUnreadLocally((beforeUnread ?: 1) - 1)
        if (thenNavigate) {
            if (navigate != null) navigate() else vm.navigate(Screen.NotificationDetail(thread.copy(unread = false)))
        }
        scope.launch {
            try {
                vm.repo.markNotificationRead(thread)
                haptics.confirm()
            } catch (e: ApiException) {
                items = before
                vm.setUnreadLocally(beforeUnread)
                haptics.reject()
                if (!thenNavigate) snackbar.showSnackbar("标为已读失败：${e.userMessage}")
            } catch (e: Exception) {
                items = before
                vm.setUnreadLocally(beforeUnread)
                haptics.reject()
                if (!thenNavigate) snackbar.showSnackbar("标为已读失败，请稍后重试")
            }
        }
    }

    fun markAllRead() {
        val before = items
        val beforeUnread = unreadCount
        val unreadThreads = items.filter { it.unread }
        items = if (filter == NotificationFilter.UNREAD) emptyList() else items.map { it.copy(unread = false) }
        vm.setUnreadLocally(0)
        scope.launch {
            try {
                vm.repo.markAllNotificationsRead(unreadThreads)
                haptics.confirm()
                snackbar.showSnackbar("已将全部通知标为已读")
            } catch (e: ApiException) {
                items = before
                vm.setUnreadLocally(beforeUnread)
                haptics.reject()
                snackbar.showSnackbar("全部标为已读失败：${e.userMessage}")
            } catch (e: Exception) {
                items = before
                vm.setUnreadLocally(beforeUnread)
                haptics.reject()
                snackbar.showSnackbar("全部标为已读失败，请稍后重试")
            }
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            BackTopBar(
                title = "通知",
                onBack = { vm.back() },
                actions = {
                    IconButton(onClick = {
                        scope.launch {
                            load(1, force = true, append = false)
                            vm.refreshUnread(true)
                        }
                    }) { Icon(Icons.Default.Refresh, contentDescription = "刷新") }
                    IconButton(onClick = { showConfirmAll = true }, enabled = items.any { it.unread } || (unreadCount ?: 0) > 0) {
                        Icon(Icons.Default.Check, contentDescription = "全部标为已读")
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { inner ->
        Column(Modifier.fillMaxSize().padding(inner)) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                NotificationFilter.entries.forEach { f ->
                    FilterChip(selected = filter == f, onClick = { if (filterName != f.key) { haptics.tick(); filterName = f.key } }, label = { Text(f.label) })
                }
                Spacer(Modifier.weight(1f))
                val u = unreadCount ?: 0
                if (u > 0) TagPill("$u 条未读")
            }
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                NotificationType.entries.forEach { t ->
                    FilterChip(
                        selected = type == t,
                        onClick = { if (typeName != t.name) { haptics.tick(); typeName = t.name } },
                        label = { Text(t.label) },
                    )
                }
                FilterChip(
                    selected = groupByRepo,
                    onClick = { haptics.tick(); groupByRepo = !groupByRepo },
                    label = { Text("按仓库分组") },
                )
            }
            if (stale) OfflineBanner()
            HapticPullToRefreshBox(
                isRefreshing = refreshing,
                onRefresh = {
                    scope.launch {
                        load(1, force = true, append = false)
                        vm.refreshUnread(true)
                    }
                },
                modifier = Modifier.fillMaxSize(),
            ) {
                when {
                    loading && items.isEmpty() -> LoadingBox("正在加载通知…")
                    error != null && items.isEmpty() -> ErrorState(message = error ?: "", title = "通知加载失败", onRetry = { scope.launch { load(1, force = true, append = false) } })
                    items.isEmpty() -> EmptyState(
                        title = when (filter) {
                            NotificationFilter.UNREAD -> "没有未读通知"
                            NotificationFilter.PARTICIPATING -> "没有参与中的通知"
                            NotificationFilter.ALL -> "暂无通知"
                        },
                        message = "当有人 @ 你、请求审查或你关注的仓库有新动态时，会出现在这里。",
                    )
                    else -> LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 24.dp),
                    ) {
                        if (groupByRepo) {
                            groupedItems.forEach { group ->
                                item(key = "gh_${group.repo}") {
                                    Row(
                                        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLow).padding(horizontal = 16.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(group.repo, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        if (group.unreadCount > 0) TagPill("${group.unreadCount} 未读")
                                        Spacer(Modifier.width(6.dp))
                                        Text("${group.threads.size} 条", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                items(group.threads, key = { "g_${it.id.ifBlank { it.subjectTitle + it.updatedAt }}" }) { thread ->
                                    val card = rememberOneShotCard(vm, Screen.NotificationDetail(thread), 0.dp, MaterialTheme.colorScheme.background)
                                    SwipeableNotificationRow(
                                        thread = thread,
                                        modifier = card.modifier,
                                        onClick = { markOneRead(thread, thenNavigate = true, navigate = { card.launch() }) },
                                        onMarkRead = { markOneRead(thread) },
                                        onOpenBrowser = { context.openInBrowser(thread.htmlUrl.ifBlank { thread.subjectUrl }) },
                                    )
                                }
                            }
                        } else {
                            items(items, key = { it.id.ifBlank { it.subjectTitle + it.updatedAt } }) { thread ->
                                val card = rememberOneShotCard(vm, Screen.NotificationDetail(thread), 0.dp, MaterialTheme.colorScheme.background)
                                SwipeableNotificationRow(
                                    thread = thread,
                                    modifier = card.modifier,
                                    onClick = { markOneRead(thread, thenNavigate = true, navigate = { card.launch() }) },
                                    onMarkRead = { markOneRead(thread) },
                                    onOpenBrowser = { context.openInBrowser(thread.htmlUrl.ifBlank { thread.subjectUrl }) },
                                )
                            }
                        }
                        item {
                            LoadMoreFooter(
                                loading = loadingMore,
                                error = null,
                                hasMore = hasMore,
                                onRetry = { if (hasMore) scope.launch { load(page + 1, force = true, append = true) } },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showConfirmAll) {
        AlertDialog(
            onDismissRequest = { showConfirmAll = false },
            title = { Text("全部标为已读？") },
            text = {
                Text("将在 Gitee 上把所有通知标记为已读，此操作会同步到你的账号。当前未读数：${unreadCount ?: 0}。")
            },
            confirmButton = {
                TextButton(onClick = {
                    showConfirmAll = false
                    markAllRead()
                }) { Text("全部标为已读") }
            },
            dismissButton = { TextButton(onClick = { showConfirmAll = false }) { Text("取消") } },
        )
    }
}

@Composable
private fun SwipeableNotificationRow(
    thread: NotificationThread,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onMarkRead: () -> Unit,
    onOpenBrowser: () -> Unit,
) {
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value == SwipeToDismissBoxValue.EndToStart && thread.unread) onMarkRead()
            false
        },
    )
    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = false,
        enableDismissFromEndToStart = thread.unread,
        backgroundContent = {
            Box(
                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.primary).padding(horizontal = 20.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(18.dp))
                    Text("标为已读", color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                }
            }
        },
    ) {
        NotificationRow(
            thread = thread,
            modifier = modifier,
            onClick = onClick,
            onMarkRead = onMarkRead,
            onOpenBrowser = onOpenBrowser,
        )
    }
}

@Composable
private fun NotificationRow(
    thread: NotificationThread,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onMarkRead: () -> Unit,
    onOpenBrowser: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    Column(modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.padding(top = 6.dp).size(20.dp), contentAlignment = Alignment.Center) {
                if (thread.unread) {
                    Box(Modifier.size(9.dp).background(MaterialTheme.colorScheme.primary, CircleShape))
                } else {
                    Avatar(thread.actorAvatar, thread.actorLogin.ifBlank { thread.repoFullName }, 20.dp)
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        if (thread.repoFullName.isNotBlank()) thread.repoFullName else "Gitee 通知",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    TagPill(thread.typeLabel)
                    val t = formatRelativeTime(thread.updatedAt ?: thread.createdAt)
                    if (t.isNotBlank()) Text(t, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(
                    thread.subjectTitle.ifBlank { "（无标题通知）" },
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (thread.unread) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                val reason = reasonLabel(thread.reason)
                if (reason.isNotBlank()) {
                    Text(reason, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Box {
                IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.MoreVert, contentDescription = "更多操作")
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text("标为已读") },
                        enabled = thread.unread,
                        onClick = { menuOpen = false; onMarkRead() },
                    )
                    DropdownMenuItem(
                        text = { Text("在浏览器打开") },
                        onClick = { menuOpen = false; onOpenBrowser() },
                    )
                    DropdownMenuItem(
                        text = { Text("查看详情") },
                        onClick = { menuOpen = false; onClick() },
                    )
                }
            }
        }
    }
}
