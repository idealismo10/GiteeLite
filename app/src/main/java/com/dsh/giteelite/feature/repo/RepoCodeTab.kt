package com.dsh.giteelite.feature.repo

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dsh.giteelite.AppViewModel
import com.dsh.giteelite.core.data.ContentsResult
import com.dsh.giteelite.core.model.Branch
import com.dsh.giteelite.core.model.ContentItem
import com.dsh.giteelite.core.model.Repo
import com.dsh.giteelite.core.model.Tag
import com.dsh.giteelite.core.network.ApiException
import com.dsh.giteelite.core.ui.HapticPullToRefreshBox
import com.dsh.giteelite.core.ui.AppIcons
import com.dsh.giteelite.core.ui.EmptyState
import com.dsh.giteelite.core.ui.ErrorState
import com.dsh.giteelite.core.ui.LoadingBox
import com.dsh.giteelite.core.ui.OfflineBanner
import com.dsh.giteelite.core.ui.SkeletonBlock
import com.dsh.giteelite.core.ui.TagPill
import com.dsh.giteelite.core.ui.formatBytes
import com.dsh.giteelite.core.ui.formatDateTime
import com.dsh.giteelite.core.ui.formatRelativeTime
import com.dsh.giteelite.core.ui.rememberAppHaptics
import com.dsh.giteelite.core.ui.rememberOneShotCard
import com.dsh.giteelite.navigation.Screen
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

