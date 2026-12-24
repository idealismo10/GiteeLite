package com.dsh.giteelite.feature.repo

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dsh.giteelite.AppViewModel
import com.dsh.giteelite.core.data.decodeBase64Content
import com.dsh.giteelite.core.model.Contributor
import com.dsh.giteelite.core.model.FileContent
import com.dsh.giteelite.core.model.LanguageStat
import com.dsh.giteelite.core.model.Release
import com.dsh.giteelite.core.model.Repo
import com.dsh.giteelite.core.network.ApiException
import com.dsh.giteelite.core.ui.HapticPullToRefreshBox
import com.dsh.giteelite.core.ui.AppIcons
import com.dsh.giteelite.core.ui.Avatar
import com.dsh.giteelite.core.ui.LoadingBox
import com.dsh.giteelite.core.ui.MarkdownView
import com.dsh.giteelite.core.ui.SectionHeader
import com.dsh.giteelite.core.ui.TagPill
import com.dsh.giteelite.core.ui.copyText
import com.dsh.giteelite.core.ui.formatCount
import com.dsh.giteelite.core.ui.formatRelativeTime
import com.dsh.giteelite.core.ui.languageColor
import com.dsh.giteelite.core.ui.openInBrowser
import com.dsh.giteelite.core.ui.rememberAppHaptics
import com.dsh.giteelite.core.ui.rememberOneShotCard
import com.dsh.giteelite.navigation.Screen
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

