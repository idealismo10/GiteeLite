package com.dsh.giteelite.feature.me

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dsh.giteelite.AppViewModel
import com.dsh.giteelite.core.ui.AppIcons
import com.dsh.giteelite.core.ui.Avatar
import com.dsh.giteelite.core.ui.StatItem
import com.dsh.giteelite.core.ui.TagPill
import com.dsh.giteelite.core.ui.rememberAppHaptics
import com.dsh.giteelite.core.ui.rememberOneShotCard
import com.dsh.giteelite.core.ui.rememberOneShotLauncher
import com.dsh.giteelite.navigation.Screen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MeRoot(vm: AppViewModel) {
    val account by vm.account.collectAsStateWithLifecycle()
    val unread by vm.unread.collectAsStateWithLifecycle()
    val bookmarks by vm.bookmarks.collectAsStateWithLifecycle()
    val history by vm.history.collectAsStateWithLifecycle()
    val haptics = rememberAppHaptics()

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text("我的", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) },
                actions = {
                    IconButton(onClick = { haptics.tick(); vm.navigate(Screen.Settings) }) {
                        Icon(Icons.Default.Settings, contentDescription = "设置")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { inner ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(inner),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                val u = account
                if (u == null) {
                    OutlinedCard(Modifier.fillMaxWidth()) {
                        Text("正在加载账号…", modifier = Modifier.padding(20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    val accountCard = rememberOneShotCard(vm, Screen.UserProfile(u.login))
                    OutlinedCard(
                        onClick = { accountCard.launch() },
                        modifier = Modifier.fillMaxWidth().then(accountCard.modifier),
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                Avatar(u.avatarUrl, u.login, 64.dp)
                                Column(Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(u.displayName, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                                        Spacer(Modifier.width(6.dp))
                                        TagPill("当前账号")
                                    }
                                    Text("@${u.login}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                                    if (!u.email.isNullOrBlank()) {
                                        Text(u.email ?: "", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                            if (u.bio.isNotBlank()) {
                                Text(u.bio, style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                                StatItem(u.followers, "粉丝")
                                StatItem(u.following, "关注")
                                StatItem(u.publicRepos, "公开仓库")
                            }
                        }
                    }
                }
            }

            item { GroupTitle("工作与消息") }
            item {
                // 整张卡片作为一镜到底源快照：卡片自身不透明且带圆角/描边，返回时整卡落位，避免单行透明文字重影
                val workCard = rememberOneShotLauncher(vm, radiusDp = 12.dp)
                OutlinedCard(Modifier.fillMaxWidth().then(workCard.modifier)) {
                    Column {
                        MeEntry(
                            icon = Icons.Default.Notifications,
                            title = "通知",
                            subtitle = "全部 / 未读 / 参与 · 标为已读",
                            badge = unread?.takeIf { it > 0 }?.let { if (it > 99) "99+" else it.toString() },
                            onClick = { workCard.launch(Screen.Notifications()) },
                        )
                        MeDivider()
                        MeEntry(AppIcons.Folder, "我的仓库", "包含私有仓库，按最近更新排序", onClick = { workCard.launch(Screen.MyRepos()) })
                        MeDivider()
                        MeEntry(AppIcons.Issue, "我的 Issue", "我创建或参与的 Issue", onClick = { workCard.launch(Screen.MyIssues()) })
                        MeDivider()
                        MeEntry(AppIcons.PullRequest, "我的 PR", "我提交的 Pull Request", onClick = { workCard.launch(Screen.MyPulls()) })
                        MeDivider()
                        MeEntry(AppIcons.Bookmark, "我 Watch 的", "我关注的仓库", onClick = { workCard.launch(Screen.MySubscriptions) })
                    }
                }
            }

            item { GroupTitle("本机数据") }
            item {
                val localCard = rememberOneShotLauncher(vm, radiusDp = 12.dp)
                OutlinedCard(Modifier.fillMaxWidth().then(localCard.modifier)) {
                    Column {
                        MeEntry(AppIcons.BookmarkBorder, "本地收藏", "${bookmarks.size} 个仓库，仅保存在本机", onClick = { localCard.launch(Screen.Bookmarks) })
                        MeDivider()
                        MeEntry(AppIcons.History, "浏览历史", "${history.size} 条记录，仅保存在本机", onClick = { localCard.launch(Screen.History) })
                        MeDivider()
                        MeEntry(Icons.Default.Settings, "设置", "外观、存储、账号与关于", onClick = { localCard.launch(Screen.Settings) })
                    }
                }
            }

            item {
                Text(
                    "提示：Gitee 官方已下线 Star 列表接口，因此本应用不提供 Star 列表；本地收藏与浏览历史只保存在本机，不上传 Gitee。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun GroupTitle(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 4.dp, top = 10.dp, bottom = 2.dp))
}

@Composable
private fun MeDivider() {
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f), modifier = Modifier.padding(start = 56.dp))
}

@Composable
private fun MeEntry(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badge: String? = null,
) {
    val haptics = rememberAppHaptics()
    Row(
        modifier.fillMaxWidth().clickable { haptics.tick(); onClick() }.padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (badge != null) {
            Badge { Text(badge) }
            Spacer(Modifier.width(6.dp))
        }
        Icon(Icons.Default.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