@Composable
fun RepoCodeTab(vm: AppViewModel, repo: Repo) {
    val scope = rememberCoroutineScope()
    val haptics = rememberAppHaptics()
    var ref by rememberSaveable(repo.fullName) { mutableStateOf(repo.defaultBranch) }
    var isTag by rememberSaveable(repo.fullName) { mutableStateOf(false) }
    var path by rememberSaveable(repo.fullName) { mutableStateOf("") }
    var items by remember { mutableStateOf<List<ContentItem>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var refreshing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var stale by remember { mutableStateOf(false) }
    var reloadTick by remember { mutableStateOf(0) }
    var showRefSheet by remember { mutableStateOf(false) }

    BackHandler(enabled = path.isNotEmpty()) {
        path = path.substringBeforeLast('/', "")
    }

    suspend fun load(force: Boolean) {
        if (force) refreshing = true else if (items.isEmpty()) loading = true
        try {
            val cached = vm.repo.contents(repo.owner, repo.name, path, ref, force = force)
            items = when (val v = cached.value) {
                is ContentsResult.Directory -> v.items
                is ContentsResult.File -> emptyList()
            }
            stale = cached.isStale
            error = null
        } catch (e: ApiException) {
            error = e.userMessage
        } catch (e: Exception) {
            error = "加载目录失败：${e.message ?: "未知错误"}"
        } finally {
            loading = false
            refreshing = false
        }
    }

    LaunchedEffect(repo.fullName, ref, path, reloadTick) {
        loading = true
        items = emptyList()
        load(force = false)
    }

    HapticPullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = { scope.launch { load(force = true) } },
        modifier = Modifier.fillMaxSize(),
    ) {
        Column(Modifier.fillMaxSize()) {
            // 分支/标签选择器
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedCard(
                    onClick = { haptics.tick(); showRefSheet = true },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f, fill = false),
                ) {
                    Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (isTag) AppIcons.Tag else AppIcons.Branch, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(6.dp))
                        Text(ref, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        Icon(Icons.Default.KeyboardArrowDown, contentDescription = "切换分支或标签", modifier = Modifier.size(18.dp))
                    }
                }
                TextButton(onClick = { haptics.tick(); vm.navigate(Screen.Commits(repo.owner, repo.name, ref, path.ifBlank { null })) }) {
                    Icon(AppIcons.History, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("提交历史")
                }
            }
            // 面包屑
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (path.isNotEmpty()) {
                    IconButton(onClick = { path = path.substringBeforeLast('/', "") }, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "上一级", modifier = Modifier.size(18.dp))
                    }
                }
                Row(
                    Modifier.weight(1f).horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val segments = path.split('/').filter { it.isNotBlank() }
                    Text(
                        repo.name,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (segments.isEmpty()) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clickable { path = "" }.padding(vertical = 6.dp),
                    )
                    var acc = ""
                    segments.forEach { seg ->
                        acc = if (acc.isEmpty()) seg else "$acc/$seg"
                        val target = acc
                        Text(" / ", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            seg,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (target == path) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            modifier = Modifier.clickable { path = target }.padding(vertical = 6.dp),
                        )
                    }
                }
            }
            if (stale) OfflineBanner()
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            when {
                loading && items.isEmpty() -> Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    repeat(6) { SkeletonBlock(Modifier.fillMaxWidth(), 20) }
                }
                error != null && items.isEmpty() -> ErrorState(message = error ?: "", title = "无法加载目录", onRetry = { reloadTick++ })
                items.isEmpty() -> EmptyState(title = "目录为空", message = "该分支下没有文件，或仓库为空。")
                else -> {
                    val visible = if (path.isBlank()) items.filterNot { it.type == "file" && it.name.substringBefore('.').equals("readme", true) } else items
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 24.dp),
                    ) {
                        items(visible, key = { it.path }) { item ->
                            if (item.type == "dir") {
                                ContentRow(item) {
                                    haptics.tick()
                                    path = if (path.isBlank()) item.path else "$path/${item.name}"
                                }
                            } else {
                                val fileCard = rememberOneShotCard(
                                    vm,
                                    Screen.FileViewer(repo.owner, repo.name, item.path, ref),
                                    radiusDp = 0.dp,
                                    fillColor = MaterialTheme.colorScheme.background,
                                )
                                ContentRow(item, modifier = fileCard.modifier) { fileCard.launch() }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f), modifier = Modifier.padding(start = 52.dp))
                        }
                        if (visible.isEmpty()) {
                            item { EmptyState(title = "目录为空") }
                        }
                    }
                }
            }
        }
    }

    if (showRefSheet) {
        RefSelectorSheet(
            vm = vm,
            repo = repo,
            currentRef = ref,
            currentIsTag = isTag,
            onDismiss = { showRefSheet = false },
            onSelect = { name, tag ->
                showRefSheet = false
                haptics.tick()
                if (name != ref || tag != isTag) {
                    ref = name
                    isTag = tag
                    path = ""
                    items = emptyList()
                }
            },
        )
    }
}

