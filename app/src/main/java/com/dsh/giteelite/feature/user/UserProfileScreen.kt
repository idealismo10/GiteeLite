package com.dsh.giteelite.feature.user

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
import com.dsh.giteelite.core.model.Repo
import com.dsh.giteelite.core.model.User
import com.dsh.giteelite.core.network.ApiException
import com.dsh.giteelite.core.ui.HapticPullToRefreshBox
import com.dsh.giteelite.core.ui.AppIcons
import com.dsh.giteelite.core.ui.Avatar
import com.dsh.giteelite.core.ui.BackTopBar
import com.dsh.giteelite.core.ui.EmptyState
import com.dsh.giteelite.core.ui.ErrorState
import com.dsh.giteelite.core.ui.LoadMoreFooter
import com.dsh.giteelite.core.ui.LoadingBox
import com.dsh.giteelite.core.ui.RepoCard
import com.dsh.giteelite.core.ui.OneShotRepoCard
import com.dsh.giteelite.core.ui.SectionHeader
import com.dsh.giteelite.core.ui.StatItem
import com.dsh.giteelite.core.ui.copyText
import com.dsh.giteelite.core.ui.openInBrowser
import com.dsh.giteelite.core.ui.rememberAppHaptics
import com.dsh.giteelite.navigation.Screen
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

