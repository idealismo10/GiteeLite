package com.dsh.giteelite.feature.repo

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.dsh.giteelite.AppViewModel
import com.dsh.giteelite.core.data.Downloader
import com.dsh.giteelite.core.model.Contributor
import com.dsh.giteelite.core.model.Release
import com.dsh.giteelite.core.model.Repo
import com.dsh.giteelite.core.network.ApiException
import com.dsh.giteelite.core.ui.HapticPullToRefreshBox
import com.dsh.giteelite.core.ui.AppIcons
import com.dsh.giteelite.core.ui.Avatar
import com.dsh.giteelite.core.ui.BackTopBar
import com.dsh.giteelite.core.ui.EmptyState
import com.dsh.giteelite.core.ui.ErrorState
import com.dsh.giteelite.core.ui.LoadMoreFooter
import com.dsh.giteelite.core.ui.LoadingBox
import com.dsh.giteelite.core.ui.MarkdownView
import com.dsh.giteelite.core.ui.TagPill
import com.dsh.giteelite.core.ui.formatBytes
import com.dsh.giteelite.core.ui.formatDateTime
import com.dsh.giteelite.core.ui.formatRelativeTime
import com.dsh.giteelite.core.ui.openInBrowser
import com.dsh.giteelite.core.ui.rememberAppHaptics
import kotlinx.coroutines.launch