@Composable
private fun ContentRow(item: ContentItem, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(
        modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            if (item.type == "dir") AppIcons.Folder else AppIcons.File,
            contentDescription = null,
            tint = if (item.type == "dir") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(24.dp),
        )
        Spacer(Modifier.width(12.dp))
        Text(
            item.name,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (item.type == "dir") FontWeight.Medium else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (item.type == "submodule") {
            TagPill("子模块")
        } else if (item.type != "dir" && item.size != null) {
            Text(formatBytes(item.size), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (item.type == "dir") {
            Icon(Icons.Default.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RefSelectorSheet(
    vm: AppViewModel,
    repo: Repo,
    currentRef: String,
    currentIsTag: Boolean,
    onDismiss: () -> Unit,
    onSelect: (String, Boolean) -> Unit,
) {
    var mode by remember { mutableStateOf(if (currentIsTag) 1 else 0) }
    var query by remember { mutableStateOf("") }
    var branches by remember { mutableStateOf<List<Branch>>(emptyList()) }
    var tags by remember { mutableStateOf<List<Tag>>(emptyList()) }
    var loadingBranches by remember { mutableStateOf(true) }
    var loadingTags by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var branchPage by remember { mutableStateOf(1) }
    var tagPage by remember { mutableStateOf(1) }
    var hasMoreBranches by remember { mutableStateOf(false) }
    var hasMoreTags by remember { mutableStateOf(false) }
    var loadingMore by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val haptics = rememberAppHaptics()

    suspend fun loadBranches(page: Int, append: Boolean) {
        try {
            val p = vm.repo.branches(repo.owner, repo.name, page, 100).value
            branches = if (append) branches + p.items else p.items
            branchPage = page
            hasMoreBranches = p.hasMore
            error = null
        } catch (e: ApiException) { error = e.userMessage } catch (e: Exception) { error = "分支加载失败" }
        loadingBranches = false
    }

    suspend fun loadTags(page: Int, append: Boolean) {
        try {
            val p = vm.repo.tags(repo.owner, repo.name, page, 100).value
            tags = if (append) tags + p.items else p.items
            tagPage = page
            hasMoreTags = p.hasMore
            error = null
        } catch (e: ApiException) { error = e.userMessage } catch (e: Exception) { error = "标签加载失败" }
        loadingTags = false
    }

    LaunchedEffect(Unit) {
        coroutineScope {
            val a = async { loadBranches(1, false) }
            val b = async { loadTags(1, false) }
            a.await(); b.await()
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
            Text("切换分支或标签", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp))
            Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = mode == 0, onClick = { mode = 0; error = null }, label = { Text("分支 (${branches.size})") })
                FilterChip(selected = mode == 1, onClick = { mode = 1; error = null }, label = { Text("标签 (${tags.size})") })
            }
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(if (mode == 0) "筛选分支…" else "筛选标签…") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Default.Close, contentDescription = "清空") }
                },
                singleLine = true,
                shape = RoundedCornerShape(28.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            )
            val loading = if (mode == 0) loadingBranches else loadingTags
            val listError = error
            if (loading) {
                LoadingBox("加载中…")
            } else if (listError != null && (if (mode == 0) branches.isEmpty() else tags.isEmpty())) {
                ErrorState(message = listError, onRetry = {
                    error = null
                    scope.launch {
                        if (mode == 0) { loadingBranches = true; loadBranches(1, false) }
                        else { loadingTags = true; loadTags(1, false) }
                    }
                })
            } else {
                val q = query.trim()
                val branchFiltered = if (q.isBlank()) branches else branches.filter { it.name.contains(q, true) }
                val tagFiltered = if (q.isBlank()) tags else tags.filter { it.name.contains(q, true) }
                val isEmpty = if (mode == 0) branchFiltered.isEmpty() else tagFiltered.isEmpty()
                if (isEmpty) {
                    EmptyState(title = if (q.isBlank()) "暂无数据" else "没有匹配项")
                } else {
                    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
                        if (mode == 0) {
                            items(branchFiltered, key = { "br_${it.name}" }) { b ->
                                RefRow(b.name, b.sha.take(7), selected = b.name == currentRef && !currentIsTag) { onSelect(b.name, false) }
                            }
                            if (hasMoreBranches && q.isBlank()) {
                                item {
                                    TextButton(
                                        onClick = {
                                            if (!loadingMore) {
                                                loadingMore = true
                                                scope.launch { loadBranches(branchPage + 1, true); loadingMore = false }
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                    ) { Text(if (loadingMore) "加载中…" else "加载更多分支") }
                                }
                            }
                        } else {
                            items(tagFiltered, key = { "tg_${it.name}" }) { t ->
                                RefRow(t.name, formatDateTime(t.date).take(10), selected = t.name == currentRef && currentIsTag) { onSelect(t.name, true) }
                            }
                            if (hasMoreTags && q.isBlank()) {
                                item {
                                    TextButton(
                                        onClick = {
                                            if (!loadingMore) {
                                                loadingMore = true
                                                scope.launch { loadTags(tagPage + 1, true); loadingMore = false }
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                    ) { Text(if (loadingMore) "加载中…" else "加载更多标签") }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RefRow(name: String, subtitle: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.bodyLarge, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle.isNotBlank()) Text(subtitle, style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (selected) Text("✓", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
}
