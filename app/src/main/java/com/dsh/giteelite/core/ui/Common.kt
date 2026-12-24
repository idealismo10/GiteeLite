package com.dsh.giteelite.core.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dsh.giteelite.core.model.CommitFile
import com.dsh.giteelite.core.model.Issue
import com.dsh.giteelite.core.model.Label
import com.dsh.giteelite.core.model.Pull
import com.dsh.giteelite.core.model.Repo
import com.dsh.giteelite.core.model.parseTimeOrNull
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

// ---------- 格式化 ----------

fun formatRelativeTime(iso: String?): String {
    val t = parseTimeOrNull(iso) ?: return ""
    val now = OffsetDateTime.now()
    val d = Duration.between(t, now)
    val sec = d.seconds
    return when {
        sec < 60 -> "刚刚"
        sec < 3600 -> "${sec / 60} 分钟前"
        sec < 86400 -> "${sec / 3600} 小时前"
        sec < 30 * 86400L -> "${sec / 86400} 天前"
        sec < 365 * 86400L -> "${sec / (30 * 86400)} 个月前"
        else -> "${sec / (365 * 86400)} 年前"
    }
}

fun formatDateTime(iso: String?): String {
    val t = parseTimeOrNull(iso) ?: return ""
    return t.atZoneSameInstant(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.getDefault()))
}

fun formatCount(n: Int?): String {
    val v = n ?: return "0"
    return when {
        v >= 10000 -> String.format(Locale.US, "%.1fw", v / 10000.0)
        v >= 1000 -> String.format(Locale.US, "%.1fk", v / 1000.0)
        else -> v.toString()
    }
}

fun formatBytes(bytes: Long): String = when {
    bytes >= 1024L * 1024 * 1024 -> String.format(Locale.US, "%.2f GB", bytes / (1024.0 * 1024 * 1024))
    bytes >= 1024L * 1024 -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024))
    bytes >= 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
    else -> "$bytes B"
}

fun languageColor(language: String?): Color {
    val name = language?.lowercase().orEmpty()
    return when {
        name.contains("kotlin") -> Color(0xFFA97BFF)
        name.contains("java") && !name.contains("javascript") -> Color(0xFFB07219)
        name.contains("typescript") -> Color(0xFF3178C6)
        name.contains("javascript") -> Color(0xFFF1E05A)
        name.contains("python") -> Color(0xFF3572A5)
        name.contains("go") -> Color(0xFF00ADD8)
        name.contains("rust") -> Color(0xFFDEA584)
        name.contains("c++") || name.contains("cpp") -> Color(0xFFF34B7D)
        name.contains("c#") || name.contains("csharp") -> Color(0xFF178600)
        name == "c" || name.contains("c语言") -> Color(0xFF555555)
        name.contains("swift") -> Color(0xFFF05138)
        name.contains("dart") -> Color(0xFF00B4AB)
        name.contains("html") -> Color(0xFFE34C26)
        name.contains("css") -> Color(0xFF563D7C)
        name.contains("vue") -> Color(0xFF41B883)
        name.contains("shell") || name.contains("bash") -> Color(0xFF89E051)
        name.contains("php") -> Color(0xFF4F5D95)
        name.contains("ruby") -> Color(0xFF701516)
        name.contains("scala") -> Color(0xFFC22D40)
        name.contains("objective") -> Color(0xFF438EFF)
        name.contains("docker") -> Color(0xFF384D54)
        name.contains("markdown") -> Color(0xFF083FA1)
        else -> Color(0xFF8B949E)
    }
}

@Composable
fun statusColor(status: String): Color {
    val dark = isSystemInDarkTheme()
    return when (status) {
        "open" -> if (dark) Color(0xFF3FB950) else Color(0xFF1A7F37)
        "merged" -> if (dark) Color(0xFFA371F7) else Color(0xFF8250DF)
        "closed" -> if (dark) Color(0xFFF85149) else Color(0xFFCF222E)
        "draft" -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
}

// ---------- 顶栏 ----------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackTopBar(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable () -> Unit = {},
) {
    TopAppBar(
        modifier = modifier,
        title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
            }
        },
        actions = { actions() },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.background,
            scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
    )
}

