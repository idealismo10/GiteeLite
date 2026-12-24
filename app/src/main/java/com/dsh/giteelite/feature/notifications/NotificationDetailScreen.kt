package com.dsh.giteelite.feature.notifications

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.dsh.giteelite.AppViewModel
import com.dsh.giteelite.core.model.NotificationThread
import com.dsh.giteelite.core.ui.Avatar
import com.dsh.giteelite.core.ui.BackTopBar
import com.dsh.giteelite.core.ui.LoadingBox
import com.dsh.giteelite.core.ui.TagPill
import com.dsh.giteelite.core.ui.copyText
import com.dsh.giteelite.core.ui.formatDateTime
import com.dsh.giteelite.core.ui.formatRelativeTime
import com.dsh.giteelite.core.ui.openInBrowser
import com.dsh.giteelite.core.ui.rememberAppHaptics
import com.dsh.giteelite.navigation.Screen
import com.dsh.giteelite.navigation.TargetKind
import com.dsh.giteelite.navigation.parseNotificationTarget
import kotlinx.coroutines.launch

@Composable
fun NotificationDetailScreen(vm: AppViewModel, initial: NotificationThread) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = rememberAppHaptics()
    var thread by remember { mutableStateOf(initial) }
    var loading by remember { mutableStateOf(true) }
    var detailError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(initial.id) {
        try {
            val fresh = vm.repo.notificationThread(initial.id).value
            // 详情接口可能只返回摘要：用非空字段补充列表摘要
            thread = initial.copy(
                repoFullName = fresh.repoFullName.ifBlank { initial.repoFullName },
                repoHtmlUrl = fresh.repoHtmlUrl.ifBlank { initial.repoHtmlUrl },
                subjectTitle = fresh.subjectTitle.ifBlank { initial.subjectTitle },
                subjectType = fresh.subjectType.ifBlank { initial.subjectType },
                subjectUrl = fresh.subjectUrl.ifBlank { initial.subjectUrl },
                htmlUrl = fresh.htmlUrl.ifBlank { initial.htmlUrl },
                reason = fresh.reason.ifBlank { initial.reason },
                updatedAt = fresh.updatedAt ?: initial.updatedAt,
                actorLogin = fresh.actorLogin.ifBlank { initial.actorLogin },
                actorAvatar = fresh.actorAvatar.ifBlank { initial.actorAvatar },
                unread = false,
            )
        } catch (e: Exception) {
            detailError = e.message
        } finally {
            loading = false
        }
    }

    fun openTarget() {
        haptics.tick()
        val target = parseNotificationTarget(thread)
        if (target == null) {
            val url = thread.htmlUrl.ifBlank { thread.subjectUrl }
            if (url.isNotBlank()) context.openInBrowser(url)
            return
        }
        when (target.kind) {
            TargetKind.ISSUE -> if (!target.number.isNullOrBlank()) vm.navigate(Screen.IssueDetail(target.owner, target.repo, target.number)) else context.openInBrowser(thread.htmlUrl)
            TargetKind.PULL -> {
                val n = target.number?.toIntOrNull()
                if (n != null) vm.navigate(Screen.PullDetail(target.owner, target.repo, n)) else context.openInBrowser(thread.htmlUrl)
            }
            TargetKind.COMMIT -> if (!target.sha.isNullOrBlank()) vm.navigate(Screen.CommitDetail(target.owner, target.repo, target.sha)) else context.openInBrowser(thread.htmlUrl)
            TargetKind.REPO -> vm.navigate(Screen.RepoDetail(target.owner, target.repo))
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = { BackTopBar(title = "通知详情", onBack = { vm.back() }) },
    ) { inner ->
        Column(
            Modifier.fillMaxSize().padding(inner).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (loading) LoadingBox("正在获取通知详情…")
            if (detailError != null) {
                Text("通知详情接口未返回内容，以下为列表摘要。", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            OutlinedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Avatar(thread.actorAvatar, thread.actorLogin.ifBlank { thread.repoFullName.ifBlank { "G" } }, 36.dp)
                        Column(Modifier.weight(1f)) {
                            Text(thread.repoFullName.ifBlank { "Gitee 通知" }, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            Text(thread.subjectTitle.ifBlank { "（无标题通知）" }, style = MaterialTheme.typography.titleMedium)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TagPill(thread.typeLabel)
                        if (thread.reason.isNotBlank()) TagPill(thread.reason)
                    }
                    val whenText = formatDateTime(thread.updatedAt ?: thread.createdAt)
                    if (whenText.isNotBlank()) {
                        Text("更新时间：$whenText（${formatRelativeTime(thread.updatedAt ?: thread.createdAt)}）", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (thread.subjectUrl.isNotBlank()) {
                        Text("目标：${thread.subjectUrl}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            Button(onClick = { openTarget() }, modifier = Modifier.fillMaxWidth()) {
                Text("打开目标")
            }
            OutlinedButton(
                onClick = { context.openInBrowser(thread.htmlUrl.ifBlank { thread.subjectUrl }) },
                enabled = thread.htmlUrl.isNotBlank() || thread.subjectUrl.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
            ) { Text("在浏览器打开") }
            TextButton(
                onClick = {
                    val url = thread.htmlUrl.ifBlank { thread.subjectUrl }
                    if (url.isNotBlank()) { context.copyText("链接", url); haptics.confirm() }
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("复制链接") }

            if (thread.unread) {
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            try {
                                vm.repo.markNotificationRead(thread)
                                thread = thread.copy(unread = false)
                                vm.refreshUnread(false)
                                haptics.confirm()
                            } catch (_: Exception) {
                                haptics.reject()
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("标为已读") }
            }

            if (!thread.repoFullName.isNullOrBlank() && thread.repoFullName.contains('/')) {
                val (o, r) = thread.repoFullName.split('/', limit = 2)
                TextButton(onClick = { haptics.tick(); vm.navigate(Screen.RepoDetail(o, r)) }) { Text("查看仓库 $o/$r") }
            }
            Spacer(Modifier.width(1.dp))
        }
    }
}