@Composable
fun UserProfileScreen(vm: AppViewModel, login: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = rememberAppHaptics()
    var user by remember { mutableStateOf<User?>(null) }
    var loading by remember { mutableStateOf(true) }
    var refreshing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var repos by remember { mutableStateOf<List<Repo>>(emptyList()) }
    var reposLoading by remember { mutableStateOf(true) }
    var reposError by remember { mutableStateOf<String?>(null) }
    var page by remember { mutableIntStateOf(1) }
    var hasMore by remember { mutableStateOf(false) }
    var loadingMore by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var following by remember { mutableStateOf<Boolean?>(null) }
    var followBusy by remember { mutableStateOf(false) }
    var followerDelta by remember { mutableIntStateOf(0) }
    val myAccount by vm.account.collectAsStateWithLifecycle()

    suspend fun load(force: Boolean) {
        if (force) refreshing = true else if (user == null) loading = true
        if (force) reposLoading = true
        coroutineScope {
            val a = async {
                try {
                    user = vm.repo.user(login, force = force).value
                    error = null
                } catch (e: ApiException) { error = e.userMessage } catch (e: Exception) { error = "加载用户失败" }
                finally { loading = false }
            }
            val b = async {
                try {
                    val p = vm.repo.userRepos(login, 1, force = force).value
                    repos = p.items
                    page = 1
                    hasMore = p.hasMore
                    reposError = null
                } catch (e: ApiException) { reposError = e.userMessage } catch (e: Exception) { reposError = "加载公开仓库失败" }
                finally { reposLoading = false }
            }
            a.await(); b.await()
        }
        refreshing = false
    }

    suspend fun loadMoreRepos() {
        if (loadingMore || !hasMore) return
        loadingMore = true
        try {
            val p = vm.repo.userRepos(login, page + 1, force = true).value
            repos = (repos + p.items).distinctBy { it.fullName }
            page += 1
            hasMore = p.hasMore
            reposError = null
        } catch (e: ApiException) { reposError = e.userMessage } catch (e: Exception) { reposError = "加载更多失败" }
        finally { loadingMore = false }
    }

    LaunchedEffect(login) {
        load(false)
        following = runCatching { vm.repo.isFollowing(login) }.getOrNull()
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            BackTopBar(
                title = "@$login",
                onBack = { vm.back() },
                actions = {
                    Box {
                        IconButton(onClick = { haptics.tick(); menuOpen = true }) { Icon(Icons.Default.MoreVert, contentDescription = "更多") }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(text = { Text("在浏览器打开主页") }, onClick = {
                                menuOpen = false
                                context.openInBrowser(user?.htmlUrl?.takeIf { it.isNotBlank() } ?: "https://gitee.com/$login")
                            })
                            DropdownMenuItem(text = { Text("复制主页链接") }, onClick = {
                                menuOpen = false
                                context.copyText("主页链接", user?.htmlUrl?.takeIf { it.isNotBlank() } ?: "https://gitee.com/$login")
                                haptics.confirm()
                            })
                        }
                    }
                },
            )
        },
    ) { inner ->
        Column(Modifier.fillMaxSize().padding(inner)) {
            when {
                loading && user == null -> LoadingBox("正在加载用户资料…")
                error != null && user == null -> ErrorState(message = error ?: "", title = "用户资料加载失败", onRetry = { scope.launch { load(true) } })
                user != null -> HapticPullToRefreshBox(
                    isRefreshing = refreshing,
                    onRefresh = { scope.launch { load(true) } },
                    modifier = Modifier.fillMaxSize(),
                ) {
                    val u = user!!
                    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        item {
                            OutlinedCard(Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                        Avatar(u.avatarUrl, u.login, 72.dp)
                                        Column(Modifier.weight(1f)) {
                                            Text(u.displayName, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("@${u.login}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                                        }
                                    }
                                    if (u.bio.isNotBlank()) Text(u.bio, style = MaterialTheme.typography.bodyMedium)
                                    Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                                        StatItem((u.followers + followerDelta).coerceAtLeast(0), "粉丝")
                                        StatItem(u.following, "关注")
                                        StatItem(u.publicRepos, "公开仓库")
                                    }
                                    if (!u.company.isNullOrBlank()) InfoLine(AppIcons.Folder, u.company ?: "")
                                    if (!u.location.isNullOrBlank()) InfoLine(Icons.Default.LocationOn, u.location ?: "")
                                    if (!u.blog.isNullOrBlank()) {
                                        InfoLine(AppIcons.Link, u.blog ?: "", onClick = { context.openInBrowser(u.blog ?: "") })
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        if (!u.login.equals(myAccount?.login, true)) {
                                            val isFollowing = following == true
                                            OutlinedButton(
                                                onClick = {
                                                    if (followBusy) return@OutlinedButton
                                                    val target = !isFollowing
                                                    followBusy = true
                                                    scope.launch {
                                                        try {
                                                            vm.repo.setFollowing(u.login, target)
                                                            following = target
                                                            followerDelta = if (target) 1 else -1
                                                            haptics.toggle(target)
                                                        } catch (e: ApiException) {
                                                            haptics.reject()
                                                        } catch (e: Exception) {
                                                            haptics.reject()
                                                        } finally {
                                                            followBusy = false
                                                        }
                                                    }
                                                },
                                                enabled = !followBusy,
                                                modifier = Modifier.weight(1f),
                                            ) { Text(if (isFollowing) "已关注" else "关注") }
                                        }
                                        OutlinedButton(onClick = { context.openInBrowser(u.htmlUrl.ifBlank { "https://gitee.com/${u.login}" }) }, modifier = Modifier.weight(1f)) {
                                            Text("在 Gitee 打开主页")
                                        }
                                    }
                                }
                            }
                        }
                        item {
                            SectionHeader(title = "公开仓库", subtitle = "按最近更新排序")
                        }
                        when {
                            reposLoading && repos.isEmpty() -> item { LoadingBox("正在加载公开仓库…") }
                            reposError != null && repos.isEmpty() -> item { ErrorState(message = reposError ?: "", title = "公开仓库加载失败", onRetry = { scope.launch { load(true) } }) }
                            repos.isEmpty() -> item { EmptyState(title = "暂无公开仓库") }
                            else -> {
                                items(repos, key = { it.fullName }) { r ->
                                    OneShotRepoCard(vm = vm, repo = r)
                                }
                                item { LoadMoreFooter(loadingMore, reposError, hasMore, onRetry = { scope.launch { loadMoreRepos() } }) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InfoLine(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String, onClick: (() -> Unit)? = null) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = (if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(vertical = 2.dp),
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(6.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = if (onClick != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