// ---------- 状态块 ----------

@Composable
fun LoadingBox(text: String = "加载中…", modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CircularProgressIndicator()
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun ErrorState(
    message: String,
    modifier: Modifier = Modifier,
    title: String = "出错了",
    onRetry: (() -> Unit)? = null,
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(Icons.Default.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(40.dp))
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(
            message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        if (onRetry != null) {
            FilledTonalButton(onClick = onRetry) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("重试")
            }
        }
    }
}

@Composable
fun EmptyState(
    title: String,
    modifier: Modifier = Modifier,
    message: String? = null,
    actionText: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        if (!message.isNullOrBlank()) {
            Text(
                message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
        if (actionText != null && onAction != null) {
            TextButton(onClick = onAction) { Text(actionText) }
        }
    }
}

@Composable
fun OfflineBanner(savedAt: Long = 0, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    Surface(color = c.tertiaryContainer, contentColor = c.onTertiaryContainer, modifier = modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(AppIcons.Globe, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
            val time = if (savedAt > 0) " · 缓存于 ${formatRelativeTime(Instant.ofEpochMilli(savedAt).atOffset(java.time.ZoneOffset.UTC).toString())}" else ""
            Text("当前显示缓存数据，可能不是最新$time", style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    actionText: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (actionText != null && onAction != null) {
            TextButton(onClick = onAction) { Text(actionText) }
        }
    }
}

// ---------- 骨架屏 ----------

@Composable
fun SkeletonBlock(modifier: Modifier = Modifier, height: Int = 14) {
    Box(
        modifier
            .height(height.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
    )
}

@Composable
fun SkeletonRepoList(count: Int = 4, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        repeat(count) {
            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SkeletonBlock(Modifier.fillMaxWidth(0.55f), 16)
                    SkeletonBlock(Modifier.fillMaxWidth(0.9f), 12)
                    SkeletonBlock(Modifier.fillMaxWidth(0.4f), 12)
                }
            }
        }
    }
}

// ---------- 仓库卡片 ----------

@Composable
fun RepoCard(
    repo: Repo,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onOwnerClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    OutlinedCard(onClick = onClick, modifier = modifier.fillMaxWidth()) {
        Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Avatar(repo.ownerAvatar, repo.owner, 40.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = repo.owner,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 120.dp).then(
                            if (onOwnerClick != null) Modifier.clip(RoundedCornerShape(4.dp)).clickable(onClick = onOwnerClick) else Modifier
                        ),
                    )
                    Text(" / ", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        text = repo.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (repo.isPrivate) {
                        Spacer(Modifier.width(6.dp))
                        TagPill("私有")
                    }
                }
                if (repo.description.isNotBlank()) {
                    Text(
                        repo.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (!repo.language.isNullOrBlank()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(10.dp).clip(CircleShape).background(languageColor(repo.language)))
                            Spacer(Modifier.width(4.dp))
                            Text(repo.language, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(AppIcons.Comment, contentDescription = null, modifier = Modifier.size(12.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(2.dp))
                        Text(formatCount(repo.stars), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(AppIcons.Fork, contentDescription = null, modifier = Modifier.size(12.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(2.dp))
                        Text(formatCount(repo.forks), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    val updated = formatRelativeTime(repo.pushedAt ?: repo.updatedAt)
                    if (updated.isNotBlank()) {
                        Text(updated, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                }
            }
            if (trailing != null) trailing()
        }
    }
}

@Composable
fun TagPill(text: String, modifier: Modifier = Modifier, container: Color = MaterialTheme.colorScheme.secondaryContainer, content: Color = MaterialTheme.colorScheme.onSecondaryContainer) {
    Surface(modifier = modifier, shape = RoundedCornerShape(6.dp), color = container, contentColor = content) {
        Text(text, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp), maxLines = 1)
    }
}

@Composable
fun LabelChip(label: Label, modifier: Modifier = Modifier) {
    val bg = parseLabelColor(label.color, MaterialTheme.colorScheme.secondaryContainer)
    val fg = if (bg.luminance() > 0.5f) Color.Black else Color.White
    Surface(modifier = modifier, shape = RoundedCornerShape(50), color = bg.copy(alpha = 0.9f), contentColor = fg) {
        Text(
            label.name,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
        )
    }
}

private fun parseLabelColor(hex: String, fallback: Color): Color {
    val h = hex.trim().removePrefix("#")
    return try {
        when (h.length) {
            6 -> Color(0xFF000000 or h.toLong(16))
            3 -> Color(0xFF000000 or h.map { "$it$it" }.joinToString("").toLong(16))
            else -> fallback
        }
    } catch (_: Exception) { fallback }
}

@Composable
fun LabelRow(labels: List<Label>, modifier: Modifier = Modifier, max: Int = 4) {
    if (labels.isEmpty()) return
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        labels.take(max).forEach { LabelChip(it) }
        if (labels.size > max) {
            Text("+${labels.size - max}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// ---------- Issue / PR 列表项 ----------

@Composable
fun IssueRow(issue: Issue, onClick: () -> Unit, modifier: Modifier = Modifier, showRepo: Boolean = false) {
    val color = statusColor(if (issue.isOpen) "open" else "closed")
    Column(
        modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(AppIcons.Issue, contentDescription = if (issue.isOpen) "开启" else "已关闭", tint = color, modifier = Modifier.padding(top = 2.dp).size(20.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (showRepo && issue.repoFullName.isNotBlank()) {
                    Text(issue.repoFullName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text(issue.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (issue.labels.isNotEmpty()) LabelRow(issue.labels, max = 3)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "#${issue.number} ${if (issue.isOpen) "开启中" else "已关闭"} · ${issue.userLogin}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    val t = formatRelativeTime(issue.updatedAt ?: issue.createdAt)
                    if (t.isNotBlank()) Text(t, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (issue.comments > 0) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
                    Icon(AppIcons.Comment, contentDescription = "评论", modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(2.dp))
                    Text(issue.comments.toString(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
fun PullRow(pull: Pull, onClick: () -> Unit, modifier: Modifier = Modifier, showRepo: Boolean = false) {
    val color = statusColor(pull.statusKey)
    Column(
        modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(AppIcons.PullRequest, contentDescription = if (pull.isMerged) "已合并" else if (pull.isClosed) "已关闭" else "开启中", tint = color, modifier = Modifier.padding(top = 2.dp).size(20.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (showRepo && pull.repoFullName.isNotBlank()) {
                    Text(pull.repoFullName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text(pull.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (pull.labels.isNotEmpty()) LabelRow(pull.labels, max = 3)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val statusLabel = when {
                        pull.isMerged -> "已合并"
                        pull.isClosed -> "已关闭"
                        pull.draft -> "草稿"
                        else -> "开启中"
                    }
                    Text(
                        "#${pull.number} $statusLabel · ${pull.userLogin}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    val t = formatRelativeTime(pull.updatedAt ?: pull.createdAt)
                    if (t.isNotBlank()) Text(t, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (pull.comments > 0) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
                    Icon(AppIcons.Comment, contentDescription = "评论", modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(2.dp))
                    Text(pull.comments.toString(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

// ---------- Diff 视图 ----------

@Composable
fun DiffFileCard(file: CommitFile, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val patchLines = remember(file.patch) { file.patch?.split('\n') ?: emptyList() }
    var expanded by remember { mutableStateOf(false) }
    val maxPreview = 200
    val shown = if (expanded) patchLines else patchLines.take(maxPreview)
    val codeFont = LocalCodeFontSize.current
    OutlinedCard(modifier = modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().animateContentSize()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(AppIcons.File, contentDescription = null, modifier = Modifier.size(16.dp), tint = scheme.onSurfaceVariant)
                Text(
                    text = if (file.previousFilename != null && file.previousFilename != file.filename) "${file.previousFilename} → ${file.filename}" else file.filename,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text("+${file.additions}", style = MaterialTheme.typography.labelSmall, color = statusColor("open"))
                Text("-${file.deletions}", style = MaterialTheme.typography.labelSmall, color = statusColor("closed"))
            }
            if (patchLines.isEmpty()) {
                HorizontalDivider(color = scheme.outlineVariant)
                Text(
                    "二进制文件或差异过大，未提供文本 diff",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(12.dp),
                )
            } else {
                HorizontalDivider(color = scheme.outlineVariant)
                Box(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                    Column(Modifier.padding(vertical = 4.dp)) {
                        shown.forEach { line ->
                            val (bg, fg) = when {
                                line.startsWith("+") && !line.startsWith("+++") -> scheme.primary.copy(alpha = 0.10f) to scheme.onSurface
                                line.startsWith("-") && !line.startsWith("---") -> scheme.error.copy(alpha = 0.10f) to scheme.onSurface
                                line.startsWith("@@") -> scheme.tertiaryContainer.copy(alpha = 0.6f) to scheme.onTertiaryContainer
                                else -> Color.Transparent to scheme.onSurfaceVariant
                            }
                            val display = if (line.startsWith("diff --git") || line.startsWith("index ")) "" else line
                            if (display.isNotEmpty()) {
                                Text(
                                    text = display.ifEmpty { " " },
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = (codeFont - 1).coerceAtLeast(9).sp,
                                    lineHeight = (codeFont * 1.45f).sp,
                                    color = fg,
                                    softWrap = false,
                                    modifier = Modifier.fillMaxWidth().background(bg).padding(horizontal = 10.dp),
                                )
                            }
                        }
                    }
                }
                if (patchLines.size > maxPreview) {
                    TextButton(onClick = { expanded = !expanded }, modifier = Modifier.padding(horizontal = 4.dp)) {
                        Text(if (expanded) "收起 diff" else "展开全部（共 ${patchLines.size} 行）")
                    }
                }
            }
        }
    }
}

// ---------- 底部选择弹层 ----------

data class SheetOption(val value: String, val label: String, val subtitle: String? = null, val selected: Boolean = false)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SelectionSheet(
    title: String,
    options: List<SheetOption>,
    onSelect: (SheetOption) -> Unit,
    onDismiss: () -> Unit,
    searchable: Boolean = false,
    loading: Boolean = false,
    error: String? = null,
    onRetry: (() -> Unit)? = null,
    footer: (@Composable () -> Unit)? = null,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
            var query by remember { mutableStateOf("") }
            if (searchable) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("筛选…") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Default.Close, contentDescription = "清空") }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(28.dp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
            val filtered = remember(options, query) {
                if (query.isBlank()) options else options.filter { it.label.contains(query, true) || it.subtitle?.contains(query, true) == true }
            }
            if (loading && options.isEmpty()) {
                LoadingBox("加载中…")
            } else if (error != null && options.isEmpty()) {
                ErrorState(message = error, onRetry = onRetry)
            } else if (filtered.isEmpty()) {
                EmptyState(title = if (query.isBlank()) "暂无可选项" else "没有匹配项")
            } else {
                Column(Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                    filtered.forEach { opt ->
                        Row(
                            Modifier.fillMaxWidth().clickable { onSelect(opt) }.padding(horizontal = 20.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(opt.label, style = MaterialTheme.typography.bodyLarge, fontWeight = if (opt.selected) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (!opt.subtitle.isNullOrBlank()) {
                                    Text(opt.subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            if (opt.selected) {
                                Text("✓", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                    }
                }
            }
            footer?.invoke()
        }
    }
}

// ---------- 列表加载更多 ----------

@Composable
fun LoadMoreFooter(loading: Boolean, error: String?, hasMore: Boolean, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
        when {
            loading -> Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
                Text("加载更多…", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            error != null -> TextButton(onClick = onRetry) { Text("加载失败，点击重试") }
            !hasMore -> Text("没有更多了", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            else -> TextButton(onClick = onRetry) { Text("加载更多") }
        }
    }
}

// ---------- 简单条目标题（带图标） ----------

@Composable
fun StatItem(count: Int?, label: String, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(formatCount(count), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// 将过期缓存时间转换为本地可读（保留给需要时使用）
fun epochToLocalString(epochMs: Long): String = LocalDateTime.ofInstant(Instant.ofEpochMilli(epochMs), ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("MM-dd HH:mm"))