@Composable
fun RepoOverviewTab(vm: AppViewModel, repo: Repo) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = rememberAppHaptics()
    val ref = repo.defaultBranch

    var readme by remember { mutableStateOf<FileContent?>(null) }
    var readmeLoaded by remember { mutableStateOf(false) }
    var readmeError by remember { mutableStateOf<String?>(null) }
    var languages by remember { mutableStateOf<List<LanguageStat>>(emptyList()) }
    var languagesLoaded by remember { mutableStateOf(false) }
    var languagesError by remember { mutableStateOf<String?>(null) }
    var latestRelease by remember { mutableStateOf<Release?>(null) }
    var releaseLoaded by remember { mutableStateOf(false) }
    var releaseError by remember { mutableStateOf<String?>(null) }
    var contributors by remember { mutableStateOf<List<Contributor>>(emptyList()) }
    var contributorsLoaded by remember { mutableStateOf(false) }
    var contributorsError by remember { mutableStateOf<String?>(null) }
    var refreshing by remember { mutableStateOf(false) }
    var reloadTick by remember { mutableStateOf(0) }

    suspend fun loadAll(force: Boolean) {
        if (force) refreshing = true
        coroutineScope {
            val r1 = async {
                try {
                    val c = vm.repo.readme(repo.owner, repo.name, ref, force = force)
                    readme = c.value
                    readmeError = null
                } catch (e: ApiException) { readmeError = e.userMessage } catch (e: Exception) { readmeError = "README 加载失败" }
                readmeLoaded = true
            }
            val r2 = async {
                try {
                    languages = vm.repo.languages(repo.owner, repo.name, force = force).value
                    languagesError = null
                } catch (e: ApiException) { languagesError = e.userMessage } catch (e: Exception) { languagesError = "语言占比加载失败" }
                languagesLoaded = true
            }
            val r3 = async {
                try {
                    latestRelease = vm.repo.latestRelease(repo.owner, repo.name, force = force).value
                    releaseError = null
                } catch (e: ApiException) { releaseError = e.userMessage } catch (e: Exception) { releaseError = "发布信息加载失败" }
                releaseLoaded = true
            }
            val r4 = async {
                try {
                    contributors = vm.repo.contributors(repo.owner, repo.name, 1, 15, force = force).value.items
                    contributorsError = null
                } catch (e: ApiException) { contributorsError = e.userMessage } catch (e: Exception) { contributorsError = "贡献者加载失败" }
                contributorsLoaded = true
            }
            listOf(r1, r2, r3, r4).forEach { it.await() }
        }
        refreshing = false
    }

    LaunchedEffect(repo.fullName, repo.defaultBranch, reloadTick) { loadAll(force = false) }

    HapticPullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = { scope.launch { loadAll(force = true) } },
        modifier = Modifier.fillMaxSize(),
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // README
            item {
                OutlinedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth().padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(AppIcons.File, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.width(6.dp))
                            Text("README", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            IconButton(onClick = { context.openInBrowser(blobFileUrl(repo, ref, readme?.path ?: "README.md")) }, modifier = Modifier.size(32.dp)) {
                                Icon(AppIcons.OpenInNew, contentDescription = "在浏览器打开 README", modifier = Modifier.size(16.dp))
                            }
                        }
                        when {
                            !readmeLoaded -> LoadingBox("正在加载 README…")
                            readmeError != null && readme == null -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("README 加载失败：$readmeError", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                                TextButton(onClick = { reloadTick++ }) { Text("重试") }
                            }
                            readme == null -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("该仓库没有 README", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                TextButton(onClick = { context.openInBrowser(repo.webUrl) }) { Text("在浏览器打开仓库") }
                            }
                            else -> {
                                val fc = readme!!
                                val text = remember(fc.content) { decodeBase64Content(fc.content) }
                                val baseDir = fc.path.substringBeforeLast('/', "")
                                MarkdownView(
                                    markdown = text,
                                    linkResolver = { url -> resolveRepoLink(repo, ref, baseDir, url) },
                                    imageResolver = { src -> resolveRepoImage(repo, ref, baseDir, src) },
                                    emptyText = "（README 为空）",
                                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                                )
                            }
                        }
                    }
                }
            }

            // About
            item {
                OutlinedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("关于", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        if (repo.description.isNotBlank()) {
                            Text(repo.description, style = MaterialTheme.typography.bodyMedium)
                        }
                        InfoRow("默认分支", repo.defaultBranch)
                        InfoRow("许可证", repo.license ?: "未声明")
                        InfoRow("Star / Fork / Watch", "${formatCount(repo.stars)} / ${formatCount(repo.forks)} / ${formatCount(repo.watchers)}")
                        InfoRow("开放 Issue", formatCount(repo.openIssues))
                        if (!repo.homepage.isNullOrBlank()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("主页  ", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    repo.homepage ?: "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f).clickable { context.openInBrowser(repo.homepage ?: "") },
                                )
                            }
                        }
                        // 克隆地址
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("克隆地址", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(repo.cloneUrl.ifBlank { repo.webUrl + ".git" }, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(repo.sshUrl, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            IconButton(onClick = {
                                context.copyText("克隆地址", repo.cloneUrl.ifBlank { repo.webUrl + ".git" })
                                haptics.confirm()
                            }) { Icon(AppIcons.Copy, contentDescription = "复制克隆地址") }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        Text("语言占比", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        when {
                            !languagesLoaded -> Text("加载中…", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            languagesError != null -> Text("语言占比加载失败：$languagesError", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                            languages.isEmpty() -> Text("接口未返回语言数据", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            else -> {
                                Row(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp))) {
                                    languages.forEach { lang ->
                                        Box(Modifier.weight(lang.percent.coerceAtLeast(0.5f)).fillMaxHeight().background(languageColor(lang.language)))
                                    }
                                }
                                languages.take(8).forEach { lang ->
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(Modifier.size(10.dp).clip(RoundedCornerShape(5.dp)).background(languageColor(lang.language)))
                                        Spacer(Modifier.width(6.dp))
                                        Text(lang.language, style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                                        Text("${"%.1f".format(lang.percent)}%", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Releases
            item {
                SectionHeader(
                    title = "发布",
                    actionText = "全部发布",
                    onAction = { vm.navigate(Screen.Releases(repo.owner, repo.name)) },
                )
                val releaseCard = rememberOneShotCard(vm, Screen.Releases(repo.owner, repo.name))
                OutlinedCard(onClick = { releaseCard.launch() }, modifier = Modifier.fillMaxWidth().then(releaseCard.modifier)) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        when {
                            !releaseLoaded -> Text("加载中…", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            releaseError != null -> Text("发布信息加载失败：$releaseError", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                            latestRelease == null -> Text("暂无 Release / Tag", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            else -> {
                                val rel = latestRelease!!
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TagPill(rel.tagName)
                                    Text(rel.displayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                    if (rel.prerelease) TagPill("预发布")
                                }
                                val t = formatRelativeTime(rel.publishedAt ?: rel.createdAt)
                                if (t.isNotBlank()) Text(t, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (rel.body.isNotBlank()) {
                                    Text(rel.body.take(240), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 4, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }

            // Contributors
            item {
                SectionHeader(
                    title = "贡献者",
                    actionText = "查看全部",
                    onAction = { vm.navigate(Screen.Contributors(repo.owner, repo.name)) },
                )
                when {
                    !contributorsLoaded -> Text("加载中…", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    contributorsError != null -> Text("贡献者加载失败：$contributorsError", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    contributors.isEmpty() -> Text("暂无贡献者数据", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    else -> LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(contributors, key = { it.email + it.name }) { c ->
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(72.dp)) {
                                Avatar(c.avatarUrl.ifBlank { null }, c.name, 40.dp)
                                Spacer(Modifier.height(4.dp))
                                Text(c.name, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${c.contributions} 次", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row {
        Text("$label  ", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodySmall)
    }
}