@Composable
fun ReleasesScreen(vm: AppViewModel, owner: String, repoName: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf<List<Release>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var refreshing by remember { mutableStateOf(false) }
    var loadingMore by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var page by remember { mutableIntStateOf(1) }
    var hasMore by remember { mutableStateOf(false) }
    var downloadingAsset by remember { mutableStateOf<String?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val haptics = rememberAppHaptics()
    val pseudoRepo = remember(owner, repoName) {
        Repo(fullName = "$owner/$repoName", owner = owner, name = repoName, htmlUrl = "https://gitee.com/$owner/$repoName", defaultBranch = "master")
    }

    suspend fun load(p: Int, force: Boolean, append: Boolean) {
        if (append) loadingMore = true else if (force) refreshing = true else loading = true
        try {
            val cached = vm.repo.releases(owner, repoName, p, force = force)
            items = if (append) (items + cached.value.items).distinctBy { it.id } else cached.value.items
            page = p
            hasMore = cached.value.hasMore
            error = null
        } catch (e: ApiException) { error = e.userMessage } catch (e: Exception) { error = "加载发布失败" }
        finally { loading = false; refreshing = false; loadingMore = false }
    }

    LaunchedEffect(owner, repoName) { load(1, false, false) }

    Scaffold(Modifier.fillMaxSize(), topBar = { BackTopBar("发布", onBack = { vm.back() }) }, snackbarHost = { SnackbarHost(snackbar) }) { inner ->
        HapticPullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = { scope.launch { load(1, true, false) } },
            modifier = Modifier.fillMaxSize().padding(inner),
        ) {
            when {
                loading && items.isEmpty() -> LoadingBox("正在加载发布…")
                error != null && items.isEmpty() -> ErrorState(message = error ?: "", title = "发布加载失败", onRetry = { scope.launch { load(1, true, false) } })
                items.isEmpty() -> EmptyState(title = "暂无发布", message = "该仓库还没有创建 Release。")
                else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(items, key = { it.id.toString() + it.tagName }) { rel ->
                        OutlinedCard(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TagPill(rel.tagName)
                                    Text(rel.displayName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                    if (rel.prerelease) TagPill("预发布")
                                }
                                val whenText = formatDateTime(rel.publishedAt ?: rel.createdAt)
                                if (whenText.isNotBlank()) {
                                    Text("${rel.authorLogin.ifBlank { "Gitee" }} 发布于 $whenText · ${formatRelativeTime(rel.publishedAt ?: rel.createdAt)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (rel.body.isNotBlank()) {
                                    MarkdownView(
                                        markdown = rel.body,
                                        linkResolver = { url -> resolveRepoLink(pseudoRepo, pseudoRepo.defaultBranch, "", url) },
                                        imageResolver = { src -> resolveRepoImage(pseudoRepo, pseudoRepo.defaultBranch, "", src) },
                                    )
                                }
                                if (rel.assets.isNotEmpty()) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                    Text("附件（${rel.assets.size}）", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    rel.assets.forEach { asset ->
                                        val isDownloading = downloadingAsset == asset.name
                                        Row(
                                            Modifier.fillMaxWidth().padding(vertical = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                if (isDownloading) "下载中… ${asset.name}" else asset.name,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.weight(1f).clickable(enabled = !isDownloading) {
                                                    downloadingAsset = asset.name
                                                    scope.launch {
                                                        try {
                                                            val res = Downloader.download(context, asset.downloadUrl, asset.name, vm.currentToken())
                                                            haptics.confirm()
                                                            snackbar.showSnackbar("已下载到 ${res.displayPath}（${formatBytes(res.bytes)}）")
                                                        } catch (e: Exception) {
                                                            haptics.reject()
                                                            snackbar.showSnackbar("下载失败：${e.message ?: "未知错误"}")
                                                        } finally {
                                                            downloadingAsset = null
                                                        }
                                                    }
                                                },
                                            )
                                            if (asset.size > 0) Text(formatBytes(asset.size), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            IconButton(
                                                onClick = { context.openInBrowser(asset.downloadUrl) },
                                                modifier = Modifier.size(32.dp),
                                            ) {
                                                androidx.compose.material3.Icon(AppIcons.OpenInNew, contentDescription = "在浏览器打开下载地址", modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                    }
                                }
                                if (rel.htmlUrl.isNotBlank()) {
                                    Text("在浏览器打开", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.clickable { context.openInBrowser(rel.htmlUrl) }.padding(top = 4.dp))
                                }
                            }
                        }
                    }
                    item {
                        LoadMoreFooter(loadingMore, error, hasMore, onRetry = { if (hasMore) scope.launch { load(page + 1, true, true) } })
                    }
                }
            }
        }
    }
}

@Composable
fun ContributorsScreen(vm: AppViewModel, owner: String, repoName: String) {
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf<List<Contributor>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var refreshing by remember { mutableStateOf(false) }
    var loadingMore by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var page by remember { mutableIntStateOf(1) }
    var hasMore by remember { mutableStateOf(false) }

    suspend fun load(p: Int, force: Boolean, append: Boolean) {
        if (append) loadingMore = true else if (force) refreshing = true else loading = true
        try {
            val cached = vm.repo.contributors(owner, repoName, p, 30, force = force)
            items = if (append) (items + cached.value.items).distinctBy { it.email + it.name } else cached.value.items
            page = p
            hasMore = cached.value.hasMore
            error = null
        } catch (e: ApiException) { error = e.userMessage } catch (e: Exception) { error = "加载贡献者失败" }
        finally { loading = false; refreshing = false; loadingMore = false }
    }

    LaunchedEffect(owner, repoName) { load(1, false, false) }

    Scaffold(Modifier.fillMaxSize(), topBar = { BackTopBar("贡献者", onBack = { vm.back() }) }) { inner ->
        HapticPullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = { scope.launch { load(1, true, false) } },
            modifier = Modifier.fillMaxSize().padding(inner),
        ) {
            when {
                loading && items.isEmpty() -> LoadingBox("正在加载贡献者…")
                error != null && items.isEmpty() -> ErrorState(message = error ?: "", title = "贡献者加载失败", onRetry = { scope.launch { load(1, true, false) } })
                items.isEmpty() -> EmptyState(title = "暂无贡献者数据")
                else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 20.dp)) {
                    items(items, key = { it.email + it.name + it.contributions }) { c ->
                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Avatar(c.avatarUrl.ifBlank { null }, c.name, 38.dp)
                            Column(Modifier.weight(1f)) {
                                Text(c.name.ifBlank { "未知贡献者" }, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                                if (c.email.isNotBlank()) Text(c.email, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text("${c.contributions} 次提交", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                    }
                    item {
                        LoadMoreFooter(loadingMore, error, hasMore, onRetry = { if (hasMore) scope.launch { load(page + 1, true, true) } })
                    }
                }
            }
        }
    }
}
