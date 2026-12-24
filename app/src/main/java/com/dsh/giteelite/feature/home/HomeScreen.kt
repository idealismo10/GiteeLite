package com.dsh.giteelite.feature.home

import android.app.Application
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.dsh.giteelite.AppViewModel
import com.dsh.giteelite.GiteeLiteApp
import com.dsh.giteelite.core.data.Cached
import com.dsh.giteelite.core.model.Repo
import com.dsh.giteelite.core.model.parseTimeOrNull
import com.dsh.giteelite.core.network.ApiException
import com.dsh.giteelite.core.ui.HapticPullToRefreshBox
import com.dsh.giteelite.core.ui.AppIcons
import com.dsh.giteelite.core.ui.EmptyState
import com.dsh.giteelite.core.ui.ErrorState
import com.dsh.giteelite.core.ui.OfflineBanner
import com.dsh.giteelite.core.ui.RepoCard
import com.dsh.giteelite.core.ui.SectionHeader
import com.dsh.giteelite.core.ui.SkeletonRepoList
import com.dsh.giteelite.core.ui.rememberAppHaptics
import com.dsh.giteelite.navigation.Screen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

data class TopicRepos(val title: String, val repos: List<Repo>)

data class HomeState(
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val topics: List<TopicRepos> = emptyList(),
    val recent: List<Repo> = emptyList(),
    val error: String? = null,
    val stale: Boolean = false,
)

class HomeViewModel(app: Application) : AndroidViewModel(app) {
    private val graph = (app as GiteeLiteApp).graph
    private val _state = MutableStateFlow(HomeState())
    val state: StateFlow<HomeState> = _state.asStateFlow()

    init {
        load(force = false)
    }

    fun load(force: Boolean) {
        if (_state.value.refreshing) return
        viewModelScope.launch {
            _state.update { it.copy(loading = it.topics.isEmpty() && it.error == null, refreshing = force, error = null) }
            val sem = Semaphore(4)
            val results: Map<String, Result<Cached<Repo>>> = coroutineScope {
                FeaturedPicks.allNames.map { name ->
                    async(Dispatchers.IO) {
                        name to runCatching { sem.withPermit { graph.repo.repoByFullName(name, force = force) } }
                    }
                }.awaitAll().toMap()
            }
            val anyStale = results.values.any { it.getOrNull()?.isStale == true }
            val reposByTopic = FeaturedPicks.topics.mapNotNull { (title, names) ->
                val repos = names.mapNotNull { results[it]?.getOrNull()?.value }
                if (repos.isEmpty()) null else TopicRepos(title, repos)
            }
            val flat = reposByTopic.flatMap { it.repos }.distinctBy { it.fullName }
            val recent = flat.sortedByDescending { parseTimeOrNull(it.pushedAt)?.toInstant()?.toEpochMilli() ?: 0L }.take(8)
            val firstError = results.values.firstNotNullOfOrNull { it.exceptionOrNull() }
            val errorMsg = if (reposByTopic.isEmpty()) {
                when (firstError) {
                    is ApiException -> firstError.userMessage
                    null -> "精选仓库暂时不可用"
                    else -> "精选仓库加载失败，请稍后重试"
                }
            } else null
            _state.value = HomeState(
                loading = false,
                refreshing = false,
                topics = reposByTopic,
                recent = recent,
                error = errorMsg,
                stale = anyStale,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeRoot(vm: AppViewModel) {
    val account by vm.account.collectAsStateWithLifecycle()
    val hvm: HomeViewModel = viewModel(key = "home_${account?.login ?: "anon"}")
    val state by hvm.state.collectAsStateWithLifecycle()
    val unread by vm.unread.collectAsStateWithLifecycle()
    val bookmarks by vm.bookmarks.collectAsStateWithLifecycle()
    val history by vm.history.collectAsStateWithLifecycle()
    val searchHistory by vm.searchHistory.collectAsStateWithLifecycle()
    val haptics = rememberAppHaptics()

    LaunchedEffect(Unit) { vm.refreshUnread(false) }

    androidx.compose.material3.Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Gitee 轻览", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text("发现 · 我的工作与精选", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                actions = {
                    IconButton(onClick = { haptics.tick(); vm.openSearchFromHome() }) {
                        Icon(Icons.Default.Search, contentDescription = "搜索")
                    }
                    IconButton(onClick = { haptics.tick(); vm.navigate(Screen.Notifications()) }) {
                        BadgedBox(badge = {
                            val u = unread ?: 0
                            if (u > 0) Badge { Text(if (u > 99) "99+" else u.toString()) }
                        }) {
                            Icon(Icons.Default.Notifications, contentDescription = "通知")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { inner ->
        HapticPullToRefreshBox(
            isRefreshing = state.refreshing,
            onRefresh = {
                hvm.load(force = true)
                vm.refreshUnread(true)
            },
            modifier = Modifier.fillMaxSize().padding(inner),
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item {
                    OutlinedCard(
                        onClick = { haptics.tick(); vm.openSearchFromHome() },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(28.dp),
                    ) {
                        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(10.dp))
                            Text("搜索 Gitee 仓库、用户、Issue…", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }

                if (state.stale) {
                    item { OfflineBanner() }
                }

                // 我的工作
                item {
                    SectionHeader(title = "我的工作", subtitle = "快速进入我的 Issue、PR、仓库与 Watch")
                    val work = listOf(
                        WorkItem("我的 Issue", "我创建或参与的 Issue", AppIcons.Issue) { vm.navigate(Screen.MyIssues()) },
                        WorkItem("我的 PR", "我提交的合并请求", AppIcons.PullRequest) { vm.navigate(Screen.MyPulls()) },
                        WorkItem("我的仓库", "包含私有仓库", AppIcons.Folder) { vm.navigate(Screen.MyRepos()) },
                        WorkItem("我 Watch 的", "我关注的仓库", AppIcons.Bookmark) { vm.navigate(Screen.MySubscriptions) },
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        work.chunked(2).forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                row.forEach { w ->
                                    OutlinedCard(onClick = { haptics.tick(); w.onClick() }, modifier = Modifier.weight(1f)) {
                                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Icon(w.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
                                            Spacer(Modifier.width(10.dp))
                                            Column(Modifier.weight(1f)) {
                                                Text(w.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text(w.subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                        }
                                    }
                                }
                                if (row.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }

                // 收藏与快捷入口（本地数据，不发请求）
                item {
                    SectionHeader(title = "收藏与快捷入口", subtitle = "来自本机收藏、浏览历史与搜索历史")
                    if (bookmarks.isEmpty() && history.isEmpty()) {
                        OutlinedCard(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("还没有收藏或浏览记录", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text("浏览仓库时点击 ☆ 收藏，访问过的仓库会自动出现在这里；也可以先搜索感兴趣的开源项目。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                TextButton(onClick = { haptics.tick(); vm.openSearchFromHome() }) { Text("去搜索") }
                            }
                        }
                    }
                }
                if (bookmarks.isNotEmpty()) {
                    item {
                        Text("收藏的仓库", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(bookmarks, key = { "bm_${it.fullName}" }) { repo ->
                                RepoCard(repo = repo, onClick = { vm.navigate(Screen.RepoDetail(repo.owner, repo.name)) }, modifier = Modifier.width(280.dp))
                            }
                        }
                    }
                }
                if (history.isNotEmpty()) {
                    item {
                        Text("最近浏览", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(history.take(8), key = { "hs_${it.repo.fullName}" }) { entry ->
                                RepoCard(repo = entry.repo, onClick = { vm.navigate(Screen.RepoDetail(entry.repo.owner, entry.repo.name)) }, modifier = Modifier.width(280.dp))
                            }
                        }
                    }
                }
                if (searchHistory.isNotEmpty()) {
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("搜索历史", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                            TextButton(onClick = { vm.store.clearSearchHistory() }) { Text("清空") }
                        }
                    }
                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(searchHistory, key = { "sh_$it" }) { term ->
                                SuggestionChip(onClick = { haptics.tick(); vm.openSearch(term) }, label = { Text(term) })
                            }
                        }
                    }
                }

                // 编辑精选
                item {
                    SectionHeader(title = "编辑精选", subtitle = "内置主题清单 · 来自精选集合，非全站热榜")
                }
                if (state.loading) {
                    item { SkeletonRepoList(3) }
                } else if (state.error != null) {
                    val err = state.error
                    item { ErrorState(message = err ?: "", title = "精选仓库加载失败", onRetry = { hvm.load(force = true) }) }
                } else {
                    state.topics.forEach { topic ->
                        item(key = "topic_${topic.title}") {
                            Text(topic.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp))
                        }
                        item(key = "topic_row_${topic.title}") {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                items(topic.repos, key = { "feat_${topic.title}_${it.fullName}" }) { repo ->
                                    RepoCard(
                                        repo = repo,
                                        onClick = { vm.navigate(Screen.RepoDetail(repo.owner, repo.name)) },
                                        onOwnerClick = { vm.navigate(Screen.UserProfile(repo.owner)) },
                                        modifier = Modifier.width(288.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                // 最近活跃
                if (state.recent.isNotEmpty()) {
                    item {
                        SectionHeader(title = "最近活跃", subtitle = "来自精选集合 · 按最近推送时间排序")
                    }
                    items(state.recent, key = { "recent_${it.fullName}" }) { repo ->
                        RepoCard(
                            repo = repo,
                            onClick = { vm.navigate(Screen.RepoDetail(repo.owner, repo.name)) },
                            onOwnerClick = { vm.navigate(Screen.UserProfile(repo.owner)) },
                        )
                    }
                }
                if (!state.loading && state.topics.isEmpty() && state.error == null) {
                    item { EmptyState(title = "暂无精选内容", message = "下拉刷新重试") }
                }
            }
        }
    }
}

private data class WorkItem(val title: String, val subtitle: String, val icon: androidx.compose.ui.graphics.vector.ImageVector, val onClick: () -> Unit)
